package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
import web.Out;
public final class Mesh {
    static boolean soft, onTop;
    private static Vec3d camera = Vec3d.ZERO, right = new Vec3d(1, 0, 0), up = new Vec3d(0, 1, 0);
    public static void view(Vec3d c, Vec3d r, Vec3d u) { camera = c; right = r; up = u; soft = onTop = false; }
    public static Vec3d right() { return right; }
    public static Vec3d up() { return up; }
    public static Vec3d camera() { return camera; }
    static void depth(Vec3d a, Vec3d b, Vec3d c, Vec3d d) { Out.quad(Out.GLOW, a, b, c, d, 0, 0, 0, 0); }
    public static void solid(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) { Out.quad(Out.SOLID, a, b, c, d, ca, cb, cc, cd); }
    public static void glow(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) { Out.quad(soft ? Out.SOFT : Out.GLOW, a, b, c, d, ca, cb, cc, cd); }
    public static void sprite(String tex, Vec3d c, Vec3d ax, Vec3d ay, int color) { sprite(tex, c, ax, ay, color, 0, 0, 1, 1); }
    public static void sprite(String tex, Vec3d c, Vec3d ax, Vec3d ay, int color, float u0, float v0, float u1, float v1) {
        Out.tex(tex.equals("square") ? 0 : 1, c.subtract(ax).add(ay), c.add(ax).add(ay), c.add(ax).subtract(ay), c.subtract(ax).subtract(ay), color, u0, v0, u1, v1);
    }
    public static void solid(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color) {
        web.Out.quad(web.Out.SOLID, a, b, c, d, color, color, color, color);
    }
    public static void orb(Vec3d p, double r, int color, float a) {
        if (a <= 0.003f) return;
        double[] rings = {0, 0.15, 0.35, 0.6, 1.0};
        int n = 16;
        for (int k = 0; k + 1 < rings.length; k++) {
            float a1 = (float) Math.exp(-4.2 * rings[k] * rings[k]) * a * 0.75f;
            float a2 = (float) (k + 2 == rings.length ? 0 : Math.exp(-4.2 * rings[k + 1] * rings[k + 1]) * a * 0.75f);
            int c1 = alpha(color, a1), c2 = alpha(color, a2);
            for (int i = 0; i < n; i++) {
                double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
                Vec3d d1 = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t))),
                        d2 = right.multiply(Math.cos(u)).add(up.multiply(Math.sin(u)));
                glow(p.add(d1.multiply(r * rings[k])), p.add(d2.multiply(r * rings[k])),
                        p.add(d2.multiply(r * rings[k + 1])), p.add(d1.multiply(r * rings[k + 1])), c1, c1, c2, c2);
            }
        }
        // раскалённое белое ядро
        disc(p, r * 0.22, alpha(0xFFFFFF, a * 0.9f), alpha(color, 0));
    }
    static void halo(Vec3d p, double r, int color, float a) {
        if (a <= 0.003f) return;
        int n = 14, rings = 6;
        Vec3d[] dir = new Vec3d[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = Math.PI * 2 * i / n;
            dir[i] = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t)));
        }
        for (int k = 0; k < rings; k++) {
            double x = k / (double) rings, y = (k + 1) / (double) rings;
            int in = alpha(color, a * (float) Math.pow(1 - x, 2.4)), out = alpha(color, a * (float) Math.pow(1 - y, 2.4));
            for (int i = 0; i < n; i++) glow(p.add(dir[i].multiply(r * x)), p.add(dir[i + 1].multiply(r * x)),
                    p.add(dir[i + 1].multiply(r * y)), p.add(dir[i].multiply(r * y)), in, in, out, out);
        }
    }
    private static int mixWhite(int c, float k) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        return (c & 0xFF000000) | ((int) (r + (255 - r) * k) << 16) | ((int) (g + (255 - g) * k) << 8) | (int) (b + (255 - b) * k);
    }
    public static void softLine(Vec3d a, Vec3d b, double wa, double wb, int ca, int cb) {
        Vec3d side = b.subtract(a).crossProduct(camera.subtract(a));
        if (side.lengthSquared() < 1e-12) return;
        side = side.normalize();
        Vec3d sa = side.multiply(wa / 2), sb = side.multiply(wb / 2);
        int ea = alpha(ca, 0), eb = alpha(cb, 0);
        glow(a.add(sa), b.add(sb), b, a, ea, eb, cb, ca);
        glow(a, b, b.subtract(sb), a.subtract(sa), ca, cb, eb, ea);
        // ядро
        int ka = alpha(mixWhite(ca, 0.55f), ((ca >>> 24) & 255) / 255f * 0.8f), kb = alpha(mixWhite(cb, 0.55f), ((cb >>> 24) & 255) / 255f * 0.8f);
        Vec3d qa = sa.multiply(0.22), qb = sb.multiply(0.22);
        glow(a.add(qa), b.add(qb), b.subtract(qb), a.subtract(qa), ka, kb, kb, ka);
    }
    private static void disc(Vec3d p, double r, int inner, int outer) {
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            Vec3d e1 = p.add(right.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r));
            Vec3d e2 = p.add(right.multiply(Math.cos(b) * r)).add(up.multiply(Math.sin(b) * r));
            glow(p, e1, e2, p, inner, outer, outer, inner);
        }
    }
    public static void ring(Vec3d center, double radius, double thickness, double trail, int color, float a) {
        int n = 48;
        int full = alpha(color, a), none = alpha(color, 0);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d p = center.add(Math.cos(t) * radius, 0, Math.sin(t) * radius);
            Vec3d q = center.add(Math.cos(u) * radius, 0, Math.sin(u) * radius);
            glow(p.add(0, -thickness, 0), q.add(0, -thickness, 0), q.add(0, thickness, 0), p.add(0, thickness, 0),
                    full, full, full, full);
            if (trail != 0) {
                int soft = alpha(color, a * 0.5f);
                glow(p, q, q.add(0, trail, 0), p.add(0, trail, 0), soft, soft, none, none);
            }
        }
    }
    public static void line(Vec3d a, Vec3d b, double width, int color, boolean glowing) {
        Vec3d side = b.subtract(a).crossProduct(camera.subtract(a));
        if (side.lengthSquared() < 1e-9) return;
        side = side.normalize().multiply(width / 2);
        if (glowing) softLine(a, b, width * 1.6, width * 1.6, color, color);
        else solid(a.add(side), b.add(side), b.subtract(side), a.subtract(side), color);
    }
    public static int alpha(int color, float a) {
        int al = (int) (255 * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (color & 0xFFFFFF);
    }
}
