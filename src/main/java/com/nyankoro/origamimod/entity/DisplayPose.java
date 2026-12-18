package com.nyankoro.origamimod.entity;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// Offsets are in sixteenths of a block, relative to the mounting surface.
public record DisplayPose(int x, int y, int depth, int pitch, int yaw, int angle, boolean back) {
    // 操作画面と設置面の座標を往復する。移動軸は作品の追加回転から独立させる。
    public DisplayPose rotateOffsets(int quarterTurns) {
        int dx = x, dy = y;
        for (int i = Math.floorMod(quarterTurns, 4); i > 0; i--) {
            int previous = dx;
            dx = dy;
            dy = -previous;
        }
        return new DisplayPose(dx, dy, depth, pitch, yaw, angle, back);
    }

    public boolean valid() {
        return x >= -16 && x <= 16 && y >= -16 && y <= 16 && depth >= 0 && depth <= 32
                && pitch >= -180 && pitch <= 180 && yaw >= -180 && yaw <= 180 && angle >= 0 && angle < 360;
    }

    private Quaternionf base(Direction face) {
        int turn = switch (face) {
            case NORTH -> 180;
            case WEST -> -90;
            case EAST -> 90;
            default -> 0;
        };
        return new Quaternionf().rotateY((float)Math.toRadians(turn))
                .rotateX((float)Math.toRadians(-90 * face.getStepY()));
    }

    public Vec3 offset(Direction face) {
        return new Vec3(base(face).transform(new Vector3f(x, y, depth).mul(1f / 16)));
    }

    public Quaternionf orientation(Direction face) {
        return base(face).rotateY((float)Math.toRadians(yaw)).rotateX((float)Math.toRadians(pitch));
    }

    AABB bounds(Vec3 anchor, Direction face, float scale) {
        var rotation = orientation(face).rotateZ((float)Math.toRadians(-angle));
        float size = DisplayPlacement.SIZE * scale;
        var extent = rotation.transform(new Vector3f(size,0,0)).absolute()
                .add(rotation.transform(new Vector3f(0,size,0)).absolute())
                .add(rotation.transform(new Vector3f(0,0,1f/16)).absolute());
        return AABB.ofSize(anchor.add(offset(face)), extent.x, extent.y, extent.z);
    }
}
