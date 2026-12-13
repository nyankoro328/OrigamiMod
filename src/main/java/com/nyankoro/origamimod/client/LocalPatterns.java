package com.nyankoro.origamimod.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class LocalPatterns {
    private LocalPatterns() {}

    static List<Path> list(Path folder) throws IOException {
        Files.createDirectories(folder);
        try (var files = Files.list(folder)) {
            return files.filter(LocalPatterns::isPattern)
                    .sorted(Comparator.comparing(LocalPatterns::name, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }
    }

    static String name(Path path) {
        return path.getFileName().toString();
    }

    private static boolean isPattern(Path file) {
        return name(file).toLowerCase(Locale.ROOT).endsWith(".cp")
                && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS);
    }

    static byte[] read(Path path) throws IOException {
        if (!isPattern(path)) throw new IOException("Not a local pattern");
        return Files.readAllBytes(path);
    }

    static Path rename(Path source, String name) throws IOException {
        if (!isPattern(source)) throw new IOException("Not a local pattern");
        return Files.move(source, source.resolveSibling(DrawingCp.fileName(name)));
    }

    // ゲーム内からの削除は復元できるように一覧の外に移す。
    static Path trash(Path source) throws IOException {
        if (!isPattern(source)) throw new IOException("Not a local pattern");
        Path trash = Files.createDirectories(source.getParent().resolve(".trash"));
        return Files.move(source, Files.createTempDirectory(trash, "cp-").resolve(source.getFileName()));
    }

    static void replace(Path source, byte[] data) throws IOException {
        if (!isPattern(source)) throw new IOException("Not a local pattern");
        Path folder = source.getParent();
        Path temp = Files.createTempFile(folder, "cp-", ".tmp");
        try {
            Files.write(temp, data);
            Path backup = trash(source);
            try {
                Files.move(temp, source);
            } catch (IOException | RuntimeException ex) {
                if (!Files.exists(source, LinkOption.NOFOLLOW_LINKS)) Files.move(backup, source);
                throw ex;
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // アイテム化時は同名同内容だけを再利用し、異なる作図は上書きしない。
    static Path keep(Path folder, String requested, byte[] data) throws IOException {
        String file = DrawingCp.fileName(requested);
        String stem = file.substring(0, file.length() - 3);
        for (int i = 1; ; i++) {
            String candidate = i == 1 ? file : stem + " (" + i + ").cp";
            Path path = folder.resolve(candidate);
            if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                if (isPattern(path) && Files.size(path) == data.length && Arrays.equals(read(path), data)) {
                    return path;
                }
                continue;
            }
            return DrawingCp.save(folder, candidate, data);
        }
    }
}
