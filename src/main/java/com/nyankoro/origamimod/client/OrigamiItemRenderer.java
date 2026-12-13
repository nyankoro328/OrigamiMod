package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import com.nyankoro.origamimod.OrigamiMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

final class OrigamiItemRenderer implements SpecialModelRenderer<OrigamiItemRenderer.Model> {
    // GUIのキャッシュキーには見た目だけを含め、装着位置や個体IDには依存させない。
    record Model(OrigamiTextureCache.TexturePair textures, boolean backOut, int angle) {}

    record Unbaked() implements SpecialModelRenderer.Unbaked<Model> {
        static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

        @Override public MapCodec<Unbaked> type() { return CODEC; }
        @Override public OrigamiItemRenderer bake(BakingContext context) { return new OrigamiItemRenderer(); }
    }

    // 読み込み中は通常の紙モデルを使い、受信後は別のモデルとしてGUIに再描画させる。
    record Ready() implements ConditionalItemModelProperty {
        static final MapCodec<Ready> CODEC = MapCodec.unit(new Ready());

        @Override public MapCodec<Ready> type() { return CODEC; }

        @Override public boolean get(ItemStack stack, ClientLevel level, LivingEntity owner,
                                     int seed, ItemDisplayContext context) {
            var data = stack.get(OrigamiMod.ORIGAMI_DATA.get());
            if (data == null || !data.hasVisualAsset()) return false;
            String id = data.visualAssetId();
            if (OrigamiTextureCache.isLoaded(id)) return true;
            var client = Minecraft.getInstance();
            if (!client.isSameThread() || client.getConnection() == null) return false;
            OrigamiVisualAssetAutoLoader.ensureAvailable(id);
            return OrigamiTextureCache.isLoaded(id);
        }
    }

    @Override public Model extractArgument(ItemStack stack) {
        var data = stack.get(OrigamiMod.ORIGAMI_DATA.get());
        if (data == null) return null;
        var textures = OrigamiTextureCache.getIfLoaded(data.visualAssetId());
        return textures == null ? null : new Model(textures, data.backSideOutward(), data.angle());
    }

    @Override public void getExtents(Consumer<Vector3fc> output) {
        output.accept(new Vector3f(0, 0, 0.5F));
        output.accept(new Vector3f(1, 0, 0.5F));
        output.accept(new Vector3f(1, 1, 0.5F));
        output.accept(new Vector3f(0, 1, 0.5F));
    }

    // 回転した矩形の長辺を1スロットに収める。
    static float rotatedSize(int width, int height, int angle) {
        double radians = Math.toRadians(angle);
        double c = Math.abs(Math.cos(radians));
        double s = Math.abs(Math.sin(radians));
        return (float) Math.max(width * c + height * s, width * s + height * c);
    }

    @Override public void submit(Model model, PoseStack poses, SubmitNodeCollector nodes,
                                 int light, int overlay, boolean foil, int outlineColor) {
        if (model == null) return;
        var textures = model.textures();
        float size = rotatedSize(textures.width(), textures.height(), model.angle());
        poses.pushPose();
        poses.translate(0.5F, 0.5F, 0.5F);
        poses.mulPose(Axis.ZP.rotationDegrees(-model.angle()));
        poses.scale(textures.width() / size, textures.height() / size, 1F);
        OrigamiHeadRenderer.bothSides(poses, nodes, textures, model.backOut(), 1, 0, light);
        poses.popPose();
    }
}
