package com.nyankoro.origamimod.network;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import com.nyankoro.origamimod.origami.WornOrigami;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record UpdateEquipmentFit(String slot, String id, EquipmentLayout fit) implements CustomPacketPayload {
    public static final Type<UpdateEquipmentFit> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "update_equipment_fit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateEquipmentFit> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.slot, 160);
                buf.writeUtf(p.id, 64);
                EquipmentLayout.STREAM_CODEC.encode(buf, p.fit);
            }, buf -> new UpdateEquipmentFit(buf.readUtf(160), buf.readUtf(64), EquipmentLayout.STREAM_CODEC.decode(buf)));

    @Override public Type<UpdateEquipmentFit> type() { return TYPE; }

    public static void handle(UpdateEquipmentFit request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        var target = WornOrigami.collect(player).stream()
                .filter(w -> w.slot().equals(request.slot) && w.id().equals(request.id))
                .findFirst().orElse(null);
        if (target == null) {
            player.sendSystemMessage(Component.translatable("gui.origamimod.fit.missing"));
            return;
        }
        ItemStack stack = target.stack().copy();
        var layout = target.type().paired() ? request.fit : EquipmentLayout.shared(request.fit.left());
        if (layout.equals(EquipmentLayout.DEFAULT)) stack.remove(OrigamiMod.EQUIPMENT_FIT.get());
        else stack.set(OrigamiMod.EQUIPMENT_FIT.get(), layout);
        target.replace().accept(stack);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }
}
