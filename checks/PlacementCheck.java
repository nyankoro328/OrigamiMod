package com.nyankoro.origamimod.entity;

import com.nyankoro.origamimod.network.UpdateOrigamiDisplayScalePayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.core.RegistryAccess;
import io.netty.buffer.Unpooled;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class PlacementCheck {
    public static void main(String[] args) {
        if (!PlacementCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        for (Direction face : Direction.values()) {
            for (Direction facing : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                int turns = DisplayPlacement.angle(face, facing, 0) / 90;
                var move = new DisplayPose(1,2,0,10,30,54,false);
                var stored = move.rotateOffsets(turns);
                assert stored.rotateOffsets(-turns).equals(move);
                if (face.getStepY() == 0) {
                    assert stored.equals(move);
                } else {
                    var expected = new Vec3(-facing.getStepZ(),0,facing.getStepX())
                            .add(new Vec3(facing.getStepX(),0,facing.getStepZ()).scale(2 * face.getStepY()));
                    assert stored.offset(face).distanceTo(expected.scale(1.0/16)) < 1e-6 : face + " " + facing;
                }
            }
            var normal = new Vec3(face.getStepX(),face.getStepY(),face.getStepZ());
            var flat = new DisplayPose(0,0,16,0,0,0,false);
            assert flat.offset(face).distanceTo(normal) < 1e-5;
            var pose = new DisplayPose(-16,7,32,-45,67,315,true);
            assert pose.valid();
            var box = pose.bounds(Vec3.ZERO,face,1.5f);
            assert box.getCenter().distanceTo(pose.offset(face)) < 1e-5;
            for (float x : new float[]{-1.125f,1.125f}) for (float y : new float[]{-1.125f,1.125f}) {
                var corner = pose.orientation(face).rotateZ((float)Math.toRadians(-pose.angle()))
                        .transform(new Vector3f(x,y,0));
                assert box.inflate(1e-5).contains(pose.offset(face).add(new Vec3(corner)));
            }
            var packet = new UpdateOrigamiDisplayScalePayload(42,1.5f,pose);
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            UpdateOrigamiDisplayScalePayload.STREAM_CODEC.encode(buf,packet);
            assert UpdateOrigamiDisplayScalePayload.STREAM_CODEC.decode(buf).equals(packet) && !buf.isReadable();
            buf.release();
        }
        assert !new DisplayPose(17,0,0,0,0,0,false).valid();
        assert !new DisplayPose(0,0,0,181,0,0,false).valid();
        System.out.println("All six faces, offsets, bounds, validation and packet OK");
    }
}
