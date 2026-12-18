package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nyankoro.origamimod.entity.DisplayPose;
import net.minecraft.client.Minecraft;
import com.nyankoro.origamimod.entity.DisplayPlacement;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.nyankoro.origamimod.entity.OrigamiDisplayEntity;
import com.nyankoro.origamimod.origami.OrigamiItemData;

import net.minecraft.client.renderer.SubmitNodeCollector;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import net.minecraft.client.renderer.state.level.CameraRenderState;

import net.minecraft.client.renderer.texture.OverlayTexture;

import net.minecraft.core.Direction;

import net.minecraft.resources.Identifier;

import net.minecraft.world.phys.Vec3;


/*
 * OrigamiDisplayEntityを
 * front/back PNGの1Quadとして描画する。
 *
 * 折り畳みPolygonは描画しない。
 */
public final class OrigamiDisplayEntityRenderer
        extends EntityRenderer<
        OrigamiDisplayEntity,
        OrigamiDisplayEntityRenderer.RenderState
        > {




    public OrigamiDisplayEntityRenderer(
            EntityRendererProvider.Context context
    ) {

        super(
                context
        );


        this.shadowRadius =
                0.0F;
    }


    /*
     * Entityから描画threadへ渡すための
     * RenderState。
     */
    public static final class RenderState
            extends EntityRenderState {

        public String visualAssetId =
                OrigamiItemData.UNASSIGNED;


        public Direction wallFace =
                Direction.SOUTH;


        public Identifier frontTexture;

        public Identifier backTexture;


        public int textureWidth =
                1;

        public int textureHeight =
                1;

        public float displayScale =
                1.0F;


        public DisplayPose placement;
    }


    @Override
    public RenderState createRenderState() {

        return new RenderState();
    }


    /*
     * Entityの同期データを
     * RenderStateへコピーする。
     */
    @Override
    public void extractRenderState(
            OrigamiDisplayEntity entity,
            RenderState state,
            float partialTicks
    ) {

        /*
         * x / y / z / lightCoordsなど、
         * EntityRenderStateの標準情報を設定する。
         */
        super.extractRenderState(
                entity,
                state,
                partialTicks
        );


        state.visualAssetId =
                entity.getVisualAssetId();


        state.wallFace =
                entity.getWallFace();

        state.displayScale =
                entity.getDisplayScale();


        state.placement = entity.displayPose();
        if (Minecraft.getInstance().gui.screen() instanceof OrigamiDisplayScaleScreen editor
                && editor.entityId == entity.getId()) {
            state.placement = editor.placement();
            state.displayScale = editor.scale();
        }
        state.frontTexture =
                null;

        state.backTexture =
                null;

        state.textureWidth =
                1;

        state.textureHeight =
                1;




        if (!entity.hasVisualAsset()) {

            return;
        }


        OrigamiTextureCache.TexturePair textures =
                OrigamiTextureCache.getIfLoaded(
                        state.visualAssetId
                );


        /*
         * Textureがまだ無い場合、
         * Client cacheまたはServerから
         * 自動準備する。
         */
        if (textures == null) {

            OrigamiVisualAssetAutoLoader
                    .ensureAvailable(
                            state.visualAssetId
                    );

            return;
        }


        state.frontTexture =
                textures.front();

        state.backTexture =
                textures.back();

        state.textureWidth =
                textures.width();

        state.textureHeight =
                textures.height();
    }


    /*
     * 実際の描画。
     *
     * EntityRendererへ渡されるPoseStackは
     * Entity位置を基準にしているため、
     * World座標へのtranslateは不要。
     */
    @Override
    public void submit(
            RenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera
    ) {

        if (state.frontTexture == null
                || state.backTexture == null) {

            return;
        }


        submitPaper(state, poseStack, submitNodeCollector, camera.pos, 0xFFFFFFFF);
    }

    static void submitPaper(RenderState state, PoseStack poses, SubmitNodeCollector nodes, Vec3 camera, int tint) {
        var placement = state.placement;
        var rotation = placement.orientation(state.wallFace);
        Vec3 offset = placement.offset(state.wallFace);
        Vec3 normal = new Vec3(rotation.transform(new org.joml.Vector3f(0, 0, 1)));
        boolean rear = camera.subtract(state.x, state.y, state.z).subtract(offset).dot(normal) < 0;
        Identifier texture = rear ^ placement.back() ? state.backTexture : state.frontTexture;
        float unit = DisplayPlacement.SIZE * state.displayScale / (2 * Math.max(state.textureWidth, state.textureHeight));
        float half = unit * state.textureWidth;
        float height = unit * state.textureHeight;
        poses.pushPose();
        poses.translate(offset.x, offset.y, offset.z);
        poses.mulPose(rotation);
        nodes.submitCustomGeometry(poses, RenderTypes.entityTranslucent(texture), (pose, consumer) ->
                renderQuad(consumer, pose, new Vec3(1,0,0), new Vec3(0,0,1), half, height,
                        rear, placement.back(), placement.angle(), state.lightCoords, tint));
        poses.popPose();
    }

    static void renderQuad(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            Vec3 frontRight,
            Vec3 frontNormal,
            float halfWidth,
            float halfHeight,
            boolean rearView,
            boolean mirrorX,
            int displayAngle,
            int lightCoords, int tint
    ) {

        float normalSign =
                rearView
                        ? -1.0F
                        : 1.0F;


        float normalX =
                (float) (
                        frontNormal.x
                                * normalSign
                );


        float normalY =
                0.0F;


        float normalZ =
                (float) (
                        frontNormal.z
                                * normalSign
                );


        // 壁掛けは両面で同じ頂点順を使うため、裏を外向きにした場合だけ両面のUVを反転する。
        float leftU = mirrorX ? 1F : 0F;
        float rightU = 1F - leftU;
        addVertex(
                consumer,
                pose,
                frontRight,
                -halfWidth,
                -halfHeight,
                leftU,
                1.0F,
                normalX,
                normalY,
                normalZ,
                displayAngle,
                lightCoords, tint
        );


        addVertex(
                consumer,
                pose,
                frontRight,
                halfWidth,
                -halfHeight,
                rightU,
                1.0F,
                normalX,
                normalY,
                normalZ,
                displayAngle,
                lightCoords, tint
        );


        addVertex(
                consumer,
                pose,
                frontRight,
                halfWidth,
                halfHeight,
                rightU,
                0.0F,
                normalX,
                normalY,
                normalZ,
                displayAngle,
                lightCoords, tint
        );


        addVertex(
                consumer,
                pose,
                frontRight,
                -halfWidth,
                halfHeight,
                leftU,
                0.0F,
                normalX,
                normalY,
                normalZ,
                displayAngle,
                lightCoords, tint
        );
    }


    private static void addVertex(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            Vec3 frontRight,
            float localX,
            float localY,
            float u,
            float v,
            float normalX,
            float normalY,
            float normalZ,
            int displayAngle,
            int lightCoords, int tint
    ) {

        /*
         * Settings画面のAngleと
         * 見た目の回転方向を合わせる。
         *
         * GUIではY軸が下向きなので、
         * MinecraftのY-up座標では
         * angleの符号を反転して適用する。
         */
        double radians =
                Math.toRadians(
                        -displayAngle
                );


        double cos =
                Math.cos(
                        radians
                );

        double sin =
                Math.sin(
                        radians
                );


        float rotatedX =
                (float) (
                        localX
                                * cos
                                - localY
                                * sin
                );


        float rotatedY =
                (float) (
                        localX
                                * sin
                                + localY
                                * cos
                );

        /*
         * Quadのlocal Xを
         * 壁面方向へ変換する。
         */
        float x =
                (float) (
                        frontRight.x
                                * rotatedX
                );

        float z =
                (float) (
                        frontRight.z
                                * rotatedX
                );


        consumer
                .addVertex(
                        pose,
                        x,
                        rotatedY,
                        z
                )
                .setColor(
                        tint
                )
                .setUv(
                        u,
                        v
                )
                .setOverlay(
                        OverlayTexture.NO_OVERLAY
                )
                .setLight(
                        lightCoords
                )
                .setNormal(
                        pose,
                        normalX,
                        normalY,
                        normalZ
                );
    }
}
