package com.nyankoro.origamimod.client;

final class DrawingCamera {
    private double zoom = 1;
    // 用紙の一辺を1として移動量を保持し、リサイズ時も表示中心を維持する。
    private double panX;
    private double panY;
    private int fitSize;
    private double centerX;
    private double centerY;

    void resize(int left, int width, int height) {
        fitSize = Math.max(1, Math.min(width - left - 24, height - 24));
        centerX = (left + width) / 2.0;
        centerY = height / 2.0;
    }

    void reset() {
        zoom = 1;
        panX = panY = 0;
    }

    int percent() {
        return (int) Math.round(zoom * 100);
    }

    int size() {
        return Math.max(1, (int) Math.round(fitSize * zoom));
    }

    int left() {
        return (int) Math.floor(centerX + (panX - 0.5) * size());
    }

    int top() {
        return (int) Math.floor(centerY + (panY - 0.5) * size());
    }

    void move(double dx, double dy) {
        panX += dx / size();
        panY += dy / size();
    }

    void zoomAt(double x, double y, double scroll) {
        int before = size();
        zoom = Math.clamp(zoom * Math.pow(1.2, scroll), 0.25, 32);
        // 拡大前後でカーソル下の用紙座標を一致させる。
        double change = 1.0 / size() - 1.0 / before;
        panX += (x - centerX) * change;
        panY += (y - centerY) * change;
    }
}
