package com.nyankoro.origamimod.client;

final class DrawingGrid {
    static final int MAX = 512;
    private int divisions = 8;

    int divisions() {
        return divisions;
    }

    // 入力途中の空欄や範囲外の値では、直前のグリッドを保つ。
    boolean update(String text) {
        if (!text.matches("[0-9]{1,4}")) {
            return false;
        }
        int value = Integer.parseInt(text);
        if (value < 1 || value > MAX) {
            return false;
        }
        divisions = value;
        return true;
    }

    // 密な部分が塗りつぶされないよう、表示だけを間引く。
    int displayStep(int size) {
        int step = 1;
        while (step * size < divisions * 2) {
            step *= 2;
        }
        return step;
    }

    // 1 GUI単位を分割数の2倍に細分化すると、等分点と線幅の半分を整数で表せる。
    int unitsPerGui() {
        return 2 * divisions;
    }

    int lineCenter(int index, int size) {
        return 2 * index * size;
    }
}
