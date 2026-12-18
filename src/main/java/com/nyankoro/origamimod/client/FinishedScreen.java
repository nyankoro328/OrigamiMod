package com.nyankoro.origamimod.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

final class FinishedScreen extends Screen {
    private final Screen parent;
    private final List<FinishedPattern> rows = new ArrayList<>();
    private int page, pages;
    private Component status;

    static Component label(String key, Object... args) {
        return Component.translatable("gui.origamimod.finished." + key, args);
    }

    FinishedScreen(Screen parent) {
        super(label("library"));
        this.parent = parent;
    }

    @Override protected void init() {
        rows.clear();
        status = null;
        int count = Math.max(1, (height - 62) / 60);
        int x = Math.max(10, width / 2 - 155);
        int area = width - 2 * x;
        var folder = minecraft.gameDirectory.toPath().resolve("origami/finished");
        List<Path> files = List.of();
        if (Files.exists(folder)) {
            try (var stream = Files.list(folder)) {
                files = stream.filter(FinishedPattern::isFile)
                        .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed()
                                .thenComparing(Path::toString)).toList();
            } catch (IOException e) {
                status = label("error");
            }
        }
        pages = Math.max(1, Math.ceilDiv(files.size(), count));
        page = Math.min(page, pages - 1);
        if (files.isEmpty() && status == null) status = label("empty");
        for (int i = page * count; i < Math.min(files.size(), (page + 1) * count); i++) {
            var file = files.get(i);
            int y = 26 + rows.size() * 60;
            try {
                var archive = WorkArchive.open(file);
                var saved = archive.settings();
                rows.add(saved);
                addRenderableWidget(Button.builder(Component.literal(saved.name()), b -> {
                    try {
                        minecraft.gui.setScreen(new DrawingFoldScreen(this, archive, archive.cp()));
                    } catch (IOException e) {
                        status = label("error");
                    }
                }).pos(x + 62, y + 4).size(area - 62, 22).build());
                addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.local.rename"),
                        b -> minecraft.gui.setScreen(new FinishedSaveScreen(this, saved.name(), file)))
                        .pos(x + area - 112, y + 30).size(62, 20).build());
                addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.local.delete"),
                        b -> confirmDelete(file, saved.name()))
                        .pos(x + area - 46, y + 30).size(46, 20).build());
            } catch (IOException e) {
                rows.add(null);
            }
        }
        int y = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); })
                .pos(x, y).size(40, 20).build()).active = page > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); })
                .pos(x + 104, y).size(40, 20).build()).active = page + 1 < pages;
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), b -> onClose())
                .pos(x + area - 92, y).size(92, 20).build());
    }

    private void confirmDelete(Path file, String name) {
        minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            try {
                if (confirmed) FinishedPattern.trash(file);
                minecraft.gui.setScreen(this);
            } catch (IOException | SecurityException e) {
                minecraft.gui.setScreen(this);
                status = label("error");
            }
        }, label("delete_title"), label("trash", name)));
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractBackground(g, mx, my, partial);
        g.centeredText(font, status == null ? title : status, width / 2, 9, -1);
        int x = Math.max(10, width / 2 - 155), y = 26;
        for (var saved : rows) {
            if (saved == null) {
                g.text(font, label("error"), x, y + 20, 0xFFFF9999);
            } else {
                g.fill(x, y, x + FinishedPattern.SIZE, y + FinishedPattern.SIZE, 0xFFF2F2F2);
                for (var s : saved.thumbnail())
                    g.fill(x+s.xStart(), y+s.y(), x+s.xEnd()+1, y+s.y()+1, s.color());
                var use = Component.translatable("gui.origamimod.use." + saved.use().name().toLowerCase(Locale.ROOT));
                g.text(font, use, x + 66, y + 30, -1);
                g.text(font, saved.angle() + "°", x + 66, y + 42, 0xFFCCCCCC);
            }
            y += 60;
        }
        g.centeredText(font, (page + 1) + "/" + pages, x + 72, height - 22, -1);
    }
}
