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

    public static int color(float hueShift, float brightness) {
        Module m = Modules.SKYBOX;
        if (Aurora.active()) { // тёмное ночное небо, у горизонта чуть светлее и зеленее
            boolean horizon = horizonCall;
            float v = Math.min(1f, (horizon ? 0.13f : 0.075f) * brightness * (0.5f + m.f("bright") / 100f));
            return java.awt.Color.HSBtoRGB(horizon ? 0.53f : 0.63f, horizon ? 0.55f : 0.75f, v);
        }
        if (SkyShader.active()) { // туман под цвет шейдерного неба: тёмный оттенок выбранного цвета
            float[] hsb = java.awt.Color.RGBtoHSB((m.color() >> 16) & 255, (m.color() >> 8) & 255, m.color() & 255, null);
            boolean light = m.i("style") == SkyShader.FIRST + 2;
            float v = Math.min(1f, (light ? 0.55f : horizonCall ? 0.12f : 0.06f) * brightness * (0.5f + m.f("bright") / 100f));
            return java.awt.Color.HSBtoRGB(hsb[0], hsb[1] * 0.8f, v);
        }
        float hue = (m.f("hue") + hueShift + 360f) % 360f / 360f;
        float value = Math.min(1f, m.f("bright") / 100f * brightness * m.bright());
        return java.awt.Color.HSBtoRGB(hue, m.f("sat") / 100f, value);
    }
}
