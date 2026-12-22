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
 * В центре: список функций раздела с переключателями. ЛКМ - выбрать, ПКМ - вкл/выкл, СКМ - клавиша.
 * Справа: свойства выбранной функции - описание, клавиша, избранное и все параметры.
 */
public class DeckGui extends Screen {
    private static final float W = 780, H = 470, SIDE = 184, HEAD = 58, LISTW = 270, ROWH = 40, ROW = 26;
    private static final String[] CATS = {"Визуалы", "Игрок", "HUD", "Утилиты", "Включённые", "Избранное"};
    private static final String[] ICONS = {"eye", "player", "hud", "grid", "power", "star"};
    private static final int[] TABS = {0, 4, 1, 2, -2, -3};
    private static final String[][] ACTIONS = {{"configs", "Конфиги", "folder"}, {"wardrobe", "Гардероб", "shirt"},
            {"hudedit", "Редактор HUD", "hud"}};

    private static final int BG_TOP = 0xF6121218, BG_BOT = 0xF60B0B0F, TXT = 0xFFF2F2F5, LINE = 0x12FFFFFF;
    /** Фон карточек: в стиле Liquid Glass - полупрозрачное стекло. */
    private static int CARD = 0xFF15151B;
    private static int INS = 0xFF121215;
    private static Module sel;
    private float insScroll, insTo;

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
    private float dragX, dragW;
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
            inspector(mx0 + LISTW, y, current(shownModules()));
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
        text(7, fit(7, sub, LISTW - 30), x + 18, y + 21 + fH(13), Draw.alpha(TXT, 0.38f));
    }

    // ---------- список функций: строки с переключателем ----------
    private List<Module> shownModules() { return modules(cat); }

    /** Функция в панели свойств: выбранная, а если её нет в списке - первая. */
    private Module current(List<Module> list) {
        if (menuOpen) return Modules.MENU;
        if (sel != null && (list.contains(sel) || !search.isEmpty() && list.isEmpty())) return sel;
        if (sel != null && list.contains(sel)) return sel;
        return list.isEmpty() ? null : list.get(0);
    }

    private void listPane(float x, float y) {
        List<Module> list = shownModules();
        Module cur = current(list);
        float top = y + HEAD, h = H - HEAD - 10, rw = LISTW - 20;
        float content = list.size() * (ROWH + 2) - 2;
        scrollTo = Math.max(0, Math.min(Math.max(0, content - h), scrollTo));
        scroll += (scrollTo - scroll) * Math.min(1, dt * 14);
        boolean live = hit(x, top, LISTW, h);
        scissor(x, top - 1, LISTW, h + 1);
        if (list.isEmpty()) {
            String e = !search.isEmpty() ? "Ничего не найдено" : TABS[cat] == -3 ? "Здесь пока пусто" : TABS[cat] == -2 ? "Ничего не включено" : "Пусто";
            String e2 = TABS[cat] == -3 && search.isEmpty() ? "Добавьте функцию звёздочкой в её свойствах" : "";
            if (TABS[cat] == -3 && search.isEmpty()) star(x + LISTW / 2f, top + 54, 12, Draw.alpha(TXT, 0.25f), false);
            text(9, e, x + LISTW / 2f - fW(9, e) / 2f, top + 76, Draw.alpha(TXT, 0.55f));
            if (!e2.isEmpty()) for (String s : wrap(7, e2, LISTW - 50, 2)) {
                text(7, s, x + LISTW / 2f - fW(7, s) / 2f, top + 80 + fH(9) + (s == e2 ? 0 : 0), Draw.alpha(TXT, 0.35f));
                top += fH(7) + 2;
            }
        }
        float swap = approach("in", 1, 9);
        float selTo = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i) == cur && !menuOpen) selTo = top + i * (ROWH + 2) - scroll;
        float sa = animate("rowSelA", selTo >= 0, 14);
        float sy = selTo >= 0 ? approach("rowSelY", selTo, 18) : anim.getOrDefault("rowSelY", top);
        if (Math.abs(sy - selTo) > 120) { anim.put("rowSelY", selTo); sy = selTo; }
        if (sa > 0.01f) rect(x + 10, sy, rw, ROWH, 8, Draw.alpha(0xFFFFFFFF, 0.055f * sa));
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            float ry = top + i * (ROWH + 2) - scroll;
            if (ry + ROWH < top - 1 || ry > top + h) continue;
            float k = ease(swap * 1.6f - i * 0.025f);
            float fade = Draw.fade;
            Draw.fade = fade * k;
            row(m, x + 10, ry + (1 - k) * 4, rw, live, m == cur && !menuOpen);
            Draw.fade = fade;
        }
        ctx.disableScissor();
        if (content > h) {
            float bh = Math.max(24, h * h / content), by = top + (h - bh) * (scroll / Math.max(1, content - h));
            rect(x + LISTW - 5, by, 1.5f, bh, 0.75f, 0x1EFFFFFF);
        }
    }

    private void sw(float x, float y, float w, float hgt, float on) {
        rect(x, y, w, hgt, hgt / 2f, mix(0xFF26262C, acc(), on));
        float r = hgt / 2f - 1.6f;
        Draw.circle(ctx, (x + hgt / 2f + (w - hgt) * on) * u, (y + hgt / 2f) * u, r * u, mix(0xFF8C8C95, onAcc(), on));
    }

    private void row(Module m, float x, float y, float w, boolean live, boolean selected) {
        boolean hv = live && hit(x, y, w, ROWH);
        float hh = animate("ch" + m.id, hv && !selected), on = animate("on" + m.id, m.enabled, 12);
        if (hh > 0.01f) rect(x, y, w, ROWH, 8, Draw.alpha(0xFFFFFFFF, 0.03f * hh));
        Long f = flash.get(m);
        if (f != null) {
            float t = (System.currentTimeMillis() - f) / 450f;
            if (t >= 1) flash.remove(m);
            else rect(x, y, w, ROWH, 8, Draw.alpha(0xFFFFFFFF, 0.05f * (1 - t)));
        }
        hits.add(new Object[]{"card", x, y, w, ROWH, m});
        float sx = x + w - 10 - 20, sy = y + (ROWH - 11) / 2f;
        sw(sx, sy, 20, 11, on);
        hits.add(new Object[]{"sw", sx - 4, y + 6, 28f, ROWH - 12, m});
        float right = 10 + 20 + 8;
        if (m.key != -1) {
            String kn = keyName(m.key);
            float kw = fW(6.3f, kn) + 8;
            rect(x + w - right - kw, y + (ROWH - 13) / 2f, kw, 13, 4, 0x0DFFFFFF);
            textMid(6.3f, kn, x + w - right - kw + 4, y + (ROWH - 13) / 2f, 13, Draw.alpha(TXT, 0.5f));
            right += kw + 6;
        }
        if (ModuleInfo.fav(m)) {
            star(x + w - right - 4, y + ROWH / 2f, 3.6f, 0xFFE8C15A, true);
            right += 13;
        }
        boolean binding = bindModule == m;
        String name = binding ? "Нажмите клавишу..." : m.name;
        String desc = ModuleInfo.desc(m);
        int nc = binding ? acc() : mix(Draw.alpha(TXT, 0.66f + 0.2f * hh), TXT, Math.max(on, selected ? 1 : 0));
        if (desc.isBlank()) textMid(8.5f, fit(8.5f, name, w - right - 12), x + 12, y, ROWH, nc);
        else {
            float ny = y + (ROWH - fH(8.5f) - fH(6.8f) - 2) / 2f;
            text(8.5f, fit(8.5f, name, w - right - 12), x + 12, ny, nc);
            text(6.8f, fit(6.8f, desc, w - right - 12), x + 12, ny + fH(8.5f) + 2, Draw.alpha(TXT, selected ? 0.48f : 0.34f));
        }
    }

    // ---------- панель свойств выбранной функции ----------
    private void inspector(float x, float y, Module m) {
        float ix = x, iy = y + 10, iw = W - SIDE - LISTW - 10, ih = H - 20;
        rect(ix, iy, iw, ih, 10, INS);
        outline(ix, iy, iw, ih, 10, 0.5f, 0x0CFFFFFF);
        if (m == null) {
            String e = "Выберите функцию";
            text(9, e, ix + iw / 2f - fW(9, e) / 2f, iy + ih / 2f - 6, Draw.alpha(TXT, 0.35f));
            return;
        }
        if (anim.get("insFor") == null || anim.get("insFor") != System.identityHashCode(m)) {
            anim.put("insFor", (float) System.identityHashCode(m));
            anim.put("insIn", 0f);
            insScroll = insTo = 0;
        }
        float in = ease(approach("insIn", 1, 10));
        float fade = Draw.fade;
        Draw.fade = fade * in;
        float pad = 18, cx = ix + pad, cw = iw - pad * 2;
        // высота содержимого для прокрутки
        String desc = m == Modules.MENU ? "Внешний вид и поведение этого меню." : ModuleInfo.desc(m);
        List<String> dl = wrap(7.6f, desc, cw, 5);
        float setH = 0;
        for (Setting st : m.settings) if (st.shown()) setH += rowH(st);
        float headH = 16 + fH(14) + 8 + dl.size() * (fH(7.6f) + 2) + (m == Modules.MENU ? 6 : 34) + 18 + fH(6.5f) + 6;
        float content = headH + Math.max(setH, 30) + 14;
        insTo = Math.max(0, Math.min(Math.max(0, content - ih), insTo));
        insScroll += (insTo - insScroll) * Math.min(1, dt * 14);
        scissor(ix, iy + 1, iw, ih - 2);
        float cy = iy + pad - insScroll + (1 - in) * 5;
        text(6.5f, catName(m), cx, cy, Draw.alpha(TXT, 0.36f));
        cy += 12;
        boolean binding = bindModule == m;
        text(14, fit(14, m.name, cw - 40), cx, cy, TXT);
        if (m != Modules.MENU) {
            float on = animate("on" + m.id, m.enabled, 12);
            float sx = cx + cw - 26, sy = cy + (fH(14) - 14) / 2f;
            sw(sx, sy, 26, 14, on);
            hits.add(new Object[]{"sw", sx - 4, sy - 4, 34f, 22f, m});
        }
        cy += fH(14) + 8;
        for (String s : dl) {
            text(7.6f, s, cx, cy, Draw.alpha(TXT, 0.52f));
            cy += fH(7.6f) + 2;
        }
        if (m != Modules.MENU) {
            cy += 10;
            // клавиша и избранное - аккуратные кнопки-чипы
            String kn = binding ? "Нажмите клавишу..." : m.key == -1 ? "Назначить клавишу" : "Клавиша: " + keyName(m.key);
            float kw = fW(7, kn) + 22;
            chip(cx, cy, kw, kn, "key", binding, m);
            boolean fav = ModuleInfo.fav(m);
            String fv = fav ? "В избранном" : "В избранное";
            float fw = fW(7, fv) + 26;
            chip(cx + kw + 6, cy, fw, fv, "favc", fav, m);
            star(cx + kw + 6 + 11, cy + 9, 3.6f, fav ? 0xFFE8C15A : Draw.alpha(TXT, 0.45f), fav);
            outline(cx + 6.5f, cy + 5.5f, 8, 7, 1.8f, 0.6f, Draw.alpha(TXT, 0.5f));
            rect(cx + 8.5f, cy + 10f, 4, 0.7f, 0, Draw.alpha(TXT, 0.5f));
            cy += 24;
        }
        cy += 10;
        rect(cx, cy, cw, 0.5f, 0, LINE);
        cy += 10;
        text(6.5f, "Параметры", cx, cy, Draw.alpha(TXT, 0.36f));
        cy += fH(6.5f) + 6;
        boolean inner = hit(ix, iy, iw, ih) && in > 0.9f;
        int from = hits.size();
        boolean any = false;
        for (Setting st : m.settings) {
            if (!st.shown()) continue;
            any = true;
            float rh = rowH(st);
            setting(m, st, cx - 4, cy, cw + 8, rh, inner);
            cy += rh;
        }
        if (!any) text(7.5f, "Дополнительных параметров нет", cx, cy + 4, Draw.alpha(TXT, 0.3f));
        clipHits(from, iy, ih);
        ctx.disableScissor();
        Draw.fade = fade;
        if (content > ih) {
            float bh = Math.max(24, ih * ih / content), by = iy + (ih - bh) * (insScroll / Math.max(1, content - ih));
            rect(ix + iw - 5, by + 2, 1.5f, bh - 4, 0.75f, 0x1EFFFFFF);
        }
    }

    private void chip(float x, float y, float w, String label, String id, boolean act, Module m) {
        boolean hv = hit(x, y, w, 18);
        float hh = animate("chip" + id, hv);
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

    private float rowH(Setting st) {
        return switch (st.type) {
            case SLIDER, HUE -> 31;
            case MODE -> 21 + (8 + st.modes.length * 13) * anim.getOrDefault("mo" + System.identityHashCode(st), 0f);
            default -> 21;
        };
    }

    private void setting(Module m, Setting st, float x, float y, float pw, float h, boolean canHover) {
        float lp = 4, w = pw - 2 * lp;
        boolean hv = canHover && hit(x, y, pw, Math.min(h, st.type == Setting.Type.MODE ? 21 : h));
        float hh = animate("s" + m.id + st.id, hv);
        if (hh > 0.01f) rect(x - 2, y + 1, pw + 4, Math.min(h, st.type == Setting.Type.MODE ? 21 : h) - 2, 6, Draw.alpha(0xFFFFFFFF, 0.025f * hh));
        int name = Draw.alpha(TXT, 0.78f + 0.22f * hh);
        switch (st.type) {
            case TOGGLE -> {
                textMid(8, fit(8, st.name, w - 26), x + lp, y, 21, name);
                float on = animate("t" + m.id + st.id, st.on(), 12);
                float tx = x + pw - lp - 18, ty = y + 6;
                rect(tx, ty, 18, 9, 4.5f, mix(0xFF2A2A31, acc(), on));
                rect(tx + 1 + 9 * on, ty + 1, 7, 7, 3.5f, mix(0xFF8A8A93, onAcc(), on));
                hits.add(new Object[]{"set", x, y, pw, h, st});
            }
            case SLIDER -> {
                String v = st.step < 1 ? String.format(Locale.ROOT, "%.1f", st.value) : String.valueOf(st.i());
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
                int col = m.color() | 0xFF000000;
                text(8, fit(8, st.name, w - 12), x + lp, y + 12 - fH(8), name);
                Draw.circle(ctx, (x + lp + w - 4) * u, (y + 12 - fH(8) / 2f) * u, 3.5f * u, col);
                float ty = y + h - 13;
                int n = 24;
                for (int i = 0; i < n; i++)
                    rect(x + lp + w * i / n, ty + 0.5f, w / n + 0.4f, 3, i == 0 || i == n - 1 ? 1.5f : 0, java.awt.Color.HSBtoRGB(i / (float) n, 0.55f, 0.95f) | 0xFF000000);
                float t = (float) (st.value / 360.0);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 2) * u, 4 * u, 0xFFFFFFFF);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 2) * u, 2.6f * u, col);
                hits.add(new Object[]{"hue", x, y, pw, h, st, x + lp, w});
            }
            case MODE -> {
                String v = st.modes[Math.max(0, Math.min(st.modes.length - 1, st.i()))];
                textMid(8, fit(8, st.name, w * 0.5f), x + lp, y, 21, name);
                String vv = fit(7.5f, v, w * 0.46f);
                float vw = fW(7.5f, vv) + 10;
                rect(x + lp + w - vw, y + 4, vw, 13, 4, mix(0x0EFFFFFF, 0x1CFFFFFF, hh));
                textMid(7.5f, vv, x + lp + w - vw + 5, y + 4, 13, TXT);
                hits.add(new Object[]{"mode", x, y, pw, 21f, st});
                float ex = h - 21;
                if (ex > 0.5f) {
                    rect(x + lp - 1, y + 20, w + 2, Math.min(ex - 2, 6 + st.modes.length * 13), 6, 0x40000000);
                    scissor(x, y + 20, pw, ex - 1);
                    float oy = y + 23;
                    for (int i = 0; i < st.modes.length; i++) {
                        boolean sel = i == st.i(), oh = canHover && hit(x + lp, oy, w, 13);
                        float ohh = animate("mopt" + System.identityHashCode(st) + i, oh);
                        if (ohh > 0.01f) rect(x + lp + 2, oy, w - 4, 13, 4, Draw.alpha(0xFFFFFFFF, 0.05f * ohh));
                        if (sel) Draw.circle(ctx, (x + lp + 7) * u, (oy + 6.5f) * u, 1.8f * u, acc());
                        textMid(7.5f, fit(7.5f, st.modes[i], w - 18), x + lp + 13, oy, 13, sel ? TXT : Draw.alpha(TXT, 0.55f + 0.35f * ohh));
                        if (Boolean.TRUE.equals(modeOpen.get(st))) hits.add(new Object[]{"option", x + lp, oy, w, 13f, st, i});
                        oy += 13;
                    }
                    ctx.disableScissor();
                }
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
        if (st.type == Setting.Type.HUE) {
            st.value = Math.round(t * 360);
            st.rgb = -1;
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
                if (button == 0) {
                    if (sel != m || menuOpen) OverUi.sound(1.25f, 0.22f);
                    sel = m;
                    menuOpen = false;
                } else if (button == 1) toggle(m);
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
            case "slider", "hue" -> {
                if (button == 0) {
                    dragging = (Setting) h[5];
                    dragX = (float) h[6];
                    dragW = (float) h[7];
                    drag();
                }
            }
            case "mode" -> {
                Setting st = (Setting) h[5];
                if (button == 1) {
                    st.value = (st.i() + 1) % st.modes.length;
                    Config.save();
                } else modeOpen.put(st, !Boolean.TRUE.equals(modeOpen.get(st)));
                OverUi.sound(1.6f, 0.25f);
            }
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
        else if (mx > wx + SIDE + LISTW) insTo -= (float) v * 28;
        else scrollTo -= (float) v * 28;
        return true;
    }

    // ================= клавиатура =================
    private boolean onChar(char c) {
        if (c < 32) return false;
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

    /** Для автоматических скриншотов. */
    public void debug(int category, String openId, String q, boolean cfg) {
        shown = 1;
        cat = category;
        search = q == null ? "" : q;
        searchFocus = q != null;
        view = cfg ? 1 : 0;
        menuOpen = "menu".equals(openId);
        open.clear();
        if (openId != null) for (Module m : Modules.ALL) if (m.id.equals(openId)) sel = m;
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
