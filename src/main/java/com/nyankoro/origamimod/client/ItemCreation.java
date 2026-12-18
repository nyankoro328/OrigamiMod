package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.network.CreateOrigamiItemPayload;
import com.nyankoro.origamimod.network.VisualAssetQuery;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

record ItemCreation(long id, OrigamiPngExporter.ExportResult images, CreateOrigamiItemPayload item) {
    static void showCost(net.minecraft.client.gui.components.Button button) {
        var player = Minecraft.getInstance().player;
        if (player != null && !player.hasInfiniteMaterials()) {
            button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                    Component.translatable("gui.origamimod.paper_required")));
        }
    }

    static boolean hasPaper() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (player.hasInfiniteMaterials() || CreateOrigamiItemPayload.paperSlot(player) >= 0) return true;
        player.sendSystemMessage(Component.translatable("gui.origamimod.paper_required"));
        return false;
    }

    static ItemCreation query(OrigamiPngExporter.ExportResult images, CreateOrigamiItemPayload item) {
        var request = new ItemCreation(System.nanoTime(), images, item);
        ClientPacketDistributor.sendToServer(new VisualAssetQuery(images.visualAssetId(), request.id()));
        return request;
    }

    void send(boolean stored) {
        if (!stored) OrigamiVisualAssetUploader.upload(images);
        ClientPacketDistributor.sendToServer(item);
    }
}
