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
 * Водяной знак "Остров": чёрная капсула сверху по центру, плавно меняет размер.
 * Показывает то, что включено в настройках (надпись, ник, FPS, пинг, время, сервер);
 * при включении/выключении модуля - уведомление. Под островом - отдельная плашка "Сейчас играет".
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
    static void watch() { watchModules(); }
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
    private record Part(int icon, String value, String suffix) {}

    private static List<Part> parts(MinecraftClient mc, Module m) {
        // порядок как у динамического острова: ник | пинг | логотип | fps | время | сервер
        List<Part> list = new ArrayList<>();
        if (m.on("nick")) list.add(new Part(3, mc.player.getName().getString(), ""));
        if (m.on("ping")) {
            var entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            list.add(new Part(4, String.valueOf(entry == null ? 0 : entry.getLatency()), "ms"));
        }
        list.add(new Part(1, "", ""));
        if (m.on("fps")) list.add(new Part(5, String.valueOf(mc.getCurrentFps()), "fps"));
        if (m.on("time"))
            list.add(new Part(6, java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), ""));
        if (m.on("server"))
            list.add(new Part(7, mc.isInSingleplayer() || mc.getCurrentServerEntry() == null ? "Одиночная игра"
                    : mc.getCurrentServerEntry().address, ""));
        return list;
    }

    private static float partWidth(Fonts.Atlas f, Part p, float s) {
        if (p.icon == 1) return 20 * s;
        float pw = f.width(p.value) + (p.suffix.isEmpty() ? 0 : 1.5f * s + f.width(p.suffix));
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
            default -> {}
        }
    }

    public static void render(DrawContext ctx, MinecraftClient mc, Module m, float s) {
        watchModules();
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

        plate(ctx, mc, m, s, x + w / 2, y + h, w);
    }

    /** Чёрная капсула с тонкой светлой обводкой и (по желанию) мягкой нейтральной тенью. */
    static void capsule(DrawContext ctx, float x, float y, float w, float h, float r, float s, boolean glow, float alpha) {
        float a = Math.max(0.35f, Math.min(1f, alpha));
        if (glow) for (int i = 4; i >= 1; i--)
            Draw.round(ctx, x - i * 2 * s, y - i * 2 * s + s, w + i * 4 * s, h + i * 4 * s, r + i * 2 * s, Draw.alpha(0xFF000000, 0.09f * a));
        Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF050506, 0.97f * a));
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
                if (p.icon != 0) {
                    icon(ctx, p.icon, cx + 7 * s, cy, s, soft);
                    cx += 20 * s;
                }
                Draw.text(ctx, f, p.value, cx, ty, WHITE);
                cx += f.width(p.value);
                if (!p.suffix.isEmpty()) {
                    cx += 1.5f * s;
                    Draw.text(ctx, f, p.suffix, cx, ty, GREY);
                    cx += f.width(p.suffix);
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

    /**
     * Плашка под водяным знаком: обложка, название, исполнитель, приложение и полоса времени.
     * При открытом чате - кнопки управления и выбор источника.
     */
    public static void plate(DrawContext ctx, MinecraftClient mc, Module m, float s, float centerX, float top, float islandW) {
        Media.poll();
        String saved = m.get("source").text;
        if (!saved.isEmpty() && Media.selected.isEmpty() && !Media.sessions.isEmpty()) Media.select(saved);
        boolean chat = mc.currentScreen instanceof ChatScreen;
        boolean has = m.on("music") && !Media.title.isEmpty();
        long nanos = System.nanoTime();
        float dt = Math.min(0.1f, (nanos - plateFrame) / 1e9f);
        plateFrame = nanos;
        plateK += ((has ? 1 : 0) - plateK) * Math.min(1, dt * 9);
        if (!has || !chat) listOpen = false;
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
        float targetH = chat ? 100 * s : 56 * s;
        if (plateH < 0) plateH = targetH;
        plateH += (targetH - plateH) * Math.min(1, dt * 12);
        float w = Math.max(250 * s, Math.min(330 * s, Math.max(islandW * 0.8f, Math.max(f.width(Media.title), fs.width(Media.artist)) + 120 * s)));
        float h = plateH;
        float x = centerX - w / 2, y = top + 7 * s - (1 - plateK) * 10 * s;
        float sw = mc.getWindow().getFramebufferWidth();
        x = Math.max(4 * s, Math.min(sw - w - 4 * s, x));
        px = x;
        py = y;
        pw = w;
        ph = h;

        float old = Draw.fade;
        Draw.fade = old * plateK;
        Draw.begin(ctx);
        capsule(ctx, x, y, w, h, Math.min(h / 2, 28 * s), s, m.on("glow"), m.f("alpha") / 100f);

        // обложка
        float art = 40 * s, ax = x + 8 * s, ay = y + 8 * s;
        Identifier cov = cover(mc);
        if (cov != null) {
            final float fx = ax, fy = ay;
            Draw.gradient(ctx, ax, ay, art, art, 10 * s, 0xFF2C2C30, 0xFF121214);
            Draw.image(ctx, cov, ax, ay, art, art, 10 * s, (qx, qy) -> new float[]{(qx - fx) / art, (qy - fy) / art}, Draw.alpha(WHITE, coverAlpha()));
        } else {
            Draw.gradient(ctx, ax, ay, art, art, 10 * s, 0xFF2C2C30, 0xFF121214);
            note(ctx, ax + art / 2, ay + art / 2, s);
        }
        Draw.outline(ctx, ax, ay, art, art, 10 * s, 1 * s, Draw.alpha(WHITE, 0.12f), Draw.alpha(WHITE, 0.03f));

        float tx = ax + art + 12 * s, right = x + w - 12 * s;
        String app = Media.appName(Media.source);
        // название и исполнитель
        float textW = right - tx - (chat ? 2 * s : 32 * s);
        marquee(ctx, mc, f, Media.title, tx, y + 10 * s, textW, WHITE, now - trackSince);
        String sub = Media.artist.isBlank() ? (Media.playing ? "Играет" : "Пауза") : Media.artist;
        marquee(ctx, mc, fs, sub, tx, y + 28 * s, textW, GREY, now - trackSince + 600);
        if (!chat) equalizer(ctx, right - 19 * s, y + 28 * s, 4 * s, 2.4f * s, WHITE, now, s);
        else {

        // полоса времени
        float barY = y + 50 * s;
        double pos = Media.now(), dur = Media.duration;
        String left = dur > 0 ? time(pos) : (Media.playing ? "играет" : "пауза"), rightT = dur > 0 ? time(dur) : app;
        float lw = ft.width(left), rw = ft.width(rightT);
        float bx = tx + lw + 8 * s, bw = Math.max(20 * s, right - rw - 8 * s - bx);
        Draw.text(ctx, ft, left, tx, barY - ft.lineHeight / 2f, GREY);
        Draw.text(ctx, ft, rightT, right - rw, barY - ft.lineHeight / 2f, GREY);
        Draw.round(ctx, bx, barY - 1.5f * s, bw, 3 * s, 1.5f * s, Draw.alpha(WHITE, 0.13f));
        if (dur > 0) {
            float fr = (float) Math.max(0, Math.min(1, pos / dur));
            Draw.round(ctx, bx, barY - 1.5f * s, Math.max(3 * s, bw * fr), 3 * s, 1.5f * s, WHITE);
            Draw.circle(ctx, bx + bw * fr, barY, 4 * s, WHITE);
        } else {
            // без таймлайна - бегущий блик
            float t = (now % 2400) / 2400f, gx = bx + (bw - 40 * s) * t;
            Draw.round(ctx, gx, barY - 1.5f * s, 40 * s, 3 * s, 1.5f * s, Draw.alpha(WHITE, Media.playing ? 0.7f : 0.25f));
        }
        }

        // чат: источник слева, кнопки справа
        if (chat && h > 82 * s) {
            float ca = Math.min(1, (h - 82 * s) / (18 * s));
            float rowY = y + 66 * s;
            float oldA = Draw.fade;
            Draw.fade = oldA * ca;
            String label = app.isEmpty() ? "Источник" : app;
            chipH = 24 * s;
            chipW = ft.width(label) + 36 * s;
            chipX = x + 10 * s;
            chipY = rowY;
            Draw.round(ctx, chipX, chipY, chipW, chipH, chipH / 2, Draw.alpha(WHITE, listOpen ? 0.16f : 0.08f));
            Draw.circle(ctx, chipX + 12 * s, chipY + chipH / 2, 3 * s, Media.playing ? WHITE : GREY);
            Draw.text(ctx, ft, label, chipX + 21 * s, chipY + (chipH - ft.lineHeight) / 2f, WHITE);
            float ar = chipX + chipW - 11 * s, am = chipY + chipH / 2, as = 2.8f * s;
            if (listOpen) Draw.poly(ctx, new float[]{ar - as, ar, ar + as}, new float[]{am + as * 0.5f, am - as * 0.6f, am + as * 0.5f}, GREY);
            else Draw.poly(ctx, new float[]{ar - as, ar + as, ar}, new float[]{am - as * 0.5f, am - as * 0.5f, am + as * 0.6f}, GREY);
            controls(ctx, x + w - 10 * s - 3 * 24 * s - 2 * 6 * s, rowY + 12 * s, s);
            Draw.fade = oldA;
        }
        Draw.end(ctx);
        Draw.fade = old;

        // список источников
        if (listK > 0.02f) sourceList(ctx, s, ft, x, y + h + 6 * s);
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

    private static void controls(DrawContext ctx, float x, float cy, float s) {
        btnSize = 24 * s;
        btnY = cy - btnSize / 2;
        for (int i = 0; i < 3; i++) {
            float bx = x + i * (btnSize + 6 * s);
            BTN_X[i] = bx;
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

    /** Клик в чате: кнопки музыки, выбор источника (координаты GUI). */
    public static boolean click(double mx, double my) {
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double x = mx * gs, y = my * gs;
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
        if (chipW > 0 && x >= chipX && x <= chipX + chipW && y >= chipY && y <= chipY + chipH) {
            listOpen = !listOpen;
            return true;
        }
        if (btnSize > 0) {
            String[] cmd = {"prev", "toggle", "next"};
            for (int i = 0; i < 3; i++)
                if (x >= BTN_X[i] && x <= BTN_X[i] + btnSize && y >= btnY && y <= btnY + btnSize) {
                    Media.control(cmd[i]);
                    return true;
                }
        }
        boolean inside = pw > 0 && x >= px && x <= px + pw && y >= py && y <= py + ph;
        listOpen = false;
        return inside;
    }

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
