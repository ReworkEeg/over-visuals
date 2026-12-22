package dev.overvisuals.ui;

import net.minecraft.client.gui.DrawContext;

/** Живая картина для экранов загрузки: ночные горы с лесом, Нижний мир с лавой и углями или острова Края. Всё рисуется кодом. */
final class LoadScene {
    private LoadScene() { }

    static final int WORLD = 0, NETHER = 1, END = 2;
    /** Верх неба, середина, горизонт, дальний хребет, ближний хребет, светило, частицы. */
    private static final int[][] PALETTE = {
            {0xFF060810, 0xFF111A33, 0xFF40588C, 0xFF2E4270, 0xFF05070D, 0xFFEAF1FF, 0xFFCFE0FF},
            {0xFF0D0304, 0xFF3A0A0A, 0xFFD2501C, 0xFF6E1E14, 0xFF0A0203, 0xFFFFB067, 0xFFFF8A3C},
            {0xFF06040C, 0xFF1C1034, 0xFF5B3A8E, 0xFF3A2662, 0xFF07040E, 0xFFE9D8FF, 0xFFC79BFF}};
    private static final int[] now = PALETTE[0].clone();
    private static float[] v = new float[8 * 2048];
    private static int[] c = new int[4 * 2048];
    private static int n;

    static int accent() { return now[5]; }

    static void theme(int t, float dt, boolean cut) {
        for (int i = 0; i < now.length; i++) now[i] = cut ? PALETTE[t][i] : near(now[i], PALETTE[t][i], 1 - (float) Math.exp(-dt * 5));
    }

    /** Шаг к цвету не меньше единицы, иначе целые числа застревают на полпути. */
    private static int near(int a, int b, float k) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) {
            int x = a >>> s & 255, y = b >>> s & 255, d = y - x;
            int step = Math.round(d * k);
            if (step == 0 && d != 0) step = d > 0 ? 1 : -1;
            out |= x + step << s;
        }
        return out;
    }

    private static void q(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int a, int b, int d, int e) {
        if (n * 8 + 8 > v.length) {
            v = java.util.Arrays.copyOf(v, v.length * 2);
            c = java.util.Arrays.copyOf(c, c.length * 2);
        }
        int i = n * 8, j = n * 4;
        v[i] = x0; v[i + 1] = y0; v[i + 2] = x1; v[i + 3] = y1; v[i + 4] = x2; v[i + 5] = y2; v[i + 6] = x3; v[i + 7] = y3;
        c[j] = a; c[j + 1] = b; c[j + 2] = d; c[j + 3] = e;
        n++;
    }

    private static void flush(DrawContext ctx) {
        Draw.quads(ctx, v, c, n);
        n = 0;
    }

    private static void band(float w, float y0, float y1, int top, int bottom) { q(0, y0, w, y0, w, y1, 0, y1, top, top, bottom, bottom); }

    /** Мягкое пятно света: от цвета в центре к прозрачному краю. */
    static void glow(float x, float y, float r, int color, float a) {
        int k = 40;
        for (int ring = 0; ring < 5; ring++) {
            float r0 = r * ring / 5, r1 = r * (ring + 1) / 5;
            int c0 = Draw.alpha(color, a * fall(ring / 5f)), c1 = Draw.alpha(color, a * fall((ring + 1) / 5f));
            for (int i = 0; i < k; i++) {
                double t = Math.PI * 2 * i / k, u = Math.PI * 2 * (i + 1) / k;
                float a0 = (float) Math.cos(t), b0 = (float) Math.sin(t), a1 = (float) Math.cos(u), b1 = (float) Math.sin(u);
                q(x + a0 * r0, y + b0 * r0, x + a0 * r1, y + b0 * r1, x + a1 * r1, y + b1 * r1, x + a1 * r0, y + b1 * r0, c0, c1, c1, c0);
            }
        }
    }

    private static float fall(float t) { return (1 - t) * (1 - t); }

    private static double hash(double x) {
        double s = Math.sin(x * 127.1 + 11.7) * 43758.5453;
        return s - Math.floor(s);
    }

    private static double noise(double x) {
        double i = Math.floor(x), f = x - i;
        f = f * f * (3 - 2 * f);
        return hash(i) * (1 - f) + hash(i + 1) * f;
    }

    /** Высота хребта 0..1: крупные горы и мелкие зубцы. */
    private static double ridge(double x, int layer, int theme) {
        double s = layer * 37.3, a = 1 - Math.abs(noise(x * 1.1 + s) * 2 - 1), b = 1 - Math.abs(noise(x * 2.7 + s * 2) * 2 - 1);
        double sharp = theme == NETHER ? 0.34 : 0.2;
        return a * (0.72 - sharp / 2) + b * sharp + noise(x * 6.5 + s) * 0.1 + noise(x * 15 + s) * 0.035;
    }

    static void draw(DrawContext ctx, float w, float h, float t, int theme) {
        n = 0;
        float s = h / 720f, hor = h * 0.72f;
        band(w, 0, h * 0.38f, now[0], now[1]);
        band(w, h * 0.38f, hor, now[1], now[2]);
        band(w, hor, h, now[2], now[4]);
        if (theme != NETHER) stars(w, h, s, t, theme);
        light(w, h, s, t, theme);
        if (theme == END) islands(w, h, s, t);
        int layers = 5;
        float step = Math.max(4, w / 220f);
        for (int l = 0; l < layers; l++) {
            float near = l / (float) (layers - 1);
            int top = Draw.lerpColor(now[3], now[4], (float) Math.pow(near, 0.8)), low = Draw.lerpColor(top, now[2], 0.42f * (1 - near));
            float base = h * (0.70f + 0.085f * l), tall = h * (0.27f - 0.028f * l), drift = t * (2 + l * l * 1.7f) * s;
            float px = 0, py = 0;
            for (float x = 0; x <= w + step; x += step) {
                float y = base - tall * (float) ridge((x + drift) / (430 * s) * (1 - near * 0.25f), l, theme);
                if (x > 0) {
                    q(px, py, x, y, x, h, px, h, top, top, low, low);
                    q(px, py - 1.4f, x, y - 1.4f, x, y, px, py, top & 0xFFFFFF, top & 0xFFFFFF, top, top); // мягкий край
                }
                px = x;
                py = y;
            }
            if (theme == WORLD && l >= 2) forest(w, s, l, base, tall, drift, near, top);
            // туман между хребтами
            if (l < layers - 1) {
                float fy = base - tall * 0.12f, fh = h * 0.1f;
                int fog = Draw.alpha(now[2], (theme == NETHER ? 0.34f : 0.24f) * (1 - near * 0.7f));
                band(w, fy - fh, fy, now[2] & 0xFFFFFF, fog);
                band(w, fy, fy + fh * 1.4f, fog, now[2] & 0xFFFFFF);
            }
        }
        if (theme == NETHER) ceiling(w, h, s, t);
        motes(w, h, s, t, theme);
        // затемнение по краям: середина с надписью читается, углы уходят в тень
        band(w, 0, h * 0.25f, 0x70000000, 0);
        band(w, h * 0.72f, h, 0, 0xB0000000);
        q(0, 0, w * 0.22f, 0, w * 0.22f, h, 0, h, 0x60000000, 0, 0, 0x60000000);
        q(w * 0.78f, 0, w, 0, w, h, w * 0.78f, h, 0, 0x60000000, 0x60000000, 0);
        flush(ctx);
    }

    private static void stars(float w, float h, float s, float t, int theme) {
        int count = theme == END ? 210 : 130;
        for (int i = 0; i < count; i++) {
            float x = (float) ((hash(i * 1.7) * w + t * (0.6 + hash(i) * 0.8) * s) % w), y = (float) (Math.pow(hash(i * 2.9 + 4), 1.4) * h * 0.62);
            float r = (float) (0.6 + hash(i * 3.3) * 1.1) * s, a = (float) (0.35 + 0.65 * hash(i * 5.1)) * (float) (0.65 + 0.35 * Math.sin(t * (0.8 + hash(i) * 1.6) + i));
            a *= 1 - y / (h * 0.66f);
            int col = Draw.alpha(now[5], a);
            q(x - r, y, x, y - r, x + r, y, x, y + r, col, col, col, col);
            if (hash(i * 7.7) > 0.93) { // редкие яркие звёзды с лучами
                float l = r * 5;
                int none = now[5] & 0xFFFFFF, half = Draw.alpha(now[5], a * 0.6f);
                q(x - l, y, x, y - r * 0.5f, x, y + r * 0.5f, x - l, y, none, half, half, none);
                q(x + l, y, x, y - r * 0.5f, x, y + r * 0.5f, x + l, y, none, half, half, none);
            }
        }
        double k = t % 9; // падающая звезда
        if (k < 0.8) {
            double id = Math.floor(t / 9);
            float p = (float) (k / 0.8), x = (float) (w * (0.15 + 0.6 * hash(id * 3.1)) + p * 260 * s), y = (float) (h * (0.06 + 0.16 * hash(id * 5.3)) + p * 90 * s);
            float a = (float) Math.sin(p * Math.PI), lx = 130 * s, ly = 45 * s;
            q(x - lx, y - ly, x, y - s, x, y + s, x - lx, y - ly, now[5] & 0xFFFFFF, Draw.alpha(now[5], a), Draw.alpha(now[5], a), now[5] & 0xFFFFFF);
        }
    }

    /** Луна, зарево лавы или планета с кольцом. */
    private static void light(float w, float h, float s, float t, int theme) {
        float x = w * 0.73f, y = h * 0.24f, r = 34 * s;
        if (theme == NETHER) {
            glow(w * 0.5f, h * 0.74f, h * 0.62f, now[2], 0.5f + 0.06f * (float) Math.sin(t * 1.3));
            return;
        }
        glow(x, y, r * 6.5f, now[5], 0.2f);
        glow(x, y, r * 2.2f, now[5], 0.32f);
        if (theme == END) ring(x, y, r, true);
        disc(x, y, r, Draw.lerpColor(now[5], 0xFFFFFFFF, 0.35f), Draw.lerpColor(now[5], now[2], 0.45f));
        if (theme == END) ring(x, y, r, false);
        else for (int i = 0; i < 6; i++) { // моря на луне
            double a = hash(i * 9.1) * 6.28, d = hash(i * 4.7) * 0.6;
            disc(x + (float) (Math.cos(a) * d) * r, y + (float) (Math.sin(a) * d) * r, r * (float) (0.1 + 0.14 * hash(i * 2.3)), Draw.alpha(now[2], 0.2f), Draw.alpha(now[2], 0.26f));
        }
    }

    private static void disc(float x, float y, float r, int top, int bottom) {
        int k = 36;
        for (int i = 0; i < k; i++) {
            double a = Math.PI * i / k, b = Math.PI * (i + 1) / k;
            float y0 = y - r * (float) Math.cos(a), y1 = y - r * (float) Math.cos(b), x0 = r * (float) Math.sin(a), x1 = r * (float) Math.sin(b);
            int c0 = Draw.lerpColor(top, bottom, i / (float) k), c1 = Draw.lerpColor(top, bottom, (i + 1) / (float) k);
            q(x - x0, y0, x + x0, y0, x + x1, y1, x - x1, y1, c0, c0, c1, c1);
            float o0 = x0 + 1.3f, o1 = x1 + 1.3f;
            q(x + x0, y0, x + o0, y0, x + o1, y1, x + x1, y1, c0, c0 & 0xFFFFFF, c1 & 0xFFFFFF, c1);
            q(x - x0, y0, x - o0, y0, x - o1, y1, x - x1, y1, c0, c0 & 0xFFFFFF, c1 & 0xFFFFFF, c1);
        }
    }

    private static void ring(float x, float y, float r, boolean back) {
        int k = 32;
        for (int i = 0; i < k; i++) {
            double a = Math.PI * i / k + (back ? Math.PI : 0), b = Math.PI * (i + 1) / k + (back ? Math.PI : 0);
            float[] p = new float[8];
            double[] ang = {a, a, b, b}, rad = {1.45, 1.95, 1.95, 1.45};
            for (int j = 0; j < 4; j++) {
                double ex = Math.cos(ang[j]) * rad[j] * r, ey = Math.sin(ang[j]) * rad[j] * r * 0.24;
                p[j * 2] = x + (float) (ex * 0.95 - ey * 0.31);
                p[j * 2 + 1] = y + (float) (ex * -0.31 + ey * 0.95);
            }
            int in = Draw.alpha(now[5], 0.5f), out = Draw.alpha(now[6], 0.12f);
            q(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], in, out, out, in);
        }
    }

    /** Ели на хребтах: три яруса, ближние крупнее. */
    private static void forest(float w, float s, int l, float base, float tall, float drift, float near, int col) {
        float gap = (13 + l * 5) * s;
        long first = (long) Math.floor(drift / gap) - 2;
        for (long i = first; (i - first) * gap < w + gap * 5; i++) {
            double r = hash(i * 1.31 + l * 17);
            if (r < 0.22) continue;
            float wx = (float) (i * gap + hash(i * 2.7 + l) * gap * 0.8), x = wx - drift;
            float y = base - tall * (float) ridge(wx / (430 * s) * (1 - near * 0.25f), l, WORLD) + 3 * s;
            float hh = (float) (0.55 + r * 0.75) * (9 + l * 8.5f) * s;
            for (int j = 0; j < 3; j++) {
                float ty = y - hh * (1 - j * 0.23f), by = y - hh * (0.52f - j * 0.26f), hw = hh * (0.13f + j * 0.055f);
                q(x, ty, x + hw, by, x, by - hh * 0.03f, x - hw, by, col, col, col, col);
            }
        }
    }

    /** Свод Нижнего мира: сталактиты и лавопады. */
    private static void ceiling(float w, float h, float s, float t) {
        int k = 46;
        for (int i = 0; i < k; i++) {
            float x = (float) (w * (i + hash(i * 3.7) * 0.9) / k), len = (float) (h * (0.05 + 0.17 * Math.pow(hash(i * 1.9), 2))), hw = (float) (w / k * (0.5 + hash(i * 2.2)));
            int a = now[4], b = Draw.lerpColor(now[4], now[3], 0.55f);
            q(x - hw, 0, x + hw, 0, x, len, x, len, a, a, b, b);
        }
        for (int i = 0; i < 3; i++) {
            float x = w * (0.12f + 0.38f * i + 0.03f * (float) hash(i * 8.1)), lw = (3 + 3 * (float) hash(i * 5.5)) * s, bottom = h * (0.66f + 0.03f * i);
            for (int j = 0; j < 14; j++) {
                float y0 = bottom * j / 14, y1 = bottom * (j + 1) / 14;
                int c0 = Draw.alpha(now[5], 0.45f + 0.3f * (float) Math.sin(j * 1.3 - t * 3 + i)), c1 = Draw.alpha(now[5], 0.45f + 0.3f * (float) Math.sin((j + 1) * 1.3 - t * 3 + i));
                q(x, y0, x + lw, y0, x + lw, y1, x, y1, c0, c0, c1, c1);
                q(x - lw * 4, y0, x, y0, x, y1, x - lw * 4, y1, now[2] & 0xFFFFFF, Draw.alpha(c0, 0.35f), Draw.alpha(c1, 0.35f), now[2] & 0xFFFFFF);
                q(x + lw, y0, x + lw * 5, y0, x + lw * 5, y1, x + lw, y1, Draw.alpha(c0, 0.35f), now[2] & 0xFFFFFF, now[2] & 0xFFFFFF, Draw.alpha(c1, 0.35f));
            }
        }
    }

    /** Парящие острова Края с обсидиановыми столбами. */
    private static void islands(float w, float h, float s, float t) {
        for (int i = 0; i < 5; i++) {
            float x = (float) (((0.08 + i * 0.22 + 0.05 * hash(i * 3.3)) * w + t * (1.2 + i % 3) * s) % (w * 1.2) - w * 0.1), y = (float) (h * (0.44 + 0.13 * hash(i * 6.1)) + Math.sin(t * 0.5 + i * 2) * 5 * s);
            float hw = (float) (55 + 75 * hash(i * 4.4)) * s, dep = hw * 0.62f;
            int top = Draw.lerpColor(now[3], now[2], 0.35f), low = Draw.lerpColor(now[3], now[4], 0.6f);
            int k = 18;
            for (int j = 0; j < k; j++) {
                float a = j / (float) k * 2 - 1, b = (j + 1) / (float) k * 2 - 1;
                float da = dep * (1 - Math.abs(a)) * (float) (0.55 + 0.45 * noise(j * 0.9 + i * 11)), db = dep * (1 - Math.abs(b)) * (float) (0.55 + 0.45 * noise((j + 1) * 0.9 + i * 11));
                q(x + a * hw, y, x + b * hw, y, x + b * hw, y + db, x + a * hw, y + da, top, top, low, low);
            }
            if (i % 2 == 0) for (int j = 0; j < 2; j++) {
                float px = x + (j * 0.7f - 0.35f) * hw, ph = (float) (0.55 + 0.5 * hash(i + j * 3.1)) * hw, pw = 5 * s;
                q(px - pw, y - ph, px + pw, y - ph, px + pw, y + 1, px - pw, y + 1, low, low, top, top);
                glow(px, y - ph - 5 * s, 16 * s, now[6], 0.55f + 0.2f * (float) Math.sin(t * 2 + i + j));
            }
        }
    }

    /** Снежинки, угли или частицы Края. */
    private static void motes(float w, float h, float s, float t, int theme) {
        for (int i = 0; i < 90; i++) {
            double sp = 0.4 + hash(i * 2.1), depth = hash(i * 6.6);
            double y = theme == WORLD ? (hash(i * 4.2) + t * 0.018 * sp) % 1 : 1 - (hash(i * 4.2) + t * (theme == NETHER ? 0.055 : 0.02) * sp) % 1;
            float x = (float) ((((hash(i * 9.4) + t * 0.004 * sp) % 1) * 1.1 - 0.05) * w + Math.sin(t * sp + i) * 14 * s), yy = (float) (y * h);
            float r = (float) (0.9 + depth * 2.1) * s, a = (float) (Math.sin(Math.PI * y) * (0.25 + 0.5 * depth) * (0.7 + 0.3 * Math.sin(t * 3 * sp + i)));
            int core = Draw.alpha(now[6], a), none = now[6] & 0xFFFFFF;
            q(x - r, yy, x, yy - r, x + r, yy, x, yy + r, core, core, core, core);
            if (depth > 0.6) for (int j = 0; j < 4; j++) { // крупные - с мягким светом
                float g = r * 4, ax = j == 0 ? -g : j == 1 ? 0 : j == 2 ? g : 0, ay = j == 0 ? 0 : j == 1 ? -g : j == 2 ? 0 : g, bx = -ay, by = ax;
                q(x, yy, x + ax, yy + ay, x + (ax + bx) * 0.7f, yy + (ay + by) * 0.7f, x + bx, yy + by, Draw.alpha(now[6], a * 0.3f), none, none, none);
            }
        }
    }
}
