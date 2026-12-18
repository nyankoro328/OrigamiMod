package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiVertex;
import java.util.Arrays;
import static com.nyankoro.origamimod.client.DrawingDocument.Fold.*;

public class GuideChecks {
    static OrigamiVertex p(double x,double y) { return new OrigamiVertex(x,y); }
    static boolean near(OrigamiVertex a, OrigamiVertex b) {
        return Math.hypot(a.x()-b.x(),a.y()-b.y()) < 1e-6;
    }
    public static void main(String[] args) {
        if (!GuideChecks.class.desiredAssertionStatus()) throw new IllegalStateException();
        var o = p(0,0);
        for (var type : new DrawingDocument.Fold[]{MOUNTAIN,VALLEY}) {
            var doc = new DrawingDocument();
            doc.addFold(o,p(200,0),type);
            var single = DrawingGuides.suggest(doc,o);
            assert single.size()==1 && near(single.getFirst().b(),p(-200,0)) : single;
            doc.addFold(o,p(0,200),type);
            assert DrawingGuides.suggest(doc,o).isEmpty();
            doc.addFold(o,p(-200,0),type);
            var predictions = DrawingGuides.suggest(doc,o);
            assert predictions.size()==1 : predictions;
            var stroke = predictions.getFirst();
            assert stroke.fold()==type.effective(true) && near(stroke.b(),p(0,-200));
            doc.addFold(stroke.a(),stroke.b(),stroke.fold());
            assert doc.markers().isEmpty() : doc.markers();
            assert DrawingGuides.suggest(doc,p(0,200)).isEmpty();
        }
        var doc = new DrawingDocument();
        doc.addFold(p(-150,50),p(150,50),VALLEY);
        assert near(DrawingGuides.angled(doc,o,p(100,100),45),p(50,50));
        assert near(DrawingGuides.angled(doc,o,p(-100,-100),45),p(-200,-200));
        assert near(DrawingGuides.angled(doc,o,p(0,150),90),p(0,50));
        var s = new AngleBisector.Segment(p(-150,50),p(150,50));
        var point = DrawingGuides.splitPoint(s,p(-120,50),DrawingGuides.value("1:2",true));
        assert near(point,p(-50,50));
        assert near(DrawingGuides.splitPoint(s,p(120,50),DrawingGuides.value("1：2",true)),p(50,50));
        assert near(DrawingGuides.splitPoint(s,p(35,51),Double.NaN),p(35,50));
        assert DrawingGuides.splitPoint(s,s.a(),Double.NaN)==null;
        assert Double.isNaN(DrawingGuides.value("1:0",true));
        assert Double.isNaN(DrawingGuides.value("Infinity",false));
        var before = doc.toCp();
        doc.split(s,point);
        var after = doc.toCp();
        assert !Arrays.equals(before,after);
        doc.undo();
        assert Arrays.equals(before,doc.toCp());
        doc.redo();
        assert Arrays.equals(after,doc.toCp());
        int n = 0;
        for (var line : new DrawingDocument(after).lines()) {
            assert line.fold()==VALLEY;
            assert near(line.a(),point)||near(line.b(),point);
            n++;
        }
        assert n==2;
        doc.removeVertex(point);
        assert doc.joinAt(point) == null;
        int merged = 0;
        for (var line : new DrawingDocument(doc.toCp()).lines()) {
            assert line.fold() == VALLEY && near(line.a(),s.a()) && near(line.b(),s.b());
            merged++;
        }
        assert merged == 1;
        doc.undo();
        assert Arrays.equals(after,doc.toCp());
        doc.redo();
        assert doc.joinAt(point) == null;
        for (int mode = 0; mode < 6; mode++) {
            var test = new DrawingDocument();
            test.addFold(p(-100,-50),o,MOUNTAIN);
            test.addFold(p(100,mode == 2 ? 49 : 50),o,mode == 1 ? VALLEY : MOUNTAIN);
            if (mode == 3) test.addFold(o,p(0,100),VALLEY);
            if (mode == 4) test.addFold(p(0,-100),p(0,100),MOUNTAIN);
            if (mode == 5) test.addFold(o,p(0,100),FLAT);
            assert (test.joinAt(o) != null) == (mode == 0) : mode;
            var original = test.toCp();
            test.removeVertex(o);
            assert Arrays.equals(test.toCp(),original) == (mode != 0) : mode;
        }
        System.out.println("Join: both folds, mixed types, bend, branches, crossing and undo/redo OK");
        System.out.println("Suggestions, angles, ratio, projection, undo/redo, CP reload OK");
    }
}
