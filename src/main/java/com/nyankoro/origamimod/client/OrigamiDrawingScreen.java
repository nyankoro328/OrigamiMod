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
    private boolean angleMode;
    private Fold selected = Fold.MOUNTAIN;
    private boolean visible = true;
    private boolean valid = true;
    private EditBox input;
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
        camera.resize(CANVAS_LEFT, width, height);
        panning = false;
        erase = null;
        input = addRenderableWidget(new EditBox(font, LEFT + 40, 30, PANEL - 40, 20,
                Component.translatable("gui.origamimod.drawing.divisions")));
        input.setMaxLength(4);
        input.setCentered(true);
        halve = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.half"),
                        button -> input.setValue(Integer.toString(grid.divisions() / 2)))
                .pos(LEFT, 54).size(48, 20).build());
        twice = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.double"),
                        button -> input.setValue(Integer.toString(grid.divisions() * 2)))
                .pos(LEFT + 52, 54).size(48, 20).build());
        input.setResponder(this::updateGrid);
        input.setValue(Integer.toString(grid.divisions()));

        addRenderableWidget(Button.builder(visibilityLabel(), button -> {
            visible = !visible;
            button.setMessage(visibilityLabel());
        }).pos(LEFT, 78).size(PANEL, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.mountain"), button -> selected = Fold.MOUNTAIN)
                .pos(LEFT, 102).size(48, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.valley"), button -> selected = Fold.VALLEY)
                .pos(LEFT + 52, 102).size(48, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.line"), button -> switchTool(false))
                .pos(LEFT, 126).size(38, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.bisect"), button -> switchTool(true))
                .pos(LEFT + 42, 126).size(58, 20).build());
        trial = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.fold.trial"), button -> {
            byte[] data = document.toCp();
            String name = savedName != null ? savedName : getTitle().getString() + ".cp";
            minecraft.gui.setScreen(new DrawingFoldScreen(this, name, data));
        }).pos(LEFT, height - 54).size(54, 20).build());
        trial.active = !document.isEmpty();
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.save"), button -> {
            String name = trialName != null ? trialName : savedName == null ? "" : savedName.substring(0, savedName.length() - 3);
            minecraft.gui.setScreen(new DrawingSaveScreen(this, name, document.toCp()));
        }).pos(LEFT + 58, height - 54).size(42, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.reset"), button -> camera.reset())
                .pos(LEFT, height - 30).size(62, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), button -> onClose())
                .pos(LEFT + 66, height - 30).size(34, 20).build());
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
        trial.active = !document.isEmpty();
    }

    private void switchTool(boolean bisect) {
        angleMode = bisect;
        angle.clear();
        document.cancel();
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
        if (x >= CANVAS_LEFT && scrollY != 0) {
            camera.zoomAt(x, y, scrollY);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!input.isFocused() && event.hasControlDown()
                && (event.key() == GLFW.GLFW_KEY_Z || event.key() == GLFW.GLFW_KEY_Y)) {
            // 未確定の操作中はその操作だけを解除し、直前の確定済みの線を保つ。
            if (erase != null || document.start() != null || angle.active()) {
                erase = null;
                angle.clear();
                document.cancel();
            } else if (event.key() == GLFW.GLFW_KEY_Z) {
                document.undo();
            } else {
                document.redo();
            }
            return true;
        }
        if (event.isEscape() && erase != null) {
            erase = null;
            return true;
        }
        if (event.isEscape() && (document.start() != null || angle.active())) {
            angle.clear();
            document.cancel();
            return true;
        }
        return super.keyPressed(event);
    }

    private DrawingSnap.Target targetAt(double x, double y) {
        if (panning || erase != null || x < CANVAS_LEFT || angle.needsLine()) return null;
        return DrawingSnap.nearest(x, y, camera, grid, visible, document.vertices());
    }

    private AngleBisector.Segment lineAt(double x, double y, DrawingSnap.Target point) {
        if (!angleMode || angle.needsPoint() || panning || erase != null
                || x < CANVAS_LEFT) return null;
        return AngleBisector.nearest(document.segments(), camera, x, y, point);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (erase != null) return true;
        if (!panning && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && event.x() >= CANVAS_LEFT) {
            clearFocus();
            document.cancel();
            angle.clear();
            erase = new DrawingErase(event.x(), event.y());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.x() >= CANVAS_LEFT) {
            clearFocus();
            var target = targetAt(event.x(), event.y());
            Fold fold = selected.effective(event.hasControlDown());
            if (angleMode && !panning) {
                var line = lineAt(event.x(), event.y(), target);
                var result = angle.select(line == null && target != null ? target.point() : null, line);
                if (result != null) document.addFold(result.a(), result.b(), fold);
            } else if (target != null) {
                document.select(target.point(), fold);
            }
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && event.x() >= CANVAS_LEFT) {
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
        if (erase != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            document.erase(erase.targets(document, camera, Math.max(CANVAS_LEFT, event.x()), event.y()));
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
        if (savedData == null ? document.isEmpty() : Arrays.equals(savedData, document.toCp())) {
            minecraft.gui.setScreen(parent);
            return;
        }
        minecraft.gui.setScreen(new ConfirmScreen(
                discard -> minecraft.gui.setScreen(discard ? parent : this),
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

        graphics.text(font, title, LEFT, 12, 0xFFFFFFFF);
        String zoom = camera.percent() + "%";
        graphics.text(font, zoom, CANVAS_LEFT - font.width(zoom), 12, 0xFFCCCCCC);
        graphics.text(font, I18n.get("gui.origamimod.drawing.grid"), LEFT, 36, 0xFFCCCCCC);
        Fold fold = selected.effective(minecraft.hasControlDown());
        int activeX = fold == Fold.MOUNTAIN ? LEFT : LEFT + 52;
        graphics.fill(activeX, 122, activeX + 48, 124, fold.color);
        graphics.fill(angleMode ? LEFT + 42 : LEFT, 146, angleMode ? CANVAS_LEFT : LEFT + 38, 148, 0xFF38E3DD);
        if (erase != null) {
            graphics.text(font, I18n.get("gui.origamimod.drawing.erase"), LEFT, 151, 0xFFFFBB66);
        } else if (!valid) {
            graphics.text(font, I18n.get("gui.origamimod.drawing.range", DrawingGrid.MAX), LEFT, 151, 0xFFFF8888);
        } else if (angleMode) {
            graphics.text(font, Component.translatable(angle.hint()), LEFT, 151, 0xFFFFFFFF);
        } else if (visible && step > 1) {
            graphics.text(font, I18n.get("gui.origamimod.drawing.step", step), LEFT, 151, 0xFFCCCCCC);
        } else {
            graphics.text(font, document.start() == null ? I18n.get("gui.origamimod.drawing.start") : I18n.get("gui.origamimod.drawing.end"), LEFT, 151, 0xFFFFFFFF);
        }

        int count = document.markers().size();
        String status = !document.checked() ? I18n.get("gui.origamimod.drawing.interrupted") : I18n.get("gui.origamimod.drawing.conflicts", count);
        int statusColor = !document.checked() ? 0xFFFFCC68 : count == 0 ? 0xFF89EF9D : 0xFFFF9885;
        graphics.text(font, status, LEFT, 167, statusColor);
        if (mouseX >= LEFT && mouseX < CANVAS_LEFT && mouseY >= 165 && mouseY < 179) {
            graphics.setTooltipForNextFrame(Component.translatable("gui.origamimod.drawing.check_hint"),
                    mouseX, mouseY);
        }

        var window = minecraft.getWindow();
        double cursorX = minecraft.mouseHandler.getScaledXPos(window);
        double cursorY = minecraft.mouseHandler.getScaledYPos(window);
        DrawingSnap.Target target = targetAt(cursorX, cursorY);
        var hover = lineAt(cursorX, cursorY, target);
        if (hover != null) target = null;
        if (target != null && height >= 260) {
            graphics.text(font, String.format(Locale.ROOT, "X: %.2f", target.point().x()), LEFT, 183, 0xFFFFFFFF);
            graphics.text(font, String.format(Locale.ROOT, "Y: %.2f", target.point().y()), LEFT, 194, 0xFFFFFFFF);
            if (height >= 272) {
                graphics.text(font, target.vertex() ? I18n.get("gui.origamimod.drawing.vertex") : I18n.get("gui.origamimod.drawing.grid_point"), LEFT, 205, 0xFFFFFFFF);
            }
        }

        graphics.enableScissor(CANVAS_LEFT, 0, width, height);
        graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF161616);
        graphics.fill(x, y, x + size, y + size, 0xFFFFFFFF);
        if (visible) {
            drawGrid(graphics, x, y, size, step);
        }
        double endX = Math.max(CANVAS_LEFT, cursorX);
        var hits = erase == null ? null : erase.targets(document, camera, endX, cursorY);
        for (var line : document.lines()) {
            boolean deleting = hits != null && hits.get(line.index());
            drawLine(graphics, line.a(), line.b(), deleting ? 0xFFFF8800 : line.fold().color);
        }
        drawViolations(graphics, cursorX, cursorY);
        if (angleMode) {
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
        if (erase != null && erase.isBox(endX, cursorY)) {
            int left = (int) Math.floor(Math.min(erase.x(), endX));
            int top = (int) Math.floor(Math.min(erase.y(), cursorY));
            int right = (int) Math.ceil(Math.max(erase.x(), endX));
            int bottom = (int) Math.ceil(Math.max(erase.y(), cursorY));
            graphics.fill(left, top, right, bottom, 0x30FF9900);
            graphics.outline(left, top, Math.max(1, right - left), Math.max(1, bottom - top), 0xFFFF8800);
        }
        if (document.start() != null) {
            var start = document.start();
            if (!panning && cursorX >= CANVAS_LEFT) {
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
            if (x < CANVAS_LEFT - 8 || x > width + 8 || y < -8 || y > height + 8) continue;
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
        if (hovered != null && mouseX >= CANVAS_LEFT && erase == null && !panning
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
