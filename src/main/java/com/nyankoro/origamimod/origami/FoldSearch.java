package com.nyankoro.origamimod.origami;

import origami.crease_pattern.FoldingException;
import origami.folding.FoldedFigure;
import static origami.folding.FoldedFigure.EstimationOrder.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.IntConsumer;

public final class FoldSearch {
    public record Solution(OrigamiFoldResult front, OrigamiFoldResult back, boolean more) {}
    private record Key(String digest, boolean strict, int index) {}
    private record Cursor(Key key, FoldedFigure figure, CpLoader.LoadResult input) {}

    public static final class Failure extends Exception {
        public final String reason;
        public final String detail;
        Failure(String reason, String detail) {
            super(reason + " " + detail);
            this.reason = reason;
            this.detail = detail;
        }
    }

    // 探索状態は直近の1件だけ保持し、完成した表裏は別に再利用する。
    private final ReentrantLock lock = new ReentrantLock();
    private final LinkedHashMap<Key, Solution> results = new LinkedHashMap<>(16, .75f, true);
    private Cursor cursor;

    private static String digest(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static void check() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
    }

    public LayerGroups groups(byte[] data, boolean strict) throws Exception {
        var key = new Key(digest(data),strict,1);
        FoldedFigure figure;
        lock.lockInterruptibly();
        try {
            if (cursor != null && cursor.key.equals(key)) {
                figure = cursor.figure;
                cursor = null;
            } else {
                var fresh = new FoldSearch();
                var initial = fresh.find(data,strict,1,step -> {});
                if (!initial.more()) throw new IllegalStateException("No further layer orders");
                figure = fresh.cursor.figure;
            }
        } finally {
            lock.unlock();
        }
        return new LayerGroups(figure);
    }

    // 解番号は1始まり。次の候補を探索して尽きた場合だけ null。
    public Solution find(byte[] data, boolean strict, int index, IntConsumer progress)
            throws InterruptedException, IOException, FoldingException, Failure {
        if (index < 1) throw new IllegalArgumentException();
        var key = new Key(digest(data), strict, index);
        lock.lockInterruptibly();
        try {
            var cached = results.get(key);
            if (cached != null) return cached;
            var previous = new Key(key.digest, strict, index-1);
            var last = results.get(previous);
            if (last != null && !last.more) return null;

            var active = cursor;
            // 中断・例外時に計算途中の可変状態を再利用しない。
            cursor = null;
            FoldedFigure figure;
            CpLoader.LoadResult input;
            if (active != null && active.key.equals(previous)) {
                figure = active.figure;
                input = active.input;
            } else {
                progress.accept(0);
                input = CpLoader.loadForFolding(new ByteArrayInputStream(data));
                check();
                int omitted = input.rawLineCount() - input.selectedConnectedLineCount();
                if (strict && omitted > 0) throw new Failure("disconnected", Integer.toString(omitted));
                if (input.foldingLineCount() == 0) throw new Failure("empty", "");
                figure = new FoldedFigure(new NoOpBulletinBoard());
                var orders = new FoldedFigure.EstimationOrder[]{ORDER_1, ORDER_2, ORDER_3, ORDER_4, ORDER_5};
                for (int i = 0; i < orders.length; i++) {
                    progress.accept(i+1);
                    check();
                    figure.estimationOrder = orders[i];
                    figure.folding_estimated(input.foldingLineSegmentSet(), -1);
                }
                if (figure.discovered_fold_cases == 0)
                    throw new Failure("impossible", String.valueOf(figure.ip1_anotherOverlapValid));
            }
            while (figure.discovered_fold_cases < index) {
                progress.accept(5);
                check();
                int before = figure.discovered_fold_cases;
                if (figure.findAnotherOverlapValid) figure.folding_estimated_05();
                check();
                if (figure.discovered_fold_cases == before) {
                    if (last != null) results.put(previous, new Solution(last.front, last.back, false));
                    return null;
                }
            }
            progress.accept(6);
            var front = OrieditaAdapter.view(figure, false, input, -1, null);
            var back = OrieditaAdapter.view(figure, true, input, -1, null);
            check();
            if (front.faces().isEmpty() || back.faces().isEmpty()) throw new Failure("empty", "");
            var solution = new Solution(front, back, figure.findAnotherOverlapValid);
            if (solution.more) cursor = new Cursor(key, figure, input);
            results.put(key, solution);
            if (results.size() > 12) results.pollFirstEntry();
            return solution;
        } finally {
            lock.unlock();
        }
    }
}
