package com.nyankoro.origamimod.origami;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

// 位置はスキンの0.1ピクセル単位。角度は度、倍率はパーセント。
public record EquipmentFit(int x, int y, int z, int pitch, int yaw, int roll, int size) {
    public static final int RANGE = 160;
    public static final int MIN_SIZE = 10;
    public static final int MAX_SIZE = 300;
    public static final EquipmentFit DEFAULT = new EquipmentFit(0, 0, 0, 0, 0, 0, 100);

    public EquipmentFit {
        x = Math.clamp(x, -RANGE, RANGE);
        y = Math.clamp(y, -RANGE, RANGE);
        z = Math.clamp(z, -RANGE, RANGE);
        pitch = Math.clamp(pitch, -180, 180);
        yaw = Math.clamp(yaw, -180, 180);
        roll = Math.clamp(roll, -180, 180);
        size = Math.clamp(size, MIN_SIZE, MAX_SIZE);
    }

    public static final Codec<EquipmentFit> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("x").forGetter(EquipmentFit::x),
            Codec.INT.fieldOf("y").forGetter(EquipmentFit::y),
            Codec.INT.fieldOf("z").forGetter(EquipmentFit::z),
            Codec.INT.fieldOf("pitch").forGetter(EquipmentFit::pitch),
            Codec.INT.fieldOf("yaw").forGetter(EquipmentFit::yaw),
            Codec.INT.fieldOf("roll").forGetter(EquipmentFit::roll),
            Codec.INT.fieldOf("size").forGetter(EquipmentFit::size)
    ).apply(i, EquipmentFit::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, EquipmentFit> STREAM_CODEC = StreamCodec.of(
            (buf, fit) -> {
                buf.writeShort(fit.x);
                buf.writeShort(fit.y);
                buf.writeShort(fit.z);
                buf.writeShort(fit.pitch);
                buf.writeShort(fit.yaw);
                buf.writeShort(fit.roll);
                buf.writeShort(fit.size);
            }, buf -> new EquipmentFit(buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(),
                    buf.readShort(), buf.readShort(), buf.readShort()));
}
