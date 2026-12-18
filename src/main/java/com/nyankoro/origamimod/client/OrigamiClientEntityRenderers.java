package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.client.event.RegisterConditionalItemModelPropertyEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import net.neoforged.api.distmarker.Dist;

import net.neoforged.bus.api.SubscribeEvent;

import net.neoforged.fml.common.EventBusSubscriber;

import net.neoforged.neoforge.client.event
        .EntityRenderersEvent;


/*
 * Client専用Entity Renderer登録。
 */
@EventBusSubscriber(
        value = Dist.CLIENT,
        modid = OrigamiMod.MODID
)
public final class OrigamiClientEntityRenderers {

    private OrigamiClientEntityRenderers() {
    }


    @SubscribeEvent
    public static void registerWearState(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new OrigamiWearLayer.Extract());
    }

    @SubscribeEvent
    public static void addWearLayer(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            var renderer = event.getPlayerRenderer(skin);
            if (renderer != null) renderer.addLayer(new OrigamiWearLayer(renderer));
        }
    }

    @SubscribeEvent
    public static void registerItemProperties(RegisterConditionalItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "image_ready"), OrigamiItemRenderer.Ready.CODEC);
    }

    @SubscribeEvent
    public static void registerItemModels(RegisterSpecialModelRendererEvent event) {
        event.register(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "folded"), OrigamiItemRenderer.Unbaked.CODEC);
        event.register(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "head"), OrigamiHeadRenderer.Unbaked.CODEC);
    }

    @SubscribeEvent
    public static void registerRenderers(
            EntityRenderersEvent.RegisterRenderers event
    ) {

        event.registerBlockEntityRenderer(OrigamiMod.PROJECTOR_ENTITY.get(), context -> new ProjectorRenderer());
        event.registerEntityRenderer(
                OrigamiMod
                        .ORIGAMI_DISPLAY_ENTITY
                        .get(),
                OrigamiDisplayEntityRenderer::new
        );
    }
}
