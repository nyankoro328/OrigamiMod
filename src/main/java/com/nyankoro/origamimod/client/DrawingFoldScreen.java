package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.CpLoader;
import com.nyankoro.origamimod.origami.OrieditaAdapter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;

import java.io.ByteArrayInputStream;

final class DrawingFoldScreen extends Screen {
    private final OrigamiDrawingScreen parent;
    private final String name;
    private final byte[] data;
    private Thread worker;
    private String error;

    DrawingFoldScreen(OrigamiDrawingScreen parent, String name, byte[] data) {
        super(Component.translatable("gui.origamimod.fold.trial"));
        this.parent = parent;
        this.name = name;
        this.data = data;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.back"), b -> onClose())
                .pos(width / 2 - 60, height / 2 + 15).size(120, 20).build());
        if (worker == null) {
            worker = Thread.ofVirtual().name("origami-preview").start(this::fold);
        }
    }

    private void fold() {
        try {
            var loaded = CpLoader.loadForFolding(new ByteArrayInputStream(data));
            if (loaded.selectedConnectedLineCount() != loaded.rawLineCount()) {
                screenExecutor.execute(() -> error = I18n.get("gui.origamimod.fold.disconnected"));
                return;
            }
            var front = OrieditaAdapter.foldFront(loaded);
            if (Thread.currentThread().isInterrupted()) return;
            var back = OrieditaAdapter.foldBack(new ByteArrayInputStream(data));
            if (front.faces().isEmpty() || back.faces().isEmpty()) {
                throw new IllegalStateException("Empty folded preview");
            }
            // 画面を離れた後に計算が完了しても、編集中の画面を切り替えない。
            screenExecutor.execute(() -> minecraft.gui.setScreen(
                    new OrigamiSettingsScreen(parent, name, data, front, back)));
        } catch (Exception e) {
            if (!(e instanceof InterruptedException)) {
                OrigamiMod.LOGGER.error("Failed to fold drawing", e);
            }
            screenExecutor.execute(() -> error = I18n.get("gui.origamimod.fold.failed"));
        }
    }

    @Override
    public void removed() {
        if (worker != null) worker.interrupt();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        graphics.centeredText(font, error != null ? error : I18n.get("gui.origamimod.fold.progress"),
                width / 2, height / 2 - 20, error != null ? 0xFFFF9999 : 0xFFFFFFFF);
    }
}
