package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.FoldSearch.Solution;
import com.nyankoro.origamimod.origami.LayerGroups;

// 設定画面が保持する確定値。比較中は選択配列だけをコピーする。
final class FoldVariants {
    private Solution applied;
    private int[] selection = new int[0];
    private LayerGroups groups;

    FoldVariants(Solution first) { applied = first; }

    void attach(LayerGroups model) {
        groups = model;
        selection = new int[model.size()];
    }

    LayerGroups groups() { return groups; }
    Solution applied() { return applied; }
    int[] selection() { return selection.clone(); }

    void apply(int[] selected, Solution preview) {
        selection = selected.clone();
        applied = preview;
    }
}
