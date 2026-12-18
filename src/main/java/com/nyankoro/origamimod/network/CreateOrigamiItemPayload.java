package com.nyankoro.origamimod.network;

import com.nyankoro.origamimod.origami.EquipmentLayout;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.Config;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.nyankoro.origamimod.origami.WorkInfo;
import com.nyankoro.origamimod.origami.OrigamiItemData;
import com.nyankoro.origamimod.origami.OrigamiUseType;
import com.nyankoro.origamimod.origami.OrigamiVisualAssetId;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.handling.IPayloadContext;



import com.nyankoro.origamimod.server.OrigamiVisualAssetStore;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.Equippable;

import java.util.UUID;


/*
 * Client -> Server
 *
 * 折り紙アイテムの作成要求。
 *
 * PNGやCP本体は含めず、
 * visualAssetIdだけをItemStackへ保存する。
 */
public record CreateOrigamiItemPayload(
        String displayName,
        String visualAssetId,
        OrigamiUseType useType,
        int frontColor,
        int backColor,
        int edgeColor,
        boolean backSideOutward,
        int angle,
        WorkInfo work,
        EquipmentLayout layout,
        UUID photoWork
) implements CustomPacketPayload {
    public CreateOrigamiItemPayload(String displayName, String visualAssetId, OrigamiUseType useType,
                                    int frontColor, int backColor, int edgeColor, boolean backSideOutward,
                                    int angle, WorkInfo work, EquipmentLayout layout) {
        this(displayName, visualAssetId, useType, frontColor, backColor, edgeColor,
                backSideOutward, angle, work, layout, null);
    }

    public boolean allowed(boolean allowPhotoPlacement) {
        return photoWork == null || (allowPhotoPlacement && useType == OrigamiUseType.WALL);
    }


    public static final int MAX_FILE_NAME_LENGTH =
            128;


    public static final int MAX_ASSET_ID_LENGTH =
            64;


    public static final
    CustomPacketPayload.Type<CreateOrigamiItemPayload>
            TYPE =
            new CustomPacketPayload.Type<>(
                    Identifier.fromNamespaceAndPath(
                            OrigamiMod.MODID,
                            "create_origami_item"
                    )
            );


    public static final
    StreamCodec<
            RegistryFriendlyByteBuf,
            CreateOrigamiItemPayload
            >
            STREAM_CODEC =
            StreamCodec.of(
                    CreateOrigamiItemPayload::encode,
                    CreateOrigamiItemPayload::decode
            );


    private static void encode(
            RegistryFriendlyByteBuf buffer,
            CreateOrigamiItemPayload payload
    ) {

        buffer.writeUtf(
                payload.displayName()
        );

        buffer.writeUtf(
                payload.visualAssetId()
        );


        buffer.writeEnum(
                payload.useType()
        );


        buffer.writeInt(
                payload.frontColor()
        );

        buffer.writeInt(
                payload.backColor()
        );

        buffer.writeInt(
                payload.edgeColor()
        );

        buffer.writeBoolean(
                payload.backSideOutward()
        );

        buffer.writeInt(
                payload.angle()
        );
        payload.work().write(buffer);
        EquipmentLayout.STREAM_CODEC.encode(buffer, payload.layout());
        buffer.writeBoolean(payload.photoWork() != null);
        if (payload.photoWork() != null) buffer.writeUUID(payload.photoWork());
    }


    private static CreateOrigamiItemPayload decode(
            RegistryFriendlyByteBuf buffer
    ) {

        String displayName =
                buffer.readUtf(
                        MAX_FILE_NAME_LENGTH
                );


        String visualAssetId =
                buffer.readUtf(
                        MAX_ASSET_ID_LENGTH
                );


        OrigamiUseType useType =
                buffer.readEnum(
                        OrigamiUseType.class
                );


        int frontColor =
                buffer.readInt();

        int backColor =
                buffer.readInt();

        int edgeColor =
                buffer.readInt();

        boolean backSideOutward =
                buffer.readBoolean();

        int angle =
                buffer.readInt();


        return new CreateOrigamiItemPayload(
                displayName,

                visualAssetId,
                useType,
                frontColor,
                backColor,
                edgeColor,
                backSideOutward,
                angle,
                WorkInfo.read(buffer),
                EquipmentLayout.STREAM_CODEC.decode(buffer),
                buffer.readBoolean() ? buffer.readUUID() : null
        );
    }


    @Override
    public CustomPacketPayload.Type<
            ? extends CustomPacketPayload
            > type() {

        return TYPE;
    }


    public static void handle(
            CreateOrigamiItemPayload payload,
            IPayloadContext context
    ) {

        if (!(context.player()
                instanceof ServerPlayer player)) {

            return;
        }


        if (!payload.allowed(Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean())) {
            player.sendSystemMessage(Component.translatable("gui.origamimod.finished.photo_disabled"));
            return;
        }

        if (!isValid(
                payload
        )) {

            OrigamiMod.LOGGER.warn(
                    "Rejected invalid origami create request from {}",
                    player.getName()
                            .getString()
            );

            return;
        }

        /*
         * 個々の折り紙作品を識別するID。
         *
         * 同じCP・同じ見た目から作っても、
         * 別々にアイテム化した作品には
         * 別のorigamiIdを発行する。
         */
        if (!OrigamiVisualAssetStore.exists(player.level().getServer(), payload.visualAssetId())) {
            player.sendSystemMessage(Component.translatable("gui.origamimod.settings.image"));
            return;
        }

        String origamiId =
                UUID.randomUUID()
                        .toString();

        ItemStack stack =
                new ItemStack(
                        OrigamiMod.ORIGAMI_ITEM.get()
                );


        /*
         * ItemStackへ作品情報を保存。
         *
         * origamiIdはまだ未使用。
         *
         * visualAssetIdが
         * Server保存済みfront/back PNGへの参照になる。
         */
        EquipmentSlot slot = payload.useType().vanillaSlot();
        if (slot != null) {
            stack.set(DataComponents.EQUIPPABLE, Equippable.builder(slot)
                    .setDamageOnHurt(false).build());
        }
        if (payload.useType() != OrigamiUseType.WALL && !payload.layout().equals(EquipmentLayout.DEFAULT)) {
            stack.set(OrigamiMod.EQUIPMENT_FIT.get(), payload.layout());
        }
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(payload.displayName()));
        if (payload.photoWork() != null) stack.set(OrigamiMod.PHOTO_WORK.get(), payload.photoWork());
        stack.set(
                OrigamiMod.ORIGAMI_DATA.get(),
                new OrigamiItemData(
                        origamiId,
                        OrigamiItemData.UNASSIGNED,
                        payload.visualAssetId(),
                        payload.useType()
                                .name(),
                        payload.frontColor(),
                        payload.backColor(),
                        payload.edgeColor(),
                        payload.backSideOutward(),
                        payload.angle(),
                        payload.work()
                )
        );


        // Charge only after validating the asset and constructing the output stack.
        if (!player.hasInfiniteMaterials()) {
            int slotIndex = paperSlot(player);
            if (slotIndex < 0 || player.getInventory().removeItem(slotIndex, 1).isEmpty()) {
                player.sendSystemMessage(Component.translatable("gui.origamimod.paper_required"));
                return;
            }
        }

        boolean inserted =
                player.getInventory()
                        .add(
                                stack
                        );


        if (!inserted) {

            player.drop(
                    stack,
                    false
            );
        }


        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
                SoundSource.PLAYERS, .6f, 1f);
        OrigamiMod.LOGGER.info(
                "Created origami item: "
                        + "player={}, "
                        + "name={}, "
                        + "visualAssetId={}, "
                        + "useType={}, "
                        + "angle={}",
                player.getName()
                        .getString(),
                payload.displayName(),
                payload.visualAssetId(),
                payload.useType(),
                payload.angle()
        );


        player.sendSystemMessage(
                Component.translatable("gui.origamimod.created", payload.displayName())
        );
    }


    public static int paperSlot(net.minecraft.world.entity.player.Player player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(net.minecraft.world.item.Items.PAPER)) return i;
        }
        return -1;
    }

    private static boolean isValid(
            CreateOrigamiItemPayload payload
    ) {

        if (payload.displayName() == null
                || payload.displayName()
                .isBlank()
                || payload.displayName()
                .length()
                > MAX_FILE_NAME_LENGTH) {

            return false;
        }

        if (!OrigamiVisualAssetId
                .isValidFormat(
                        payload.visualAssetId()
                )) {

            return false;
        }


        if (payload.useType() == null) {

            return false;
        }


        return payload.angle() >= 0
                && payload.angle() < 360;
    }
}
