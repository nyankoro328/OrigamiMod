package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.FoldSearch;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;

final class DrawingFoldScreen extends OrigamiScreen {
    static final FoldSearch SEARCH = new FoldSearch();
    private static final String PREFIX = "gui.origamimod.fold.";
    private final Screen parent;
    private WorkArchive source;
    private FinishedPattern saved;

    DrawingFoldScreen(Screen parent, WorkArchive archive, byte[] data) {
        this(parent, archive.settings().name() + ".cp", data);
        source = archive;
        saved = archive.settings();
    }
    private final String name;
    private final byte[] data;
    private final boolean strict;
    private final int index = 1;
    private final long started = System.nanoTime();
    private volatile int stage;
    private volatile boolean closed;
    private Thread worker;
    private Button cancel;
    private String error, detail;

    DrawingFoldScreen(Screen parent, String name, byte[] data) {
        super(Component.translatable(PREFIX + "trial"));
        this.parent = parent;
        this.name = name;
        this.data = data;
        this.strict = parent instanceof OrigamiDrawingScreen;
    }

    @Override
    protected void init() {
        cancel = addRenderableWidget(Button.builder(Component.translatable(error == null ? "gui.cancel" : "gui.origamimod.back"),
                b -> onClose()).pos(width / 2 - 60, height / 2 + 42).size(120, 20).build());
        if (worker == null) worker = Thread.ofVirtual().name("origami-preview").start(this::fold);
    }

    private void fold() {
        try {
            var solution = SEARCH.find(data, strict, index, step -> stage = step);
            var groups = saved == null ? null : saved.restore(SEARCH, data);
            var result = groups == null ? solution : groups.render(saved.selection());
            screenExecutor.execute(() -> {
                if (closed) return;
                var settings = new OrigamiSettingsScreen(parent, name, data, result);
                if (saved != null) settings.restore(source, groups);
                minecraft.gui.setScreen(settings);
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failed("interrupted", "");
        } catch (FoldSearch.Failure e) {
            failed(e.reason, e.detail);
        } catch (Exception e) {
            OrigamiMod.LOGGER.error("Fold failed at stage {} for solution {}", stage, index, e);
            failed(stage == 0 ? "input_error" : "failed", e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " - " + e.getMessage().replaceAll("[\\r\\n]", " ")));
        }
    }

    private void failed(String reason, String info) {
        screenExecutor.execute(() -> {
            if (closed) return;
            error = I18n.get(PREFIX + reason);
            detail = reason.equals("disconnected") ? I18n.get(PREFIX + "omitted", info) : info;
            cancel.setMessage(Component.translatable("gui.origamimod.back"));
        });
    }

    @Override
    public void removed() {
        closed = true;
        if (worker != null) worker.interrupt();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        int x = width / 2, y = height / 2, step = stage;
        String label = I18n.get(PREFIX + "stage" + step);
        graphics.centeredText(font, I18n.get(PREFIX + "solution", index) + "   " + (step+1) + "/7  " + label,
                x, y - 38, 0xFFFFFFFF);
        if (error == null) {
            graphics.fill(x-98,y-12,x+98,y-7,0xFF444444);
            graphics.fill(x-98,y-12,x-98+28*step,y-7,0xFF38E3DD);
            graphics.centeredText(font, I18n.get(PREFIX + "elapsed", (System.nanoTime()-started)/1_000_000_000L),
                    x,y+8,0xFFCCCCCC);
        } else {
            graphics.centeredText(font,error,x,y-15,0xFFFF9999);
            int lineY = y+1;
            for (var line : font.split(Component.literal(detail), width-24)) {
                if (lineY > y+26) {
                    graphics.setTooltipForNextFrame(Component.literal(detail), mouseX, mouseY);
                    break;
                }
                graphics.centeredText(font,line,x,lineY,0xFFCCCCCC);
                lineY += 11;
            }
        }
    }
}
