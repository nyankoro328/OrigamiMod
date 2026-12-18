package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.client.DrawingDocument.Fold;
import com.nyankoro.origamimod.origami.OrigamiVertex;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.BitSet;
import static com.nyankoro.origamimod.client.DrawingAction.*;
import java.util.Locale;

final class OrigamiDrawingScreen extends Screen {
    private static final int LEFT = 10;
    private static final int PANEL = 100;
    private static final int CANVAS_LEFT = LEFT + PANEL;
    private final DrawingCamera camera = new DrawingCamera();
    private boolean panning;
    private DrawingErase erase;
    private final Screen parent;
    private final DrawingGrid grid = new DrawingGrid();
    private final DrawingDocument document;
    private final AngleBisector angle = new AngleBisector();
    private DrawingAction tool = LINE;
    private boolean rightDrag;
    private int canvasRight, canvasBottom;
    private OrigamiVertex anchor;
    private boolean rayPress;
    private AngleBisector.Segment source;
    private BitSet single;

    private final java.util.Map<DrawingAction, Button> actions = new java.util.EnumMap<>(DrawingAction.class);
    private Fold selected = Fold.MOUNTAIN;
    private boolean visible = true;
    private boolean valid = true;
    private EditBox input;
    private EditBox parts;
    private String degreeText = "45", ratioText = "1:2";
    private boolean showVertices;
    private java.util.List<DrawingRays.Stroke> suggestions = java.util.List.of();
    private int divisions = 2;
    private OrigamiVertex reference;
    private final DrawingDraft draft = new DrawingDraft();
    private int ticks;
    private boolean draftError;
    private Button halve;
    private Button twice;
    private Button trial;
    private String savedName;
    private String trialName;
    private byte[] savedData;

    OrigamiDrawingScreen(Screen parent) {
        super(Component.translatable("gui.origamimod.drawing.title"));
        this.parent = parent;
        this.document = new DrawingDocument();
        savedData = document.toCp();
    }

    OrigamiDrawingScreen(Screen parent, String name, byte[] data) {
        super(Component.translatable("gui.origamimod.editor.edit"));
        this.parent = parent;
        this.document = new DrawingDocument(data);
        savedName = name;
        savedData = document.toCp();
    }

    @Override
    protected void init() {
        boolean compact = width < 400;
        int rightWidth = compact ? 56 : PANEL;
        canvasRight = width - LEFT - rightWidth;
        canvasBottom = height - 43;
        camera.resize(CANVAS_LEFT, canvasRight, canvasBottom);
        panning = false;
        erase = null;
        actions.clear();
        int pitch = Math.min(24, (height - 8) / 12);
        int h = pitch - 2;
        DrawingAction[] buttons = {MOUNTAIN, VALLEY, LINE, BISECT, PERP, MIRROR,
                SELECT, DESELECT, ALL, NONE, COPY, DELETE, FLIP, PARALLEL, REFLECT, TRACE,
                EXTEND, THROUGH};
        for (int i = 0; i < buttons.length; i++) {
            action(buttons[i], LEFT + i % 2 * 52, 3 + i / 2 * pitch, 48, h);
        }


        int columns = compact ? 1 : 2;
        int row = Math.min(24, (canvasBottom - 6) / (compact ? 14 : 8));
        int cell = compact ? rightWidth : 48;
        int rh = row - 2;
        DrawingAction[] rightTools = {MOVE, DUPLICATE, ROTATE, AUX, INSERT, REMOVE_VERTEX};
        for (int i = 0; i < rightTools.length; i++) {
            action(rightTools[i], canvasRight + i % columns * 52, 3 + i / columns * row, cell, rh);
        }
        int next = 3 + rightTools.length / columns * row;
        actions.put(VERTICES, addRenderableWidget(Button.builder(vertexLabel(), b -> {
            showVertices = !showVertices;
            b.setMessage(vertexLabel());
        }).pos(canvasRight, next).size(rightWidth,rh).build()));
        action(SUGGEST, canvasRight, next + row, rightWidth, rh);
        int divideY = next + 2 * row;
        int fieldX = compact ? canvasRight : canvasRight + 52;
        int fieldOffset = compact ? row : 0;
        action(DIVIDE, canvasRight, divideY, cell, rh);
        parts = addRenderableWidget(new EditBox(font, fieldX, divideY + fieldOffset, cell, rh, DIVIDE.label()));
        parts.setMaxLength(3);
        parts.setCentered(true);
        parts.setValue(Integer.toString(divisions));
        parts.setResponder(value -> {
            int n = value.matches("[0-9]{1,3}") ? Integer.parseInt(value) : 0;
            boolean ok = n >= 2 && n <= 512;
            if (ok) divisions = n;
            actions.get(DIVIDE).active = ok;
            parts.setTextColor(ok ? 0xFFE0E0E0 : 0xFFFF5555);
        });
        int pairHeight = row + fieldOffset;
        parameter(RATIO, ratioText, divideY + pairHeight, fieldX, fieldOffset, cell, rh);
        parameter(ANGLED, degreeText, divideY + 2 * pairHeight, fieldX, fieldOffset, cell, rh);
        int gridY = height - 3 - 3 * pitch;
        input = addRenderableWidget(new EditBox(font, LEFT + 40, gridY, PANEL - 40, h,
                Component.translatable("gui.origamimod.drawing.divisions")));
        input.setMaxLength(4);
        input.setCentered(true);
        halve = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.half"),
                        button -> input.setValue(Integer.toString(grid.divisions() / 2)))
                .pos(LEFT, gridY + pitch).size(48, h).build());
        twice = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.double"),
                        button -> input.setValue(Integer.toString(grid.divisions() * 2)))
                .pos(LEFT + 52, gridY + pitch).size(48, h).build());
        input.setResponder(this::updateGrid);
        input.setValue(Integer.toString(grid.divisions()));
        actions.put(GRID, addRenderableWidget(Button.builder(visibilityLabel(), button -> {
            visible = !visible;
            button.setMessage(visibilityLabel());
        }).pos(LEFT, gridY + 2 * pitch).size(PANEL, h).build()));

        int center = compact ? (CANVAS_LEFT + width) / 2 : width / 2;
        int gap = width < 340 ? 2 : 4;
        int start = Math.max(CANVAS_LEFT + 3, center - (192 + 3 * gap) / 2);
        trial = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.fold.trial"), button -> {
            byte[] data = document.toCp();
            String name = savedName != null ? savedName : getTitle().getString() + ".cp";
            minecraft.gui.setScreen(new DrawingFoldScreen(this, name, data));
        }).pos(start, height - 25).size(54, 20).build());
        trial.active = !document.isEmpty();
        actions.put(TRIAL, trial);
        actions.put(SAVE, addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.save"), button -> {
            String name = trialName != null ? trialName : savedName == null ? "" : savedName.substring(0, savedName.length() - 3);
            minecraft.gui.setScreen(new DrawingSaveScreen(this, name, document.toCp()));
        }).pos(start + 54 + gap, height - 25).size(42, 20).build()));
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.reset"), button -> camera.reset())
                .pos(start + 96 + 2 * gap, height - 25).size(62, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), button -> onClose())
                .pos(start + 158 + 3 * gap, height - 25).size(34, 20).build());
        actions.forEach((action, button) -> {
            if (action.binding != null && !action.binding.isUnbound()) {
                button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(action.binding.getTranslatedKeyMessage()));
            }
        });
    }

    String trialName(String fallbackFileName) {
        return trialName != null ? trialName : fallbackFileName.substring(0, fallbackFileName.length() - 3);
    }

    void setTrialName(String name) {
        trialName = name;
    }

    void saved(String name, byte[] data) {
        trialName = null;
        savedName = name;
        savedData = data;
        draft.saved(name);
        draftError = false;
        if (parent instanceof OrigamiEditorScreen editor) editor.loadCreasePattern(name, data);
    }

    @Override
    protected void setInitialFocus() {
        // Escで復帰したときも分割数欄にキー入力を取られず、すぐにUndoできるようにする。
        clearFocus();
    }

    @Override
    public void tick() {
        super.tick();
        if (++ticks >= 600) {
            ticks = 0;
            try {
                draft.update(minecraft.gameDirectory.toPath().resolve("origami"), document, savedData);
                draftError = false;
            } catch (java.io.IOException e) {
                draftError = true;
                System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING, "Cannot autosave", e);
            }
        }
        trial.active = !document.isEmpty();
    }

    private boolean inCanvas(double x, double y) {
        return x >= CANVAS_LEFT && x < canvasRight && y >= 0 && y < canvasBottom;
    }

    private void action(DrawingAction action, int x, int y, int w, int h) {
        actions.put(action, addRenderableWidget(Button.builder(action.label(), b -> runAction(action))
                .pos(x, y).size(w, h).build()));
    }

    private Component vertexLabel() {
        return Component.translatable("gui.origamimod.drawing.vertices", showVertices ? "ON" : "OFF");
    }

    private void parameter(DrawingAction mode, String text, int y, int fieldX, int offset, int cell, int h) {
        action(mode, canvasRight, y, cell, h);
        var box = addRenderableWidget(new EditBox(font, fieldX, y + offset, cell, h, mode.label()));
        box.setMaxLength(20);
        box.setCentered(true);
        box.setResponder(value -> {
            if (mode == RATIO) ratioText = value;
            else degreeText = value;
            boolean ok = Double.isFinite(DrawingGuides.value(value, mode == RATIO));
            actions.get(mode).active = ok;
            box.setTextColor(ok ? 0xFFE0E0E0 : 0xFFFF5555);
        });
        box.setValue(text);
    }

    private OrigamiVertex splitPoint(AngleBisector.Segment line, double x, double y) {
        if (!actions.get(tool).active) return null;
        var point = tool == INSERT ? DrawingSnap.nearest(x,y,camera,grid,visible,document.vertices()) : null;
        var cursor = point == null ? DrawingSnap.paper(x,y,camera) : point.point();
        return DrawingGuides.splitPoint(line, cursor, tool == RATIO ? DrawingGuides.value(ratioText,true) : Double.NaN);
    }

    private DrawingRays.Stroke suggestionAt(double x, double y) {
        double best = 5;
        DrawingRays.Stroke closest = null;
        for (var s : suggestions) {
            double d = java.awt.geom.Line2D.ptSegDist(
                    DrawingSnap.screen(s.a().x(),camera.left(),camera.size()),
                    DrawingSnap.screen(s.a().y(),camera.top(),camera.size()),
                    DrawingSnap.screen(s.b().x(),camera.left(),camera.size()),
                    DrawingSnap.screen(s.b().y(),camera.top(),camera.size()), x, y);
            if (d < best) {
                best = d;
                closest = s;
            }
        }
        return closest;
    }

    private void cancelAction() {
        suggestions = java.util.List.of();
        erase = null;
        angle.clear();
        rayPress = false;
        anchor = null;
        reference = null;
        source = null;
        single = null;
        document.cancel();
    }

    private boolean transformTool() {
        return tool == MOVE || tool == DUPLICATE || tool == ROTATE;
    }

    private java.util.List<DrawingRays.Stroke> construction(AngleBisector.Segment line, OrigamiVertex cursor, Fold fold) {
        var rays = new DrawingRays(document);
        return tool == EXTEND ? rays.extend(line, cursor) : rays.through(anchor, line, fold);
    }

    private boolean rayTool() {
        return tool == PARALLEL || tool == REFLECT || tool == TRACE;
    }

    private void finishRay(OrigamiVertex end, Fold fold) {
        var rays = new DrawingRays(document);
        document.addStrokes(switch (tool) {
            case PARALLEL -> rays.parallel(anchor, end, fold, grid.divisions());
            case REFLECT -> rays.reflect(anchor, end);
            case TRACE -> rays.trace(anchor, end, fold);
            default -> throw new IllegalStateException();
        });
        cancelAction();
    }

    private void runAction(DrawingAction action) {
        if (action == MOUNTAIN || action == VALLEY) {
            selected = action == MOUNTAIN ? Fold.MOUNTAIN : Fold.VALLEY;
            return;
        }
        cancelAction();
        switch (action) {
            case ALL -> document.selectAll();
            case NONE -> document.selection.clear();
            case DELETE -> document.erase(document.selection);
            default -> tool = action;
        }
    }

    private void updateGrid(String text) {
        valid = grid.update(text);
        halve.active = valid && grid.divisions() % 2 == 0;
        twice.active = valid && grid.divisions() <= DrawingGrid.MAX / 2;
    }

    private Component visibilityLabel() {
        return Component.literal(visible ? I18n.get("gui.origamimod.drawing.on") : I18n.get("gui.origamimod.drawing.off"));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (erase != null) return true;
        if (inCanvas(x, y) && scrollY != 0) {
            camera.zoomAt(x, y, scrollY);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!(getFocused() instanceof EditBox) && event.hasControlDown()
                && (event.key() == GLFW.GLFW_KEY_Z || event.key() == GLFW.GLFW_KEY_Y)) {
            // 未確定の操作中はその操作だけを解除し、直前の確定済みの線を保つ。
            if (erase != null || document.start() != null || angle.active() || anchor != null || source != null) {
                cancelAction();
            } else if (event.key() == GLFW.GLFW_KEY_Z) {
                document.undo();
            } else {
                document.redo();
            }
            return true;
        }
        if (event.isEscape()) {
            if (erase != null || document.start() != null || angle.active() || anchor != null || source != null) {
                cancelAction();
                return true;
            }
            if (!document.selection.isEmpty()) {
                document.selection.clear();
                return true;
            }
        }
        if (!(getFocused() instanceof EditBox) && !event.isEscape()) {
            for (var action : DrawingAction.values()) {
                if (action.binding != null && !action.binding.isUnbound()
                        && (!event.hasControlDown() || action.binding.getKeyModifier() == net.neoforged.neoforge.client.settings.KeyModifier.CONTROL)
                        && action.binding.matches(event) && action.binding.isConflictContextAndModifierActive()) {
                    var button = actions.get(action);
                    if (button.active) button.onPress(event);
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    private DrawingSnap.Target targetAt(double x, double y) {
        if (panning || erase != null || !inCanvas(x, y) || angle.needsLine()) return null;
        if (tool == MIRROR || tool == SELECT || tool == DESELECT || tool == FLIP || (tool == PERP || tool == THROUGH) && anchor != null || tool == EXTEND || tool == DIVIDE || tool == INSERT || tool == RATIO) return null;
        if (anchor != null && (tool == ANGLED || tool == SUGGEST)) return null;
        return DrawingSnap.nearest(x, y, camera, grid, visible && tool != SUGGEST && tool != REMOVE_VERTEX, document.vertices());
    }

    private AngleBisector.Segment lineAt(double x, double y, DrawingSnap.Target point) {
        if (!(tool == BISECT && !angle.needsPoint() || tool == MIRROR || (tool == PERP || tool == THROUGH) && anchor != null || tool == EXTEND || tool == DIVIDE || tool == INSERT || tool == RATIO) || panning || erase != null
                || !inCanvas(x, y)) return null;
        return AngleBisector.nearest(document.segments(), camera, x, y, point);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (erase != null) return true;
        if (!panning && inCanvas(event.x(), event.y())) {
            for (var action : DrawingAction.values()) {
                if (action.binding != null && action.binding.matchesMouse(event)
                        && action.binding.isConflictContextAndModifierActive()) {
                    clearFocus();
                    var button = actions.get(action);
                    if (button.active) button.onPress(event);
                    return true;
                }
            }
        }
        if (!panning && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && inCanvas(event.x(), event.y())) {
            clearFocus();
            cancelAction();
            rightDrag = true;
            erase = new DrawingErase(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && inCanvas(event.x(), event.y())) {
            clearFocus();
            var target = targetAt(event.x(), event.y());
            Fold fold = selected.effective(event.hasControlDown());
            if (panning) return true;
            if (tool == REMOVE_VERTEX) {
                if (target != null) document.removeVertex(target.point());
            } else if (tool == INSERT || tool == RATIO) {
                var line = lineAt(event.x(),event.y(),null);
                document.split(line, splitPoint(line,event.x(),event.y()));
            } else if (tool == ANGLED) {
                if (anchor == null) {
                    if (target != null) anchor = target.point();
                } else {
                    var end = DrawingGuides.angled(document,anchor,DrawingSnap.paper(event.x(),event.y(),camera),
                            DrawingGuides.value(degreeText,false));
                    if (end != null) document.addFold(anchor,end,fold);
                    cancelAction();
                }
            } else if (tool == SUGGEST) {
                var candidate = suggestionAt(event.x(), event.y());
                if (candidate != null) {
                    document.addFold(candidate.a(),candidate.b(),candidate.fold());
                    cancelAction();
                } else if (target != null) {
                    anchor = target.point();
                    suggestions = DrawingGuides.suggest(document,anchor);
                } else cancelAction();
            } else if (tool == DIVIDE) {
                if (actions.get(DIVIDE).active) document.divide(lineAt(event.x(), event.y(), null), divisions);
            } else if (tool == EXTEND || tool == THROUGH) {
                if (tool == THROUGH && anchor == null) {
                    if (target != null) anchor = target.point();
                } else {
                    var line = lineAt(event.x(), event.y(), null);
                    if (line != null) document.addStrokes(construction(line, DrawingSnap.paper(event.x(), event.y(), camera), fold));
                    cancelAction();
                }
            } else if (transformTool()) {
                if (target == null || document.selection.isEmpty()) return true;
                if (anchor == null) anchor = target.point();
                else if (tool == ROTATE && reference == null) {
                    if (!anchor.equals(target.point())) reference = target.point();
                } else {
                    document.applyStrokes(DrawingTransform.transform(document, anchor, reference, target.point()), tool != DUPLICATE);
                    cancelAction();
                }
            } else if (rayTool()) {
                if (anchor == null && target != null) {
                    anchor = target.point();
                    rayPress = true;
                } else if (anchor != null && target != null) {
                    finishRay(target.point(), fold);
                }
            } else if (tool == SELECT || tool == DESELECT || tool == FLIP) {
                rightDrag = false;
                erase = new DrawingErase(event.x(), event.y());
            } else if (tool == PERP || tool == COPY) {
                if (anchor == null) {
                    if (target != null && (tool != COPY || !document.selection.isEmpty())) anchor = target.point();
                } else {
                    if (tool == PERP) {
                        var line = lineAt(event.x(), event.y(), null);
                        var result = line == null ? null : DrawingTransform.perpendicular(anchor, line);
                        if (result != null) document.addFold(result.a(), result.b(), fold);
                    } else if (target != null && !target.point().equals(anchor)) {
                        document.mirror(document.selection, new AngleBisector.Segment(anchor, target.point()));
                    }
                    anchor = null;
                }
            } else if (tool == MIRROR) {
                var line = lineAt(event.x(), event.y(), null);
                if (source == null) {
                    single = new DrawingErase(event.x(), event.y()).targets(document, camera, event.x(), event.y());
                    for (var l : document.lines()) {
                        if (single.get(l.index())) source = new AngleBisector.Segment(l.a(), l.b());
                    }
                } else {
                    if (line != null) document.mirror(single, line);
                    cancelAction();
                }
            } else if (tool == BISECT) {
                var line = lineAt(event.x(), event.y(), target);
                var result = angle.select(line == null && target != null ? target.point() : null, line);
                if (result != null) document.addFold(result.a(), result.b(), fold);
            } else if (target != null) {
                document.select(target.point(), tool == AUX ? Fold.FLAT : fold);
            }
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && inCanvas(event.x(), event.y())) {
            panning = true;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (erase != null) return true;
        if (panning && event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            camera.move(dx, dy);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (rayPress && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            rayPress = false;
            var target = targetAt(event.x(), event.y());
            if (target != null && !target.point().equals(anchor)) {
                finishRay(target.point(), selected.effective(event.hasControlDown()));
            }
            return true;
        }
        if (erase != null && event.button() == (rightDrag ? GLFW.GLFW_MOUSE_BUTTON_RIGHT : GLFW.GLFW_MOUSE_BUTTON_LEFT)) {
            var hits = erase.targets(document, camera, Math.clamp(event.x(), CANVAS_LEFT, canvasRight), Math.clamp(event.y(), 0, canvasBottom));
            if (rightDrag) document.erase(hits);
            else if (tool == SELECT) document.selection.or(hits);
            else if (tool == DESELECT) document.selection.andNot(hits);
            else document.flip(hits);
            erase = null;
            return true;
        }
        if (panning && event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            panning = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        if (Arrays.equals(savedData, document.toCp())) {
            draft.clear();
            minecraft.gui.setScreen(parent);
            return;
        }
        minecraft.gui.setScreen(new ConfirmScreen(
                discard -> {
                    if (discard) draft.clear();
                    minecraft.gui.setScreen(discard ? parent : this);
                },
                Component.translatable("gui.origamimod.drawing.exit"),
                Component.translatable("gui.origamimod.drawing.warning"),
                Component.translatable("gui.origamimod.drawing.discard"), Component.translatable("gui.origamimod.drawing.continue")));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        int size = camera.size();
        int x = camera.left();
        int y = camera.top();
        int step = grid.displayStep(size);


        int infoY = canvasBottom + 5;
        String zoom = camera.percent() + "%";
        graphics.text(font, zoom, width - 6 - font.width(zoom), infoY, 0xFFCCCCCC);
        graphics.text(font, I18n.get("gui.origamimod.drawing.grid"), LEFT, input.getY() + (input.getHeight() - 9) / 2, 0xFFCCCCCC);
        Fold fold = selected.effective(minecraft.hasControlDown());
        var chosen = actions.get(fold == Fold.MOUNTAIN ? MOUNTAIN : VALLEY);
        int underline = chosen.getY() + chosen.getHeight();
        graphics.fill(chosen.getX(), underline, chosen.getX() + 48, underline + 2, fold.color);
        var active = actions.get(tool);
        if (active != null) graphics.fill(active.getX(), active.getY() + active.getHeight(), active.getX() + active.getWidth(), active.getY() + active.getHeight() + 2, 0xFF38E3DD);
        if (tool == AUX) fold = Fold.FLAT;
        String hint;
        if (draftError) hint = I18n.get("gui.origamimod.drawing.autosave_error");
        else if (tool == REMOVE_VERTEX) hint = I18n.get("gui.origamimod.drawing.join_hint");
        else if (tool == SUGGEST) hint = I18n.get("gui.origamimod.drawing." +
                (anchor == null ? "suggest_hint" : suggestions.isEmpty() ? "suggest_none" : "suggest_pick"));
        else if (tool == INSERT || tool == ANGLED || tool == RATIO)
            hint = I18n.get("gui.origamimod.drawing." + tool.name().toLowerCase(Locale.ROOT) + "_hint");
        else if (tool == DIVIDE) hint = I18n.get("gui.origamimod.drawing.divide_hint");
        else if (tool == EXTEND) hint = I18n.get("gui.origamimod.drawing.extend_hint");
        else if (tool == THROUGH) hint = I18n.get("gui.origamimod.drawing." + (anchor == null ? "through_point" : "through_line"));
        else if (transformTool()) hint = I18n.get("gui.origamimod.drawing." + (document.selection.isEmpty() ? "empty"
                : tool == ROTATE ? (anchor == null ? "pivot" : reference == null ? "reference" : "direction")
                : anchor == null ? "base" : "destination"));
        else if (erase != null && rightDrag) hint = I18n.get("gui.origamimod.drawing.erase");
        else if (!valid) hint = I18n.get("gui.origamimod.drawing.range", DrawingGrid.MAX);
        else if (rayTool()) hint = I18n.get(tool == REFLECT
                ? (anchor == null ? "gui.origamimod.drawing.axis_a" : "gui.origamimod.drawing.axis_b")
                : (anchor == null ? "gui.origamimod.drawing.start" : "gui.origamimod.drawing.end"));
        else if (tool == BISECT) hint = I18n.get(angle.hint());
        else if (tool == PERP) hint = I18n.get(anchor == null ? "gui.origamimod.drawing.perp_start" : "gui.origamimod.drawing.perp_end");
        else if (tool == MIRROR) hint = I18n.get(source == null ? "gui.origamimod.drawing.source" : "gui.origamimod.drawing.axis");
        else if (tool == COPY) hint = I18n.get(document.selection.isEmpty() ? "gui.origamimod.drawing.empty" :
                anchor == null ? "gui.origamimod.drawing.axis_a" : "gui.origamimod.drawing.axis_b");
        else if (tool != LINE && tool != AUX || !document.selection.isEmpty()) hint = tool.label().getString() + " (" + document.selection.cardinality() + ")";
        else if (visible && step > 1) hint = I18n.get("gui.origamimod.drawing.step", step);
        else hint = I18n.get(document.start() == null ? "gui.origamimod.drawing.start" : "gui.origamimod.drawing.end");
        int count = document.markers().size();
        String status = !document.checked() ? I18n.get("gui.origamimod.drawing.interrupted") : I18n.get("gui.origamimod.drawing.conflicts", count);
        int statusColor = !document.checked() ? 0xFFFFCC68 : count == 0 ? 0xFF89EF9D : 0xFFFF9885;
        int infoX = CANVAS_LEFT + 5;
        int statusX = width - 14 - font.width(zoom) - font.width(status);
        int room = statusX - infoX - 5;
        String instruction = font.width(hint) <= room ? hint : font.plainSubstrByWidth(hint, room - font.width("…")) + "…";
        graphics.text(font, instruction, infoX, infoY, 0xFFFFFFFF);
        graphics.text(font, status, statusX, infoY, statusColor);
        if (mouseX >= infoX && mouseX < statusX && mouseY >= canvasBottom && mouseY < infoY + 11 && !instruction.equals(hint)) {
            graphics.setTooltipForNextFrame(Component.literal(hint), mouseX, mouseY);
        }
        if (mouseX >= statusX && mouseX < statusX + font.width(status) && mouseY >= canvasBottom && mouseY < infoY + 11) {
            graphics.setTooltipForNextFrame(Component.translatable("gui.origamimod.drawing.check_hint"),
                    mouseX, mouseY);
        }

        var window = minecraft.getWindow();
        double cursorX = minecraft.mouseHandler.getScaledXPos(window);
        double cursorY = minecraft.mouseHandler.getScaledYPos(window);
        DrawingSnap.Target target = targetAt(cursorX, cursorY);
        var hover = lineAt(cursorX, cursorY, target);
        if (hover != null) target = null;
        if (target != null) {
            String point = I18n.get(target.vertex() ? "gui.origamimod.drawing.vertex" : "gui.origamimod.drawing.grid_point");
            String coords = String.format(Locale.ROOT, "X %.2f  Y %.2f", target.point().x(), target.point().y());
            int free = room - font.width(hint) - 12;
            if (font.width(point + "  " + coords) <= free) coords = point + "  " + coords;
            if (font.width(coords) <= free) graphics.text(font, coords, statusX - 10 - font.width(coords), infoY, 0xFFCCCCCC);
        }

        graphics.enableScissor(CANVAS_LEFT, 0, canvasRight, canvasBottom);
        graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF161616);
        graphics.fill(x, y, x + size, y + size, 0xFFFFFFFF);
        if (visible) {
            drawGrid(graphics, x, y, size, step);
        }
        double endX = Math.clamp(cursorX, CANVAS_LEFT, canvasRight);
        double endY = Math.clamp(cursorY, 0, canvasBottom);
        var hits = erase == null ? null : erase.targets(document, camera, endX, endY);
        for (var line : document.lines()) {
            boolean deleting = hits != null && hits.get(line.index());
            drawLine(graphics, line.a(), line.b(), deleting ? 0xFFFF8800 : document.selection.get(line.index()) ? 0xFF00AC48 : line.fold().color);
        }
        if (showVertices || tool == REMOVE_VERTEX) {
            for (var v : document.vertices()) {
                int px = (int)Math.round(DrawingSnap.screen(v.x(),x,size));
                int py = (int)Math.round(DrawingSnap.screen(v.y(),y,size));
                graphics.fill(px-1,py-1,px+1,py+1,0xFF31364A);
            }
        }
        if (tool == REMOVE_VERTEX && target != null) {
            var join = document.joinAt(target.point());
            if (join != null) drawLine(graphics, join.a(), join.b(), 0xFF00AC48);
        }
        drawViolations(graphics, cursorX, cursorY);
        if ((tool == ANGLED || tool == SUGGEST) && anchor != null) {
            int px = (int)Math.round(DrawingSnap.screen(anchor.x(),x,size));
            int py = (int)Math.round(DrawingSnap.screen(anchor.y(),y,size));
            graphics.fill(px-2,py-2,px+2,py+2,0xFFAA00CC);
        }
        if (tool == SUGGEST && anchor != null) {
            var highlighted = suggestionAt(cursorX,cursorY);
            for (var s : suggestions)
                drawLine(graphics,s.a(),s.b(),s == highlighted ? s.fold().color : 0xFF00AA83);
        }
        if (tool == ANGLED && anchor != null && inCanvas(cursorX,cursorY)) {
            var end = DrawingGuides.angled(document,anchor,DrawingSnap.paper(cursorX,cursorY,camera),
                    DrawingGuides.value(degreeText,false));
            if (end != null) drawLine(graphics,anchor,end,fold.color);
        }
        if (rayTool() && anchor != null && inCanvas(cursorX, cursorY)) {
            var end = target == null ? DrawingSnap.paper(cursorX, cursorY, camera) : target.point();
            drawLine(graphics, anchor, end, 0xFFBB00CC);
        }
        if (transformTool() && anchor != null) {
            if (reference != null) drawLine(graphics, anchor, reference, 0xFFBB00CC);
            if (target != null) {
                drawLine(graphics, anchor, target.point(), 0xFFBB00CC);
                if (tool != ROTATE || reference != null) {
                    for (var stroke : DrawingTransform.transform(document, anchor, reference, target.point())) {
                        drawLine(graphics, stroke.a(), stroke.b(), 0xFFAA44DD);
                    }
                }
            }
        }
        if (tool == MIRROR || tool == PERP || tool == COPY || tool == THROUGH || tool == EXTEND || tool == DIVIDE || tool == INSERT || tool == RATIO) {
            if (hover != null && (tool == EXTEND || tool == THROUGH)) {
                for (var stroke : construction(hover, DrawingSnap.paper(cursorX, cursorY, camera), fold)) {
                    drawLine(graphics, stroke.a(), stroke.b(), stroke.fold().color);
                }
            }
            if (source != null) drawLine(graphics, source.a(), source.b(), 0xFF00AC48);
            if (hover != null) drawLine(graphics, hover.a(), hover.b(), 0xFF00AC48);
            if ((tool == INSERT || tool == RATIO) && hover != null) {
                var point = splitPoint(hover,cursorX,cursorY);
                if (point != null) {
                    int px = (int)Math.round(DrawingSnap.screen(point.x(),x,size));
                    int py = (int)Math.round(DrawingSnap.screen(point.y(),y,size));
                    graphics.fill(px-2,py-2,px+2,py+2,0xFFAA00CC);
                }
            }
            if (tool == DIVIDE && hover != null && actions.get(DIVIDE).active) {
                for (int i = 1; i < divisions; i++) {
                    double t = (double) i / divisions;
                    double vx = hover.a().x() + (hover.b().x() - hover.a().x()) * t;
                    double vy = hover.a().y() + (hover.b().y() - hover.a().y()) * t;
                    int px = (int) Math.round(DrawingSnap.screen(vx, x, size));
                    int py = (int) Math.round(DrawingSnap.screen(vy, y, size));
                    graphics.fill(px - 1, py - 1, px + 2, py + 2, 0xFFBB00CC);
                }
            }
            if (source != null && hover != null) {
                var reflected = DrawingTransform.mirror(source, hover);
                if (reflected != null) drawLine(graphics, reflected.a(), reflected.b(), 0xFFAA44DD);
            }
            if (anchor != null) {
                int px = (int) Math.round(DrawingSnap.screen(anchor.x(), x, size));
                int py = (int) Math.round(DrawingSnap.screen(anchor.y(), y, size));
                graphics.fill(px - 2, py - 2, px + 2, py + 2, 0xFFBB00CC);
                if (tool == COPY && target != null) {
                    drawLine(graphics, anchor, target.point(), 0xFFBB00CC);
                    var axis = new AngleBisector.Segment(anchor, target.point());
                    for (var l : document.lines()) {
                        if (!document.selection.get(l.index())) continue;
                        var reflected = DrawingTransform.mirror(new AngleBisector.Segment(l.a(), l.b()), axis);
                        if (reflected != null) drawLine(graphics, reflected.a(), reflected.b(), 0xFFAA44DD);
                    }
                }
                if (tool == PERP && hover != null) {
                    var foot = DrawingTransform.perpendicular(anchor, hover);
                    if (foot != null) drawLine(graphics, anchor, foot.b(), fold.color);
                }
            }
        }
        if (tool == BISECT) {
            for (var side : angle.sides()) {
                drawLine(graphics, side.a(), side.b(), 0xFF00A347);
            }
            if (hover != null) {
                drawLine(graphics, hover.a(), hover.b(), 0xFF00CC44);
                var preview = angle.preview(hover);
                if (preview != null) drawLine(graphics, preview.a(), preview.b(), fold.color);
            }
            for (var point : angle.points()) {
                int px = (int) Math.round(DrawingSnap.screen(point.x(), x, size));
                int py = (int) Math.round(DrawingSnap.screen(point.y(), y, size));
                graphics.fill(px - 2, py - 2, px + 2, py + 2, 0xFFFF3030);
            }
        }
        if (erase != null && erase.isBox(endX, endY)) {
            int left = (int) Math.floor(Math.min(erase.x(), endX));
            int top = (int) Math.floor(Math.min(erase.y(), endY));
            int right = (int) Math.ceil(Math.max(erase.x(), endX));
            int bottom = (int) Math.ceil(Math.max(erase.y(), endY));
            graphics.fill(left, top, right, bottom, 0x30FF9900);
            graphics.outline(left, top, Math.max(1, right - left), Math.max(1, bottom - top), 0xFFFF8800);
        }
        if (document.start() != null) {
            var start = document.start();
            if (!panning && inCanvas(cursorX, cursorY)) {
                OrigamiVertex end = target != null ? target.point() : DrawingSnap.paper(cursorX, cursorY, camera);
                drawLine(graphics, start, end, fold.color);
            }
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate((float) DrawingSnap.screen(start.x(), x, size),
                    (float) DrawingSnap.screen(start.y(), y, size));
            graphics.fill(-2, -2, 2, 2, fold.color);
            pose.popMatrix();
        }
        if (target != null) {
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate((float) DrawingSnap.screen(target.point().x(), x, size),
                    (float) DrawingSnap.screen(target.point().y(), y, size));
            graphics.fill(-3, -3, 3, 3, 0xFF153746);
            graphics.fill(-2, -2, 2, 2, target.vertex() ? 0xFFFFB443 : 0xFF38E3DD);
            graphics.fill(-1, -1, 1, 1, 0xFFFFFFFF);
            pose.popMatrix();
        }
        graphics.disableScissor();
    }

    private void drawViolations(GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        FoldabilityMarker hovered = null;
        double nearest = 6;
        var pose = graphics.pose();
        for (var marker : document.markers()) {
            double x = DrawingSnap.screen(marker.x(), camera.left(), camera.size());
            double y = DrawingSnap.screen(marker.y(), camera.top(), camera.size());
            if (x < CANVAS_LEFT - 8 || x > canvasRight + 8 || y < -8 || y > canvasBottom + 8) continue;
            pose.pushMatrix();
            pose.translate((float) x, (float) y);
            pose.scale(0.5f);
            for (var bar : marker.bars()) {
                graphics.fill(bar.x(), bar.y(), bar.right(), bar.bottom(), marker.color());
            }
            pose.popMatrix();
            double distance = Math.hypot(x - mouseX, y - mouseY);
            if (distance < nearest) {
                nearest = distance;
                hovered = marker;
            }
        }
        if (hovered != null && inCanvas(mouseX, mouseY) && erase == null && !panning
                && document.start() == null && !angle.active()) {
            graphics.setTooltipForNextFrame(Component.translatable(hovered.reason()), (int) mouseX, (int) mouseY);
        }
    }

    private void drawLine(GuiGraphicsExtractor graphics, OrigamiVertex a, OrigamiVertex b, int color) {
        int size = camera.size();
        double x = DrawingSnap.screen(a.x(), camera.left(), size);
        double y = DrawingSnap.screen(a.y(), camera.top(), size);
        double dx = DrawingSnap.screen(b.x(), camera.left(), size) - x;
        double dy = DrawingSnap.screen(b.y(), camera.top(), size) - y;
        if (dx == 0 && dy == 0) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.rotate((float) Math.atan2(dy, dx));
        pose.scale((float) Math.hypot(dx, dy), 0.5f);
        graphics.fill(0, -1, 1, 1, color);
        pose.popMatrix();
    }

    private void drawGrid(GuiGraphicsExtractor graphics, int x, int y, int size, int step) {
        int units = grid.unitsPerGui();
        int extent = size * units;
        int halfWidth = units / 2;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(1.0f / units);
        for (int i = step; i < grid.divisions(); i += step) {
            int center = grid.lineCenter(i, size);
            graphics.fill(center - halfWidth, 0, center + halfWidth, extent, 0xFFD5D9DD);
            graphics.fill(0, center - halfWidth, extent, center + halfWidth, 0xFFD5D9DD);
        }
        pose.popMatrix();
    }
}
