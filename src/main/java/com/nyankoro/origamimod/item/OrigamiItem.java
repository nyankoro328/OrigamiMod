package com.nyankoro.origamimod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;
import java.util.Locale;
import com.nyankoro.origamimod.origami.OrigamiItemData;

import com.nyankoro.origamimod.OrigamiMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.nyankoro.origamimod.entity.DisplayPlacement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

import com.nyankoro.origamimod.entity.OrigamiDisplayEntity;
import com.nyankoro.origamimod.server.OrigamiVisualAssetStore;



/*
 * ユーザーが作成した折り紙を表す汎用アイテム。
 *
 * 作品ごとに別Itemを登録するのではなく、
 * すべての折り紙作品でこのItemクラスを共有する。
 *
 * 壁掛け・装備・作品データ保存などは
 * 後の段階で追加する。
 */
public final class OrigamiItem
        extends Item {


    public OrigamiItem(
            Properties properties
    ) {

        super(
                properties
        );
    }


    /*
     * アイテムにマウスカーソルを合わせたときの説明。
     *
     * 現段階では作品固有データは表示せず、
     * OrigamiItem専用クラスが使用されていることを
     * 確認するための固定説明だけを表示する。
     */
    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag
    ) {

        tooltipAdder.accept(
                Component.literal(
                                "Origami Modで作成した折り紙"
                        )
                        .withStyle(
                                ChatFormatting.GRAY
                        )
        );



        OrigamiItemData data =
                stack.getOrDefault(
                        OrigamiMod.ORIGAMI_DATA.get(),
                        OrigamiItemData.DEFAULT
                );


        tooltipAdder.accept(
                Component.translatable("gui.origamimod.settings.use",
                                Component.translatable("gui.origamimod.use." + data.useType().toLowerCase(Locale.ROOT)))
                        .withStyle(
                                ChatFormatting.DARK_GRAY
                        )
        );


        if (!data.work().author().isEmpty()) {
            tooltipAdder.accept(Component.translatable("gui.origamimod.work.author", data.work().author())
                    .withStyle(ChatFormatting.GRAY));
        }

        if (data.hasVisualAsset()) {

            tooltipAdder.accept(
                    Component.literal(
                                    "画像ID: "
                                            + data
                                            .visualAssetId()
                                            .substring(
                                                    0,
                                                    12
                                            )
                            )
                            .withStyle(
                                    ChatFormatting.DARK_GRAY
                            )
            );

        } else {

            tooltipAdder.accept(
                    Component.literal(
                                    "画像ID: 未設定"
                            )
                            .withStyle(
                                    ChatFormatting.DARK_GRAY
                            )
            );
        }

        /*
         * 開発中の確認用。
         *
         * origamiId:
         *   個々の作品ごとに異なる。
         *
         * creasePatternId:
         *   同じCPから作った作品なら同じ。
         */
        if (data.hasOrigamiId()) {

            tooltipAdder.accept(
                    Component.literal(
                                    "作品ID: "
                                            + data.origamiId()
                                            .substring(
                                                    0,
                                                    Math.min(
                                                            8,
                                                            data.origamiId()
                                                                    .length()
                                                    )
                                            )
                            )
                            .withStyle(
                                    ChatFormatting.DARK_GRAY
                            )
            );

        } else {

            tooltipAdder.accept(
                    Component.literal(
                                    "作品ID: 未設定"
                            )
                            .withStyle(
                                    ChatFormatting.DARK_GRAY
                            )
            );
        }



    }

    /*
     * クリックしたブロック面に設置する。
     */
    @Override
    public InteractionResult useOn(
            UseOnContext context
    ) {

        if (context.getItemInHand().has(OrigamiMod.PHOTO_WORK.get())
                && !com.nyankoro.origamimod.Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean()) {
            if (context.getLevel().isClientSide() && context.getPlayer() != null)
                context.getPlayer().sendSystemMessage(Component.translatable("gui.origamimod.finished.photo_disabled"));
            return InteractionResult.FAIL;
        }
        var type = com.nyankoro.origamimod.origami.WornOrigami.typeOf(context.getItemInHand());
        if (type != null && type != com.nyankoro.origamimod.origami.OrigamiUseType.WALL) {
            return InteractionResult.PASS;
        }

        BlockPos clickedPos =
                context.getClickedPos();

        Direction clickedFace =
                context.getClickedFace();

        Vec3 clickLocation =
                context.getClickLocation();


        Vec3 placementPosition = DisplayPlacement.center(clickLocation, clickedFace);

        /*
         * Server側でEntity生成。
         */
        if (context.getPlayer()
                instanceof ServerPlayer player) {

            ItemStack stack =
                    context.getItemInHand();


            OrigamiItemData data =
                    stack.getOrDefault(
                            OrigamiMod.ORIGAMI_DATA.get(),
                            OrigamiItemData.DEFAULT
                    );


            if (!data.hasVisualAsset()) {

                player.sendSystemMessage(
                        Component.literal(
                                "この折り紙には画像データが設定されていません"
                        )
                );

                return InteractionResult.FAIL;
            }


            if (!"WALL".equals(
                    data.useType()
            )) {

                player.sendSystemMessage(
                        Component.literal(
                                "この折り紙は設置用途ではありません"
                        )
                );

                return InteractionResult.FAIL;
            }


            if (!OrigamiVisualAssetStore.exists(
                    player.level()
                            .getServer(),
                    data.visualAssetId()
            )) {

                player.sendSystemMessage(
                        Component.literal(
                                "サーバーに折り紙画像が存在しません"
                        )
                );

                return InteractionResult.FAIL;
            }


            OrigamiDisplayEntity displayEntity =
                    new OrigamiDisplayEntity(
                            OrigamiMod
                                    .ORIGAMI_DISPLAY_ENTITY
                                    .get(),
                            player.level()
                    );


            displayEntity.setPos(
                    placementPosition
            );


            displayEntity.initialize(
                    data.visualAssetId(),
                    clickedFace,
                    data.backSideOutward(),
                    DisplayPlacement.angle(clickedFace, player.getDirection(), data.angle()),
                    stack
            );


            boolean added =
                    player.level()
                            .addFreshEntity(
                                    displayEntity
                            );


            if (!added) {

                player.sendSystemMessage(
                        Component.literal(
                                "折り紙の設置に失敗しました"
                        )
                );

                return InteractionResult.FAIL;
            }

            /*
             * Survivalでは設置時に1個消費する。
             * Creativeでは消費しない。
             */
            if (!player.hasInfiniteMaterials()) {

                stack.shrink(
                        1
                );
            }


            OrigamiMod.LOGGER.info(
                    "Placed OrigamiDisplayEntity: "
                            + "entityId={}, "
                            + "player={}, "
                            + "assetId={}, "
                            + "block={}, "
                            + "face={}, "
                            + "position={}, "
                            + "yaw={}",
                    displayEntity.getId(),
                    player.getUUID(),
                    data.visualAssetId(),
                    clickedPos,
                    clickedFace,
                    placementPosition,
                    displayEntity.getYRot()
            );


            player.sendSystemMessage(
                    Component.literal(
                            String.format(
                                    Locale.ROOT,
                                    "折り紙Entityを設置しました / %s / yaw=%.0f",
                                    clickedFace,
                                    displayEntity.getYRot()
                            )
                    )
            );
        }


        return InteractionResult.SUCCESS;
    }
}
