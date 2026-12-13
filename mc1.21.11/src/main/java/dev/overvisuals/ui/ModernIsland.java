package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Водяной знак "Modern Island": сверху капсула с треком (обложка, "исполнитель - название", три точки),
 * под ней на время выезжает плашка "Модуль enabled/disabled" с галочкой,
 * ниже - текущая строка песни и следующая, бледнее.
 */
final class ModernIsland {
    private ModernIsland() {}

    private static final int WHITE = 0xFFFFFFFF, GREY = 0xFF9A9AA3, GREEN = 0xFF4BD66F, RED = 0xFFFF5A64;
    private static float w = -1, nw = -1, noteK, lyricK;
    private static int lastLine = -2;
    private static long lineAt, frame = System.nanoTime();
    private static String prevLine = "", lastTrack = "";
    private static List<Lyrics.Line> lastLines = List.of();

    static void render(DrawContext ctx, MinecraftClient mc, Module m, float s) {
        Island.watch();
        Media.poll();
        long now = System.currentTimeMillis();
        long nanos = System.nanoTime();
        float dt = Math.min(0.1f, (nanos - frame) / 1e9f);
        frame = nanos;

        boolean music = m.on("music") && !Media.title.isEmpty();
        Fonts.Atlas f = Fonts.get(Math.round(12 * s));
        Fonts.Atlas fs = Fonts.get(Math.round(10.5f * s));

        // ---- верхняя капсула
        String text;
        if (music) text = Media.artist.isBlank() ? Media.title : Media.artist + " - " + Media.title;
        else {
            String title = m.get("title").text.isBlank() ? "Over Visuals" : m.get("title").text.trim();
            StringBuilder sb = new StringBuilder(title);
            if (m.on("nick")) sb.append("  ·  ").append(mc.player.getName().getString());
            if (m.on("fps")) sb.append("  ·  ").append(mc.getCurrentFps()).append(" fps");
            text = sb.toString();
        }
        float maxText = 230 * s;
        float textW = Math.min(maxText, f.width(text));
        float h = 26 * s, icon = 17 * s;
        float tw = 8 * s + icon + 8 * s + textW + 10 * s + 16 * s + 9 * s;
        if (w < 0) w = tw;
        w += (tw - w) * Math.min(1, dt * 12);
        float sw = mc.getWindow().getFramebufferWidth();
        float x = Hud.pos(m.f("x"), sw, w);
        if (Math.abs(m.f("x") - 50) < 6) x = (sw - w) / 2;
        float y = Math.max(4 * s, Hud.pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h));
        float cx = x + w / 2;
        Hud.RECTS.put(m, new float[]{x, y, w, h});

        Draw.begin(ctx);
        pill(ctx, x, y, w, h, s, m.on("glow"), m.f("alpha") / 100f);
        float iy = y + h / 2;
        Identifier cover = music ? Island.coverTexture(mc) : null;
        float ix = x + 8 * s;
        if (cover != null) {
            final float ox = ix, oy = iy - icon / 2;
            Draw.image(ctx, cover, ox, oy, icon, icon, icon / 2,
                    (px, py) -> new float[]{(px - ox) / icon, (py - oy) / icon}, Draw.alpha(WHITE, Island.coverAlpha()));
        } else if (music) {
            Draw.circle(ctx, ix + icon / 2, iy, icon / 2, 0xFF2A2A31);
            Hud.logo(ctx, ix + icon / 2, iy, 4.6f * s, s * 0.8f, WHITE);
        } else Hud.logo(ctx, ix + icon / 2, iy, 6 * s, s, WHITE);
        float tx = ix + icon + 8 * s;
        float ty = y + (h - f.lineHeight) / 2f;
        Draw.end(ctx);
        double gs = mc.getWindow().getScaleFactor();
        ctx.enableScissor((int) (tx / gs), (int) (y / gs), (int) Math.ceil((tx + textW + 1) / gs), (int) Math.ceil((y + h) / gs));
        Draw.begin(ctx);
        float over = f.width(text) - textW;
        float shift = 0;
        if (over > 0) { // длинное название плавно едет туда и обратно
            double period = 4 + over / (30 * s);
            double ph = (now / 1000.0 % (period * 2)) / period;
            double k = ph < 1 ? ph : 2 - ph;
            k = Math.max(0, Math.min(1, (k - 0.15) / 0.7));
            shift = (float) (over * (k * k * (3 - 2 * k)));
        }
        Draw.text(ctx, f, text, tx - shift, ty, WHITE);
        Draw.end(ctx);
        ctx.disableScissor();
        Draw.begin(ctx);
        float dx = x + w - 9 * s - 16 * s;
        for (int i = 0; i < 3; i++) Draw.circle(ctx, dx + 2 * s + i * 6 * s, iy, 1.6f * s, Draw.alpha(WHITE, 0.85f));
        Draw.end(ctx);

        float below = y + h + 6 * s;

        // ---- плашка уведомления
        boolean noteOn = now >= Island.noteStart() - 280 && now < Island.noteUntil();
        noteK += ((noteOn ? 1 : 0) - noteK) * Math.min(1, dt * (noteOn ? 11 : 8));
        if (noteK > 0.01f) {
            String name = Island.noteModule.isEmpty() ? Island.note() : Island.noteModule;
            String state = Island.noteModule.isEmpty() ? "" : Island.notePositive() ? "enabled" : "disabled";
            int sc = Island.notePositive() ? GREEN : RED;
            float nh = 22 * s, nr = nh / 2;
            float ntw = 6 * s + 14 * s + 7 * s + f.width(name) + (state.isEmpty() ? 0 : 5 * s + fs.width(state)) + 10 * s;
            if (nw < 0) nw = ntw;
            nw += (ntw - nw) * Math.min(1, dt * 14);
            float e = ease(noteK);
            float nx = cx - nw / 2, ny = below - 8 * s * (1 - e);
            float old = Draw.fade;
            Draw.fade = old * e;
            Draw.begin(ctx);
            pill(ctx, nx, ny, nw, nh, s, false, m.f("alpha") / 100f);
            Draw.outline(ctx, nx, ny, nw, nh, nr, 1 * s, Draw.alpha(sc, 0.55f), Draw.alpha(sc, 0.35f));
            float ccx = nx + 6 * s + 7 * s, ccy = ny + nh / 2;
            Draw.circle(ctx, ccx, ccy, 7 * s, sc);
            if (Island.notePositive()) { // галочка
                Draw.line(ctx, ccx - 3.2f * s, ccy + 0.2f * s, ccx - 0.8f * s, ccy + 2.6f * s, 1.6f * s, 0xFF0B0B0D);
                Draw.line(ctx, ccx - 0.8f * s, ccy + 2.6f * s, ccx + 3.4f * s, ccy - 2.6f * s, 1.6f * s, 0xFF0B0B0D);
            } else { // крестик
                Draw.line(ctx, ccx - 2.6f * s, ccy - 2.6f * s, ccx + 2.6f * s, ccy + 2.6f * s, 1.6f * s, 0xFF0B0B0D);
                Draw.line(ctx, ccx - 2.6f * s, ccy + 2.6f * s, ccx + 2.6f * s, ccy - 2.6f * s, 1.6f * s, 0xFF0B0B0D);
            }
            float lx = ccx + 7 * s + 7 * s;
            Draw.text(ctx, f, name, lx, ny + (nh - f.lineHeight) / 2f, WHITE);
            if (!state.isEmpty())
                Draw.text(ctx, fs, state, lx + f.width(name) + 5 * s, ny + (nh - fs.lineHeight) / 2f + 0.5f * s, sc);
            Draw.end(ctx);
            Draw.fade = old;
            below += (nh + 7 * s) * e;
        } else nw = -1;

        // ---- текст песни
        List<Lyrics.Line> lines = music && m.on("lyrics") ? Lyrics.get(Media.artist, Media.title, Media.duration) : List.of();
        String track = Media.artist + "|" + Media.title;
        if (!track.equals(lastTrack) || lines != lastLines) { // другой трек или текст только что загрузился
            lastTrack = track;
            lastLines = lines;
            lastLine = -2;
            prevLine = "";
            lineAt = 0;
        }
        int idx = lines.isEmpty() ? -1 : Lyrics.index(lines, Media.now());
        String cur = idx >= 0 ? lines.get(idx).text() : "";
        String next = idx + 1 < lines.size() ? lines.get(idx + 1).text() : "";
        if (idx >= 0 && cur.isEmpty()) cur = "• • •"; // проигрыш без слов
        if (idx != lastLine) {
            // по порядку - плавная смена; перемотка или первый кадр - сразу, без анимации
            boolean step = lastLine >= -1 && idx == lastLine + 1;
            prevLine = step && lastLine >= 0 ? text(lines.get(lastLine).text()) : "";
            lineAt = step ? now : 0;
            lastLine = idx;
        }
        boolean show = !lines.isEmpty() && (idx >= 0 || !next.isEmpty());
        lyricK += ((show ? 1 : 0) - lyricK) * Math.min(1, dt * 8);
        if (lyricK > 0.01f) {
            float maxW = Math.max(220 * s, w * 1.6f);
            Fonts.Atlas fl = fit(cur, 12.5f * s, maxW);
            Fonts.Atlas fn = fit(next, 10.5f * s, maxW);
            float p = ease(Math.min(1, (now - lineAt) / 320f));
            float lh = fl.lineHeight + 3 * s;
            float ly = below + 2 * s;
            float old = Draw.fade;
            Draw.fade = old * lyricK;
            Draw.begin(ctx);
            // старая строка уходит вверх и гаснет, новая поднимается на её место, следующая проявляется снизу
            if (p < 1 && !prevLine.isEmpty())
                shadowText(ctx, fit(prevLine, 12.5f * s, maxW), clip(prevLine, maxW, fl), cx, ly - lh * 0.5f * p, Draw.alpha(WHITE, 1 - p), s);
            if (!cur.isEmpty())
                shadowText(ctx, fl, clip(cur, maxW, fl), cx, ly + lh * 0.5f * (1 - p), Draw.alpha(Draw.lerpColor(GREY, WHITE, p), 0.35f + 0.65f * p), s);
            if (!next.isEmpty())
                shadowText(ctx, fn, clip(next, maxW, fn), cx, ly + lh + 1 * s + 5 * s * (1 - p), Draw.alpha(GREY, 0.85f * p), s);
            Draw.end(ctx);
            Draw.fade = old;
        }
    }

    private static String text(String t) {
        return t.isEmpty() ? "• • •" : t;
    }

    /** Шрифт, при котором строка влезает по ширине (не мельче 9 px). */
    private static Fonts.Atlas fit(String t, float px, float maxW) {
        Fonts.Atlas f = Fonts.get(Math.round(px));
        if (t.isEmpty() || f.width(t) <= maxW) return f;
        int size = Math.max(9, (int) Math.floor(px * maxW / f.width(t)));
        return Fonts.get(size);
    }

    /** Если и мелким шрифтом не влезло - обрезаем с многоточием. */
    private static String clip(String t, float maxW, Fonts.Atlas f) {
        if (f.width(t) <= maxW) return t;
        int n = t.length();
        while (n > 1 && f.width(t.substring(0, n) + "...") > maxW) n--;
        return t.substring(0, n).trim() + "...";
    }

    private static void shadowText(DrawContext ctx, Fonts.Atlas f, String t, float cx, float y, int color, float s) {
        float x = cx - f.width(t) / 2f;
        int a = (color >>> 24);
        Draw.text(ctx, f, t, x + 1 * s, y + 1 * s, (a * 3 / 5) << 24);
        Draw.text(ctx, f, t, x, y, color);
    }

    /** Чёрная капсула с тонкой светлой кромкой. */
    private static void pill(DrawContext ctx, float x, float y, float w, float h, float s, boolean glow, float alpha) {
        float a = Math.max(0.35f, Math.min(1f, alpha));
        float r = h / 2;
        if (glow) for (int i = 3; i >= 1; i--)
            Draw.round(ctx, x - i * 2 * s, y - i * 2 * s + s, w + i * 4 * s, h + i * 4 * s, r + i * 2 * s, Draw.alpha(0xFF000000, 0.1f * a));
        Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF0A0A0D, 0.94f * a));
        Draw.outline(ctx, x, y, w, h, r, 1 * s, Draw.alpha(WHITE, 0.16f * a), Draw.alpha(WHITE, 0.05f * a));
    }

    private static float ease(float t) {
        float i = 1 - t;
        return 1 - i * i * i;
    }
}
