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
import java.util.function.IntConsumer;

/**
 * Меню-окно: слева категории, справа карточки функций в одну или две колонки.
 * ЛКМ - вкл/выкл, ПКМ - настройки, СКМ - клавиша. Сверху - поиск.
 */
public class WinGui extends Screen {
    private static final Object[][] CATS = {
            {0, "Визуалы", "eye"}, {4, "Игрок", "player"}, {1, "HUD", "hud"}, {2, "Утилиты", "grid"}, {-1, "Клиент", "gear"}};
    private static final String[][] ACTIONS = {
            {"wardrobe", "Гардероб", "Скины, плащи и косметика"},
            {"hud", "Редактор HUD", "Расположение элементов на экране"},
            {"configs", "Конфиги", "Сохранение и загрузка настроек"}};
    private static final float W = 620, H = 360, SIDE = 140, CAT_H = 27, CARD = 36, GAP = 9;
    private static final int TEXT = 0xFFEDEEF2, SUB = 0xFFA6A8B3, MUTED = 0xFF6C6E7A;

    private static int category;
    private static boolean twoCols = true;
    private static final java.util.Set<String> open = new java.util.HashSet<>();

    private final Map<String, Float> anim = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private float[] clip, popup;
    private float navY = -1, scroll, scrollTo, content;
    private String search = "";
    private boolean searchFocus, closing;
    private Module binding;
    private Setting bindSetting, typing, dragging, dropdown;
    private float dragX, dragW, dropX, dropY, dropW;
    private long opened = System.nanoTime(), closedAt, last = System.nanoTime();
    private float k, mx, my, dt, show;
    private float wx, wy, ww, wh;

    private record Hit(float x, float y, float w, float h, IntConsumer act) { }

    public WinGui() {
        super(Text.literal("Over Visuals"));
        if (category == 4) open.add(Modules.MENU.id);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    // ================= помощники =================
    private float sw() { return MinecraftClient.getInstance().getWindow().getFramebufferWidth(); }

    private float sh() { return MinecraftClient.getInstance().getWindow().getFramebufferHeight(); }

    private boolean in(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    private Fonts.Atlas font(float u) { return Fonts.get(Math.max(6, Math.round(u * k))); }

    private float animate(String key, boolean on, float speed) { return approach(key, on ? 1 : 0, speed); }

    private float approach(String key, float target, float speed) {
        float v = anim.getOrDefault(key, target);
        v += (target - v) * Math.min(1f, dt * speed);
        if (Math.abs(target - v) < 0.002f) v = target;
        anim.put(key, v);
        return v;
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return t == 1 ? 1 : (float) (1 - Math.pow(2, -10 * t));
    }

    /** Кликабельная зона; обрезается текущей областью прокрутки. */
    private void hit(float x, float y, float w, float h, IntConsumer act) {
        if (clip != null) {
            float x2 = Math.min(x + w, clip[0] + clip[2]), y2 = Math.min(y + h, clip[1] + clip[3]);
            x = Math.max(x, clip[0]);
            y = Math.max(y, clip[1]);
            w = x2 - x;
            h = y2 - y;
            if (w <= 0 || h <= 0) return;
        }
        hits.add(new Hit(x, y, w, h, act));
    }

    private String fit(Fonts.Atlas f, String s, float max) {
        if (f.width(s) <= max) return s;
        while (s.length() > 1 && f.width(s + "...") > max) s = s.substring(0, s.length() - 1);
        return s.trim() + "...";
    }

    private void textMid(DrawContext ctx, Fonts.Atlas f, String s, float x, float cy, int c) {
        Draw.text(ctx, f, s, x, cy - f.lineHeight / 2f, c);
    }

    private List<Module> modules() {
        List<Module> out = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).replace(" ", "");
        int tab = (int) CATS[category][0];
        for (Module m : Modules.ALL) {
            if (m.hidden || m == Modules.MENU) continue;
            if (q.isEmpty()) {
                if (m.tab() != tab) continue;
            } else if (!m.name.toLowerCase(Locale.ROOT).replace(" ", "").contains(q)
                    && !ModuleInfo.desc(m).toLowerCase(Locale.ROOT).replace(" ", "").contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    private static List<Setting> shown(Module m) {
        List<Setting> out = new ArrayList<>();
        for (Setting s : m.settings) if (s.shown()) out.add(s);
        return out;
    }

    private static float settingH(Setting s) {
        return switch (s.type) {
            case TOGGLE, BUTTON, BIND, MODE -> 19;
            case SLIDER, HUE -> 23;
            case TEXT -> 29;
        };
    }

    private static float settingsH(Module m) {
        float h = 0;
        for (Setting s : shown(m)) h += settingH(s);
        return h > 0 ? h + 9 : 0;
    }

    private static String fmt(Setting s) {
        double v = s.value;
        if (s.step >= 1 && Math.abs(v - Math.round(v)) < 1e-6) return String.valueOf(Math.round(v));
        return String.format(Locale.ROOT, s.step >= 0.1 ? "%.1f" : "%.2f", v);
    }

    // ================= отрисовка =================
    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        double gs = mc.getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        float t = closing ? 1 - (now - closedAt) / 1.8e8f : (now - opened) / 2.8e8f;
        if (closing && t <= 0) {
            super.close();
            return;
        }
        show = ease(t);
        float fit = Math.min(sw() / (float) gs / (W + 30), sh() / (float) gs / (H + 30));
        float user = Math.max(0.5f, Modules.MENU.f("menuScale") / 100f);
        k = (float) gs * Math.min(Math.min(1.25f, fit), user) * (0.9f + 0.1f * show);
        ww = W * k;
        wh = H * k;
        wx = sw() / 2 - ww / 2;
        wy = sh() / 2 - wh / 2 + (1 - show) * 14 * k;
        int accent = Theme.accent();
        hits.clear();
        clip = null;
        popup = null;

        float base = Draw.fade;
        Draw.begin(ctx);
        Draw.fade = base * show;
        // фон и мягкое свечение вокруг окна
        Draw.round(ctx, 0, 0, sw(), sh(), 0, 0x66000000);
        Draw.gradient(ctx, 0, sh() * 0.5f, sw(), sh() * 0.5f, 0, Draw.alpha(accent, 0), Draw.alpha(accent, 0.18f));
        for (int i = 6; i >= 1; i--) {
            float p = i * 4 * k;
            Draw.round(ctx, wx - p, wy - p + 5 * k, ww + p * 2, wh + p * 2, 12 * k + p, Draw.alpha(0xFF000000, 0.06f));
        }
        for (int i = 3; i >= 1; i--) {
            float p = i * 2.5f * k;
            Draw.round(ctx, wx - p, wy - p, ww + p * 2, wh + p * 2, 12 * k + p, Draw.alpha(accent, 0.025f));
        }
        Draw.gradient(ctx, wx, wy, ww, wh, 12 * k, 0xF40D0E13, 0xF809090D);
        Draw.gradient(ctx, wx, wy, SIDE * k, wh, 12 * k, 0xFA121319, 0xFA0E0F14);
        Draw.round(ctx, wx + SIDE * k - 12 * k, wy, 12 * k, wh, 0, 0xF40D0E13);
        Draw.gradient(ctx, wx + SIDE * k - 12 * k, wy, 12 * k, wh, 0, 0x30121319, 0x300E0F14);
        Draw.round(ctx, wx + SIDE * k, wy + 12 * k, Math.max(1, 0.6f * k), wh - 24 * k, 0, 0x14FFFFFF);
        Draw.outline(ctx, wx, wy, ww, wh, 12 * k, Math.max(1, 0.7f * k), Draw.alpha(accent, 0.35f), 0x12FFFFFF);

        sidebar(ctx, mc, accent);
        header(ctx, accent);
        grid(ctx, accent);
        if (dropdown != null) dropdownPopup(ctx, accent);
        if (binding != null) {
            Fonts.Atlas f = font(7);
            String txt = "Нажмите клавишу для «" + binding.name + "»  |  Delete / Esc - убрать";
            float tw = f.width(txt) + 20 * k, bx = sw() / 2 - tw / 2, by = wy + wh + 10 * k;
            Draw.round(ctx, bx, by, tw, 18 * k, 9 * k, 0xF0101116);
            Draw.outline(ctx, bx, by, tw, 18 * k, 9 * k, Math.max(1, 0.6f * k), Draw.alpha(accent, 0.6f), Draw.alpha(accent, 0.2f));
            textMid(ctx, f, txt, bx + 10 * k, by + 9 * k, TEXT);
        }
        Draw.fade = base;
        Draw.end(ctx);
    }

    private void sidebar(DrawContext ctx, MinecraftClient mc, int accent) {
        // логотип
        float lx = wx + 14 * k, ly = wy + 15 * k, ls = 22 * k;
        Draw.gradient(ctx, lx, ly, ls, ls, 7 * k, accent, Draw.lerpColor(accent, 0xFF000000, 0.45f));
        Fonts.Atlas lf = font(8);
        textMid(ctx, lf, "OV", lx + ls / 2 - lf.width("OV") / 2f, ly + ls / 2, 0xFFFFFFFF);
        textMid(ctx, font(9.5f), "Over Visuals", lx + ls + 8 * k, ly + 7 * k, TEXT);
        textMid(ctx, font(6), "клиент", lx + ls + 8 * k, ly + 16.5f * k, MUTED);

        float cx = wx + 9 * k, cw = (SIDE - 18) * k, top = wy + 54 * k;
        Draw.text(ctx, font(5.8f), "КАТЕГОРИИ", cx + 6 * k, top - 9 * k, MUTED);
        float target = top + category * (CAT_H + 3) * k;
        if (navY < 0) navY = target;
        navY += (target - navY) * Math.min(1f, dt * 16);
        boolean searching = !search.isEmpty();
        float selA = searching ? 0.35f : 1f;
        Draw.gradient(ctx, cx, navY, cw, CAT_H * k, 7 * k, Draw.alpha(accent, 0.24f * selA), Draw.alpha(accent, 0.10f * selA));
        Draw.outline(ctx, cx, navY, cw, CAT_H * k, 7 * k, Math.max(1, 0.6f * k), Draw.alpha(accent, 0.45f * selA), Draw.alpha(accent, 0.12f * selA));
        Draw.round(ctx, cx - 1 * k, navY + 8 * k, 2.5f * k, CAT_H * k - 16 * k, 1.2f * k, Draw.alpha(accent, selA));
        for (int i = 0; i < CATS.length; i++) {
            float y = top + i * (CAT_H + 3) * k;
            final int idx = i;
            boolean sel = i == category && !searching;
            float hv = animate("c" + i, in(cx, y, cw, CAT_H * k), 14);
            float sa = animate("cs" + i, sel, 14);
            if (hv > 0.01f && !sel) Draw.round(ctx, cx, y, cw, CAT_H * k, 7 * k, Draw.alpha(0xFFFFFFFF, 0.035f * hv));
            int c = Draw.lerpColor(Draw.lerpColor(MUTED, SUB, hv), TEXT, sa);
            DropGui.glyph(ctx, (String) CATS[i][2], cx + 16 * k, y + CAT_H * k / 2, 4.3f * k, Draw.lerpColor(c, accent, sa));
            textMid(ctx, font(8.2f), (String) CATS[i][1], cx + 30 * k + sa * 2 * k, y + CAT_H * k / 2, c);
            int tab = (int) CATS[i][0];
            if (tab >= 0) {
                int on = 0;
                for (Module m : Modules.ALL) if (!m.hidden && m != Modules.MENU && m.tab() == tab && m.enabled) on++;
                if (on > 0) {
                    Fonts.Atlas nf = font(5.8f);
                    String n = String.valueOf(on);
                    float nw = Math.max(12 * k, nf.width(n) + 7 * k);
                    Draw.round(ctx, cx + cw - nw - 7 * k, y + CAT_H * k / 2 - 5.5f * k, nw, 11 * k, 5.5f * k,
                            sel ? Draw.alpha(accent, 0.5f) : 0x16FFFFFF);
                    textMid(ctx, nf, n, cx + cw - nw / 2 - 7 * k - nf.width(n) / 2f, y + CAT_H * k / 2, sel ? 0xFFFFFFFF : SUB);
                }
            }
            hit(cx, y, cw, CAT_H * k, b -> {
                if (category != idx || !search.isEmpty()) {
                    category = idx;
                    search = "";
                    scroll = scrollTo = 0;
                    dropdown = null;
                    if (idx == 4) open.add(Modules.MENU.id);
                }
            });
        }
        // профиль снизу
        float py = wy + wh - 40 * k;
        Draw.round(ctx, wx + 12 * k, py - 8 * k, (SIDE - 24) * k, Math.max(1, 0.6f * k), 0, 0x14FFFFFF);
        String name = mc.getSession().getUsername();
        float ax = wx + 27 * k, ay = py + 13 * k;
        Draw.circle(ctx, ax, ay, 10.5f * k, Draw.alpha(accent, 0.5f));
        Draw.circle(ctx, ax, ay, 9.5f * k, 0xFF16171D);
        String in = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        Fonts.Atlas af = font(8.5f);
        textMid(ctx, af, in, ax - af.width(in) / 2f, ay, accent);
        textMid(ctx, font(7.5f), fit(font(7.5f), name, (SIDE - 62) * k), ax + 15 * k, ay - 4.5f * k, TEXT);
        Draw.circle(ctx, ax + 18 * k, ay + 5.5f * k, 2 * k, 0xFF4ADE80);
        textMid(ctx, font(5.8f), "в сети", ax + 23 * k, ay + 5.5f * k, MUTED);
    }

    private float mainX() { return wx + (SIDE + 16) * k; }

    private float mainW() { return ww - (SIDE + 32) * k; }

    private void header(DrawContext ctx, int accent) {
        float x = mainX(), y = wy + 14 * k, w = mainW();
        boolean searching = !search.isEmpty();
        String title = searching ? "Поиск" : (String) CATS[category][1];
        textMid(ctx, font(12.5f), title, x, y + 8 * k, TEXT);
        String sub;
        if (searching) sub = "Найдено: " + modules().size();
        else if (category == 4) sub = "Меню, гардероб и конфиги";
        else {
            List<Module> l = modules();
            int on = 0;
            for (Module m : l) if (m.enabled) on++;
            sub = l.size() + " функций  |  включено " + on;
        }
        textMid(ctx, font(6.3f), sub, x, y + 20 * k, MUTED);

        // переключатель колонок
        float gx = x + w - 20 * k, gy = y + 3 * k;
        float ghv = animate("cols", in(gx, gy, 20 * k, 20 * k), 14);
        Draw.round(ctx, gx, gy, 20 * k, 20 * k, 6 * k, Draw.alpha(0xFFFFFFFF, 0.04f + 0.04f * ghv));
        int gc = Draw.lerpColor(SUB, TEXT, ghv);
        if (twoCols) {
            Draw.round(ctx, gx + 5 * k, gy + 5.5f * k, 4 * k, 9 * k, 1.2f * k, gc);
            Draw.round(ctx, gx + 11 * k, gy + 5.5f * k, 4 * k, 9 * k, 1.2f * k, gc);
        } else {
            Draw.round(ctx, gx + 5 * k, gy + 5.5f * k, 10 * k, 4 * k, 1.2f * k, gc);
            Draw.round(ctx, gx + 5 * k, gy + 10.5f * k, 10 * k, 4 * k, 1.2f * k, gc);
        }
        hit(gx, gy, 20 * k, 20 * k, b -> {
            twoCols = !twoCols;
            scroll = scrollTo = 0;
        });

        // поиск
        float sw = 130 * k, sx = gx - 6 * k - sw, sy = gy, sh = 20 * k;
        float fa = animate("sf", searchFocus, 14);
        Draw.round(ctx, sx, sy, sw, sh, 6 * k, Draw.lerpColor(0xFF121318, 0xFF16171E, fa));
        Draw.outline(ctx, sx, sy, sw, sh, 6 * k, Math.max(1, 0.6f * k),
                Draw.lerpColor(0x1AFFFFFF, Draw.alpha(accent, 0.75f), fa), Draw.lerpColor(0x0AFFFFFF, Draw.alpha(accent, 0.3f), fa));
        float lx = sx + 10 * k, ly = sy + sh / 2 - 0.8f * k;
        int ic = Draw.lerpColor(MUTED, accent, fa);
        Draw.arc(ctx, lx, ly, 3 * k, 1.1f * k, 0, Math.PI * 2, ic);
        Draw.line(ctx, lx + 2.2f * k, ly + 2.2f * k, lx + 4.2f * k, ly + 4.2f * k, 1.2f * k, ic);
        Fonts.Atlas f = font(7);
        boolean empty = search.isEmpty();
        String txt = empty && !searchFocus ? "Поиск функций..." : search + (searchFocus && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
        textMid(ctx, f, fit(f, txt, sw - 26 * k), sx + 19 * k, sy + sh / 2, empty && !searchFocus ? MUTED : TEXT);
        hit(sx, sy, sw, sh, b -> {
            searchFocus = true;
            if (b == 1) search = "";
        });
        Draw.round(ctx, x, wy + 44 * k, w, Math.max(1, 0.6f * k), 0, 0x12FFFFFF);
    }

    private void grid(DrawContext ctx, int accent) {
        float x = mainX(), w = mainW(), top = wy + 47 * k, bottom = wy + wh - 8 * k;
        boolean client = category == 4 && search.isEmpty();
        List<Module> list = client ? List.of(Modules.MENU) : modules();
        int cols = twoCols && !client ? 2 : 1;
        float cw = (w - GAP * k * (cols - 1)) / cols;
        float view = (bottom - top) / k;
        scrollTo = Math.max(Math.min(0, view - content), Math.min(0, scrollTo));
        scroll += (scrollTo - scroll) * Math.min(1f, dt * 16);
        float[] ys = new float[cols];
        for (int c = 0; c < cols; c++) ys[c] = top + 6 * k + scroll * k;
        clip = new float[]{x - 4 * k, top, w + 8 * k, bottom - top};
        ctx.enableScissor((int) (x - 4 * k), (int) top, (int) (x + w + 4 * k), (int) bottom);
        for (int i = 0; i < list.size(); i++) {
            int c = cols == 1 ? 0 : i % 2;
            Module m = list.get(i);
            float h = card(ctx, m, x + c * (cw + GAP * k), ys[c], cw, accent, top, bottom, i);
            ys[c] += h + 6 * k;
        }
        float end = ys[0];
        if (client) {
            for (String[] a : ACTIONS) {
                action(ctx, a, x, end, w, accent);
                end += (CARD + 6) * k;
            }
        }
        for (float v : ys) end = Math.max(end, v);
        content = (end - (top + 6 * k + scroll * k)) / k + 4;
        if (list.isEmpty() && !client) {
            Fonts.Atlas f = font(8);
            String s = "Ничего не найдено";
            textMid(ctx, f, s, x + w / 2 - f.width(s) / 2f, (top + bottom) / 2, MUTED);
        }
        ctx.disableScissor();
        clip = null;
        // мягкое затухание у краёв области прокрутки
        if (scroll < -0.5f) Draw.gradient(ctx, x - 4 * k, top, w + 8 * k, 10 * k, 0, 0xC00C0D11, 0x000C0D11);
        if (content > view + 1) {
            float bh = Math.max(18, view * view / content) * k;
            float by = top + (-scroll / (content - view)) * ((bottom - top) - bh);
            Draw.round(ctx, x + w + 6 * k, by, 2 * k, bh, k, Draw.alpha(accent, 0.55f));
        }
    }

    /** Карточка функции; возвращает полную высоту. */
    private float card(DrawContext ctx, Module m, float x, float y, float w, int accent, float top, float bottom, int index) {
        List<Setting> st = shown(m);
        boolean isMenu = m == Modules.MENU;
        float openK = animate("o" + m.id, open.contains(m.id) && !st.isEmpty(), 14);
        float h = CARD * k + settingsH(m) * openK * k;
        if (y > bottom || y + h < top) return h;
        float appear = ease((System.nanoTime() - opened) / 3.5e8f - index * 0.03f);
        float base = Draw.fade;
        Draw.fade = base * appear;
        boolean hover = in(x, y, w, CARD * k) && my >= top && my <= bottom;
        float en = animate("e" + m.id, m.enabled || isMenu, 12), hv = animate("h" + m.id, hover, 14);
        Draw.gradient(ctx, x, y, w, h, 8 * k,
                Draw.lerpColor(Draw.lerpColor(0xFF15161C, 0xFF191A21, hv), Draw.lerpColor(0xFF15161C, accent, 0.16f), en * 0.9f),
                Draw.lerpColor(0xFF111217, 0xFF14151B, hv));
        Draw.outline(ctx, x, y, w, h, 8 * k, Math.max(1, 0.6f * k),
                Draw.lerpColor(Draw.alpha(0xFFFFFFFF, 0.06f + 0.05f * hv), Draw.alpha(accent, 0.5f), en * (isMenu ? 0.4f : 1)),
                Draw.alpha(0xFFFFFFFF, 0.03f));

        // точка-индикатор
        float dx = x + 12 * k, dy = y + CARD * k / 2;
        if (en > 0.01f) Draw.circle(ctx, dx, dy, 5 * k * en, Draw.alpha(accent, 0.18f * en));
        Draw.circle(ctx, dx, dy, 2.3f * k, Draw.lerpColor(0xFF3A3C46, accent, en));

        float switchW = isMenu ? 0 : 24 * k;
        float right = x + w - 10 * k - switchW;
        if (binding == m) {
            textMid(ctx, font(8.2f), "Клавиша" + ".".repeat((int) (System.currentTimeMillis() / 300 % 4)), x + 22 * k, y + 13 * k, accent);
        } else {
            Fonts.Atlas nf = font(8.2f);
            float keyW = 0;
            if (m.key >= 0) {
                Fonts.Atlas kf = font(5.6f);
                String kn = DropGui.keyName(m.key).toUpperCase(Locale.ROOT);
                keyW = kf.width(kn) + 8 * k;
                float kx = right - 6 * k - keyW;
                Draw.round(ctx, kx, y + 7 * k, keyW, 11 * k, 3 * k, 0x1EFFFFFF);
                textMid(ctx, kf, kn, kx + 4 * k, y + 12.5f * k, SUB);
                keyW += 6 * k;
            }
            textMid(ctx, nf, fit(nf, m.name, right - x - 28 * k - keyW), x + 22 * k, y + 13 * k, Draw.lerpColor(SUB, TEXT, Math.max(en, hv)));
        }
        String desc = isMenu ? "Тип меню, масштаб и вид" : ModuleInfo.desc(m);
        if (desc.isEmpty()) desc = st.isEmpty() ? "Без настроек" : "ПКМ - настройки";
        Fonts.Atlas df = font(6);
        textMid(ctx, df, fit(df, desc, right - x - 30 * k), x + 22 * k, y + 24.5f * k, MUTED);
        if (!st.isEmpty()) { // стрелка раскрытия
            float ax = right - (isMenu ? 0 : 4) * k, ay = y + 24.5f * k;
            float r = 2.2f * k;
            int ac = Draw.lerpColor(MUTED, accent, openK);
            if (openK < 0.5f) {
                Draw.line(ctx, ax - r, ay - r / 2, ax, ay + r / 2, 1.1f * k, ac);
                Draw.line(ctx, ax, ay + r / 2, ax + r, ay - r / 2, 1.1f * k, ac);
            } else {
                Draw.line(ctx, ax - r, ay + r / 2, ax, ay - r / 2, 1.1f * k, ac);
                Draw.line(ctx, ax, ay - r / 2, ax + r, ay + r / 2, 1.1f * k, ac);
            }
        }
        if (!isMenu) toggle(ctx, x + w - 10 * k - switchW, y + CARD * k / 2 - 6.5f * k, switchW, 13 * k, en, accent);
        hit(x, y, w, CARD * k, b -> {
            if (b == 0 && !isMenu) {
                m.enabled = !m.enabled;
                Config.save();
            } else if (b == 1 || (b == 0 && isMenu)) {
                if (!st.isEmpty() && !open.remove(m.id)) open.add(m.id);
                dropdown = null;
            } else if (b == 2 && !isMenu) binding = m;
        });

        if (openK > 0.01f) {
            float sy = y + CARD * k;
            float[] oldClip = clip;
            float cy1 = Math.max(top, sy), cy2 = Math.min(bottom, y + h);
            if (cy2 > cy1) {
                ctx.enableScissor((int) x, (int) cy1, (int) (x + w), (int) cy2);
                clip = new float[]{x, cy1, w, cy2 - cy1};
                Draw.round(ctx, x + 10 * k, sy, w - 20 * k, Math.max(1, 0.6f * k), 0, 0x12FFFFFF);
                Draw.fade = base * appear * openK;
                sy += 4 * k;
                for (Setting s : st) {
                    float sh = settingH(s) * k;
                    if (sy < bottom && sy + sh > top) setting(ctx, m, s, x + 12 * k, sy, w - 24 * k, accent, openK > 0.9f);
                    sy += sh;
                }
                ctx.disableScissor();
            }
            clip = oldClip;
        }
        Draw.fade = base;
        return h;
    }

    private void toggle(DrawContext ctx, float x, float y, float w, float h, float p, int accent) {
        Draw.round(ctx, x, y, w, h, h / 2, Draw.lerpColor(0xFF262832, accent, p));
        if (p > 0.01f) Draw.round(ctx, x, y, w, h, h / 2, Draw.alpha(0xFFFFFFFF, 0.08f * p));
        float r = h / 2 - 2 * k;
        float kx = x + h / 2 + (w - h) * p;
        Draw.circle(ctx, kx, y + h / 2 + 0.5f * k, r + 0.6f * k, 0x40000000);
        Draw.circle(ctx, kx, y + h / 2, r, Draw.lerpColor(0xFF9EA0AB, 0xFFFFFFFF, p));
    }

    private void action(DrawContext ctx, String[] a, float x, float y, float w, int accent) {
        float hv = animate("a" + a[0], in(x, y, w, CARD * k), 14);
        Draw.gradient(ctx, x, y, w, CARD * k, 8 * k, Draw.lerpColor(0xFF15161C, 0xFF1B1C24, hv), 0xFF111217);
        Draw.outline(ctx, x, y, w, CARD * k, 8 * k, Math.max(1, 0.6f * k),
                Draw.lerpColor(0x10FFFFFF, Draw.alpha(accent, 0.5f), hv), 0x08FFFFFF);
        Draw.round(ctx, x + 8 * k, y + 8 * k, 20 * k, 20 * k, 6 * k, Draw.alpha(accent, 0.14f + 0.12f * hv));
        String g = switch (a[0]) {
            case "wardrobe" -> "player";
            case "hud" -> "hud";
            default -> "grid";
        };
        DropGui.glyph(ctx, g, x + 18 * k, y + 18 * k, 4.2f * k, accent);
        textMid(ctx, font(8.2f), a[1], x + 36 * k, y + 13 * k, Draw.lerpColor(SUB, TEXT, hv));
        textMid(ctx, font(6), a[2], x + 36 * k, y + 24.5f * k, MUTED);
        float ax = x + w - 14 * k + hv * 2 * k, ay = y + CARD * k / 2;
        int ac = Draw.lerpColor(MUTED, accent, hv);
        Draw.line(ctx, ax - 2 * k, ay - 3.2f * k, ax + 1.5f * k, ay, 1.2f * k, ac);
        Draw.line(ctx, ax + 1.5f * k, ay, ax - 2 * k, ay + 3.2f * k, 1.2f * k, ac);
        hit(x, y, w, CARD * k, b -> runAction(a[0]));
    }

    private void setting(DrawContext ctx, Module m, Setting s, float x, float y, float w, int accent, boolean live) {
        Fonts.Atlas f = font(6.8f), sf = font(6);
        String key = m.id + "/" + s.id;
        switch (s.type) {
            case TOGGLE -> {
                textMid(ctx, f, s.name, x, y + 9.5f * k, SUB);
                float p = animate("t" + key, s.on(), 16);
                toggle(ctx, x + w - 19 * k, y + 5 * k, 19 * k, 9.5f * k, p, accent);
                if (live) hit(x, y, w, settingH(s) * k, b -> {
                    s.value = s.on() ? 0 : 1;
                    Config.save();
                });
            }
            case SLIDER -> {
                String v = fmt(s);
                textMid(ctx, f, s.name, x, y + 7 * k, SUB);
                textMid(ctx, sf, v, x + w - sf.width(v), y + 7 * k, TEXT);
                float p = (float) ((s.value - s.min) / (s.max - s.min));
                float a = approach("s" + key, p, 20);
                float ty = y + 15.5f * k;
                Draw.round(ctx, x, ty, w, 3 * k, 1.5f * k, 0xFF23252E);
                if (a > 0.005f) Draw.round(ctx, x, ty, w * a, 3 * k, 1.5f * k, accent);
                boolean act = dragging == s;
                float hk = animate("sk" + key, act || in(x, ty - 5 * k, w, 13 * k), 16);
                Draw.circle(ctx, x + w * a, ty + 1.5f * k, (4 + hk * 1.2f) * k, Draw.alpha(accent, 0.25f));
                Draw.circle(ctx, x + w * a, ty + 1.5f * k, 3 * k, 0xFFFFFFFF);
                if (live) hit(x - 3 * k, y, w + 6 * k, settingH(s) * k, b -> {
                    if (b != 0) return;
                    dragging = s;
                    dragX = x;
                    dragW = w;
                    drag();
                });
            }
            case HUE -> {
                textMid(ctx, f, s.name, x, y + 7 * k, SUB);
                int col = m.color();
                Draw.round(ctx, x + w - 14 * k, y + 2.5f * k, 14 * k, 9 * k, 3 * k, col);
                Draw.outline(ctx, x + w - 14 * k, y + 2.5f * k, 14 * k, 9 * k, 3 * k, Math.max(1, 0.6f * k), 0x40FFFFFF, 0x20FFFFFF);
                float by = y + 15 * k;
                int n = 30;
                for (int j = 0; j < n; j++) {
                    int c1 = java.awt.Color.HSBtoRGB(j / (float) n, 0.7f, 1f) | 0xFF000000;
                    float r = j == 0 || j == n - 1 ? 2 * k : 0;
                    Draw.round(ctx, x + w * j / n, by, w / n + 0.6f, 4 * k, r, c1);
                }
                float p = (float) (s.value / 360.0);
                Draw.circle(ctx, x + w * p, by + 2 * k, 3.6f * k, 0xFFFFFFFF);
                Draw.circle(ctx, x + w * p, by + 2 * k, 2.3f * k, col);
                if (live) hit(x - 3 * k, y + 11 * k, w + 6 * k, 12 * k, b -> {
                    dragging = s;
                    dragX = x;
                    dragW = w;
                    drag();
                });
            }
            case MODE -> {
                textMid(ctx, f, s.name, x, y + 9.5f * k, SUB);
                float bw = Math.min(92 * k, w * 0.5f), bx = x + w - bw, by = y + 2 * k, bh = 15 * k;
                boolean opened = dropdown == s;
                float hv = animate("md" + key, opened || in(bx, by, bw, bh), 14);
                Draw.round(ctx, bx, by, bw, bh, 4.5f * k, Draw.lerpColor(0xFF1C1D25, 0xFF22232D, hv));
                Draw.outline(ctx, bx, by, bw, bh, 4.5f * k, Math.max(1, 0.6f * k),
                        opened ? Draw.alpha(accent, 0.7f) : Draw.alpha(0xFFFFFFFF, 0.06f + 0.06f * hv), 0x08FFFFFF);
                String v = s.modes[Math.max(0, Math.min(s.modes.length - 1, s.i()))];
                textMid(ctx, sf, fit(sf, v, bw - 18 * k), bx + 6 * k, by + bh / 2, TEXT);
                float ax = bx + bw - 8 * k, ay = by + bh / 2, r = 2 * k;
                int ac = opened ? accent : MUTED;
                Draw.line(ctx, ax - r, ay - r / 2, ax, ay + r / 2, 1.1f * k, ac);
                Draw.line(ctx, ax, ay + r / 2, ax + r, ay - r / 2, 1.1f * k, ac);
                if (opened) {
                    dropX = bx;
                    dropY = by + bh;
                    dropW = bw;
                }
                if (live) hit(x, y, w, settingH(s) * k, b -> {
                    if (b == 1) {
                        s.value = (s.i() + 1) % s.modes.length;
                        Config.save();
                        return;
                    }
                    dropdown = dropdown == s ? null : s;
                });
            }
            case TEXT -> {
                textMid(ctx, f, s.name, x, y + 6.5f * k, SUB);
                float bx = x, by = y + 12 * k, bw = w, bh = 14 * k;
                boolean ty = typing == s;
                Draw.round(ctx, bx, by, bw, bh, 4 * k, ty ? 0xFF1E1F28 : 0xFF1A1B22);
                Draw.outline(ctx, bx, by, bw, bh, 4 * k, Math.max(1, 0.6f * k), ty ? Draw.alpha(accent, 0.7f) : 0x12FFFFFF, 0x08FFFFFF);
                String tx = s.text + (ty && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
                boolean empty = tx.isEmpty();
                if (empty) tx = "Введите текст...";
                textMid(ctx, sf, fit(sf, tx, bw - 10 * k), bx + 5 * k, by + bh / 2, empty ? MUTED : TEXT);
                if (live) hit(bx, by, bw, bh, b -> typing = s);
            }
            case BUTTON -> {
                float bh = 15 * k, by = y + 2 * k;
                float hv = animate("b" + key, in(x, by, w, bh), 14);
                Draw.gradient(ctx, x, by, w, bh, 4.5f * k, Draw.alpha(accent, 0.25f + 0.25f * hv), Draw.alpha(accent, 0.12f + 0.2f * hv));
                Draw.outline(ctx, x, by, w, bh, 4.5f * k, Math.max(1, 0.6f * k), Draw.alpha(accent, 0.5f), Draw.alpha(accent, 0.2f));
                textMid(ctx, f, s.name, x + w / 2 - f.width(s.name) / 2f, by + bh / 2, TEXT);
                if (live) hit(x, by, w, bh, b -> {
                    if (s.action != null) s.action.run();
                    Config.save();
                });
            }
            case BIND -> {
                textMid(ctx, f, s.name, x, y + 9.5f * k, SUB);
                String kn = bindSetting == s ? "..." : s.keyName();
                float kw = Math.max(26 * k, sf.width(kn) + 12 * k), kx = x + w - kw;
                Draw.round(ctx, kx, y + 2.5f * k, kw, 14 * k, 4 * k, bindSetting == s ? Draw.alpha(accent, 0.4f) : 0xFF1C1D25);
                textMid(ctx, sf, kn, kx + kw / 2 - sf.width(kn) / 2f, y + 9.5f * k, TEXT);
                if (live) hit(x, y, w, settingH(s) * k, b -> bindSetting = s);
            }
        }
    }

    private void dropdownPopup(DrawContext ctx, int accent) {
        Setting s = dropdown;
        if (dropW <= 0) {
            dropdown = null;
            return;
        }
        Fonts.Atlas f = font(6.3f);
        float rowH = 15 * k, pad = 3 * k;
        float w = dropW;
        for (String md : s.modes) w = Math.max(w, f.width(md) + 26 * k);
        float h = s.modes.length * rowH + pad * 2;
        float x = Math.min(dropX + dropW - w, sw() - w - 4), y = dropY + 3 * k;
        if (y + h > wy + wh - 4 * k) y = Math.max(wy + 4 * k, dropY - 15 * k - 3 * k - h);
        popup = new float[]{x, y, w, h};
        hits.add(new Hit(x, y, w, h, b -> { }));
        for (int i = 3; i >= 1; i--)
            Draw.round(ctx, x - i * 2 * k, y - i * 2 * k + 3 * k, w + i * 4 * k, h + i * 4 * k, (6 + i * 2) * k, 0x14000000);
        Draw.round(ctx, x, y, w, h, 6 * k, 0xFC15161D);
        Draw.outline(ctx, x, y, w, h, 6 * k, Math.max(1, 0.6f * k), Draw.alpha(accent, 0.45f), 0x14FFFFFF);
        for (int j = 0; j < s.modes.length; j++) {
            float ry = y + pad + j * rowH;
            boolean sel = s.i() == j, hov = in(x + pad, ry, w - pad * 2, rowH);
            if (sel) Draw.round(ctx, x + pad, ry, w - pad * 2, rowH, 4 * k, Draw.alpha(accent, 0.22f));
            else if (hov) Draw.round(ctx, x + pad, ry, w - pad * 2, rowH, 4 * k, 0x10FFFFFF);
            textMid(ctx, f, s.modes[j], x + 9 * k, ry + rowH / 2, sel ? TEXT : SUB);
            if (sel) {
                float cx = x + w - 12 * k, cy = ry + rowH / 2;
                Draw.line(ctx, cx - 2.5f * k, cy, cx - 0.8f * k, cy + 1.8f * k, 1.2f * k, accent);
                Draw.line(ctx, cx - 0.8f * k, cy + 1.8f * k, cx + 2.6f * k, cy - 2 * k, 1.2f * k, accent);
            }
            final int idx = j;
            hit(x + pad, ry, w - pad * 2, rowH, b -> {
                s.value = idx;
                dropdown = null;
                Config.save();
            });
        }
        dropW = 0;
    }

    /** Меню выбранного типа. */
    public static Screen menu() {
        return switch (Modules.MENU.i("gui")) {
            case 1 -> new DropGui();
            case 2 -> new ClickGui();
            default -> new WinGui();
        };
    }

    // ================= ввод =================
    private void runAction(String id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Config.save();
        switch (id) {
            case "wardrobe" -> mc.setScreen(new CosmeticsScreen());
            case "hud" -> mc.setScreen(new HudEditor());
            default -> {
                ClickGui g = new ClickGui();
                mc.setScreen(g);
                g.debugTab(3);
            }
        }
    }

    private boolean onClick(double mouseX, double mouseY, int button) {
        if (closing) return true;
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        if (binding != null) {
            binding = null;
            return true;
        }
        if (bindSetting != null) {
            bindSetting.value = Setting.mouse(button);
            bindSetting = null;
            Config.save();
            return true;
        }
        typing = null;
        searchFocus = false;
        if (dropdown != null && popup != null && !in(popup[0], popup[1], popup[2], popup[3])) {
            dropdown = null; // клик мимо открытого списка - просто закрыть его
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (mx >= h.x && mx <= h.x + h.w && my >= h.y && my <= h.y + h.h) {
                h.act.accept(button);
                return true;
            }
        }
        dropdown = null;
        return in(wx, wy, ww, wh);
    }

    private void drag() {
        if (dragging == null) return;
        float p = Math.max(0, Math.min(1, (mx - dragX) / dragW));
        if (dragging.type == Setting.Type.HUE) {
            dragging.rgb = -1;
            dragging.set(p * 360);
        } else dragging.set(dragging.min + p * (dragging.max - dragging.min));
    }

    private boolean onDrag(double mouseX, double mouseY) {
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        drag();
        return dragging != null;
    }

    private void onRelease() {
        if (dragging != null) Config.save();
        dragging = null;
    }

    private boolean onScroll(double mouseX, double mouseY, double v) {
        dropdown = null;
        scrollTo += (float) v * 30;
        return true;
    }

    private boolean onChar(char c) {
        if (c < 32) return false;
        if (typing != null) {
            if (typing.text.length() < 64) typing.text += c;
            Config.save();
            return true;
        }
        if (binding != null || bindSetting != null) return true;
        if (search.length() < 24) {
            searchFocus = true;
            search += c;
            scroll = scrollTo = 0;
        }
        return true;
    }

    /** null - не обработано. */
    private Boolean onKey(int key) {
        if (binding != null) {
            binding.key = key == 256 || key == 259 || key == 261 ? -1 : key;
            binding = null;
            Config.save();
            return true;
        }
        if (bindSetting != null) {
            bindSetting.value = key == 256 || key == 259 || key == 261 ? -1 : key;
            bindSetting = null;
            Config.save();
            return true;
        }
        if (typing != null) {
            if (key == 259 && !typing.text.isEmpty()) typing.text = typing.text.substring(0, typing.text.length() - 1);
            if (key == 256 || key == 257) typing = null;
            Config.save();
            return true;
        }
        if (dropdown != null && key == 256) {
            dropdown = null;
            return true;
        }
        if (key == 259 && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        if (key == 256) {
            if (!search.isEmpty() || searchFocus) {
                search = "";
                searchFocus = false;
                return true;
            }
            close();
            return true;
        }
        if (key == 344 && search.isEmpty()) {
            close();
            return true;
        }
        if (search.isEmpty() && !searchFocus && (key == 264 || key == 265)) { // стрелки - смена категории
            category = (category + (key == 264 ? 1 : CATS.length - 1)) % CATS.length;
            scroll = scrollTo = 0;
            return true;
        }
        return null;
    }

    @Override
    public void close() {
        if (closing) return;
        closing = true;
        closedAt = System.nanoTime();
        Config.save();
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) { return onClick(click.x(), click.y(), click.button()); }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double deltaX, double deltaY) { return onDrag(click.x(), click.y()); }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        onRelease();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) { return onScroll(mouseX, mouseY, vertical); }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input) { return onChar((char) input.codepoint()); }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        Boolean r = onKey(input.key());
        return r != null ? r : super.keyPressed(input);
    }
}
