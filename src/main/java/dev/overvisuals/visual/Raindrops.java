package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.Random;

/** Ground Shader, «Капли дождя»: капли падают вокруг игрока и разбиваются о землю брызгами. */
public final class Raindrops {
    private Raindrops() { }

    private static final int MAX = 500, SPLASH = 160;
    private static final double RANGE = 13;
    private static final Random RND = new Random();
    private static final double[] X = new double[MAX], Y = new double[MAX], Z = new double[MAX], G = new double[MAX];
    private static final double[] SX = new double[SPLASH], SY = new double[SPLASH], SZ = new double[SPLASH];
    private static final float[] V = new float[MAX], AGE = new float[SPLASH];
    private static int alive, next;

    public static void reset() {
        alive = 0;
        java.util.Arrays.fill(AGE, 9);
    }

    public static boolean on() { return Modules.GROUND_SHADER.enabled && Modules.GROUND_SHADER.on("drops"); }

    private static void spawn(MinecraftClient mc, int i, Vec3d c, boolean anyHeight) {
        double a = RND.nextDouble() * Math.PI * 2, r = Math.sqrt(RND.nextDouble()) * RANGE;
        X[i] = c.x + Math.cos(a) * r;
        Z[i] = c.z + Math.sin(a) * r;
        G[i] = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(X[i]), (int) Math.floor(Z[i]));
        Y[i] = Math.max(G[i], c.y) + (anyHeight ? RND.nextDouble() * 12 : 8 + RND.nextDouble() * 4);
        V[i] = 0.8f + RND.nextFloat() * 0.4f;
    }

    private static long last;

    /** После шейдеров: иначе мокрая земля перекрашивала бы капли. */
    public static void draw() {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        render(mc, dt);
        if (!on()) return;
        Mesh.flush(new net.minecraft.client.util.math.MatrixStack(), mc.getBufferBuilders().getEntityVertexConsumers());
        Mesh.drawGlow();
    }

    private static void render(MinecraftClient mc, float dt) {
        if (!on() || mc.world == null) {
            alive = 0;
            return;
        }
        Module m = Modules.GROUND_SHADER;
        Vec3d c = Mesh.camera();
        int count = Math.min(MAX, Math.round(m.f("dropcount") / 100f * MAX));
        float size = m.f("dropsize") / 100f, speed = m.f("dropspeed") / 100f * 11;
        boolean splash = m.on("splash");
        while (alive < count) spawn(mc, alive++, c, true);
        alive = count;
        Vec3d right = Mesh.right();
        int top = Mesh.alpha(0xFFBFD9FF, 0.04f), low = Mesh.alpha(0xFFDCEBFF, 0.5f);
        double w = 0.009 * size, len = (0.16 + 0.03 * speed) * size;
        for (int i = 0; i < count; i++) {
            Y[i] -= V[i] * speed * dt;
            double dx = X[i] - c.x, dz = Z[i] - c.z;
            boolean far = dx * dx + dz * dz > (RANGE + 3) * (RANGE + 3) || Y[i] < c.y - 24;
            if (far || Y[i] <= G[i]) {
                if (!far && splash) {
                    SX[next] = X[i];
                    SY[next] = G[i];
                    SZ[next] = Z[i];
                    AGE[next] = 0;
                    next = (next + 1) % SPLASH;
                }
                spawn(mc, i, c, far);
                continue;
            }
            double rx = right.x * w, rz = right.z * w, y2 = Y[i] + len;
            Mesh.glow(new Vec3d(X[i] - rx, Y[i], Z[i] - rz), new Vec3d(X[i] + rx, Y[i], Z[i] + rz),
                    new Vec3d(X[i] + rx * 0.4, y2, Z[i] + rz * 0.4), new Vec3d(X[i] - rx * 0.4, y2, Z[i] - rz * 0.4), low, low, top, top);
        }
        if (!splash) return;
        Vec3d up = Mesh.up();
        for (int i = 0; i < SPLASH; i++) {
            if (AGE[i] > 1) continue;
            AGE[i] += dt / 0.32f;
            float t = Math.min(1, AGE[i]);
            int col = Mesh.alpha(0xFFDCEBFF, 0.7f * (1 - t));
            double q = 0.013 * size * (1 - t * 0.5);
            for (int j = 0; j < 4; j++) {
                double a = i * 2.4 + j * 1.571 + j * 0.3, r = t * 0.17 * size, h = (t - t * t) * (0.45 + 0.12 * (j & 1)) * size;
                Vec3d p = new Vec3d(SX[i] + Math.cos(a) * r, SY[i] + 0.01 + h, SZ[i] + Math.sin(a) * r);
                Vec3d x = right.multiply(q), y = up.multiply(q);
                Mesh.glow(p.subtract(x).subtract(y), p.add(x).subtract(y), p.add(x).add(y), p.subtract(x).add(y), col, col, col, col);
            }
        }
    }
}
