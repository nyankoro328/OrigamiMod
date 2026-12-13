package com.nyankoro.origamimod.origami;

import com.nyankoro.origamimod.OrigamiMod;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public record WornOrigami(String slot, OrigamiUseType type, ItemStack stack, Consumer<ItemStack> replace) {
    public static boolean accessoriesEnabled() {
        return ModList.get().isLoaded("trinkets_updated");
    }

    public static void setup() {
        if (accessoriesEnabled()) TrinketsCompat.register();
    }

    public static OrigamiUseType typeOf(ItemStack stack) {
        if (!stack.is(OrigamiMod.ORIGAMI_ITEM.get())) return null;
        var data = stack.get(OrigamiMod.ORIGAMI_DATA.get());
        if (data == null || !data.hasOrigamiId() || !data.hasVisualAsset()) return null;
        try {
            return OrigamiUseType.valueOf(data.useType());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public String id() {
        return stack.get(OrigamiMod.ORIGAMI_DATA.get()).origamiId();
    }

    public boolean vanillaHead() {
        return slot.equals("HEAD");
    }

    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public static List<WornOrigami> collect(LivingEntity entity) {
        var result = new ArrayList<WornOrigami>();
        for (var slot : ARMOR) {
            var stack = entity.getItemBySlot(slot);
            var type = typeOf(stack);
            if (type != null && type.vanillaSlot() == slot) {
                result.add(new WornOrigami(slot.name(), type, stack, copy -> entity.setItemSlot(slot, copy)));
            }
        }
        if (accessoriesEnabled()) TrinketsCompat.collect(entity, result);
        return result;
    }
}
