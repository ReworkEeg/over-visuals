package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;

public final class Sky {
    /** Цвет у горизонта (туман, облака). */
    public static int horizon(float brightness) {
        horizonCall = true;
        try {
            return color(Modules.SKYBOX.f("horizon"), brightness);
        } finally {
            horizonCall = false;
        }
    }

    private static boolean horizonCall;

    /** Цвет тумана у горизонта для шейдерного купола (совпадает с туманом мира - нет шва). */
    public static int shaderFog() { return dome(true, 1f); }

    /** Главный цвет готовых небес (Interstellar - диск, BetterSky - небо, Space - дымка): родной или свой. */
    static int tint(int style) {
        if (Modules.SKYBOX.on("own")) {
            int c = Modules.SKYBOX.color();
            return style == 10 ? scale(c, 0.63f, 0.63f, 0.63f) : style == 11 ? scale(c, 0.85f, 0.85f, 0.85f) : c;
        }
        return style == 9 ? 0xFFFF8F2E : style == 10 ? 0xFF546FA1 : 0xFF8C30D9;
    }

    private static int scale(int c, float r, float g, float b) {
        return 0xFF000000 | Math.min(255, Math.round(((c >> 16) & 255) * r)) << 16 | Math.min(255, Math.round(((c >> 8) & 255) * g)) << 8
                | Math.min(255, Math.round((c & 255) * b));
    }

    private static int dome(boolean horizon, float brightness) {
        Module m = Modules.SKYBOX;
        int style = m.i("style");
        if (style >= 9) { // горизонт готовых небес: тот же цвет, в который уходит рисунок купола
            float k = brightness * m.f("sint") / 100f * (horizon ? 1f : 0.6f);
            return style == 9 ? scale(0xFF1B1D26, k, k, k) : style == 10 ? scale(tint(style), k * 1.06f, k * 1.06f, k * 1.06f)
                    : scale(tint(style), k * 0.49f, k * 0.46f, k * 0.50f);
        }
        int c = m.color();
        float[] hsb = java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
        float v = Math.min(1f, (horizon ? 0.17f : 0.09f) * brightness * (0.5f + m.f("bright") / 100f) * Math.max(0.4f, m.f("sint") / 100f));
        return java.awt.Color.HSBtoRGB(hsb[0], hsb[1] * 0.75f, v);
    }

    public static int color(float hueShift, float brightness) {
        Module m = Modules.SKYBOX;
        if (Aurora.active()) { // тёмное ночное небо, у горизонта чуть светлее и зеленее
            boolean horizon = horizonCall;
            float v = Math.min(1f, (horizon ? 0.13f : 0.075f) * brightness * (0.5f + m.f("bright") / 100f));
            return java.awt.Color.HSBtoRGB(horizon ? 0.53f : 0.63f, horizon ? 0.55f : 0.75f, v);
        }
        if (m.i("style") >= 5) { // шейдерный купол: тёмное небо с оттенком выбранного цвета, туман того же цвета
            return dome(horizonCall, brightness);
        }
        if (m.i("style") == 4) { // тьма: почти чёрное небо с оттенком выбранного цвета
            float[] hsb = java.awt.Color.RGBtoHSB((m.color() >> 16) & 255, (m.color() >> 8) & 255, m.color() & 255, null);
            float v = Math.min(1f, (horizonCall ? 0.09f : 0.045f) * brightness * (0.5f + m.f("bright") / 100f));
            return java.awt.Color.HSBtoRGB(hsb[0], hsb[1] * 0.7f, v);
        }
        if (m.i("style") == 2) { // облака: спокойное дневное небо, у горизонта светлее
            float v = Math.min(1f, (horizonCall ? 0.9f : 0.76f) * brightness * Math.min(1f, 0.4f + m.f("bright") / 100f) * m.bright());
            return java.awt.Color.HSBtoRGB(0.585f, horizonCall ? 0.22f : 0.42f, v);
        }
        if (m.i("style") == 3) { // светлячки: тёплые сумерки
            float v = Math.min(1f, (horizonCall ? 0.32f : 0.16f) * brightness * (0.5f + m.f("bright") / 100f));
            return java.awt.Color.HSBtoRGB(horizonCall ? 0.07f : 0.68f, horizonCall ? 0.55f : 0.6f, v);
        }
        float hue = (m.f("hue") + hueShift + 360f) % 360f / 360f;
        float value = Math.min(1f, m.f("bright") / 100f * brightness * m.bright());
        return java.awt.Color.HSBtoRGB(hue, m.f("sat") / 100f, value);
    }
}
