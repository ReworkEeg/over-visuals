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
 * Основное меню «Deck» - три панели, как в настольных приложениях.
 * Слева: логотип, поиск, разделы со счётчиками, инструменты и профиль (настройки меню).
 * Справа: функции плитками со скруглёнными углами и галочкой. ЛКМ - вкл/выкл,
 * ПКМ - параметры под плиткой, СКМ - клавиша.
 */
public class DeckGui extends Screen {
    private static final float W = 780, H = 470, SIDE = 184, HEAD = 58, ROWH = 40, ROW = 26;
    private static final String[] CATS = {"Визуалы", "Игрок", "HUD", "Утилиты", "Включённые", "Избранное"};
    private static final String[] ICONS = {"eye", "player", "hud", "grid", "power", "star"};
    private static final int[] TABS = {0, 4, 1, 2, -2, -3};
    private static final String[][] ACTIONS = {{"configs", "Конфиги", "folder"}, {"wardrobe", "Гардероб", "shirt"},
            {"hudedit", "Редактор HUD", "hud"}, {"restart", "Начать сначала", "back"}};

    private static final int BG_TOP = 0xF6121218, BG_BOT = 0xF60B0B0F, TXT = 0xFFF2F2F5, LINE = 0x12FFFFFF;
    /** Фон карточек: в стиле Liquid Glass - полупрозрачное стекло. */
    private static int CARD = 0xFF15151B;
    private static int INS = 0xFF121215;

    private static int cat;
    private static String search = "";
    private static final java.util.Set<Module> open = new java.util.HashSet<>();

    private final Map<String, Float> anim = new HashMap<>();
    private final Map<Module, Long> flash = new HashMap<>();
    private final Map<Setting, Boolean> modeOpen = new HashMap<>();
    private float u, mx, my, dt, shown, sw, sh, wx, wy;
    private float scroll, scrollTo, cfgScroll;
    private long last = System.nanoTime();
    private boolean closing, searchFocus, menuOpen;
    private int view;
    private Module bindModule;
    private Setting binding, typing, dragging;
    private float dragX, dragW, dragY, dragH;
    /** Что тянут: 0 - ползунок, 1 - квадрат насыщенность/яркость, 2 - полоса оттенка. */
    private int dragKind;
    private Module dragModule, hexModule;
    private Setting hexEdit, reveal;
    private String hexText = "";
    private final Map<Setting, float[]> hsv = new HashMap<>();
    private String tip = "";
    private DrawContext ctx;
    private final List<Object[]> hits = new ArrayList<>();

    /** Для автоматических скриншотов: застывший кадр анимации открытия (0..1), -1 - выключено. */
    public static float DEBUG_FX = -1;

    public DeckGui() {
        super(Text.literal("Over Visuals"));
        GuiFx.reseed();
        search = "";
        OverUi.sound(1.2f, 0.35f);
    }

    // ================= основа =================
    private static float ease(float t) { return 1 - (float) Math.pow(1 - Math.max(0, Math.min(1, t)), 3); }

    private float animate(String k, boolean on, float speed) {
        float v = anim.getOrDefault(k, on ? 1f : 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * speed);
        anim.put(k, v);
        return v;
    }

    private float animate(String k, boolean on) { return animate(k, on, 14); }

    private float approach(String k, float target, float speed) {
        float v = anim.getOrDefault(k, target);
        v += (target - v) * Math.min(1f, dt * speed);
        anim.put(k, v);
        return v;
    }

    private static int mix(int a, int b, float t) { return Draw.lerpColor(a, b, Math.max(0, Math.min(1, t))); }

    private static int acc() { return Modules.MENU.f("sat") > 8 ? Theme.accent() | 0xFF000000 : 0xFFE9E9EE; }

    /** Второй цвет перелива: акцент со сдвигом оттенка (для серого - холодный голубой). */
    private static int acc2() {
        int a = acc();
        float[] hsb = java.awt.Color.RGBtoHSB(a >> 16 & 255, a >> 8 & 255, a & 255, null);
        if (hsb[1] < 0.1f) return 0xFF8FA8FF;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hsb[0] + 0.1f, hsb[1], hsb[2]);
    }

    /** Цвет текста на заливке акцентом: на светлом акценте - тёмный. */
    private static int onAcc() {
        int a = acc();
        float l = ((a >> 16 & 255) * 0.3f + (a >> 8 & 255) * 0.59f + (a & 255) * 0.11f) / 255f;
        return l > 0.62f ? 0xFF101014 : 0xFFFFFFFF;
    }

    private boolean hit(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    private Fonts.Atlas font(float s) { return Fonts.get(Math.max(6, Math.round(s * u))); }

    private float fW(float s, String t) { return font(s).width(dev.overvisuals.core.Lang.t(t)) / u; }

    private float fH(float s) { return font(s).lineHeight / u; }

    private void rect(float x, float y, float w, float h, float r, int c) {
        if ((c >>> 24) == 0 || w <= 0 || h <= 0) return;
        Draw.round(ctx, x * u, y * u, w * u, h * u, Math.min(r, Math.min(w, h) / 2f) * u, c);
    }

    private void grad(float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        Draw.gradient(ctx, x * u, y * u, w * u, h * u, Math.min(r, Math.min(w, h) / 2f) * u, top, bottom);
    }

    private void outline(float x, float y, float w, float h, float r, float lw, int c) {
        if ((c >>> 24) == 0) return;
        Draw.outline(ctx, x * u, y * u, w * u, h * u, Math.min(r, Math.min(w, h) / 2f) * u, Math.max(1f, lw * u), c, c);
    }

    private void text(float s, String t, float x, float y, int c) { Draw.text(ctx, font(s), dev.overvisuals.core.Lang.t(t), x * u, y * u, c); }

    private void textMid(float s, String t, float x, float y, float h, int c) { text(s, t, x, y + (h - fH(s)) / 2f, c); }

    private String fit(float s, String t, float w) {
        t = dev.overvisuals.core.Lang.t(t);
        if (fW(s, t) <= w) return t;
        while (t.length() > 1 && fW(s, t + "...") > w) t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    private List<String> wrap(float s, String t, float w, int lines) {
        List<String> out = new ArrayList<>();
        if (t == null || t.isBlank()) return out;
        String cur = "";
        for (String word : t.split(" ")) {
            String next = cur.isEmpty() ? word : cur + " " + word;
            if (fW(s, next) > w && !cur.isEmpty()) {
                out.add(cur);
                cur = word;
                if (out.size() == lines) break;
            } else cur = next;
        }
        if (out.size() < lines && !cur.isEmpty()) out.add(cur);
        else if (out.size() == lines && !cur.isEmpty()) out.set(lines - 1, fit(s, out.get(lines - 1) + " " + cur, w));
        return out;
    }

    private void scissor(float x, float y, float w, float h) {
        ctx.enableScissor((int) (x * u), (int) (y * u), (int) Math.ceil((x + w) * u), (int) Math.ceil((y + h) * u));
    }

    private void layout() {
        MinecraftClient mc = MinecraftClient.getInstance();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        u = Math.max(0.8f, fh / 560f) * Modules.MENU.f("menuScale") / 100f;
        if ((W + 30) * u > fw) u = fw / (W + 30);
        if ((H + 30) * u > fh) u = fh / (H + 30);
        sw = fw / u;
        sh = fh / u;
        wx = (sw - W) / 2f;
        wy = (sh - H) / 2f;
    }

    private void mouse(double mouseX, double mouseY) {
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs / u);
        my = (float) (mouseY * gs / u);
    }

    private static boolean matches(Module m, String q) {
        return q.isEmpty() || m.name.toLowerCase(Locale.ROOT).replace(" ", "").contains(q.replace(" ", ""));
    }

    /** Функции раздела (или всего клиента при поиске), по алфавиту. */
    private List<Module> modules(int c) {
        List<Module> list = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (Module m : allModules()) {
            if (m == Modules.MENU || m.hidden) continue;
            if (q.isEmpty()) {
                if (!inTab(m, TABS[c])) continue;
            } else if (!matches(m, q)) continue;
            list.add(m);
        }
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    /** Все функции клиента и скрипты игрока. */
    private static List<Module> allModules() {
        List<Module> l = new ArrayList<>(Modules.ALL);
        return l;
    }

    private int[] counts(int c) {
        int on = 0, all = 0;
        for (Module m : allModules()) {
            if (m == Modules.MENU || m.hidden) continue;
            if (inTab(m, TABS[c])) {
                all++;
                if (m.enabled) on++;
            }
        }
        return new int[]{on, all};
    }

    private static boolean inTab(Module m, int t) {
        return t == -2 ? m.enabled : t == -3 ? ModuleInfo.fav(m) : m.tab() == t;
    }

    private Module firstMatch() {
        if (search.isBlank()) return null;
        String q = search.toLowerCase(Locale.ROOT).replace(" ", "");
        List<Module> list = modules(cat);
        for (Module m : list) if (m.name.toLowerCase(Locale.ROOT).replace(" ", "").startsWith(q)) return m;
        return list.isEmpty() ? null : list.get(0);
    }

    private static String catName(Module m) {
        return switch (m.tab()) {
            case 1 -> "HUD";
            case 2 -> "Утилиты";
            case 4 -> "Игрок";
            default -> m == Modules.MENU ? "Меню" : "Визуалы";
        };
    }

    private static boolean hasSettings(Module m) { return m.settings.stream().anyMatch(Setting::shown); }

    private static String keyName(int k) {
        if (k == -1) return "";
        if (k <= -100) return switch (-100 - k) { case 0 -> "ЛКМ"; case 1 -> "ПКМ"; case 2 -> "СКМ"; default -> "Мышь " + (-99 - k); };
        return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(k).getLocalizedText().getString();
    }

    // ================= отрисовка =================
    @Override
    public boolean shouldPause() { return false; }

    /** Затемнение рисуем сами в render(): так на обеих версиях оно ровно одно, без размытия. */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    @Override
    public void tick() {
        super.tick();
        // ходить с открытым меню, пока ничего не печатаем
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || searchFocus || typing != null || bindModule != null || binding != null) return;
        for (var key : new net.minecraft.client.option.KeyBinding[]{mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey, mc.options.jumpKey}) {
            var bound = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(key);
            if (bound.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM)
                key.setPressed(dev.overvisuals.Compat.keyDown(bound.getCode()));
        }
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        // анимация открытия из настроек меню: плавная, разбитое стекло или разрыв бумаги
        int fx = Modules.MENU.i("anim");
        float openT = fx == 0 ? 0.28f : 0.55f, closeT = fx == 0 ? 0.16f : fx == 1 ? 0.75f : 0.65f;
        shown = Math.max(0, Math.min(1, shown + (closing ? -dt / closeT : dt / openT)));
        if (closing && shown <= 0) {
            Draw.fade = 1;
            super.close();
            return;
        }
        boolean fxOn = fx > 0 && (shown < 0.999f || closing || DEBUG_FX >= 0);
        boolean glass = Theme.glass();
        CARD = glass ? 0x10FFFFFF : 0xFF141418;
        INS = glass ? 0x0EFFFFFF : 0xFF131317;
        float k = ease(shown);
        if (MinecraftClient.getInstance().world == null) MainMenu.sky(c, width, height);
        c.fill(0, 0, width, height, (int) (0x78 * k) << 24);
        mouse(mouseX, mouseY);
        ctx = c;
        hits.clear();
        if (dragging != null) drag();
        if (fxOn) GuiFx.begin(c);
        LiquidGlass.off = fxOn;
        Draw.begin(c);
        float base = Draw.fade;
        float wk = fxOn ? 1 : k; // при стекле/бумаге окно рисуется целым, а разлетаются его куски
        Draw.fade = base * wk;
        float x = wx, y = wy + (1 - wk) * 12;
        // тень и окно
        for (int i = 3; i >= 1; i--) rect(x - i * 4, y - i * 4 + 5, W + i * 8, H + i * 8, 12 + i * 4, Draw.alpha(0xFF000000, 0.07f));
        if (glass) { LiquidGlass.plasma = true; Theme.window(ctx, x * u, y * u, W * u, H * u, 14 * u, u); LiquidGlass.plasma = false; }
        else {
            rect(x, y, W, H, 14, 0xFA0C0C0F);
            outline(x, y, W, H, 14, 0.5f, 0x16FFFFFF);
        }
        rect(x + SIDE, y + 14, 0.5f, H - 28, 0, LINE);
        side(x, y);
        float mx0 = x + SIDE;
        int from = hits.size();
        if (view == 1) {
            header(mx0, y);
            rect(mx0 + 16, y + HEAD, W - SIDE - 32, 0.5f, 0, LINE);
            configs(mx0, y + HEAD);
            clipHits(from, y + HEAD + 1, H - HEAD - 2);
        } else {
            header(mx0, y);
            listPane(mx0, y);
            clipHits(from, y + HEAD, H - HEAD - 10);
        }
        bindOverlay(x, y);
        tooltip(x, y);
        Draw.fade = base;
        if (fxOn) {
            float t = 1 - shown;
            if (!closing) t = t * t;
            if (DEBUG_FX >= 0) t = DEBUG_FX;
            GuiFx.end(c, fx, t, (x - 2) * u, (y - 2) * u, (W + 4) * u, (H + 4) * u);
        }
        Draw.end(c);
        LiquidGlass.off = false;
    }

    /** Кнопки, уехавшие за край списка, не должны перехватывать клики (шапка, поиск, вкладки). */
    private void clipHits(int from, float top, float h) {
        for (int i = hits.size() - 1; i >= from; i--) {
            Object[] o = hits.get(i);
            float y0 = Math.max(top, (float) o[2]), y1 = Math.min(top + h, (float) o[2] + (float) o[4]);
            if (y1 - y0 < 1) hits.remove(i);
            else {
                o[2] = y0;
                o[4] = y1 - y0;
            }
        }
    }

    private void tooltip(float x, float y) {
        if (tip.isEmpty()) return;
        float tw = fW(7, tip) + 14, th = 17;
        float tx = Math.max(x + 4, Math.min(x + W - tw - 4, mx - tw / 2f)), ty = my + 14;
        rect(tx, ty, tw, th, 6, 0xF2202028);
        outline(tx, ty, tw, th, 6, 0.5f, 0x1AFFFFFF);
        textMid(7, tip, tx + 7, ty, th, TXT);
        tip = "";
    }

    // ---------- боковая панель: логотип, разделы, инструменты, профиль ----------
    private void side(float x, float y) {
        float px = x + 8, pw = SIDE - 8;
        // логотип: значок и название
        float lx = px + 16, ly = y + 24;
        Hud.logo(ctx, lx * u, ly * u, 5.5f * u, u * 0.7f, TXT);
        text(9.5f, "Over Visuals", lx + 13, ly - fH(9.5f) / 2f, TXT);
        // поиск
        search(px + 6, y + 42, pw - 12);
        float ry = y + 82;
        text(6.3f, "Разделы", px + 14, ry, Draw.alpha(TXT, 0.3f));
        ry += 12;
        boolean tabsActive = view == 0 && search.isEmpty();
        float selTo = -1;
        for (int i = 0; i < CATS.length; i++) if (tabsActive && cat == i) selTo = ry + i * (ROW + 2);
        float sa = animate("selA", selTo >= 0, 12);
        float sy = selTo >= 0 ? approach("selY", selTo, 16) : anim.getOrDefault("selY", ry);
        if (sa > 0.01f) { // выбранный раздел: еле заметная подложка и тонкая полоска акцента слева
            rect(px + 6, sy, pw - 12, ROW, 6, Draw.alpha(0xFFFFFFFF, 0.045f * sa));
            rect(px + 6, sy + 7, 2, ROW - 14, 1, Draw.alpha(acc(), sa));
        }
        for (int i = 0; i < CATS.length; i++) {
            boolean act = tabsActive && cat == i;
            sideRow(px, ry, pw, "cat", i, CATS[i], ICONS[i], act, i == CATS.length - 1 ? null : count(i));
            ry += ROW + 2;
        }
        // инструменты
        ry += 8;
        text(6.3f, "Инструменты", px + 14, ry, Draw.alpha(TXT, 0.3f));
        ry += 12;
        for (int i = 0; i < ACTIONS.length; i++) {
            boolean act = i == 0 && view == 1;
            if (act) { rect(px + 6, ry, pw - 12, ROW, 6, Draw.alpha(0xFFFFFFFF, 0.045f)); rect(px + 6, ry + 7, 2, ROW - 14, 1, acc()); }
            sideRow(px, ry, pw, ACTIONS[i][0], i, ACTIONS[i][1], ACTIONS[i][2], act, null);
            ry += ROW + 2;
        }
        // профиль внизу: лицо, ник, настройки меню
        MinecraftClient mc = MinecraftClient.getInstance();
        float cy = y + H - 8 - 8 - 34, cw = pw - 12, cx = px + 6;
        boolean hv = hit(cx, cy, cw, 34);
        float hh = animate("prof", hv), ma = animate("profA", menuOpen);
        rect(cx, cy, cw, 34, 8, Draw.alpha(0xFFFFFFFF, 0.05f * Math.max(ma, hh)));
        float fx = cx + 17, fy = cy + 17;
        if (mc.player != null) {
            Draw.face(ctx, dev.overvisuals.Compat.skin(mc.player), fx * u, fy * u, 9 * u);
        } else OverUi.icon(ctx, "person", fx * u, fy * u, 7 * u, Draw.alpha(TXT, 0.7f), BG_TOP);
        String nick = fit(8, mc.getSession().getUsername(), cw - 52);
        text(8, nick, fx + 15, fy - fH(8) + 1, TXT);
        text(6.5f, "Настройки меню", fx + 15, fy + 1.5f, Draw.alpha(TXT, 0.4f + 0.3f * hh));
        OverUi.icon(ctx, "gear", (cx + cw - 13) * u, fy * u, 4.2f * u, mix(Draw.alpha(TXT, 0.35f + 0.4f * hh), TXT, ma), BG_TOP);
        hits.add(new Object[]{"menuSettings", cx, cy, cw, 34f, null});
    }

    private void search(float sx, float sy, float sw0) {
        float sf = animate("sfocus", searchFocus, 12);
        boolean sh = hit(sx, sy, sw0, 24);
        float shh = animate("sh", sh);
        rect(sx, sy, sw0, 24, 7, mix(0x09FFFFFF, 0x10FFFFFF, Math.max(sf, shh * 0.6f)));
        outline(sx, sy, sw0, 24, 7, 0.5f, mix(0x0DFFFFFF, Draw.alpha(TXT, 0.28f), sf));
        OverUi.icon(ctx, "search", (sx + 12) * u, (sy + 12) * u, 3.8f * u, Draw.alpha(TXT, 0.35f + 0.4f * sf), 0xFF141418);
        String q = search.isEmpty() ? (searchFocus ? "" : "Поиск") : fit(8, search, sw0 - 44);
        textMid(8, q, sx + 23, sy, 24, search.isEmpty() ? Draw.alpha(TXT, 0.32f) : TXT);
        if (searchFocus && System.currentTimeMillis() / 500 % 2 == 0)
            rect(sx + 23 + (search.isEmpty() ? 0 : fW(8, q)) + 1, sy + 7, 0.8f, 10, 0.4f, acc());
        if (!searchFocus && search.isEmpty()) {
            String kb = "Ctrl F";
            float kw = fW(6, kb) + 8;
            outline(sx + sw0 - 6 - kw, sy + 6, kw, 12, 3.5f, 0.5f, 0x14FFFFFF);
            textMid(6, kb, sx + sw0 - 2 - kw, sy + 6, 12, Draw.alpha(TXT, 0.3f));
        }
        if (!search.isEmpty()) {
            float cx = sx + sw0 - 12, cy = sy + 12;
            boolean ch = hit(cx - 7, cy - 7, 14, 14);
            int cc = Draw.alpha(TXT, ch ? 0.9f : 0.45f);
            Draw.line(ctx, (cx - 3) * u, (cy - 3) * u, (cx + 3) * u, (cy + 3) * u, Math.max(1, u), cc);
            Draw.line(ctx, (cx + 3) * u, (cy - 3) * u, (cx - 3) * u, (cy + 3) * u, Math.max(1, u), cc);
            hits.add(new Object[]{"search", sx, sy, sw0 - 22, 24f, null});
            hits.add(new Object[]{"clear", cx - 8, cy - 8, 16f, 16f, null});
        } else hits.add(new Object[]{"search", sx, sy, sw0, 24f, null});
    }

    private void sideRow(float px, float ry, float pw, String id, int i, String name, String icon, boolean act, String badge) {
        boolean hv = hit(px + 6, ry, pw - 12, ROW);
        float hh = animate("sr" + id + i, hv), a = animate("sra" + id + i, act, 12);
        if (hh > 0.01f && !act) rect(px + 6, ry, pw - 12, ROW, 6, Draw.alpha(0xFFFFFFFF, 0.03f * hh));
        int col = mix(Draw.alpha(TXT, 0.55f + 0.3f * hh), TXT, a);
        int ic = mix(Draw.alpha(TXT, 0.4f + 0.3f * hh), TXT, a);
        float icx = px + 22, icy = ry + ROW / 2f;
        if (icon.equals("star")) star(icx, icy, 4.6f, ic, true);
        else if (icon.equals("code")) {
            // значок кода: </>
            float lw = Math.max(1f, 1.1f * u), r = 4.2f;
            Draw.line(ctx, (icx - r * 0.35f) * u, (icy - r * 0.75f) * u, (icx - r) * u, icy * u, lw, ic);
            Draw.line(ctx, (icx - r) * u, icy * u, (icx - r * 0.35f) * u, (icy + r * 0.75f) * u, lw, ic);
            Draw.line(ctx, (icx + r * 0.35f) * u, (icy - r * 0.75f) * u, (icx + r) * u, icy * u, lw, ic);
            Draw.line(ctx, (icx + r) * u, icy * u, (icx + r * 0.35f) * u, (icy + r * 0.75f) * u, lw, ic);
            Draw.line(ctx, (icx + r * 0.18f) * u, (icy - r * 0.9f) * u, (icx - r * 0.18f) * u, (icy + r * 0.9f) * u, lw, ic);
        }
        else OverUi.icon(ctx, icon, icx * u, icy * u, 4.4f * u, ic, BG_TOP);
        textMid(8, name, px + 34, ry, ROW, col);
        if (badge != null) {
            textMid(6.5f, badge, px + pw - 16 - fW(6.5f, badge), ry, ROW, Draw.alpha(TXT, 0.3f + 0.25f * a));
        }
        hits.add(new Object[]{id, px + 6, ry, pw - 12, ROW, i});
    }

    /** Звезда: пятиугольник в центре и пять лучей-треугольников (poly умеет только выпуклые фигуры). */
    private void star(float cx, float cy, float r, int col, boolean filled) {
        float[] ox = new float[5], oy = new float[5], ix = new float[5], iy = new float[5];
        for (int i = 0; i < 5; i++) {
            double a = -Math.PI / 2 + i * Math.PI * 2 / 5, b = a + Math.PI / 5;
            ox[i] = (cx + (float) Math.cos(a) * r) * u;
            oy[i] = (cy + (float) Math.sin(a) * r) * u;
            ix[i] = (cx + (float) Math.cos(b) * r * 0.45f) * u;
            iy[i] = (cy + (float) Math.sin(b) * r * 0.45f) * u;
        }
        if (filled) {
            Draw.poly(ctx, ix, iy, col);
            for (int i = 0; i < 5; i++) {
                int p = (i + 4) % 5;
                Draw.poly(ctx, new float[]{ox[i], ix[i], ix[p]}, new float[]{oy[i], iy[i], iy[p]}, col);
            }
        } else {
            float lw = Math.max(1f, 0.9f * u);
            for (int i = 0; i < 5; i++) {
                int p = (i + 4) % 5;
                Draw.line(ctx, ix[p], iy[p], ox[i], oy[i], lw, col);
                Draw.line(ctx, ox[i], oy[i], ix[i], iy[i], lw, col);
            }
        }
    }

    private static String plural(int n, String one, String few, String many) {
        int a = n % 100, b = n % 10;
        if (a >= 11 && a <= 14) return many;
        return b == 1 ? one : b >= 2 && b <= 4 ? few : many;
    }

    private String count(int c) {
        int[] k = counts(c);
        return TABS[c] == -2 ? String.valueOf(k[0]) : k[0] + "/" + k[1];
    }

    // ---------- шапка списка: заголовок раздела и счётчик ----------
    private void header(float x, float y) {
        String title, sub;
        if (view == 1) {
            title = "Конфиги";
            sub = "ЛКМ - загрузить  ·  ПКМ - удалить";
        } else if (!search.isEmpty()) {
            title = "Поиск";
            int n = modules(cat).size();
            sub = n == 0 ? "Ничего не найдено" : n + " " + plural(n, "результат", "результата", "результатов") + "  ·  Enter - вкл/выкл";
        } else {
            title = CATS[cat];
            int[] k = counts(cat);
            sub = TABS[cat] == -3 ? "Отмеченные звёздочкой" : TABS[cat] == -2 ? k[0] + " " + plural(k[0], "функция", "функции", "функций")
                    : k[0] + " из " + k[1] + " включено";
        }
        text(13, title, x + 18, y + 18, TXT);
        text(7, fit(7, sub, W - SIDE - 40), x + 18, y + 21 + fH(13), Draw.alpha(TXT, 0.38f));
    }

    // ---------- функции: плитки со скруглёнными углами в две колонки, параметры раскрываются под плиткой ----------
    private static final float TH = 34, GAP = 8, PADX = 16;

    private List<Module> shownModules() { return menuOpen ? List.of(Modules.MENU) : modules(cat); }

    private boolean expanded(Module m) { return m == Modules.MENU ? menuOpen : open.contains(m); }

    private float settingsH(Module m) {
        float h = 0;
        for (Setting st : m.settings) if (st.shown()) h += rowH(st);
        return h + (m == Modules.MENU ? 10 : 36) + (m == Modules.CROSSHAIR ? 74 : 0);
    }

    private float tileH(Module m) {
        float e = ease(animate("ex" + m.id, expanded(m), 13));
        return TH + (e < 0.002f ? 0 : settingsH(m) * e);
    }

    private void listPane(float x, float y) {
        List<Module> list = shownModules();
        float top = y + HEAD, h = H - HEAD - 10, pw = W - SIDE;
        float colW = (pw - PADX * 2 - GAP) / 2f;
        int cols = menuOpen ? 1 : 2;
        if (cols == 1) colW = pw - PADX * 2;
        float[] colY = new float[cols];
        float[][] pos = new float[list.size()][];
        for (int i = 0; i < list.size(); i++) {
            int c = i % cols;
            pos[i] = new float[]{x + PADX + c * (colW + GAP), colY[c]};
            colY[c] += tileH(list.get(i)) + GAP;
        }
        float content = 0;
        for (float cy : colY) content = Math.max(content, cy - GAP);
        content += 6;
        scrollTo = Math.max(0, Math.min(Math.max(0, content - h), scrollTo));
        scroll += (scrollTo - scroll) * Math.min(1, dt * 14);
        boolean live = hit(x, top, pw, h);
        scissor(x, top - 1, pw, h + 1);
        if (list.isEmpty()) {
            String e = !search.isEmpty() ? "Ничего не найдено" : TABS[cat] == -3 ? "Здесь пока пусто" : TABS[cat] == -2 ? "Ничего не включено" : "Пусто";
            String e2 = TABS[cat] == -3 && search.isEmpty() ? "Откройте функцию и нажмите звёздочку" : "";
            if (TABS[cat] == -3 && search.isEmpty()) star(x + pw / 2f, top + 54, 12, Draw.alpha(TXT, 0.25f), false);
            text(9, e, x + pw / 2f - fW(9, e) / 2f, top + 76, Draw.alpha(TXT, 0.55f));
            if (!e2.isEmpty()) text(7, e2, x + pw / 2f - fW(7, e2) / 2f, top + 80 + fH(9), Draw.alpha(TXT, 0.35f));
        }
        float swap = approach("in", 1, 9);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            float ty = top + 4 + pos[i][1] - scroll, th = tileH(m);
            if (ty + th < top - 1 || ty > top + h) continue;
            float k = ease(swap * 1.6f - i * 0.025f);
            float fade = Draw.fade;
            Draw.fade = fade * k;
            tile(m, pos[i][0], ty + (1 - k) * 4, colW, th, live);
            Draw.fade = fade;
        }
        ctx.disableScissor();
        if (content > h) {
            float bh = Math.max(24, h * h / content), by = top + (h - bh) * (scroll / Math.max(1, content - h));
            rect(x + pw - 6, by, 1.5f, bh, 0.75f, 0x1EFFFFFF);
        }
    }

    /** Галочка вместо переключателя: квадратик со скруглёнными углами. */
    private void check(float x, float y, float s, float on) {
        rect(x, y, s, s, s * 0.3f, mix(0x14FFFFFF, acc(), on));
        if (on < 0.99f) outline(x, y, s, s, s * 0.3f, 0.7f, Draw.alpha(TXT, 0.28f * (1 - on)));
        if (on > 0.02f) {
            int c = Draw.alpha(onAcc(), on);
            float lw = Math.max(1.2f, 1.5f * u);
            Draw.line(ctx, (x + s * 0.24f) * u, (y + s * 0.52f) * u, (x + s * 0.43f) * u, (y + s * 0.72f) * u, lw, c);
            Draw.line(ctx, (x + s * 0.43f) * u, (y + s * 0.72f) * u, (x + s * 0.78f) * u, (y + s * 0.3f) * u, lw, c);
        }
    }

    private void tile(Module m, float x, float y, float w, float th, boolean live) {
        boolean ex = expanded(m);
        boolean hv = live && hit(x, y, w, TH);
        float hh = animate("ch" + m.id, hv), on = animate("on" + m.id, m.enabled, 12);
        float exk = anim.getOrDefault("ex" + m.id, 0f);
        rect(x, y, w, th, 10, mix(CARD, mix(CARD, 0xFF1C1C23, 0.6f), Math.max(hh * 0.7f, exk * 0.5f)));
        outline(x, y, w, th, 10, 0.5f, Draw.alpha(0xFFFFFFFF, 0.06f + 0.05f * hh + 0.04f * exk));
        Long f = flash.get(m);
        if (f != null) {
            float t = (System.currentTimeMillis() - f) / 450f;
            if (t >= 1) flash.remove(m);
            else rect(x, y, w, TH, 10, Draw.alpha(0xFFFFFFFF, 0.06f * (1 - t)));
        }
        hits.add(new Object[]{"card", x, y, w, TH, m});
        float right = 12;
        if (m != Modules.MENU) {
            float cs = 12, cx = x + w - 12 - cs, cy = y + (TH - cs) / 2f;
            check(cx, cy, cs, on);
            hits.add(new Object[]{"sw", cx - 6, y + 4, cs + 12, TH - 8, m});
            right += cs + 8;
        }
        // стрелка раскрытия параметров
        if (hasSettings(m) || m != Modules.MENU) {
            float ax = x + w - right - 6, ay = y + TH / 2f, a = 2.6f, rot = exk;
            int ac = Draw.alpha(TXT, 0.3f + 0.3f * hh);
            float lw = Math.max(1f, 1.2f * u);
            float dx1 = -a, dy1 = -a * 0.5f * (1 - 2 * rot), dx2 = a;
            Draw.line(ctx, (ax + dx1) * u, (ay + dy1) * u, ax * u, (ay - dy1) * u, lw, ac);
            Draw.line(ctx, ax * u, (ay - dy1) * u, (ax + dx2) * u, (ay + dy1) * u, lw, ac);
            right += 16;
        }
        if (m.key != -1) {
            String kn = keyName(m.key);
            float kw = fW(6.3f, kn) + 8;
            rect(x + w - right - kw, y + (TH - 13) / 2f, kw, 13, 4, 0x0DFFFFFF);
            textMid(6.3f, kn, x + w - right - kw + 4, y + (TH - 13) / 2f, 13, Draw.alpha(TXT, 0.5f));
            right += kw + 6;
        }
        if (ModuleInfo.fav(m)) {
            star(x + w - right - 4, y + TH / 2f, 3.6f, 0xFFE8C15A, true);
            right += 13;
        }
        String name = bindModule == m ? "Нажмите клавишу..." : m.name;
        int nc = bindModule == m ? acc() : mix(Draw.alpha(TXT, 0.7f + 0.2f * hh), TXT, Math.max(on, ex ? 1 : 0));
        textMid(8.6f, fit(8.6f, name, w - right - 16), x + 14, y, TH, nc);
        if (th <= TH + 0.5f) return;
        // параметры под плиткой
        float in = ease(exk);
        scissor(x, y + TH, w, th - TH);
        int from = hits.size();
        float cy = y + TH;
        rect(x + 12, cy, w - 24, 0.5f, 0, LINE);
        cy += 4;
        float fade = Draw.fade;
        Draw.fade = fade * in;
        if (m == Modules.CROSSHAIR) { // при открытом меню прицела не видно - показываем его здесь
            rect(x + 12, cy + 4, w - 24, 64, 8, 0xFF3A4250);
            Crosshair.preview(ctx, (x + w / 2f) * u, (cy + 36) * u);
            cy += 74;
        }
        for (Setting st : m.settings) {
            if (!st.shown()) continue;
            float rh = rowH(st);
            setting(m, st, x + 8, cy, w - 16, rh, live && in > 0.9f);
            cy += rh;
        }
        if (m != Modules.MENU) {
            cy += 5;
            boolean binding = bindModule == m;
            String kn = binding ? "Нажмите клавишу..." : m.key == -1 ? "Клавиша" : "Клавиша: " + keyName(m.key);
            float kw = fW(7, kn) + 22;
            chip(x + 12, cy, kw, kn, "key", binding, m);
            outline(x + 18.5f, cy + 5.5f, 8, 7, 1.8f, 0.6f, Draw.alpha(TXT, 0.5f));
            rect(x + 20.5f, cy + 10f, 4, 0.7f, 0, Draw.alpha(TXT, 0.5f));
            boolean fav = ModuleInfo.fav(m);
            String fv = fav ? "В избранном" : "В избранное";
            float fw = fW(7, fv) + 26;
            chip(x + 12 + kw + 6, cy, fw, fv, "favc", fav, m);
            star(x + 12 + kw + 6 + 11, cy + 9, 3.6f, fav ? 0xFFE8C15A : Draw.alpha(TXT, 0.45f), fav);
        }
        Draw.fade = fade;
        clipHits(from, y + TH, th - TH);
        ctx.disableScissor();
    }

    private void chip(float x, float y, float w, String label, String id, boolean act, Module m) {
        boolean hv = hit(x, y, w, 18);
        float hh = animate("chip" + id + m.id, hv);
        rect(x, y, w, 18, 6, act ? Draw.alpha(acc(), 0.16f) : Draw.alpha(0xFFFFFFFF, 0.04f + 0.04f * hh));
        outline(x, y, w, 18, 6, 0.5f, act ? Draw.alpha(acc(), 0.35f) : Draw.alpha(0xFFFFFFFF, 0.07f + 0.06f * hh));
        textMid(7, label, x + (id.equals("favc") ? 19 : 18), y, 18, mix(Draw.alpha(TXT, 0.75f), TXT, Math.max(hh, act ? 1 : 0)));
        hits.add(new Object[]{id, x, y, w, 18f, m});
    }

    // ---------- конфиги ----------
    private void configs(float x, float y) {
        float fx = x + 16, fwid = W - SIDE - 32;
        float ry = y + 12;
        boolean nh = hit(fx, ry, fwid, 30);
        float nk = animate("cfgNew", nh);
        rect(fx, ry, fwid, 30, 8, Draw.alpha(0xFFFFFFFF, 0.03f + 0.03f * nk));
        outline(fx, ry, fwid, 30, 8, 0.5f, Draw.alpha(TXT, 0.12f + 0.15f * nk));
        textMid(8.5f, "+   Сохранить текущие настройки", fx + 14, ry, 30, mix(Draw.alpha(TXT, 0.85f), TXT, nk));
        hits.add(new Object[]{"cfgNew", fx, ry, fwid, 30f, null});
        ry += 40;
        List<String[]> list = Config.profiles();
        float top = ry, h = y + H - HEAD - 12 - top;
        float content = list.size() * 36;
        cfgScroll = Math.max(0, Math.min(Math.max(0, content - h), cfgScroll));
        scissor(x, top, W - SIDE, h);
        float cy = top - cfgScroll;
        if (list.isEmpty()) {
            OverUi.icon(ctx, "folder", (x + (W - SIDE) / 2f) * u, (top + 56) * u, 10 * u, Draw.alpha(TXT, 0.25f), BG_TOP);
            String e = "Сохранённых конфигов пока нет";
            text(9, e, x + (W - SIDE) / 2f - fW(9, e) / 2f, top + 76, Draw.alpha(TXT, 0.45f));
        }
        for (String[] p : list) {
            boolean hv = hit(fx, cy, fwid, 32) && hit(x, top, W, h);
            float hh = animate("cfg" + p[0], hv);
            rect(fx, cy, fwid, 32, 8, mix(CARD, 0xFF19191E, hh));
                        OverUi.icon(ctx, "folder", (fx + 18) * u, (cy + 16) * u, 4.4f * u, mix(Draw.alpha(TXT, 0.45f), acc(), hh), CARD);
            textMid(8.5f, fit(8.5f, p[0], fwid - 130), fx + 32, cy, 32, TXT);
            textMid(7, p[1], fx + fwid - 14 - fW(7, p[1]), cy, 32, Draw.alpha(TXT, 0.4f));
            hits.add(new Object[]{"cfg", fx, cy, fwid, 32f, p[0]});
            cy += 36;
        }
        ctx.disableScissor();
    }

    /** Высота строки в списке вариантов и высота палитры. */
    private static final float OPT = 16, COLH = 178;

    private float unfold(Setting st) { return ease(anim.getOrDefault("mo" + System.identityHashCode(st), 0f)); }

    /** Раскрыть список или палитру (остальные при этом закрываются). */
    private void unfoldToggle(Setting st) {
        boolean was = Boolean.TRUE.equals(modeOpen.get(st));
        modeOpen.clear();
        hexEdit = null;
        if (!was) {
            modeOpen.put(st, true);
            reveal = st;
        }
        OverUi.sound(1.6f, 0.25f);
    }

    /** Раскрытое не должно прятаться под нижним краем: список сам подкручивается. */
    private void revealRow(Setting st, float y, float full) {
        if (reveal != st) return;
        float top = wy + HEAD + 4, bottom = wy + H - 16;
        float over = Math.min(y + full - bottom, y - top);
        if (over > 0) scrollTo = scroll + over;
        if (unfold(st) > 0.98f) reveal = null;
    }

    private void chevron(float cx, float cy, float k, int c) {
        float a = 2.4f, d = a * 0.5f * (1 - 2 * k), lw = Math.max(1f, 1.1f * u);
        Draw.line(ctx, (cx - a) * u, (cy - d) * u, cx * u, (cy + d) * u, lw, c);
        Draw.line(ctx, cx * u, (cy + d) * u, (cx + a) * u, (cy - d) * u, lw, c);
    }

    private static final int[] PRESETS = {
            0xFFFFFF, 0xA3A3A3, 0x3A3A3A, 0x000000, 0xFF3B30, 0xFF9500, 0xFFD60A, 0x9BE15D, 0x34C759, 0x00E5A0,
            0x00C7BE, 0x64D2FF, 0x0A84FF, 0x1E3A8A, 0x5E5CE6, 0xBF5AF2, 0xFF2D92, 0xFF9EC4, 0x8D5524, 0xD4AF37};

    /** Оттенок, насыщенность, яркость. Помнит оттенок, даже когда цвет стал серым или чёрным. */
    private float[] hsv(Module m, Setting st) {
        int c = m.color(st) & 0xFFFFFF;
        float[] v = hsv.get(st);
        if (v != null && (java.awt.Color.HSBtoRGB(v[0], v[1], v[2]) & 0xFFFFFF) == c) return v;
        float[] n = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
        if (n[1] < 0.02f || n[2] < 0.02f) n[0] = v != null ? v[0] : st.f() / 360f % 1f;
        hsv.put(st, n);
        return n;
    }

    private void setColor(Module m, Setting st, int rgb) {
        st.rgb = rgb & 0xFFFFFF;
        float[] c = java.awt.Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        if (c[1] > 0.02f && c[2] > 0.02f) st.set(c[0] * 360);
        if (st.rgbDef < 0) for (Setting o : m.settings) if (o.id.equals("sat")) o.set(c[1] * 100);
    }

    /** Палитра под строкой цвета: квадрат, полоса оттенка, готовые цвета, код и сброс. */
    private void palette(Module m, Setting st, float x, float y, float w, boolean live) {
        float[] c = hsv(m, st);
        int cur = m.color(st) | 0xFF000000;
        float sqh = 78;
        int n = 32;
        for (int i = 0; i < n; i++)
            grad(x + w * i / n, y, w / n + 0.4f, sqh, 0, java.awt.Color.HSBtoRGB(c[0], (i + 0.5f) / n, 1f) | 0xFF000000, 0xFF000000);
        outline(x, y, w, sqh, 2, 0.6f, 0x30FFFFFF);
        float px = x + w * c[1], py = y + sqh * (1 - c[2]);
        Draw.circle(ctx, px * u, py * u, 5.5f * u, 0x50000000);
        Draw.circle(ctx, px * u, py * u, 4.8f * u, 0xFFFFFFFF);
        Draw.circle(ctx, px * u, py * u, 3.4f * u, cur);
        if (live) hits.add(new Object[]{"sv", x, y, w, sqh, st, m, x, y, w, sqh});
        float hy = y + sqh + 9;
        for (int i = 0; i < 36; i++)
            rect(x + w * i / 36f, hy, w / 36f + 0.4f, 8, 0, java.awt.Color.HSBtoRGB(i / 36f, 1f, 1f) | 0xFF000000);
        float hx = x + w * c[0];
        rect(hx - 3, hy - 2.5f, 6, 13, 3, 0xFFFFFFFF);
        rect(hx - 1.6f, hy - 1.1f, 3.2f, 10.2f, 1.6f, java.awt.Color.HSBtoRGB(c[0], 1f, 1f) | 0xFF000000);
        if (live) hits.add(new Object[]{"huebar", x, hy - 4, w, 16f, st, m, x, hy, w, 8f});
        float gy = hy + 17, cell = 16, step = (w - cell) / 9f;
        for (int i = 0; i < PRESETS.length; i++) {
            float cx = x + step * (i % 10), cy = gy + (i / 10) * 21;
            boolean on = (cur & 0xFFFFFF) == PRESETS[i];
            float hh = animate("pc" + st.hashCode() + i, live && hit(cx, cy, cell, cell));
            if (on) outline(cx - 2, cy - 2, cell + 4, cell + 4, 6, 1, 0xFFFFFFFF);
            rect(cx - hh, cy - hh, cell + 2 * hh, cell + 2 * hh, 4.5f, PRESETS[i] | 0xFF000000);
            outline(cx - hh, cy - hh, cell + 2 * hh, cell + 2 * hh, 4.5f, 0.5f, 0x28FFFFFF);
            if (live) hits.add(new Object[]{"preset", cx - 1, cy - 1, cell + 2, cell + 2, st, m, PRESETS[i]});
        }
        float by = gy + 46;
        boolean ed = hexEdit == st;
        rect(x, by, 18, 18, 5, cur);
        outline(x, by, 18, 18, 5, 0.5f, 0x30FFFFFF);
        rect(x + 24, by, 74, 18, 5, ed ? Draw.alpha(acc(), 0.2f) : 0x14FFFFFF);
        outline(x + 24, by, 74, 18, 5, 0.5f, ed ? Draw.alpha(acc(), 0.5f) : 0x18FFFFFF);
        String hex = ed ? "#" + hexText + (System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "") : String.format("#%06X", cur & 0xFFFFFF);
        textMid(8, hex, x + 31, by, 18, TXT);
        float rw = fW(7.5f, "Сбросить") + 16;
        float rh = animate("prs" + st.hashCode(), live && hit(x + w - rw, by, rw, 18));
        rect(x + w - rw, by, rw, 18, 5, mix(0x10FFFFFF, 0x22FFFFFF, rh));
        textMid(7.5f, "Сбросить", x + w - rw + 8, by, 18, Draw.alpha(TXT, 0.8f));
        if (live) {
            hits.add(new Object[]{"hex", x + 24, by, 74f, 18f, st, m});
            hits.add(new Object[]{"colreset", x + w - rw, by, rw, 18f, st, m});
        }
    }

    private float rowH(Setting st) {
        return switch (st.type) {
            case SLIDER -> 31;
            case HUE -> 21 + COLH * unfold(st);
            case MODE -> 21 + (8 + st.modes.length * OPT) * unfold(st);
            default -> 21;
        };
    }

    private void setting(Module m, Setting st, float x, float y, float pw, float h, boolean canHover) {
        float lp = 4, w = pw - 2 * lp;
        boolean folds = st.type == Setting.Type.MODE || st.type == Setting.Type.HUE, unfolded = Boolean.TRUE.equals(modeOpen.get(st));
        if (folds) animate("mo" + System.identityHashCode(st), unfolded, 12);
        boolean hv = canHover && hit(x, y, pw, folds ? 21 : h);
        float hh = animate("s" + m.id + st.id, hv);
        if (hh > 0.01f) rect(x - 2, y + 1, pw + 4, (folds ? 21 : h) - 2, 6, Draw.alpha(0xFFFFFFFF, 0.025f * hh));
        int name = Draw.alpha(TXT, 0.78f + 0.22f * hh);
        switch (st.type) {
            case TOGGLE -> {
                textMid(8, fit(8, st.name, w - 26), x + lp, y, 21, name);
                float on = animate("t" + m.id + st.id, st.on(), 12);
                check(x + pw - lp - 10, y + 5.5f, 10, on);
                hits.add(new Object[]{"set", x, y, pw, h, st});
            }
            case SLIDER -> {
                String v = st.step < 0.1 ? String.format(Locale.ROOT, "%.2f", st.value) : st.step < 1 ? String.format(Locale.ROOT, "%.1f", st.value) : String.valueOf(st.i());
                text(8, fit(8, st.name, w - fW(7.5f, v) - 6), x + lp, y + 12 - fH(8), name);
                text(7.5f, v, x + lp + w - fW(7.5f, v), y + 12 - fH(7.5f), mix(Draw.alpha(TXT, 0.5f), TXT, hh));
                float t = (float) ((st.value - st.min) / Math.max(1e-6, st.max - st.min));
                float ty = y + h - 12;
                rect(x + lp, ty + 0.5f, w, 2, 1, 0x18FFFFFF);
                rect(x + lp, ty + 0.5f, Math.max(2, w * t), 2, 1, acc());
                float mv = animate("drag" + m.id + st.id, dragging == st, 16);
                float kr = 3.2f + 1.2f * Math.max(mv, hh * 0.5f);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 1.5f) * u, (kr + 1.5f) * u, 0x30000000);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 1.5f) * u, kr * u, 0xFFFFFFFF);
                hits.add(new Object[]{"slider", x, y, pw, h, st, x + lp, w});
            }
            case HUE -> {
                int col = m.color(st) | 0xFF000000;
                float k = unfold(st);
                textMid(8, fit(8, st.name, w - 90), x + lp, y, 21, name);
                chevron(x + lp + w - 4, y + 10.5f, k, Draw.alpha(TXT, 0.45f + 0.4f * hh));
                rect(x + lp + w - 38, y + 4.5f, 26, 12, 4, col);
                outline(x + lp + w - 38, y + 4.5f, 26, 12, 4, 0.5f, 0x40FFFFFF);
                String hex = String.format("#%06X", col & 0xFFFFFF);
                textMid(7, hex, x + lp + w - 43 - fW(7, hex), y, 21, Draw.alpha(TXT, 0.45f));
                hits.add(new Object[]{"fold", x, y, pw, 21f, st});
                if (h > 21.5f) {
                    scissor(x - 2, y + 21, pw + 4, h - 21);
                    palette(m, st, x + lp + 2, y + 27, w - 4, canHover && unfolded && k > 0.9f);
                    ctx.disableScissor();
                }
                if (unfolded) revealRow(st, y, 21 + COLH);
            }
            case MODE -> {
                String v = st.modes[Math.max(0, Math.min(st.modes.length - 1, st.i()))];
                float k = unfold(st);
                textMid(8, fit(8, st.name, w * 0.5f), x + lp, y, 21, name);
                String vv = fit(7.5f, v, w * 0.46f - 12);
                float vw = fW(7.5f, vv) + 22;
                rect(x + lp + w - vw, y + 3.5f, vw, 14, 4.5f, mix(0x0EFFFFFF, 0x1CFFFFFF, Math.max(hh, k)));
                textMid(7.5f, vv, x + lp + w - vw + 6, y + 3.5f, 14, TXT);
                chevron(x + lp + w - 8, y + 10.5f, k, Draw.alpha(TXT, 0.45f + 0.4f * hh));
                hits.add(new Object[]{"fold", x, y, pw, 21f, st});
                if (h > 21.5f) {
                    rect(x + lp - 1, y + 21, w + 2, Math.max(1, h - 25), 6, 0x48000000);
                    scissor(x, y + 21, pw, h - 23);
                    float oy = y + 23;
                    for (int i = 0; i < st.modes.length; i++) {
                        boolean sel = i == st.i(), oh = canHover && unfolded && hit(x + lp, oy, w, OPT);
                        float ohh = animate("mopt" + System.identityHashCode(st) + i, oh);
                        if (sel || ohh > 0.01f) rect(x + lp + 2, oy + 0.5f, w - 4, OPT - 1, 4, Draw.alpha(0xFFFFFFFF, sel ? 0.1f : 0.06f * ohh));
                        if (sel) Draw.circle(ctx, (x + lp + 10) * u, (oy + OPT / 2) * u, 1.9f * u, acc());
                        textMid(7.8f, fit(7.8f, st.modes[i], w - 24), x + lp + 17, oy, OPT, sel ? TXT : Draw.alpha(TXT, 0.6f + 0.35f * ohh));
                        if (unfolded) hits.add(new Object[]{"option", x + lp, oy, w, OPT, st, i});
                        oy += OPT;
                    }
                    ctx.disableScissor();
                }
                if (unfolded) revealRow(st, y, 29 + st.modes.length * OPT);
            }
            case BUTTON -> {
                rect(x + lp, y + 3, w, 15, 5, mix(0x0EFFFFFF, 0x18FFFFFF, hh));
                textMid(8, fit(8, st.name, w - 8), x + lp + (w - Math.min(w - 8, fW(8, st.name))) / 2f, y + 3, 15, TXT);
                hits.add(new Object[]{"set", x, y, pw, h, st});
            }
            case BIND -> {
                String k = binding == st ? "..." : st.keyName();
                if (k.isEmpty()) k = "Нет";
                float kw = fW(7.5f, k) + 10;
                textMid(8, fit(8, st.name, w - kw - 6), x + lp, y, 21, name);
                rect(x + lp + w - kw, y + 4, kw, 13, 4, binding == st ? Draw.alpha(acc(), 0.45f) : 0x1CFFFFFF);
                textMid(7.5f, k, x + lp + w - kw + 5, y + 4, 13, TXT);
                hits.add(new Object[]{"set", x, y, pw, h, st});
            }
            case TEXT -> {
                String v = st.text + (typing == st && System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "");
                float fw = Math.max(34, Math.min(w * 0.55f, fW(7.5f, v) + 10));
                while (v.length() > 1 && fW(7.5f, v) > fw - 10) v = v.substring(1);
                textMid(8, fit(8, st.name, w - fw - 4), x + lp, y, 21, name);
                rect(x + lp + w - fw, y + 4, fw, 13, 4, typing == st ? Draw.alpha(acc(), 0.3f) : 0x1CFFFFFF);
                textMid(7.5f, v, x + lp + w - fw + 5, y + 4, 13, TXT);
                hits.add(new Object[]{"set", x, y, pw, h, st});
            }
        }
    }

    private void bindOverlay(float x, float y) {
        float t = animate("bindov", bindModule != null, 12);
        if (t <= 0.01f) return;
        rect(x, y, W, H, 14, Draw.alpha(0xFF000000, 0.55f * t));
        String a = bindModule != null ? "Клавиша для «" + bindModule.name + "»" : "";
        String b = "Нажмите клавишу или кнопку мыши  ·  Esc - убрать";
        float fade = Draw.fade;
        Draw.fade = fade * t;
        text(15, a, x + W / 2f - fW(15, a) / 2f, y + H / 2f - 18, TXT);
        text(8.5f, b, x + W / 2f - fW(8.5f, b) / 2f, y + H / 2f + 6, Draw.alpha(acc(), 0.9f));
        Draw.fade = fade;
    }

    private void drag() {
        Setting st = dragging;
        float t = Math.max(0, Math.min(1, (mx - dragX) / dragW));
        if (dragKind > 0) {
            float[] c = hsv(dragModule, st).clone();
            if (dragKind == 1) {
                c[1] = t;
                c[2] = 1 - Math.max(0, Math.min(1, (my - dragY) / dragH));
            } else c[0] = Math.min(0.999f, t);
            setColor(dragModule, st, java.awt.Color.HSBtoRGB(c[0], c[1], c[2]));
            hsv.put(st, c);
        } else st.set(st.min + (st.max - st.min) * t);
    }

    private void toggle(Module m) {
        m.enabled = !m.enabled;
        flash.put(m, System.currentTimeMillis());
        OverUi.sound(m.enabled ? 1.8f : 1.35f, 0.3f);
        Config.save();
    }

    private void switchTab(int c) {
        cat = c;
        view = 0;
        menuOpen = false;
        search = "";
        searchFocus = false;
        scroll = scrollTo = 0;
        anim.put("in", 0f);
    }

    // ================= мышь =================
    private Object[] hitAt() {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] h = hits.get(i);
            if (hit((float) h[1], (float) h[2], (float) h[3], (float) h[4])) return h;
        }
        return null;
    }

    private boolean onClick(double mouseX, double mouseY, int button) {
        if (closing) return true;
        mouse(mouseX, mouseY);
        if (binding != null) {
            binding.value = Setting.mouse(button);
            binding = null;
            Config.save();
            return true;
        }
        if (bindModule != null) {
            if (button >= 1) bindModule.key = -100 - button;
            bindModule = null;
            Config.save();
            OverUi.sound(1.5f, 0.3f);
            return true;
        }
        if (typing != null) {
            typing = null;
            Config.save();
        }
        hexEdit = null;
        Object[] h = hitAt();
        if (h == null || !"search".equals(h[0])) searchFocus = false;
        if (h == null) {
            if (!hit(wx, wy, W, H)) close();
            return true;
        }
        switch ((String) h[0]) {
            case "search" -> searchFocus = true;
            case "clear" -> {
                search = "";
                searchFocus = false;
                scroll = scrollTo = 0;
            }
            case "fav" -> {
                ModuleInfo.toggleFav((Module) h[5]);
                OverUi.sound(1.7f, 0.25f);
                Config.save();
            }
            case "cat" -> {
                int c = (int) h[5];
                if (c != cat || view != 0 || menuOpen || !search.isEmpty()) {
                    switchTab(c);
                    OverUi.sound(1.3f, 0.3f);
                }
            }
            case "card" -> {
                Module m = (Module) h[5];
                if (m == Modules.MENU) {
                    menuOpen = !menuOpen;
                    OverUi.sound(1.25f, 0.22f);
                } else if (button == 0) toggle(m);
                else if (button == 1) {
                    if (!open.remove(m)) open.add(m);
                    OverUi.sound(1.25f, 0.22f);
                }
                else if (button == 2) {
                    bindModule = m;
                    OverUi.sound(1.5f, 0.3f);
                }
            }
            case "sw" -> {
                Module m = (Module) h[5];
                if (m != Modules.MENU) toggle(m);
            }
            case "key" -> {
                bindModule = (Module) h[5];
                OverUi.sound(1.5f, 0.3f);
            }
            case "favc" -> {
                ModuleInfo.toggleFav((Module) h[5]);
                OverUi.sound(1.7f, 0.25f);
                Config.save();
            }
            case "set" -> {
                Setting st = (Setting) h[5];
                switch (st.type) {
                    case TOGGLE -> {
                        st.value = st.on() ? 0 : 1;
                        OverUi.sound(st.on() ? 1.8f : 1.35f, 0.25f);
                    }
                    case BUTTON -> {
                        if (button == 0 && st.action != null) {
                            OverUi.sound(1.5f, 0.3f);
                            st.action.run();
                            if (MinecraftClient.getInstance().currentScreen != this) return true;
                        }
                    }
                    case BIND -> binding = st;
                    case TEXT -> typing = st;
                    default -> { }
                }
                Config.save();
            }
            case "slider" -> {
                if (button == 0) {
                    dragKind = 0;
                    dragging = (Setting) h[5];
                    dragX = (float) h[6];
                    dragW = (float) h[7];
                    drag();
                }
            }
            case "sv", "huebar" -> {
                dragKind = h[0].equals("sv") ? 1 : 2;
                dragging = (Setting) h[5];
                dragModule = (Module) h[6];
                dragX = (float) h[7];
                dragY = (float) h[8];
                dragW = (float) h[9];
                dragH = (float) h[10];
                drag();
            }
            case "preset" -> {
                setColor((Module) h[6], (Setting) h[5], (int) h[7]);
                OverUi.sound(1.7f, 0.25f);
                Config.save();
            }
            case "hex" -> {
                hexEdit = (Setting) h[5];
                hexModule = (Module) h[6];
                hexText = "";
            }
            case "colreset" -> {
                Setting st = (Setting) h[5];
                if (st.rgbDef < 0) ((Module) h[6]).settings.forEach(o -> { if (o.id.equals("sat")) o.value = o.def; });
                st.value = st.def;
                st.rgb = st.rgbDef;
                OverUi.sound(1.35f, 0.25f);
                Config.save();
            }
            case "fold" -> unfoldToggle((Setting) h[5]);
            case "option" -> {
                Setting st = (Setting) h[5];
                st.value = (int) h[6];
                modeOpen.put(st, false);
                OverUi.sound(1.7f, 0.25f);
                Config.save();
            }
            case "configs" -> {
                view = view == 1 ? 0 : 1;
                menuOpen = false;
                OverUi.sound(1.3f, 0.3f);
            }
            case "wardrobe" -> {
                Config.save();
                MinecraftClient.getInstance().setScreen(new CosmeticsScreen());
            }
            case "hudedit" -> {
                Config.save();
                MinecraftClient.getInstance().setScreen(new HudEditor());
            }
            case "restart" -> {
                Config.save();
                MinecraftClient.getInstance().setScreen(new SetupScreen());
            }
            case "menuSettings" -> {
                menuOpen = !menuOpen;
                view = 0;
                search = "";
                scroll = scrollTo = 0;
                anim.put("in", 0f);
                OverUi.sound(1.25f, 0.3f);
            }
            case "cfgNew" -> {
                int n = 1;
                List<String[]> list = Config.profiles();
                while (true) {
                    String nm = "Конфиг " + n;
                    if (list.stream().noneMatch(p -> p[0].equalsIgnoreCase(nm))) break;
                    n++;
                }
                Config.saveProfile("Конфиг " + n);
                OverUi.sound(1.5f, 0.3f);
            }
            case "cfg" -> {
                if (button == 0) Config.loadProfile((String) h[5]);
                else if (button == 1) Config.deleteProfile((String) h[5]);
                OverUi.sound(button == 0 ? 1.5f : 0.8f, 0.3f);
            }
            default -> { }
        }
        return true;
    }

    private void onDrag(double mouseX, double mouseY) {
        mouse(mouseX, mouseY);
        if (dragging != null) drag();
    }

    private void onRelease() {
        if (dragging != null) Config.save();
        dragging = null;
    }

    private boolean onScroll(double mouseX, double mouseY, double v) {
        mouse(mouseX, mouseY);
        if (view == 1) cfgScroll -= (float) v * 22;
        else scrollTo -= (float) v * 28;
        return true;
    }

    // ================= клавиатура =================
    private void hexType(String t) {
        for (char c : t.toCharArray()) if (Character.digit(c, 16) >= 0 && c < 128 && hexText.length() < 6) hexText += Character.toUpperCase(c);
        if (hexText.length() < 6) return;
        setColor(hexModule, hexEdit, Integer.parseInt(hexText, 16));
        hexEdit = null;
        Config.save();
    }

    private boolean onChar(char c) {
        if (c < 32) return false;
        if (hexEdit != null) {
            hexType(String.valueOf(c));
            return true;
        }
        if (typing != null) {
            if (typing.text.length() < 48) typing.text += c;
            return true;
        }
        if (bindModule != null || binding != null) return true;
        // поиск только когда поле в фокусе: иначе WASD при ходьбе с открытым меню начинали поиск
        if (searchFocus) {
            if (search.length() < 32) search += c;
            view = 0;
            menuOpen = false;
            scroll = scrollTo = 0;
            return true;
        }
        return false;
    }

    private Boolean onKey(int keyCode) {
        boolean clear = keyCode == 256 || keyCode == 259 || keyCode == 261;
        if (bindModule != null) {
            bindModule.key = clear ? -1 : keyCode;
            bindModule = null;
            OverUi.sound(1.5f, 0.3f);
            Config.save();
            return true;
        }
        if (binding != null) {
            binding.value = clear ? -1 : keyCode;
            binding = null;
            Config.save();
            return true;
        }
        if (hexEdit != null) {
            if (keyCode == 259 && !hexText.isEmpty()) hexText = hexText.substring(0, hexText.length() - 1);
            else if (keyCode == 86 && (dev.overvisuals.Compat.keyDown(341) || dev.overvisuals.Compat.keyDown(345))) {
                hexText = "";
                hexType(MinecraftClient.getInstance().keyboard.getClipboard());
            } else if (keyCode == 256 || keyCode == 257) hexEdit = null;
            return true;
        }
        if (typing != null) {
            if (keyCode == 259 && !typing.text.isEmpty()) typing.text = typing.text.substring(0, typing.text.length() - 1);
            if (keyCode == 257 || keyCode == 256) {
                typing = null;
                Config.save();
            }
            return true;
        }
        boolean ctrl = dev.overvisuals.Compat.keyDown(341) || dev.overvisuals.Compat.keyDown(345);
        if (ctrl && keyCode == 70) {
            searchFocus = true;
            return true;
        }
        if (searchFocus || !search.isEmpty()) {
            Module first = firstMatch();
            if (keyCode == 258 && first != null) {
                search = first.name;
                return true;
            }
            if ((keyCode == 257 || keyCode == 335) && first != null) {
                toggle(first);
                return true;
            }
            if (keyCode == 259) {
                if (!search.isEmpty()) search = search.substring(0, search.length() - 1);
                return true;
            }
        }
        if (keyCode == 256) {
            if (searchFocus || !search.isEmpty()) {
                search = "";
                searchFocus = false;
                return true;
            }
            if (view != 0 || menuOpen) {
                view = 0;
                menuOpen = false;
                return true;
            }
            close();
            return true;
        }
        if (keyCode == 344) {
            close();
            return true;
        }
        return null;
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
        OverUi.sound(0.95f, 0.3f);
    }

    /** Для автоматических скриншотов: раскрыть список или палитру. */
    public void debugFold(Setting st) { modeOpen.clear(); modeOpen.put(st, true); reveal = st; }

    /** Для автоматических скриншотов: раскрыть ещё одну плитку. */
    public void debug2(String id) { for (Module m : Modules.ALL) if (m.id.equals(id)) { open.add(m); anim.put("ex" + m.id, 1f); } }

    /** Для автоматических скриншотов. */
    public void debug(int category, String openId, String q, boolean cfg) {
        shown = 1;
        cat = category;
        search = q == null ? "" : q;
        searchFocus = q != null;
        view = cfg ? 1 : 0;
        menuOpen = "menu".equals(openId);
        open.clear();
        if (openId != null) for (Module m : Modules.ALL) if (m.id.equals(openId)) { open.add(m); anim.put("ex" + m.id, 1f); }
        anim.put("in", 1f);
    }

    // ================= ввод, зависящий от версии =================
    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) { return onClick(click.x(), click.y(), click.button()); }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double deltaX, double deltaY) {
        onDrag(click.x(), click.y());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) { return onScroll(mouseX, mouseY, vertical); }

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

}
