package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.entity.DisplayPlacement;
import com.nyankoro.origamimod.entity.DisplayPose;
import com.nyankoro.origamimod.origami.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

@EventBusSubscriber(value = Dist.CLIENT, modid = OrigamiMod.MODID)
final class PlacementPreview {
    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() != null || mc.player == null || mc.player.isSpectator()
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        var stack = mc.player.getMainHandItem();
        if (WornOrigami.typeOf(stack) != OrigamiUseType.WALL) stack = mc.player.getOffhandItem();
        if (WornOrigami.typeOf(stack) != OrigamiUseType.WALL) return;
        if (stack.has(OrigamiMod.PHOTO_WORK.get())
                && !com.nyankoro.origamimod.Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean()) return;
        var data = stack.get(OrigamiMod.ORIGAMI_DATA.get());
        var textures = OrigamiTextureCache.getIfLoaded(data.visualAssetId());
        if (textures == null) {
            OrigamiVisualAssetAutoLoader.ensureAvailable(data.visualAssetId());
            return;
        }
        var face = hit.getDirection();
        var center = DisplayPlacement.center(hit.getLocation(), face);
        var camera = event.getLevelRenderState().cameraRenderState.pos;
        var state = new OrigamiDisplayEntityRenderer.RenderState();
        state.placement = new DisplayPose(0, 0, 0, 0, 0,
                DisplayPlacement.angle(face, mc.player.getDirection(), data.angle()), data.backSideOutward());
        state.wallFace = face;
        state.x = center.x;
        state.y = center.y;
        state.z = center.z;
        state.textureWidth = textures.width();
        state.textureHeight = textures.height();
        state.frontTexture = textures.front();
        state.backTexture = textures.back();
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
        var poses = event.getPoseStack();
        poses.pushPose();
        poses.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
        OrigamiDisplayEntityRenderer.submitPaper(state, poses, event.getSubmitNodeCollector(), camera, 0x80FFFFFF);
        poses.popPose();
    }
}
