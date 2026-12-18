package com.nyankoro.origamimod.network;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.ProjectorEntity;
import com.nyankoro.origamimod.ProjectorEntity.Projection;
import com.nyankoro.origamimod.ProjectorEntity.Style;
import com.nyankoro.origamimod.server.OrigamiVisualAssetStore;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SetProjection(BlockPos pos, Projection value, Style adjustment) implements CustomPacketPayload {
    public SetProjection(BlockPos pos, Projection value) { this(pos, value, null); }
    static final Type<SetProjection> TYPE = new Type<>(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "projection"));
    static final StreamCodec<RegistryFriendlyByteBuf, SetProjection> CODEC = StreamCodec.of((buf, msg) -> {
        buf.writeBlockPos(msg.pos);
        var style = msg.adjustment;
        buf.writeBoolean(style != null);
        if (style != null) {
            buf.writeShort(style.percent());
            buf.writeByte(style.heightSteps());
            buf.writeBoolean(style.scan());
            buf.writeBoolean(style.beam());
            buf.writeBoolean(style.tint());
            return;
        }
        var p = msg.value;
        buf.writeBoolean(p != null);
        if (p != null) {
            buf.writeUUID(p.work());
            buf.writeUtf(p.asset(), 64);
            buf.writeByte(p.mode());
            buf.writeShort(p.angle());
            buf.writeBoolean(p.back());
        }
    }, buf -> {
        var pos = buf.readBlockPos();
        if (buf.readBoolean()) return new SetProjection(pos, null, new Style(buf.readShort(), buf.readByte(),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));
        return new SetProjection(pos, buf.readBoolean() ? new Projection(
                buf.readUUID(), buf.readUtf(64), buf.readByte(), buf.readShort(), buf.readBoolean()) : null);
    });

    @Override public Type<SetProjection> type() { return TYPE; }

    static void handle(SetProjection msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        var level = player.level();
        var pos = msg.pos;
        if (!player.mayBuild() || player.isSpectator() || !pos.closerToCenterThan(player.position(), 8)
                || !level.hasChunkAt(pos) || !player.mayInteract(level, pos)
                || !(level.getBlockEntity(pos) instanceof ProjectorEntity projector)
                || (msg.value != null && (!msg.value.valid()
                || !OrigamiVisualAssetStore.exists(level.getServer(), msg.value.asset())))) {
            player.sendSystemMessage(Component.translatable("gui.origamimod.projector.error"));
            return;
        }
        if (msg.adjustment != null) projector.adjust(msg.adjustment);
        else projector.display(msg.value);
    }
}
