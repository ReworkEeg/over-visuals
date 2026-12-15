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
 * Основное меню «Deck»: строгое окно без лишнего.
 * Сверху - вкладки разделов, поиск и кнопки (конфиги, гардероб, редактор HUD, настройки меню).
 * Ниже - функции в две колонки: ЛКМ включает, ПКМ раскрывает настройки прямо под функцией, СКМ - клавиша.
 */
public class DeckGui extends Screen {
    private static final float W = 600, H = 390, HEAD = 44, CARD_H = 30, GAP = 6;
    private static final String[] CATS = {"Визуалы", "Игрок", "HUD", "Утилиты"};
    private static final int[] TABS = {0, 4, 1, 2};
    private static final String[][] ACTIONS = {{"configs", "Конфиги", "folder"}, {"wardrobe", "Гардероб", "shirt"},
            {"hudedit", "Редактор HUD", "hud"}, {"menuSettings", "Настройки меню", "gear"}};

    private static final int BG = 0xF50E0E12, CARD = 0xFF151519, TXT = 0xFFF1F1F4, LINE = 0x10FFFFFF;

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

    public DeckGui() {
        super(Text.literal("Over Visuals"));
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

    private float fW(float s, String t) { return font(s).width(t) / u; }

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

    private void text(float s, String t, float x, float y, int c) { Draw.text(ctx, font(s), t, x * u, y * u, c); }

    private void textMid(float s, String t, float x, float y, float h, int c) { text(s, t, x, y + (h - fH(s)) / 2f, c); }

    private String fit(float s, String t, float w) {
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
        for (Module m : Modules.ALL) {
            if (m == Modules.MENU || m.hidden) continue;
            if (q.isEmpty()) {
                if (TABS[c] == -2 ? !m.enabled : m.tab() != TABS[c]) continue;
            } else if (!matches(m, q)) continue;
            list.add(m);
        }
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    private int[] counts(int c) {
        int on = 0, all = 0;
        for (Module m : Modules.ALL) {
            if (m == Modules.MENU || m.hidden) continue;
            if (TABS[c] == -2) {
                all++;
                if (m.enabled) on++;
            } else if (m.tab() == TABS[c]) {
                all++;
                if (m.enabled) on++;
            }
        }
        return new int[]{on, all};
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

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        int a = (int) (0x70 * ease(shown));
        context.fill(0, 0, width, height, a << 24);
    }

    @Override
    public void tick() {
        super.tick();
        // ходить с открытым меню, пока ничего не печатаем
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || searchFocus || typing != null || !search.isEmpty()) return;
        for (var key : new net.minecraft.client.option.KeyBinding[]{mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey, mc.options.jumpKey}) {
            var bound = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(key);
            if (bound.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM)
                key.setPressed(dev.overvisuals.Compat.keyDown(bound.getCode()));
        }
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        if (Modules.MENU.i("type") != 0 && !closing) {
            Config.save();
            MinecraftClient.getInstance().setScreen(ClickGui.menu());
            return;
        }
        renderBackground(c, mouseX, mouseY, delta);
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        shown = Math.max(0, Math.min(1, shown + (closing ? -dt / 0.18f : dt / 0.3f)));
        if (closing && shown <= 0) {
            Draw.fade = 1;
            super.close();
            return;
        }
        mouse(mouseX, mouseY);
        ctx = c;
        hits.clear();
        if (dragging != null) drag();
        Draw.begin(c);
        float base = Draw.fade;
        float k = ease(shown);
        Draw.fade = base * k;
        float x = wx, y = wy + (1 - k) * 10;
        for (int i = 3; i >= 1; i--) rect(x - i * 4, y - i * 4 + 4, W + i * 8, H + i * 8, 14 + i * 4, Draw.alpha(0xFF000000, 0.07f));
        rect(x, y, W, H, 14, BG);
        outline(x, y, W, H, 14, 0.5f, 0x14FFFFFF);
        header(x, y);
        rect(x, y + HEAD, W, 0.8f, 0, LINE);
        if (view == 1) configs(x, y + HEAD);
        else list(x, y + HEAD);
        bindOverlay(x, y);
        Draw.fade = base;
        Draw.end(c);
    }

    // ---------- шапка: логотип, вкладки, поиск, кнопки ----------
    private void header(float x, float y) {
        Hud.logo(ctx, (x + 22) * u, (y + HEAD / 2f) * u, 6 * u, u * 0.7f, TXT);
        textMid(10, "Over Visuals", x + 34, y, HEAD, TXT);
        float tx = x + 34 + fW(10, "Over Visuals") + 26;
        float ulX = 0, ulW = 0;
        boolean tabsActive = view == 0 && search.isEmpty();
        for (int i = 0; i < CATS.length; i++) {
            float w = fW(8.5f, CATS[i]);
            boolean act = tabsActive && cat == i, hv = hit(tx - 6, y + 8, w + 12, HEAD - 16);
            float a = animate("tab" + i, act, 12), hh = animate("tabh" + i, hv);
            textMid(8.5f, CATS[i], tx, y, HEAD, mix(Draw.alpha(TXT, 0.45f + 0.25f * hh), TXT, a));
            hits.add(new Object[]{"cat", tx - 6, y + 8, w + 12, HEAD - 16, i});
            if (act) {
                ulX = tx;
                ulW = w;
            }
            tx += w + 18;
        }
        // подчёркивание активной вкладки плавно переезжает
        float ua = animate("ul", tabsActive, 12);
        if (ulW > 0) {
            float px = approach("ulx", ulX, 16), pw = approach("ulw", ulW, 16);
            rect(px, y + HEAD - 2, pw, 2, 1, Draw.alpha(acc(), ua));
        } else if (ua > 0.01f) rect(anim.getOrDefault("ulx", 0f), y + HEAD - 2, anim.getOrDefault("ulw", 0f), 2, 1, Draw.alpha(acc(), ua));

        // кнопки справа
        float bx = x + W - 14 - 22;
        for (int i = ACTIONS.length - 1; i >= 0; i--) {
            boolean act = (i == 0 && view == 1) || (i == 3 && menuOpen);
            boolean hv = hit(bx, y + 11, 22, 22);
            float hh = animate("act" + i, hv), a = animate("acta" + i, act);
            rect(bx, y + 11, 22, 22, 6, Draw.alpha(0xFFFFFFFF, 0.06f * hh + 0.08f * a));
            OverUi.icon(ctx, ACTIONS[i][2], (bx + 11) * u, (y + 22) * u, 4.6f * u, mix(Draw.alpha(TXT, 0.5f + 0.4f * hh), TXT, a), BG);
            hits.add(new Object[]{ACTIONS[i][0], bx, y + 11, 22f, 22f, null});
            if (hv) tip = ACTIONS[i][1];
            bx -= 26;
        }
        // поиск
        float sw0 = 140, sx = bx - sw0 + 18, sy = y + 11;
        float sf = animate("sfocus", searchFocus, 12);
        boolean sh = hit(sx, sy, sw0, 22);
        rect(sx, sy, sw0, 22, 6, mix(0xFF16161B, 0xFF1C1C22, Math.max(sf, sh ? 0.5f : 0)));
        outline(sx, sy, sw0, 22, 6, 0.5f, Draw.alpha(acc(), 0.08f + 0.4f * sf));
        OverUi.icon(ctx, "search", (sx + 11) * u, (sy + 11) * u, 4 * u, Draw.alpha(TXT, 0.45f + 0.4f * sf), 0xFF16161B);
        String q = search.isEmpty() ? "Поиск" : fit(8, search, sw0 - 30);
        textMid(8, q, sx + 21, sy, 22, search.isEmpty() ? Draw.alpha(TXT, 0.35f) : TXT);
        if (searchFocus && System.currentTimeMillis() / 500 % 2 == 0)
            rect(sx + 21 + (search.isEmpty() ? 0 : fW(8, q)) + 1, sy + 6, 0.8f, 10, 0.4f, TXT);
        hits.add(new Object[]{"search", sx, sy, sw0, 22f, null});
        // подсказка к кнопке
        if (!tip.isEmpty()) {
            float tw = fW(7, tip) + 12;
            float ttx = Math.min(x + W - tw - 6, mx - tw / 2f);
            rect(ttx, y + HEAD + 4, tw, 15, 5, 0xF0202027);
            textMid(7, tip, ttx + 6, y + HEAD + 4, 15, TXT);
            tip = "";
        }
    }

    // ---------- список функций: две колонки карточек ----------
    private List<Module> shownModules() {
        if (menuOpen) return List.of(Modules.MENU);
        return modules(cat);
    }

    private float cardH(Module m) {
        float k = anim.getOrDefault("open" + m.id, 0f);
        if (k <= 0.001f) return CARD_H;
        return CARD_H + k * innerH(m);
    }

    private float innerH(Module m) {
        float h = 4 + descLines(m) * (fH(7) + 1.5f) + 6;
        for (Setting st : m.settings) if (st.shown()) h += rowH(st);
        return h + 6;
    }

    private int descLines(Module m) { return Math.min(3, wrap(7, ModuleInfo.desc(m), colW() - 24, 3).size()); }

    private float colW() { return (W - 28 - GAP) / 2f; }

    private void list(float x, float y) {
        List<Module> list = shownModules();
        for (Module m : list) {
            animate("open" + m.id, open.contains(m) || menuOpen, 12);
            for (Setting st : m.settings) if (st.type == Setting.Type.MODE) animate("mo" + System.identityHashCode(st), Boolean.TRUE.equals(modeOpen.get(st)), 12);
        }
        float top = y + 12, h = H - HEAD - 12 - 12, cw = colW();
        float[] colY = {0, 0};
        float[][] pos = new float[list.size()][];
        for (int i = 0; i < list.size(); i++) {
            int col = i % 2;
            pos[i] = new float[]{col, colY[col]};
            colY[col] += cardH(list.get(i)) + GAP;
        }
        float content = Math.max(colY[0], colY[1]) - GAP;
        scrollTo = Math.max(0, Math.min(Math.max(0, content - h), scrollTo));
        scroll += (scrollTo - scroll) * Math.min(1, dt * 14);
        boolean live = hit(x, top, W, h);
        scissor(x, top - 1, W, h + 2);
        if (list.isEmpty()) {
            String e = search.isEmpty() ? "Пусто" : "Ничего не найдено";
            textMid(9, e, x + W / 2f - fW(9, e) / 2f, top + 40, 20, Draw.alpha(TXT, 0.4f));
        }
        float swap = approach("in", 1, 9);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            float cx = x + 14 + pos[i][0] * (cw + GAP), cy = top + pos[i][1] - scroll;
            float ch = cardH(m);
            if (cy + ch < top || cy > top + h) continue;
            float k = ease(swap * 1.5f - i * 0.03f);
            float fade = Draw.fade;
            Draw.fade = fade * k;
            card(m, cx, cy + (1 - k) * 6, cw, ch, live);
            Draw.fade = fade;
        }
        ctx.disableScissor();
        if (content > h) {
            float bh = Math.max(24, h * h / content), by = top + (h - bh) * (scroll / Math.max(1, content - h));
            rect(x + W - 6, by, 2, bh, 1, 0x26FFFFFF);
        }
    }

    private void card(Module m, float x, float y, float w, float h, boolean live) {
        boolean hv = live && hit(x, y, w, CARD_H);
        float hh = animate("ch" + m.id, hv), on = animate("on" + m.id, m.enabled, 12);
        float ok = anim.getOrDefault("open" + m.id, 0f);
        rect(x, y, w, h, 9, mix(CARD, 0xFF1B1B21, Math.max(hh, ok * 0.4f)));
        if (m != Modules.MENU) {
            Long f = flash.get(m);
            if (f != null) {
                float t = (System.currentTimeMillis() - f) / 400f;
                if (t >= 1) flash.remove(m);
                else rect(x, y, w, CARD_H, 9, Draw.alpha(acc(), 0.12f * (1 - t)));
            }
        }
        boolean binding = bindModule == m;
        String name = binding ? "Нажмите клавишу..." : m.name;
        float right = 12;
        if (m != Modules.MENU) {
            // переключатель
            float sx = x + w - 12 - 22, sy = y + (CARD_H - 12) / 2f;
            rect(sx, sy, 22, 12, 6, mix(0xFF2A2A31, acc(), on));
            Draw.circle(ctx, (sx + 6 + 10 * on) * u, (sy + 6) * u, 4.4f * u, mix(0xFF8A8A93, onAcc(), on));
            right = 12 + 22 + 8;
        }
        if (m.key != -1 && !binding) {
            String kn = keyName(m.key);
            float kw = fW(6.5f, kn) + 8;
            rect(x + w - right - kw, y + (CARD_H - 13) / 2f, kw, 13, 4, 0x14FFFFFF);
            textMid(6.5f, kn, x + w - right - kw + 4, y + (CARD_H - 13) / 2f, 13, Draw.alpha(TXT, 0.55f));
            right += kw + 6;
        }
        textMid(8.5f, fit(8.5f, name, w - right - 16), x + 12, y, CARD_H, binding ? acc() : mix(Draw.alpha(TXT, 0.62f + 0.2f * hh), TXT, Math.max(on, m == Modules.MENU ? 1 : 0)));
        hits.add(new Object[]{"card", x, y, w, CARD_H, m});
        if (ok > 0.01f) {
            float iy = y + CARD_H;
            float ih = h - CARD_H;
            scissor(x, iy, w, ih);
            float fade = Draw.fade;
            Draw.fade = fade * ok;
            rect(x + 12, iy, w - 24, 0.6f, 0, LINE);
            float ty = iy + 6;
            for (String s : wrap(7, ModuleInfo.desc(m), w - 24, 3)) {
                text(7, s, x + 12, ty, Draw.alpha(TXT, 0.42f));
                ty += fH(7) + 1.5f;
            }
            ty += 6;
            for (Setting st : m.settings) {
                if (!st.shown()) continue;
                float rh = rowH(st);
                setting(m, st, x + 8, ty, w - 16, rh, live && ok > 0.9f && hit(x, iy, w, ih));
                ty += rh;
            }
            Draw.fade = fade;
            ctx.disableScissor();
        }
    }

    // ---------- конфиги ----------
    private void configs(float x, float y) {
        float fx = x + 20, fwid = W - 40;
        text(11, "Конфиги", fx, y + 16, TXT);
        text(7.5f, "ЛКМ - загрузить, ПКМ - удалить", fx, y + 16 + fH(11) + 2, Draw.alpha(TXT, 0.42f));
        float ry = y + 54;
        boolean nh = hit(fx, ry, fwid, 26);
        float nk = animate("cfgNew", nh);
        rect(fx, ry, fwid, 26, 8, mix(CARD, 0xFF1D1D23, nk));
        textMid(8.5f, "+   Сохранить текущие настройки", fx + 12, ry, 26, mix(Draw.alpha(TXT, 0.75f), acc(), nk));
        hits.add(new Object[]{"cfgNew", fx, ry, fwid, 26f, null});
        ry += 34;
        List<String[]> list = Config.profiles();
        float top = ry, h = y + H - HEAD - 14 - top;
        float content = list.size() * 30;
        cfgScroll = Math.max(0, Math.min(Math.max(0, content - h), cfgScroll));
        scissor(x, top, W, h);
        float cy = top - cfgScroll;
        if (list.isEmpty()) textMid(8.5f, "Сохранённых конфигов пока нет", fx, cy, 24, Draw.alpha(TXT, 0.4f));
        for (String[] p : list) {
            boolean hv = hit(fx, cy, fwid, 26) && hit(x, top, W, h);
            float hh = animate("cfg" + p[0], hv);
            rect(fx, cy, fwid, 26, 8, mix(CARD, 0xFF1D1D23, hh));
            textMid(8.5f, fit(8.5f, p[0], fwid - 110), fx + 12, cy, 26, TXT);
            textMid(7, p[1], fx + fwid - 12 - fW(7, p[1]), cy, 26, Draw.alpha(TXT, 0.4f));
            hits.add(new Object[]{"cfg", fx, cy, fwid, 26f, p[0]});
            cy += 30;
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
                rect(x + lp, ty, w, 3, 1.5f, 0x1CFFFFFF);
                rect(x + lp, ty, Math.max(3, w * t), 3, 1.5f, acc());
                float mv = animate("drag" + m.id + st.id, dragging == st, 16);
                float kr = 3.5f + 1.5f * Math.max(mv, hh * 0.5f);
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
                    rect(x + lp + w * i / n, ty, w / n + 0.4f, 4, i == 0 || i == n - 1 ? 2 : 0, java.awt.Color.HSBtoRGB(i / (float) n, 0.7f, 1f) | 0xFF000000);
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
                rect(x + lp + w - vw, y + 4, vw, 13, 4, mix(0x16FFFFFF, Draw.alpha(acc(), 0.3f), hh));
                textMid(7.5f, vv, x + lp + w - vw + 5, y + 4, 13, TXT);
                hits.add(new Object[]{"mode", x, y, pw, 21f, st});
                float ex = h - 21;
                if (ex > 0.5f) {
                    rect(x + lp - 1, y + 20, w + 2, Math.min(ex - 2, 6 + st.modes.length * 13), 7, 0x55000000);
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
                rect(x + lp, y + 3, w, 15, 5, mix(0xFF1E1E24, 0xFF26262D, hh));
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
        typing = null;
        Object[] h = hitAt();
        if (h == null || !"search".equals(h[0])) searchFocus = false;
        if (h == null) {
            if (!hit(wx, wy, W, H)) close();
            return true;
        }
        switch ((String) h[0]) {
            case "search" -> searchFocus = true;
            case "cat" -> {
                int c = (int) h[5];
                if (c != cat || view != 0 || menuOpen || !search.isEmpty()) {
                    switchTab(c);
                    OverUi.sound(1.3f, 0.3f);
                }
            }
            case "card" -> {
                Module m = (Module) h[5];
                if (m == Modules.MENU) break;
                if (button == 0) toggle(m);
                else if (button == 1) {
                    if (!open.remove(m)) open.add(m);
                    OverUi.sound(1.25f, 0.3f);
                } else if (button == 2) {
                    bindModule = m;
                    OverUi.sound(1.5f, 0.3f);
                }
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
        if (searchFocus || !search.isEmpty() || Character.isLetterOrDigit(c)) {
            if (search.length() < 32) search += c;
            searchFocus = true;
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
        menuOpen = false;
        open.clear();
        if (openId != null) for (Module m : Modules.ALL) if (m.id.equals(openId)) {
            open.add(m);
            anim.put("open" + m.id, 1f);
        }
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
