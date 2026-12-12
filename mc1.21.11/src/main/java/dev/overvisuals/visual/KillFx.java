package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * Общие приёмы килл-эффектов: лёгкая тряска камеры, мягкие тени, огонь, подпалины и трещины.
 * Всё рисуется собственной геометрией мода.
 */
public final class KillFx {
    // ================= Тряска камеры =================
    private static float shakeAmp;
    private static long shakeStart;

    /** Толчок камеры: amount ~0.2 - лёгкий, 1 - сильный удар. Слабеет с расстоянием от камеры. */
    public static void kick(float amount, Vec3d at) {
        if (!Modules.KILL_EFFECT.on("shake")) return;
        double d = at == null ? 0 : at.distanceTo(Mesh.camera());
        float k = (float) (amount / (1 + Math.max(0, d - 4) * 0.18));
        float cur = current();
        if (k > cur) {
            shakeAmp = k;
            shakeStart = System.nanoTime();
        }
    }

    private static float current() {
        if (shakeAmp <= 0) return 0;
        float since = (System.nanoTime() - shakeStart) / 1e9f;
        float a = shakeAmp * (float) Math.exp(-since * 5.5);
        if (a < 0.002f) {
            shakeAmp = 0;
            return 0;
        }
        return a;
    }

    private static float wave(double t, double seed) {
        return (float) (Math.sin(t * 47 + seed) * 0.6 + Math.sin(t * 83 + seed * 2.3) * 0.3 + Math.sin(t * 131 + seed * 4.1) * 0.1);
    }

    public static float shakeX() {
        float a = current();
        return a == 0 ? 0 : a * 0.018f * wave(System.nanoTime() / 1e9, 1.7);
    }

    public static float shakeY() {
        float a = current();
        return a == 0 ? 0 : a * 0.018f * wave(System.nanoTime() / 1e9, 5.3);
    }

    public static float shakeRoll() {
        float a = current();
        return a == 0 ? 0 : a * 0.008f * wave(System.nanoTime() / 1e9, 9.1);
    }

    // ================= Настройки =================
    /** Множитель количества частиц из настроек (0.25..2). */
    public static double density() { return Modules.KILL_EFFECT.f("fx") / 100.0; }

    public static int count(int base) { return Math.max(1, (int) Math.round(base * density())); }

    /** Цвет свечения из настроек. */
    public static int hue() { return Modules.KILL_EFFECT.color(); }

    // ================= Земля =================
    /** Мягкая тень под летящим предметом: чем ближе он к земле, тем темнее и чётче. */
    public static void shadow(Vec3d ground, double radius, float strength) {
        if (strength <= 0.01f || radius <= 0.01) return;
        int n = 20;
        Vec3d c = ground.add(0, 0.015, 0);
        int in = Mesh.alpha(0x000000, 0.55f * strength), mid = Mesh.alpha(0x000000, 0.3f * strength), out = Mesh.alpha(0x000000, 0);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            Vec3d p1 = c.add(Math.cos(a) * radius * 0.55, 0, Math.sin(a) * radius * 0.55), p2 = c.add(Math.cos(b) * radius * 0.55, 0, Math.sin(b) * radius * 0.55);
            Vec3d q1 = c.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), q2 = c.add(Math.cos(b) * radius, 0, Math.sin(b) * radius);
            Mesh.solid(c, p1, p2, c, in, mid, mid, in);
            Mesh.solid(p1, q1, q2, p2, mid, out, out, mid);
        }
    }

    /** Тень предмета на высоте height над землёй (больше и бледнее, когда он высоко). */
    public static void dropShadow(Vec3d ground, double size, double height) {
        double h = Math.max(0, height);
        shadow(ground, size * (0.8 + h * 0.06), (float) (1 / (1 + h * 0.18)));
    }

    /** Подпалина: неровное тёмное пятно с мягким краем; a - непрозрачность. */
    public static void scorch(Vec3d c, double r, float a, int seed) {
        if (a <= 0.01f || r <= 0.02) return;
        int n = 28;
        Vec3d o = c.add(0, 0.018, 0);
        int core = Mesh.alpha(0x0E0A08, 0.7f * a), mid = Mesh.alpha(0x1E1612, 0.45f * a), edge = Mesh.alpha(0x2A211B, 0);
        for (int i = 0; i < n; i++) {
            double a1 = Math.PI * 2 * i / n, a2 = Math.PI * 2 * (i + 1) / n;
            double r1 = r * (0.8 + 0.3 * Fx.hash(seed + i * 1.37)), r2 = r * (0.8 + 0.3 * Fx.hash(seed + ((i + 1) % n) * 1.37));
            Vec3d m1 = o.add(Math.cos(a1) * r1 * 0.6, 0, Math.sin(a1) * r1 * 0.6), m2 = o.add(Math.cos(a2) * r2 * 0.6, 0, Math.sin(a2) * r2 * 0.6);
            Vec3d e1 = o.add(Math.cos(a1) * r1, 0, Math.sin(a1) * r1), e2 = o.add(Math.cos(a2) * r2, 0, Math.sin(a2) * r2);
            Mesh.solid(o, m1, m2, o, core, mid, mid, core);
            Mesh.solid(m1, e1, e2, m2, mid, edge, edge, mid);
        }
    }

    /** Тонкие тёмные трещины в земле от точки удара. */
    public static void cracks(Vec3d c, double r, float a, int seed) {
        if (a <= 0.01f || r <= 0.02) return;
        Vec3d o = c.add(0, 0.02, 0);
        for (int i = 0; i < 7; i++) {
            double ang = Math.PI * 2 * i / 7 + Fx.hash(seed + i) * 0.5;
            double len = r * (0.55 + 0.45 * Fx.hash(seed + i * 7.3));
            Vec3d prev = o;
            for (int k = 1; k <= 4; k++) {
                double kk = k / 4.0, bend = ang + (Fx.hash(seed + i * 13 + k) - 0.5) * 0.6;
                Vec3d next = o.add(Math.cos(bend) * len * kk, 0, Math.sin(bend) * len * kk);
                flatLine(prev, next, 0.06 * (1 - kk * 0.7), Mesh.alpha(0x16120F, a * 0.75f));
                prev = next;
            }
        }
    }

    /** Полоса, лежащая на земле. */
    public static void flatLine(Vec3d a, Vec3d b, double w, int color) {
        Vec3d d = b.subtract(a);
        Vec3d side = new Vec3d(-d.z, 0, d.x);
        if (side.lengthSquared() < 1e-10) return;
        side = side.normalize().multiply(w / 2);
        Mesh.solid(a.add(side), b.add(side), b.subtract(side), a.subtract(side), color);
    }

    /** Огненный шар: клубы огня быстро остывают и становятся дымом. t - секунды с взрыва. */
    public static void fireball(Vec3d c, double t, double size, int seed) {
        if (t < 0 || t > 1.4) return;
        double grow = 1 - Math.exp(-t * 8);
        float life = (float) Math.max(0, 1 - t / 1.4);
        float hot = (float) Math.max(0, 1 - t / 0.6);
        Mesh.orb(c, size * 2.2 * grow, 0xFFFF9A40, 0.45f * hot);
        int n = count(16);
        for (int i = 0; i < n; i++) {
            double ang = Fx.hash(seed + i * 1.7) * Math.PI * 2, up = Fx.hash(seed + i * 4.1) * 1.1 - 0.15;
            Vec3d dir = new Vec3d(Math.cos(ang), up, Math.sin(ang)).normalize();
            Vec3d p = c.add(dir.multiply(size * (0.3 + 0.6 * Fx.hash(seed + i * 2.9)) * grow)).add(0, t * t * size * 0.8, 0);
            double cool = Math.min(1, t * 1.8 + Fx.hash(i) * 0.2);
            int col = cool < 0.5 ? Shapes.blend(0xFFFFE6A0, 0xFFFF7A1E, cool * 2) : Shapes.blend(0xFFFF7A1E, 0xFF2A2420, (cool - 0.5) * 2);
            double r = size * (0.28 + 0.2 * Fx.hash(seed + i * 8.3)) * (0.6 + grow * 0.6) * (1 + t * 0.5);
            if (cool < 0.7) Voxel.fire(p, r, col, life, seed + i + t);
            else Voxel.smoke(p, r, col, life, seed + i + t);
        }
    }

    /** Кольцо пыли: клубы разбегаются от центра по земле. */
    public static void dustRing(Vec3d c, double t, double radius, int color, int seed) {
        if (t < 0 || t > 1.4) return;
        double k = 1 - Math.pow(1 - t / 1.4, 3);
        float a = (float) (1 - t / 1.4);
        int n = count(18);
        for (int i = 0; i < n; i++) {
            double ang = Math.PI * 2 * i / n + Fx.hash(seed + i) * 0.3;
            double r = radius * k * (0.8 + 0.3 * Fx.hash(seed + i * 2.1));
            Voxel.smoke(c.add(Math.cos(ang) * r, 0.12 + k * 0.3 * Fx.hash(i * 3.3), Math.sin(ang) * r),
                    0.14 + k * 0.18, color, a, seed + i + t * 2);
        }
    }
}
