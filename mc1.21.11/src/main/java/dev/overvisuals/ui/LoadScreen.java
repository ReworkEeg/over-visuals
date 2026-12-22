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
 * Живая картина, а в центре шестиугольник-знак, по граням которого бежит ход загрузки.
 */
public final class LoadScreen {
    private LoadScreen() { }

    public static final int BG = 0xFF060810;
    private static float shown, busy, titleK, tipK;
    private static long last;
    private static boolean broken;
    private static String title = "";
    private static int tip = (int) (System.nanoTime() / 1000 % 7), theme;
    private static long tipAt;
    /** Экран мира закрылся: картина ещё немного тает поверх мира. */
    private static float leaving;

    private static final String[] TIPS = {"ПКМ по функции открывает её настройки", "В чате HUD можно двигать мышью, а колесом менять размер",
            "Цвет цифр урона настраивается в Damage Numbers", "Готовые наборы функций лежат в настройках меню",
            "Конфиги сохраняются в меню, раздел Инструменты", "Если нужно больше кадров, включите FPS Boost",
            "Всю первую настройку можно пройти заново: Начать сначала"};

    /** Запуск игры. */
    public static void render(DrawContext ctx, float alpha, float progress, String label) { paint(ctx, alpha, progress, "Over Visuals", label, LoadScene.WORLD, true); }

    /** Экраны игры, вместо которых рисуем свой. true - нарисовано. */
    public static boolean screen(DrawContext ctx, Screen s, int mx, int my, float delta) {
        if (broken || !Modules.MENU.on("loading")) return false;
        String[] text = new String[2];
        float p = LoadInfo.read(s, text); // 0..1 или -1 - сколько осталось, неизвестно; NaN - чужой экран
        if (Float.isNaN(p)) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        int t = LoadScene.WORLD;
        String name = text[0];
        if (mc.world != null) {
            var key = mc.world.getRegistryKey();
            var dim = mc.world.getDimension();
            if (key == World.NETHER || dim.hasCeiling()) t = LoadScene.NETHER;
            else if (key == World.END) t = LoadScene.END;
            if (name == null) name = key == World.OVERWORLD ? "Верхний мир" : key == World.NETHER ? "Нижний мир" : key == World.END ? "Край" : "Over Visuals";
        }
        boolean buttons = false;
        for (var e : s.children()) if (e instanceof PressableWidget) buttons = true;
        paint(ctx, 1, p, name == null || name.isBlank() ? "Over Visuals" : name, text[1], t, !buttons);
        if (broken) return false;
        for (var e : s.children())
            if (e instanceof PressableWidget b) { // «Отмена» - внизу, чтобы не закрывала знак
                b.setPosition((s.width - b.getWidth()) / 2, s.height - b.getHeight() - Math.max(12, s.height / 14));
                b.render(ctx, mx, my, delta);
            }
        if (mc.world != null) leaving = 1;
        return true;
    }

    /** Поверх мира после загрузки: картина плавно растворяется. */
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

    private static void paint(DrawContext ctx, float alpha, float progress, String name, String label, int kind, boolean tips) {
        if (broken || alpha <= 0.004f) return;
        float old = Draw.fade;
        try {
            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - last) / 1e9f);
            boolean fresh = now - last > 700_000_000L;
            last = now;
            LoadScene.theme(kind, dt, fresh);
            theme = kind;
            if (fresh || !name.equals(title)) titleK = fresh ? 0 : 0.35f;
            title = name;
            titleK = Math.min(1, titleK + dt / 0.7f);
            boolean known = progress >= 0;
            busy += ((known ? 0 : 1) - busy) * Math.min(1, dt * 6);
            if (fresh || known && progress < shown - 0.5f) shown = 0; // новая загрузка
            if (known) shown += (Math.max(shown, progress) - shown) * Math.min(1, dt * 9);
            if (progress >= 0.999f && shown > 0.985f) shown = 1;
            MinecraftClient mc = MinecraftClient.getInstance();
            float w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight(), s = Math.max(0.6f, h / 720f);
            float cx = w / 2, cy = h * 0.37f, t = (now / 1_000_000L % 100_000_000L) / 1000f;
            Draw.begin(ctx);
            Draw.fade = alpha;
            LoadScene.draw(ctx, w, h, t, kind);
            // при уходе знак и подпись гаснут раньше картинки и не висят поверх мира
            float front = tips ? alpha : Math.max(0, alpha * 2.5f - 1.5f);
            Draw.fade = front;
            if (front > 0.01f) sign(ctx, cx, cy, 58 * s, s, t);
            int ink = 0xFFF6F7FB;
            float k = 1 - (float) Math.pow(1 - titleK, 3);
            Fonts.Atlas big = Fonts.get(Math.round(30 * s)), small = Fonts.get(Math.round(13 * s)), tiny = Fonts.get(Math.round(11 * s));
            String head = fit(big, Lang.t(name), w * 0.8f);
            Draw.fade = front * k;
            Draw.text(ctx, big, head, cx - big.width(head) / 2f, cy + 86 * s + (1 - k) * 12 * s, ink);
            String l = label == null || label.isBlank() ? "" : Lang.t(label), pc = Math.round(shown * 100) + "%";
            if (!l.isEmpty()) {
                l = fit(small, l, w * 0.7f);
                float gap = 9 * s, full = known ? small.width(l) + gap * 2 + small.width(pc) : small.width(l), x = cx - full / 2, y = cy + 130 * s;
                Draw.text(ctx, small, l, x, y, Draw.alpha(ink, 0.72f));
                if (known) {
                    Draw.circle(ctx, x + small.width(l) + gap, y + small.lineHeight * 0.55f, 1.5f * s, Draw.alpha(ink, 0.45f));
                    Draw.text(ctx, small, pc, x + small.width(l) + gap * 2, y, LoadScene.accent());
                }
            }
            if (tips) tip(ctx, tiny, cx, h - 40 * s, w, alpha, dt, now);
            Draw.fade = alpha;
            Draw.end(ctx);
        } catch (Throwable e) {
            broken = true; // загрузка игры важнее картинки
            System.err.println("[Over Visuals] Экран загрузки: " + e);
        } finally {
            Draw.fade = old;
        }
    }

    private static String fit(Fonts.Atlas f, String s, float max) {
        if (f.width(s) <= max) return s;
        while (s.length() > 1 && f.width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static void tip(DrawContext ctx, Fonts.Atlas f, float cx, float y, float w, float alpha, float dt, long now) {
        if (tipAt == 0) tipAt = now;
        boolean out = now - tipAt > 4_500_000_000L;
        tipK = Math.max(0, Math.min(1, tipK + (out ? -dt : dt) / 0.45f));
        if (out && tipK <= 0) {
            tip = (tip + 1) % TIPS.length;
            tipAt = now;
        }
        String l = fit(f, Lang.t(TIPS[Math.floorMod(tip, TIPS.length)]), w * 0.9f);
        Draw.fade = alpha * tipK;
        Draw.text(ctx, f, l, cx - f.width(l) / 2f, y, 0x9EF6F7FB);
    }

    /** Точка на контуре шестиугольника, u 0..1 от верхней вершины по часовой стрелке. */
    private static float[] hex(float cx, float cy, float r, float u) {
        u = (u % 1 + 1) % 1 * 6;
        int i = (int) u;
        float f = u - i;
        double a = Math.PI / 3 * i - Math.PI / 2, b = a + Math.PI / 3;
        return new float[]{cx + r * (float) (Math.cos(a) * (1 - f) + Math.cos(b) * f), cy + r * (float) (Math.sin(a) * (1 - f) + Math.sin(b) * f)};
    }

    private static void stroke(DrawContext ctx, float cx, float cy, float r, float from, float to, float width, int tail, int head) {
        int n = Math.max(1, Math.round((to - from) * 60));
        float[] p = hex(cx, cy, r, from);
        for (int i = 1; i <= n; i++) {
            float u = from + (to - from) * i / n;
            float[] q = hex(cx, cy, r, u);
            int c = Draw.lerpColor(tail, head, i / (float) n);
            Draw.line(ctx, p[0], p[1], q[0], q[1], width, c);
            Draw.circle(ctx, q[0], q[1], width / 2, c); // без щелей на углах
            p = q;
        }
    }

    /** Знак: шестиугольник, грани которого загораются по ходу загрузки. */
    private static void sign(DrawContext ctx, float cx, float cy, float r, float s, float t) {
        int acc = LoadScene.accent(), ink = 0xFFFFFFFF;
        for (int i = 6; i >= 1; i--) Draw.circle(ctx, cx, cy, r * (0.75f + i * 0.2f), Draw.alpha(0xFF000000, 0.07f)); // тень, чтобы знак читался
        stroke(ctx, cx, cy, r * 1.24f, 0, 1, 1 * s, Draw.alpha(acc, 0.13f), Draw.alpha(acc, 0.13f));
        float spin = t * 0.05f;
        for (int i = 0; i < 3; i++) stroke(ctx, cx, cy, r * 1.24f, spin + i / 3f, spin + i / 3f + 0.09f, 1.4f * s, Draw.alpha(acc, 0), Draw.alpha(acc, 0.6f));
        stroke(ctx, cx, cy, r, 0, 1, 5 * s, Draw.alpha(ink, 0.13f), Draw.alpha(ink, 0.13f));
        float lit = shown * (1 - busy);
        if (lit > 0.004f) {
            stroke(ctx, cx, cy, r, 0, lit, 5 * s, Draw.lerpColor(acc, ink, 0.25f), ink);
            if (lit < 0.995f) spark(ctx, hex(cx, cy, r, lit), s, acc, 1 - busy);
        }
        if (busy > 0.02f) { // сколько осталось, неизвестно: по граням бежит огонёк
            float head = t * 0.42f, len = 0.3f + 0.1f * (float) Math.sin(t * 1.7);
            stroke(ctx, cx, cy, r, head - len, head, 5 * s, Draw.alpha(acc, 0), Draw.alpha(ink, busy));
            spark(ctx, hex(cx, cy, r, head), s, acc, busy);
        }
        float pulse = 1 + 0.05f * (float) Math.sin(t * 2.2);
        for (int i = 4; i >= 1; i--) Draw.circle(ctx, cx, cy, r * (0.3f + i * 0.11f) * pulse, Draw.alpha(acc, 0.05f));
        Draw.circle(ctx, cx, cy, r * 0.32f * pulse, ink);
    }

    private static void spark(DrawContext ctx, float[] p, float s, int c, float a) {
        for (int i = 5; i >= 1; i--) Draw.circle(ctx, p[0], p[1], (3 + i * 3.2f) * s, Draw.alpha(c, 0.1f * a));
        Draw.circle(ctx, p[0], p[1], 4 * s, Draw.alpha(0xFFFFFFFF, a));
    }
}
