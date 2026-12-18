package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.mojang.math.Axis;
import com.nyankoro.origamimod.ProjectorEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ProjectorRenderer implements BlockEntityRenderer<ProjectorEntity, ProjectorRenderer.State> {
    private static final Identifier LIGHT = Identifier.fromNamespaceAndPath("origamimod", "textures/effect/beam.png");
    static final class State extends BlockEntityRenderState {
        ProjectorEntity.Style style;
        float phase;
        Identifier texture;
        float halfWidth, halfHeight;
        ProjectorEntity.Projection projection;
    }

    @Override public State createRenderState() { return new State(); }
    @Override public AABB getRenderBoundingBox(ProjectorEntity projector) {
        return new AABB(projector.getBlockPos()).inflate(4, 0, 4).expandTowards(0, 11, 0);
    }

    @Override public void extractRenderState(ProjectorEntity entity, State state, float partial, Vec3 camera,
                                             ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(entity, state, overlay);
        state.texture = null;
        var p = entity.projection();
        if (p == null) return;
        var textures = OrigamiTextureCache.getIfLoaded(p.asset());
        if (textures == null) {
            OrigamiVisualAssetAutoLoader.ensureAvailable(p.asset());
            return;
        }
        state.projection = p;
        state.texture = p.back() ? textures.back() : textures.front();
        state.style = Minecraft.getInstance().gui.screen() instanceof ProjectionControls controls
                && controls.projector == entity ? controls.style : entity.style();
        state.phase = (entity.getLevel().getGameTime() % 80 + partial) / 80f;
        float scale = state.style.halfSize() / Math.max(textures.width(), textures.height());
        state.halfWidth = textures.width() * scale;
        state.halfHeight = textures.height() * scale;
    }

    @Override public void submit(State state, PoseStack poses, SubmitNodeCollector nodes, CameraRenderState camera) {
        if (state.texture == null) return;
        Vec3 delta = camera.pos.subtract(Vec3.atCenterOf(state.blockPos));
        poses.pushPose();
        var style = state.style;
        poses.translate(0.5, style.center(), 0.5);
        poses.mulPose(Axis.YP.rotation((float) Math.atan2(delta.x, delta.z)));
        var p = state.projection;
        float w = state.halfWidth, h = state.halfHeight;
        if (style.beam()) {
            float bottom = .38f - style.center();
            nodes.submitCustomGeometry(poses, RenderTypes.entityTranslucent(LIGHT), (pose, v) -> {
                vertex(v, pose, -.12f, bottom, -.03f, 0, 1, 0xAA62EFFF);
                vertex(v, pose, .12f, bottom, -.03f, 1, 1, 0xAA62EFFF);
                vertex(v, pose, w, 0, -.03f, 1, 0, 0x0062EFFF);
                vertex(v, pose, -w, 0, -.03f, 0, 0, 0x0062EFFF);
                // Keep the beam soft inside, with narrow cyan rays along both edges.
                float rim = Math.clamp(w * .015f, .009f, .025f);
                for (int side = -1; side <= 1; side += 2) {
                    float start = side * .12f, end = side * w;
                    vertex(v, pose, start - rim, bottom, -.025f, .5f, 1, 0xD096FFFF);
                    vertex(v, pose, start + rim, bottom, -.025f, .5f, 1, 0xD096FFFF);
                    vertex(v, pose, end + rim, 0, -.025f, .5f, 0, 0x4462EFFF);
                    vertex(v, pose, end - rim, 0, -.025f, .5f, 0, 0x4462EFFF);
                }
            });
        }
        poses.mulPose(Axis.ZP.rotationDegrees(-p.angle()));
        float phase = state.phase;
        boolean scan = style.scan() && delta.lengthSqr() < 24 * 24;
        nodes.submitCustomGeometry(poses, RenderTypes.entityTranslucent(state.texture), (pose, v) -> {
            float left = p.back() ? 1 : 0, right = 1 - left;
            int base = style.tint() ? 0xE6E0FAFF : 0xFFFFFFFF;
            // Subdivide the image itself so transparent pixels stay transparent.
            int rows = scan ? 96 : 1;
            for (int i = 0; i < rows; i++) {
                float t = i / (float) rows, b = (i + 1) / (float) rows;
                int color = base;
                if (scan && i % 3 == 0) color = style.tint() ? 0xC8ACDFEF : 0xDFDDDDDD;
                if (scan && Math.abs(t - phase) < .012f) color = 0xFFFFFFFF;
                float y0 = h * (1 - 2 * b), y1 = h * (1 - 2 * t);
                vertex(v, pose, -w, y0, 0, left, b, color);
                vertex(v, pose, w, y0, 0, right, b, color);
                vertex(v, pose, w, y1, 0, right, t, color);
                vertex(v, pose, -w, y1, 0, left, t, color);
            }
        });
        poses.popPose();
    }

    private static void vertex(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z,
                               float u, float t, int color) {
        v.addVertex(pose, x, y, z).setColor(color).setUv(u, t).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
