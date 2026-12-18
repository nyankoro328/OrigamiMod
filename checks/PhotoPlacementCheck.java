package com.nyankoro.origamimod.network;

import com.nyankoro.origamimod.Config;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import com.nyankoro.origamimod.origami.OrigamiUseType;
import com.nyankoro.origamimod.origami.WorkInfo;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.util.UUID;

public class PhotoPlacementCheck {
    public static void main(String[] args) {
        if (!PhotoPlacementCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        assert !Config.ALLOW_PHOTO_PLACEMENT.getDefault();
        for (UUID work : new UUID[]{null, UUID.randomUUID()}) {
            for (var use : OrigamiUseType.values()) {
                var item = new CreateOrigamiItemPayload("Photo", "a".repeat(64), use, -1, -1, 0,
                        false, 0, WorkInfo.EMPTY, EquipmentLayout.DEFAULT, work);
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
                CreateOrigamiItemPayload.STREAM_CODEC.encode(buf, item);
                var decoded = CreateOrigamiItemPayload.STREAM_CODEC.decode(buf);
                assert decoded.equals(item) && !buf.isReadable();
                buf.release();
                assert decoded.allowed(false) == (work == null);
                assert decoded.allowed(true) == (work == null || use == OrigamiUseType.WALL);
            }
        }
        System.out.println("Default OFF, placement rules and work ID round trips OK");
    }
}
