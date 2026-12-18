package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.client.AngleBisector.Segment;
import com.nyankoro.origamimod.origami.OrigamiVertex;

final class DrawingTransform {
    // 参照点がある場合は基点を中心に回転。移動量や角度は全線で共通。
    static java.util.List<DrawingRays.Stroke> transform(DrawingDocument doc, OrigamiVertex base,
            OrigamiVertex reference, OrigamiVertex destination) {
        var result = new java.util.ArrayList<DrawingRays.Stroke>();
        if (base.equals(destination)) return result;
        double x = destination.x()-base.x(), y = destination.y()-base.y();
        var matrix = new java.awt.geom.AffineTransform();
        if (reference == null) matrix.translate(x,y);
        else {
            if (reference.equals(base)) return result;
            double angle = Math.atan2(y,x) - Math.atan2(reference.y()-base.y(),reference.x()-base.x());
            matrix.rotate(angle,base.x(),base.y());
            if (matrix.isIdentity()) return result;
        }
        for (var line : doc.lines()) {
            if (!doc.selection.get(line.index())) continue;
            var a = map(matrix,line.a());
            var b = map(matrix,line.b());
            if (a == null || b == null || DrawingSnap.sameEdge(a,b)) return java.util.List.of();
            result.add(new DrawingRays.Stroke(a,b,line.fold()));
        }
        return result;
    }

    private static OrigamiVertex map(java.awt.geom.AffineTransform matrix, OrigamiVertex p) {
        var q = matrix.transform(new java.awt.geom.Point2D.Double(p.x(),p.y()), null);
        if (Math.max(Math.abs(q.getX()),Math.abs(q.getY())) > 200.0000001) return null;
        return new OrigamiVertex(Math.clamp(q.getX(),-200,200) + 0.0, Math.clamp(q.getY(),-200,200) + 0.0);
    }

    private static final double EPS = 1e-7;

    private static OrigamiVertex project(OrigamiVertex p, Segment axis, boolean reflect) {
        double dx = axis.b().x() - axis.a().x(), dy = axis.b().y() - axis.a().y();
        double length = dx * dx + dy * dy;
        if (length < EPS * EPS) return null;
        double t = ((p.x() - axis.a().x()) * dx + (p.y() - axis.a().y()) * dy) / length;
        if (!reflect && (t < -EPS || t > 1 + EPS)) return null;
        double x = axis.a().x() + t * dx, y = axis.a().y() + t * dy;
        if (reflect) {
            x = 2 * x - p.x();
            y = 2 * y - p.y();
        }
        if (!reflect && (Math.abs(x) > 200 + EPS || Math.abs(y) > 200 + EPS)) return null;
        if (Math.hypot(x - p.x(), y - p.y()) < EPS) return p;
        return reflect ? new OrigamiVertex(x, y) : new OrigamiVertex(bound(x), bound(y));
    }

    private static double bound(double x) {
        return Math.abs(x) > 200 - EPS ? Math.copySign(200, x) : x;
    }

    static Segment perpendicular(OrigamiVertex p, Segment line) {
        var foot = project(p, line, false);
        return foot == null || foot.equals(p) ? null : new Segment(p, foot);
    }

    static Segment mirror(Segment line, Segment axis) {
        var a = project(line.a(), axis, true);
        var b = project(line.b(), axis, true);
        if (a == null || b == null) return null;

        // a + t(b-a) が用紙内にある区間を、X方向とY方向で絞る。
        double dx = b.x() - a.x(), dy = b.y() - a.y();
        double start = 0, end = 1;
        for (int i = 0; i < 2; i++) {
            double origin = i == 0 ? a.x() : a.y();
            double delta = i == 0 ? dx : dy;
            if (Math.abs(delta) < EPS) {
                if (Math.abs(origin) > 200 + EPS) return null;
                continue;
            }
            double t1 = (-200 - origin) / delta;
            double t2 = (200 - origin) / delta;
            start = Math.max(start, Math.min(t1, t2));
            end = Math.min(end, Math.max(t1, t2));
            if (start >= end) return null;
        }
        var from = new OrigamiVertex(bound(a.x() + start * dx), bound(a.y() + start * dy));
        var to = new OrigamiVertex(bound(a.x() + end * dx), bound(a.y() + end * dy));
        if (Math.hypot(to.x() - from.x(), to.y() - from.y()) < EPS || DrawingSnap.sameEdge(from, to)) return null;
        return new Segment(from, to);
    }
}
