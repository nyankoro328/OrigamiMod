package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.network
        .UpdateOrigamiDisplayScalePayload;

import com.nyankoro.origamimod.origami.WorkInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import net.neoforged.neoforge.client.network
        .ClientPacketDistributor;

import com.nyankoro.origamimod.entity.DisplayPose;
import com.nyankoro.origamimod.entity.DisplayPlacement;
import com.nyankoro.origamimod.entity.OrigamiDisplayEntity;
import net.minecraft.client.gui.components.AbstractSliderButton;

public final class OrigamiDisplayScaleScreen extends Screen {
    final int entityId;
    private final WorkInfo work;
    private final int[] values;
    private boolean back;
    private final DisplayPose initial;
    private final int placedAngle;
    private final int viewTurns;
    private static final String[] KEYS = {"size", "x", "y", "depth", "angle", "pitch", "yaw"};
    private static final int[] MIN = {1,-16,-16,0,0,-180,-180};
    private static final int[] MAX = {100,16,16,32,359,180,180};

    public OrigamiDisplayScaleScreen(int entityId, float scale, WorkInfo work) {
        super(tr("title"));
        this.work = work;
        this.entityId = entityId;
        if (minecraft.level != null && minecraft.player != null
                && minecraft.level.getEntity(entityId) instanceof OrigamiDisplayEntity e) {
            placedAngle = e.placedAngle();
            viewTurns = DisplayPlacement.angle(e.getWallFace(), minecraft.player.getDirection(), 0) / 90;
            initial = e.displayPose().rotateOffsets(-viewTurns);
        } else {
            placedAngle = viewTurns = 0;
            initial = new DisplayPose(0,0,0,0,0,0,false);
        }
        back = initial.back();
        values = new int[]{Math.round(scale * 10), initial.x(), initial.y(), initial.depth(),
                Math.floorMod(initial.angle() - placedAngle, 360), initial.pitch(), initial.yaw()};
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.origamimod.place." + key, args);
    }

    float scale() { return values[0] / 10f; }

    DisplayPose placement() {
        return new DisplayPose(values[1], values[2], values[3], values[5], values[6],
                (placedAngle + values[4]) % 360, back).rotateOffsets(viewTurns);
    }

    private final class Control extends AbstractSliderButton {
        private final int index;
        Control(int i, int y) {
            super(29, y, 110, 18, Component.empty(), (values[i]-MIN[i])/(double)(MAX[i]-MIN[i]));
            index = i;
            updateMessage();
        }
        void step(int amount) {
            int next = values[index] + amount;
            if (index == 4) next = Math.floorMod(next, 360);
            setValue((next - MIN[index]) / (double)(MAX[index] - MIN[index]));
        }
        @Override protected void applyValue() {
            values[index] = MIN[index] + (int)Math.round(value * (MAX[index]-MIN[index]));
        }
        @Override protected void updateMessage() {
            String unit = index == 0 ? "%" : index < 4 ? "/16" : "°";
            setMessage(tr(KEYS[index], (index == 0 ? values[index]*10 : values[index]) + unit));
        }
    }

    @Override protected void init() {
        int y = Math.max(5, (height - 210)/2);
        for (int i = 0; i < values.length; i++, y += 21) {
            var slider = addRenderableWidget(new Control(i, y));
            addRenderableWidget(Button.builder(Component.literal("-"), b -> slider.step(-1))
                    .pos(8,y).size(19,18).build());
            addRenderableWidget(Button.builder(Component.literal("+"), b -> slider.step(1))
                    .pos(141,y).size(19,18).build());
        }
        addRenderableWidget(Button.builder(side(), b -> {
            back = !back;
            b.setMessage(side());
        }).pos(8,y).size(74,18).build());
        addRenderableWidget(Button.builder(tr("reset"), b -> {
            values[0] = 10;
            java.util.Arrays.fill(values, 1, values.length, 0);
            values[4] = 0;
            back = initial.back();
            rebuildWidgets();
        }).pos(86,y).size(74,18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(8,y+22).size(74,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.scale.done"), b -> {
            ClientPacketDistributor.sendToServer(new UpdateOrigamiDisplayScalePayload(entityId, scale(), placement()));
            onClose();
        }).pos(86,y+22).size(74,20).build());
        if (!work.links().isEmpty()) addRenderableWidget(WorkLinksScreen.button(this, work, width-144, 32, 136));
    }

    private Component side() {
        return Component.translatable("gui.origamimod.settings.show_" + (back ? "back" : "front"));
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float tick) {
        g.fill(4,0,164,height,0x66000000);
        line(g, work.title().isBlank() ? title : Component.literal(work.title()), 6, mx, my);
        if (!work.author().isBlank())
            line(g, Component.translatable("gui.origamimod.work.author", work.author()), 18, mx, my);
    }

    private void line(GuiGraphicsExtractor g, Component label, int y, int mx, int my) {
        String text = label.getString();
        if (font.width(text) > width - 178) {
            text = font.plainSubstrByWidth(text, width - 178 - font.width("…")) + "…";
            if (my >= y && my < y + font.lineHeight) g.setTooltipForNextFrame(label, mx, my);
        }
        g.text(font, text, width - 8 - font.width(text), y, -1);
    }

    @Override public boolean isPauseScreen() { return false; }
}
