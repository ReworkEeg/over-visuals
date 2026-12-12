package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;

/** Ваш персонаж крутится на месте (только визуально): камера и управление не меняются. */
public final class Spin {
    public static float angle() {
        if (!Modules.SPIN.enabled) return 0;
        double t = (System.nanoTime() % 1_000_000_000_000L) / 1e9;
        double deg = t * Modules.SPIN.f("speed") * (Modules.SPIN.i("dir") == 0 ? 1 : -1);
        return (float) (deg % 360);
    }
}
