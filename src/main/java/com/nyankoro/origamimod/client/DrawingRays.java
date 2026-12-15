package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.client.DrawingDocument.Fold;
import com.nyankoro.origamimod.origami.OrigamiVertex;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

final class DrawingRays {
    private static final double EPS = 1e-7;
    record Stroke(OrigamiVertex a, OrigamiVertex b, Fold fold) {}
    private record Hit(OrigamiVertex point, double x, double y, boolean stop) {}
    private final DrawingDocument doc;
    private final List<Stroke> strokes = new ArrayList<>();

    DrawingRays(DrawingDocument doc) { this.doc = doc; }

    private static double bound(double v) {
        return Math.abs(v) > 200 - EPS ? Math.copySign(200, v) : v;
    }

    // 単位方向 (x,y) の半直線に一番近い交点。複数の異なる軸が重なる点では停止する。
    private Hit cast(OrigamiVertex p, double x, double y) {
        double best = Double.POSITIVE_INFINITY;
        Hit hit = null;
        for (var s : doc.segments()) {
            double u = s.b().x() - s.a().x(), v = s.b().y() - s.a().y();
            double dx = s.a().x() - p.x(), dy = s.a().y() - p.y();
            double det = x*v - y*u;
            if (Math.abs(det) < EPS) {
                if (Math.abs(dx*y - dy*x) < EPS) {
                    double t = dx*x + dy*y, end = t + u*x + v*y;
                    if (Math.min(t,end) <= EPS && Math.max(t,end) > EPS) return null;
                }
                continue;
            }
            double t = (dx*v - dy*u) / det, r = (dx*y - dy*x) / det;
            if (t <= EPS || t > best + EPS || r < -EPS || r > 1 + EPS) continue;
            double length = Math.hypot(u,v);
            u /= length;
            v /= length;
            boolean ambiguous = hit != null && Math.abs(best-t) < EPS
                    && (hit.stop || Math.abs(hit.x*v - hit.y*u) > EPS);
            best = t;
            hit = new Hit(new OrigamiVertex(bound(p.x()+x*t), bound(p.y()+y*t)), u, v,
                    ambiguous || DrawingSnap.sameEdge(s.a(),s.b()));
        }
        return hit;
    }

    List<Stroke> parallel(OrigamiVertex a, OrigamiVertex b, Fold fold, int divisions) {
        double length = Math.hypot(a.x()-b.x(), a.y()-b.y());
        if (length < EPS) return strokes;
        double x = (a.x()-b.x())/length, y = (a.y()-b.y())/length;
        double step = 400.0 / divisions;
        for (int i = 0; i*step <= length + EPS; i++) {
            var p = new OrigamiVertex(bound(b.x()+i*step*x), bound(b.y()+i*step*y));
            var left = cast(p,-y,x);
            var right = cast(p,y,-x);
            if (left == null && right == null) continue;
            if (left != null && right != null) {
                strokes.add(new Stroke(left.point,right.point,fold));
            } else {
                var end = (left != null ? left : right).point;
                if (DrawingSnap.sameEdge(p,end)) continue;
                strokes.add(new Stroke(p,end,fold));
            }
            fold = fold.effective(true);
        }
        return strokes;
    }

    List<Stroke> reflect(OrigamiVertex a, OrigamiVertex b) {
        double length = Math.hypot(a.x()-b.x(), a.y()-b.y());
        if (length < EPS) return strokes;
        double x = (b.x()-a.x())/length, y = (b.y()-a.y())/length;
        for (var line : doc.lines()) {
            if (line.fold() == Fold.FLAT) continue;
            var p = line.a();
            var q = line.b();
            if (Line2D.ptSegDist(a.x(),a.y(),b.x(),b.y(),p.x(),p.y()) > EPS) {
                p = line.b();
                q = line.a();
                if (Line2D.ptSegDist(a.x(),a.y(),b.x(),b.y(),p.x(),p.y()) > EPS) continue;
            }
            double dx = q.x()-p.x(), dy = q.y()-p.y();
            if (Math.abs(dx*y-dy*x) < EPS) continue;
            double dot = dx*x + dy*y, len = Math.hypot(dx,dy);
            var hit = cast(p,(2*dot*x-dx)/len,(2*dot*y-dy)/len);
            if (hit != null && !DrawingSnap.sameEdge(p,hit.point)) strokes.add(new Stroke(p,hit.point,line.fold()));
        }
        return strokes;
    }

    List<Stroke> trace(OrigamiVertex a, OrigamiVertex b, Fold fold) {
        double length = Math.hypot(a.x()-b.x(),a.y()-b.y());
        if (length < EPS) return strokes;
        double x = (b.x()-a.x())/length, y = (b.y()-a.y())/length;
        var p = a;
        // 循環や極端に細かい反射で操作が止まらないようにする。
        for (int i = 0; i < 512; i++) {
            var hit = cast(p,x,y);
            if (hit == null || DrawingSnap.sameEdge(p,hit.point)) break;
            strokes.add(new Stroke(p,hit.point,fold));
            if (hit.stop || Math.hypot(hit.point.x()-a.x(),hit.point.y()-a.y()) < EPS) break;
            double dot = x*hit.x + y*hit.y;
            x -= 2*dot*hit.x;
            y -= 2*dot*hit.y;
            p = hit.point;
            fold = fold.effective(true);
        }
        return strokes;
    }
}
