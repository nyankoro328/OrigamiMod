package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.network.UpdateEquipmentFit;
import com.nyankoro.origamimod.origami.EquipmentFit;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import com.nyankoro.origamimod.origami.WornOrigami;
import java.util.List;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Locale;

final class EquipmentFitScreen extends OrigamiScreen {
    private final Screen parent;
    private final List<WornOrigami> pieces;
    private final List<EquipmentLayout> original;
    private boolean right;
    private int index;
    private ItemStack preview;
    private final int[] values = new int[7];
    private int panel;
    private float viewYaw, viewPitch;
    private float zoom = 1;
    private boolean dragging;

    private enum Field {
        X(-EquipmentFit.RANGE, EquipmentFit.RANGE), Y(-EquipmentFit.RANGE, EquipmentFit.RANGE), Z(-EquipmentFit.RANGE, EquipmentFit.RANGE),
        PITCH(-180, 180), YAW(-180, 180), ROLL(-180, 180), SIZE(EquipmentFit.MIN_SIZE, EquipmentFit.MAX_SIZE);

        final int min, max;
        Field(int min, int max) { this.min = min; this.max = max; }

        Component label(int n) {
            String value = switch (this) {
                case X, Y, Z -> String.format(Locale.ROOT, "%.1f", n / 10.0);
                case SIZE -> n + "%";
                default -> n + "°";
            };
            return text(name().toLowerCase(Locale.ROOT), value);
        }
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("gui.origamimod.fit." + key, args);
    }

    static void open(Screen parent) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var items = WornOrigami.collect(mc.player);
        if (items.isEmpty()) {
            mc.player.sendSystemMessage(text("missing"));
            return;
        }
        mc.gui.setScreen(new EquipmentFitScreen(parent, items));
    }

    private EquipmentFitScreen(Screen parent, List<WornOrigami> items) {
        super(text("title"));
        this.parent = parent;
        original = items.stream().map(i -> fit(i.stack())).toList();
        pieces = items.stream().map(i -> new WornOrigami(i.slot(), i.type(), i.stack().copy(), ignored -> {})).toList();
        select(0);
    }

    private static EquipmentLayout fit(ItemStack stack) {
        return stack.getOrDefault(OrigamiMod.EQUIPMENT_FIT.get(), EquipmentLayout.DEFAULT);
    }

    private void select(int next) {
        index = Math.floorMod(next, pieces.size());
        preview = pieces.get(index).stack();
        right = paired() && fit(preview).hideLeft() && !fit(preview).hideRight();
        load(fit(preview).side(right));
    }

    private void cycle(int delta) {
        select(index + delta);
        rebuildWidgets();
    }

    private void applyChanges() {
        for (int i = 0; i < pieces.size(); i++) {
            var item = pieces.get(i);
            var fit = fit(item.stack());
            if (!fit.equals(original.get(i))) {
                ClientPacketDistributor.sendToServer(new UpdateEquipmentFit(item.slot(), item.id(), fit));
            }
        }
    }

    private void load(EquipmentFit fit) {
        values[0] = fit.x();
        values[1] = fit.y();
        values[2] = fit.z();
        values[3] = fit.pitch();
        values[4] = fit.yaw();
        values[5] = fit.roll();
        values[6] = fit.size();
    }

    private boolean paired() {
        return pieces.get(index).type().paired();
    }

    private void setSide(EquipmentFit value, boolean hidden) {
        var layout = paired() ? fit(preview).edit(right, value, hidden) : EquipmentLayout.shared(value);
        preview.set(OrigamiMod.EQUIPMENT_FIT.get(), layout);
    }

    private void switchSide(boolean next) {
        right = next;
        load(fit(preview).side(right));
        rebuildWidgets();
    }

    private int viewTop() {
        return paired() ? 48 : 25;
    }

    private EquipmentFit current() {
        return new EquipmentFit(values[0], values[1], values[2], values[3], values[4], values[5], values[6]);
    }

    @Override
    protected void init() {
        dragging = false;
        panel = width - Math.clamp(width / 2, 170, 245) - 8;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> cycle(-1))
                .pos(panel, 3).size(20, 18).build()).active = pieces.size() > 1;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> cycle(1))
                .pos(width - 28, 3).size(20, 18).build()).active = pieces.size() > 1;
        boolean hidden = paired() && fit(preview).hidden(right);
        if (paired()) {
            int half = (panel - 78) / 2;
            addRenderableWidget(Button.builder(text("left"), b -> switchSide(false))
                    .pos(8, 25).size(half, 19).build()).active = right;
            addRenderableWidget(Button.builder(text("right"), b -> switchSide(true))
                    .pos(11 + half, 25).size(half, 19).build()).active = !right;
            addRenderableWidget(Button.builder(text(hidden ? "restore" : "hide"), b -> {
                setSide(current(), !hidden);
                rebuildWidgets();
            }).pos(14 + 2 * half, 25).size(56, 19).build());
        }
        int step = Math.min(26, (height - 58) / 7);
        int h = Math.min(20, step - 2);
        for (Field field : Field.values()) {
            int y = 25 + step * field.ordinal();
            var slider = addRenderableWidget(new Control(field, panel + 22, y, width - panel - 52, h));
            slider.active = !hidden;
            addRenderableWidget(Button.builder(Component.literal("−"), b -> slider.adjust(-1))
                    .pos(panel, y).size(19, h).build()).active = !hidden;
            addRenderableWidget(Button.builder(Component.literal("+"), b -> slider.adjust(1))
                    .pos(width - 27, y).size(19, h).build()).active = !hidden;
        }
        int w = (width - 28) / 3;
        addRenderableWidget(Button.builder(text(paired() ? "reset_side" : "reset"), b -> {
            load(EquipmentFit.DEFAULT);
            setSide(EquipmentFit.DEFAULT, false);
            viewYaw = viewPitch = 0;
            zoom = 1;
            rebuildWidgets();
        }).pos(8, height - 27).size(w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(14 + w, height - 27).size(w, 20).build());
        addRenderableWidget(Button.builder(text("apply"), b -> {
            applyChanges();
            onClose();
        }).pos(20 + 2 * w, height - 27).size(w, 20).build());
    }

    private final class Control extends AbstractSliderButton {
        private final Field field;
        Control(Field field, int x, int y, int width, int height) {
            super(x, y, width, height, field.label(values[field.ordinal()]),
                    (values[field.ordinal()] - field.min) / (double) (field.max - field.min));
            this.field = field;
        }

        void adjust(int delta) {
            setValue((values[field.ordinal()] + delta - field.min) / (double) (field.max - field.min));
        }

        @Override protected void updateMessage() { setMessage(field.label(values[field.ordinal()])); }
        @Override protected void applyValue() {
            values[field.ordinal()] = field.min + (int) Math.round(value * (field.max - field.min));
            setSide(current(), false);
        }
    }

    private boolean inView(double x, double y) {
        return x >= 8 && x < panel - 8 && y >= viewTop() && y < height - 49;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (e.button() == 0 && inView(e.x(), e.y())) return dragging = true;
        return super.mouseClicked(e, twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!dragging) return super.mouseDragged(e, dx, dy);
        viewYaw = (viewYaw - (float) dx) % 360;
        viewPitch = Math.clamp(viewPitch - (float) dy, -85F, 85F);
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        dragging = false;
        return super.mouseReleased(e);
    }

    @Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (!inView(x, y)) return super.mouseScrolled(x, y, sx, sy);
        zoom = Math.clamp(zoom * (float) Math.pow(1.12, sy), 0.25F, 3F);
        return true;
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        super.extractBackground(g, mouseX, mouseY, tick);
        var selected = pieces.get(index);
        var source = selected.slot().startsWith("trinkets/") ? "accessory" : "armor";
        var label = text(source).append(" ").append(Component.translatable(
                "gui.origamimod.use." + selected.type().name().toLowerCase(Locale.ROOT)))
                .append("  " + (index + 1) + "/" + pieces.size());
        if (paired()) label.append(" ").append(text(right ? "right" : "left"));
        g.centeredText(font, label, (panel + width - 8) / 2, 9, 0xFFFFFFFF);
        g.centeredText(font, font.plainSubstrByWidth(preview.getHoverName().getString(), panel - 14),
                panel / 2, 9, 0xFFFFFFFF);
        g.fill(8, viewTop(), panel - 8, height - 49, 0xA020252C);
        g.centeredText(font, text("hint"), panel / 2, height - 43, 0xFFDDDDDD);
        var player = minecraft.player;
        if (player == null) return;
        var renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer.createRenderState(player, 1F) instanceof AvatarRenderState state)) return;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.bodyRot = 180F + viewYaw;
        state.yRot = 0;
        state.xRot = 0;
        state.scale = 1;
        for (var item : pieces) {
            if (item.vanillaHead()) {
                minecraft.getItemModelResolver().updateForLiving(state.headItem, item.stack(), ItemDisplayContext.HEAD, player);
            }
        }
        OrigamiWearLayer.extract(state, pieces);
        float center = switch (selected.type()) {
            case HEAD -> 1.65F;
            case LEGS, LEFT_LEG, RIGHT_LEG -> 0.50F;
            case FEET, LEFT_FOOT, RIGHT_FOOT -> 0.18F;
            default -> 1.125F;
        };
        float scale = Math.min(panel - 16, height - 49 - viewTop()) * (center > 1.5F ? 0.85F : 0.7F) * zoom;
        // 頭だけを傾けず、選んだ部位を中心にプレイヤー全体を回す。
        var tilt = new Quaternionf().rotateX((float) Math.toRadians(viewPitch));
        var rotation = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        var offset = rotation.transform(new Vector3f(0, -center, 0));
        g.entity(state, scale, offset, rotation, tilt, 8, viewTop(), panel - 8, height - 49);
    }
}
