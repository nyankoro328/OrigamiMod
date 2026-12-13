package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiVertex;

import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

final class AngleBisector {
    private static final double EPS = 1e-8;

    record Segment(OrigamiVertex a, OrigamiVertex b) {
        OrigamiVertex other(OrigamiVertex vertex) {
            if (near(a, vertex)) return b;
            if (near(b, vertex)) return a;
            return null;
        }
    }

    private final List<OrigamiVertex> points = new ArrayList<>(3);
    private final List<Segment> sides = new ArrayList<>(2);
    private Segment axis;

    boolean active() {
        return !points.isEmpty() || !sides.isEmpty();
    }

    void clear() {
        points.clear();
        sides.clear();
        axis = null;
    }

    Iterable<OrigamiVertex> points() {
        return points;
    }

    Iterable<Segment> sides() {
        return sides;
    }

    boolean needsLine() {
        return axis != null || !sides.isEmpty();
    }

    boolean needsPoint() {
        return axis == null && !points.isEmpty();
    }

    String hint() {
        if (axis != null) return "gui.origamimod.bisect.end";
        if (!sides.isEmpty()) return "gui.origamimod.bisect.second";
        return switch (points.size()) {
            case 1 -> "gui.origamimod.bisect.vertex";
            case 2 -> "gui.origamimod.bisect.c";
            default -> "gui.origamimod.bisect.start";
        };
    }

    static Segment nearest(Iterable<Segment> segments, DrawingCamera camera, double x, double y,
                           DrawingSnap.Target point) {
        Segment best = null;
        double distance = 3;
        // 最初の選択では近い方を優先。点の中心付近は線と重なっていても点を選べる。
        if (point != null) {
            double dx = DrawingSnap.screen(point.point().x(), camera.left(), camera.size()) - x;
            double dy = DrawingSnap.screen(point.point().y(), camera.top(), camera.size()) - y;
            double radius = Math.min(2, camera.size() / 200.0);
            double pointDistance = Math.hypot(dx, dy);
            if (pointDistance <= radius) return null;
            distance = Math.min(distance, pointDistance);
        }
        for (Segment s : segments) {
            double d = Line2D.ptSegDist(
                    DrawingSnap.screen(s.a.x(), camera.left(), camera.size()),
                    DrawingSnap.screen(s.a.y(), camera.top(), camera.size()),
                    DrawingSnap.screen(s.b.x(), camera.left(), camera.size()),
                    DrawingSnap.screen(s.b.y(), camera.top(), camera.size()), x, y);
            if (d <= distance) {
                best = s;
                distance = d;
            }
        }
        return best;
    }

    Segment select(OrigamiVertex point, Segment line) {
        if (axis != null) {
            Segment result = preview(line);
            clear();
            return result;
        }
        if (point != null && sides.isEmpty()) {
            if (points.stream().anyMatch(p -> near(p, point))) {
                clear();
                return null;
            }
            points.add(point);
            if (points.size() < 3) return null;
            axis = bisect(points.get(0), points.get(1), points.get(2));
        } else if (line != null && points.isEmpty()) {
            sides.add(line);
            if (sides.size() < 2) return null;
            Segment first = sides.getFirst();
            OrigamiVertex b = line.other(first.a) != null ? first.a : first.b;
            OrigamiVertex c = line.other(b);
            if (c != null) axis = bisect(first.other(b), b, c);
        }
        if (axis == null) clear();
        return null;
    }

    private static boolean near(OrigamiVertex a, OrigamiVertex b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y()) < EPS;
    }

    // 長さの異なる二辺でも、単位方向ベクトルの和が角を二等分する。
    private static Segment bisect(OrigamiVertex a, OrigamiVertex b, OrigamiVertex c) {
        double ux = a.x() - b.x(), uy = a.y() - b.y();
        double vx = c.x() - b.x(), vy = c.y() - b.y();
        double u = Math.hypot(ux, uy), v = Math.hypot(vx, vy);
        if (u < EPS || v < EPS || Math.abs(ux * vy - uy * vx) <= EPS * u * v) return null;
        double dx = ux / u + vx / v, dy = uy / u + vy / v;
        double length = Math.hypot(dx, dy);
        return new Segment(b, new OrigamiVertex(b.x() + dx / length, b.y() + dy / length));
    }

    // 二等分線は両方向に延ばせる。交点が指定した線分の外なら確定しない。
    Segment preview(Segment target) {
        if (axis == null || target == null) return null;
        var b = axis.a;
        double dx = axis.b.x() - b.x(), dy = axis.b.y() - b.y();
        double sx = target.b.x() - target.a.x(), sy = target.b.y() - target.a.y();
        double det = dx * sy - dy * sx;
        if (Math.abs(det) < EPS) return null;
        double t = ((target.a.x() - b.x()) * dy - (target.a.y() - b.y()) * dx) / det;
        if (t < -EPS || t > 1 + EPS) return null;
        OrigamiVertex end = t <= EPS ? target.a : t >= 1 - EPS ? target.b
                : new OrigamiVertex(target.a.x() + t * sx, target.a.y() + t * sy);
        return near(b, end) || DrawingSnap.sameEdge(b, end) ? null : new Segment(b, end);
    }
}
