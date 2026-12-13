package com.nyankoro.origamimod.origami;

import net.minecraft.world.entity.EquipmentSlot;
public enum OrigamiUseType {

    WALL("壁掛け"),

    HEAD("頭"),
    CHEST("胴"),
    LEGS("脚"),
    FEET("足"),

    LEFT_ARM("左腕"),
    RIGHT_ARM("右腕"),

    LEFT_LEG("左脚"),
    RIGHT_LEG("右脚"),
    LEFT_FOOT("左足"),
    RIGHT_FOOT("右足");

    public boolean paired() {
        return this == LEGS || this == FEET;
    }

    public EquipmentSlot vanillaSlot() {
        return switch (this) {
            case HEAD -> EquipmentSlot.HEAD;
            case CHEST -> EquipmentSlot.CHEST;
            case LEGS, LEFT_LEG, RIGHT_LEG -> EquipmentSlot.LEGS;
            case FEET, LEFT_FOOT, RIGHT_FOOT -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    public String accessoryGroup() {
        return switch (this) {
            case LEFT_ARM -> "offhand";
            case RIGHT_ARM -> "hand";
            case HEAD -> "head";
            case CHEST -> "chest";
            case LEGS, LEFT_LEG, RIGHT_LEG -> "legs";
            case FEET, LEFT_FOOT, RIGHT_FOOT -> "feet";
            case WALL -> "";
        };
    }

    private final String displayName;

    OrigamiUseType(
            String displayName
    ) {
        this.displayName =
                displayName;
    }

    public String displayName() {
        return displayName;
    }

    public OrigamiUseType next() {

        OrigamiUseType[] values =
                values();

        return values[
                (ordinal() + 1)
                        % values.length
                ];
    }
}
