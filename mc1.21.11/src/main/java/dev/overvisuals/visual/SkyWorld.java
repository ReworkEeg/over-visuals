package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/**
 * Объёмные элементы Skybox, которые стоят прямо в мире (а не нарисованы на "коробке" вокруг него):
 * облака из мягких клубов, светлячки, тлеющие искры. Всё привязано к ячейкам карты - при ходьбе
 * элементы остаются на месте, а на краю видимости плавно растворяются, поэтому границ не видно.
 */
public final class SkyWorld {
    private SkyWorld() {}

    private static double time;

    public static void render(MinecraftClient mc, float dt) {
        Module m = Modules.SKYBOX;
        if (!m.enabled || mc.player == null) return;
        int style = m.i("style");
        time += dt * m.f("aspeed") / 100.0;
        Vec3d cam = Mesh.camera();
        float density = m.f("density") / 100f;
        switch (style) {
            case 2 -> clouds(mc, cam, m, density);
            case 3 -> motes(cam, density, 0xFFE9FF7A, 0xFF9CFF6B, 0.22, 46, false);
            case 4 -> motes(cam, density, 0xFFFF7A3C, 0xFFB43CFF, 0.16, 40, true);
            default -> { }
        }
    }

    private static double hash(long x, long z, int k) { return Aurora.hash(x, z, k); }

    private static double smooth(double edge0, double edge1, double x) {
        double t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }

    /** Дальность, на которой элементы уже растворились (до тумана и края прорисовки). */
    private static double reach(MinecraftClient mc) {
        double view = mc.options.getClampedViewDistance() * 16.0;
        if (Modules.SKYBOX.on("fog")) view = Math.min(view, view * Modules.SKYBOX.f("fogdist") / 100.0 + 24);
        return Math.max(48, Math.min(220, view));
    }

    /** Облака: кучевые облака из 6-10 клубов на высоте 64-76 блоков над игроком, дрейфуют по ветру. */
    private static void clouds(MinecraftClient mc, Vec3d cam, Module m, float density) {
        double cell = 56, far = reach(mc), wind = time * 1.6;
        int base = Sky.color(0, 1.15f) | 0xFF000000;
        int white = Shapes.blend(0xFFFFFFFF, base, 0.1);
        double cloudY = cam.y + 64;
        long gx = (long) Math.floor((cam.x - wind) / cell), gz = (long) Math.floor(cam.z / cell);
        int range = (int) Math.ceil(far / cell) + 1;
        for (long cx = gx - range; cx <= gx + range; cx++) {
            for (long cz = gz - range; cz <= gz + range; cz++) {
                if (hash(cx, cz, 10) > 0.5 * density) continue;
                double ox = (cx + 0.15 + 0.7 * hash(cx, cz, 11)) * cell + wind, oz = (cz + 0.15 + 0.7 * hash(cx, cz, 12)) * cell;
                double oy = cloudY + hash(cx, cz, 13) * 12;
                double dist = Math.hypot(ox - cam.x, oz - cam.z);
                float fade = (float) (smooth(far, far * 0.6, dist) * smooth(6, 20, Math.abs(oy - cam.y) + dist * 0.2));
                if (fade <= 0.01f) continue;
                int puffs = 6 + (int) (hash(cx, cz, 14) * 5);
                double size = 10 + hash(cx, cz, 15) * 9;
                for (int i = 0; i < puffs; i++) {
                    double a = hash(cx, cz, 20 + i) * Math.PI * 2, r = hash(cx, cz, 30 + i) * size * 1.3;
                    double breathe = Math.sin(time * 0.3 + i + cx) * 0.6;
                    Vec3d p = new Vec3d(ox + Math.cos(a) * r * 1.4, oy + hash(cx, cz, 40 + i) * size * 0.3 + breathe, oz + Math.sin(a) * r);
                    double pr = size * (0.55 + 0.45 * hash(cx, cz, 50 + i));
                    Mesh.cloud(p, pr, white, 0.9f * fade);
                }
            }
        }
    }

    /**
     * Светлячки / искры: огоньки в ячейках 6x6 блоков вокруг игрока, у каждого своя траектория.
     * rising - искры медленно поднимаются и гаснут (стиль "Тьма").
     */
    private static void motes(Vec3d cam, float density, int c1, int c2, double r, double far, boolean rising) {
        double cell = 6;
        long gx = (long) Math.floor(cam.x / cell), gy = (long) Math.floor(cam.y / cell), gz = (long) Math.floor(cam.z / cell);
        int range = (int) Math.ceil(far / cell);
        for (long cx = gx - range; cx <= gx + range; cx++) {
            for (long cz = gz - range; cz <= gz + range; cz++) {
                for (long cy = gy - 2; cy <= gy + 3; cy++) {
                    long key = cx * 31 + cy;
                    if (hash(key, cz, 60) > 0.22 * density) continue;
                    double ph = hash(key, cz, 61) * 100, sp = 0.25 + hash(key, cz, 62) * 0.35;
                    double x = (cx + hash(key, cz, 63)) * cell + Math.sin(time * sp + ph) * 1.6;
                    double z = (cz + hash(key, cz, 64)) * cell + Math.cos(time * sp * 0.8 + ph) * 1.6;
                    double y = (cy + hash(key, cz, 65)) * cell + Math.sin(time * sp * 1.3 + ph * 2) * 0.8;
                    float life = 1f;
                    if (rising) {
                        double cyc = (time * 0.12 * sp + hash(key, cz, 66)) % 1.0;
                        y += cyc * cell * 1.5;
                        life = (float) Math.sin(cyc * Math.PI);
                    }
                    Vec3d p = new Vec3d(x, y, z);
                    double dist = p.distanceTo(cam);
                    if (dist < 1.2) continue;
                    float fade = (float) (smooth(far, far * 0.55, dist) * smooth(1.2, 4, dist));
                    // мерцание: огонёк то разгорается, то почти гаснет
                    float blink = (float) (0.35 + 0.65 * Math.pow(0.5 + 0.5 * Math.sin(time * (1.2 + sp * 2) + ph), 3));
                    float a = fade * blink * life;
                    if (a <= 0.02f) continue;
                    int col = Shapes.blend(c1, c2, hash(key, cz, 67));
                    Mesh.orb(p, r * (0.8 + blink * 0.5), col, a);
                }
            }
        }
    }
}
