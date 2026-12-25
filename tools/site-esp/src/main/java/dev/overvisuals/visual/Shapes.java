package dev.overvisuals.visual;
public final class Shapes {
    public static int blend(int a, int b, double k) {
        k = Math.max(0, Math.min(1, k));
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int x = (a >>> sh) & 255, y = (b >>> sh) & 255;
            r |= ((int) Math.round(x + (y - x) * k) & 255) << sh;
        }
        return r;
    }
}
