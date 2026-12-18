package com.nyankoro.origamimod.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.nyankoro.origamimod.ProjectorEntity;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

final class FinishedScreen extends OrigamiScreen {
    private final Screen parent;
    private final ProjectorEntity projector;
    private final List<FinishedPattern> rows = new ArrayList<>();
    private int page, pages;
    private Component status;

    static Component label(String key, Object... args) {
        return Component.translatable("gui.origamimod.finished." + key, args);
    }

    FinishedScreen(Screen parent) {
        this(parent, null);
    }

    FinishedScreen(Screen parent, ProjectorEntity projector) {
        super(projector == null ? label("library") : ProjectorScreen.text("choose"));
        this.parent = parent;
        this.projector = projector;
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
                addRenderableWidget(Button.builder(Component.literal(saved.name()), b -> select(archive))
                        .pos(x + 62, y + 4).size(area - 62, 22).build());
                if (projector != null) {
                    addRenderableWidget(Button.builder(ProjectorScreen.text("select"), b -> select(archive))
                            .pos(x + area - 94, y + 30).size(94, 20).build());
                    continue;
                }
                addRenderableWidget(Button.builder(label("photos", archive.work() == null ? 0 : archive.work().photos().size()),
                        b -> {
                            if (archive.work() == null) status = label("photo_legacy");
                            else minecraft.gui.setScreen(new PhotoScreen(this, archive));
                        }).pos(x + area - 181, y + 30).size(65, 20).build());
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
        int center = width / 2;
        if (projector != null) {
            addRenderableWidget(Button.builder(ProjectorScreen.text("off"), b -> ProjectorScreen.stop(projector))
                    .pos(x, y).size(38, 20).build());
            addRenderableWidget(Button.builder(ProjectorScreen.text("adjust"),
                    b -> minecraft.gui.setScreen(new ProjectionControls(this, projector)))
                    .pos(x + 42, y).size(42, 20).build()).active = projector.projection() != null;
        }
        addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); })
                .pos(center - 60, y).size(26, 20).build()).active = page > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); })
                .pos(center + 34, y).size(26, 20).build()).active = page + 1 < pages;
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), b -> onClose())
                .pos(x + area - 84, y).size(84, 20).build());
    }

    private void select(WorkArchive archive) {
        if (projector != null) {
            if (archive.work() == null) status = label("photo_legacy");
            else minecraft.gui.setScreen(new ProjectorScreen(this, projector, archive));
            return;
        }
        try {
            minecraft.gui.setScreen(new DrawingFoldScreen(this, archive, archive.cp()));
        } catch (IOException e) {
            status = label("error");
        }
    }

    private void confirmDelete(Path file, String name) {
        minecraft.gui.setScreen(new Confirmation(confirmed -> {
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
        g.centeredText(font, (page + 1) + "/" + pages, width / 2, height - 22, -1);
    }
}
