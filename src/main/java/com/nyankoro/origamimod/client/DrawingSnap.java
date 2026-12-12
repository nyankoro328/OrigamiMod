package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiVertex;

import java.util.List;

final class DrawingSnap {
    private static final double RADIUS = 5.0;
    private static final double SIDE = 400.0;
    private static final double HALF = SIDE / 2;
    // 外周の線分を順に結ぶため、左上から時計回りに並べる。
    static final List<OrigamiVertex> CORNERS = List.of(
            new OrigamiVertex(-HALF, -HALF), new OrigamiVertex(HALF, -HALF),
            new OrigamiVertex(HALF, HALF), new OrigamiVertex(-HALF, HALF));

    record Target(OrigamiVertex point, boolean vertex) {}

    private DrawingSnap() {}

    static boolean sameEdge(OrigamiVertex a, OrigamiVertex b) {
        return (a.x() == b.x() && Math.abs(a.x()) == HALF)
                || (a.y() == b.y() && Math.abs(a.y()) == HALF);
    }

    static double screen(double coordinate, int origin, int size) {
        return origin + (coordinate + HALF) * size / SIDE;
    }

    static OrigamiVertex paper(double mouseX, double mouseY, DrawingCamera camera) {
        return new OrigamiVertex(
                Math.clamp((mouseX - camera.left()) * SIDE / camera.size() - HALF, -HALF, HALF),
                Math.clamp((mouseY - camera.top()) * SIDE / camera.size() - HALF, -HALF, HALF));
    }

    static Target nearest(double mouseX, double mouseY, DrawingCamera camera, DrawingGrid grid,
                          boolean visible, Iterable<OrigamiVertex> vertices) {
        int size = camera.size();
        double x = (mouseX - camera.left()) * SIDE / size - HALF;
        double y = (mouseY - camera.top()) * SIDE / size - HALF;
        double distance = RADIUS * SIDE / size;
        Target best = null;
        for (OrigamiVertex vertex : vertices) {
            double d = Math.hypot(vertex.x() - x, vertex.y() - y);
            if (d <= distance) {
                best = new Target(vertex, true);
                distance = d;
            }
        }
        if (visible) {
            int step = grid.displayStep(size);
            double gx = nearestAxis(x, grid.divisions(), step);
            double gy = nearestAxis(y, grid.divisions(), step);
            double d = Math.hypot(gx - x, gy - y);
            if (d < distance || (best == null && d <= distance)) {
                return new Target(new OrigamiVertex(gx, gy), false);
            }
        }
        return best;
    }

    // 間引き幅で割り切れない場合も、最後の格子線と外周の近い方を選ぶ。
    private static double nearestAxis(double value, int divisions, int step) {
        double index = Math.clamp((value + HALF) * divisions / SIDE, 0, divisions);
        int lower = (int) (index / step) * step;
        int upper = Math.min(lower + step, divisions);
        int nearest = index - lower < upper - index ? lower : upper;
        return SIDE * nearest / divisions - HALF;
    }
}
