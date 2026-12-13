package com.nyankoro.origamimod.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class LocalPatternScreen extends Screen {
    private final OrigamiEditorScreen parent;
    private final Path folder;
    private record Row(Button open, Button rename, Button delete) {}
    private final List<Row> rows = new ArrayList<>();
    private List<Path> files = List.of();
    private List<Path> matches = List.of();
    private String search = "";
    private int page;
    private Button previous;
    private Button next;
    private Component error;

    LocalPatternScreen(OrigamiEditorScreen parent) {
        super(label("local.title"));
        this.parent = parent;
        folder = minecraft.gameDirectory.toPath().resolve("origami");
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("gui.origamimod." + key, args);
    }

    @Override
    protected void init() {
        int left = 12;
        int area = width - 2 * left;
        var input = addRenderableWidget(new EditBox(font, left, 26, area - 96, 20, label("library.search")));
        input.setMaxLength(255);
        input.setHint(label("library.hint"));
        input.setValue(search);
        input.setResponder(value -> {
            search = value;
            page = 0;
            filter();
        });
        addRenderableWidget(Button.builder(label("save.open"), b -> Util.getPlatform().openPath(folder))
                .pos(width - left - 92, 26).size(92, 20).build());
        rows.clear();
        for (int i = 0; i < Math.max(1, (height - 114) / 26); i++) {
            int row = i;
            int y = 68 + i * 26;
            var openButton = addRenderableWidget(Button.builder(Component.empty(), b -> open(entry(row)))
                    .pos(left, y).size(area - 118, 20).build());
            var renameButton = addRenderableWidget(Button.builder(label("local.rename"), b -> minecraft.gui.setScreen(new Rename(entry(row))))
                    .pos(width - left - 114, y).size(62, 20).build());
            var deleteButton = addRenderableWidget(Button.builder(label("local.delete"), b -> delete(entry(row)))
                    .pos(width - left - 48, y).size(48, 20).build());
            rows.add(new Row(openButton, renameButton, deleteButton));
        }
        int step = (area + 4) / 4;
        previous = addRenderableWidget(Button.builder(label("library.previous"), b -> { page--; refresh(); })
                .pos(left, height - 28).size(step - 4, 20).build());
        next = addRenderableWidget(Button.builder(label("library.next"), b -> { page++; refresh(); })
                .pos(left + step, height - 28).size(step - 4, 20).build());
        addRenderableWidget(Button.builder(label("library.reload"), b -> reload())
                .pos(left + step * 2, height - 28).size(step - 4, 20).build());
        addRenderableWidget(Button.builder(label("back"), b -> onClose())
                .pos(left + step * 3, height - 28).size(step - 4, 20).build());
        reload();
    }

    private void reload() {
        error = null;
        try {
            files = LocalPatterns.list(folder);
        } catch (IOException | java.io.UncheckedIOException | SecurityException ex) {
            files = List.of();
            error = label("library.failed");
        }
        filter();
    }

    private void filter() {
        String query = search.strip().toLowerCase(Locale.ROOT);
        matches = files.stream().filter(p -> LocalPatterns.name(p).toLowerCase(Locale.ROOT).contains(query)).toList();
        refresh();
    }

    private int lastPage() {
        return (matches.size() - 1) / rows.size();
    }

    private Path entry(int row) {
        return matches.get(page * rows.size() + row);
    }

    private void refresh() {
        page = Math.clamp(page, 0, lastPage());
        previous.active = page > 0;
        next.active = page < lastPage();
        for (int i = 0; i < rows.size(); i++) {
            boolean show = page * rows.size() + i < matches.size();
            var row = rows.get(i);
            if (show) row.open.setMessage(Component.literal(LocalPatterns.name(entry(i))));
            row.open.visible = show;
            row.rename.visible = show;
            row.delete.visible = show;
        }
    }

    private void open(Path file) {
        try {
            if (parent.loadCreasePattern(LocalPatterns.name(file), LocalPatterns.read(file))) {
                onClose();
                return;
            }
        } catch (IOException | SecurityException ignored) {
            // 一覧を開いたまま外部で削除された場合もここで通知する。
        }
        error = label("library.load_error");
    }

    private void delete(Path file) {
        minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            minecraft.gui.setScreen(this);
            if (!confirmed) return;
            try {
                LocalPatterns.trash(file);
                reload();
            } catch (IOException | SecurityException ex) {
                error = label("local.failed");
            }
        }, label("local.delete_title"), label("local.trash", LocalPatterns.name(file))));
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {
        super.extractBackground(g, x, y, tick);
        g.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        g.text(font, error != null ? error : label("library.matches", matches.size(), files.size()),
                12, 52, error != null ? 0xFFFF9999 : 0xFFCCCCCC);
        g.centeredText(font, label("library.page", page + 1, lastPage() + 1), width / 2, height - 43, 0xFFCCCCCC);
    }

    private final class Rename extends Screen {
        private final Path source;
        private String value;
        private Component message = label("save.extension");

        Rename(Path source) {
            super(label("local.rename"));
            this.source = source;
            String name = LocalPatterns.name(source);
            value = name.substring(0, name.length() - 3);
        }

        @Override
        protected void init() {
            int x = width / 2 - 120, y = height / 2;
            var box = addRenderableWidget(new EditBox(font, x, y - 24, 240, 20, label("save.name")));
            box.setMaxLength(252);
            box.setValue(value);
            box.setResponder(text -> value = text);
            addRenderableWidget(Button.builder(title, b -> {
                try {
                    LocalPatterns.rename(source, value);
                    LocalPatternScreen.this.search = "";
                    onClose();
                } catch (java.nio.file.FileAlreadyExistsException ex) {
                    message = label("save.exists");
                } catch (IOException | SecurityException | IllegalArgumentException ex) {
                    message = label("save.invalid");
                }
            }).pos(x, y + 20).size(118, 20).build());
            addRenderableWidget(Button.builder(label("back"), b -> onClose()).pos(x + 122, y + 20).size(118, 20).build());
            setInitialFocus(box);
        }

        @Override public void onClose() { minecraft.gui.setScreen(LocalPatternScreen.this); }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {
            super.extractBackground(g, x, y, tick);
            g.centeredText(font, title, width / 2, height / 2 - 44, 0xFFFFFFFF);
            g.centeredText(font, message, width / 2, height / 2 + 4, 0xFFCCCCCC);
        }
    }
}
