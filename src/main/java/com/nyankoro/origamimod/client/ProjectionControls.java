package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.ProjectorEntity;
import com.nyankoro.origamimod.ProjectorEntity.Style;
import com.nyankoro.origamimod.network.SetProjection;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import java.util.Locale;
import static com.nyankoro.origamimod.client.ProjectorScreen.text;

final class ProjectionControls extends OrigamiScreen {
    private final FinishedScreen parent;
    final ProjectorEntity projector;
    Style style;

    ProjectionControls(FinishedScreen parent, ProjectorEntity projector) {
        super(text("adjust"));
        this.parent = parent;
        this.projector = projector;
        style = projector.style();
    }

    private final class Slider extends AbstractSliderButton {
        private final boolean size;
        Slider(int y, boolean size) {
            super(8, y, 144, 18, Component.empty(),
                    size ? (style.percent() - 25) / 275.0 : style.heightSteps() / 64.0);
            this.size = size;
            updateMessage();
        }
        @Override protected void applyValue() {
            style = new Style(size ? 25 + (int)Math.round(value * 55) * 5 : style.percent(),
                    size ? style.heightSteps() : (int)Math.round(value * 64),
                    style.scan(), style.beam(), style.tint());
        }
        @Override protected void updateMessage() {
            setMessage(size ? text("size", style.percent() + "%")
                    : text("height", String.format(Locale.ROOT, "%.2f", style.heightSteps() / 16.0)));
        }
    }

    private void toggle(int y, String key, boolean active, Runnable action) {
        addRenderableWidget(Button.builder(text(key, Component.translatable(active ? "options.on" : "options.off")),
                b -> { action.run(); rebuildWidgets(); }).pos(8,y).size(144,18).build());
    }

    @Override protected void init() {
        addRenderableWidget(new Slider(24, true));
        addRenderableWidget(new Slider(45, false));
        toggle(66, "scan", style.scan(), () -> style = new Style(style.percent(), style.heightSteps(),
                !style.scan(), style.beam(), style.tint()));
        toggle(87, "beam", style.beam(), () -> style = new Style(style.percent(), style.heightSteps(),
                style.scan(), !style.beam(), style.tint()));
        toggle(108, "tint", style.tint(), () -> style = new Style(style.percent(), style.heightSteps(),
                style.scan(), style.beam(), !style.tint()));
        addRenderableWidget(Button.builder(text("reset"), b -> {
            style = Style.DEFAULT;
            rebuildWidgets();
        }).pos(8,132).size(144,18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(8,156).size(70,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            if (!projector.isRemoved())
                ClientPacketDistributor.sendToServer(new SetProjection(projector.getBlockPos(), null, style));
            minecraft.gui.setScreen(null);
        }).pos(82,156).size(70,20).build());
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        g.fill(4, 0, 156, 182, 0x99000000);
        g.centeredText(font, title, 80, 8, -1);
    }
}
