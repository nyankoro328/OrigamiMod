package com.nyankoro.origamimod.origami;

import origami.folding.FoldedFigure;
import origami.folding.HierarchyList;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static com.nyankoro.origamimod.origami.LayerConstraints.*;

// Run with assertions enabled after building. Uses only the distribution JAR and its nested dependencies.
public class LayerGroupChecks {
    static int variable(LayerConstraints m, int a, int b) {
        return m.variable(new Pair(a,b),true);
    }

    static void finish(Component c) throws InterruptedException {
        for (int i=0; i<1000 && !c.complete(); i++) c.advance(128,4096);
        assert c.complete();
    }

    static void synthetic() throws Exception {
        var fixed = new LayerConstraints();
        int x = variable(fixed,1,2), y = variable(fixed,2,3);
        fixed.equal(x,TRUE);
        fixed.equal(x,y);
        assert fixed.split().isEmpty();

        var single = new LayerConstraints();
        variable(single,1,2);
        var one = single.split().getFirst();
        one.advance(1,2);
        assert !one.complete();
        finish(one);
        assert one.count()==2;

        var independent = new LayerConstraints();
        int ab = variable(independent,1,2), ac = variable(independent,1,3);
        int ad = variable(independent,1,4), ae = variable(independent,1,5);
        independent.equal(ab,ac);
        independent.triangle(ad,-ae,TRUE);
        var groups = independent.split();
        assert groups.size()==2;
        for (var g:groups) finish(g);
        assert groups.get(0).count()==2 && groups.get(1).count()==3;
        for (int i=0;i<2;i++) {
            var answer=groups.get(0).answer(i);
            assert answer.get(1)==answer.get(2);
        }

        // A>B and C>D leave six interleavings. Exactly four are non-crossing.
        var folds = new LayerConstraints();
        ac=variable(folds,1,3);
        int bc=variable(folds,2,3), bd=variable(folds,2,4);
        ad=variable(folds,1,4);
        folds.triangle(TRUE,bc,-ac);
        folds.triangle(TRUE,bd,-ad);
        folds.triangle(ac,TRUE,-ad);
        folds.triangle(bc,TRUE,-bd);
        folds.nested(ac,-bc,bd,ad);
        var joint=folds.split();
        assert joint.size()==1;
        finish(joint.getFirst());
        assert joint.getFirst().count()==4;
        System.out.println("fixed, two alternatives, independent 2 x 3, linked and nested: OK");
    }

    static void sample(String name, int checks) throws Exception {
        byte[] data = Files.readAllBytes(Path.of("src/main/resources/assets/origamimod/origami").resolve(name));
        var input = CpLoader.loadForFolding(new ByteArrayInputStream(data));
        var original = new FoldedFigure(new NoOpBulletinBoard());
        original.estimationOrder = FoldedFigure.EstimationOrder.ORDER_5;
        original.folding_estimated(input.foldingLineSegmentSet(),-1);
        var components = LayerGroups.extract(original);
        for (var c:components) finish(c);
        System.out.println(name+" "+components.stream().map(Component::count).toList());
        var search = new FoldSearch();
        var first = search.find(data,false,1,i->{});
        if (checks==1) {
            assert !first.more() && components.isEmpty();
            return;
        }
        var groups = search.groups(data,false);
        assert groups.size()==components.size();
        for (int i=0; i<groups.size(); i++) {
            while (!groups.complete(i) && !groups.limited(i)) groups.advance(i,4096);
            assert groups.count(i)==components.get(i).count();
            assert Double.isFinite(groups.marker(i).x()) && Double.isFinite(groups.marker(i).y());
        }
        var h = original.foldedFigure_worker.hierarchyList;
        int[] selected = new int[groups.size()];
        var seen = new HashSet<String>();
        for (int n=1; n<=checks; n++) {
            assert original.discovered_fold_cases==n;
            for (int i=0; i<groups.size(); i++) {
                var component = components.get(i);
                var bits = new BitSet();
                int j=1;
                for (var p : component.pairs) bits.set(j++,h.get(p.a(),p.b())==HierarchyList.ABOVE_1);
                int k=0;
                while (k<component.count() && !component.answer(k).equals(bits)) k++;
                assert k<component.count() : "Missing solution "+n+" group "+i;
                selected[i]=k;
            }
            var pair=groups.render(selected);
            seen.add(Arrays.toString(selected));
            assert pair.front().equals(OrieditaAdapter.view(original,false,input,-1,null));
            assert pair.back().equals(OrieditaAdapter.view(original,true,input,-1,null));
            if (n<checks) original.folding_estimated_05();
        }
        if (checks == 4) {
            assert groups.size()==2 && groups.count(0)==2 && groups.count(1)==2;
            assert seen.size()==4;
            if (original.findAnotherOverlapValid) original.folding_estimated_05();
            assert original.discovered_fold_cases == 4;
            for (int[] state : new int[][]{{0,0},{0,1},{1,1},{1,0}}) {
                assert seen.contains(Arrays.toString(state));
                groups.render(state);
            }
        }
        Arrays.fill(selected,0);
        assert groups.render(selected).equals(first);
        System.out.println("Oriedita layer assignments and both views matched: "+checks);
    }

    public static void main(String[] args) throws Exception {
        if (!LayerGroupChecks.class.desiredAssertionStatus()) throw new IllegalStateException("Run with -ea");
        synthetic();
        sample("birdbase2.cp",1);
        sample("birdbase.cp",500);
        if (args.length > 0) sample(Path.of(args[0]).toAbsolutePath().toString(),4);
    }
}
