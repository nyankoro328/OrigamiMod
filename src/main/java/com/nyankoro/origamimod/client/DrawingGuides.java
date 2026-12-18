package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiVertex;
import com.nyankoro.origamimod.client.DrawingDocument.Fold;
import com.nyankoro.origamimod.client.DrawingRays.Stroke;
import origami.crease_pattern.FlatFoldabilityViolation;
import origami.crease_pattern.element.LineSegment;
import origami.crease_pattern.element.Point;
import origami.crease_pattern.worker.foldlineset.Check4;
import java.util.ArrayList;
import java.util.List;

final class DrawingGuides {
    private static final double EPS = 1e-7;

    static double value(String text, boolean ratio) {
        try {
            String[] parts = text.strip().split("[:：]", -1);
            if (parts.length != (ratio ? 2 : 1)) return Double.NaN;
            double a = Double.parseDouble(parts[0]);
            if (!ratio) return Math.abs(a) <= 360 ? a : Double.NaN;
            double b = Double.parseDouble(parts[1]);
            double t = a / (a + b);
            return a > 0 && b > 0 && t > 0 && t < 1 ? t : Double.NaN;
        } catch (NumberFormatException ex) {
            return Double.NaN;
        }
    }

    // 比率の最初の値はカーソルに近い端から測る。
    static OrigamiVertex splitPoint(AngleBisector.Segment s, OrigamiVertex cursor, double ratio) {
        if (s == null) return null;
        double x = s.a().x(), y = s.a().y(), dx = s.b().x()-x, dy = s.b().y()-y;
        double length = Math.hypot(dx, dy);
        if (length < EPS) return null;
        double t = ((cursor.x()-x)*dx + (cursor.y()-y)*dy)/(length*length);
        if (Double.isFinite(ratio)) t = t <= .5 ? ratio : 1-ratio;
        if (Math.min(t,1-t)*length < 1e-5) return null;
        return new OrigamiVertex(x+t*dx, y+t*dy);
    }

    static OrigamiVertex angled(DrawingDocument doc, OrigamiVertex start, OrigamiVertex cursor, double degrees) {
        if (start == null || !Double.isFinite(degrees)) return null;
        double r = Math.toRadians(degrees);
        double side = (cursor.x()-start.x())*Math.cos(r) + (cursor.y()-start.y())*Math.sin(r);
        return new DrawingRays(doc).endpoint(start, side < 0 ? r + Math.PI : r);
    }

    static List<Stroke> suggest(DrawingDocument doc, OrigamiVertex vertex) {
        if (Math.max(Math.abs(vertex.x()),Math.abs(vertex.y())) >= 200-EPS) return List.of();
        var angles = new ArrayList<Double>();
        var lines = new ArrayList<LineSegment>();
        var center = new Point(vertex.x(),vertex.y());
        int balance = 0;
        for (var line : doc.lines()) {
            if (line.fold() == Fold.FLAT) continue;
            var end = new AngleBisector.Segment(line.a(),line.b()).other(vertex);
            if (end == null) continue;
            angles.add(Math.atan2(end.y()-vertex.y(),end.x()-vertex.x()));
            balance += line.fold() == Fold.MOUNTAIN ? 1 : -1;
            lines.add(new LineSegment(center, new Point(end.x(),end.y()), line.fold().lineColor()));
        }
        int n = angles.size();
        if (n % 2 == 0 || Math.abs(balance) > 3) return List.of();
        Fold fold = balance == 1 || balance == -3 ? Fold.MOUNTAIN : Fold.VALLEY;
        angles.sort(Double::compare);
        var rays = new DrawingRays(doc);
        var result = new ArrayList<Stroke>();
        // 各扇形に1本挿入したとき、交互の角度の和がπになる位置を解く。
        double[] gaps = new double[n];
        for (int i=0; i<n; i++)
            gaps[i] = (i+1 == n ? angles.getFirst()+2*Math.PI : angles.get(i+1)) - angles.get(i);
        for (int i=0; i<n; i++) {
            double delta = Math.PI;
            for (int j=1; j<n; j+=2) delta -= gaps[(i+j)%n];
            if (delta <= EPS || delta >= gaps[i]-EPS) continue;
            var end = rays.endpoint(vertex, angles.get(i)+delta);
            if (end == null) continue;
            var candidate = new ArrayList<>(lines);
            candidate.add(new LineSegment(center, new Point(end.x(),end.y()), fold.lineColor()));
            try {
                if (Check4.findFlatfoldabilityViolation(center,candidate)
                        .filter(v -> v.getViolatedRule() != FlatFoldabilityViolation.Rule.NONE).isEmpty())
                    result.add(new Stroke(vertex,end,fold));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return List.of();
            }
        }
        return result;
    }
}
