package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiAppearance;
import com.nyankoro.origamimod.origami.OrigamiFoldResult;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.awt.Color;
import java.util.List;

final class OrigamiColorScreen extends Screen {
    private static final int[] PRESETS = {
            0xFFFFFFFF, 0xFFF5F5F5, 0xFFAAAAAA, 0xFF555555, 0xFF202020, 0xFF000000,
            0xFF88573A, 0xFFE05A5A, 0xFFFF9F43, 0xFFFFC857,
            0xFFFFFF55, 0xFFADDC59, 0xFF63B66C, 0xFF23967C, 0xFF62D0E8,
            0xFF4EA5D9, 0xFF2954AB, 0xFF9B72CF, 0xFFD84CB5, 0xFFFF8FB1
    };
    private static final String[] PARTS = {"front", "back", "edge"};
    private final OrigamiSettingsScreen parent;
    private final OrigamiFoldResult front, back;
    private final double zoom;
    private final int angle;
    private final ColorSelection[] colors;
    private final EditBox[] fields = new EditBox[4];
    private final Button[] tabs = new Button[3];
    private List<OrigamiPreviewRasterizer.Span> spans;
    private int active, x, w, top, h, paletteWidth, presetTop, previewWidth, previewHeight;
    private boolean showBack, updating, dirty = true;
    private Button done;
    private enum Drag { PALETTE, BRIGHTNESS }
    private Drag dragging;

    OrigamiColorScreen(OrigamiSettingsScreen parent, OrigamiAppearance appearance, OrigamiFoldResult front,
                       OrigamiFoldResult back, double zoom, int angle, boolean showBack) {
        super(Component.translatable("gui.origamimod.colors.title"));
        this.parent = parent;
        this.front = front;
        this.back = back;
        this.zoom = zoom;
        this.angle = angle;
        this.showBack = showBack;
        colors = new ColorSelection[]{new ColorSelection(appearance.frontColor()),
                new ColorSelection(appearance.backColor()), new ColorSelection(appearance.edgeColor())};
    }

    private OrigamiAppearance appearance() {
        return new OrigamiAppearance(colors[0].rgb(), colors[1].rgb(), colors[2].rgb());
    }

    private Component sideLabel() {
        return Component.translatable(showBack ? "gui.origamimod.settings.show_back" : "gui.origamimod.settings.show_front");
    }

    @Override protected void init() {
        dragging = null;
        dirty = true;
        w = Math.clamp(width / 2, 170, 310);
        x = width - w - 10;
        top = 39;
        int bottom = height - 28;
        h = Math.min(230, bottom - top - 78);
        paletteWidth = w - 22;
        presetTop = top + h + 36;
        previewWidth = x - 20;
        previewHeight = bottom - top - 8;
        for (int i = 0; i < tabs.length; i++) {
            int part = i;
            tabs[i] = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.settings." + PARTS[i]),
                    b -> { active = part; sync(-1); })
                    .pos(x + i * w / 3, 8).size((i + 1) * w / 3 - i * w / 3 - 2, 19).build());
        }
        int inputY = top + h + 13;
        int hexWidth = 62;
        for (int i = 0; i < fields.length; i++) {
            int field = i;
            int left = i == 0 ? 0 : hexWidth + (i - 1) * (w - hexWidth) / 3;
            int right = i == 0 ? hexWidth : hexWidth + i * (w - hexWidth) / 3;
            var label = Component.literal(i == 0 ? "#RRGGBB" : "RGB".substring(i - 1, i));
            EditBox box = new EditBox(font, x + left, inputY, right - left - 3, 18, label);
            box.setCentered(true);
            box.setMaxLength(i == 0 ? 7 : 3);
            box.setResponder(value -> input(field));
            fields[i] = addRenderableWidget(box);
        }
        addRenderableWidget(Button.builder(sideLabel(), b -> {
            showBack = !showBack;
            b.setMessage(sideLabel());
            dirty = true;
        }).pos(10, bottom).size(previewWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(x, bottom).size(w / 2 - 2, 20).build());
        done = addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            parent.setAppearance(appearance());
            onClose();
        }).pos(x + w / 2 + 2, bottom).size(w - w / 2 - 2, 20).build());
        sync(-1);
    }

    private void input(int field) {
        if (updating) return;
        int rgb = 0;
        boolean valid = true;
        for (int i = 0; i < fields.length; i++) {
            if ((field == 0) != (i == 0)) continue;
            String value = fields[i].getValue();
            boolean ok = i == 0 ? value.matches("#?[0-9a-fA-F]{6}")
                    : value.matches("[0-9]{1,3}") && Integer.parseInt(value) <= 255;
            fields[i].setTextColor(ok ? 0xFFFFFFFF : 0xFFFF7777);
            valid &= ok;
            if (ok) rgb = i == 0 ? Integer.parseInt(value.replace("#", ""), 16)
                    : (rgb << 8) | Integer.parseInt(value);
        }
        done.active = valid;
        if (!valid) return;
        colors[active].setRgb(rgb);
        sync(field);
    }

    private void sync(int keep) {
        updating = true;
        var color = colors[active];
        for (int i = 0; i < fields.length; i++) {
            if (i != keep) fields[i].setValue(i == 0 ? color.hex() : Integer.toString(color.channel(i - 1)));
            fields[i].setTextColor(0xFFFFFFFF);
        }
        for (int i = 0; i < tabs.length; i++) tabs[i].active = i != active;
        updating = false;
        done.active = true;
        dirty = true;
    }

    private void pick(double mx, double my) {
        var c = colors[active];
        float y = (float) (my - top) / (h - 1);
        if (dragging == Drag.PALETTE) {
            c.setHsv((float) (mx - x) / (paletteWidth - 1), 1 - y, c.brightness());
        } else {
            c.setHsv(c.hue(), c.saturation(), 1 - y);
        }
        sync(-1);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (e.button() == 0 && e.x() >= x && e.x() < x + w) {
            if (e.y() >= top && e.y() < top + h) {
                if (e.x() >= x + paletteWidth && e.x() < x + w - 16) return false;
                dragging = e.x() < x + paletteWidth ? Drag.PALETTE : Drag.BRIGHTNESS;
                clearFocus();
                pick(e.x(), e.y());
                return true;
            }
            if (e.y() >= presetTop && e.y() < presetTop + 34) {
                int i = ((int) e.x() - x) * 10 / w + ((int) e.y() - presetTop) / 17 * 10;
                colors[active].setRgb(PRESETS[i]);
                clearFocus();
                sync(-1);
                return true;
            }
        }
        return super.mouseClicked(e, twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(e, dx, dy);
        pick(e.x(), e.y());
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        dragging = null;
        return super.mouseReleased(e);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        super.extractBackground(g, mx, my, tick);
        if (dirty) {
            spans = OrigamiPreviewRasterizer.rasterize(showBack ? back : front, previewWidth, previewHeight,
                    zoom, angle, appearance(), showBack);
            dirty = false;
        }
        g.text(font, title, 10, 13, 0xFFFFFFFF);
        g.fill(10, top, 10 + previewWidth, top + previewHeight, 0xFFF4F4F4);
        for (var span : spans) {
            g.fill(10 + span.xStart(), top + span.y(), 11 + span.xEnd(), top + span.y() + 1, span.color());
        }
        for (int i = 0; i < tabs.length; i++) {
            int left = tabs[i].getX();
            if (active == i) g.fill(left - 1, 28, left + tabs[i].getWidth() + 1, 36, 0xFFFFFFFF);
            g.fill(left, 29, left + tabs[i].getWidth(), 35, colors[i].rgb());
        }
        var c = colors[active];
        for (int i = 0; i < paletteWidth; i++) {
            int hue = Color.HSBtoRGB(i / (float) (paletteWidth - 1), 1, 1);
            g.fillGradient(x + i, top, x + i + 1, top + h, hue, 0xFFFFFFFF);
        }
        int bar = x + w - 16;
        g.fillGradient(bar, top, x + w, top + h, Color.HSBtoRGB(c.hue(), c.saturation(), 1), 0xFF000000);
        int px = x + Math.round(c.hue() * (paletteWidth - 1));
        int py = top + Math.round((1 - c.saturation()) * (h - 1));
        g.outline(px - 3, py - 3, 7, 7, 0xFF000000);
        g.outline(px - 2, py - 2, 5, 5, 0xFFFFFFFF);
        int valueY = top + Math.round((1 - c.brightness()) * (h - 1));
        g.outline(bar - 2, valueY - 2, 20, 5, 0xFF000000);
        g.outline(bar - 1, valueY - 1, 18, 3, 0xFFFFFFFF);
        for (int i = 0; i < fields.length; i++) {
            g.text(font, i == 0 ? "HEX" : "RGB".substring(i - 1, i), fields[i].getX(), top + h + 4, 0xFFEEEEEE);
        }
        for (int i = 0; i < PRESETS.length; i++) {
            int left = x + (i % 10 * w + 9) / 10;
            int right = x + ((i % 10 + 1) * w + 9) / 10;
            int y = presetTop + i / 10 * 17;
            g.fill(left + 1, y + 1, right - 1, y + 16, PRESETS[i]);
            if (mx >= left && mx < right && my >= y && my < y + 17) {
                g.outline(left, y, right - left, 17, 0xFFFFFFFF);
                g.setTooltipForNextFrame(Component.literal(String.format("#%06X", PRESETS[i] & 0xFFFFFF)), mx, my);
            }
        }
    }
}
