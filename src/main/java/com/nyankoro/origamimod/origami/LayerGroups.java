package com.nyankoro.origamimod.origami;

import origami.crease_pattern.PointSet;
import origami.folding.FoldedFigure;
import origami.folding.HierarchyList;

import java.io.IOException;
import java.util.*;
import static origami.folding.HierarchyList.*;
import static com.nyankoro.origamimod.origami.LayerConstraints.*;

public final class LayerGroups {
    private final FoldedFigure figure;
    private final List<Component> groups;
    private final List<OrigamiVertex> markers;
    private final int limit;

    LayerGroups(FoldedFigure figure) throws InterruptedException {
        this.figure = figure;
        groups = extract(figure);
        var wire = figure.wireFrameWorker_foldedNotSubdivided.get();
        markers = groups.stream().map(g -> average(wire,g.pairs)).toList();
        long bytes = groups.stream().mapToLong(g -> 48L + 8L*(1+g.pairs.size()/64)).sum();
        limit = (int)Math.clamp(32_000_000L/Math.max(1,bytes), 2, 4096);
    }

    public int size() { return groups.size(); }
    public int count(int group) { return groups.get(group).count(); }
    public boolean complete(int group) { return groups.get(group).complete(); }
    public boolean limited(int group) { return !complete(group) && count(group) >= limit; }
    public OrigamiVertex marker(int group) { return markers.get(group); }

    public boolean more() {
        for (int i=0; i<size(); i++) if (!complete(i) && !limited(i)) return true;
        return false;
    }

    public void advance(int group, int target) throws InterruptedException {
        groups.get(group).advance(128, Math.min(limit,target));
    }

    private static Pair pair(int a, int b) { return new Pair(Math.min(a,b),Math.max(a,b)); }

    private static int order(HierarchyList h, Map<Pair,Integer> vars, int a, int b) {
        return switch (h.get(a,b)) {
            case ABOVE_1 -> TRUE;
            case BELOW_0 -> -TRUE;
            case UNKNOWN_N50 -> (a<b ? 1 : -1)*vars.get(pair(a,b));
            default -> throw new IllegalStateException("Missing overlap " + a + "/" + b);
        };
    }

    static List<Component> extract(FoldedFigure figure) throws InterruptedException {
        var worker = figure.foldedFigure_worker;
        var h = worker.hierarchyList;
        if (h.getCustomConstraintsTotal() != 0) throw new IllegalStateException("Unsupported custom constraints");
        var first = new LinkedHashMap<Pair,Integer>();
        for (var cell : worker.s0) {
            if (Thread.interrupted()) throw new InterruptedException();
            if (cell == null) continue;
            for (int i=1; i<=cell.getFaceIdCount(); i++) for (int j=1; j<i; j++) {
                var key = pair(cell.getFaceId(i),cell.getFaceId(j));
                first.putIfAbsent(key,h.get(key.a(),key.b()));
            }
        }
        // ORDER_4 が保存した、順列探索前の上下関係。作業専用の figure のみ変更する。
        h.restore();
        var vars = new HashMap<Pair,Integer>();
        var model = new LayerConstraints();
        for (var entry : first.entrySet()) {
            var key = entry.getKey();
            // 保存時には未確定のペアが EMPTY の場合もある。実際に同じ領域にあるものだけ戻す。
            if (h.get(key.a(),key.b()) == EMPTY_N100) h.set(key.a(),key.b(),UNKNOWN_N50);
            if (h.get(key.a(),key.b()) == UNKNOWN_N50)
                vars.put(key,model.variable(key,entry.getValue() == ABOVE_1));
        }
        for (var cell : worker.s0) {
            if (cell == null) continue;
            for (int i=1; i<=cell.getFaceIdCount(); i++) {
                if (Thread.interrupted()) throw new InterruptedException();
                int a = cell.getFaceId(i);
                for (int j=1; j<i; j++) {
                    int b = cell.getFaceId(j);
                    if (h.get(a,b) != UNKNOWN_N50) continue;
                    int ab = order(h,vars,a,b);
                    for (int k=1; k<=cell.getFaceIdCount(); k++) {
                        if (k == i || k == j) continue;
                        int c = cell.getFaceId(k);
                        model.triangle(ab,order(h,vars,b,c),order(h,vars,c,a));
                    }
                }
            }
        }
        for (var t : h.getEquivalenceConditions())
            model.equal(order(h,vars,t.getA(),t.getB()),order(h,vars,t.getC(),t.getD()));
        for (var u : h.getUEquivalenceConditions()) {
            int a = u.getA(), b = u.getB(), c = u.getC(), d = u.getD();
            if (h.get(a,b)!=ABOVE_1 || h.get(c,d)!=ABOVE_1) throw new IllegalStateException("Unoriented fold");
            model.nested(order(h,vars,a,c),order(h,vars,c,b),order(h,vars,b,d),order(h,vars,a,d));
        }
        for (var entry : first.entrySet()) h.set(entry.getKey().a(),entry.getKey().b(),entry.getValue());
        return model.split();
    }

    static OrigamiVertex average(PointSet wire, List<Pair> pairs) {
        double x = 0, y = 0;
        for (var pair : pairs) {
            double sx = 0, sy = 0;
            int n = 0;
            for (int face : new int[]{pair.a(),pair.b()}) {
                for (int j=1; j<=wire.getPointsCount(face); j++) {
                    int id = wire.getPointId(face,j);
                    sx += wire.getPointX(id);
                    sy += wire.getPointY(id);
                    n++;
                }
            }
            x += sx/n;
            y += sy/n;
        }
        return new OrigamiVertex(x/pairs.size(),y/pairs.size());
    }

    public FoldSearch.Solution render(int[] selected) throws IOException, InterruptedException {
        var h = figure.foldedFigure_worker.hierarchyList;
        for (int i=0; i<size(); i++) {
            var group = groups.get(i);
            var bits = group.answer(selected[i]);
            int j = 1;
            for (var pair : group.pairs) h.set(pair.a(),pair.b(),bits.get(j++) ? ABOVE_1 : BELOW_0);
        }
        return new FoldSearch.Solution(OrieditaAdapter.view(figure,false,null,-1,null),
                OrieditaAdapter.view(figure,true,null,-1,null),true);
    }
}
