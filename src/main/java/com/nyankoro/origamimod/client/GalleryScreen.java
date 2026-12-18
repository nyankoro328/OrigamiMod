package com.nyankoro.origamimod.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import static com.nyankoro.origamimod.client.BundledPatterns.PATTERNS;

final class GalleryScreen extends OrigamiScreen {
    private final OrigamiEditorScreen parent;
    private int page;

    GalleryScreen(OrigamiEditorScreen parent) {
        super(Component.translatable("gui.origamimod.work.gallery"));
        this.parent = parent;
    }

    @Override protected void init() {
        int rows = Math.max(1, (height - 70) / 24);
        int last = Math.max(0, (PATTERNS.size() - 1) / rows);
        page = Math.min(page, last);
        int w = Math.min(360, width - 24);
        int x = (width - w) / 2;
        for (int row = 0; row < rows && page * rows + row < PATTERNS.size(); row++) {
            var pattern = PATTERNS.get(page * rows + row);
            var work = pattern.work();
            var label = Component.literal(work.title());
            if (!work.author().isEmpty()) {
                label.append("   ").append(Component.translatable("gui.origamimod.work.author", work.author()));
            }
            int y = 32 + row * 24;
            int labelWidth = w;
            if (!work.links().isEmpty()) {
                labelWidth -= 96;
                addRenderableWidget(WorkLinksScreen.button(this, work, x + labelWidth + 4, y, 92));
            }
            if (!pattern.photos().isEmpty()) {
                labelWidth -= 64;
                addRenderableWidget(Button.builder(FinishedScreen.label("photos", pattern.photos().size()),
                        b -> minecraft.gui.setScreen(new PhotoScreen(this, pattern)))
                        .pos(x + labelWidth + 4, y).size(60, 20).build());
            }
            addRenderableWidget(Button.builder(label, b -> {
                parent.loadCreasePattern(pattern.file(), pattern.data().clone());
                onClose();
            }).pos(x, y).size(labelWidth, 20).tooltip(Tooltip.create(label)).build());
        }
        int y = height - 30;
        int middle = width / 2;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); })
                .pos(middle - 114, y).size(48, 20).build()).active = page > 0;
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .pos(middle - 62, y).size(124, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); })
                .pos(middle + 66, y).size(48, 20).build()).active = page < last;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        super.extractBackground(g, mx, my, tick);
        g.text(font, title, (width - font.width(title)) / 2, 12, 0xFFFFFFFF);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
