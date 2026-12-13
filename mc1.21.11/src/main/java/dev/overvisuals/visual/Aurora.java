package dev.overvisuals.visual;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.util.Identifier;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * Скайбокс "Полярное сияние": тёмное ночное небо без солнца и луны, по всему небу медленно колышутся
 * светящиеся ленты сияния (яркий нижний край, лучи, вверх растворяются) и мерцают звёзды.
 */
public final class Aurora {
    private Aurora() {}

    private static final float R = 100f;
    /** Свет складывается, как настоящее свечение. */
    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("overvisuals", "pipeline/aurora"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withBlend(BlendFunction.LIGHTNING)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
            .build();
    private static final int STARS = 700;
    private static final float[][] STAR = new float[STARS][];

    static {
        Random r = new Random(1337);
        for (int i = 0; i < STARS; i++) {
            double az = r.nextDouble() * Math.PI * 2;
            double el = Math.asin(r.nextDouble() * 1.05 - 0.05); // больше звёзд у горизонта, как в настоящем небе
            float size = 0.12f + (float) Math.pow(r.nextDouble(), 4) * 0.35f;
            STAR[i] = new float[]{(float) az, (float) el, size, r.nextFloat() * 6.28f, 0.4f + r.nextFloat() * 0.6f};
        }
    }

    public static boolean active() { return Modules.SKYBOX.enabled && Modules.SKYBOX.i("style") == 1; }

    /** Цвета сияния: нижний край, середина, верх. */
    private static int[] palette(Module m) {
        return switch (m.i("apal")) {
            case 1 -> new int[]{0x4DFFB0, 0x8A7BFF, 0xFF4FA8};
            case 2 -> new int[]{0x4FD8FF, 0x3C7BFF, 0x8A3CFF};
            case 3 -> {
                int c = m.color() & 0xFFFFFF;
                float[] hsb = java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
                yield new int[]{c, java.awt.Color.HSBtoRGB(hsb[0] + 0.12f, hsb[1], hsb[2]) & 0xFFFFFF,
                        java.awt.Color.HSBtoRGB(hsb[0] + 0.25f, hsb[1], hsb[2]) & 0xFFFFFF};
            }
            default -> new int[]{0x3CFF8C, 0x2FE0A0, 0x8A4DFF};
        };
    }

    private static Vector3f dir(double az, double el, float r) {
        double c = Math.cos(el);
        return new Vector3f((float) (c * Math.sin(az)) * r, (float) Math.sin(el) * r, (float) (c * Math.cos(az)) * r);
    }

    private static void v(BufferBuilder b, Matrix4f m, Vector3f p, int rgb, float a) {
        int al = Math.max(0, Math.min(255, (int) (a * 255)));
        b.vertex(m, p.x, p.y, p.z).color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, al);
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    public static void render(MatrixStack ms) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix());
        Module m = Modules.SKYBOX;
        double t = System.nanoTime() / 1e9 * m.f("aspeed") / 100.0;
        float power = m.f("aint") / 100f;
        int[] pal = palette(m);
        Matrix4f mat = ms.peek().getPositionMatrix();
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        // звёзды
        if (m.on("astars")) {
            for (float[] s : STAR) {
                Vector3f c = dir(s[0], s[1], R);
                Vector3f n = new Vector3f(c).normalize();
                Vector3f u = new Vector3f(0, 1, 0).cross(n);
                if (u.lengthSquared() < 1e-4) u.set(1, 0, 0);
                u.normalize().mul(s[2]);
                Vector3f w = new Vector3f(n).cross(u).normalize().mul(s[2]);
                float a = s[4] * (0.65f + 0.35f * (float) Math.sin(t * 1.7 + s[3]));
                v(b, mat, new Vector3f(c).sub(u).sub(w), 0xE8F0FF, a);
                v(b, mat, new Vector3f(c).add(u).sub(w), 0xE8F0FF, a);
                v(b, mat, new Vector3f(c).add(u).add(w), 0xE8F0FF, a);
                v(b, mat, new Vector3f(c).sub(u).add(w), 0xE8F0FF, a);
            }
        }

        // ленты сияния по всему небу
        int bands = 6, seg = 90;
        for (int k = 0; k < bands; k++) {
            double phase = k * 1.91;
            double center = k * Math.PI * 2 / bands + Math.sin(t * 0.021 + phase) * 0.5;
            double span = Math.toRadians(150 + 40 * Math.sin(phase * 3));
            double baseEl = Math.toRadians(k % 3 == 0 ? 42 : 12 + 9 * (k % 2)); // одна лента из трёх идёт высоко над головой
            double height = Math.toRadians(k % 3 == 0 ? 34 : 26 + 10 * Math.sin(phase));
            float bandPower = power * (0.55f + 0.45f * (float) (0.5 + 0.5 * Math.sin(t * 0.13 + phase * 2.3)));
            for (int i = 0; i < seg; i++) {
                double[] us = {i / (double) seg, (i + 1) / (double) seg};
                Vector3f[][] col = new Vector3f[2][4];
                float[] inten = new float[2];
                for (int j = 0; j < 2; j++) {
                    double u = us[j];
                    double az = center + (u - 0.5) * span
                            + Math.sin(u * 7 + t * 0.19 + phase) * 0.06;
                    double el = baseEl + Math.sin(u * 9.3 + t * 0.27 + phase) * Math.toRadians(5)
                            + Math.sin(u * 23 - t * 0.41 + phase * 2) * Math.toRadians(1.6);
                    double h = height * (0.75 + 0.25 * Math.sin(u * 5 + t * 0.15 + phase));
                    // складки занавеса: лента чуть выдвигается к нам и назад
                    float rr = R * (float) (0.92 + 0.06 * Math.sin(u * 13 + t * 0.33 + phase));
                    col[j][0] = dir(az, el - Math.toRadians(1.2), rr);
                    col[j][1] = dir(az, el + Math.toRadians(1.8), rr);
                    col[j][2] = dir(az + 0.02, el + h * 0.45, rr);
                    col[j][3] = dir(az + 0.04, el + h, rr);
                    // концы ленты гаснут, вдоль неё - лучи разной яркости
                    double edge = Math.sin(u * Math.PI);
                    double rays = 0.55 + 0.45 * Math.pow(Math.sin(u * 61 + t * 0.6 + Math.sin(u * 17 + t * 0.2) * 2), 2);
                    inten[j] = (float) (edge * edge * rays) * bandPower;
                }
                int c0 = pal[0], c1 = lerp(pal[0], pal[1], 0.6f), c2 = pal[1], c3 = pal[2];
                float[] alphas = {0f, 0.95f, 0.45f, 0f};
                int[] colors = {c0, c1, c2, c3};
                for (int r = 0; r < 3; r++) {
                    v(b, mat, col[0][r], colors[r], alphas[r] * inten[0]);
                    v(b, mat, col[1][r], colors[r], alphas[r] * inten[1]);
                    v(b, mat, col[1][r + 1], colors[r + 1], alphas[r + 1] * inten[1]);
                    v(b, mat, col[0][r + 1], colors[r + 1], alphas[r + 1] * inten[0]);
                }
            }
        }
        BuiltBuffer built = b.endNullable();
        dev.overvisuals.compat.Gpu.draw(PIPELINE, built, mv, new org.joml.Vector4f(1, 1, 1, 1), null);
    }
}
