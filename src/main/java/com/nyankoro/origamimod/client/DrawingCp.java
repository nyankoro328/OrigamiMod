package com.nyankoro.origamimod.client;

import origami.crease_pattern.FoldLineSet;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.regex.Pattern;

final class DrawingCp {
    private static final Pattern RESERVED = Pattern.compile(
            "(?i)(CON|PRN|AUX|NUL|CLOCK\\$|CONIN\\$|CONOUT\\$|(?:COM|LPT)[0-9¹²³]) *(?:\\..*)?");

    private DrawingCp() {}

    // 折り計算向けの絞り込み前に、分割済みの外周と未接続の線も含めて書き出す。
    static byte[] encode(FoldLineSet pattern) {
        var cp = new StringBuilder();
        for (int i = 1; i <= pattern.getTotal(); i++) {
            var line = pattern.get(i);
            int type = switch (line.getColor()) {
                case BLACK_0 -> 1;
                case RED_1 -> 2;
                case BLUE_2 -> 3;
                default -> 4;
            };
            cp.append(type).append(' ').append(line.getA().getX()).append(' ').append(line.getA().getY())
                    .append(' ').append(line.getB().getX()).append(' ').append(line.getB().getY()).append('\n');
        }
        return cp.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String fileName(String input) {
        String name = input.strip();
        if (name.toLowerCase(Locale.ROOT).endsWith(".cp")) {
            name = name.substring(0, name.length() - 3).strip();
        }
        if (name.isEmpty() || name.endsWith(".") || RESERVED.matcher(name).matches()
                || name.chars().anyMatch(c -> c < 32 || "\\/:*?\"<>|".indexOf(c) >= 0)) {
            throw new IllegalArgumentException("ファイル名を確認してください");
        }
        return name + ".cp";
    }

    static Path save(Path folder, String input, byte[] data) throws IOException {
        Path path = folder.resolve(fileName(input));
        Files.createDirectories(folder);
        return Files.write(path, data, StandardOpenOption.CREATE_NEW);
    }
}
