package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamic Island (он же Watermark): чёрная капсула сверху по центру, плавно меняет размер.
 * Режим (PvP с таймером боя), телепортация, ник, пинг, FPS, время и компактная музыка; уведомления о модулях.
 * По ПКМ (в чате) или клавише раскрывается панель: музыка с управлением, таймеры, все боссбары и информация.
 */
public final class Island {
    private Island() {}

    private enum State { NORMAL, NOTIFICATION }

    private static final int WHITE = 0xFFFFFFFF, GREY = 0xFF8E8E96;

    private static float w = -1, h = -1;
    private static State shown = State.NORMAL, previous = State.NORMAL;
    private static long switchedAt, lastFrame = System.nanoTime();
    private static String note = "";
    private static boolean notePositive = true;
    private static long noteUntil, noteStart;
    private static final Map<Module, Boolean> STATES = new HashMap<>();
    /** Имя модуля последнего уведомления (пусто - обычный текст). */
    static String noteModule = "";

    static String note() { return note; }
    static boolean notePositive() { return notePositive; }
    static long noteStart() { return noteStart; }
    static long noteUntil() { return noteUntil; }
    static void watch() { }
    static Identifier coverTexture(MinecraftClient mc) { return cover(mc); }

    /** Показать уведомление в острове. */
    public static void notify(String text, boolean positive) {
        noteModule = "";
        note = text;
        notePositive = positive;
        noteStart = System.currentTimeMillis() + 280;
        noteUntil = noteStart + Math.max(1600, (long) (text.length() * 55 + 900));
    }

    /** Следим за включением модулей - каждое переключение показывается уведомлением. */
    private static void watchModules() {
        for (Module m : Modules.ALL) {
            Boolean was = STATES.put(m, m.enabled);
            if (was != null && was != m.enabled && m != Modules.WATERMARK && !m.hidden)
            {
                notify(m.name + (m.enabled ? " включён" : " выключен"), m.enabled);
                noteModule = m.name;
            }
        }
    }

    private static float ease(float t) {
        float i = 1 - t;
        return 1 - i * i * i;
    }

    /** Кусок строки острова: значок (0 - нет, 1 - логотип, 2 - голова), значение и подпись серым. */
    private record Part(int icon, String value, String suffix, int color) {}

    private static List<Part> parts(MinecraftClient mc, Module m) {
        // порядок как у динамического острова: ник | пинг | логотип | fps | время | сервер
        List<Part> list = new ArrayList<>();
        // текущий режим: PvP с таймером боя (красным) или режим игры
        IslandInfo.Timer pvp = IslandInfo.get("pvp");
        String mode = IslandInfo.mode(mc);
        if (!mode.isEmpty()) list.add(new Part(8, mode, pvp != null ? IslandInfo.fmt(pvp.left()) : "", pvp != null ? IslandInfo.PVP : 0));
        if (m.on("nick")) list.add(new Part(3, mc.player.getName().getString(), "", 0));
        if (m.on("ping")) {
            var entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            list.add(new Part(4, String.valueOf(entry == null ? 0 : entry.getLatency()), "ms", 0));
        }
        list.add(new Part(1, "", "", 0));
        IslandInfo.Timer tp = IslandInfo.get("tp");
        if (tp != null) list.add(new Part(9, tp.label, tp.event ? "" : IslandInfo.fmt(tp.left()), tp.color));
        IslandInfo.Timer end = IslandInfo.get("pvp_end");
        if (end != null) list.add(new Part(8, end.label, "", end.color));
        if (m.on("fps")) list.add(new Part(5, String.valueOf(mc.getCurrentFps()), "fps", 0));
        if (m.on("time"))
            list.add(new Part(6, java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), "", 0));
        if (m.on("server"))
            list.add(new Part(7, mc.isInSingleplayer() || mc.getCurrentServerEntry() == null ? "Одиночная игра"
                    : mc.getCurrentServerEntry().address, "", 0));
        // компактное управление музыкой: эквалайзер и название, клик в чате - пауза/продолжение
        if (m.on("music") && !Media.title.isEmpty() && !musicAttached()) {
            String t = Media.title.length() > 22 ? Media.title.substring(0, 20) + "..." : Media.title;
            list.add(new Part(10, t, "", Media.playing ? 0 : GREY));
        }
        return list;
    }

    private static float partWidth(Fonts.Atlas f, Part p, float s) {
        if (p.icon == 1) return 20 * s;
        float pw = f.width(p.value) + (p.suffix.isEmpty() ? 0 : (p.icon >= 8 ? 5 : 1.5f) * s + f.width(p.suffix));
        if (p.icon != 0) pw += 20 * s;
        return pw;
    }

    /** Маленькие значки сегментов острова. */
    private static void icon(DrawContext ctx, int type, float cx, float cy, float s, int c) {
        switch (type) {
            case 3 -> { // человек
                Draw.circle(ctx, cx, cy - 3.2f * s, 2.9f * s, c);
                Draw.round(ctx, cx - 5 * s, cy + 1.2f * s, 10 * s, 5.6f * s, 2.8f * s, c);
            }
            case 4 -> { // сигнал
                for (int i = 0; i < 4; i++) {
                    float bh = (2.6f + i * 2.2f) * s;
                    Draw.round(ctx, cx - 5.6f * s + i * 3.2f * s, cy + 4.8f * s - bh, 2.2f * s, bh, 0.9f * s, c);
                }
            }
            case 5 -> { // монитор
                Draw.outline(ctx, cx - 6 * s, cy - 5 * s, 12 * s, 8.4f * s, 2 * s, 1.5f * s, c, c);
                Draw.round(ctx, cx - 0.75f * s, cy + 3.2f * s, 1.5f * s, 2.2f * s, 0.5f * s, c);
                Draw.round(ctx, cx - 3.5f * s, cy + 5 * s, 7 * s, 1.5f * s, 0.75f * s, c);
            }
            case 6 -> { // часы
                Draw.arc(ctx, cx, cy, 5.6f * s, 1.5f * s, 0, Math.PI * 2, c);
                Draw.line(ctx, cx, cy, cx, cy - 3.4f * s, 1.4f * s, c);
                Draw.line(ctx, cx, cy, cx + 2.6f * s, cy + 1.2f * s, 1.4f * s, c);
            }
            case 7 -> { // сервер
                Draw.arc(ctx, cx, cy, 5.6f * s, 1.4f * s, 0, Math.PI * 2, c);
                Draw.line(ctx, cx - 5.6f * s, cy, cx + 5.6f * s, cy, 1.2f * s, c);
                Draw.line(ctx, cx, cy - 5.6f * s, cx, cy + 5.6f * s, 1.2f * s, c);
            }
            case 8 -> { // скрещённые мечи
                Draw.line(ctx, cx - 5 * s, cy + 5 * s, cx + 5 * s, cy - 5 * s, 1.6f * s, c);
                Draw.line(ctx, cx + 5 * s, cy + 5 * s, cx - 5 * s, cy - 5 * s, 1.6f * s, c);
                Draw.line(ctx, cx - 5.5f * s, cy + 2.5f * s, cx - 2.5f * s, cy + 5.5f * s, 1.6f * s, c);
                Draw.line(ctx, cx + 5.5f * s, cy + 2.5f * s, cx + 2.5f * s, cy + 5.5f * s, 1.6f * s, c);
            }
            case 9 -> { // портал
                Draw.arc(ctx, cx, cy, 5.4f * s, 1.5f * s, 0, Math.PI * 2, c);
                Draw.arc(ctx, cx, cy, 2.6f * s, 1.3f * s, 0, Math.PI * 1.4, c);
            }
            case 10 -> { // эквалайзер
                long now = System.currentTimeMillis();
                for (int i = 0; i < 4; i++) {
                    float wave = Media.playing ? (float) Math.sin(now / 140.0 + i * 1.3) : -0.7f;
                    float bh = (3 + (wave + 1) * 3f) * s;
                    Draw.round(ctx, cx - 6 * s + i * 3.4f * s, cy - bh / 2, 2.2f * s, bh, 1.1f * s, c);
                }
            }
            default -> {}
        }
    }

    public static void render(DrawContext ctx, MinecraftClient mc, Module m, float s) {
        // уведомлений о включении функций нет: они мешали
        IslandInfo.tick();
        musicX0 = musicX1 = 0;
        long now = System.currentTimeMillis();
        long nanos = System.nanoTime();
        float dt = Math.min(0.1f, (nanos - lastFrame) / 1e9f);
        lastFrame = nanos;
        State want = now < noteUntil ? State.NOTIFICATION : State.NORMAL;
        if (want != shown) {
            previous = shown;
            shown = want;
            switchedAt = now;
        }
        Fonts.Atlas f = Fonts.get(Math.round(13 * s));
        List<Part> parts = parts(mc, m);
        float sep = 21 * s, pad = 15 * s;
        float normal = pad * 2;
        for (int i = 0; i < parts.size(); i++) normal += partWidth(f, parts.get(i), s) + (i > 0 ? sep : 0);
        float tw = shown == State.NOTIFICATION ? Math.max(180 * s, Math.min(400 * s, f.width(note) + 58 * s)) : normal;
        float th = shown == State.NOTIFICATION ? 36 * s : 34 * s;
        if (w < 0) {
            w = tw;
            h = th;
        }
        float k = Math.min(1, dt * 14);
        w += (tw - w) * k;
        h += (th - h) * k;
        float sw = mc.getWindow().getFramebufferWidth();
        float x = Hud.pos(m.f("x"), sw, w);
        if (Math.abs(m.f("x") - 50) < 6) x = (sw - w) / 2; // по центру - ровно по центру
        float y = Math.max(4 * s, Hud.pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h));
        Hud.RECTS.put(m, new float[]{x, y, w, h});
        ix = x;
        iy = y;
        iw = w;
        ih = h;
        float r = h / 2;

        Draw.begin(ctx);
        capsule(ctx, x, y, w, h, r, s, m.on("glow"), m.f("alpha") / 100f);
        Draw.end(ctx);

        double gs = mc.getWindow().getScaleFactor();
        ctx.enableScissor((int) (x / gs), (int) (y / gs), (int) Math.ceil((x + w) / gs), (int) Math.ceil((y + h) / gs));
        float p = Math.min(1, (now - switchedAt) / 300f);
        if (p < 1 && previous != shown) {
            float e = ease(p);
            // старое содержимое уходит вверх и гаснет, новое приходит снизу
            content(ctx, mc, previous, x, y - h * 0.6f * e, w, h, s, f, now, parts, 1 - e);
            content(ctx, mc, shown, x, y + h * 0.6f * (1 - e), w, h, s, f, now, parts, e);
        } else content(ctx, mc, shown, x, y, w, h, s, f, now, parts, 1);
        ctx.disableScissor();

        panel(ctx, mc, m, s, x + w / 2, y + h, w);
        musicCard(ctx, mc, m, s, x + w / 2, y + h, w);
        hint(ctx, mc, s, x, y, w, h, dt);
    }

    // ---------- плеер под островом (Music Player в стиле острова) ----------
    private static float cardK, cardX, cardY, cardW, cardH, ctlK, cardBtnSize, cardBtnY;
    private static final float[] CARD_BTN = new float[3];
    private static long cardFrame = System.nanoTime();

    /** Music Player прикреплён под островом (по умолчанию). */
    public static boolean musicAttached() { return Modules.MUSIC.enabled && Modules.MUSIC.on("attach"); }

    /**
     * Капсула плеера под островом: круглая обложка, название и исполнитель, живые волны и полоска прогресса.
     * Появляется, когда что-то играет, и уходит под раскрытую панель (там своя музыка).
     */
    private static void musicCard(DrawContext ctx, MinecraftClient mc, Module island, float s, float centerX, float top, float islandW) {
        long nanos = System.nanoTime();
        float dt = Math.min(0.1f, (nanos - cardFrame) / 1e9f);
        cardFrame = nanos;
        boolean has = !Media.title.isEmpty();
        boolean show = musicAttached() && (has || Hud.editing() || !Modules.MUSIC.on("hide"));
        cardK += ((show ? 1 : 0) - cardK) * Math.min(1, dt * 9);
        cardW = 0;
        float vis = cardK * (1 - plateK);
        if (vis < 0.02f) return;
        Module m = Modules.MUSIC;
        float e = ease(vis);
        float w = Math.max(250 * s, Math.min(330 * s, islandW + 30 * s)), h = 50 * s;
        w *= 0.85f + 0.15f * e;
        float x = centerX - w / 2, y = top + 6 * s - (1 - e) * 10 * s;
        cardX = x;
        cardY = y;
        cardW = w;
        cardH = h;
        float old = Draw.fade;
        Draw.fade = old * e;
        Draw.begin(ctx);
        capsule(ctx, x, y, w, h, h / 2, s, island.on("glow"), m.f("alpha") / 100f);
        float pad = 7 * s, art = h - pad * 2, ax = x + pad, ay = y + pad;
        Identifier cov = has && m.on("cover") ? cover(mc) : null;
        if (cov != null) {
            Draw.image(ctx, cov, ax, ay, art, art, art / 2, (qx, qy) -> new float[]{(qx - ax) / art, (qy - ay) / art},
                    Draw.alpha(WHITE, coverAlpha()));
        } else {
            Draw.circle(ctx, ax + art / 2, ay + art / 2, art / 2, 0xFF1E1E24);
            icon(ctx, 10, ax + art / 2, ay + art / 2, s, WHITE);
        }
        // в чате (T) вместо волн - кнопки управления
        boolean chat = mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen;
        ctlK += ((chat && has ? 1 : 0) - ctlK) * Math.min(1, dt * 12);
        float cbs = 20 * s, ctlW = cbs * 3 + 12 * s, ctlX = x + w - 13 * s - ctlW;
        cardBtnSize = 0;
        if (ctlK > 0.01f) {
            float of = Draw.fade;
            Draw.fade = of * ctlK;
            buttons(ctx, ctlX + (1 - ctlK) * 8 * s, y + h / 2, s, cbs, CARD_BTN);
            Draw.fade = of;
            if (ctlK > 0.5f) {
                cardBtnSize = cbs;
                cardBtnY = y + h / 2 - cbs / 2;
            }
        }
        float waveFade = 1 - ctlK;
        // волны справа: живые, пока играет; на паузе - ровная линия
        int bars = 5;
        float bw = 2.6f * s, gap = 2.4f * s, wavesW = bars * bw + (bars - 1) * gap;
        float wx = x + w - h / 2 - wavesW / 2 - 4 * s, wcy = y + h / 2 - 3 * s;
        long now = System.currentTimeMillis();
        for (int i = 0; i < bars; i++) {
            float t = Media.playing ? (float) (0.5 + 0.5 * Math.sin(now / (110.0 + i * 37) + i * 1.7)) * (float) (0.6 + 0.4 * Math.sin(now / 420.0 + i)) : 0;
            float bh = (3 + 15 * Math.abs(t)) * s;
            Draw.round(ctx, wx + i * (bw + gap), wcy - bh / 2, bw, bh, bw / 2, Draw.alpha(WHITE, (Media.playing ? 0.9f : 0.4f) * waveFade));
        }
        float tx = ax + art + 9 * s, maxW = (wx - 10 * s) * (1 - ctlK) + (ctlX - 8 * s) * ctlK - tx;
        Fonts.Atlas ft = Fonts.get(Math.round(12.5f * s)), fa = Fonts.get(Math.round(10 * s));
        String title = has ? Media.title : "Ничего не играет", artist = has ? Media.artist : "Включите музыку";
        if (artist.isEmpty() && has) artist = Media.appName(Media.source);
        Draw.text(ctx, ft, cutText(ft, title, maxW), tx, y + 9 * s, WHITE);
        Draw.text(ctx, fa, cutText(fa, artist, maxW), tx, y + 9 * s + ft.lineHeight + 1 * s, GREY);
        // прогресс трека тонкой линией снизу
        if (m.on("bar") && has && Media.duration > 0) {
            double pos = Math.max(0, Math.min(Media.duration, Media.now()));
            float px0 = tx, pw0 = (x + w - h / 2) * (1 - ctlK) + (ctlX - 8 * s) * ctlK - px0, py0 = y + h - 10 * s;
            Draw.round(ctx, px0, py0, pw0, 2.2f * s, 1.1f * s, 0x30FFFFFF);
            Draw.round(ctx, px0, py0, Math.max(2 * s, pw0 * (float) (pos / Media.duration)), 2.2f * s, 1.1f * s, WHITE);
        }
        Draw.end(ctx);
        Draw.fade = old;
        // элементы, прикреплённые под островом (Info), опускаются под плеер
        float[] r = Hud.RECTS.get(island);
        if (r != null) {
            float ux = Math.min(r[0], x), ur = Math.max(r[0] + r[2], x + w), bottom = Math.max(r[1] + r[3], y + (h + 6 * s) * e);
            Hud.RECTS.put(island, new float[]{ux, r[1], ur - ux, bottom - r[1]});
        }
    }

    private static float hintK;

    /** В чате при наведении на остров - подсказка справа: что можно сделать мышью. */
    private static void hint(DrawContext ctx, MinecraftClient mc, float s, float x, float y, float w, float h, float dt) {
        boolean chat = mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen;
        float fw = mc.getWindow().getFramebufferWidth(), ww = Math.max(1, mc.getWindow().getWidth());
        float mx = (float) (mc.mouse.getX() * fw / ww), my = (float) (mc.mouse.getY() * mc.getWindow().getFramebufferHeight() / Math.max(1, mc.getWindow().getHeight()));
        boolean hover = chat && mx >= x && mx <= x + w && my >= y && my <= y + h;
        hintK += ((hover ? 1 : 0) - hintK) * Math.min(1, dt * 12);
        if (hintK < 0.02f) return;
        String t = expanded ? "ПКМ - закрыть панель" : "ЛКМ - перетащить  ·  ПКМ - панель";
        Fonts.Atlas f = Fonts.get(Math.round(10 * s));
        float tw = f.width(t) + 16 * s, th = 20 * s;
        float hx = x + w + 6 * s, hy = y + (h - th) / 2;
        if (hx + tw > fw - 4 * s) hx = x - 6 * s - tw;
        float old = Draw.fade;
        Draw.fade = old * hintK;
        Draw.begin(ctx);
        capsule(ctx, hx - (1 - hintK) * 6 * s, hy, tw, th, th / 2, s, false, 1f);
        Draw.text(ctx, f, t, hx - (1 - hintK) * 6 * s + 8 * s, hy + (th - f.lineHeight) / 2, 0xFFDADAE0);
        Draw.end(ctx);
        Draw.fade = old;
    }

    private static String cutText(Fonts.Atlas f, String t, float max) {
        if (max <= 0) return "";
        if (f.width(t) <= max) return t;
        while (t.length() > 1 && f.width(t + "...") > max) t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    /** Чёрная капсула с тонкой светлой обводкой и (по желанию) мягкой нейтральной тенью. */
    static void capsule(DrawContext ctx, float x, float y, float w, float h, float r, float s, boolean glow, float alpha) {
        float a = Math.max(0.35f, Math.min(1f, alpha));
        if (Modules.WATERMARK.i("look") == 1) { // жидкое стекло: мир виден сквозь остров, тёмная дымка держит текст читаемым
            if (glow) for (int i = 3; i >= 1; i--)
                Draw.round(ctx, x - i * 2 * s, y - i * 2 * s + s, w + i * 4 * s, h + i * 4 * s, r + i * 2 * s, Draw.alpha(0xFF000000, 0.05f * a));
            if (LiquidGlass.available() && LiquidGlass.panel(ctx, x, y, w, h, r, s, Draw.alpha(0xFF07080C, 0.18f + 0.32f * a), 1f)) return;
            Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF15171D, 0.55f * a));
            Draw.gradient(ctx, x, y, w, h * 0.6f, r, Draw.alpha(WHITE, 0.10f * a), Draw.alpha(WHITE, 0f));
            Draw.outline(ctx, x, y, w, h, r, 1 * s, Draw.alpha(WHITE, 0.45f * a), Draw.alpha(WHITE, 0.12f * a));
            return;
        }
        if (glow) for (int i = 4; i >= 1; i--)
            Draw.round(ctx, x - i * 2 * s, y - i * 2 * s + s, w + i * 4 * s, h + i * 4 * s, r + i * 2 * s, Draw.alpha(0xFF000000, 0.09f * a));
        Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF050506, a));
        Draw.outline(ctx, x, y, w, h, r, 1 * s, Draw.alpha(WHITE, 0.13f * a), Draw.alpha(WHITE, 0.04f * a));
    }

    private static void content(DrawContext ctx, MinecraftClient mc, State st, float x, float y, float w, float h, float s,
                                Fonts.Atlas f, long now, List<Part> parts, float alpha) {
        if (alpha <= 0.01f) return;
        float old = Draw.fade;
        Draw.fade = old * alpha;
        Draw.begin(ctx);
        float ty = y + (h - f.lineHeight) / 2f, cy = y + h / 2;
        if (st == State.NOTIFICATION) {
            int c = notePositive ? WHITE : 0xFFFF5A64;
            Draw.circle(ctx, x + 18 * s, cy, 6 * s, Draw.alpha(c, 0.18f));
            Draw.circle(ctx, x + 18 * s, cy, 3.2f * s, c);
            marquee(ctx, mc, f, note, x + 32 * s, ty, w - 46 * s, WHITE, now - noteStart);
        } else {
            float cx = x + 15 * s;
            int soft = 0xFFD6D6DC;
            for (int i = 0; i < parts.size(); i++) {
                Part p = parts.get(i);
                if (i > 0) {
                    Draw.round(ctx, cx + 10.5f * s - 0.5f * s, cy - 7 * s, 1 * s, 14 * s, 0.5f * s, Draw.alpha(WHITE, 0.13f));
                    cx += 21 * s;
                }
                if (p.icon == 1) {
                    Hud.logo(ctx, cx + 10 * s, cy, 7.5f * s, s, WHITE);
                    cx += 20 * s;
                    continue;
                }
                float start = cx;
                if (p.icon != 0) {
                    icon(ctx, p.icon, cx + 7 * s, cy, s, p.color != 0 ? p.color : soft);
                    cx += 20 * s;
                }
                Draw.text(ctx, f, p.value, cx, ty, p.color != 0 ? p.color : WHITE);
                cx += f.width(p.value);
                if (!p.suffix.isEmpty()) {
                    cx += (p.icon >= 8 ? 5 : 1.5f) * s;
                    Draw.text(ctx, f, p.suffix, cx, ty, p.color != 0 ? Draw.lerpColor(p.color, WHITE, 0.35f) : GREY);
                    cx += f.width(p.suffix);
                }
                if (p.icon == 10 && alpha > 0.99f) {
                    musicX0 = start;
                    musicX1 = cx;
                }
            }
        }
        Draw.end(ctx);
        Draw.fade = old;
    }

    // ---------------------------------------------------------------- "Сейчас играет"

    private static float plateK, plateH = -1, listK;
    private static boolean listOpen;
    private static long trackSince, plateFrame = System.nanoTime();
    private static String lastTrack = "";
    private static float px, py, pw, ph;
    private static final float[] BTN_X = new float[3];
    private static float btnY, btnSize, chipX, chipY, chipW, chipH, listX, listY, listW, rowH;
    private static List<String> listIds = List.of();

    private static Identifier coverId;
    private static int coverVer = -1;
    private record Loaded(int ver, NativeImage image) { }
    private static final java.util.concurrent.atomic.AtomicReference<Loaded> pending = new java.util.concurrent.atomic.AtomicReference<>();
    private static long coverAt;
    private static NativeImageBackedTexture coverTex;
    private static final Identifier COVER = Identifier.of("overvisuals", "dynamic/cover");
    private static final int COVER_SIZE = 160;

    /** Прозрачность обложки: плавно проявляется после загрузки. */
    static float coverAlpha() { return Math.min(1f, (System.currentTimeMillis() - coverAt) / 160f); }

    /**
     * Обложка трека из файла Media.cover, обрезанная до квадрата. Файл читается в фоне (без подвисаний),
     * на экран попадает только картинка текущего трека.
     */
    private static Identifier cover(MinecraftClient mc) {
        int ver = Media.coverVer;
        if (ver != coverVer) {
            coverVer = ver;
            coverId = null;
            String path = Media.cover;
            if (!path.isEmpty()) {
                Thread t = new Thread(() -> decode(path, ver), "Over Visuals cover load");
                t.setDaemon(true);
                t.start();
            }
        }
        Loaded got = pending.getAndSet(null);
        if (got != null) {
            NativeImage ni = got.image();
            if (got.ver() != coverVer) ni.close();
            else {
                try {
                    if (coverTex == null) {
                        coverTex = dev.overvisuals.Compat.texture(ni);
                        mc.getTextureManager().registerTexture(COVER, coverTex);
                    } else {
                        coverTex.setImage(ni);
                        coverTex.upload();
                    }
                    coverId = COVER;
                    coverAt = System.currentTimeMillis();
                } catch (Throwable e) {
                    coverId = null;
                }
            }
        }
        return coverId;
    }

    private static void decode(String path, int ver) {
        try {
            java.awt.image.BufferedImage img = null;
            for (int i = 0; i < 4 && img == null; i++) { // файл может ещё дописываться
                try {
                    img = javax.imageio.ImageIO.read(new java.io.File(path));
                } catch (Exception ignored) { }
                if (img == null) Thread.sleep(60);
            }
            if (img == null || ver != Media.coverVer) return;
            int side = Math.min(img.getWidth(), img.getHeight()), ox = (img.getWidth() - side) / 2, oy = (img.getHeight() - side) / 2;
            // всегда один размер - текстура не пересоздаётся
            java.awt.image.BufferedImage sq = new java.awt.image.BufferedImage(COVER_SIZE, COVER_SIZE, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = sq.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(img, 0, 0, COVER_SIZE, COVER_SIZE, ox, oy, ox + side, oy + side, null);
            g.dispose();
            NativeImage ni = new NativeImage(COVER_SIZE, COVER_SIZE, false);
            for (int yy = 0; yy < COVER_SIZE; yy++)
                for (int xx = 0; xx < COVER_SIZE; xx++)
                    ni.setColorArgb(xx, yy, sq.getRGB(xx, yy) | 0xFF000000);
            Loaded old = pending.getAndSet(new Loaded(ver, ni));
            if (old != null) old.image().close();
        } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- расширенная панель

    private static float ix, iy, iw, ih, musicX0, musicX1;
    private static boolean expanded, keyWas;

    /** Клавиша панели (по умолчанию H): открыть/закрыть, когда не открыт экран. */
    public static void key(MinecraftClient mc) {
        boolean down = Modules.WATERMARK.enabled && mc.currentScreen == null && Modules.WATERMARK.get("panel").down();
        if (down && !keyWas) expanded = !expanded;
        keyWas = down;
    }

    public static void toggle() { expanded = !expanded; }

    private static void header(DrawContext ctx, Fonts.Atlas ft, String text, float x, float y) {
        Draw.text(ctx, ft, text, x, y, 0xFF6E6E78);
    }

    /**
     * Панель под островом: музыка (обложка, название, кнопки, источник), таймеры, боссбары и сведения о сервере.
     * Боссбары игра сама больше не рисует - они здесь.
     */
    public static void panel(DrawContext ctx, MinecraftClient mc, Module m, float s, float centerX, float top, float islandW) {
        Media.poll();
        String saved = m.get("source").text;
        if (!saved.isEmpty() && Media.selected.isEmpty() && !Media.sessions.isEmpty()) Media.select(saved);
        long nanos = System.nanoTime();
        float dt = Math.min(0.1f, (nanos - plateFrame) / 1e9f);
        plateFrame = nanos;
        plateK += ((expanded ? 1 : 0) - plateK) * Math.min(1, dt * 11);
        if (!expanded) listOpen = false;
        listK += ((listOpen ? 1 : 0) - listK) * Math.min(1, dt * 14);
        if (!Media.title.equals(lastTrack)) {
            lastTrack = Media.title;
            trackSince = System.currentTimeMillis();
        }
        btnSize = 0;
        chipW = 0;
        if (plateK < 0.02f) {
            pw = 0;
            listIds = List.of();
            return;
        }
        long now = System.currentTimeMillis();
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), fs = Fonts.get(Math.round(11 * s)), ft = Fonts.get(Math.round(10 * s));
        List<IslandInfo.Timer> timers = new ArrayList<>(IslandInfo.timers());
        List<IslandInfo.Bar> bars = m.on("bossbars") ? IslandInfo.bars() : List.of();
        // сведения: пары "подпись - значение"
        List<String[]> info = new ArrayList<>();
        info.add(new String[]{"Режим", IslandInfo.mode(mc)});
        boolean sp = mc.isInSingleplayer() || mc.getCurrentServerEntry() == null;
        info.add(new String[]{"Сервер", sp ? "Одиночная игра" : mc.getCurrentServerEntry().address});
        info.add(new String[]{"TPS", String.format(java.util.Locale.ROOT, "%.1f", Tps.get())});
        var entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        info.add(new String[]{"Пинг", (entry == null || sp ? 0 : entry.getLatency()) + " мс"});
        info.add(new String[]{"Онлайн", mc.getNetworkHandler() == null ? "1" : String.valueOf(mc.getNetworkHandler().getPlayerList().size())});
        info.add(new String[]{"XYZ", (int) Math.floor(mc.player.getX()) + " " + (int) Math.floor(mc.player.getY()) + " " + (int) Math.floor(mc.player.getZ())});

        float pad = 12 * s, head = 18 * s, gap = 8 * s;
        float musicH = head + 48 * s, timerRow = 24 * s, barRow = 26 * s, infoRow = 17 * s;
        float targetH = pad + musicH
                + (timers.isEmpty() ? 0 : gap + head + timers.size() * timerRow)
                + (bars.isEmpty() ? 0 : gap + head + bars.size() * barRow)
                + gap + head + ((info.size() + 1) / 2) * infoRow + pad - 4 * s;
        if (plateH < 0) plateH = targetH;
        plateH += (targetH - plateH) * Math.min(1, dt * 12);
        float w = Math.max(300 * s, Math.min(360 * s, islandW + 40 * s));
        float h = plateH;
        float x = centerX - w / 2, y = top + 8 * s - (1 - plateK) * 12 * s;
        float sw = mc.getWindow().getFramebufferWidth();
        x = Math.max(4 * s, Math.min(sw - w - 4 * s, x));
        px = x;
        py = y;
        pw = w;
        ph = h;

        float old = Draw.fade;
        Draw.fade = old * plateK;
        Draw.begin(ctx);
        capsule(ctx, x, y, w, h, 22 * s, s, m.on("glow"), m.f("alpha") / 100f);
        Draw.end(ctx);
        double gs = mc.getWindow().getScaleFactor();
        ctx.enableScissor((int) (x / gs), (int) (y / gs), (int) Math.ceil((x + w) / gs), (int) Math.ceil((y + h) / gs));
        Draw.begin(ctx);
        float cy = y + pad, l = x + pad, r = x + w - pad;

        // ---- музыка
        header(ctx, ft, "МУЗЫКА", l, cy);
        String app = Media.appName(Media.source);
        String label = app.isEmpty() ? "Источник" : app;
        chipH = 16 * s;
        chipW = ft.width(label) + 26 * s;
        chipX = r - chipW;
        chipY = cy - 3 * s;
        Draw.round(ctx, chipX, chipY, chipW, chipH, chipH / 2, Draw.alpha(WHITE, listOpen ? 0.16f : 0.08f));
        Draw.circle(ctx, chipX + 8 * s, chipY + chipH / 2, 2.4f * s, Media.playing ? WHITE : GREY);
        Draw.text(ctx, ft, label, chipX + 14 * s, chipY + (chipH - ft.lineHeight) / 2f, WHITE);
        cy += head;
        float art = 44 * s;
        Identifier cov = cover(mc);
        final float fx = l, fy = cy;
        Draw.gradient(ctx, l, cy, art, art, 10 * s, 0xFF2C2C30, 0xFF121214);
        if (cov != null && !Media.title.isEmpty())
            Draw.image(ctx, cov, l, cy, art, art, 10 * s, (qx, qy) -> new float[]{(qx - fx) / art, (qy - fy) / art}, Draw.alpha(WHITE, coverAlpha()));
        else note(ctx, l + art / 2, cy + art / 2, s);
        float tx = l + art + 10 * s, ctrlW = 3 * 22 * s + 2 * 6 * s, textW = r - tx - ctrlW - 8 * s;
        if (Media.title.isEmpty()) {
            Draw.text(ctx, f, "Ничего не играет", tx, cy + 6 * s, 0xFFB8B8BE);
            Draw.text(ctx, fs, "Включите музыку в плеере", tx, cy + 24 * s, GREY);
        } else {
            marquee(ctx, mc, f, Media.title, tx, cy + 2 * s, textW, WHITE, now - trackSince);
            String sub = Media.artist.isBlank() ? (Media.playing ? "Играет" : "Пауза") : Media.artist;
            marquee(ctx, mc, fs, sub, tx, cy + 19 * s, textW, GREY, now - trackSince + 600);
            double pos = Media.now(), dur = Media.duration;
            float barY = cy + 39 * s, bw = r - tx;
            Draw.round(ctx, tx, barY, bw, 3 * s, 1.5f * s, Draw.alpha(WHITE, 0.13f));
            if (dur > 0) {
                float fr = (float) Math.max(0, Math.min(1, pos / dur));
                Draw.round(ctx, tx, barY, Math.max(3 * s, bw * fr), 3 * s, 1.5f * s, WHITE);
                String tt = time(pos) + " / " + time(dur);
                Draw.text(ctx, ft, tt, r - ft.width(tt), barY - ft.lineHeight - 3 * s, GREY);
            } else {
                float t = (now % 2400) / 2400f, gx = tx + (bw - 40 * s) * t;
                Draw.round(ctx, gx, barY, 40 * s, 3 * s, 1.5f * s, Draw.alpha(WHITE, Media.playing ? 0.7f : 0.25f));
            }
        }
        controls(ctx, r - ctrlW, cy + 13 * s, s, 22 * s);
        cy += 48 * s;

        // ---- таймеры
        if (!timers.isEmpty()) {
            cy += gap;
            header(ctx, ft, "ТАЙМЕРЫ", l, cy);
            cy += head;
            for (IslandInfo.Timer t : timers) {
                Draw.circle(ctx, l + 4 * s, cy + 6 * s, 3.2f * s, t.color);
                Draw.text(ctx, fs, t.label, l + 13 * s, cy + 6 * s - fs.lineHeight / 2f, WHITE);
                String left = t.event ? "" : IslandInfo.fmt(t.left());
                Draw.text(ctx, fs, left, r - fs.width(left), cy + 6 * s - fs.lineHeight / 2f, Draw.lerpColor(t.color, WHITE, 0.3f));
                Draw.round(ctx, l, cy + 15 * s, r - l, 3 * s, 1.5f * s, Draw.alpha(WHITE, 0.10f));
                Draw.round(ctx, l, cy + 15 * s, Math.max(3 * s, (r - l) * (t.event ? 1 : t.progress())), 3 * s, 1.5f * s, t.color);
                cy += timerRow;
            }
        }

        // ---- боссбары
        if (!bars.isEmpty()) {
            cy += gap;
            header(ctx, ft, "БОССБАРЫ", l, cy);
            cy += head;
            for (IslandInfo.Bar b : bars) {
                String pc = Math.round(b.percent() * 100) + "%";
                marquee(ctx, mc, fs, b.name().isBlank() ? "Без названия" : b.name(), l, cy + 1 * s, r - l - fs.width(pc) - 10 * s, WHITE, now);
                Draw.text(ctx, fs, pc, r - fs.width(pc), cy + 1 * s, GREY);
                Draw.round(ctx, l, cy + 16 * s, r - l, 4 * s, 2 * s, Draw.alpha(WHITE, 0.10f));
                Draw.round(ctx, l, cy + 16 * s, Math.max(4 * s, (r - l) * Math.max(0, Math.min(1, b.percent()))), 4 * s, 2 * s, b.color());
                cy += barRow;
            }
        }

        // ---- информация
        cy += gap;
        header(ctx, ft, "ИНФОРМАЦИЯ", l, cy);
        cy += head;
        float colW = (r - l - 12 * s) / 2;
        for (int i = 0; i < info.size(); i++) {
            float cx0 = l + (i % 2) * (colW + 12 * s), ry = cy + (i / 2) * infoRow;
            String[] kv = info.get(i);
            Draw.text(ctx, fs, kv[0], cx0, ry, GREY);
            String v = kv[1];
            float max = colW - fs.width(kv[0]) - 8 * s;
            while (v.length() > 3 && fs.width(v) > max) v = v.substring(0, v.length() - 4) + "...";
            int vc = kv[0].equals("Режим") && IslandInfo.get("pvp") != null ? IslandInfo.PVP : WHITE;
            if (kv[0].equals("TPS")) {
                double t = Tps.get();
                vc = t >= 18 ? 0xFF5BE37D : t >= 13 ? 0xFFFFC93A : 0xFFFF5A5A;
            }
            Draw.text(ctx, fs, v, cx0 + colW - fs.width(v), ry, vc);
        }
        Draw.end(ctx);
        ctx.disableScissor();
        Draw.fade = old;

        // элементы, прикреплённые под островом (Info), уходят под раскрытую панель
        float ux = Math.min(ix, x), ur = Math.max(ix + iw, x + w);
        Hud.RECTS.put(m, new float[]{ux, iy, ur - ux, y + h * plateK - iy});

        // список источников музыки
        if (listK > 0.02f) sourceList(ctx, s, ft, chipX + chipW - 210 * s, chipY + chipH + 4 * s);
        else listIds = List.of();
    }

    private static void sourceList(DrawContext ctx, float s, Fonts.Atlas ft, float x, float y) {
        List<String> ids = new ArrayList<>();
        ids.add("");
        for (String id : Media.sessions) if (!ids.contains(id)) ids.add(id);
        listIds = ids;
        rowH = 26 * s;
        listX = x;
        listY = y;
        listW = 210 * s;
        float h = ids.size() * rowH + 8 * s, oy = -(1 - listK) * 6 * s;
        float old = Draw.fade;
        Draw.fade = old * listK * plateK;
        Draw.begin(ctx);
        capsule(ctx, x, y + oy, listW, h, 13 * s, s, true, 1f);
        float ry = y + 4 * s + oy;
        String sel = Media.selected;
        for (String id : ids) {
            boolean on = id.equals(sel);
            if (on) Draw.round(ctx, x + 4 * s, ry, listW - 8 * s, rowH, 9 * s, Draw.alpha(WHITE, 0.10f));
            String name = id.isEmpty() ? "Автоматически" : Media.appName(id);
            Draw.text(ctx, ft, name, x + 14 * s, ry + (rowH - ft.lineHeight) / 2f, on ? WHITE : 0xFFB8B8BE);
            if (!id.isEmpty() && id.equals(Media.source))
                Draw.circle(ctx, x + listW - 18 * s, ry + rowH / 2, 2.8f * s, Media.playing ? WHITE : GREY);
            ry += rowH;
        }
        Draw.end(ctx);
        Draw.fade = old;
    }

    private static String time(double sec) {
        int t = (int) Math.max(0, sec);
        return t / 60 + ":" + String.format("%02d", t % 60);
    }

    /** Нота на пустой обложке. */
    private static void note(DrawContext ctx, float cx, float cy, float s) {
        int c = Draw.alpha(WHITE, 0.6f);
        Draw.circle(ctx, cx - 5 * s, cy + 7 * s, 4.2f * s, c);
        Draw.circle(ctx, cx + 7 * s, cy + 5 * s, 4.2f * s, c);
        Draw.round(ctx, cx - 2.2f * s, cy - 9 * s, 2 * s, 16 * s, 1 * s, c);
        Draw.round(ctx, cx + 9.8f * s, cy - 11 * s, 2 * s, 16 * s, 1 * s, c);
        Draw.poly(ctx, new float[]{cx - 2.2f * s, cx + 11.8f * s, cx + 11.8f * s, cx - 2.2f * s},
                new float[]{cy - 9 * s, cy - 13 * s, cy - 9 * s, cy - 5 * s}, c);
    }

    private static void equalizer(DrawContext ctx, float x, float cy, float gap, float bw, int color, long now, float s) {
        for (int i = 0; i < 5; i++) {
            float wave = Media.playing ? (float) Math.sin(now / 145.0 + i * 1.2) : -0.6f;
            float bh = (4 + (wave + 1) * 4.5f) * s;
            Draw.round(ctx, x + i * gap, cy - bh / 2, bw, bh, bw / 2, Draw.alpha(color, Media.playing ? 0.95f : 0.5f));
        }
    }

    private static void controls(DrawContext ctx, float x, float cy, float s, float size) {
        btnSize = size;
        btnY = cy - btnSize / 2;
        buttons(ctx, x, cy, s, size, BTN_X);
    }

    /** Кнопки «назад / пауза / вперёд» (координаты левых краёв - в xs). */
    private static void buttons(DrawContext ctx, float x, float cy, float s, float btnSize, float[] xs) {
        float btnY = cy - btnSize / 2;
        for (int i = 0; i < 3; i++) {
            float bx = x + i * (btnSize + 6 * s);
            xs[i] = bx;
            Draw.round(ctx, bx, btnY, btnSize, btnSize, btnSize / 2, i == 1 ? 0xFFF2F2F5 : 0x1FFFFFFF);
            float c = bx + btnSize / 2, m = cy, a = 4.4f * s;
            int col = i == 1 ? 0xFF0B0B0C : WHITE;
            if (i == 1) {
                if (Media.playing) {
                    Draw.round(ctx, c - a * 0.8f, m - a, a * 0.55f, a * 2, 1 * s, col);
                    Draw.round(ctx, c + a * 0.25f, m - a, a * 0.55f, a * 2, 1 * s, col);
                } else Draw.poly(ctx, new float[]{c - a * 0.5f, c + a, c - a * 0.5f}, new float[]{m - a, m, m + a}, col);
            } else {
                float dir = i == 0 ? -1 : 1;
                Draw.poly(ctx, new float[]{c - dir * a * 0.7f, c + dir * a * 0.5f, c - dir * a * 0.7f}, new float[]{m - a * 0.8f, m, m + a * 0.8f}, col);
                Draw.round(ctx, c + dir * a * 0.5f - (dir > 0 ? 0 : 1.6f * s), m - a * 0.8f, 1.6f * s, a * 1.6f, 0.8f * s, col);
            }
        }
    }

    /** Для скриншотов: открыть список источников. */
    public static void debugList() { listOpen = true; }

    /** Клик в чате: ПКМ по острову - открыть/закрыть панель; ЛКМ - кнопки музыки, источник, пауза по музыке в острове. */
    public static boolean click(double mx, double my, int button) {
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double x = mx * gs, y = my * gs;
        boolean onIsland = iw > 0 && x >= ix && x <= ix + iw && y >= iy && y <= iy + ih;
        boolean onPanel = pw > 0 && plateK > 0.5f && x >= px && x <= px + pw && y >= py && y <= py + ph;
        if (button == 1) {
            if (onIsland || onPanel) {
                expanded = !expanded;
                return true;
            }
            return false;
        }
        if (button != 0) return false;
        if (listOpen && !listIds.isEmpty()) {
            float lh = listIds.size() * rowH + 8 * (rowH / 26f);
            if (x >= listX && x <= listX + listW && y >= listY && y <= listY + lh) {
                int i = (int) Math.floor((y - listY - 4 * (rowH / 26f)) / rowH);
                if (i >= 0 && i < listIds.size()) {
                    String id = listIds.get(i);
                    Media.select(id);
                    Modules.WATERMARK.get("source").text = id;
                    Config.save();
                    listOpen = false;
                }
                return true;
            }
        }
        if (onPanel && chipW > 0 && x >= chipX && x <= chipX + chipW && y >= chipY && y <= chipY + chipH) {
            listOpen = !listOpen;
            return true;
        }
        if (onPanel && btnSize > 0) {
            String[] cmd = {"prev", "toggle", "next"};
            for (int i = 0; i < 3; i++)
                if (x >= BTN_X[i] && x <= BTN_X[i] + btnSize && y >= btnY && y <= btnY + btnSize) {
                    Media.control(cmd[i]);
                    return true;
                }
        }
        if (onIsland && musicX1 > musicX0 && x >= musicX0 - 4 && x <= musicX1 + 4) {
            Media.control("toggle");
            return true;
        }
        if (cardW > 0 && cardK > 0.5f && plateK < 0.5f && x >= cardX && x <= cardX + cardW && y >= cardY && y <= cardY + cardH) {
            String[] cmd = {"prev", "toggle", "next"};
            if (cardBtnSize > 0) for (int i = 0; i < 3; i++)
                if (x >= CARD_BTN[i] && x <= CARD_BTN[i] + cardBtnSize && y >= cardBtnY && y <= cardBtnY + cardBtnSize) {
                    Media.control(cmd[i]);
                    return true;
                }
            Media.control("toggle");
            return true;
        }
        listOpen = false;
        // по самому острову ЛКМ не занимаем: его тянут мышью (HudDrag)
        return onPanel && !onIsland;
    }

    /** Прямоугольник самого острова (без раскрытой панели) - для перетаскивания. */
    public static float[] rect() { return iw > 0 ? new float[]{ix, iy, iw, ih} : null; }

    private static void marquee(DrawContext ctx, MinecraftClient mc, Fonts.Atlas f, String text, float x, float y, float avail, int color,
                                long elapsed) {
        float tw = f.width(text);
        if (tw <= avail) {
            Draw.text(ctx, f, text, x, y, color);
            return;
        }
        double gs = mc.getWindow().getScaleFactor();
        float s = f.lineHeight / 14f;
        Draw.end(ctx);
        ctx.enableScissor((int) (x / gs), (int) ((y - 3 * s) / gs), (int) Math.ceil((x + avail) / gs), (int) Math.ceil((y + f.lineHeight + 3 * s) / gs));
        Draw.begin(ctx);
        float gap = 46 * s, cycle = tw + gap;
        // пауза в начале, затем плавная прокрутка
        float off = Math.max(0, elapsed - 1200) * 0.05f * s;
        off %= cycle;
        Draw.text(ctx, f, text, x - off, y, color);
        Draw.text(ctx, f, text, x - off + cycle, y, color);
        Draw.end(ctx);
        ctx.disableScissor();
        Draw.begin(ctx);
    }

    /** Примерный TPS сервера: насколько быстро идёт время мира относительно настоящего. */
    public static final class Tps {
        private static long lastWorld = -1, lastNanos;
        private static double tps = 20;

        public static void tick(MinecraftClient mc) {
            if (mc.world == null) return;
            long t = mc.world.getTime(), n = System.nanoTime();
            if (lastWorld >= 0 && n - lastNanos > 2_000_000_000L) {
                double sec = (n - lastNanos) / 1e9;
                tps = Math.max(0, Math.min(20, (t - lastWorld) / sec));
                lastWorld = t;
                lastNanos = n;
            } else if (lastWorld < 0) {
                lastWorld = t;
                lastNanos = n;
            }
        }

        public static double get() { return tps; }
    }
}
