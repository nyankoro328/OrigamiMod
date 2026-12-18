package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiVertex;
import java.util.Arrays;
import static com.nyankoro.origamimod.client.DrawingDocument.Fold.*;

public class TraceChecks {
    private static OrigamiVertex p(double x, double y) { return new OrigamiVertex(x,y); }

    public static void main(String[] args) {
        if (!TraceChecks.class.desiredAssertionStatus()) throw new IllegalStateException("Run with -ea");
        for (var fold : DrawingDocument.Fold.values()) {
            if (fold == FLAT) continue;
            var doc = new DrawingDocument();
            for (int i=1; i<8; i++)
                doc.addFold(p(-200,200-i*50),p(200,200-i*50),i%2==1 ? VALLEY : MOUNTAIN);
            var a = p(-50,200);
            var b = p(0,150);
            var c = p(-50,100);
            doc.addFold(b,a,fold);
            var before = doc.toCp();
            var strokes = new DrawingRays(doc).trace(a,b,fold);
            assert strokes.size()==7 : strokes;
            var reflected = strokes.getFirst();
            assert reflected.a().equals(b) && Math.hypot(reflected.b().x()-c.x(),reflected.b().y()-c.y())<1e-7 : strokes;
            assert strokes.getLast().b().y()==-200;
            assert reflected.fold()==fold.effective(true);
            assert new DrawingRays(doc).trace(p(-25,175),b,fold).equals(strokes);
            assert new DrawingRays(doc).trace(b,a,fold).isEmpty();
            doc.addStrokes(strokes);
            assert new DrawingRays(doc).trace(a,b,fold).isEmpty();
            doc.undo();
            assert Arrays.equals(before,doc.toCp());
            var selected = fold.effective(true);
            var changed = new DrawingRays(doc).trace(a,b,selected);
            assert changed.size()==8;
            for (int i=0;i<8;i++) assert changed.get(i).fold()==selected.effective(i%2==1);
            doc.addStrokes(changed);
            int matches = 0;
            for (var line : doc.lines()) {
                if ((line.a().equals(a) && line.b().equals(b)) || (line.a().equals(b) && line.b().equals(a))) {
                    assert line.fold()==selected;
                    matches++;
                }
            }
            assert matches==1;
            assert new DrawingRays(doc).trace(a,b,selected).isEmpty();
            doc.undo();
            assert Arrays.equals(before,doc.toCp());
            doc.divide(new AngleBisector.Segment(b,a),2);
            assert new DrawingRays(doc).trace(a,b,fold).equals(strokes);
            var split = new DrawingRays(doc).trace(a,b,selected);
            assert split.size()==9 && split.get(0).fold()==selected && split.get(1).fold()==selected;
        }
        var doc = new DrawingDocument();
        doc.addFold(p(-200,0),p(200,0),VALLEY);
        doc.addFold(p(0,-200),p(0,200),VALLEY);
        doc.addFold(p(-100,100),p(0,0),MOUNTAIN);
        assert new DrawingRays(doc).trace(p(-100,100),p(0,0),MOUNTAIN).isEmpty();
        System.out.println("Existing crease, partial trace, divided crease, outer edge, ambiguous axes, undo OK");
    }
}
