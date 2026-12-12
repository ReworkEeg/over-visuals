package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;

/** Общие красивые эффекты: кристаллы, шлейфы, искры, ударные волны, лучи света. */
public final class Fx {
    /** Детерминированный "случайный" 0..1 по числу. */
    public static double hash(double x) {
        double s = Math.sin(x * 127.1 + 311.7) * 43758.5453;
        return s - Math.floor(s);
    }

    public static int white(int c, float k) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        return 0xFF000000 | ((int) (r + (255 - r) * k) << 16) | ((int) (g + (255 - g) * k) << 8) | (int) (b + (255 - b) * k);
    }

    public static int dark(int c, float k) {
        return 0xFF000000 | ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }

    // ================= Кристалл =================
    /**
     * Огранённый кристалл: шестигранная "корона" сверху, длинный "павильон" снизу.
     * Грани с бликами, внутри светящийся стержень, вокруг мягкое сияние и редкие искры.
     */
    public static void crystal(Vec3d c, double spin, double len, double wid, int color, double time, int seed) {
        int n = 6;
        Vec3d top = c.add(0, len, 0), bottom = c.add(0, -len * 1.15, 0);
        Vec3d[] girdle = new Vec3d[n], crown = new Vec3d[n];
        for (int i = 0; i < n; i++) {
            double a = spin + Math.PI * 2 * i / n;
            girdle[i] = c.add(Math.cos(a) * wid, 0, Math.sin(a) * wid);
            double b = a + Math.PI / n;
            crown[i] = c.add(Math.cos(b) * wid * 0.62, len * 0.42, Math.sin(b) * wid * 0.62);
        }
        int deep = dark(color, 0.5f), mid = color, bright = white(color, 0.35f);
        Mesh.gloss = 1f;
        Mesh.thin = false;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            // павильон (низ): тёмный насыщенный
            Mesh.shaded(girdle[i], girdle[j], bottom, bottom, i % 2 == 0 ? deep : dark(color, 0.62f), c);
            // корона: треугольники girdle-crown
            Mesh.shaded(girdle[i], girdle[j], crown[i], crown[i], i % 2 == 0 ? mid : dark(color, 0.85f), c);
            Mesh.shaded(crown[i], girdle[j], crown[j], crown[j], bright, c);
            // верхушка
            Mesh.shaded(crown[i], crown[j], top, top, white(color, 0.55f), c);
        }
        Mesh.gloss = 0f;
        // внутренний свет и сияние
        Mesh.softLine(bottom, top, wid * 1.4, wid * 0.8, Mesh.alpha(white(color, 0.4f), 0.55f), Mesh.alpha(white(color, 0.6f), 0.7f));
        Mesh.orb(c, len * 2.3, color, 0.32f);
        double tw = Math.sin(time * 3.1 + seed * 2.7);
        if (tw > 0.6) Mesh.spark(top.add(0, len * 0.05, 0), len * 0.9, white(color, 0.5f), (float) ((tw - 0.6) / 0.4), time + seed);
    }

    // ================= Шлейф =================
    /** Светящийся шлейф по точкам (голова первая): сужается и гаснет к хвосту, голова - яркая искра. */
    public static void comet(Vec3d[] pts, double width, int color, float a, double time) {
        for (int i = 0; i + 1 < pts.length; i++) {
            double k1 = 1 - i / (double) (pts.length - 1), k2 = 1 - (i + 1) / (double) (pts.length - 1);
            Mesh.softLine(pts[i], pts[i + 1], width * (0.25 + 0.75 * k1), width * (0.25 + 0.75 * k2),
                    Mesh.alpha(color, a * (float) (k1 * k1)), Mesh.alpha(color, a * (float) (k2 * k2)));
        }
        Mesh.orb(pts[0], width * 2.4, color, a);
        Mesh.spark(pts[0], width * 3.2, white(color, 0.5f), a * 0.7f, time * 2);
    }

    // ================= Ударная волна и вспышка =================
    /** Расходящееся кольцо на земле, k от 0 до 1. */
    public static void shockwave(Vec3d center, double radius, int color, double k) {
        if (k < 0 || k > 1) return;
        double e = 1 - (1 - k) * (1 - k) * (1 - k);
        float fade = (float) Math.pow(1 - k, 1.5);
        Mesh.glowRing(center.add(0, 0.03, 0), radius * e, 0.08 + radius * 0.25 * (1 - k), color, fade);
        Mesh.glowRing(center.add(0, 0.04, 0), radius * e * 0.82, 0.05, white(color, 0.7f), fade * 0.6f);
    }

    /** Короткая яркая вспышка, k от 0 до 1. */
    public static void flash(Vec3d p, double size, int color, double k) {
        if (k < 0 || k > 1) return;
        float a = (float) Math.pow(1 - k, 2);
        Mesh.orb(p, size * (0.6 + k * 1.2), color, a);
        Mesh.orb(p, size * 0.4 * (1 + k), 0xFFFFFF, a);
        for (int i = 0; i < 6; i++) Mesh.spark(p, size * (1.2 + k * 2), white(color, 0.6f), a * 0.6f, i * 1.047 + k);
    }

    /** Разлетающиеся искры с гравитацией, t - секунды с начала. */
    public static void sparks(Vec3d p, int count, double speed, int color, double t, double life, int seed) {
        if (t < 0 || t > life) return;
        float fade = (float) (1 - t / life);
        for (int i = 0; i < count; i++) {
            double a = hash(seed + i) * Math.PI * 2, up = 0.3 + hash(seed + i * 3.1) * 0.9;
            double v = speed * (0.5 + hash(seed + i * 7.7));
            Vec3d vel = new Vec3d(Math.cos(a) * v, up * v, Math.sin(a) * v);
            Vec3d pos = p.add(vel.multiply(t)).add(0, -4.9 * t * t, 0);
            Vec3d prev = p.add(vel.multiply(Math.max(0, t - 0.06))).add(0, -4.9 * Math.pow(Math.max(0, t - 0.06), 2), 0);
            Mesh.softLine(prev, pos, 0.012, 0.035, Mesh.alpha(color, 0), Mesh.alpha(white(color, 0.5f), fade));
        }
    }

    /** Столб света с неба (мягкие края, мерцающие пылинки). */
    public static void lightColumn(Vec3d base, double height, double width, int color, float a, double time) {
        Vec3d top = base.add(0, height, 0);
        Mesh.softLine(base, top, width, width * 1.6, Mesh.alpha(color, a), Mesh.alpha(color, 0));
        Mesh.softLine(base, top, width * 0.35, width * 0.5, Mesh.alpha(white(color, 0.7f), a), Mesh.alpha(color, 0));
        for (int i = 0; i < 14; i++) {
            double ph = (time * 0.25 + hash(i)) % 1.0;
            double ang = hash(i * 3.3) * Math.PI * 2, rr = width * 0.45 * hash(i * 5.1);
            Vec3d p = base.add(Math.cos(ang) * rr, ph * height * 0.7, Math.sin(ang) * rr);
            Mesh.orb(p, 0.06, white(color, 0.6f), a * (float) Math.sin(ph * Math.PI));
        }
    }

    // ================= Земля =================
    /** Плоское мягкое пятно на земле (эллипс), например след ноги. */
    public static void groundGlow(Vec3d c, Vec3d forward, double halfLen, double halfWid, int color, float a) {
        Vec3d side = new Vec3d(-forward.z, 0, forward.x);
        int n = 18;
        int in = Mesh.alpha(color, a), mid = Mesh.alpha(color, a * 0.45f), out = Mesh.alpha(color, 0);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d d1 = forward.multiply(Math.cos(t) * halfLen).add(side.multiply(Math.sin(t) * halfWid));
            Vec3d d2 = forward.multiply(Math.cos(u) * halfLen).add(side.multiply(Math.sin(u) * halfWid));
            Mesh.glow(c, c.add(d1.multiply(0.6)), c.add(d2.multiply(0.6)), c, in, mid, mid, in);
            Mesh.glow(c.add(d1.multiply(0.6)), c.add(d1), c.add(d2), c.add(d2.multiply(0.6)), mid, out, out, mid);
        }
    }

    /** Мягкий диск на земле от центра (прозрачный) к краю (цвет) - заливка круга прыжка. */
    public static void groundFill(Vec3d c, double radius, int color, float a) {
        int n = 48;
        int none = Mesh.alpha(color, 0), edge = Mesh.alpha(color, a);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d p = c.add(Math.cos(t) * radius, 0, Math.sin(t) * radius), q = c.add(Math.cos(u) * radius, 0, Math.sin(u) * radius);
            Mesh.glow(c, p, q, c, none, edge, edge, none);
        }
    }

    // ================= Снежинка =================
    public static void snowflake(Vec3d c, double r, double spin, int color, float a) {
        Mesh.orb(c, r * 0.8, color, a * 0.5f);
        for (int i = 0; i < 6; i++) {
            double ang = spin + i * Math.PI / 3;
            Vec3d dir = Mesh.right().multiply(Math.cos(ang)).add(Mesh.up().multiply(Math.sin(ang)));
            Vec3d tip = c.add(dir.multiply(r));
            Mesh.softLine(c, tip, r * 0.2, r * 0.1, Mesh.alpha(white(color, 0.5f), a), Mesh.alpha(color, a * 0.8f));
            for (double at : new double[]{0.45, 0.7}) {
                Vec3d joint = c.add(dir.multiply(r * at));
                for (int s = -1; s <= 1; s += 2) {
                    Vec3d br = Mesh.right().multiply(Math.cos(ang + s * 0.85)).add(Mesh.up().multiply(Math.sin(ang + s * 0.85)));
                    Mesh.softLine(joint, joint.add(br.multiply(r * (at < 0.5 ? 0.34 : 0.22))), r * 0.12, r * 0.06,
                            Mesh.alpha(color, a * 0.9f), Mesh.alpha(color, a * 0.4f));
                }
            }
        }
    }
}
