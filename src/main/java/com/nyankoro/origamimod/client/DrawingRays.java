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

    OrigamiVertex endpoint(OrigamiVertex start, double radians) {
        var hit = cast(start, Math.cos(radians), Math.sin(radians));
        return hit == null || DrawingSnap.sameEdge(start, hit.point) ? null : hit.point;
    }

    private static double bound(double v) {
        return Math.abs(v) > 200 - EPS ? Math.copySign(200, v) : v;
    }

    // 単位方向 (x,y) の半直線に一番近い交点。複数の異なる軸が重なる点では停止する。
    private Hit cast(OrigamiVertex p, double x, double y) {
        return cast(p,x,y,0);
    }

    private Hit cast(OrigamiVertex p, double x, double y, double covered) {
        double best = Double.POSITIVE_INFINITY;
        Hit hit = null;
        for (var s : doc.segments()) {
            double u = s.b().x() - s.a().x(), v = s.b().y() - s.a().y();
            double dx = s.a().x() - p.x(), dy = s.a().y() - p.y();
            double det = x*v - y*u;
            if (Math.abs(det) < EPS) {
                if (Math.abs(dx*y - dy*x) < EPS) {
                    double t = dx*x + dy*y, end = t + u*x + v*y;
                    if (Math.max(t,end) <= EPS) continue;
                    double near = Math.min(t,end);
                    // なぞっている区間とその延長上の線は反射軸に含めない。
                    if (covered > 0 && near <= covered + EPS) continue;
                    if (near <= EPS) return null;
                    if (near < best) {
                        best = near;
                        hit = new Hit(t < end ? s.a() : s.b(), x, y, true);
                    }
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

    List<Stroke> through(OrigamiVertex p, AngleBisector.Segment axis, Fold fold) {
        double dx = axis.b().x()-axis.a().x(), dy = axis.b().y()-axis.a().y();
        double len = Math.hypot(dx,dy);
        if (len < EPS) return strokes;
        var left = cast(p,-dx/len,-dy/len);
        var right = cast(p,dx/len,dy/len);
        var a = left == null ? p : left.point;
        var b = right == null ? p : right.point;
        if (!a.equals(b) && !DrawingSnap.sameEdge(a,b)) strokes.add(new Stroke(a,b,fold));
        return strokes;
    }

    List<Stroke> extend(AngleBisector.Segment line, OrigamiVertex cursor) {
        var a = line.a();
        var b = line.b();
        double dx = b.x()-a.x(), dy = b.y()-a.y();
        double len = Math.hypot(dx,dy);
        if (len < EPS) return strokes;
        boolean forward = (cursor.x()-a.x())*dx + (cursor.y()-a.y())*dy >= len*len/2;
        var start = forward ? b : a;
        double scale = (forward ? 1 : -1)/len;
        var hit = cast(start,dx*scale,dy*scale);
        if (hit == null || DrawingSnap.sameEdge(start,hit.point)) return strokes;
        for (var l : doc.lines()) {
            if (l.a().equals(a) && l.b().equals(b)) {
                strokes.add(new Stroke(start,hit.point,l.fold()));
                break;
            }
        }
        return strokes;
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

    // 始点が線分の途中でも、進行方向に重なる折り線の終端を求める。
    private Stroke existing(OrigamiVertex p, double x, double y) {
        for (var line : doc.lines()) {
            if (line.fold() == Fold.FLAT) continue;
            var a = line.a();
            var b = line.b();
            double ax = a.x()-p.x(), ay = a.y()-p.y();
            double bx = b.x()-p.x(), by = b.y()-p.y();
            if (Math.abs(ax*y-ay*x) > EPS || Math.abs(bx*y-by*x) > EPS) continue;
            double t = ax*x+ay*y, u = bx*x+by*y;
            if (Math.min(t,u) <= EPS && Math.max(t,u) > EPS)
                return new Stroke(p, t > u ? a : b, line.fold());
        }
        return null;
    }

    List<Stroke> trace(OrigamiVertex a, OrigamiVertex b, Fold fold) {
        double length = Math.hypot(a.x()-b.x(),a.y()-b.y());
        if (length < EPS) return strokes;
        double x = (b.x()-a.x())/length, y = (b.y()-a.y())/length;
        var p = a;
        // 循環や極端に細かい反射で操作が止まらないようにする。
        for (int i = 0; i < 512; i++) {
            var prior = existing(p,x,y);
            double covered = prior == null ? 0 : Math.hypot(prior.b.x()-p.x(),prior.b.y()-p.y());
            var hit = cast(p,x,y,covered);
            if (prior != null) {
                if (hit == null || Math.hypot(hit.point.x()-p.x(),hit.point.y()-p.y()) > covered + EPS) {
                    // 等分点など反射軸がない頂点では同じ方向に進む。
                    if (prior.fold != fold) strokes.add(new Stroke(p,prior.b,fold));
                    p = prior.b;
                    continue;
                }
                // 計算誤差で既存頂点のすぐ隣に別の頂点を作らない。
                if (Math.hypot(hit.point.x()-prior.b.x(),hit.point.y()-prior.b.y()) <= EPS)
                    hit = new Hit(prior.b,hit.x,hit.y,hit.stop);
            }
            if (hit == null || DrawingSnap.sameEdge(p,hit.point)) break;
            if (prior == null || prior.fold != fold) strokes.add(new Stroke(p,hit.point,fold));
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
