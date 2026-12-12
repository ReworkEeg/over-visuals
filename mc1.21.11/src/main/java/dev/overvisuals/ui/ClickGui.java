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
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Меню в чёрно-белом стиле: слева разделы, справа список плашек "название - переключатель - стрелка".
 * ЛКМ по плашке - вкл/выкл, стрелка справа (или ПКМ) открывает рядом окошко с настройками.
 */
public class ClickGui extends Screen {
    private static int CARD = 0xFF141416, HOVER = 0xFF1D1D20, DARK = 0xFF2A2A2E;
    private static final int WHITE = 0xFFF5F5F5, GREY = 0xFF85858C, INK = 0xFF0A0A0B;

    private static void colors() {
        CARD = Theme.card();
        HOVER = Theme.hover();
        DARK = Theme.dark();
    }

    /** Окно, боковая панель, плашки и окошко настроек (в пикселях макета). */
    private static final float W = 720, H = 500, SB = 176, PH = 46, PGAP = 8, POP = 270, GAP = 12, ROW = 38;
    private static final String[] TITLES = {"Визуалы", "HUD", "Утилиты", "Конфиги"};

    private static int tab = 0;
    private static String search = "";
    private static Module selected, popModule;

    private final Map<String, Float> anim = new HashMap<>();
    private Setting dragging, typing, binding;
    /** Панель цвета справа от настроек (двигается мышью). */
    private final ColorPanel colorPanel = new ColorPanel();
    private float dragX, dragW;
    private float s, mx, my, pw, ph;
    private long last = System.nanoTime();
    private float dt;
    private float shown, shift, popK, listIn, colShift;
    private boolean closing;
    private static float scrollTarget, scroll, pScrollTarget, pScroll;
    /** Центр плашки (по Y), к которой привязано окошко настроек. */
    private float anchorY = -1;

    /** Для проверки на скриншотах: застывшая фаза анимации (0..1), -1 - выкл. */
    public static float DEBUG_FX = -1;

    public ClickGui() {
        super(Text.literal("Over Visuals"));
        GuiFx.reseed();
    }

    /** Для автоматических скриншотов: открыть панель цвета у выбранной функции. */
    public void debugColor(int preset) {
        if (popModule == null) return;
        for (Setting st : popModule.settings) if (st.type == Setting.Type.HUE) {
            layout();
            colorPanel.open(popModule, st, popX() + (POP + GAP) * s, popY());
            colShift = 1;
            layout();
            if (preset >= 0) colorPanel.pick(ColorPanel.PRESETS[preset]);
            return;
        }
    }

    /** Для автоматических скриншотов: поиск и открытые настройки. */
    public void debug(String query, int filter, String open) {
        search = query;
        tab = 0;
        selected = null;
        for (Module m : Modules.ALL) if (m.id.equals(open)) selected = m;
        if (selected != null) {
            popModule = selected;
            if (!search.isEmpty() || selected.tab() != tab) tab = selected.tab();
            popK = 1;
            shift = 1;
            int idx = 0;
            for (Module m : modules()) {
                if (m == selected) break;
                idx++;
            }
            scrollTarget = scroll = Math.max(0, idx * (PH + PGAP) - 120);
        }
        listIn = 1;
    }

    // ================= геометрия =================
    private float scale() {
        float w = MinecraftClient.getInstance().getWindow().getFramebufferWidth();
        float h = MinecraftClient.getInstance().getWindow().getFramebufferHeight();
        float extra = colorPanel != null && colorPanel.open ? GAP + ColorPanel.W : 0;
        float fit = Math.min(w / (W + GAP + POP + extra + 40), h / (H + 40));
        float want = h / 720f * Modules.MENU.f("menuScale") / 100f;
        return Math.max(0.35f, Math.min(want, fit));
    }

    private void layout() {
        s = scale();
        pw = MinecraftClient.getInstance().getWindow().getFramebufferWidth();
        ph = MinecraftClient.getInstance().getWindow().getFramebufferHeight();
    }

    private float left() { return Math.round((pw - W * s) / 2f - shift * (GAP + POP) / 2f * s - colShift * (GAP + ColorPanel.W) / 2f * s); }
    private float top() { return Math.round((ph - H * s) / 2f); }
    private float listX() { return left() + (SB + 22) * s; }
    private float listW() { return (W - SB - 44) * s; }
    private float listTop() { return top() + 74 * s; }
    private float listBottom() { return top() + (H - 16) * s; }

    private boolean searching() { return !search.isEmpty(); }

    private List<Module> modules() {
        List<Module> list = new ArrayList<>();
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

    private float maxScroll() {
        float area = (listBottom() - listTop()) / s;
        float content = tab == 3 && !searching() ? (profiles().size() + 2) * ROW : modules().size() * (PH + PGAP);
        return Math.max(0, content - area + 4);
    }

    private float animate(String key, boolean on) {
        float v = anim.getOrDefault(key, on ? 1f : 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 14f);
        anim.put(key, v);
        return v;
    }

    private boolean inside(float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private Fonts.Atlas font() { return Fonts.get(Math.round(14 * s)); }
    private Fonts.Atlas small() { return Fonts.get(Math.round(11 * s)); }

    private void label(DrawContext c, String str, float x, float cy, float maxW, int color) {
        Fonts.Atlas f = font();
        for (int px = Math.round(14 * s); px >= Math.round(11 * s) && f.width(str) > maxW; px--) f = Fonts.get(px);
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
        int a = (int) (0x8C * ease(shown));
        context.fill(0, 0, width, height, a << 24);
    }

    // ================= отрисовка =================
    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        LiquidGlass.newFrame();
        renderBackground(ctx, mouseX, mouseY, delta);
        int fx = Modules.MENU.i("anim");
        boolean fxOn = fx > 0 && (shown < 0.999f || closing || DEBUG_FX >= 0);
        if (fxOn) GuiFx.begin(ctx);
        colors();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        // окно плавно сдвигается влево, освобождая место окошку настроек
        shift += ((selected != null ? 1 : 0) - shift) * Math.min(1f, dt * 12);
        colShift += ((colorPanel.open && !colorPanel.moved ? 1 : 0) - colShift) * Math.min(1f, dt * 12);
        popK += ((selected != null ? 1 : 0) - popK) * Math.min(1f, dt * 14);
        if (selected != null) popModule = selected;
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
        Draw.begin(ctx);
        Draw.fade = ease(shown);
        float zoom = 0.9f + 0.1f * e;
        if (fxOn) { // окно рисуется целым, анимацию делают куски снимка
            zoom = 1;
            e = 1;
            Draw.fade = 1;
        }
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pw / 2f, ph / 2f + (1 - e) * 22 * s);
        ctx.getMatrices().scale(zoom, zoom);
        ctx.getMatrices().translate(-pw / 2f, -ph / 2f);
        float x = left(), y = top();
        shadow(ctx, x, y, W * s, H * s, 20 * s);
        Theme.window(ctx, x, y, W * s, H * s, 20 * s, s);

        sidebar(ctx, x, y);
        header(ctx, x, y);

        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 14);
        float top = listTop(), bottom = listBottom(), baseFade = Draw.fade;
        anchorY = -1;
        ctx.enableScissor((int) (x + SB * s), (int) top - 2, (int) (x + W * s), (int) bottom);
        if (tab == 3 && !searching()) configs(ctx, top, bottom, baseFade);
        else plates(ctx, top, bottom, baseFade);
        ctx.disableScissor();
        Draw.fade = baseFade;
        // мягкое затухание списка у верхнего и нижнего края
        if (maxScroll() > 0) {
            float trackH = bottom - top, barH = Math.max(24 * s, trackH * trackH / (trackH + maxScroll() * s));
            float barY = top + (trackH - barH) * (scroll / maxScroll());
            Draw.round(ctx, x + (W - 10) * s, barY, 3 * s, barH, 1.5f * s, 0x40F5F5F5);
        }

        if (popK > 0.01f && popModule != null) popup(ctx, baseFade);
        if (colorPanel.open && (selected == null || selected != colorPanel.module)) colorPanel.close();
        if (colorPanel.open) colorPanel.anchor(popX() + (POP + GAP) * s, popY());
        if (colorPanel.open) colorPanel.render(ctx, s, mx, my, dt, pw, ph, font(), Fonts.get(Math.round(12 * s)));
        ctx.getMatrices().popMatrix();
        if (fxOn) {
            float wx = left(), wy = top(), wr = wx + W * s, wb = wy + H * s;
            if (popK > 0.01f && popModule != null) { wr = Math.max(wr, popX() + POP * s); wb = Math.max(wb, popY() + popH()); wy = Math.min(wy, popY()); }
            float t = 1 - shown;
            if (!closing) t = t * t;
            if (DEBUG_FX >= 0) t = DEBUG_FX; // при открытии куски подлетают и плавно встают на место
            GuiFx.end(ctx, fx, t, wx - 2, wy - 2, wr - wx + 4, wb - wy + 4);
        }
        Draw.end(ctx);
        Draw.fade = 1f;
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

    /** Пункты боковой панели: {id, подпись, иконка}. */
    private static final String[][] SIDE = {
            {"0", "Визуалы", "eye"}, {"1", "HUD", "hud"}, {"2", "Утилиты", "grid"},
            {"wardrobe", "Гардероб", "shirt"}, {"3", "Конфиги", "folder"}, {"menu", "Настройки меню", "sliders"}};

    private float sideY(int i) { return top() + (i < 3 ? 96 + i * 40 : 240 + (i - 3) * 40) * s; }

    private void sidebar(DrawContext ctx, float x, float y) {
        Draw.round(ctx, x + SB * s, y + 18 * s, s, (H - 36) * s, 0.5f * s, Draw.alpha(WHITE, 0.06f));
        // логотип
        float lx = x + 36 * s, ly = y + 40 * s;
        Draw.circle(ctx, lx, ly, 15 * s, WHITE);
        Hud.logo(ctx, lx, ly, 7 * s, s, INK);
        Fonts.Atlas big = Fonts.get(Math.round(16 * s)), f10 = Fonts.get(Math.round(10 * s));
        Draw.text(ctx, big, "Over Visuals", x + 58 * s, ly - big.lineHeight / 2f - 6 * s, WHITE);
        Draw.text(ctx, f10, "версия 75", x + 58 * s, ly + 4 * s, GREY);

        Draw.text(ctx, f10, "ФУНКЦИИ", x + 24 * s, y + 80 * s, Draw.alpha(GREY, 0.7f));
        Draw.text(ctx, f10, "ДОПОЛНИТЕЛЬНО", x + 24 * s, y + 224 * s, Draw.alpha(GREY, 0.7f));
        for (int i = 0; i < SIDE.length; i++) {
            float iy = sideY(i), ix = x + 14 * s, iw = (SB - 28) * s, ih = 34 * s;
            boolean active = !searching() && (SIDE[i][0].equals(String.valueOf(tab)) && selected != Modules.MENU
                    || SIDE[i][0].equals("menu") && selected == Modules.MENU);
            float h = animate("side" + i, inside(ix, iy, iw, ih));
            float a = animate("sideA" + i, active);
            if (h > 0.01f) Draw.round(ctx, ix, iy, iw, ih, 10 * s, Draw.alpha(HOVER, h));
            if (a > 0.01f) Draw.round(ctx, ix + (1 - a) * iw * 0.5f, iy, iw * a, ih, 10 * s, Draw.alpha(WHITE, a));
            int ink = mix(mix(GREY, WHITE, h), INK, a);
            int fill = mix(0xFF0B0B0C, WHITE, a);
            icon(ctx, SIDE[i][2], ix + 20 * s, iy + ih / 2, 0.6f * s, ink, fill);
            label(ctx, SIDE[i][1], ix + 40 * s, iy + ih / 2, iw - 46 * s, ink);
        }

        // игрок внизу
        MinecraftClient mc = MinecraftClient.getInstance();
        float cy = y + (H - 40) * s;
        Draw.round(ctx, x + 14 * s, cy - 23 * s, (SB - 28) * s, 46 * s, 12 * s, CARD);
        if (mc.player != null) {
            Draw.face(ctx, dev.overvisuals.Compat.skin(mc.player), x + 38 * s, cy, 13 * s);
            label(ctx, mc.player.getName().getString(), x + 60 * s, cy - 7 * s, (SB - 80) * s, WHITE);
        }
        String uid = System.getProperty("ov.uid", "");
        Draw.text(ctx, f10, uid.isEmpty() ? "в сети" : "UID " + uid, x + 60 * s, cy + 2 * s, GREY);
    }

    private float searchW() { return 220 * s; }
    private float searchX() { return left() + (W - 22) * s - searchW(); }

    private void header(DrawContext ctx, float x, float y) {
        String title = searching() ? "Поиск" : selected == Modules.MENU ? TITLES[tab] : TITLES[tab];
        Fonts.Atlas big = Fonts.get(Math.round(21 * s));
        float ty = y + 38 * s;
        Draw.text(ctx, big, title, listX(), ty - big.lineHeight / 2f, WHITE);
        if (tab != 3 || searching()) {
            List<Module> list = modules();
            int on = 0;
            for (Module m : list) if (m.enabled) on++;
            String count = on + " из " + list.size() + " включено";
            Draw.text(ctx, small(), count, listX() + big.width(title) + 12 * s, ty - small().lineHeight / 2f + 2 * s, GREY);
        }

        float sx = searchX(), sh = 32 * s, sy = ty - sh / 2, sw = searchW();
        float h = animate("search", inside(sx, sy, sw, sh) || searching());
        Draw.round(ctx, sx, sy, sw, sh, sh / 2, mix(CARD, HOVER, h));
        if (searching()) Draw.outline(ctx, sx, sy, sw, sh, sh / 2, s, Draw.alpha(WHITE, 0.35f), Draw.alpha(WHITE, 0.15f));
        // лупа
        float lx = sx + 18 * s, lcy = sy + sh / 2 - 1.5f * s;
        Draw.circle(ctx, lx, lcy, 5.5f * s, GREY);
        Draw.circle(ctx, lx, lcy, 3.9f * s, mix(CARD, HOVER, h));
        Draw.line(ctx, lx + 3.6f * s, lcy + 3.6f * s, lx + 7.5f * s, lcy + 7.5f * s, 1.9f * s, GREY);
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0 && typing == null && binding == null;
        String v = searching() ? search + (caret ? "|" : "") : "Поиск";
        while (v.length() > 1 && font().width(v) > sw - 64 * s) v = v.substring(1);
        text(ctx, v, sx + 32 * s, sy + sh / 2, searching() ? WHITE : GREY);
        if (searching()) { // крестик очистки
            float cx = sx + sw - 16 * s, cy = sy + sh / 2;
            Draw.line(ctx, cx - 4 * s, cy - 4 * s, cx + 4 * s, cy + 4 * s, 1.6f * s, GREY);
            Draw.line(ctx, cx - 4 * s, cy + 4 * s, cx + 4 * s, cy - 4 * s, 1.6f * s, GREY);
        }
    }

    /** Координаты плашки номер i: {x, y, w, h}. */
    private float[] plate(int i) {
        return new float[]{listX(), listTop() + i * (PH + PGAP) * s - scroll * s, listW() - 6 * s, PH * s};
    }

    private boolean hasSettings(Module m) { return m.settings.stream().anyMatch(Setting::shown); }

    private void plates(DrawContext ctx, float top, float bottom, float baseFade) {
        List<Module> list = modules();
        if (list.isEmpty()) {
            String msg = "Ничего не найдено";
            text(ctx, msg, listX() + (listW() - font().width(msg)) / 2, top + 80 * s, GREY);
            return;
        }
        boolean overPopup = popK > 0.5f && inside(popX(), popY(), POP * s, popH());
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            float[] r = plate(i);
            float rx = r[0], ry = r[1], rw = r[2], rh = r[3];
            if (m == selected) anchorY = ry + rh / 2;
            if (ry > bottom || ry + rh < top) continue;
            // появление: плашки по очереди выезжают снизу
            float in = Math.max(0, Math.min(1, listIn * 4.5f - i * 0.22f));
            float ein = ease(in);
            ry += (1 - ein) * 14 * s;
            Draw.fade = baseFade * ein;
            boolean hover = !overPopup && inside(rx, ry, rw, rh) && my >= top && my <= bottom;
            float h = animate("h" + m.id, hover);
            float on = animate("o" + m.id, m.enabled);
            float sel = animate("s" + m.id, m == selected);
            Draw.round(ctx, rx, ry, rw, rh, 13 * s, mix(mix(CARD, HOVER, h), mix(CARD, 0xFF232327, 0.6f), sel));
            if (sel > 0.01f)
                Draw.outline(ctx, rx, ry, rw, rh, 13 * s, 1.1f * s, Draw.alpha(WHITE, 0.45f * sel), Draw.alpha(WHITE, 0.2f * sel));

            // точка состояния и название
            float cy = ry + rh / 2;
            Draw.circle(ctx, rx + 20 * s, cy, (2.6f + 1.4f * on) * s, mix(0xFF3A3A40, WHITE, on));
            if (on > 0.01f) Draw.circle(ctx, rx + 20 * s, cy, 8 * s * on, Draw.alpha(WHITE, 0.08f * on));
            boolean st = hasSettings(m);
            float right = rx + rw - (st ? 46 : 14) * s;
            label(ctx, m.name, rx + 36 * s, cy, right - 50 * s - (rx + 36 * s), mix(GREY, WHITE, 0.35f + 0.65f * Math.max(on, h * 0.6f)));
            if (h > 0.01f) {
                String d = ModuleInfo.desc(m);
                Fonts.Atlas sm = small();
                float nameEnd = rx + 36 * s + font().width(m.name) + 14 * s, room = right - 50 * s - nameEnd;
                if (room > 60 * s) {
                    while (d.length() > 1 && sm.width(d + "…") > room) d = d.substring(0, d.length() - 1);
                    if (!d.equals(ModuleInfo.desc(m))) d = d.stripTrailing() + "…";
                    Draw.text(ctx, sm, d, nameEnd, cy - sm.lineHeight / 2f, Draw.alpha(GREY, h * 0.9f));
                }
            }

            // переключатель и стрелка настроек справа от него
            toggle(ctx, right - 40 * s, cy - 10 * s, on);
            if (st) {
                float bx = rx + rw - 38 * s, by = cy - 14 * s;
                float bh = animate("g" + m.id, !overPopup && inside(bx, by, 28 * s, 28 * s));
                Draw.round(ctx, bx, by, 28 * s, 28 * s, 9 * s, mix(mix(Draw.alpha(WHITE, 0f), Draw.alpha(WHITE, 0.08f), bh), WHITE, sel));
                chevron(ctx, bx + 14 * s, cy, 4 * s, 1.8f * s, mix(mix(GREY, WHITE, Math.max(bh, h * 0.5f)), INK, sel));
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
    private void icon(DrawContext ctx, String kind, float cx, float cy, float k, int ink, int fill) {
        switch (kind) {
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
        float w = 36 * s, h = 20 * s;
        Draw.round(ctx, x, y, w, h, h / 2, mix(DARK, WHITE, on));
        Draw.circle(ctx, x + h / 2 + (w - h) * on, y + h / 2, 7 * s, mix(0xFF9A9AA0, INK, on));
    }

    // ================= окошко настроек =================
    private static float rowHeight(Setting st) {
        if (!st.shown()) return 0;
        return st.type == Setting.Type.TOGGLE ? 32 : st.type == Setting.Type.BUTTON ? 40 : st.type == Setting.Type.MODE ? 56 : 48;
    }

    private float popContent() {
        float h = 0;
        for (Setting st : popModule.settings) h += rowHeight(st);
        return h + 10;
    }

    private float popX() { return left() + (W + GAP) * s - (1 - popK) * 16 * s; }

    private float popH() { return Math.min(60 + popContent(), H) * s; }

    private float popMax() { return Math.max(0, 60 + popContent() - H); }

    private float popY() {
        float h = popH(), y = top();
        float anchor = anchorY;
        if (popModule == Modules.MENU) anchor = sideY(5) + 17 * s;
        if (anchor < 0) return y;
        return Math.max(y, Math.min(y + H * s - h, anchor - 30 * s));
    }

    private void popup(DrawContext ctx, float baseFade) {
        float x = popX(), y = popY(), w = POP * s, hgt = popH();
        pScrollTarget = Math.max(0, Math.min(popMax(), pScrollTarget));
        pScroll += (pScrollTarget - pScroll) * Math.min(1f, dt * 14);
        Draw.fade = baseFade * ease(popK);
        shadow(ctx, x, y, w, hgt, 16 * s);
        Theme.window(ctx, x, y, w, hgt, 16 * s, s);
        // указатель на плашку
        float anchor = popModule == Modules.MENU ? -1 : anchorY;
        if (anchor > y + 14 * s && anchor < y + hgt - 14 * s && selected != Modules.MENU) {
            Draw.poly(ctx, new float[]{x + 1, x - 7 * s, x + 1}, new float[]{anchor - 8 * s, anchor, anchor + 8 * s},
                    Theme.glass() ? 0x50FFFFFF : 0xFF2C2C31);
        }
        Fonts.Atlas big = Fonts.get(Math.round(16 * s));
        Draw.text(ctx, big, popModule.name, x + 18 * s, y + 28 * s - big.lineHeight / 2f, WHITE);
        float cx = x + w - 24 * s, cy = y + 28 * s;
        boolean hx = inside(cx - 12 * s, cy - 12 * s, 24 * s, 24 * s);
        Draw.round(ctx, cx - 12 * s, cy - 12 * s, 24 * s, 24 * s, 8 * s, Draw.alpha(WHITE, hx ? 0.1f : 0f));
        Draw.line(ctx, cx - 4.5f * s, cy - 4.5f * s, cx + 4.5f * s, cy + 4.5f * s, 1.7f * s, hx ? WHITE : GREY);
        Draw.line(ctx, cx - 4.5f * s, cy + 4.5f * s, cx + 4.5f * s, cy - 4.5f * s, 1.7f * s, hx ? WHITE : GREY);
        Draw.round(ctx, x + 18 * s, y + 48 * s, w - 36 * s, s, 0.5f * s, Draw.alpha(WHITE, 0.07f));

        float top = y + 54 * s, bottom = y + hgt - 4 * s;
        float base = Draw.fade;
        ctx.enableScissor((int) x, (int) top, (int) (x + w), (int) bottom);
        float ry = top + 2 * s - pScroll * s;
        for (Setting st : popModule.settings) {
            if (!st.shown()) continue;
            float rh = rowHeight(st) * s;
            if (ry + rh >= top && ry <= bottom) setting(ctx, st, x + 18 * s, ry, w - 36 * s);
            ry += rh;
        }
        ctx.disableScissor();
        Draw.fade = base;
        if (popMax() > 0) {
            float trackH = bottom - top, barH = Math.max(20 * s, trackH * trackH / (trackH + popMax() * s));
            float barY = top + (trackH - barH) * (pScroll / popMax());
            Draw.round(ctx, x + w - 7 * s, barY, 2.5f * s, barH, 1.2f * s, 0x40F5F5F5);
        }
        Draw.fade = baseFade;
    }

    private void setting(DrawContext ctx, Setting st, float ix, float ry, float iw) {
        String key = popModule.id + st.id;
        if (st.type != Setting.Type.BUTTON) {
            float room = switch (st.type) {
                case TOGGLE -> iw - 46 * s;
                case HUE -> iw - 60 * s;
                case SLIDER -> iw - font().width(st.step < 1 ? String.format("%.1f", st.value) : String.valueOf(st.i())) - 10 * s;
                default -> iw;
            };
            label(ctx, st.name, ix, ry + (st.type == Setting.Type.TOGGLE ? 15 : 11) * s, room, mix(GREY, WHITE, 0.45f));
        }
        switch (st.type) {
            case BUTTON -> {
                boolean hov = inside(ix, ry + 4 * s, iw, 30 * s);
                float h = animate("b" + key, hov);
                Draw.round(ctx, ix, ry + 4 * s, iw, 30 * s, 10 * s, mix(Draw.alpha(WHITE, 0.9f), WHITE, h));
                text(ctx, st.name, ix + (iw - font().width(st.name)) / 2, ry + 19 * s, INK);
            }
            case TOGGLE -> toggle(ctx, ix + iw - 36 * s, ry + 5 * s, animate(key, st.on()));
            case MODE -> {
                float by = ry + 22 * s, bh = 22 * s;
                Draw.round(ctx, ix, by, iw, bh, 8 * s, CARD);
                String v = st.modes[st.i()];
                label(ctx, v, ix + (iw - Math.min(font().width(v), iw - 50 * s)) / 2, by + bh / 2, iw - 50 * s, WHITE);
                boolean hl = inside(ix, by, iw / 2, bh), hr = inside(ix + iw / 2, by, iw / 2, bh);
                chevronLeft(ctx, ix + 13 * s, by + bh / 2, 3.4f * s, 1.6f * s, hl ? WHITE : GREY);
                chevron(ctx, ix + iw - 13 * s, by + bh / 2, 3.4f * s, 1.6f * s, hr ? WHITE : GREY);
                // точки-индикаторы позиции
                int n = st.modes.length;
                if (n <= 12) {
                    float dw = 4 * s, total = n * dw + (n - 1) * 3 * s, dx = ix + (iw - total) / 2;
                    for (int k = 0; k < n; k++)
                        Draw.round(ctx, dx + k * (dw + 3 * s), by + bh + 3 * s, dw, 1.6f * s, 0.8f * s,
                                k == st.i() ? WHITE : Draw.alpha(WHITE, 0.15f));
                }
            }
            case BIND -> {
                boolean wait = binding == st;
                Draw.round(ctx, ix, ry + 22 * s, iw, 22 * s, 8 * s, wait ? HOVER : CARD);
                String v = wait ? "Нажмите клавишу... (Esc - убрать)" : st.keyName();
                while (v.length() > 1 && font().width(v) > iw - 16 * s) v = v.substring(0, v.length() - 1);
                text(ctx, v, ix + (iw - font().width(v)) / 2, ry + 33 * s, wait ? GREY : WHITE);
            }
            case TEXT -> {
                Draw.round(ctx, ix, ry + 22 * s, iw, 22 * s, 8 * s, typing == st ? HOVER : CARD);
                if (typing == st) Draw.outline(ctx, ix, ry + 22 * s, iw, 22 * s, 8 * s, s, Draw.alpha(WHITE, 0.35f), Draw.alpha(WHITE, 0.2f));
                String v = st.text + (typing == st && (System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "");
                while (v.length() > 1 && font().width(v) > iw - 16 * s) v = v.substring(1);
                text(ctx, v, ix + 8 * s, ry + 33 * s, WHITE);
            }
            case HUE -> {
                // цвет выбирается в отдельном окне с квадратиками
                int col = popModule.color();
                float sy = ry + 24 * s, bh = 18 * s;
                boolean hv = inside(ix - 6 * s, ry, iw + 12 * s, rowHeight(st) * s) || colorPanel.open && colorPanel.setting == st;
                float kh = animate("k" + key, hv);
                Draw.round(ctx, ix, sy, iw, bh, 7 * s, mix(CARD, HOVER, kh));
                Draw.round(ctx, ix + 3 * s, sy + 3 * s, 34 * s, bh - 6 * s, 5 * s, col);
                Draw.outline(ctx, ix + 3 * s, sy + 3 * s, 34 * s, bh - 6 * s, 5 * s, s, 0x30FFFFFF, 0x30FFFFFF);
                String hex = String.format("#%06X", col & 0xFFFFFF);
                text(ctx, hex, ix + 46 * s, sy + bh / 2, mix(GREY, WHITE, 0.6f));
                String open = colorPanel.open && colorPanel.setting == st ? "Открыто  >" : "Выбрать цвет";
                text(ctx, open, ix + iw - font().width(open) - 8 * s, sy + bh / 2, mix(GREY, WHITE, 0.3f + 0.7f * kh));
            }
            default -> {
                String v = st.step < 1 ? String.format("%.1f", st.value) : String.valueOf(st.i());
                text(ctx, v, ix + iw - font().width(v), ry + 11 * s, WHITE);
                float t = (float) ((st.value - st.min) / (st.max - st.min));
                float sy = ry + 30 * s;
                if (st.type == Setting.Type.HUE) {
                    int n = 36;
                    for (int k = 0; k < n; k++) {
                        int col = java.awt.Color.HSBtoRGB(k / (float) n, 0.8f, 1f);
                        Draw.round(ctx, ix + iw * k / n, sy, iw / n + s, 5 * s, k == 0 || k == n - 1 ? 2.5f * s : 0.5f, col);
                    }
                } else {
                    Draw.round(ctx, ix, sy, iw, 5 * s, 2.5f * s, DARK);
                    Draw.round(ctx, ix, sy, Math.max(5 * s, iw * t), 5 * s, 2.5f * s, WHITE);
                }
                float kh = animate("k" + key, dragging == st || inside(ix - 6 * s, sy - 8 * s, iw + 12 * s, 20 * s));
                Draw.circle(ctx, ix + iw * t, sy + 2.5f * s, (6.5f + 1.5f * kh) * s, WHITE);
                Draw.circle(ctx, ix + iw * t, sy + 2.5f * s, 2.4f * s, INK);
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
    /** Координаты мыши в пикселях с учётом анимации масштаба окна. */
    private void mouse(double mouseX, double mouseY) {
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
    }

    private void open(Module m) {
        if (selected == m) {
            selected = null;
            return;
        }
        if (selected != null) popK = Math.min(popK, 0.4f); // окошко "перепрыгивает" к новой плашке
        selected = m;
        pScrollTarget = pScroll = 0;
        typing = null;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click$, boolean doubled$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        if (closing) return true;
        mouse(mouseX, mouseY);
        typing = null;
        if (binding != null) {
            binding.value = Setting.mouse(button);
            binding = null;
            Config.save();
            return true;
        }

        if (colorPanel.click(mx, my, s, button)) return true;
        // окошко настроек
        if (selected != null && popK > 0.5f && inside(popX(), popY(), POP * s, popH())) {
            if (button == 0) clickPopup();
            return true;
        }

        for (int i = 0; i < SIDE.length; i++) {
            if (!inside(left() + 14 * s, sideY(i), (SB - 28) * s, 34 * s)) continue;
            String id = SIDE[i][0];
            switch (id) {
                case "wardrobe" -> {
                    Config.save();
                    MinecraftClient.getInstance().setScreen(new CosmeticsScreen());
                }
                case "menu" -> open(Modules.MENU);
                default -> {
                    int t = Integer.parseInt(id);
                    if (t != tab || searching()) listIn = 0;
                    tab = t;
                    selected = null;
                    search = "";
                    scrollTarget = scroll = 0;
                }
            }
            return true;
        }

        float sx = searchX(), sy = top() + 38 * s - 16 * s;
        if (inside(sx, sy, searchW(), 32 * s)) {
            if (searching() && mx > sx + searchW() - 30 * s) {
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
            List<Module> list = modules();
            for (int i = 0; i < list.size(); i++) {
                float[] r = plate(i);
                if (!inside(r[0], r[1], r[2], r[3])) continue;
                Module m = list.get(i);
                boolean arrow = inside(r[0] + r[2] - 42 * s, r[1], 42 * s, r[3]);
                if (button == 1 || button == 0 && arrow) {
                    if (hasSettings(m)) open(m);
                } else if (button == 0) {
                    m.enabled = !m.enabled;
                }
                Config.save();
                return true;
            }
        }
        if (selected != null && button == 0) selected = null; // клик мимо - закрыть настройки
        return true;
    }

    private void clickPopup() {
        float x = popX(), y = popY(), w = POP * s;
        float cx = x + w - 24 * s, cy = y + 28 * s;
        if (inside(cx - 12 * s, cy - 12 * s, 24 * s, 24 * s)) {
            selected = null;
            return;
        }
        float top = y + 54 * s, bottom = y + popH();
        if (my < top || my > bottom) return;
        float ry = top + 2 * s - pScroll * s, ix = x + 18 * s, iw = w - 36 * s;
        for (Setting st : popModule.settings) {
            if (!st.shown()) continue;
            if (inside(ix - 8 * s, ry, iw + 16 * s, rowHeight(st) * s)) {
                switch (st.type) {
                    case BUTTON -> {
                        Config.save();
                        if (st.action != null) st.action.run();
                        return;
                    }
                    case TOGGLE -> st.value = st.on() ? 0 : 1;
                    case MODE -> {
                        int n = st.modes.length;
                        st.value = (st.i() + (mx < ix + iw / 2 ? n - 1 : 1)) % n;
                    }
                    case TEXT -> typing = st;
                    case BIND -> binding = st;
                    case HUE -> {
                        colorPanel.open(popModule, st, popX() + (POP + GAP) * s, popY());
                        return;
                    }
                    default -> {
                        dragging = st;
                        dragX = ix;
                        dragW = iw;
                        drag();
                    }
                }
                Config.save();
                return;
            }
            ry += rowHeight(st) * s;
        }
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click$, double deltaX, double deltaY) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        mx = (float) (mouseX * MinecraftClient.getInstance().getWindow().getScaleFactor());
        my = (float) (mouseY * MinecraftClient.getInstance().getWindow().getScaleFactor());
        drag();
        colorPanel.dragTo(mx, my, s);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        mouse(mouseX, mouseY);
        if (selected != null && inside(popX(), popY(), POP * s, popH())) {
            pScrollTarget = Math.max(0, Math.min(popMax(), pScrollTarget - (float) vertical * 40));
            return true;
        }
        if (inside(listX(), listTop(), listW() + 20 * s, listBottom() - listTop())) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) vertical * 60));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        if (dragging != null) Config.save();
        dragging = null;
        colorPanel.release();
        return true;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input$) {
        char chr = (char) input$.codepoint();
        int modifiers = input$.modifiers();
        if (chr < 32) return false;
        if (typing != null) {
            if (typing.text.length() >= 32) return false;
            typing.text += chr;
            return true;
        }
        if (binding != null || search.length() >= 24) return false;
        if (search.isEmpty()) listIn = 0;
        search += chr; // печать без поля - поиск по всем функциям
        selected = null;
        scrollTarget = scroll = 0;
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input$) {
        int keyCode = input$.key(), scanCode = input$.scancode(), modifiers = input$.modifiers();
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
            return true;
        }
        if (keyCode == 259 && searching()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        if (keyCode == 256 && (searching() || selected != null)) { // Esc: сначала закрыть настройки / очистить поиск
            if (selected != null) selected = null;
            else search = "";
            return true;
        }
        if (keyCode == 344) {
            close();
            return true;
        }
        return super.keyPressed(input$);
    }

    @Override
    public void close() {
        if (closing) return;
        Config.save();
        typing = null;
        binding = null;
        dragging = null;
        closing = true;
    }
}
