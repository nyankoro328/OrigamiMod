package com.nyankoro.origamimod.entity;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class DisplayPlacement {
    public static final float SIZE = 1.5F;
    private static final double OFFSET = 0.04;
    private static final double THICKNESS = 1.0 / 16;

    private DisplayPlacement() {}

    public static Vec3 center(Vec3 hit, Direction face) {
        return hit.add(face.getStepX() * OFFSET, face.getStepY() * OFFSET, face.getStepZ() * OFFSET);
    }

    // 床は北、天井は南が回転前の画像の上。見上げると回転方向も逆になる。
    public static int angle(Direction face, Direction facing, int itemAngle) {
        int turn = switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
        return Math.floorMod(itemAngle + turn * face.getStepY(), 360);
    }

    static AABB bounds(Vec3 center, Direction face, float scale) {
        double size = SIZE * scale;
        return switch (face.getAxis()) {
            case X -> AABB.ofSize(center, THICKNESS, size, size);
            case Y -> AABB.ofSize(center, size, THICKNESS, size);
            case Z -> AABB.ofSize(center, size, size, THICKNESS);
        };
    }
}
