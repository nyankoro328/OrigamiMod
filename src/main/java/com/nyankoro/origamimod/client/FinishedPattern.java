package com.nyankoro.origamimod.client;

import com.google.gson.Gson;
import com.nyankoro.origamimod.origami.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

record FinishedPattern(int version, String name, int[] selection, OrigamiAppearance colors,
                       OrigamiUseType use, EquipmentLayout fit, boolean back, int angle, double zoom,
                       List<OrigamiPreviewRasterizer.Span> thumbnail) {
    static final int VERSION = 2;
    static final int SIZE = 56;
    private static final Gson JSON = new Gson();
    private static final int MAX_CP = 16 << 20, MAX_INFO = 2 << 20;

    FinishedPattern {
        if ((version != 1 && version != VERSION) || name.length() > 128 || !DrawingCp.fileName(name).equals(name + ".cp")
                || colors == null || use == null || fit.left() == null || fit.right() == null
                || angle < 0 || angle >= 360 || !(zoom >= .25 && zoom <= 3)
                || Arrays.stream(selection).anyMatch(i -> i < 0 || i >= 4096)
                || thumbnail.size() > SIZE * SIZE || thumbnail.stream().anyMatch(s ->
                s.y() < 0 || s.y() >= SIZE || s.xStart() < 0 || s.xEnd() >= SIZE || s.xStart() > s.xEnd()))
            throw new IllegalArgumentException("Invalid finished pattern");
        // 旧形式の裏面は表示面基準。保存済みサムネイルと同じ向きを保つ。
        if (version == 1 && back) angle = Math.floorMod(-angle, 360);
        version = VERSION;
        selection = selection.clone();
        thumbnail = List.copyOf(thumbnail);
    }

    static boolean isFile(Path file) {
        return file.getFileName().toString().endsWith(".origami")
                && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS);
    }

    static Path trash(Path file) throws IOException {
        if (!isFile(file)) throw new IOException("Missing finished pattern");
        Path trash = Files.createDirectories(file.getParent().resolve(".trash"));
        return Files.move(file, Files.createTempDirectory(trash, "finished-").resolve(file.getFileName()));
    }

    static void rename(Path file, String title) throws IOException {
        if (!isFile(file)) throw new IOException("Missing finished pattern");
        var old = load(file);
        if (old.name.equals(title)) return;
        var updated = new FinishedPattern(old.version, title, old.selection, old.colors, old.use,
                old.fit, old.back, old.angle, old.zoom, old.thumbnail);
        var time = Files.getLastModifiedTime(file);
        Path tmp = updated.writeTemp(file.getParent(), data(file));
        try {
            Files.setLastModifiedTime(tmp, time);
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    Path save(Path folder, byte[] cp) throws IOException {
        Path tmp = writeTemp(folder, cp);
        try {
            return Files.move(tmp, folder.resolve(UUID.randomUUID() + ".origami"));
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private Path writeTemp(Path folder, byte[] cp) throws IOException {
        byte[] info = JSON.toJson(this).getBytes(StandardCharsets.UTF_8);
        if (cp.length == 0 || cp.length > MAX_CP || info.length > MAX_INFO) throw new IOException("Size limit");
        Files.createDirectories(folder);
        Path tmp = Files.createTempFile(folder, "save-", ".tmp");
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
                zip.putNextEntry(new ZipEntry("settings.json"));
                zip.write(info);
                zip.putNextEntry(new ZipEntry("pattern.cp"));
                zip.write(cp);
            }
            return tmp;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
    }

    private static byte[] read(Path file, String key, int limit) throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            var entry = zip.getEntry(key);
            if (entry == null || entry.getSize() <= 0 || entry.getSize() > limit) throw new IOException(key);
            try (var in = zip.getInputStream(entry)) {
                byte[] bytes = in.readNBytes((int)entry.getSize());
                var crc = new CRC32();
                crc.update(bytes);
                if (bytes.length != entry.getSize() || crc.getValue() != entry.getCrc()) throw new IOException(key);
                return bytes;
            }
        }
    }

    static FinishedPattern load(Path file) throws IOException {
        try {
            return Objects.requireNonNull(JSON.fromJson(new String(read(file, "settings.json", MAX_INFO),
                    StandardCharsets.UTF_8), FinishedPattern.class));
        } catch (RuntimeException e) {
            throw new IOException("Invalid settings", e);
        }
    }

    static byte[] data(Path file) throws IOException {
        return read(file, "pattern.cp", MAX_CP);
    }

    LayerGroups restore(FoldSearch search, byte[] data) throws Exception {
        if (selection.length == 0) return null;
        var model = search.groups(data, false);
        if (model.size() != selection.length) throw new IOException("Layer groups changed");
        for (int i = 0; i < model.size(); i++) {
            while (model.count(i) <= selection[i]) {
                if (Thread.interrupted()) throw new InterruptedException();
                if (model.complete(i) || model.limited(i)) throw new IOException("Missing layer order");
                model.advance(i, selection[i] + 1);
            }
            // 比較画面を再度開いた時に先頭の解でもマーカーを表示できるようにする。
            if (model.count(i) == 1 && !model.complete(i)) model.advance(i, 2);
        }
        return model;
    }
}
