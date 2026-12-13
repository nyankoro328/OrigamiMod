package com.nyankoro.origamimod.client;

import java.awt.Color;
import java.util.Locale;

// 無彩色・黒を通過しても、ドラッグ中の色相と彩度を維持する。
final class ColorSelection {
    private float hue, saturation, brightness;
    private int rgb;

    ColorSelection(int color) {
        setRgb(color);
    }

    int rgb() { return rgb; }
    float hue() { return hue; }
    float saturation() { return saturation; }
    float brightness() { return brightness; }

    void setRgb(int color) {
        rgb = 0xFF000000 | color;
        float[] hsv = Color.RGBtoHSB(channel(0), channel(1), channel(2), null);
        if (hsv[1] > 0) hue = hsv[0];
        if (hsv[2] > 0) saturation = hsv[1];
        brightness = hsv[2];
    }

    void setHsv(float h, float s, float v) {
        hue = Math.clamp(h, 0F, 1F);
        saturation = Math.clamp(s, 0F, 1F);
        brightness = Math.clamp(v, 0F, 1F);
        rgb = Color.HSBtoRGB(hue, saturation, brightness);
    }

    int channel(int i) { return (rgb >>> (16 - 8 * i)) & 255; }

    String hex() { return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF); }
}
