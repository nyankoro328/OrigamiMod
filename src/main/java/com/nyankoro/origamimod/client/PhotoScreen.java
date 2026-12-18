package com.nyankoro.origamimod.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.Config;
import com.nyankoro.origamimod.network.CreateOrigamiItemPayload;
import com.nyankoro.origamimod.network.VisualAssetQuery;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import com.nyankoro.origamimod.origami.OrigamiUseType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;

import static com.nyankoro.origamimod.client.FinishedScreen.label;

final class PhotoScreen extends OrigamiScreen {
    private final OrigamiScreen parent;
    private final WorkArchive archive;
    private final List<String> paths;
    private final Map<String, byte[]> added = new HashMap<>();
    private int index, imageWidth, imageHeight;
    private Identifier texture;
    private Component status;
    private boolean busy;
    private ItemCreation pending;
    private int waitTicks;

    PhotoScreen(GalleryScreen parent, BundledPatterns.Pattern pattern) {
        super(Component.literal(pattern.work().title()));
        this.parent = parent;
        archive = null;
        paths = pattern.photos();
    }

    PhotoScreen(FinishedScreen parent, WorkArchive archive) {
        super(Component.literal(archive.settings().name()));
        this.parent = parent;
        this.archive = archive;
        paths = new ArrayList<>(archive.work().photos());
    }

    @Override protected void init() {
        int x = width / 2, y = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> select(index - 1))
                .pos(x - 95, y - 25).size(35, 20).build()).active = !busy && paths.size() > 1;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> select(index + 1))
                .pos(x + 60, y - 25).size(35, 20).build()).active = !busy && paths.size() > 1;
        if (archive == null) {
            addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), b -> onClose())
                    .pos(x - 60, y).size(120, 20).build());
            if (texture == null) preview();
            return;
        }
        boolean enabled = Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean();
        boolean changed = !paths.equals(archive.work().photos());
        int step = enabled ? 63 : 98;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(x - 145, y).size(step - 4, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.local.delete"), b -> {
            added.remove(paths.remove(index));
            select(Math.min(index, paths.size() - 1));
        }).pos(x - 145 + step, y).size(step - 4, 20).build()).active = !busy && !paths.isEmpty();
        addRenderableWidget(Button.builder(label("photo_save"), b -> save())
                .pos(x - 145 + 2 * step, y).size(step - 4, 20).build()).active = !busy && changed;
        if (texture == null && !paths.isEmpty()) preview();
        if (enabled) {
            var print = addRenderableWidget(Button.builder(label("photo_print"), b -> printPhoto())
                    .pos(x + 44, y).size(101, 20).build());
            print.active = !busy && !changed && texture != null;
            if (changed) print.setTooltip(net.minecraft.client.gui.components.Tooltip.create(label("photo_save_first")));
            else ItemCreation.showCost(print);
        }
    }

    private void printPhoto() {
        if (busy || archive == null || !paths.equals(archive.work().photos())) return;
        if (!Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean()) {
            status = label("photo_disabled");
            return;
        }
        if (!ItemCreation.hasPaper()) {
            status = Component.translatable("gui.origamimod.paper_required");
            return;
        }
        int mode = index + 2;
        busy = true;
        status = label("photo_loading");
        rebuildWidgets();
        CompletableFuture.supplyAsync(() -> {
            try {
                return ProjectionImage.load(archive, mode);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).whenCompleteAsync((photo, error) -> {
            if (minecraft.gui.screen() != this) return;
            if (error != null || !Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean()) {
                finishPrint(label(error == null ? "photo_disabled" : "photo_error"));
                return;
            }
            var work = archive.work();
            var item = new CreateOrigamiItemPayload(archive.settings().name(), photo.images().visualAssetId(),
                    OrigamiUseType.WALL, -1, -1, 0xFF202020, false, 0, work.credits(),
                    EquipmentLayout.DEFAULT, work.id());
            pending = ItemCreation.query(photo.images(), item);
            waitTicks = 200;
        }, minecraft);
    }

    void assetChecked(VisualAssetQuery.Result result) {
        if (pending == null || result.requestId() != pending.id()) return;
        if (!Config.ALLOW_PHOTO_PLACEMENT.getAsBoolean()) {
            finishPrint(label("photo_disabled"));
            return;
        }
        try {
            pending.send(result.stored());
            finishPrint(null);
        } catch (IllegalArgumentException e) {
            finishPrint(label("photo_error"));
        }
    }

    private void finishPrint(Component message) {
        pending = null;
        busy = false;
        status = message;
        rebuildWidgets();
    }

    @Override public void tick() {
        if (pending != null && --waitTicks <= 0) finishPrint(label("photo_error"));
    }

    private void select(int next) {
        index = paths.isEmpty() ? 0 : Math.floorMod(next, paths.size());
        status = null;
        release();
        rebuildWidgets();
    }

    private void preview() {
        String key = paths.get(index);
        try {
            byte[] png = archive == null ? BundledPatterns.photo(key).png() : added.get(key);
            if (png == null) png = WorkPhoto.convert(archive.image(key)).png();
            var image = NativeImage.read(new ByteArrayInputStream(png));
            imageWidth = image.getWidth();
            imageHeight = image.getHeight();
            texture = Identifier.fromNamespaceAndPath(OrigamiMod.MODID, "dynamic/work_photo");
            minecraft.getTextureManager().register(texture, new DynamicTexture(texture::toString, image));
        } catch (IOException | RuntimeException e) {
            status = label("photo_error");
        }
    }

    @Override public void onFilesDrop(List<Path> files) {
        if (archive == null || busy || files.isEmpty()) return;
        if (files.size() + paths.size() > WorkArchive.MAX_PHOTOS) {
            status = label("photo_limit");
            return;
        }
        var batch = List.copyOf(files);
        busy = true;
        status = label("photo_loading");
        rebuildWidgets();
        CompletableFuture.supplyAsync(() -> {
            var photos = new LinkedHashMap<String, byte[]>();
            try {
                for (Path file : batch) {
                    var photo = WorkPhoto.load(file);
                    photos.put(photo.path(), photo.png());
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return photos;
        }).whenCompleteAsync((photos, error) -> {
            if (minecraft.gui.screen() != this) return;
            busy = false;
            if (error != null) {
                status = label("photo_error");
                rebuildWidgets();
                return;
            }
            photos.keySet().removeAll(paths);
            if (photos.isEmpty()) {
                status = label("photo_duplicate");
                rebuildWidgets();
                return;
            }
            int first = paths.size();
            paths.addAll(photos.keySet());
            added.putAll(photos);
            select(first);
        }, minecraft);
    }

    private void save() {
        try {
            archive.savePhotos(paths, added);
            onClose();
        } catch (IOException | SecurityException e) {
            status = label("error");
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
        g.centeredText(font, label(archive == null ? "photo_bundled" : "photo_hint"), x, 22, 0xFFBDEFFF);
        if (status != null) g.centeredText(font, status, x, 35, busy ? -1 : 0xFFFF9999);
        g.centeredText(font, (paths.isEmpty() ? 0 : index + 1) + " / " + paths.size(), x, height - 47, -1);
        if (texture == null) return;
        double scale = Math.min((width - 24.0) / imageWidth, (height - 108.0) / imageHeight);
        int w = Math.max(1, (int) (imageWidth * scale)), h = Math.max(1, (int) (imageHeight * scale));
        int left = x - w / 2, top = (height - 12 - h) / 2;
        g.fill(left, top, left + w, top + h, 0xFF58616C);
        g.blit(texture, left, top, left + w, top + h, 0f, 1f, 0f, 1f);
    }
}
