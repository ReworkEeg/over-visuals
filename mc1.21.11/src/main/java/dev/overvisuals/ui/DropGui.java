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
 * Меню-панели (DropDown): в ряд стоят панели категорий, в каждой - функции.
 * ЛКМ - вкл/выкл, ПКМ - раскрыть настройки, СКМ - назначить клавишу. Внизу - поиск.
 */
public class DropGui extends Screen {
    /** Панели: {вкладка, название, значок}. Вкладка -1 - "Клиент". */
    private static final Object[][] PANELS = {
            {0, "Визуалы", "eye"}, {4, "Игрок", "player"}, {1, "HUD", "hud"}, {2, "Утилиты", "grid"}, {-1, "Клиент", "gear"}};
    private static final float PW = 120, PH = 300, OFF = 10, HEADER = 27.5f, ROW = 20, SPACE = 3.5f;

    private final Map<String, Float> anim = new HashMap<>();
    private final float[] scroll = new float[PANELS.length], scrollTo = new float[PANELS.length], content = new float[PANELS.length];
    private static final java.util.Set<String> open = new java.util.HashSet<>();
    private String search = "";
    private boolean searchFocus, closing;
    private Module binding;
    private Setting bindSetting, typing, dragging;
    private float dragX, dragW;
    private long opened = System.nanoTime(), closedAt;
    private float k, mx, my, dt, show;
    private long last = System.nanoTime();
    private Module hovered;
    private long hoverSince;

    public DropGui() {
        super(Text.literal("Over Visuals"));
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    // ================= раскладка =================
    private float sw() { return MinecraftClient.getInstance().getWindow().getFramebufferWidth(); }

    private float sh() { return MinecraftClient.getInstance().getWindow().getFramebufferHeight(); }

    private float panelX(int i) {
        float total = PANELS.length * (PW + OFF) - OFF;
        return sw() / 2 + (-total / 2 + i * (PW + OFF)) * k;
    }

    private float panelY() { return sh() / 2 - (PH / 2 + 18) * k; }

    private float[] searchRect() {
        float w = 140 * k, h = 20 * k;
        return new float[]{sw() / 2 - w / 2, panelY() + (PH + 12) * k, w, h};
    }

    private boolean in(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    private Fonts.Atlas font(float u) { return Fonts.get(Math.max(6, Math.round(u * k))); }

    private float animate(String key, boolean on, float speed) {
        float v = anim.getOrDefault(key, on ? 1f : 0f);
        v += ((on ? 1 : 0) - v) * Math.min(1f, dt * speed);
        anim.put(key, v);
        return v;
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return t == 1 ? 1 : (float) (1 - Math.pow(2, -10 * t));
    }

    private List<Module> modules(int tab) {
        List<Module> out = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).replace(" ", "");
        for (Module m : Modules.ALL) {
            if (m.hidden || m == Modules.MENU) continue;
            if (tab >= 0 && m.tab() != tab) continue;
            if (tab < 0) continue;
            if (!q.isEmpty() && !m.name.toLowerCase(Locale.ROOT).replace(" ", "").contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    private static List<Setting> shown(Module m) {
        List<Setting> out = new ArrayList<>();
        for (Setting s : m.settings) if (s.shown()) out.add(s);
        return out;
    }

    private float settingH(Setting s, float w) {
        return switch (s.type) {
            case TOGGLE, BUTTON, BIND -> 15;
            case SLIDER, HUE -> 19;
            case TEXT -> 25;
            case MODE -> 13 + chipRows(s, w) * 11.5f;
        };
    }

    private int chipRows(Setting s, float w) {
        Fonts.Atlas f = font(5.8f);
        float off = 0;
        int rows = 1;
        for (String m : s.modes) {
            float tw = f.width(m) / k + 6;
            if (off > 0 && off + tw > w - 12) {
                off = 0;
                rows++;
            }
            off += tw + 3;
        }
        return rows;
    }

    private float settingsH(Module m, float w) {
        float h = 0;
        for (Setting s : shown(m)) h += settingH(s, w);
        return h + (h > 0 ? 3 : 0);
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
        float t = closing ? 1 - (now - closedAt) / 1.8e8f : (now - opened) / 2.5e8f;
        if (closing && t <= 0) {
            super.close();
            return;
        }
        show = ease(t);
        float total = PANELS.length * (PW + OFF);
        float fit = Math.min(1f, sw() / (float) gs / total * 0.98f);
        fit = Math.min(fit, sh() / (float) gs / (PH + 80));
        float user = Math.max(0.5f, Modules.MENU.f("menuScale") / 100f);
        k = (float) gs * Math.min(fit, user) * (0.85f + 0.15f * show);
        int accent = Theme.accent();

        float base = Draw.fade;
        Draw.begin(ctx);
        // фон: лёгкое затемнение и свечение цвета темы снизу
        Draw.fade = base * show;
        Draw.round(ctx, 0, 0, sw(), sh(), 0, 0x50000000);
        Draw.gradient(ctx, 0, sh() * 0.45f, sw(), sh() * 0.55f, 0, Draw.alpha(accent, 0), Draw.alpha(accent, 0.28f));

        Module hov = null;
        for (int i = 0; i < PANELS.length; i++) {
            Module h = panel(ctx, i, accent);
            if (h != null) hov = h;
        }
        search(ctx);
        // подсказка под поиском
        if (hov != hovered) {
            hovered = hov;
            hoverSince = now;
        }
        if (hovered != null && binding == null) {
            String d = ModuleInfo.desc(hovered);
            float a = Math.min(1f, (now - hoverSince) / 3e8f - 0.6f);
            if (!d.isEmpty() && a > 0) {
                Fonts.Atlas f = font(6.5f);
                float[] r = searchRect();
                Draw.fade = base * show * a;
                Draw.text(ctx, f, d, sw() / 2 - f.width(d) / 2f, r[1] + r[3] + 7 * k, 0xFFB4B6C0);
            }
        }
        if (binding != null) {
            Fonts.Atlas f = font(7);
            String txt = "Нажмите клавишу для «" + binding.name + "» (Delete / Esc - убрать)";
            float[] r = searchRect();
            Draw.fade = base * show;
            Draw.text(ctx, f, txt, sw() / 2 - f.width(txt) / 2f, r[1] + r[3] + 7 * k, 0xFFFFFFFF);
        }
        Draw.fade = base;
        Draw.end(ctx);
    }

    /** Панель категории; возвращает функцию под мышкой. */
    private Module panel(DrawContext ctx, int i, int accent) {
        int tab = (int) PANELS[i][0];
        String title = (String) PANELS[i][1];
        float x = panelX(i), y = panelY(), w = PW * k, h = PH * k;
        float base = Draw.fade;
        // тень и сама панель
        for (int s = 3; s >= 1; s--)
            Draw.round(ctx, x - s * 2 * k, y - s * 2 * k, w + s * 4 * k, h + s * 4 * k, (7 + s * 2) * k, Draw.alpha(0xFF000000, 0.07f));
        Draw.round(ctx, x, y, w, h, 7 * k, 0xD20F0F0F);
        Draw.outline(ctx, x, y, w, h, 7 * k, Math.max(1, 0.6f * k), 0x22FFFFFF, 0x0CFFFFFF);
        Fonts.Atlas tf = font(11);
        Draw.text(ctx, tf, title, x + w / 2 - tf.width(title) / 2f, y + 13 * k - tf.lineHeight / 2f, 0xFFFFFFFF);
        glyph(ctx, (String) PANELS[i][2], x + 14 * k, y + 13.5f * k, 4.2f * k, accent);

        float top = y + HEADER * k, bottom = y + h - 6 * k;
        scrollTo[i] = Math.max(Math.min(0, (bottom - top) / k - content[i]), Math.min(0, scrollTo[i]));
        scroll[i] += (scrollTo[i] - scroll[i]) * Math.min(1f, dt * 14);
        ctx.enableScissor((int) x, (int) top, (int) (x + w), (int) bottom);
        Module hov = null;
        float cy = top + scroll[i] * k;
        if (tab >= 0) {
            for (Module m : modules(tab)) {
                float rh = row(ctx, m, x + 6.5f * k, cy, w - 13 * k, accent, top, bottom);
                if (in(x + 6.5f * k, cy, w - 13 * k, ROW * k) && my >= top && my <= bottom) hov = m;
                cy += rh + SPACE * k;
            }
        } else {
            float rh = row(ctx, Modules.MENU, x + 6.5f * k, cy, w - 13 * k, accent, top, bottom);
            cy += rh + SPACE * k;
            for (String[] a : ACTIONS) {
                action(ctx, a[1], x + 6.5f * k, cy, w - 13 * k, accent);
                cy += (ROW + SPACE) * k;
            }
        }
        content[i] = (cy - (top + scroll[i] * k)) / k;
        ctx.disableScissor();
        // полоса прокрутки
        float view = (bottom - top) / k;
        if (content[i] > view + 1) {
            float bh = Math.max(16, view * view / content[i]) * k;
            float by = top + (-scroll[i] / (content[i] - view)) * ((bottom - top) - bh);
            Draw.round(ctx, x + w - 3 * k, by, 1.6f * k, bh, 0.8f * k, 0x55FFFFFF);
        }
        Draw.fade = base;
        return hov;
    }

    private static final String[][] ACTIONS = {
            {"wardrobe", "Гардероб"}, {"hud", "Редактор HUD"}, {"configs", "Конфиги"}, {"classic", "Старое меню"}};

    private void action(DrawContext ctx, String name, float x, float y, float w, int accent) {
        float hv = animate("a" + name, in(x, y, w, ROW * k), 12);
        Draw.gradient(ctx, x, y, w, ROW * k, 5 * k, Draw.alpha(0xFF999999, 0.06f + 0.08f * hv), Draw.alpha(0xFF999999, 0));
        Fonts.Atlas f = font(8.5f);
        Draw.text(ctx, f, name, x + w / 12f, y + ROW * k / 2 - f.lineHeight / 2f, Draw.lerpColor(0xFFA0A2AC, 0xFFFFFFFF, hv));
        float ax = x + w - 10 * k, ay = y + ROW * k / 2;
        Draw.line(ctx, ax - 2 * k, ay - 3 * k, ax + 1.5f * k, ay, 1.2f * k, 0xFF9A9CA6);
        Draw.line(ctx, ax + 1.5f * k, ay, ax - 2 * k, ay + 3 * k, 1.2f * k, 0xFF9A9CA6);
    }

    /** Строка функции с раскрывающимися настройками. Возвращает полную высоту. */
    private float row(DrawContext ctx, Module m, float x, float y, float w, int accent, float top, float bottom) {
        List<Setting> st = shown(m);
        float openK = animate("o" + m.id, open.contains(m.id) && !st.isEmpty(), 14);
        float extra = settingsH(m, w / k) * openK * k;
        float h = ROW * k + extra;
        if (y > bottom || y + h < top) return h; // вне панели - не рисуем
        boolean on = m.enabled || m == Modules.MENU;
        float en = animate("e" + m.id, on, 12), hv = animate("h" + m.id, in(x, y, w, ROW * k), 14);
        int c1 = Draw.lerpColor(Draw.alpha(0xFF999999, 0.06f), Draw.alpha(accent, 0.26f), en);
        int c2 = Draw.lerpColor(Draw.alpha(0xFF999999, 0f), Draw.alpha(accent, 0.02f), en);
        Draw.gradient(ctx, x + 0.7f * k, y + k, w - 2 * k, h - 2 * k, 5 * k, c1, c2);
        if (hv > 0.01f) Draw.round(ctx, x + 0.7f * k, y + k, w - 2 * k, ROW * k - 2 * k, 5 * k, Draw.alpha(0xFFFFFFFF, 0.04f * hv));
        Fonts.Atlas f = font(8.5f);
        int tc = Draw.lerpColor(0xFF999999, 0xFFFFFFFF, en);
        if (binding == m) {
            String b = "Клавиша" + ".".repeat((int) (System.currentTimeMillis() / 300 % 4));
            Draw.text(ctx, f, b, x + w / 2 - f.width(b) / 2f, y + ROW * k / 2 - f.lineHeight / 2f, 0xFF999999);
        } else {
            Draw.text(ctx, f, m.name, x + w / 12f, y + ROW * k / 2 - f.lineHeight / 2f, tc);
            if (m.key >= 0) {
                Fonts.Atlas kf = font(6);
                String kn = keyName(m.key);
                float kx = x + w - (st.isEmpty() ? 8 : 20) * k - kf.width(kn);
                Draw.text(ctx, kf, kn, kx, y + ROW * k / 2 - kf.lineHeight / 2f, 0xFF7C7E88);
            }
            if (!st.isEmpty()) { // три точки
                int dc = Draw.lerpColor(0xFF6E7079, accent, openK);
                for (int d = 0; d < 3; d++) Draw.circle(ctx, x + w - 9 * k, y + (6.5f + d * 3.5f) * k, 0.95f * k, dc);
            }
        }
        if (openK > 0.01f) {
            ctx.enableScissor((int) x, (int) Math.max(top, y + ROW * k), (int) (x + w), (int) Math.min(bottom, y + h));
            float base = Draw.fade;
            Draw.fade = base * openK;
            float sy = y + ROW * k;
            for (Setting s : st) {
                float sh = settingH(s, w / k) * k;
                if (sy < bottom && sy + sh > top) setting(ctx, m, s, x, sy, w, accent);
                sy += sh;
            }
            Draw.fade = base;
            ctx.disableScissor();
        }
        return h;
    }

    private static final int GREY = 0xFF999999;

    private void setting(DrawContext ctx, Module m, Setting s, float x, float y, float w, int accent) {
        Fonts.Atlas f = font(6.5f), sf = font(5.8f);
        switch (s.type) {
            case TOGGLE -> {
                Draw.text(ctx, f, s.name, x + 7 * k, y + 7.5f * k - f.lineHeight / 2f, GREY);
                float on = animate("t" + m.id + s.id, s.on(), 14);
                float bx = x + w - 16 * k, by = y + 2.5f * k, bs = 10 * k;
                Draw.round(ctx, bx, by, bs, bs, 3 * k, 0xAA191919);
                if (on > 0.01f) {
                    Draw.round(ctx, bx, by, bs, bs, 3 * k, Draw.alpha(accent, 0.35f * on));
                    int cc = Draw.alpha(0xFFFFFFFF, on);
                    Draw.line(ctx, bx + 2.6f * k, by + 5.2f * k, bx + 4.4f * k, by + 7 * k, 1.2f * k, cc);
                    Draw.line(ctx, bx + 4.4f * k, by + 7 * k, bx + 7.6f * k, by + 3.2f * k, 1.2f * k, cc);
                }
            }
            case SLIDER -> {
                String v = fmt(s);
                Draw.text(ctx, sf, s.name, x + 5 * k, y + 5 * k - sf.lineHeight / 2f, GREY);
                Draw.text(ctx, sf, v, x + w - 6 * k - sf.width(v), y + 5 * k - sf.lineHeight / 2f, GREY);
                float tw = w - 10 * k, p = (float) ((s.value - s.min) / (s.max - s.min));
                String key = "s" + m.id + s.id;
                float a = anim.getOrDefault(key, p);
                a += (p - a) * Math.min(1f, dt * 20);
                anim.put(key, a);
                Draw.round(ctx, x + 5 * k, y + 12 * k, tw, 2 * k, k, 0x64373737);
                Draw.round(ctx, x + 5 * k, y + 12 * k, tw * a, 2 * k, k, Draw.lerpColor(0xC87B7B7B, accent, 0.5f));
                Draw.circle(ctx, x + 5 * k + tw * a, y + 13 * k, 2.6f * k, 0xFFB0B0B0);
            }
            case HUE -> {
                Draw.text(ctx, sf, s.name, x + 5 * k, y + 5 * k - sf.lineHeight / 2f, GREY);
                int col = m.color();
                Draw.round(ctx, x + w - 14 * k, y + 1.5f * k, 9 * k, 6 * k, 2 * k, col);
                float tw = w - 10 * k, bx = x + 5 * k, by = y + 11.5f * k;
                int n = 24;
                for (int j = 0; j < n; j++) {
                    int c1 = java.awt.Color.HSBtoRGB(j / (float) n, 0.75f, 1f) | 0xFF000000;
                    Draw.round(ctx, bx + tw * j / n, by, tw / n + 0.5f, 3 * k, 0, c1);
                }
                float p = (float) (s.value / 360.0);
                Draw.circle(ctx, bx + tw * p, by + 1.5f * k, 2.6f * k, 0xFFFFFFFF);
                Draw.circle(ctx, bx + tw * p, by + 1.5f * k, 1.6f * k, col);
            }
            case MODE -> {
                Draw.text(ctx, sf, s.name, x + 7 * k, y + 5 * k - sf.lineHeight / 2f, GREY);
                float off = 0, row = 0;
                for (int j = 0; j < s.modes.length; j++) {
                    String md = s.modes[j];
                    float tw = sf.width(md) / k + 6;
                    if (off > 0 && off + tw > w / k - 12) {
                        off = 0;
                        row++;
                    }
                    float cx = x + (6.5f + off) * k, cy = y + (10 + row * 11.5f) * k;
                    boolean sel = s.i() == j;
                    float hv = animate("m" + m.id + s.id + j, sel, 14);
                    Draw.round(ctx, cx, cy, tw * k, 9.5f * k, 2 * k, Draw.lerpColor(0x6A151515, Draw.alpha(accent, 0.45f), hv));
                    Draw.text(ctx, sf, md, cx + 3 * k, cy + 4.75f * k - sf.lineHeight / 2f, Draw.lerpColor(GREY, 0xFFFFFFFF, hv));
                    off += tw + 3;
                }
            }
            case TEXT -> {
                Draw.text(ctx, sf, s.name, x + 7 * k, y + 5 * k - sf.lineHeight / 2f, GREY);
                float bx = x + 6 * k, by = y + 10 * k, bw = w - 12 * k, bh = 12 * k;
                Draw.round(ctx, bx, by, bw, bh, 3 * k, typing == s ? 0xC8202024 : 0xA0151515);
                String tx = s.text + (typing == s && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
                if (tx.isEmpty()) tx = "...";
                ctx.enableScissor((int) bx, (int) by, (int) (bx + bw - 2 * k), (int) (by + bh));
                Draw.text(ctx, sf, tx, bx + 3 * k, by + bh / 2 - sf.lineHeight / 2f, typing == s ? 0xFFFFFFFF : GREY);
                ctx.disableScissor();
            }
            case BUTTON -> {
                float hv = animate("b" + m.id + s.id, in(x + 6 * k, y + 1.5f * k, w - 12 * k, 12 * k), 14);
                Draw.round(ctx, x + 6 * k, y + 1.5f * k, w - 12 * k, 12 * k, 3 * k, Draw.lerpColor(0xA0151515, Draw.alpha(accent, 0.4f), hv));
                Draw.text(ctx, f, s.name, x + w / 2 - f.width(s.name) / 2f, y + 7.5f * k - f.lineHeight / 2f, 0xFFD0D0D6);
            }
            case BIND -> {
                Draw.text(ctx, f, s.name, x + 7 * k, y + 7.5f * k - f.lineHeight / 2f, GREY);
                String kn = bindSetting == s ? "..." : s.keyName();
                float kw = sf.width(kn) + 8 * k;
                Draw.round(ctx, x + w - 6 * k - kw, y + 2 * k, kw, 11 * k, 3 * k, 0xA0151515);
                Draw.text(ctx, sf, kn, x + w - 2 * k - kw, y + 7.5f * k - sf.lineHeight / 2f, 0xFFD0D0D6);
            }
        }
    }

    private static String fmt(Setting s) {
        double v = s.value;
        if (s.step >= 1 && Math.abs(v - Math.round(v)) < 1e-6) return String.valueOf(Math.round(v));
        return String.format(Locale.ROOT, s.step >= 0.1 ? "%.1f" : "%.2f", v);
    }

    private void search(DrawContext ctx) {
        float[] r = searchRect();
        Draw.round(ctx, r[0], r[1], r[2], r[3], 6 * k, 0xC80F0F0F);
        Draw.outline(ctx, r[0], r[1], r[2], r[3], 6 * k, Math.max(1, 0.6f * k), searchFocus ? Draw.alpha(Theme.accent(), 0.6f) : 0x22FFFFFF, searchFocus ? Draw.alpha(Theme.accent(), 0.3f) : 0x0CFFFFFF);
        Fonts.Atlas f = font(7.5f);
        String txt = search.isEmpty() && !searchFocus ? "Поиск" : search + (searchFocus && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
        Draw.text(ctx, f, txt, r[0] + 6 * k, r[1] + r[3] / 2 - f.lineHeight / 2f, search.isEmpty() && !searchFocus ? 0xFF8A8C96 : 0xFFFFFFFF);
        // лупа
        float lx = r[0] + r[2] - 11 * k, ly = r[1] + r[3] / 2 - 1 * k;
        Draw.arc(ctx, lx, ly, 3 * k, 1.1f * k, 0, Math.PI * 2, 0xFF8A8C96);
        Draw.line(ctx, lx + 2.2f * k, ly + 2.2f * k, lx + 4.4f * k, ly + 4.4f * k, 1.2f * k, 0xFF8A8C96);
    }

    /** Простые значки категорий. */
    private static void glyph(DrawContext ctx, String kind, float cx, float cy, float r, int c) {
        float lw = Math.max(1f, r * 0.28f);
        switch (kind) {
            case "eye" -> {
                Draw.arc(ctx, cx, cy + r * 0.9f, r * 1.25f, lw, Math.PI * 1.2, Math.PI * 0.6, c);
                Draw.arc(ctx, cx, cy - r * 0.9f, r * 1.25f, lw, Math.PI * 0.2, Math.PI * 0.6, c);
                Draw.circle(ctx, cx, cy, r * 0.38f, c);
            }
            case "player" -> {
                Draw.circle(ctx, cx, cy - r * 0.45f, r * 0.42f, c);
                Draw.arc(ctx, cx, cy + r * 0.85f, r * 0.75f, lw, Math.PI, Math.PI, c);
            }
            case "hud" -> {
                Draw.outline(ctx, cx - r, cy - r * 0.75f, r * 2, r * 1.5f, r * 0.3f, lw, c, c);
                Draw.round(ctx, cx - r * 0.6f, cy - r * 0.35f, r * 0.7f, r * 0.25f, 0, c);
            }
            case "grid" -> {
                float q = r * 0.8f, g = r * 0.25f;
                for (int a = 0; a < 2; a++)
                    for (int b = 0; b < 2; b++)
                        Draw.round(ctx, cx - q - g / 2 + a * (q + g), cy - q - g / 2 + b * (q + g), q, q, q * 0.3f, c);
            }
            default -> {
                for (int j = 0; j < 8; j++) {
                    double a = Math.PI / 4 * j;
                    Draw.line(ctx, cx + (float) Math.cos(a) * r * 0.55f, cy + (float) Math.sin(a) * r * 0.55f,
                            cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, lw * 1.4f, c);
                }
                Draw.arc(ctx, cx, cy, r * 0.55f, lw, 0, Math.PI * 2, c);
            }
        }
    }

    /** Меню выбранного типа. */
    public static Screen menu() { return Modules.MENU.i("gui") == 0 ? new DropGui() : new ClickGui(); }

    private static final java.util.Set<String> HELD = new java.util.HashSet<>();

    /** Каждый тик: клавиши функций (только в игре, без открытых окон). */
    public static void keys(MinecraftClient mc) {
        boolean free = mc.currentScreen == null && mc.player != null;
        for (Module m : Modules.ALL) {
            if (m.key < 0) continue;
            boolean down = free && dev.overvisuals.Compat.keyDown(m.key);
            if (down && HELD.add(m.id)) {
                m.enabled = !m.enabled;
                Config.save();
            } else if (!down) HELD.remove(m.id);
        }
    }

    static String keyName(int key) {
        return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
    }

    // ================= ввод =================
    /** Обход всех видимых элементов: возвращает true, если клик обработан. */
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
        float[] sr = searchRect();
        searchFocus = in(sr[0], sr[1], sr[2], sr[3]);
        if (searchFocus) {
            if (button == 1) search = "";
            return true;
        }
        for (int i = 0; i < PANELS.length; i++) {
            int tab = (int) PANELS[i][0];
            float x = panelX(i), y = panelY(), w = PW * k, h = PH * k;
            float top = y + HEADER * k, bottom = y + h - 6 * k;
            if (!in(x, top, w, bottom - top)) continue;
            float cy = top + scroll[i] * k, rx = x + 6.5f * k, rw = w - 13 * k;
            List<Module> list = tab >= 0 ? modules(tab) : List.of(Modules.MENU);
            for (Module m : list) {
                List<Setting> st = shown(m);
                float openK = anim.getOrDefault("o" + m.id, 0f);
                float rh = ROW * k + settingsH(m, rw / k) * openK * k;
                if (in(rx, cy, rw, ROW * k)) {
                    if (button == 0 && m != Modules.MENU) {
                        m.enabled = !m.enabled;
                        Config.save();
                    } else if (button == 1 && !st.isEmpty()) {
                        if (!open.remove(m.id)) open.add(m.id);
                    } else if (button == 2 && m != Modules.MENU) binding = m;
                    return true;
                }
                if (openK > 0.5f && in(rx, cy + ROW * k, rw, rh - ROW * k)) {
                    float sy = cy + ROW * k;
                    for (Setting s : st) {
                        float sh = settingH(s, rw / k) * k;
                        if (in(rx, sy, rw, sh)) {
                            settingClick(m, s, rx, sy, rw, button);
                            return true;
                        }
                        sy += sh;
                    }
                    return true;
                }
                cy += rh + SPACE * k;
            }
            if (tab < 0) for (String[] a : ACTIONS) {
                if (in(rx, cy, rw, ROW * k)) {
                    runAction(a[0]);
                    return true;
                }
                cy += (ROW + SPACE) * k;
            }
            return true;
        }
        return false;
    }

    private void runAction(String id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Config.save();
        switch (id) {
            case "wardrobe" -> mc.setScreen(new CosmeticsScreen());
            case "hud" -> mc.setScreen(new HudEditor());
            case "configs" -> {
                ClickGui g = new ClickGui();
                mc.setScreen(g);
                g.debugTab(3);
            }
            default -> {
                Modules.MENU.get("gui").value = 1;
                Config.save();
                mc.setScreen(new ClickGui());
            }
        }
    }

    private void settingClick(Module m, Setting s, float x, float y, float w, int button) {
        switch (s.type) {
            case TOGGLE -> s.value = s.on() ? 0 : 1;
            case SLIDER -> {
                if (button == 1) return;
                dragging = s;
                dragX = x + 5 * k;
                dragW = w - 10 * k;
                drag();
            }
            case HUE -> {
                if (my < y + 9 * k) return;
                dragging = s;
                dragX = x + 5 * k;
                dragW = w - 10 * k;
                drag();
            }
            case MODE -> {
                Fonts.Atlas sf = font(5.8f);
                float off = 0, row = 0;
                for (int j = 0; j < s.modes.length; j++) {
                    float tw = sf.width(s.modes[j]) / k + 6;
                    if (off > 0 && off + tw > w / k - 12) {
                        off = 0;
                        row++;
                    }
                    if (in(x + (6.5f + off) * k, y + (10 + row * 11.5f) * k, tw * k, 9.5f * k)) {
                        s.value = j;
                        break;
                    }
                    off += tw + 3;
                }
                if (button == 1) s.value = (s.i() + 1) % s.modes.length;
            }
            case TEXT -> typing = s;
            case BUTTON -> {
                if (s.action != null) s.action.run();
            }
            case BIND -> bindSetting = s;
        }
        Config.save();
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
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        for (int i = 0; i < PANELS.length; i++)
            if (in(panelX(i), panelY(), PW * k, PH * k)) {
                scrollTo[i] += (float) v * 22;
                return true;
            }
        return false;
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
            for (int i = 0; i < scrollTo.length; i++) scrollTo[i] = 0;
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
        if (key == 344 && search.isEmpty()) { // правый Shift - закрыть
            close();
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
