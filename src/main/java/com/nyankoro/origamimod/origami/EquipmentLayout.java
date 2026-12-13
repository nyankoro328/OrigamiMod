package com.nyankoro.origamimod.origami;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record EquipmentLayout(EquipmentFit left, EquipmentFit right, boolean hideLeft, boolean hideRight) {
    public static final EquipmentLayout DEFAULT = shared(EquipmentFit.DEFAULT);

    public static EquipmentLayout shared(EquipmentFit fit) {
        return new EquipmentLayout(fit, fit, false, false);
    }

    public EquipmentFit side(boolean isRight) {
        return isRight ? right : left;
    }

    public boolean hidden(boolean isRight) {
        return isRight ? hideRight : hideLeft;
    }

    public EquipmentLayout edit(boolean isRight, EquipmentFit fit, boolean hidden) {
        return isRight ? new EquipmentLayout(left, fit, hideLeft, hidden)
                       : new EquipmentLayout(fit, right, hidden, hideRight);
    }

    private boolean isShared() {
        return !hideLeft && !hideRight && left.equals(right);
    }

    private static final Codec<EquipmentLayout> PAIR = RecordCodecBuilder.create(i -> i.group(
            EquipmentFit.CODEC.fieldOf("left").forGetter(EquipmentLayout::left),
            EquipmentFit.CODEC.fieldOf("right").forGetter(EquipmentLayout::right),
            Codec.BOOL.fieldOf("hide_left").forGetter(EquipmentLayout::hideLeft),
            Codec.BOOL.fieldOf("hide_right").forGetter(EquipmentLayout::hideRight)
    ).apply(i, EquipmentLayout::new));

    // 既存作品の共通設定は左右に引き継ぎ、差がない場合は従来の形式で保存する。
    public static final Codec<EquipmentLayout> CODEC = Codec.either(EquipmentFit.CODEC, PAIR).xmap(
            value -> value.map(EquipmentLayout::shared, pair -> pair),
            layout -> layout.isShared() ? Either.left(layout.left) : Either.right(layout));

    public static final StreamCodec<RegistryFriendlyByteBuf, EquipmentLayout> STREAM_CODEC = StreamCodec.of(
            (buf, layout) -> {
                EquipmentFit.STREAM_CODEC.encode(buf, layout.left);
                buf.writeBoolean(!layout.isShared());
                if (!layout.isShared()) {
                    EquipmentFit.STREAM_CODEC.encode(buf, layout.right);
                    buf.writeBoolean(layout.hideLeft);
                    buf.writeBoolean(layout.hideRight);
                }
            }, buf -> {
                var left = EquipmentFit.STREAM_CODEC.decode(buf);
                return buf.readBoolean() ? new EquipmentLayout(left, EquipmentFit.STREAM_CODEC.decode(buf),
                        buf.readBoolean(), buf.readBoolean()) : shared(left);
            });
}
