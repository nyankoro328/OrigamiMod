package com.nyankoro.origamimod.network;

import com.nyankoro.origamimod.ProjectorEntity.Projection;
import com.nyankoro.origamimod.ProjectorEntity.Style;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.UUID;

public class ProjectionPacketCheck {
    public static void main(String[] args) {
        if (!ProjectionPacketCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        var pos = new BlockPos(-12, 61, 30);
        var work = UUID.randomUUID();
        for (int i = -1; i < 10; i++) {
            var packet = new SetProjection(pos, i < 0 ? null : new Projection(work, "a".repeat(64), i, 359, true));
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            SetProjection.CODEC.encode(buf, packet);
            assert SetProjection.CODEC.decode(buf).equals(packet) && !buf.isReadable();
            buf.release();
        }
        assert Style.DEFAULT.valid() && Math.abs(Style.DEFAULT.center() - 1.65f) < .0001;
        assert !new Style(301, 0, false, false, false).valid();
        assert !new Style(25, -1, true, true, false).valid();
        for (int flags = 0; flags < 8; flags++) {
            var style = new Style(300, 64, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
            var packet = new SetProjection(pos, null, style);
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            SetProjection.CODEC.encode(buf, packet);
            assert SetProjection.CODEC.decode(buf).equals(packet) && !buf.isReadable();
            buf.release();
        }
        assert !new Projection(work, "bad", 0, 0, false).valid();
        assert !new Projection(work, "a".repeat(64), 10, 0, false).valid();
        System.out.println("Projection packet round trips and invalid asset/mode checks OK");
    }
}
