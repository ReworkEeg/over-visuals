package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.core.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Меню: слева узкая панель со значками разделов (при наведении всплывает название),
 * сверху заголовок раздела и поиск, ниже функции карточками в две колонки.
 * ЛКМ по карточке - вкл/выкл, ПКМ (или шестерёнка) - настройки раскрываются прямо под ней.
 * Выбор цвета открывается слева от меню.
 */
public class ClickGui extends Screen {
    private static int CARD = 0xFF141416, HOVER = 0xFF1D1D20, DARK = 0xFF2A2A2E;
    private static final int WHITE = 0xFFF5F5F5, GREY = 0xFF85858C, DIM = 0xFF55555C, INK = 0xFF0A0A0B;

    private static void colors() {
        CARD = Theme.card();
        HOVER = Theme.hover();
        DARK = Theme.dark();
    }

    /** Окно, левая панель, отступы (в пикселях макета). */
    private static final float W = 780, H = 520, RAIL = 66, PAD = 12, CH = 60, CGAP = 10, ROW = 38, GAP = 12;
    /** Разделы: {id, название, подпись, значок}. Вкладка 5 - настройки меню. */
    private static final String[][] SIDE = {
            {"0", "Визуалы", "Отрисовка мира и эффекты", "eye"},
            {"4", "Игрок", "Игровые упрощения и утилиты", "player"},
            {"1", "HUD", "Элементы интерфейса на экране", "hud"},
            {"2", "Утилиты", "Полезные инструменты и развлечения", "grid"},
            {"wardrobe", "Гардероб", "Косметика и питомцы", "shirt"},
            {"3", "Конфиги", "Сохранение и загрузка настроек", "folder"}};

    private static int tab = 0;
    private static String search = "";
    private static final Set<String> expanded = new HashSet<>();

    private final Map<String, Float> anim = new HashMap<>();
    private Setting dragging, typing, binding;
    private Module draggingModule;
    /** Панель цвета слева от меню (двигается мышью). */
    private final ColorPanel colorPanel = new ColorPanel();
    private float dragX, dragW;
    private float s, mx, my, pw, ph;
    private long last = System.nanoTime();
    private float dt;
    private float shown, listIn, colShift;
    private boolean closing;
    /** Объёмный вид в мире запущен (курсор спрятан, окно висит в мире). */
    private boolean holo;
    /** В объёмном виде буквы идут в поиск только после клика по полю поиска (иначе WASD - ходьба). */
    private boolean searchFocus;
    private static float scrollTarget, scroll;

    /** Для проверки на скриншотах: застывшая фаза анимации (0..1), -1 - выкл. */
    public static float DEBUG_FX = -1;

    /** Меню выбранного типа (Настройки меню → Тип меню). */
    public static Screen menu() {
        return switch (Modules.MENU.i("type")) {
            case 1 -> new ClickGui();
            case 2 -> new PulseGui();
            case 3 -> new RockGui();
            case 4 -> new OverGui();
            default -> new DeckGui();
        };
    }

    public ClickGui() {
        super(Text.literal("Over Visuals"));
        GuiFx.reseed();
    }

    /** Для автоматических скриншотов: открыть панель цвета у раскрытой функции. */
    public void debugColor(int preset) {
        for (Module m : Modules.ALL) {
            if (!expanded.contains(m.id)) continue;
            for (Setting st : m.settings) if (st.type == Setting.Type.HUE) {
                layout();
                colorPanel.open(m, st, colorX(), top());
                colShift = 1;
                anim.put("x" + m.id, 1f);
                if (preset >= 0) colorPanel.pick(ColorPanel.PRESETS[preset]);
                return;
            }
        }
    }

    /** Для автоматических скриншотов: поиск и раскрытая функция. */
    public void debug(String query, int filter, String open) {
        search = query;
        expanded.clear();
        for (Module m : Modules.ALL) if (m.id.equals(open)) {
            expanded.add(m.id);
            anim.put("x" + m.id, 1f);
            if (search.isEmpty()) tab = m == Modules.MENU ? 5 : m.tab();
        }
        scrollTarget = scroll = 0;
        listIn = 1;
    }

    /** Для автоматических скриншотов: открыть раздел. */
    public void debugTab(int t) {
        tab = t;
        search = "";
        listIn = 1;
    }

    // ================= геометрия =================
    private float scale() {
        float w = MinecraftClient.getInstance().getWindow().getFramebufferWidth();
        float h = MinecraftClient.getInstance().getWindow().getFramebufferHeight();
        float extra = colorPanel.open ? GAP + ColorPanel.W : 0;
        float fit = Math.min(w / (W + extra + 40), h / (H + 40));
        float want = h / 720f * Modules.MENU.f("menuScale") / 100f;
        return Math.max(0.35f, Math.min(want, fit));
    }

    private void layout() {
        s = scale();
        pw = MinecraftClient.getInstance().getWindow().getFramebufferWidth();
        ph = MinecraftClient.getInstance().getWindow().getFramebufferHeight();
    }

    /** Окно сдвигается вправо, освобождая место окну цвета слева. */
    private float left() { return Math.round((pw - W * s) / 2f + colShift * (GAP + ColorPanel.W) / 2f * s); }
    private float top() { return Math.round((ph - H * s) / 2f); }
    private float colorX() { return left() - (GAP + ColorPanel.W) * s; }
    private float listX() { return left() + (RAIL + PAD) * s; }
    private float listW() { return (W - RAIL - PAD * 2) * s; }
    private float listTop() { return top() + 74 * s; }
    private float listBottom() { return top() + (H - PAD) * s; }
    private float colW() { return (listW() - CGAP * s) / 2f; }

    private boolean searching() { return !search.isEmpty(); }

    private List<Module> modules() {
        List<Module> list = new ArrayList<>();
        if (tab == 5 && !searching()) {
            list.add(Modules.MENU);
            return list;
        }
        if (tab == 3 && !searching()) return list;
        String q = search.toLowerCase(Locale.ROOT);
        for (Module m : Modules.ALL) {
            if (m == Modules.MENU || m.hidden) continue;
            if (searching()) {
                if (!m.name.toLowerCase(Locale.ROOT).contains(q) && !ModuleInfo.desc(m).toLowerCase(Locale.ROOT).contains(q)
                        && !m.id.contains(q)) continue;
            } else if (m.tab() != tab) continue;
            list.add(m);
        }
        return list;
    }

    private float animate(String key, boolean on) {
        float v = anim.getOrDefault(key, on ? 1f : 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 14f);
        anim.put(key, v);
        return v;
    }

    private float peek(String key) { return anim.getOrDefault(key, 0f); }

    private boolean inside(float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private Fonts.Atlas font() { return Fonts.get(Math.round(13 * s)); }
    private Fonts.Atlas small() { return Fonts.get(Math.round(10.5f * s)); }

    private void label(DrawContext c, String str, float x, float cy, float maxW, int color) {
        Fonts.Atlas f = font();
        for (int px = Math.round(13 * s); px >= Math.round(10 * s) && f.width(str) > maxW; px--) f = Fonts.get(px);
        if (f.width(str) > maxW) {
            while (str.length() > 1 && f.width(str + "…") > maxW) str = str.substring(0, str.length() - 1).stripTrailing();
            str += "…";
        }
        Draw.text(c, f, str, x, cy - f.lineHeight / 2f, color);
    }

    private void text(DrawContext c, String str, float x, float cy, int color) {
        Fonts.Atlas f = font();
        Draw.text(c, f, str, x, cy - f.lineHeight / 2f, color);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (net.minecraft.client.MinecraftClient.getInstance().world == null) MainMenu.sky(context, width, height);
        if (Holo.enabled()) return; // объёмное меню: экран не затемняется
        int a = (int) (0x8C * ease(shown));
        context.fill(0, 0, width, height, a << 24);
    }

    // ================= карточки =================
    /** Карточка функции: место на экране и высота раскрытых настроек. */
    private static final class Card {
        Module m;
        float x, y, w, h, content, ex;
    }

    private boolean hasSettings(Module m) { return m.settings.stream().anyMatch(Setting::shown); }

    private boolean isOpen(Module m) { return expanded.contains(m.id) || m == Modules.MENU && tab == 5 && !searching(); }

    private static float rowHeight(Setting st) {
        if (!st.shown()) return 0;
        return switch (st.type) {
            case TOGGLE -> 30;
            case BUTTON -> 36;
            case MODE -> 52;
            case HUE -> 46;
            default -> 46;
        };
    }

    private float settingsHeight(Module m) {
        float h = 0;
        for (Setting st : m.settings) h += rowHeight(st);
        return h + 8;
    }

    /** Раскладка в две колонки: каждая колонка складывается сверху вниз отдельно. */
    private List<Card> cards() {
        List<Module> list = modules();
        List<Card> out = new ArrayList<>();
        boolean single = list.size() == 1;
        float[] colY = {0, 0};
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int col = single ? 0 : (colY[0] <= colY[1] + 0.5f ? 0 : 1);
            Card c = new Card();
            c.m = m;
            c.ex = peek("x" + m.id);
            c.content = hasSettings(m) ? settingsHeight(m) : 0;
            float hgt = CH + c.content * c.ex;
            c.x = listX() + (single ? 0 : col * (colW() + CGAP * s));
            c.w = single ? listW() : colW();
            c.y = listTop() + colY[col] * s - scroll * s;
            c.h = hgt * s;
            colY[col] += hgt + CGAP;
            out.add(c);
        }
        return out;
    }

    private float maxScroll() {
        float area = (listBottom() - listTop()) / s;
        float content;
        if (tab == 3 && !searching()) content = (profiles().size() + 2) * ROW;
        else {
            float[] colY = {0, 0};
            List<Module> list = modules();
            for (Module m : list) {
                int col = list.size() == 1 ? 0 : (colY[0] <= colY[1] + 0.5f ? 0 : 1);
                colY[col] += CH + (hasSettings(m) ? settingsHeight(m) * peek("x" + m.id) : 0) + CGAP;
            }
            content = Math.max(colY[0], colY[1]);
        }
        return Math.max(0, content - area + 4);
    }

    // ================= отрисовка =================
    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (Modules.MENU.i("type") != 1 && !closing) {
            Config.save();
            MinecraftClient.getInstance().setScreen(menu());
            return;
        }
        LiquidGlass.newFrame();
        renderBackground(ctx, mouseX, mouseY, delta);
        int fx = Modules.MENU.i("anim");
        boolean wantHolo = Holo.enabled();
        if (wantHolo && !holo) {
            Holo.open();
            Holo.grab();
            holo = true;
        } else if (!wantHolo && holo) {
            Holo.release();
            holo = false;
        }
        boolean fxOn = fx > 0 && (shown < 0.999f || closing || DEBUG_FX >= 0);
        colors();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        colShift += ((colorPanel.open && !colorPanel.moved ? 1 : 0) - colShift) * Math.min(1f, dt * 12);
        for (Module m : Modules.ALL) animate("x" + m.id, isOpen(m));
        listIn = Math.min(1, listIn + dt * 3.2f);
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);

        float openTime = fx == 0 ? 0.24f : 0.55f, closeTime = fx == 0 ? 0.16f : fx == 1 ? 0.75f : 0.65f;
        shown = Math.max(0f, Math.min(1f, shown + (closing ? -dt / closeTime : dt / openTime)));
        if (closing && shown <= 0f) {
            Draw.fade = 1f;
            super.close();
            return;
        }
        float e = closing ? ease(shown) : back(shown);
        float holoAlpha = 1;
        if (holo) {
            // окно «разворачивается» по вертикали, указатель - точка, куда смотрит игрок
            Holo.frame(1f);
            Holo.move(!closing && typing == null && binding == null && !searchFocus);
            float[] ptr = Holo.pointer();
            mx = ptr != null ? ptr[0] : -10000;
            my = ptr != null ? ptr[1] : -10000;
            holoAlpha = fxOn ? 0 : ease(shown); // плита гаснет вместе с окном; при стекле/бумаге её нет
            Draw.begin(ctx);
            Holo.slab(ctx, left(), top(), W * s, H * s, 22 * s, holoAlpha);
            Draw.end(ctx);
            GuiFx.holoBegin(ctx);
            Holo.drawing = true;
        }
        // захват для анимации включается только когда окно точно будет нарисовано (иначе он оставался включённым навсегда)
        if (fxOn && !holo) GuiFx.begin(ctx);
        LiquidGlass.off = fxOn;
        Draw.begin(ctx);
        Draw.fade = ease(shown);
        float zoom = 0.9f + 0.1f * e;
        if (fxOn) {
            zoom = 1;
            e = 1;
            Draw.fade = 1;
        }
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pw / 2f, ph / 2f + (1 - e) * 22 * s);
        ctx.getMatrices().scale(zoom, zoom);
        ctx.getMatrices().translate(-pw / 2f, -ph / 2f);
        float x = left(), y = top();
        shadow(ctx, x, y, W * s, H * s, 22 * s);
        Theme.window(ctx, x, y, W * s, H * s, 22 * s, s);

        header(ctx, x, y);

        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 14);
        float top = listTop(), bottom = listBottom(), baseFade = Draw.fade;
        ctx.enableScissor((int) (x + RAIL * s), (int) top - 2, (int) (x + W * s), (int) bottom);
        if (tab == 3 && !searching()) configs(ctx, top, bottom, baseFade);
        else plates(ctx, top, bottom, baseFade);
        ctx.disableScissor();
        Draw.fade = baseFade;
        if (maxScroll() > 0) {
            float trackH = bottom - top, barH = Math.max(24 * s, trackH * trackH / (trackH + maxScroll() * s));
            float barY = top + (trackH - barH) * (scroll / maxScroll());
            Draw.round(ctx, x + (W - 6) * s, barY, 2.5f * s, barH, 1.2f * s, 0x40F5F5F5);
        }
        rail(ctx, x, y);

        if (colorPanel.open && !isOpen(colorPanel.module)) colorPanel.close();
        if (colorPanel.open) colorPanel.anchor(colorX(), top());
        if (colorPanel.open) colorPanel.render(ctx, s, mx, my, dt, pw, ph, font(), Fonts.get(Math.round(12 * s)));
        ctx.getMatrices().popMatrix();
        if (holo) {
            Holo.drawing = false;
            if (fxOn) {
                float t = 1 - shown;
                if (!closing) t = t * t;
                if (DEBUG_FX >= 0) t = DEBUG_FX;
                GuiFx.holoFx(ctx, fx, t, left() - 2, top() - 2, W * s + 4, H * s + 4);
            }
            GuiFx.holo(ctx, 1f);
            float[] ptr = Holo.pointer();
            boolean onWin = ptr != null && ptr[0] >= left() && ptr[0] <= left() + W * s && ptr[1] >= top() && ptr[1] <= top() + H * s;
            Holo.pointer(ctx, s, ease(shown), onWin);
        }
        if (fxOn && !holo) {
            float wx = left(), wy = top();
            float t = 1 - shown;
            if (!closing) t = t * t;
            if (DEBUG_FX >= 0) t = DEBUG_FX;
            GuiFx.end(ctx, fx, t, wx - 2, wy - 2, W * s + 4, H * s + 4);
        }
        Draw.end(ctx);
        Draw.fade = 1f;
        LiquidGlass.off = false;
    }

    private void shadow(DrawContext ctx, float x, float y, float w, float h, float r) {
        for (int i = 5; i >= 1; i--) {
            float g = i * 5 * s;
            Draw.round(ctx, x - g, y - g + 6 * s, w + 2 * g, h + 2 * g, r + g, Draw.alpha(0xFF000000, 0.06f));
        }
    }

    private static float ease(float v) { return 1 - (1 - v) * (1 - v) * (1 - v); }

    private static float back(float v) {
        float c = 1.3f, t = v - 1;
        return 1 + (c + 1) * t * t * t + c * t * t;
    }

    private float railY(int i) { return top() + (92 + i * 44) * s; }

    private boolean active(int i) {
        if (searching()) return false;
        return SIDE[i][0].equals(String.valueOf(tab));
    }

    /** Левая панель: логотип, значки разделов, аватар с шестерёнкой (настройки меню). */
    private void rail(DrawContext ctx, float x, float y) {
        Draw.round(ctx, x + RAIL * s, y + 16 * s, s, (H - 32) * s, 0.5f * s, Draw.alpha(WHITE, 0.06f));
        float cx = x + RAIL / 2f * s;
        // логотип
        Hud.logo(ctx, cx, y + 38 * s, 9 * s, s, WHITE);
        int hoverIdx = -1;
        for (int i = 0; i < SIDE.length; i++) {
            float iy = railY(i), sz = 38 * s;
            boolean hov = inside(cx - sz / 2, iy - sz / 2, sz, sz);
            if (hov) hoverIdx = i;
            float h = animate("rail" + i, hov);
            float a = animate("railA" + i, active(i));
            if (h > 0.01f) Draw.round(ctx, cx - sz / 2, iy - sz / 2, sz, sz, 11 * s, Draw.alpha(HOVER, h));
            if (a > 0.01f) {
                float k = 0.7f + 0.3f * a;
                Draw.round(ctx, cx - sz / 2 * k, iy - sz / 2 * k, sz * k, sz * k, 11 * s, Draw.alpha(WHITE, a));
            }
            int ink = mix(mix(GREY, WHITE, h), INK, a);
            int fill = mix(Theme.glass() ? 0xFF1A1D24 : 0xFF0B0B0C, WHITE, a);
            icon(ctx, SIDE[i][3], cx, iy, 0.62f * s, ink, fill);
        }
        // аватар и шестерёнка - настройки меню
        MinecraftClient mc = MinecraftClient.getInstance();
        float ay = y + (H - 40) * s, ar = 16 * s;
        boolean avHover = inside(cx - ar, ay - ar, ar * 2, ar * 2);
        float ah = animate("avatar", avHover || tab == 5 && !searching());
        Draw.circle(ctx, cx, ay, ar + 2 * s, mix(DARK, WHITE, ah * 0.8f));
        if (mc.player != null) Draw.face(ctx, dev.overvisuals.Compat.skin(mc.player), cx, ay, ar);
        else Draw.circle(ctx, cx, ay, ar, CARD);
        float gx = cx + ar * 0.72f, gy = ay + ar * 0.72f;
        Draw.circle(ctx, gx, gy, 7.5f * s, mix(0xFF1A1A1E, WHITE, ah));
        icon(ctx, "gear", gx, gy, 0.26f * s, mix(WHITE, INK, ah), mix(0xFF1A1A1E, WHITE, ah));

        // всплывающее название раздела
        String tip = null;
        float tipY = 0;
        if (hoverIdx >= 0) {
            tip = SIDE[hoverIdx][1];
            tipY = railY(hoverIdx);
        } else if (avHover) {
            tip = "Настройки меню";
            tipY = ay;
        }
        float th = animate("tip", tip != null);
        if (tip != null) {
            anim.put("tipY", tipY);
            lastTip = tip;
        }
        if (th > 0.01f && lastTip != null) {
            float ty = anim.getOrDefault("tipY", tipY);
            Fonts.Atlas f = font();
            float tw = f.width(lastTip) + 22 * s, tH = 28 * s;
            float tx = x + (RAIL + 6 + 8 * th) * s;
            float base = Draw.fade;
            Draw.fade = base * th;
            Draw.round(ctx, tx, ty - tH / 2, tw, tH, 9 * s, 0xF0202024);
            Draw.outline(ctx, tx, ty - tH / 2, tw, tH, 9 * s, s, 0x22FFFFFF, 0x14FFFFFF);
            Draw.poly(ctx, new float[]{tx + 1, tx - 5 * s, tx + 1}, new float[]{ty - 5 * s, ty, ty + 5 * s}, 0xF0202024);
            Draw.text(ctx, f, lastTip, tx + 11 * s, ty - f.lineHeight / 2f, WHITE);
            Draw.fade = base;
        }
    }

    private String lastTip;

    private float searchW() { return 190 * s; }
    private float searchX() { return left() + (W - PAD) * s - searchW(); }
    private float headY() { return top() + 14 * s; }
    private float headH() { return 46 * s; }

    private String[] current() {
        if (searching()) return new String[]{"", "Поиск", "Результаты по всем разделам", "search"};
        if (tab == 5) return new String[]{"5", "Настройки меню", "Вид, анимации и размер интерфейса", "gear"};
        for (String[] r : SIDE) if (r[0].equals(String.valueOf(tab))) return r;
        return SIDE[0];
    }

    /** Заголовок раздела в карточке и поле поиска справа. */
    private void header(DrawContext ctx, float x, float y) {
        float hx = listX(), hy = headY(), hh = headH(), hw = searchX() - 10 * s - hx;
        Draw.round(ctx, hx, hy, hw, hh, 13 * s, CARD);
        Draw.outline(ctx, hx, hy, hw, hh, 13 * s, s, 0x12FFFFFF, 0x08FFFFFF);
        String[] cur = current();
        icon(ctx, cur[3], hx + 22 * s, hy + hh / 2, 0.5f * s, WHITE, CARD);
        Fonts.Atlas big = Fonts.get(Math.round(15 * s));
        Draw.text(ctx, big, cur[1], hx + 40 * s, hy + hh / 2 - big.lineHeight / 2f, WHITE);
        Fonts.Atlas sm = small();
        String sub = cur[2];
        if (tab != 3 || searching()) {
            List<Module> list = modules();
            int on = 0;
            for (Module m : list) if (m.enabled) on++;
            if (tab != 5 || searching()) sub = sub + "  •  " + on + "/" + list.size();
        }
        float room = hw - (big.width(cur[1]) + 60 * s);
        while (sub.length() > 1 && sm.width(sub) > room) sub = sub.substring(0, sub.length() - 1);
        Draw.text(ctx, sm, sub, hx + hw - 16 * s - sm.width(sub), hy + hh / 2 - sm.lineHeight / 2f, DIM);

        float sx = searchX(), sw = searchW();
        float h = animate("search", inside(sx, hy, sw, hh) || searching());
        Draw.round(ctx, sx, hy, sw, hh, 13 * s, mix(CARD, HOVER, h));
        Draw.outline(ctx, sx, hy, sw, hh, 13 * s, s, Draw.alpha(WHITE, searching() ? 0.3f : 0.07f), Draw.alpha(WHITE, searching() ? 0.15f : 0.03f));
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0 && typing == null && binding == null;
        String v = searching() ? search + (caret ? "|" : "") : "Поиск...";
        while (v.length() > 1 && font().width(v) > sw - 54 * s) v = v.substring(1);
        text(ctx, v, sx + 16 * s, hy + hh / 2, searching() ? WHITE : DIM);
        float lx = sx + sw - 22 * s, lcy = hy + hh / 2;
        if (searching()) {
            Draw.line(ctx, lx - 4 * s, lcy - 4 * s, lx + 4 * s, lcy + 4 * s, 1.6f * s, GREY);
            Draw.line(ctx, lx - 4 * s, lcy + 4 * s, lx + 4 * s, lcy - 4 * s, 1.6f * s, GREY);
        } else {
            Draw.circle(ctx, lx, lcy, 6 * s, DIM);
            Draw.circle(ctx, lx, lcy, 4.6f * s, mix(CARD, HOVER, h));
            Draw.circle(ctx, lx, lcy, 2 * s, DIM);
        }
    }

    private void plates(DrawContext ctx, float top, float bottom, float baseFade) {
        List<Card> list = cards();
        if (list.isEmpty()) {
            String msg = "Ничего не найдено";
            text(ctx, msg, listX() + (listW() - font().width(msg)) / 2, top + 80 * s, GREY);
            return;
        }
        Fonts.Atlas nameF = Fonts.get(Math.round(14 * s)), sm = small();
        for (int i = 0; i < list.size(); i++) {
            Card c = list.get(i);
            Module m = c.m;
            if (c.y > bottom || c.y + c.h < top) continue;
            float in = Math.max(0, Math.min(1, listIn * 4.5f - i * 0.12f));
            float ein = ease(in);
            float cy0 = c.y + (1 - ein) * 14 * s;
            Draw.fade = baseFade * ein;
            float headH = CH * s;
            boolean hover = inside(c.x, cy0, c.w, headH) && my >= top && my <= bottom;
            float h = animate("h" + m.id, hover);
            float on = animate("o" + m.id, m.enabled || m == Modules.MENU);
            float ex = c.ex;
            Draw.round(ctx, c.x, cy0, c.w, c.h, 13 * s, mix(CARD, HOVER, h * 0.7f));
            // название и описание
            boolean st = hasSettings(m);
            float textW = c.w - (st ? 88 : 60) * s;
            String nm = m.name;
            while (nm.length() > 1 && nameF.width(nm) > textW) nm = nm.substring(0, nm.length() - 1);
            Draw.text(ctx, nameF, nm, c.x + 14 * s, cy0 + 13 * s, mix(mix(GREY, WHITE, h * 0.4f), WHITE, on));
            String kl = bindModule == m ? "Нажмите клавишу..." : keyLabel(m.key);
            if (!kl.isEmpty() && m != Modules.MENU) {
                float kw = sm.width(kl) + 12 * s, kx = c.x + c.w - (st ? 82 : 58) * s - kw, ky = cy0 + 12 * s;
                if (kx < c.x + 14 * s + nameF.width(nm) + 6 * s) ky = cy0 + headH - 24 * s;
                int kc = bindModule == m ? Theme.accent() : DIM;
                Draw.round(ctx, kx, ky, kw, 18 * s, 6 * s, Draw.alpha(kc, bindModule == m ? 0.22f : 0.12f));
                Draw.text(ctx, sm, kl, kx + 6 * s, ky + 3 * s, bindModule == m ? WHITE : GREY);
            }
            String d = m == Modules.MENU ? "Вид, анимации и размер интерфейса" : ModuleInfo.desc(m);
            if (sm.width(d) > textW) {
                while (d.length() > 1 && sm.width(d + "…") > textW) d = d.substring(0, d.length() - 1);
                d = d.stripTrailing() + "…";
            }
            Draw.text(ctx, sm, d, c.x + 14 * s, cy0 + 35 * s, mix(DIM, GREY, on * 0.7f));
            // переключатель справа и шестерёнка настроек слева от него
            if (m != Modules.MENU) toggle(ctx, c.x + c.w - 44 * s, cy0 + headH / 2 - 8 * s, on);
            if (st) {
                float gx = c.x + c.w - (m == Modules.MENU ? 26 : 62) * s, gy = cy0 + headH / 2;
                float gh = animate("g" + m.id, inside(gx - 12 * s, gy - 12 * s, 24 * s, 24 * s));
                if (gh > 0.01f) Draw.circle(ctx, gx, gy, 12 * s, Draw.alpha(WHITE, 0.07f * gh));
                float rot = ex * 0.8f;
                icon(ctx, "gear", gx, gy, 0.34f * s, mix(DIM, WHITE, Math.max(gh, ex)), mix(CARD, HOVER, h * 0.7f), rot);
            }
            // раскрытые настройки
            if (st && ex > 0.01f) {
                float sy = cy0 + headH, sh = c.h - headH;
                Draw.round(ctx, c.x + 12 * s, sy - 4 * s, c.w - 24 * s, s, 0.5f * s, Draw.alpha(WHITE, 0.06f * ex));
                ctx.enableScissor((int) c.x, (int) Math.max(top, sy - 2 * s), (int) (c.x + c.w), (int) Math.min(bottom, sy + sh));
                float fadeSet = Draw.fade;
                Draw.fade = fadeSet * Math.min(1, ex * 1.4f);
                float ry = sy + 2 * s, ix = c.x + 10 * s, iw = c.w - 20 * s;
                for (Setting set : m.settings) {
                    if (!set.shown()) continue;
                    float rh = rowHeight(set) * s;
                    if (ry + rh >= top && ry <= bottom) setting(ctx, m, set, ix, ry, iw, rh);
                    ry += rh;
                }
                Draw.fade = fadeSet;
                ctx.disableScissor();
            }
        }
        Draw.fade = baseFade;
    }

    private void chevron(DrawContext ctx, float cx, float cy, float a, float wdt, int color) {
        Draw.line(ctx, cx - a * 0.45f, cy - a, cx + a * 0.55f, cy, wdt, color);
        Draw.line(ctx, cx + a * 0.55f, cy, cx - a * 0.45f, cy + a, wdt, color);
    }

    // ================= вкладка "Конфиги" =================
    /** Поле для названия нового конфига (печатается как обычная текстовая настройка). */
    private static final Setting CFG_NAME = Setting.text("cfgname", "Название", "");
    private static List<String[]> profileCache = List.of();
    private static long profileTime;
    private static String status = "", confirm = "";
    private static long statusTime, confirmTime;
    private static String active = "";

    private static List<String[]> profiles() {
        if (System.currentTimeMillis() - profileTime > 1500) {
            profileCache = Config.profiles();
            profileTime = System.currentTimeMillis();
        }
        return profileCache;
    }

    private static void refresh() { profileTime = 0; }

    private static void say(String text) {
        status = text;
        statusTime = System.currentTimeMillis();
    }

    /** Кнопки вкладки: {id, x, y, w, h} в пикселях экрана. */
    private List<Object[]> cfgButtons() {
        List<Object[]> b = new ArrayList<>();
        float rx = listX(), rw = listW() - 6 * s, rh = (ROW - 6) * s;
        float ry = listTop() - scroll * s;
        b.add(new Object[]{"field", rx, ry, rw - 112 * s, rh});
        b.add(new Object[]{"create", rx + rw - 104 * s, ry, 104 * s, rh});
        ry += ROW * s;
        for (String[] p : profiles()) {
            b.add(new Object[]{"row:" + p[0], rx, ry, rw, rh}); // фон строки рисуется первым, кнопки поверх
            float bx = rx + rw - 8 * s;
            String[] ids = {"del:", "save:", "load:"};
            float[] ws = {78, 92, 92};
            for (int i = 0; i < 3; i++) {
                bx -= ws[i] * s;
                b.add(new Object[]{ids[i] + p[0], bx, ry + 5 * s, ws[i] * s - 6 * s, rh - 10 * s});
            }
            ry += ROW * s;
        }
        b.add(new Object[]{"folder", rx, ry, rw, rh});
        return b;
    }

    private void configs(DrawContext ctx, float top, float bottom, float baseFade) {
        long now = System.currentTimeMillis();
        if (!confirm.isEmpty() && now - confirmTime > 2500) confirm = "";
        Fonts.Atlas small = Fonts.get(Math.round(11 * s));
        for (Object[] b : cfgButtons()) {
            String id = (String) b[0];
            float bx = (float) b[1], by = (float) b[2], bw = (float) b[3], bh = (float) b[4];
            float vis = Math.min(1f, Math.min((by + bh - top) / bh, (bottom - by) / bh));
            if (vis <= 0.02f) continue;
            Draw.fade = baseFade * vis * vis;
            boolean hover = inside(bx, by, bw, bh) && my >= top && my <= bottom;
            float h = animate("c" + id, hover);
            if (id.equals("field")) {
                boolean typingName = typing == CFG_NAME;
                Draw.round(ctx, bx, by, bw, bh, 10 * s, mix(CARD, HOVER, Math.max(h, typingName ? 1 : 0)));
                String t = CFG_NAME.text;
                boolean showStatus = t.isEmpty() && !typingName && now - statusTime < 3500 && !status.isEmpty();
                String shown = t.isEmpty() ? (showStatus ? status : "Название нового конфига") : t;
                if (typingName && (now / 500) % 2 == 0) shown = t + "|";
                text(ctx, shown, bx + 14 * s, by + bh / 2, t.isEmpty() && !typingName ? (showStatus ? WHITE : GREY) : WHITE);
            } else if (id.equals("create")) {
                Draw.round(ctx, bx, by, bw, bh, 10 * s, mix(Draw.alpha(WHITE, 0.9f), WHITE, h));
                text(ctx, "Создать", bx + (bw - font().width("Создать")) / 2, by + bh / 2, INK);
            } else if (id.startsWith("row:")) {
                String name = id.substring(4);
                Draw.round(ctx, bx, by, bw, bh, 10 * s, mix(CARD, HOVER, h * 0.6f));
                if (name.equals(active)) Draw.circle(ctx, bx + 10 * s, by + bh / 2, 3 * s, WHITE);
                text(ctx, name, bx + 20 * s, by + bh / 2 - 5 * s, WHITE);
                String date = "";
                for (String[] p : profiles()) if (p[0].equals(name)) date = p[1];
                Draw.text(ctx, small, date, bx + 20 * s, by + bh / 2 + 2 * s, GREY);
            } else if (id.equals("folder")) {
                Draw.outline(ctx, bx, by, bw, bh, 10 * s, s, Draw.alpha(WHITE, 0.25f + 0.3f * h), Draw.alpha(WHITE, 0.12f + 0.3f * h));
                String l = "Открыть папку с конфигами";
                text(ctx, l, bx + (bw - font().width(l)) / 2, by + bh / 2, mix(GREY, WHITE, h));
            } else {
                boolean del = id.startsWith("del:"), load = id.startsWith("load:");
                String name = id.substring(id.indexOf(':') + 1);
                String label = del ? (confirm.equals(name) ? "Точно?" : "Удалить") : load ? "Загрузить" : "Сохранить";
                int bg = load ? mix(Draw.alpha(WHITE, 0.88f), WHITE, h) : del ? mix(0x33FF4A4A, 0x66FF4A4A, h) : mix(DARK, HOVER, h);
                Draw.round(ctx, bx, by, bw, bh, 8 * s, bg);
                Draw.text(ctx, small, label, bx + (bw - small.width(label)) / 2, by + (bh - small.lineHeight) / 2f,
                        load ? INK : del ? 0xFFFF8A8A : WHITE);
            }
        }
    }

    private void create() {
        String n = Config.clean(CFG_NAME.text);
        if (n.isEmpty()) {
            typing = CFG_NAME;
            say("Сначала введите название");
        } else if (Config.saveProfile(n)) {
            active = n;
            CFG_NAME.text = "";
            typing = null;
            say("Конфиг \"" + n + "\" создан");
        }
        refresh();
    }

    private void clickConfigs() {
        for (Object[] b : cfgButtons()) {
            String id = (String) b[0];
            if (id.startsWith("row:") || !inside((float) b[1], (float) b[2], (float) b[3], (float) b[4])) continue;
            if (id.equals("field")) {
                typing = CFG_NAME;
            } else if (id.equals("create")) {
                create();
            } else if (id.equals("folder")) {
                try {
                    java.nio.file.Files.createDirectories(Config.folder());
                    net.minecraft.util.Util.getOperatingSystem().open(Config.folder().toFile());
                } catch (Exception ignored) {
                }
            } else {
                String name = id.substring(id.indexOf(':') + 1);
                if (id.startsWith("load:")) {
                    if (Config.loadProfile(name)) {
                        active = name;
                        say("Загружен: " + name);
                    } else say("Не удалось загрузить " + name);
                } else if (id.startsWith("save:")) {
                    if (Config.saveProfile(name)) {
                        active = name;
                        say("Сохранено в " + name);
                    }
                    refresh();
                } else if (id.startsWith("del:")) {
                    if (confirm.equals(name)) {
                        Config.deleteProfile(name);
                        if (active.equals(name)) active = "";
                        confirm = "";
                        say("Удалён: " + name);
                        refresh();
                    } else {
                        confirm = name;
                        confirmTime = System.currentTimeMillis();
                    }
                }
            }
            return;
        }
    }

    // ================= значки =================
    /** Свои значки (размер ~24*k). */
    static void icon(DrawContext ctx, String kind, float cx, float cy, float k, int ink, int fill) {
        icon(ctx, kind, cx, cy, k, ink, fill, 0f);
    }

    static void icon(DrawContext ctx, String kind, float cx, float cy, float k, int ink, int fill, float rot) {
        switch (kind) {
            case "player" -> {
                Draw.circle(ctx, cx, cy - 5 * k, 5.5f * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy + 2.5f * k, 19 * k, 9 * k, 4.5f * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy + 8.5f * k, 19 * k, 4 * k, 0, fill);
            }
            case "gear" -> {
                for (int i = 0; i < 8; i++) {
                    double a = rot + i * Math.PI / 4;
                    float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                    Draw.line(ctx, cx + dx * 7 * k, cy + dy * 7 * k, cx + dx * 12.5f * k, cy + dy * 12.5f * k, 4.6f * k, ink);
                }
                Draw.circle(ctx, cx, cy, 9.5f * k, ink);
                Draw.circle(ctx, cx, cy, 4.2f * k, fill);
            }
            case "search" -> {
                Draw.circle(ctx, cx - 2 * k, cy - 2 * k, 9 * k, ink);
                Draw.circle(ctx, cx - 2 * k, cy - 2 * k, 6.2f * k, fill);
                Draw.line(ctx, cx + 4.5f * k, cy + 4.5f * k, cx + 11 * k, cy + 11 * k, 3.2f * k, ink);
            }
            case "eye" -> {
                int n = 14;
                for (int side = -1; side <= 1; side += 2)
                    for (int i = 0; i < n; i++) {
                        float a = -1 + 2f * i / n, b = -1 + 2f * (i + 1) / n;
                        Draw.line(ctx, cx + a * 12 * k, cy + side * (1 - a * a) * 7.5f * k,
                                cx + b * 12 * k, cy + side * (1 - b * b) * 7.5f * k, 2.2f * k, ink);
                    }
                Draw.circle(ctx, cx, cy, 4 * k, ink);
            }
            case "hud" -> {
                Draw.round(ctx, cx - 12 * k, cy - 9 * k, 24 * k, 16 * k, 3 * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy - 6.5f * k, 19 * k, 11 * k, 1.5f * k, fill);
                Draw.round(ctx, cx - 6 * k, cy - 4 * k, 7 * k, 2.4f * k, 1 * k, ink);
                Draw.round(ctx, cx - 6 * k, cy, 11 * k, 2.4f * k, 1 * k, ink);
                Draw.round(ctx, cx - 6 * k, cy + 9 * k, 12 * k, 2.6f * k, 1.3f * k, ink);
            }
            case "grid" -> {
                for (int i = 0; i < 4; i++) {
                    float qx = cx + (i % 2 == 0 ? -10.5f : 1.5f) * k, qy = cy + (i < 2 ? -10.5f : 1.5f) * k;
                    Draw.round(ctx, qx, qy, 9 * k, 9 * k, 2.5f * k, ink);
                }
            }
            case "shirt" -> {
                Draw.poly(ctx, new float[]{cx - 5 * k, cx - 12 * k, cx - 9 * k, cx - 7 * k, cx - 7 * k, cx + 7 * k, cx + 7 * k, cx + 9 * k, cx + 12 * k, cx + 5 * k},
                        new float[]{cy - 10 * k, cy - 6 * k, cy, cy - 2 * k, cy + 10 * k, cy + 10 * k, cy - 2 * k, cy, cy - 6 * k, cy - 10 * k}, ink);
                Draw.circle(ctx, cx, cy - 10 * k, 3.2f * k, fill);
            }
            case "folder" -> {
                Draw.round(ctx, cx - 12 * k, cy - 9 * k, 10 * k, 6 * k, 2 * k, ink);
                Draw.round(ctx, cx - 12 * k, cy - 6 * k, 24 * k, 16 * k, 3 * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy - 2.5f * k, 19 * k, 10 * k, 1.5f * k, fill);
            }
            default -> { // ползунки
                float[] pos = {-4, 5, -1};
                for (int i = 0; i < 3; i++) {
                    float ly = cy + (i - 1) * 7.5f * k;
                    Draw.round(ctx, cx - 12 * k, ly - 1.2f * k, 24 * k, 2.4f * k, 1.2f * k, ink);
                    Draw.circle(ctx, cx + pos[i] * k, ly, 3.6f * k, ink);
                    Draw.circle(ctx, cx + pos[i] * k, ly, 1.8f * k, fill);
                }
            }
        }
    }

    /** Переключатель: включён - белая дорожка и чёрный кружок, выключен - тёмная дорожка и серый кружок. */
    private void toggle(DrawContext ctx, float x, float y, float on) {
        float w = 30 * s, h = 16 * s;
        Draw.round(ctx, x, y, w, h, h / 2, mix(DARK, WHITE, on));
        Draw.circle(ctx, x + h / 2 + (w - h) * on, y + h / 2, 5.5f * s, mix(0xFFE8E8EC, INK, on));
    }

    // ================= настройки внутри карточки =================
    private void setting(DrawContext ctx, Module m, Setting st, float ix, float ry, float iw, float rh) {
        String key = m.id + st.id;
        float bx = ix, by = ry + 2 * s, bw = iw, bh = rh - 4 * s;
        boolean hov = inside(bx, by, bw, bh);
        float hv = animate("r" + key, hov || dragging == st || typing == st || binding == st);
        int rowBg = mix(Theme.glass() ? 0x22FFFFFF : 0xFF1B1B1F, Theme.glass() ? 0x33FFFFFF : 0xFF222227, hv);
        if (st.type != Setting.Type.BUTTON) {
            Draw.round(ctx, bx, by, bw, bh, 8 * s, rowBg);
            Draw.outline(ctx, bx, by, bw, bh, 8 * s, s, 0x10FFFFFF, 0x08FFFFFF);
        }
        float lx = bx + 10 * s, lw = bw - 20 * s;
        switch (st.type) {
            case BUTTON -> {
                Draw.round(ctx, bx, by, bw, bh, 8 * s, mix(Draw.alpha(WHITE, 0.88f), WHITE, hv));
                text(ctx, st.name, bx + (bw - font().width(st.name)) / 2, by + bh / 2, INK);
            }
            case TOGGLE -> {
                label(ctx, st.name, lx, by + bh / 2, lw - 40 * s, mix(GREY, WHITE, 0.55f + 0.45f * hv));
                toggle(ctx, bx + bw - 40 * s, by + (bh - 16 * s) / 2, animate(key, st.on()));
            }
            case MODE -> {
                label(ctx, st.name, lx, by + 12 * s, lw, mix(GREY, WHITE, 0.55f));
                float my0 = by + 22 * s, mh = 20 * s, mw = lw;
                Draw.round(ctx, lx, my0, mw, mh, 6 * s, Theme.glass() ? 0x26000000 : 0xFF141417);
                String v = st.modes[st.i()];
                label(ctx, v, lx + (mw - Math.min(font().width(v), mw - 40 * s)) / 2, my0 + mh / 2, mw - 40 * s, WHITE);
                boolean hl = inside(lx, my0, mw / 2, mh), hr = inside(lx + mw / 2, my0, mw / 2, mh);
                chevronLeft(ctx, lx + 11 * s, my0 + mh / 2, 3.2f * s, 1.5f * s, hl ? WHITE : GREY);
                chevron(ctx, lx + mw - 11 * s, my0 + mh / 2, 3.2f * s, 1.5f * s, hr ? WHITE : GREY);
            }
            case BIND -> {
                label(ctx, st.name, lx, by + 12 * s, lw, mix(GREY, WHITE, 0.55f));
                boolean wait = binding == st;
                String v = wait ? "Нажмите клавишу... (Esc - убрать)" : st.keyName();
                Fonts.Atlas sm = small();
                while (v.length() > 1 && sm.width(v) > lw) v = v.substring(0, v.length() - 1);
                Draw.text(ctx, sm, v, lx, by + 24 * s, wait ? GREY : WHITE);
            }
            case TEXT -> {
                label(ctx, st.name, lx, by + 12 * s, lw, mix(GREY, WHITE, 0.55f));
                float fy = by + 21 * s, fh = 18 * s;
                Draw.round(ctx, lx, fy, lw, fh, 5 * s, Theme.glass() ? 0x26000000 : 0xFF141417);
                if (typing == st) Draw.outline(ctx, lx, fy, lw, fh, 5 * s, s, Draw.alpha(WHITE, 0.35f), Draw.alpha(WHITE, 0.2f));
                String v = st.text + (typing == st && (System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "");
                Fonts.Atlas sm = small();
                while (v.length() > 1 && sm.width(v) > lw - 12 * s) v = v.substring(1);
                Draw.text(ctx, sm, v, lx + 6 * s, fy + (fh - sm.lineHeight) / 2f, WHITE);
            }
            case HUE -> {
                int col = m.color();
                label(ctx, st.name, lx, by + bh / 2, lw - 90 * s, mix(GREY, WHITE, 0.55f));
                String hex = String.format("#%06X", col & 0xFFFFFF);
                Fonts.Atlas sm = small();
                float sw = 28 * s, sx = bx + bw - 10 * s - sw, sy = by + (bh - 16 * s) / 2;
                Draw.text(ctx, sm, hex, sx - 8 * s - sm.width(hex), by + (bh - sm.lineHeight) / 2f, GREY);
                Draw.round(ctx, sx, sy, sw, 16 * s, 5 * s, col);
                boolean openNow = colorPanel.open && colorPanel.setting == st && colorPanel.module == m;
                Draw.outline(ctx, sx, sy, sw, 16 * s, 5 * s, s, openNow ? 0xCCFFFFFF : 0x30FFFFFF, openNow ? 0x88FFFFFF : 0x30FFFFFF);
            }
            default -> {
                String v = st.step < 1 ? String.format("%.1f", st.value) : String.valueOf(st.i());
                Fonts.Atlas sm = small();
                label(ctx, st.name, lx, by + 12 * s, lw - sm.width(v) - 10 * s, mix(GREY, WHITE, 0.55f));
                Draw.text(ctx, sm, v, lx + lw - sm.width(v), by + 12 * s - sm.lineHeight / 2f, WHITE);
                float t = (float) ((st.value - st.min) / (st.max - st.min));
                float sy = by + 28 * s;
                Draw.round(ctx, lx, sy, lw, 4 * s, 2 * s, DARK);
                Draw.round(ctx, lx, sy, Math.max(4 * s, lw * t), 4 * s, 2 * s, WHITE);
                float kh = animate("k" + key, dragging == st || inside(lx - 6 * s, sy - 8 * s, lw + 12 * s, 20 * s));
                Draw.circle(ctx, lx + lw * t, sy + 2 * s, (5 + 1.5f * kh) * s, WHITE);
            }
        }
    }

    private void chevronLeft(DrawContext ctx, float cx, float cy, float a, float wdt, int color) {
        Draw.line(ctx, cx + a * 0.45f, cy - a, cx - a * 0.55f, cy, wdt, color);
        Draw.line(ctx, cx - a * 0.55f, cy, cx + a * 0.45f, cy + a, wdt, color);
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int x = (a >>> shift) & 0xFF, y = (b >>> shift) & 0xFF;
            r |= ((int) (x + (y - x) * t) & 0xFF) << shift;
        }
        return r;
    }

    private void drag() {
        if (dragging == null) return;
        float t = Math.max(0, Math.min(1, (mx - dragX) / dragW));
        dragging.set(dragging.min + (dragging.max - dragging.min) * t);
    }

    // ================= мышь и клавиатура =================
    private void mouse(double mouseX, double mouseY) {
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
    }

    private void toggleOpen(Module m) {
        if (m == Modules.MENU && tab == 5) return;
        if (!expanded.remove(m.id)) expanded.add(m.id);
        typing = null;
    }

    private void switchTab(int t) {
        if (t != tab || searching()) listIn = 0;
        tab = t;
        search = "";
        scrollTarget = scroll = 0;
    }

    private Module bindModule;

    private static String keyLabel(int k) {
        if (k == -1) return "";
        if (k <= -100) return switch (-100 - k) { case 0 -> "ЛКМ"; case 1 -> "ПКМ"; case 2 -> "СКМ"; default -> "Мышь " + (-99 - k); };
        return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(k).getLocalizedText().getString();
    }

    private boolean onClick(double mouseX, double mouseY, int button) {
        if (closing) return true;
        mouse(mouseX, mouseY);
        if (bindModule != null) {
            if (button > 2) { bindModule.key = -100 - button; Config.save(); }
            bindModule = null;
            return true;
        }
        typing = null;
        searchFocus = holo && inside(searchX(), headY(), searchW(), headH());
        if (binding != null) {
            binding.value = Setting.mouse(button);
            binding = null;
            Config.save();
            return true;
        }
        if (colorPanel.click(mx, my, s, button)) return true;

        float cx = left() + RAIL / 2f * s;
        for (int i = 0; i < SIDE.length; i++) {
            float iy = railY(i), sz = 38 * s;
            if (!inside(cx - sz / 2, iy - sz / 2, sz, sz)) continue;
            String id = SIDE[i][0];
            if (id.equals("wardrobe")) {
                Config.save();
                MinecraftClient.getInstance().setScreen(new CosmeticsScreen());
            } else switchTab(Integer.parseInt(id));
            return true;
        }
        float ay = top() + (H - 40) * s, ar = 18 * s;
        if (inside(cx - ar, ay - ar, ar * 2, ar * 2)) {
            switchTab(5);
            return true;
        }

        float sx = searchX(), sy = headY();
        if (inside(sx, sy, searchW(), headH())) {
            if (searching() && mx > sx + searchW() - 36 * s) {
                search = "";
                listIn = 0;
            }
            return true;
        }

        if (my >= listTop() && my <= listBottom()) {
            if (tab == 3 && !searching()) {
                if (button == 0) clickConfigs();
                return true;
            }
            for (Card c : cards()) {
                if (!inside(c.x, c.y, c.w, c.h)) continue;
                Module m = c.m;
                float headH = CH * s;
                if (my < c.y + headH) {
                    boolean gear = hasSettings(m) && (m == Modules.MENU ? inside(c.x + c.w - 42 * s, c.y, 42 * s, headH)
                            : inside(c.x + c.w - 76 * s, c.y, 28 * s, headH));
                    if (button == 2 && m != Modules.MENU) {
                        bindModule = m;
                        return true;
                    }
                    if (button == 1 || button == 0 && gear) {
                        if (hasSettings(m)) toggleOpen(m);
                    } else if (button == 0 && m != Modules.MENU) {
                        m.enabled = !m.enabled;
                    }
                    Config.save();
                    return true;
                }
                if (button == 0 && c.ex > 0.5f) clickSetting(c);
                return true;
            }
        }
        return true;
    }

    private void clickSetting(Card c) {
        Module m = c.m;
        float ry = c.y + CH * s + 2 * s, ix = c.x + 10 * s, iw = c.w - 20 * s;
        for (Setting st : m.settings) {
            if (!st.shown()) continue;
            float rh = rowHeight(st) * s;
            if (inside(ix, ry, iw, rh)) {
                float lx = ix + 10 * s, lw = iw - 20 * s;
                switch (st.type) {
                    case BUTTON -> {
                        Config.save();
                        if (st.action != null) st.action.run();
                        return;
                    }
                    case TOGGLE -> st.value = st.on() ? 0 : 1;
                    case MODE -> {
                        int n = st.modes.length;
                        st.value = (st.i() + (mx < lx + lw / 2 ? n - 1 : 1)) % n;
                    }
                    case TEXT -> typing = st;
                    case BIND -> binding = st;
                    case HUE -> {
                        if (colorPanel.open && colorPanel.setting == st && colorPanel.module == m) colorPanel.close();
                        else colorPanel.open(m, st, colorX(), top());
                        return;
                    }
                    default -> {
                        dragging = st;
                        dragX = lx;
                        dragW = lw;
                        drag();
                    }
                }
                Config.save();
                return;
            }
            ry += rh;
        }
    }

    private boolean onScroll(double mouseX, double mouseY, double vertical) {
        mouse(mouseX, mouseY);
        if (inside(listX(), listTop(), listW() + 20 * s, listBottom() - listTop())) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) vertical * 60));
            return true;
        }
        return false;
    }

    private void onDrag(double mouseX, double mouseY) {
        mx = (float) (mouseX * MinecraftClient.getInstance().getWindow().getScaleFactor());
        my = (float) (mouseY * MinecraftClient.getInstance().getWindow().getScaleFactor());
        drag();
        colorPanel.dragTo(mx, my, s);
    }

    private void onRelease() {
        if (dragging != null) Config.save();
        dragging = null;
        colorPanel.release();
    }

    private boolean onChar(char chr) {
        if (chr < 32) return false;
        if (holo && typing == null && binding == null && !searchFocus) return false;
        if (typing != null) {
            if (typing.text.length() >= 32) return false;
            typing.text += chr;
            return true;
        }
        if (binding != null || search.length() >= 24) return false;
        if (search.isEmpty()) listIn = 0;
        search += chr; // печать без поля - поиск по всем функциям
        scrollTarget = scroll = 0;
        return true;
    }

    /** @return null - передать дальше (super.keyPressed) */
    private Boolean onKey(int keyCode) {
        if (holo && (keyCode == 257 || keyCode == 256) && searchFocus) {
            searchFocus = false;
            if (keyCode == 257) return true;
        }
        if (bindModule != null) {
            bindModule.key = keyCode == 256 || keyCode == 259 || keyCode == 261 ? -1 : keyCode;
            bindModule = null;
            Config.save();
            return true;
        }
        if (binding != null) {
            binding.value = keyCode == 256 || keyCode == 259 || keyCode == 261 ? -1 : keyCode;
            binding = null;
            Config.save();
            return true;
        }
        if (typing == CFG_NAME && keyCode == 257) {
            create();
            return true;
        }
        if (typing != null) {
            if (keyCode == 259 && !typing.text.isEmpty()) typing.text = typing.text.substring(0, typing.text.length() - 1);
            if (keyCode == 256 || keyCode == 257) typing = null;
            Config.save();
            return true;
        }
        if (keyCode == 259 && searching()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        if (keyCode == 256 && (searching() || colorPanel.open)) {
            if (colorPanel.open) colorPanel.close();
            else search = "";
            return true;
        }
        if (keyCode == 344) {
            close();
            return true;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        if (holo) return holoClick(click.button());
        return onClick(click.x(), click.y(), click.button());
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double deltaX, double deltaY) {
        if (holo) {
            float[] p = holoMouse();
            if (p != null) onDrag(p[0], p[1]);
            return true;
        }
        onDrag(click.x(), click.y());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (holo) {
            float[] p = holoMouse();
            if (p != null) onScroll(p[0], p[1], vertical);
            return true;
        }
        return onScroll(mouseX, mouseY, vertical) || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        onRelease();
        return true;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input) { return onChar((char) input.codepoint()); }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        Boolean r = onKey(input.key());
        return r != null ? r : super.keyPressed(input);
    }

    /** Указатель объёмного меню в координатах мыши экрана (а не пикселях). */
    private float[] holoMouse() {
        float[] p = Holo.pointer();
        if (p == null) return null;
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        return new float[]{(float) (p[0] / gs), (float) (p[1] / gs)};
    }

    /** Нажатие рукой: взмах и клик туда, куда смотрит игрок. */
    private boolean holoClick(int button) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && !closing) mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        float[] p = holoMouse();
        if (p == null) return true;
        return onClick(p[0], p[1], button);
    }

    @Override
    public void removed() {
        if (holo) {
            Holo.release();
            Holo.move(false);
        }
        holo = false;
        Holo.drawing = false;
        super.removed();
    }

    @Override
    public void close() {
        if (closing) return;
        Config.save();
        typing = null;
        binding = null;
        bindModule = null;
        dragging = null;
        closing = true;
    }
}
