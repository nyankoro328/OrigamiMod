package com.nyankoro.origamimod.origami;

import com.nyankoro.origamimod.OrigamiMod;
import eu.pb4.trinkets.api.TrinketsApi;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

// Trinkets Updated 導入時だけロードする。追加枠は専用の用途判定を行う。
final class TrinketsCompat {
    private TrinketsCompat() {}

    static void register() {
        TrinketsApi.registerTrinketPredicate(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "wearable"),
                (stack, slot, entity) -> {
                    var type = WornOrigami.typeOf(stack);
                    return type != null && type != OrigamiUseType.WALL
                            && type.accessoryGroup().equals(slot.slotType().group());
                });
    }

    static void collect(LivingEntity entity, List<WornOrigami> result) {
        var attachment = TrinketsApi.getAttachment(entity);
        if (attachment == null) return;
        attachment.forEachVisible((slot, stack) -> {
            var type = WornOrigami.typeOf(stack);
            if (type == null || type == OrigamiUseType.WALL) return;
            result.add(new WornOrigami("trinkets/" + slot.slotType().getId() + "/" + slot.index() + (slot.cosmetic() ? "/cosmetic" : ""), type, stack, slot::set));
        });
    }
}
