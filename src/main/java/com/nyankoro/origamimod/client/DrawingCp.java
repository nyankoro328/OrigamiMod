package com.nyankoro.origamimod.client;

import origami.crease_pattern.FoldLineSet;
import origami.crease_pattern.LineSegmentSet;
import origami.crease_pattern.element.LineColor;
import origami.crease_pattern.element.Point;
import origami.crease_pattern.element.LineSegment;
import origami.crease_pattern.worker.linesegmentset.IntersectDivide;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.TreeMap;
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

    // 試し折りの連結判定を通さず、補助線や未接続の線も編集対象にする。
    static LineSegmentSet decode(byte[] data) {
        var lines = new LineSegmentSet();
        var edges = new ArrayList<TreeMap<Double, Double>>();
        for (int i = 0; i < 4; i++) edges.add(new TreeMap<>());
        for (var row : new String(data, StandardCharsets.UTF_8).lines().toList()) {
            if (row.isBlank()) continue;
            var fields = row.strip().split("\\s+");
            if (fields.length != 5) throw new IllegalArgumentException("Invalid CP row");
            var color = switch (fields[0]) {
                case "1" -> LineColor.BLACK_0;
                case "2" -> LineColor.RED_1;
                case "3" -> LineColor.BLUE_2;
                case "4" -> LineColor.CYAN_3;
                default -> throw new IllegalArgumentException("Unsupported CP line type");
            };
            double x = coordinate(fields[1]), y = coordinate(fields[2]);
            double u = coordinate(fields[3]), v = coordinate(fields[4]);
            if (x == u && y == v) continue;
            if (color == LineColor.BLACK_0) {
                boolean vertical = x == u && Math.abs(x) == 200;
                if (!vertical && !(y == v && Math.abs(y) == 200)) {
                    throw new IllegalArgumentException("Non-square boundary");
                }
                int side = vertical ? (x < 0 ? 0 : 1) : (y < 0 ? 2 : 3);
                double a = vertical ? y : x, b = vertical ? v : u;
                if (edges.get(side).put(Math.min(a, b), Math.max(a, b)) != null) {
                    throw new IllegalArgumentException("Duplicate boundary");
                }
            }
            lines.addLine(new Point(x, y), new Point(u, v), color);
        }
        for (var edge : edges) {
            double end = -200;
            for (var part : edge.entrySet()) {
                if (Math.abs(part.getKey() - end) > 1e-7) throw new IllegalArgumentException("Broken boundary");
                end = part.getValue();
            }
            if (end != 200) throw new IllegalArgumentException("Incomplete boundary");
        }
        try {
            IntersectDivide.apply(lines);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        // 交点分割で外周が 200.00000000000003 等になる場合も境界へ戻す。
        for (int i = 0; i < lines.getNumLineSegments(); i++) {
            var line = lines.get(i);
            lines.set(i, new LineSegment(
                    boundary(line.getA()), boundary(line.getB()), line.getColor()));
        }
        return lines;
    }

    private static double coordinate(String field) {
        return coordinate(Double.parseDouble(field));
    }

    private static Point boundary(Point p) {
        return new Point(coordinate(p.getX()), coordinate(p.getY()));
    }

    private static double coordinate(double value) {
        if (!Double.isFinite(value) || Math.abs(value) > 200.0000001) {
            throw new IllegalArgumentException("Point outside drawing area");
        }
        return Math.abs(Math.abs(value) - 200) < 1e-7 ? Math.copySign(200, value) : value;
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
