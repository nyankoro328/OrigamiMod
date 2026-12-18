package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

record FinishedPattern(int version, String name, int[] selection, OrigamiAppearance colors,
                       OrigamiUseType use, EquipmentLayout fit, boolean back, int angle, double zoom,
                       List<OrigamiPreviewRasterizer.Span> thumbnail) {
    static final int VERSION = 2;
    static final int SIZE = 56;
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
        WorkArchive.open(file).rename(title);
    }

    boolean sameSettings(FinishedPattern other) {
        return name.equals(other.name) && Arrays.equals(selection, other.selection)
                && colors.equals(other.colors) && use == other.use && fit.equals(other.fit)
                && back == other.back && angle == other.angle && zoom == other.zoom;
    }

    FinishedPattern withName(String title) {
        return new FinishedPattern(version,title,selection,colors,use,fit,back,angle,zoom,thumbnail);
    }

    static FinishedPattern load(Path file) throws IOException {
        return WorkArchive.open(file).settings();
    }

    static byte[] data(Path file) throws IOException {
        return WorkArchive.open(file).cp();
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
