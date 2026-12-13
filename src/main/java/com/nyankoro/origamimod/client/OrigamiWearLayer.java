package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.OrigamiUseType;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import com.nyankoro.origamimod.origami.WornOrigami;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;

import java.util.ArrayList;
import java.util.List;

final class OrigamiWearLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private record Piece(OrigamiUseType type, OrigamiHeadRenderer.Model model) {}
    private static final ContextKey<List<Piece>> PIECES =
            new ContextKey<>(Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "worn"));

    OrigamiWearLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer);
    }

    static final class Extract extends AvatarRenderStateModifier {
        @Override
        public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
            extract(state, WornOrigami.collect(avatar));
        }
    }

    static void extract(AvatarRenderState state, List<WornOrigami> items) {
        var pieces = new ArrayList<Piece>();
        for (var item : items) {
            // 標準の頭枠は CustomHeadLayer で描画済み。
            if (item.vanillaHead()) continue;
            if (!item.type().paired()) {
                pieces.add(new Piece(item.type(), OrigamiHeadRenderer.fromStack(item.stack())));
                continue;
            }
            var layout = item.stack().getOrDefault(OrigamiMod.EQUIPMENT_FIT.get(), EquipmentLayout.DEFAULT);
            var data = item.stack().get(OrigamiMod.ORIGAMI_DATA.get());
            boolean feet = item.type() == OrigamiUseType.FEET;
            if (!layout.hideLeft()) pieces.add(new Piece(feet ? OrigamiUseType.LEFT_FOOT : OrigamiUseType.LEFT_LEG,
                    new OrigamiHeadRenderer.Model(data, layout.left())));
            if (!layout.hideRight()) pieces.add(new Piece(feet ? OrigamiUseType.RIGHT_FOOT : OrigamiUseType.RIGHT_LEG,
                    new OrigamiHeadRenderer.Model(data, layout.right())));
        }
        state.setRenderData(PIECES, pieces);
    }

    @Override
    public void submit(PoseStack poses, SubmitNodeCollector nodes, int light,
                       AvatarRenderState state, float yaw, float pitch) {
        var pieces = state.getRenderData(PIECES);
        if (pieces == null || pieces.isEmpty() || state.isSpectator) return;
        var p = getParentModel();
        poses.pushPose();
        p.root().translateAndRotate(poses);
        var layers = new java.util.EnumMap<OrigamiUseType, Integer>(OrigamiUseType.class);
        for (Piece piece : pieces) {
            // 同じ位置の作品が重なってもちらつかないように少しずつ前へ出す。
            float bias = 0.02F * (layers.merge(piece.type(), 1, Integer::sum) - 1);
            var type = piece.type();
            switch (type) {
                case HEAD -> draw(piece, p.head, 0, -4, 4.75F + bias, 1, poses, nodes, light);
                case CHEST -> draw(piece, p.body, 0, 6, 2.6F + bias, 1, poses, nodes, light);
                case LEFT_ARM -> draw(piece, p.leftArm, 1, 4, 2.6F + bias, 0.5F, poses, nodes, light);
                case RIGHT_ARM -> draw(piece, p.rightArm, -1, 4, 2.6F + bias, 0.5F, poses, nodes, light);
                case LEFT_LEG, RIGHT_LEG, LEFT_FOOT, RIGHT_FOOT -> {
                    float y = type.vanillaSlot() == net.minecraft.world.entity.EquipmentSlot.FEET ? 10 : 4;
                    if (type != OrigamiUseType.RIGHT_LEG && type != OrigamiUseType.RIGHT_FOOT)
                        draw(piece, p.leftLeg, 0, y, 2.6F + bias, 0.5F, poses, nodes, light);
                    if (type != OrigamiUseType.LEFT_LEG && type != OrigamiUseType.LEFT_FOOT)
                        draw(piece, p.rightLeg, 0, y, 2.6F + bias, 0.5F, poses, nodes, light);
                }
                case WALL -> {}
            }
        }
        poses.popPose();
    }

    private static void draw(Piece piece, ModelPart part, float x, float y, float depth, float size,
                             PoseStack poses, SubmitNodeCollector nodes, int light) {
        poses.pushPose();
        part.translateAndRotate(poses);
        poses.translate(x / 16, y / 16, -depth / 16);
        poses.scale(-0.625F, -0.625F, 0.625F);
        OrigamiHeadRenderer.render(piece.model(), poses, nodes, light, size);
        poses.popPose();
    }
}
