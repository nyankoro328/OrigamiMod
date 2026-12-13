package com.nyankoro.origamimod.network;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.OrigamiVisualAssetId;
import com.nyankoro.origamimod.server.OrigamiVisualAssetStore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// アイテム化の前に表裏の画像IDだけで照会する。CP本体やパスは送らない。
public record VisualAssetQuery(String assetId, long requestId) implements CustomPacketPayload {
    public static final Type<VisualAssetQuery> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "visual_asset_query"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VisualAssetQuery> STREAM_CODEC = StreamCodec.of(
            (buf, query) -> {
                buf.writeUtf(query.assetId);
                buf.writeLong(query.requestId);
            }, buf -> new VisualAssetQuery(buf.readUtf(64), buf.readLong()));

    @Override public Type<VisualAssetQuery> type() { return TYPE; }

    public static void handle(VisualAssetQuery query, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)
                || !OrigamiVisualAssetId.isValidFormat(query.assetId)) return;
        boolean stored = OrigamiVisualAssetStore.exists(player.level().getServer(), query.assetId);
        PacketDistributor.sendToPlayer(player, new Result(query.requestId, stored));
    }

    public record Result(long requestId, boolean stored) implements CustomPacketPayload {
        public static final Type<Result> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "visual_asset_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> STREAM_CODEC = StreamCodec.of(
                (buf, result) -> {
                    buf.writeLong(result.requestId);
                    buf.writeBoolean(result.stored);
                }, buf -> new Result(buf.readLong(), buf.readBoolean()));

        @Override public Type<Result> type() { return TYPE; }
    }
}
