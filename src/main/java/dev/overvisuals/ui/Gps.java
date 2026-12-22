package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Lang;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.regex.Pattern;

/** GPS: объёмная стрелка над прицелом поворачивается к введённым координатам, под ней расстояние. */
public final class Gps {
    private Gps() { }

    private static final Pattern NUM = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static String parsed;
    private static double[] target;
    private static float turn, show;
    private static long last;

    /** {x, z} или {x, y, z}; null - координаты не введены. */
    private static double[] target() {
        String s = Modules.GPS.get("pos").text;
        if (!s.equals(parsed)) {
            parsed = s;
            double[] v = NUM.matcher(s).results().mapToDouble(m -> Double.parseDouble(m.group())).limit(3).toArray();
            target = v.length < 2 ? null : v;
        }
        return target;
    }

    /** Команда /gps: пустая строка выключает. Возвращает ответ в чат. */
    public static String set(String s) {
        Module m = Modules.GPS;
        if (s.isBlank() || s.equalsIgnoreCase("off")) {
            m.enabled = false;
            Config.save();
            return "GPS выключен";
        }
        m.get("pos").text = s.trim();
        double[] t = target();
        if (t == null) return "Пример: /gps 100 -250";
        m.enabled = true;
        Config.save();
        return "GPS: идём к " + Math.round(t[0]) + " " + Math.round(t[t.length - 1]);
    }

    public static void render(DrawContext ctx) {
        Module m = Modules.GPS;
        MinecraftClient mc = MinecraftClient.getInstance();
        double[] t = m.enabled ? target() : null;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        show = Math.max(0, Math.min(1, show + (t != null && mc.player != null ? dt : -dt) * 5));
        if (t == null || mc.player == null || show <= 0.01f) return;
        var me = mc.player.getLerpedPos(dev.overvisuals.Compat.tickDelta());
        double dx = t[0] - me.x, dz = t[t.length - 1] - me.z, dy = t.length == 3 ? t[1] - me.y : 0, dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean here = dist < 2.5;
        float want = (float) Math.toRadians(Math.toDegrees(Math.atan2(-dx, dz)) - mc.gameRenderer.getCamera().getYaw());
        float d = (float) Math.IEEEremainder(want - turn, Math.PI * 2);
        turn += d * (1 - (float) Math.exp(-dt * 14)); // стрелка доворачивается плавно и коротким путём

        float w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight(), s = h / 480f * m.f("size") / 100f * (0.7f + 0.3f * show);
        float cx = w / 2, cy = h / 2 - m.f("up") * h / 480f;
        int c = m.color();
        float old = Draw.fade;
        Draw.begin(ctx);
        try {
            Draw.fade = old * show;
            int edge = Draw.lerpColor(c, 0xFFFFFFFF, 0.22f), shade = 0xFF070A18;
            if (here) {
                float p = now / 1_000_000 % 1400 / 1400f;
                Draw.arc(ctx, cx, cy, (4 + 8 * p) * s, 1.6f * s, 0, Math.PI * 2, Draw.alpha(edge, 1 - p));
                Draw.circle(ctx, cx, cy, 5 * s, Draw.alpha(shade, 0.5f));
                Draw.circle(ctx, cx, cy, 3.8f * s, c);
            } else {
                // плоский треугольник со скруглёнными углами и небольшим вырезом сзади, вокруг мягкий тёмный контур
                for (int i = 4; i >= 1; i--) arrow(ctx, cx, cy + 0.4f * s, s, (2.1f + i * 0.75f) * s, Draw.alpha(shade, 0.17f));
                arrow(ctx, cx, cy, s, 2.1f * s, edge);
                arrow(ctx, cx, cy, s, 1.25f * s, c);
            }
            if (m.on("dist")) {
                Fonts.Atlas f = Fonts.get(Math.max(12, Math.round(12.5f * s)));
                String l = here ? Lang.t("На месте") : dist >= 1000 ? String.format(java.util.Locale.ROOT, "%.2fкм", dist / 1000) : String.format(java.util.Locale.ROOT, "%.1fм", dist);
                int x = Math.round(cx - f.width(l) / 2f), y = Math.round(cy + 10.5f * s);
                // тёмный контур на целых пикселях: буквы остаются резкими на любом фоне
                int o = Math.max(1, Math.round(0.75f * s));
                for (int ix = -1; ix <= 1; ix++) for (int iy = -1; iy <= 1; iy++) if (ix != 0 || iy != 0) Draw.text(ctx, f, l, x + ix * o, y + iy * o, Draw.alpha(shade, 0.42f));
                Draw.text(ctx, f, l, x, y, 0xFFFFFFFF);
            }
        } finally {
            Draw.fade = old;
            Draw.end(ctx);
        }
    }

    /** Стрелка: треугольник с вырезом, раздутый на round - углы получаются круглыми. */
    private static void arrow(DrawContext ctx, float cx, float cy, float s, float round, int color) {
        float[][] q = {{0, -7.2f}, {6.0f, 5.4f}, {0, 4.3f}, {-6.0f, 5.4f}};
        float sin = (float) Math.sin(turn), cos = (float) Math.cos(turn);
        // контур обходим по часовой стрелке: у выпуклых углов дуги, у выреза одна точка на биссектрисе
        float[] ox = new float[64], oy = new float[64];
        int n = 0, notch = 0;
        for (int i = 0; i < 4; i++) {
            float[] a = q[(i + 3) % 4], b = q[i], d = q[(i + 1) % 4];
            double n0 = Math.atan2(-(b[0] - a[0]), b[1] - a[1]), n1 = Math.atan2(-(d[0] - b[0]), d[1] - b[1]), sweep = Math.IEEEremainder(n1 - n0, Math.PI * 2);
            int k = i == 2 ? 0 : 9;
            if (i == 2) notch = n;
            for (int j = 0; j <= k; j++) {
                double g = k == 0 ? n0 + sweep / 2 : n0 + sweep * j / k, rad = (k == 0 ? round / Math.cos(sweep / 2) : round) / s;
                double x = b[0] + Math.cos(g) * rad, y = b[1] + Math.sin(g) * rad;
                ox[n] = cx + (float) (x * cos - y * sin) * s;
                oy[n++] = cy + (float) (x * sin + y * cos) * s;
            }
        }
        fan(ctx, ox, oy, notch, n, color);
    }

    private static final float[] V = new float[8 * 160];
    private static final int[] C = new int[4 * 160];

    private static void fan(DrawContext ctx, float[] x, float[] y, int notch, int n, int color) {
        int k = 0, none = color & 0xFFFFFF;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            // веер из выреза: стрелка видна из него целиком
            if (i != notch && j != notch) k = put(k, x[notch], y[notch], x[i], y[i], x[j], y[j], x[notch], y[notch], color, color, color, color);
            // сглаженный край шириной в пиксель
            float dx = x[j] - x[i], dy = y[j] - y[i], l = (float) Math.max(0.001, Math.hypot(dx, dy)), nx = dy / l, ny = -dx / l;
            k = put(k, x[i], y[i], x[j], y[j], x[j] + nx, y[j] + ny, x[i] + nx, y[i] + ny, color, color, none, none);
        }
        Draw.quads(ctx, V, C, k);
    }

    private static int put(int k, float a, float b, float c, float d, float e, float f, float g, float h, int c0, int c1, int c2, int c3) {
        int i = k * 8, j = k * 4;
        V[i] = a; V[i + 1] = b; V[i + 2] = c; V[i + 3] = d; V[i + 4] = e; V[i + 5] = f; V[i + 6] = g; V[i + 7] = h;
        C[j] = c0; C[j + 1] = c1; C[j + 2] = c2; C[j + 3] = c3;
        return k + 1;
    }
}
