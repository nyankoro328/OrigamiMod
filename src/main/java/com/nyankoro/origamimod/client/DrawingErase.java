package com.nyankoro.origamimod.client;

import java.awt.geom.Line2D;
import java.util.BitSet;

// 押下から解放までの削除操作。判定はGUI座標で行う。
record DrawingErase(double x, double y) {
    private static final double DRAG_THRESHOLD = 3;
    private static final double PICK_RADIUS = 3;

    boolean isBox(double endX, double endY) {
        return Math.hypot(endX - x, endY - y) >= DRAG_THRESHOLD;
    }

    BitSet targets(DrawingDocument document, DrawingCamera camera, double endX, double endY) {
        BitSet hits = new BitSet();
        boolean box = isBox(endX, endY);
        double best = PICK_RADIUS;
        int left = camera.left();
        int top = camera.top();
        int size = camera.size();
        for (var line : document.lines()) {
            double ax = DrawingSnap.screen(line.a().x(), left, size);
            double ay = DrawingSnap.screen(line.a().y(), top, size);
            double bx = DrawingSnap.screen(line.b().x(), left, size);
            double by = DrawingSnap.screen(line.b().y(), top, size);
            if (box) {
                if (touches(endX, endY, ax, ay, bx, by)) hits.set(line.index());
            } else {
                double distance = Line2D.ptSegDist(ax, ay, bx, by, x, y);
                if (distance <= best) {
                    hits.clear();
                    hits.set(line.index());
                    best = distance;
                }
            }
        }
        return hits;
    }

    // 辺・角への接触と、幅または高さがゼロのドラッグも含める。
    private boolean touches(double u, double v, double ax, double ay, double bx, double by) {
        return (ax >= Math.min(x, u) && ax <= Math.max(x, u)
                && ay >= Math.min(y, v) && ay <= Math.max(y, v))
                || Line2D.linesIntersect(ax, ay, bx, by, x, y, u, y)
                || Line2D.linesIntersect(ax, ay, bx, by, u, y, u, v)
                || Line2D.linesIntersect(ax, ay, bx, by, u, v, x, v)
                || Line2D.linesIntersect(ax, ay, bx, by, x, v, x, y);
    }
}
