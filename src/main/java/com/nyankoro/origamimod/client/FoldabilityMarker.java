package com.nyankoro.origamimod.client;

import origami.crease_pattern.FlatFoldabilityViolation;
import origami.crease_pattern.LittleBigLittleViolation;
import origami.crease_pattern.element.LineColor;

import java.awt.BasicStroke;
import java.awt.Polygon;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

// Orieditaの詳細マーカー。半GUI単位の横線に変換しておき、移動・拡大時は中心だけを動かす。
record FoldabilityMarker(double x, double y, String reason, int color, List<Bar> bars) {
    record Bar(int x, int y, int right, int bottom) {}

    private static final BasicStroke STROKE = new BasicStroke(1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL);
    private static final List<Bar> TRIANGLE = raster(new Polygon(new int[]{0,-10,10}, new int[]{-10,7,7}, 3));
    private static final List<Bar> SQUARE = List.of(new Bar(-9,-9,9,9));
    private static final Shape CIRCLE = new Ellipse2D.Double(-11,-11,22,22);
    private static final List<Bar> DISC = raster(CIRCLE);
    private static final List<Bar> RING = raster(STROKE.createStrokedShape(CIRCLE));

    static FoldabilityMarker of(FlatFoldabilityViolation issue) {
        int color = switch (issue.getColor()) {
            case NOT_ENOUGH_MOUNTAIN -> 0xA8FF0000;
            case NOT_ENOUGH_VALLEY -> 0xA80000FF;
            case UNKNOWN -> 0xA8FF0093;
            default -> 0xB0808080;
        };
        var p = issue.getPoint();
        double x = p.getX(), y = p.getY();
        return switch (issue.getViolatedRule()) {
            case NUMBER_OF_FOLDS -> new FoldabilityMarker(x, y, "gui.origamimod.marker.count", color, TRIANGLE);
            case MAEKAWA -> new FoldabilityMarker(x, y, "gui.origamimod.marker.maekawa", color, SQUARE);
            case ANGLES -> new FoldabilityMarker(x, y, "gui.origamimod.marker.kawasaki", color,
                    issue.getColor() == FlatFoldabilityViolation.Color.CORRECT ? RING : DISC);
            case LITTLE_BIG_LITTLE -> new FoldabilityMarker(x, y, "gui.origamimod.marker.adjacent", color,
                    issue instanceof LittleBigLittleViolation lbl ? sectors(lbl) : RING);
            case NONE -> throw new IllegalArgumentException("Expected a violated rule");
        };
    }

    private static List<Bar> sectors(LittleBigLittleViolation issue) {
        var lines = issue.getLineSegments();
        var invalid = issue.getViolatingLBL();
        var outlines = new Path2D.Double();
        var fills = new Path2D.Double();
        for (int i = 0; i < lines.length; i++) {
            if (i == lines.length - 1 && lines[i].getColor() == LineColor.BLACK_0) break;
            var triangle = new Path2D.Double();
            triangle.moveTo(0, 0);
            for (int j = i; j <= i + 1; j++) {
                var line = lines[j % lines.length];
                double scale = 15 / line.determineLength();
                triangle.lineTo(line.determineDeltaX() * scale, line.determineDeltaY() * scale);
            }
            triangle.closePath();
            outlines.append(triangle, false);
            if (invalid[i]) fills.append(triangle, false);
        }
        return raster(STROKE.createStrokedShape(outlines), fills);
    }

    private static List<Bar> raster(Shape... shapes) {
        List<Bar> result = new ArrayList<>();
        for (int y = -16; y < 16; y++) {
            int start = -17;
            for (int x = -16; x <= 16; x++) {
                boolean inside = false;
                for (Shape shape : shapes) {
                    if (shape.contains(x + 0.5, y + 0.5)) {
                        inside = true;
                        break;
                    }
                }
                if (inside && start == -17) start = x;
                if (!inside && start != -17) {
                    result.add(new Bar(start, y, x, y + 1));
                    start = -17;
                }
            }
        }
        return List.copyOf(result);
    }
}
