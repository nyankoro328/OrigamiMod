package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.ProjectorEntity;
import com.nyankoro.origamimod.network.SetProjection;
import com.nyankoro.origamimod.network.VisualAssetQuery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import java.io.*;
import java.util.concurrent.CompletableFuture;

public final class ProjectorScreen extends OrigamiScreen {
    private final FinishedScreen parent;
    private final ProjectorEntity projector;
    private final WorkArchive archive;
    private int mode, widthPx, heightPx, waitTicks;
    private long request;
    private Identifier texture;
    private ProjectionImage image;
    private Component status;

    public static void open(ProjectorEntity projector) {
        Minecraft.getInstance().gui.setScreen(new FinishedScreen(null, projector));
    }

    static void stop(ProjectorEntity projector) {
        if (!projector.isRemoved()) ClientPacketDistributor.sendToServer(new SetProjection(projector.getBlockPos(), null));
        Minecraft.getInstance().gui.setScreen(null);
    }

    static Component text(String key, Object... args) {
        return Component.translatable("gui.origamimod.projector." + key, args);
    }

    ProjectorScreen(FinishedScreen parent, ProjectorEntity projector, WorkArchive archive) {
        super(Component.literal(archive.settings().name()));
        this.parent = parent;
        this.projector = projector;
        this.archive = archive;
        var current = projector.projection();
        mode = archive.work().photos().isEmpty() ? 1 : 2;
        if (current != null && current.work().equals(archive.work().id())
                && current.mode() < count()) mode = current.mode();
    }

    private int count() { return 2 + archive.work().photos().size(); }

    @Override protected void init() {
        int x = width / 2, y = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> change(-1))
                .pos(x - 112, y - 25).size(35, 20).build()).active = waitTicks == 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> change(1))
                .pos(x + 77, y - 25).size(35, 20).build()).active = waitTicks == 0;
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), b -> onClose())
                .pos(x - 112, y).size(108, 20).build());
        addRenderableWidget(Button.builder(text("apply"), b -> apply())
                .pos(x + 4, y).size(108, 20).build()).active = texture != null && waitTicks == 0;
        if (image == null && status == null) load();
    }

    private void change(int step) {
        release();
        mode = Math.floorMod(mode + step, count());
        image = null;
        status = null;
        rebuildWidgets();
    }

    private void load() {
        status = text("loading");
        int selected = mode;
        long token = ++request;
        CompletableFuture.supplyAsync(() -> {
            try {
                return ProjectionImage.load(archive, selected);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).whenCompleteAsync((result, error) -> {
            if (minecraft.gui.screen() != this || token != request) return;
            try {
                if (error != null) throw new IOException(error);
                var images = result.images();
                var bytes = result.projection().back() ? images.backPng() : images.frontPng();
                var nativeImage = NativeImage.read(new ByteArrayInputStream(bytes));
                widthPx = nativeImage.getWidth();
                heightPx = nativeImage.getHeight();
                texture = Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "dynamic/projection");
                minecraft.getTextureManager().register(texture, new DynamicTexture(texture::toString, nativeImage));
                image = result;
                status = null;
            } catch (IOException | RuntimeException ex) {
                release();
                status = text("error");
            }
            rebuildWidgets();
        }, minecraft);
    }

    private void apply() {
        request = System.nanoTime();
        waitTicks = 200;
        status = text("loading");
        rebuildWidgets();
        ClientPacketDistributor.sendToServer(new VisualAssetQuery(image.images().visualAssetId(), request));
    }

    void assetChecked(VisualAssetQuery.Result result) {
        if (waitTicks == 0 || request != result.requestId()) return;
        waitTicks = 0;
        try {
            if (projector.isRemoved()) throw new IllegalStateException();
            if (!result.stored()) OrigamiVisualAssetUploader.upload(image.images());
            ClientPacketDistributor.sendToServer(new SetProjection(projector.getBlockPos(), image.projection()));
            minecraft.gui.setScreen(null);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            status = text("error");
            rebuildWidgets();
        }
    }

    @Override public void tick() {
        if (waitTicks > 0 && --waitTicks == 0) {
            status = text("error");
            rebuildWidgets();
        }
    }

    private void release() {
        if (texture != null) minecraft.getTextureManager().release(texture);
        texture = null;
    }
    @Override public void removed() { release(); super.removed(); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractBackground(g, mx, my, partial);
        int x = width / 2;
        g.centeredText(font, font.plainSubstrByWidth(title.getString(), width - 24), x, 8, -1);
        Component label = switch (mode) {
            case 0 -> text("pattern");
            case 1 -> text("folded");
            default -> text("photo", mode - 1, count() - 2);
        };
        g.centeredText(font, label, x, height - 47, -1);
        if (status != null) g.centeredText(font, status, x, 23, 0xFFBDEFFF);
        if (texture == null) return;
        var p = image.projection();
        double angle = Math.toRadians(p.angle());
        double factor = Math.abs(Math.cos(angle)) + Math.abs(Math.sin(angle));
        double scale = Math.min(width - 24, height - 100) / (factor * Math.max(widthPx, heightPx));
        int w = Math.max(1, (int) (widthPx * scale / 2)), h = Math.max(1, (int) (heightPx * scale / 2));
        g.pose().pushMatrix();
        g.pose().translate(x, (height - 20) / 2f).rotate((float) angle);
        g.blit(texture, -w, -h, w, h, p.back() ? 1f : 0f, p.back() ? 0f : 1f, 0f, 1f);
        g.pose().popMatrix();
    }
}
