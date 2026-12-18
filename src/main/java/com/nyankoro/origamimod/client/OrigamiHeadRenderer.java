package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import com.mojang.math.Axis;
import com.nyankoro.origamimod.origami.EquipmentFit;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.OrigamiItemData;
import com.nyankoro.origamimod.origami.OrigamiUseType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

// CustomHeadLayer が頭の回転と中心への移動を適用済み。1単位はモデルの10ピクセル。
public final class OrigamiHeadRenderer implements SpecialModelRenderer<OrigamiHeadRenderer.Model> {
    public record Model(OrigamiItemData data, EquipmentFit fit) {}
    // ItemTransform.apply が各軸を -0.5 移動するため、モデル座標の中心は (0.5, 0.5, 0.5)。
    private static final float CENTER = 0.5F;
    private static final float HALF_SIZE = 0.5F;
    private static final float FACE_Z = CENTER - 0.47F; // 帽子レイヤーより0.2ピクセル前

    public record Unbaked() implements SpecialModelRenderer.Unbaked<Model> {
        static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

        @Override public MapCodec<Unbaked> type() { return CODEC; }
        @Override public OrigamiHeadRenderer bake(BakingContext context) { return new OrigamiHeadRenderer(); }
    }

    @Override
    public Model extractArgument(ItemStack stack) {
        return fromStack(stack);
    }

    static Model fromStack(ItemStack stack) {
        return new Model(stack.get(OrigamiMod.ORIGAMI_DATA.get()),
                stack.getOrDefault(OrigamiMod.EQUIPMENT_FIT.get(), EquipmentLayout.DEFAULT).left());
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (int x : new int[]{-1, 1}) {
            for (int y : new int[]{-1, 1}) {
                output.accept(new Vector3f(CENTER + x * HALF_SIZE, CENTER + y * HALF_SIZE, FACE_Z));
            }
        }
    }

    @Override
    public void submit(Model model, PoseStack poses, SubmitNodeCollector nodes,
                       int light, int overlay, boolean foil, int outlineColor) {
        if (model == null) return;
        var data = model.data();
        if (data == null || !OrigamiUseType.HEAD.name().equals(data.useType()) || !data.hasVisualAsset()) return;
        poses.pushPose();
        poses.translate(CENTER, CENTER, FACE_Z);
        render(model, poses, nodes, light, 1F);
        poses.popPose();
    }

    static void render(Model model, PoseStack poses, SubmitNodeCollector nodes, int light, float baseSize) {
        var data = model.data();
        var textures = OrigamiTextureCache.getIfLoaded(data.visualAssetId());
        if (textures == null) {
            OrigamiVisualAssetAutoLoader.ensureAvailable(data.visualAssetId());
            return;
        }
        poses.pushPose();
        var fit = model.fit();
        // 正面から見て右・上・手前を正方向とし、折り紙の中心で回転する。
        poses.translate(-fit.x() / 100F, fit.y() / 100F, -fit.z() / 100F);
        poses.mulPose(Axis.YP.rotationDegrees(fit.yaw()));
        poses.mulPose(Axis.XP.rotationDegrees(fit.pitch()));
        poses.mulPose(Axis.ZP.rotationDegrees(fit.roll()));
        float scale = baseSize * fit.size() / 100F;
        poses.scale(scale, scale, scale);
        bothSides(poses, nodes, textures, data.backSideOutward(), -1, data.angle(), light);
        poses.popPose();
    }

    static void bothSides(PoseStack poses, SubmitNodeCollector nodes, OrigamiTextureCache.TexturePair textures,
                          boolean backOut, int direction, int angle, int light) {
        // 裏側は頂点順が逆。裏のPNGだけUを反転し、同じ点が両面で重なるようにする。
        side(poses, nodes, textures, backOut, direction, angle, light);
        side(poses, nodes, textures, !backOut, -direction, -angle, light);
    }

    private static void side(PoseStack poses, SubmitNodeCollector nodes, OrigamiTextureCache.TexturePair textures,
                             boolean useBack, int direction, int angle, int light) {
        Identifier texture = useBack ? textures.back() : textures.front();
        nodes.submitCustomGeometry(poses, RenderTypes.entityCutoutCull(texture), (pose, vertices) ->
                OrigamiDisplayEntityRenderer.renderQuad(vertices, pose, new Vec3(direction, 0, 0),
                        new Vec3(0, 0, direction), HALF_SIZE, HALF_SIZE, false, useBack, angle, light, 0xFFFFFFFF));
    }
}
