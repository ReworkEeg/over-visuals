package dev.overvisuals.ui;

import dev.overvisuals.core.Lang;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.world.World;

/**
 * Экраны загрузки: запуск игры, вход на сервер и в мир, переход в Нижний мир и Край.
 * Минимализм: ровный тёмный фон, знак, название и тонкая линия хода загрузки. Нижний мир и Край отличаются оттенком.
 */
public final class LoadScreen {
    private LoadScreen() { }

    public static final int BG = 0xFF0B0C10;
    private static float shown, busy, titleK, intro;
    private static long last;
    private static boolean broken;
    private static String title = "";
    private static int theme;
    /** Экран мира закрылся: он ещё немного тает поверх мира. */
    private static float leaving;

    /** Запуск игры. */
    public static void render(DrawContext ctx, float alpha, float progress, String label) { paint(ctx, alpha, progress, "Over Visuals", label, WORLD, true); }

    /** Экраны игры, вместо которых рисуем свой. true - нарисовано. */
    public static boolean screen(DrawContext ctx, Screen s, int mx, int my, float delta) {
        if (broken || !Modules.MENU.on("loading")) return false;
        String[] text = new String[2];
        float p = LoadInfo.read(s, text); // 0..1 или -1 - сколько осталось, неизвестно; NaN - чужой экран
        if (Float.isNaN(p)) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        int t = WORLD;
        String name = text[0];
        if (mc.world != null) {
            var key = mc.world.getRegistryKey();
            var dim = mc.world.getDimension();
            if (key == World.NETHER || dim.hasCeiling()) t = NETHER;
            else if (key == World.END) t = END;
            if (name == null) name = key == World.OVERWORLD ? "Верхний мир" : key == World.NETHER ? "Нижний мир" : key == World.END ? "Край" : "Over Visuals";
        }
        paint(ctx, 1, p, name == null || name.isBlank() ? "Over Visuals" : name, text[1], t, true);
        if (broken) return false;
        for (var e : s.children())
            if (e instanceof PressableWidget b) { // «Отмена» - внизу, чтобы не закрывала знак
                b.setPosition((s.width - b.getWidth()) / 2, s.height - b.getHeight() - Math.max(12, s.height / 14));
                b.render(ctx, mx, my, delta);
            }
        if (mc.world != null) leaving = 1;
        return true;
    }

    /** Поверх мира после загрузки: экран плавно растворяется. */
    public static void outro(DrawContext ctx) {
        if (leaving <= 0) return;
        if (MinecraftClient.getInstance().currentScreen != null && !Float.isNaN(LoadInfo.read(MinecraftClient.getInstance().currentScreen, new String[2]))) return;
        leaving -= Math.min(0.12f, (System.nanoTime() - last) / 1e9f) / 0.55f;
        if (leaving <= 0 || broken) {
            leaving = 0;
            return;
        }
        paint(ctx, leaving * leaving * (3 - 2 * leaving), 1, title, "", theme, false);
    }

    private static final int WORLD = 0, NETHER = 1, END = 2;
    /** Фон и цвет линии для каждого мира. */
    private static final int[][] LOOK = {{BG, 0xFFFFFFFF}, {0xFF100A09, 0xFFFF9466}, {0xFF0D0A13, 0xFFC3A6FF}};

    /** whole = false: экран уходит, знак и подпись гаснут раньше фона и не висят поверх мира. */
    private static void paint(DrawContext ctx, float alpha, float progress, String name, String label, int kind, boolean whole) {
        if (broken || alpha <= 0.004f) return;
        float old = Draw.fade;
        try {
            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - last) / 1e9f);
            boolean fresh = now - last > 700_000_000L;
            last = now;
            theme = kind;
            if (fresh) intro = shown = titleK = 0;
            else if (!name.equals(title)) titleK = 0;
            title = name;
            intro = Math.min(1, intro + dt / 0.6f);
            titleK = Math.min(1, titleK + dt / 0.6f);
            boolean known = progress >= 0;
            busy += ((known ? 0 : 1) - busy) * (fresh ? 1 : Math.min(1, dt * 6));
            if (known && progress < shown - 0.5f) shown = 0; // новая загрузка
            if (known) shown += (Math.max(shown, progress) - shown) * Math.min(1, dt * 7);
            if (progress >= 0.999f && shown > 0.985f) shown = 1;
            var win = MinecraftClient.getInstance().getWindow();
            float w = win.getFramebufferWidth(), h = win.getFramebufferHeight(), s = Math.max(0.6f, h / 720f);
            float cx = w / 2, cy = h * 0.44f, t = (now / 1_000_000L % 100_000_000L) / 1000f;
            int bg = LOOK[kind][0], acc = LOOK[kind][1], ink = 0xFFF4F5F8;
            float in = ease(intro), tk = ease(titleK), front = whole ? in : Math.max(0, alpha * 2.5f - 1.5f);
            Draw.begin(ctx);
            Draw.fade = 1;
            for (int i = 0; i < 8; i++) V[i] = i % 8 == 2 || i % 8 == 4 ? w : i == 5 || i == 7 ? h : 0;
            C[0] = C[1] = C[2] = C[3] = Draw.alpha(bg, alpha);
            Draw.quads(ctx, V, C, 1);
            if (front > 0.01f) {
                ring(ctx, cx, cy - (1 - in) * 6 * s, 27 * s, 3.2f * s, Draw.alpha(ink, front));
                Draw.fade = front;
                Draw.circle(ctx, cx, cy - (1 - in) * 6 * s, 27 * s * (0.32f + 0.03f * (float) Math.sin(t * 2.4)), ink);
                Fonts.Atlas big = Fonts.get(Math.round(21 * s)), small = Fonts.get(Math.max(9, Math.round(11 * s)));
                String head = fit(big, Lang.t(name), w * 0.8f);
                Draw.fade = front * tk;
                Draw.text(ctx, big, head, cx - big.width(head) / 2f, cy + 45 * s, ink);
                Draw.fade = front;
                float half = 80 * s, y = cy + 92 * s;
                line(ctx, cx - half, cx + half, y, s, 0xFF000000 | Draw.lerpColor(bg, 0xFFFFFFFF, 0.13f));
                float lit = shown * (1 - busy);
                if (lit > 0.01f) line(ctx, cx - half, cx - half + half * 2 * lit, y, s, acc);
                if (busy > 0.02f) { // сколько осталось, неизвестно: отрезок плавно ходит туда и обратно
                    float m = cx + (half - 22 * s) * (float) Math.sin(t * 2.6), l = 22 * s * busy;
                    line(ctx, m - l, m + l, y, s, acc);
                }
                String l = label == null || label.isBlank() || !whole ? "" : fit(small, Lang.t(label), w * 0.7f);
                if (!l.isEmpty()) Draw.text(ctx, small, l, cx - small.width(l) / 2f, y + 14 * s, Draw.alpha(ink, 0.42f));
            }
            Draw.end(ctx);
        } catch (Throwable e) {
            broken = true; // загрузка игры важнее картинки
            System.err.println("[Over Visuals] Экран загрузки: " + e);
        } finally {
            Draw.fade = old;
        }
    }

    private static float ease(float k) { return 1 - (float) Math.pow(1 - k, 3); }

    /** Горизонтальная линия с круглыми концами. */
    private static void line(DrawContext ctx, float x0, float x1, float y, float s, int c) { Draw.line(ctx, x0, y, x1, y, 2.4f * s, c); }

    private static final float[] V = new float[8 * 160];
    private static final int[] C = new int[4 * 160];

    /** Знак: шестиугольник одной сеткой, без наложений на углах, с гладкими краями. */
    private static void ring(DrawContext ctx, float cx, float cy, float r, float half, int c) {
        int n = 0, none = c & 0xFFFFFF, k = 6;
        float[][] prev = null;
        for (int i = 0; i <= 6; i++) for (int j = 0; j <= k; j++) {
            double a = Math.PI / 3 * i - Math.PI / 2, g = a - Math.PI / 6 + Math.PI / 3 * j / k, m = half / Math.cos(Math.PI / 6);
            float px = cx + (float) Math.cos(a) * r, py = cy + (float) Math.sin(a) * r, gx = (float) Math.cos(g), gy = (float) Math.sin(g), ax = (float) Math.cos(a), ay = (float) Math.sin(a);
            float[][] p = {{px + gx * (half + 1), py + gy * (half + 1)}, {px + gx * half, py + gy * half}, {px - ax * (float) m, py - ay * (float) m}, {px - ax * (float) (m + 1.15), py - ay * (float) (m + 1.15)}};
            if (prev != null) for (int b = 0; b < 3; b++) {
                int o = n * 8, q = n * 4;
                V[o] = prev[b][0]; V[o + 1] = prev[b][1]; V[o + 2] = p[b][0]; V[o + 3] = p[b][1];
                V[o + 4] = p[b + 1][0]; V[o + 5] = p[b + 1][1]; V[o + 6] = prev[b + 1][0]; V[o + 7] = prev[b + 1][1];
                C[q] = C[q + 1] = b == 0 ? none : c;
                C[q + 2] = C[q + 3] = b == 2 ? none : c;
                n++;
            }
            prev = p;
            if (i == 6) break;
        }
        Draw.quads(ctx, V, C, n);
    }

    private static String fit(Fonts.Atlas f, String s, float max) {
        if (f.width(s) <= max) return s;
        while (s.length() > 1 && f.width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
