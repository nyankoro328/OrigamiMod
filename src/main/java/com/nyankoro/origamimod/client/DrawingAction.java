package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import static org.lwjgl.glfw.GLFW.*;
import java.util.Locale;

@EventBusSubscriber(value = Dist.CLIENT, modid = "origamimod")
enum DrawingAction {
    LINE(GLFW_KEY_D), BISECT(GLFW_KEY_B), PERP(GLFW_KEY_P), MIRROR(GLFW_KEY_R),
    SELECT(GLFW_KEY_S), DESELECT(GLFW_KEY_U), ALL(GLFW_KEY_A, KeyModifier.CONTROL),
    NONE(GLFW_KEY_D, KeyModifier.CONTROL), COPY(GLFW_KEY_M, KeyModifier.CONTROL),
    DELETE(GLFW_KEY_DELETE), FLIP(GLFW_KEY_C), MOUNTAIN(GLFW_KEY_M), VALLEY(GLFW_KEY_V),
    PARALLEL(GLFW_KEY_G), REFLECT(GLFW_KEY_G, KeyModifier.CONTROL), TRACE(GLFW_KEY_R, KeyModifier.CONTROL),
    EXTEND(GLFW_KEY_E), THROUGH(GLFW_KEY_L), AUX(GLFW_KEY_X), DIVIDE(GLFW_KEY_I),
    MOVE(GLFW_KEY_T), DUPLICATE(GLFW_KEY_C, KeyModifier.CONTROL), ROTATE(GLFW_KEY_O),
    SUGGEST(GLFW_KEY_J), VERTICES(GLFW_KEY_K), INSERT(GLFW_KEY_N), RATIO(GLFW_KEY_Q), ANGLED(GLFW_KEY_A),
    REMOVE_VERTEX(GLFW_KEY_N, KeyModifier.CONTROL),
    GRID(GLFW_KEY_H), TRIAL(GLFW_KEY_F), SAVE(GLFW_KEY_S, KeyModifier.CONTROL);

    private final int code;
    private final KeyModifier modifier;

    DrawingAction(int code) { this(code, KeyModifier.NONE); }
    DrawingAction(int code, KeyModifier modifier) {
        this.code = code;
        this.modifier = modifier;
    }

    KeyMapping binding;

    String key() {
        return "key.origamimod.drawing." + (this == GRID ? "toggle_grid" : name().toLowerCase(Locale.ROOT));
    }
    Component label() { return Component.translatable("gui.origamimod.drawing." + name().toLowerCase(Locale.ROOT)); }

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        var category = new KeyMapping.Category(Identifier.fromNamespaceAndPath("origamimod", "drawing"));
        event.registerCategory(category);
        for (var action : values()) {
            action.binding = new KeyMapping(action.key(), KeyConflictContext.GUI, action.modifier,
                    InputConstants.Type.KEYSYM, action.code, category);
            event.register(action.binding);
        }
    }
}
