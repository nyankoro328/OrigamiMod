package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiVertex;
import origami.crease_pattern.FoldLineSet;
import origami.crease_pattern.FlatFoldabilityViolation;
import origami.crease_pattern.PointLineMap;
import origami.crease_pattern.worker.foldlineset.Check4;
import origami.crease_pattern.element.LineColor;
import origami.crease_pattern.element.LineSegment;
import origami.crease_pattern.element.Point;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class DrawingDocument {
    private static final int HISTORY_LIMIT = 100;
    private final ArrayDeque<LineSegment[]> undo = new ArrayDeque<>();
    private final ArrayDeque<LineSegment[]> redo = new ArrayDeque<>();

    enum Fold {
        MOUNTAIN(0xFFE73838), VALLEY(0xFF255CFF), FLAT(0xFF999999);

        final int color;

        Fold(int color) {
            this.color = color;
        }

        LineColor lineColor() {
            return switch (this) {
                case MOUNTAIN -> LineColor.RED_1;
                case VALLEY -> LineColor.BLUE_2;
                case FLAT -> LineColor.CYAN_3;
            };
        }

        Fold effective(boolean control) {
            if (!control || this == FLAT) return this;
            return this == MOUNTAIN ? VALLEY : MOUNTAIN;
        }
    }

    record Line(int index, OrigamiVertex a, OrigamiVertex b, Fold fold) {}

    // 外周を含む分割済みの原本。描画・吸着用の一覧は編集後に更新する。
    private final FoldLineSet pattern = new FoldLineSet();
    private final List<Line> lines = new ArrayList<>();
    private final List<AngleBisector.Segment> segments = new ArrayList<>();
    private final Set<OrigamiVertex> vertices = new LinkedHashSet<>(DrawingSnap.CORNERS);
    private final List<FoldabilityMarker> markers = new ArrayList<>();
    final BitSet selection = new BitSet();
    private boolean checked;
    private OrigamiVertex start;

    DrawingDocument() {
        var corners = DrawingSnap.CORNERS;
        for (int i = 0; i < corners.size(); i++) {
            var a = corners.get(i);
            var b = corners.get((i + 1) % corners.size());
            pattern.addLine(a.x(), a.y(), b.x(), b.y(), LineColor.BLACK_0);
        }
        refreshGeometry();
    }

    DrawingDocument(byte[] data) {
        var imported = DrawingCp.decode(data);
        for (int i = 0; i < imported.getNumLineSegments(); i++) {
            pattern.addLine(imported.get(i));
        }
        refreshGeometry();
    }

    Iterable<AngleBisector.Segment> segments() {
        return segments;
    }

    Iterable<Line> lines() {
        return lines;
    }

    Iterable<OrigamiVertex> vertices() {
        return vertices;
    }

    List<FoldabilityMarker> markers() {
        return markers;
    }

    boolean checked() {
        return checked;
    }

    boolean isEmpty() {
        return lines.isEmpty();
    }

    byte[] toCp() {
        return DrawingCp.encode(pattern);
    }

    OrigamiVertex start() {
        return start;
    }

    void cancel() {
        start = null;
    }

    // 外周を含め、交点で分割済みの線分を順序ごと保存する。
    // Oriedita の線分の端点・色は不変なので、変更のない線分は履歴間で共有できる。
    private LineSegment[] snapshot() {
        var segments = new LineSegment[pattern.getTotal()];
        for (int i = 0; i < segments.length; i++) {
            segments[i] = pattern.get(i + 1);
        }
        return segments;
    }

    private void beginEdit() {
        if (undo.size() == HISTORY_LIMIT) undo.removeLast();
        undo.push(snapshot());
        redo.clear();
    }

    void undo() {
        restore(undo, redo);
    }

    void redo() {
        restore(redo, undo);
    }

    private void restore(ArrayDeque<LineSegment[]> from, ArrayDeque<LineSegment[]> to) {
        cancel();
        if (from.isEmpty()) return;
        to.push(snapshot());
        pattern.reset();
        for (var segment : from.pop()) {
            pattern.addLine(segment);
        }
        refreshGeometry();
    }

    void select(OrigamiVertex point, Fold fold) {
        if (start == null) {
            start = point;
            return;
        }
        OrigamiVertex a = start;
        start = null;
        addFold(a, point, fold);
    }

    void addFold(OrigamiVertex a, OrigamiVertex point, Fold fold) {
        if (a.equals(point) || DrawingSnap.sameEdge(a, point)) return;

        for (Line line : lines) {
            if (line.fold == fold && ((a.equals(line.a) && point.equals(line.b))
                    || (a.equals(line.b) && point.equals(line.a)))) return;
        }
        beginEdit();
        int previous = pattern.getTotal();
        pattern.addLine(a.x(), a.y(), point.x(), point.y(),
                fold.lineColor());
        pattern.divideLineSegmentWithNewLines(previous, pattern.getTotal());
        refreshGeometry();
    }

    void addStrokes(List<DrawingRays.Stroke> strokes) {
        applyStrokes(strokes, false);
    }

    void applyStrokes(List<DrawingRays.Stroke> strokes, boolean replaceSelection) {
        if (strokes.isEmpty()) return;
        beginEdit();
        if (replaceSelection) {
            for (var line : lines.reversed()) {
                if (selection.get(line.index)) pattern.deleteLine(line.index);
            }
        }
        int previous = pattern.getTotal();
        for (var stroke : strokes) {
            pattern.addLine(stroke.a().x(), stroke.a().y(), stroke.b().x(), stroke.b().y(),
                    stroke.fold().lineColor());
        }
        pattern.divideLineSegmentWithNewLines(previous, pattern.getTotal());
        refreshGeometry();
    }

    void selectAll() {
        for (var line : lines) selection.set(line.index);
    }

    void flip(BitSet targets) {
        boolean changed = false;
        for (var line : lines) {
            if (!targets.get(line.index) || line.fold == Fold.FLAT) continue;
            if (!changed) beginEdit();
            changed = true;
            pattern.setColor(line.index, line.fold == Fold.MOUNTAIN ? LineColor.BLUE_2 : LineColor.RED_1);
        }
        if (changed) {
            var keep = (BitSet) selection.clone();
            refreshGeometry();
            selection.or(keep);
        }
    }

    void mirror(BitSet targets, AngleBisector.Segment axis) {
        int previous = pattern.getTotal();
        for (var line : lines) {
            if (!targets.get(line.index)) continue;
            var reflected = DrawingTransform.mirror(new AngleBisector.Segment(line.a, line.b), axis);
            if (reflected == null || overlaps(reflected)) continue;
            if (pattern.getTotal() == previous) beginEdit();
            var a = reflected.a();
            var b = reflected.b();
            pattern.addLine(a.x(), a.y(), b.x(), b.y(), pattern.get(line.index).getColor());
        }
        if (pattern.getTotal() > previous) {
            pattern.divideLineSegmentWithNewLines(previous, pattern.getTotal());
            refreshGeometry();
        }
    }

    // 軸上の線や既存の線を二重に追加しない。
    private boolean overlaps(AngleBisector.Segment s) {
        for (var l : lines) {
            if (s.other(l.a) != null && s.other(l.b) != null) return true;
        }
        return false;
    }

    void erase(BitSet targets) {
        if (targets.isEmpty()) return;
        beginEdit();
        // 削除による番号のずれを避け、外周を除いた折り線だけを後ろから取り除く。
        for (Line line : lines.reversed()) {
            if (targets.get(line.index())) pattern.deleteLine(line.index());
        }
        refreshGeometry();
    }

    private int revision;

    int revision() { return revision; }

    record Join(int first, int second, OrigamiVertex a, OrigamiVertex b) {}

    Join joinAt(OrigamiVertex point) {
        int first = 0, second = 0;
        OrigamiVertex a = null, b = null;
        // 外周や補助線も数え、交点や分岐を消さない。
        for (int i = 0; i < segments.size(); i++) {
            var end = segments.get(i).other(point);
            if (end == null) continue;
            if (second != 0) return null;
            if (first == 0) {
                first = i + 1;
                a = end;
            } else {
                second = i + 1;
                b = end;
            }
        }
        if (second == 0) return null;
        var color = pattern.get(first).getColor();
        if ((color != LineColor.RED_1 && color != LineColor.BLUE_2)
                || pattern.get(second).getColor() != color) return null;
        double ax = a.x() - point.x(), ay = a.y() - point.y();
        double bx = b.x() - point.x(), by = b.y() - point.y();
        if (ax * bx + ay * by >= 0 || Math.abs(ax * by - ay * bx)
                > 1e-8 * Math.hypot(ax, ay) * Math.hypot(bx, by)) return null;
        return new Join(first, second, a, b);
    }

    void removeVertex(OrigamiVertex point) {
        var join = joinAt(point);
        if (join == null) return;
        var color = pattern.get(join.first()).getColor();
        beginEdit();
        pattern.deleteLine(join.second());
        pattern.deleteLine(join.first());
        pattern.addLine(join.a().x(), join.a().y(), join.b().x(), join.b().y(), color);
        refreshGeometry();
    }

    void split(AngleBisector.Segment segment, OrigamiVertex point) {
        if (segment == null || point == null) return;
        int index = segments.indexOf(segment) + 1;
        if (index == 0) return;
        var a = segment.a();
        var b = segment.b();
        var color = pattern.get(index).getColor();
        beginEdit();
        pattern.deleteLine(index);
        pattern.addLine(a.x(), a.y(), point.x(), point.y(), color);
        pattern.addLine(point.x(), point.y(), b.x(), b.y(), color);
        refreshGeometry();
    }

    void divide(AngleBisector.Segment segment, int count) {
        if (segment == null || count < 2 || count > 512) return;
        int index = segments.indexOf(segment) + 1;
        if (index == 0) return;
        beginEdit();
        var color = pattern.get(index).getColor();
        pattern.deleteLine(index);
        var a = segment.a();
        var b = segment.b();
        var last = a;
        for (int i = 1; i <= count; i++) {
            var next = i == count ? b : new OrigamiVertex(a.x() + (b.x()-a.x())*i/count,
                    a.y() + (b.y()-a.y())*i/count);
            pattern.addLine(last.x(), last.y(), next.x(), next.y(), color);
            last = next;
        }
        refreshGeometry();
    }

    private void refreshGeometry() {
        revision++;
        selection.clear();
        lines.clear();
        segments.clear();
        vertices.clear();
        // FoldLineSet の線分番号は1始まり。黒い外周は画面側でまとめて描画する。
        for (int i = 1; i <= pattern.getTotal(); i++) {
            var segment = pattern.get(i);
            var a = vertex(segment.getA());
            var b = vertex(segment.getB());
            vertices.add(a);
            vertices.add(b);
            segments.add(new AngleBisector.Segment(a, b));
            if (segment.getColor() != LineColor.BLACK_0) {
                Fold fold = switch (segment.getColor()) {
                    case RED_1 -> Fold.MOUNTAIN;
                    case BLUE_2 -> Fold.VALLEY;
                    default -> Fold.FLAT;
                };
                lines.add(new Line(i, a, b, fold));
            }
        }
        checkVertices();
    }

    private void checkVertices() {
        markers.clear();
        checked = false;
        try {
            // Check4.apply は毎回スレッドプールを作るため、同じ頂点判定を直接呼び出す。
            var map = new PointLineMap(pattern.getLineSegments());
            for (var point : map.getPoints()) {
                Check4.findFlatfoldabilityViolation(point, map.getLines(point))
                        .filter(v -> v.getViolatedRule() != FlatFoldabilityViolation.Rule.NONE)
                        .map(FoldabilityMarker::of)
                        .ifPresent(markers::add);
            }
            checked = true;
        } catch (InterruptedException e) {
            markers.clear();
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            markers.clear();
            System.getLogger(DrawingDocument.class.getName())
                    .log(System.Logger.Level.WARNING, "Flat foldability check failed", e);
        }
    }

    private static OrigamiVertex vertex(Point p) {
        // 交点計算の -0.0 とグリッドの +0.0 を同じ頂点として扱う。
        return new OrigamiVertex(p.getX() + 0.0, p.getY() + 0.0);
    }
}
