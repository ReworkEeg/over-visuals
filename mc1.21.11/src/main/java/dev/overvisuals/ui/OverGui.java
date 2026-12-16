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
 * Основное меню Over: окно с поиском и сеткой карточек в 4 колонки (название, переключатель, описание),
 * снизу - плавающая панель вкладок. Настройки функции открываются панелью сбоку (ПКМ),
 * у всех кнопок есть подсказки с задержкой, действия сопровождаются звуком и уведомлением внизу окна.
 * Темы окна выбираются на вкладке «Темы».
 */
public class OverGui extends Screen {
    // ---------- размеры в единицах окна (1 единица ~ 1 пиксель на 1000p) ----------
    private static final float W = 800, H = 538, RAIL_GAP = 10, RAIL_H = 52, TOTAL_H = H + RAIL_GAP + RAIL_H;
    private static final float HEADER_H = 54, CHIPS_H = 40, CARD_W = (W - 40 - 30) / 4f, PANEL_W = 248;
    private static final float F_REG = 13, F_SMALL = 11.5f, F_MICRO = 10, F_CARD = 13.5f, F_MED = 14, F_H1 = 22;

    // ---------- вкладки ----------
    private static final int T_VIS = 0, T_PLAYER = 1, T_HUD = 2, T_UTIL = 3, T_CONFIGS = 4, T_THEMES = 5;
    private static final String[] TAB_NAMES = {"Визуалы", "Игрок", "HUD", "Утилиты", "Конфиги", "Темы"};
    private static final int[] TAB_MODULES = {0, 4, 1, 2};
    private static final String[] TAB_ICONS = {"eye", "person", "hud", "grid", "folder", "theme"};

    // ---------- темы ----------
    private record Preset(String name, int w, int t, int a) { }

    private static final Preset[] PRESETS = {
            new Preset("Графит", 0xFF0E0E11, 0xFFF1F1F4, 0xFF8FA6FF),
            new Preset("Светлая", 0xFFF7F7FA, 0xFF18181D, 0xFF4272F0),
            new Preset("Полночь", 0xFF0A0F1F, 0xFFE4EAFF, 0xFF58A0FF),
            new Preset("Роза", 0xFF1A1116, 0xFFFBEDF2, 0xFFFF7AA0),
            new Preset("Лес", 0xFF0F1A14, 0xFFE8F3EC, 0xFF5CCF88),
            new Preset("Фиалка", 0xFF14101F, 0xFFEEE8FF, 0xFFA88AFF),
            new Preset("Песок", 0xFFF5EFE4, 0xFF2A2418, 0xFFC47A2C),
            new Preset("Моно", 0xFF0B0B0B, 0xFFEDEDED, 0xFFFFFFFF)};

    private static int TX, MU, LN, OFF, PN, HV, AC, ON, WIN, SURF, TIP;
    private static boolean DARK;

    private static int lum255(int c) { return (int) (0.299f * (c >> 16 & 255) + 0.587f * (c >> 8 & 255) + 0.114f * (c & 255)); }

    private static int preset() { return Math.max(0, Math.min(PRESETS.length - 1, (int) Modules.MENU.f("otheme"))); }

    private static void applyTheme() {
        Preset p = PRESETS[preset()];
        DARK = lum255(p.w) < 128;
        TX = p.t;
        MU = Draw.lerpColor(p.w, p.t, 0.55f);
        LN = Draw.alpha(p.t, 0.09f);
        OFF = Draw.alpha(p.t, 0.13f);
        PN = Draw.alpha(p.t, 0.05f);
        HV = Draw.alpha(p.t, 0.09f);
        AC = Modules.MENU.f("sat") > 8 ? Theme.accent() | 0xFF000000 : p.a;
        ON = lum255(AC) > 140 ? 0xFF0A0A0C : 0xFFFFFFFF;
        WIN = Draw.alpha(p.w, 0.93f);
        SURF = Draw.lerpColor(p.w, p.t, DARK ? 0.06f : 0.03f) | 0xFF000000;
        TIP = Draw.lerpColor(p.w, p.t, DARK ? 0.12f : 0.08f) | 0xFF000000;
    }

    // ---------- состояние между открытиями ----------
    private static int tab = T_VIS;
    private static String search = "";
    private static final Map<Integer, Float> SCROLL = new HashMap<>();
    private static String activeProfile = "";
    private static int themeFilter = 0;

    // ---------- состояние окна ----------
    private final Map<String, Float> anim = new HashMap<>();
    private final Set<Setting> ddOpen = new HashSet<>();
    private float u, ox, oy, mx, my, dt, pop, scroll, scrollTo, contentH, panelScroll, panelIn;
    private long last = System.nanoTime(), appearStart = System.currentTimeMillis();
    private boolean closing, searchFocus, nameFocus;
    private Module panel;
    private Module bindModule;
    private Setting binding, typing, dragging;
    private float dragX, dragW;
    private String newName = "", deleteArmed = "";
    private String toast = "";
    private long toastAt;
    private String tipText, prevTip;
    private float[] tipRect;
    private long tipSince;
    private final List<Object[]> hits = new ArrayList<>(); // {вид, x, y, w, h, данные}

    public OverGui() {
        super(Text.literal("Over Visuals"));
        scroll = scrollTo = SCROLL.getOrDefault(tab, 0f);
        OverUi.sound(1.25f, 0.35f);
    }

    // ================= основа =================
    private static float ease(float t) { return 1 - (float) Math.pow(1 - Math.max(0, Math.min(1, t)), 3); }

    private static float back(float t) {
        t = Math.max(0, Math.min(1, t));
        float c1 = 1.4f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    private float animate(String k, boolean on, float speed) {
        float v = anim.getOrDefault(k, on ? 1f : 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * speed);
        anim.put(k, v);
        return v;
    }

    private float animate(String k, boolean on) { return animate(k, on, 14); }

    private boolean hit(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    private static int mix(int a, int b, float t) { return Draw.lerpColor(a, b, Math.max(0, Math.min(1, t))); }

    private Fonts.Atlas font(float size) { return Fonts.get(Math.max(6, Math.round(size * u))); }

    private float fW(float size, String s) { return font(size).width(s) / u; }

    private float fH(float size) { return font(size).lineHeight / u; }

    // перевод единиц окна в пиксели
    private float X(float x) { return ox + x * u; }

    private float Y(float y) { return oy + y * u; }

    private DrawContext ctx;

    private void rect(float x, float y, float w, float h, float r, int c) {
        if ((c >>> 24) == 0 || w <= 0 || h <= 0) return;
        Draw.round(ctx, X(x), Y(y), w * u, h * u, Math.min(r, Math.min(w, h) / 2f) * u, c);
    }

    private void outline(float x, float y, float w, float h, float r, int c) {
        Draw.outline(ctx, X(x), Y(y), w * u, h * u, r * u, Math.max(1f, u), c, c);
    }

    private void text(float size, String s, float x, float y, int c) { Draw.text(ctx, font(size), s, X(x), Y(y), c); }

    private void textMid(float size, String s, float x, float y, float h, int c) { text(size, s, x, y + (h - fH(size)) / 2f, c); }

    private void icon(String kind, float cx, float cy, float size, int c) {
        float r = size * 0.5f * u, x = X(cx), y = Y(cy), lw = Math.max(1.2f, size * 0.09f * u);
        switch (kind) {
            case "x" -> {
                Draw.line(ctx, x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, lw, c);
                Draw.line(ctx, x + r * 0.6f, y - r * 0.6f, x - r * 0.6f, y + r * 0.6f, lw, c);
            }
            case "check" -> {
                Draw.line(ctx, x - r * 0.65f, y + r * 0.02f, x - r * 0.18f, y + r * 0.5f, lw, c);
                Draw.line(ctx, x - r * 0.18f, y + r * 0.5f, x + r * 0.7f, y - r * 0.5f, lw, c);
            }
            case "down", "up" -> {
                float d = kind.equals("down") ? 1 : -1;
                Draw.line(ctx, x - r * 0.55f, y - r * 0.25f * d, x, y + r * 0.3f * d, lw, c);
                Draw.line(ctx, x, y + r * 0.3f * d, x + r * 0.55f, y - r * 0.25f * d, lw, c);
            }
            case "left" -> {
                Draw.line(ctx, x + r * 0.25f, y - r * 0.55f, x - r * 0.3f, y, lw, c);
                Draw.line(ctx, x - r * 0.3f, y, x + r * 0.25f, y + r * 0.55f, lw, c);
            }
            case "sun" -> {
                Draw.circle(ctx, x, y, r * 0.38f, c);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    Draw.line(ctx, x + (float) Math.cos(a) * r * 0.62f, y + (float) Math.sin(a) * r * 0.62f,
                            x + (float) Math.cos(a) * r * 0.88f, y + (float) Math.sin(a) * r * 0.88f, lw, c);
                }
            }
            case "moon" -> {
                Draw.circle(ctx, x, y, r * 0.72f, c);
                Draw.circle(ctx, x + r * 0.36f, y - r * 0.3f, r * 0.6f, SURF);
            }
            case "trash" -> {
                Draw.line(ctx, x - r * 0.7f, y - r * 0.5f, x + r * 0.7f, y - r * 0.5f, lw, c);
                Draw.line(ctx, x - r * 0.2f, y - r * 0.75f, x + r * 0.2f, y - r * 0.75f, lw, c);
                Draw.outline(ctx, x - r * 0.5f, y - r * 0.35f, r, r * 1.1f, r * 0.15f, lw, c, c);
            }
            case "save" -> {
                Draw.outline(ctx, x - r * 0.7f, y - r * 0.7f, r * 1.4f, r * 1.4f, r * 0.2f, lw, c, c);
                Draw.round(ctx, x - r * 0.35f, y - r * 0.7f, r * 0.7f, r * 0.45f, r * 0.08f, c);
                Draw.round(ctx, x - r * 0.4f, y + r * 0.1f, r * 0.8f, r * 0.45f, r * 0.08f, c);
            }
            case "download" -> {
                Draw.line(ctx, x, y - r * 0.75f, x, y + r * 0.25f, lw, c);
                Draw.line(ctx, x - r * 0.4f, y - r * 0.15f, x, y + r * 0.25f, lw, c);
                Draw.line(ctx, x + r * 0.4f, y - r * 0.15f, x, y + r * 0.25f, lw, c);
                Draw.line(ctx, x - r * 0.7f, y + r * 0.7f, x + r * 0.7f, y + r * 0.7f, lw, c);
            }
            case "plus" -> {
                Draw.line(ctx, x - r * 0.6f, y, x + r * 0.6f, y, lw, c);
                Draw.line(ctx, x, y - r * 0.6f, x, y + r * 0.6f, lw, c);
            }
            case "keyboard" -> {
                Draw.outline(ctx, x - r * 0.85f, y - r * 0.55f, r * 1.7f, r * 1.1f, r * 0.2f, lw * 0.8f, c, c);
                for (int i = 0; i < 3; i++) Draw.circle(ctx, x - r * 0.45f + i * r * 0.45f, y - r * 0.12f, lw * 0.6f, c);
                Draw.line(ctx, x - r * 0.4f, y + r * 0.22f, x + r * 0.4f, y + r * 0.22f, lw * 0.8f, c);
            }
            case "pencil" -> {
                Draw.line(ctx, x - r * 0.6f, y + r * 0.6f, x + r * 0.55f, y - r * 0.55f, lw * 1.6f, c);
                Draw.line(ctx, x - r * 0.75f, y + r * 0.75f, x - r * 0.45f, y + r * 0.65f, lw, c);
            }
            case "sliders" -> {
                for (int i = 0; i < 3; i++) {
                    float yy = y - r * 0.55f + i * r * 0.55f, kx = x + (i == 1 ? 0.3f : -0.3f) * r;
                    Draw.line(ctx, x - r * 0.75f, yy, x + r * 0.75f, yy, lw * 0.8f, c);
                    Draw.circle(ctx, kx, yy, r * 0.2f, c);
                }
            }
            case "logo" -> Hud.logo(ctx, x, y, r * 0.95f, r / 9f, c);
            case "eye" -> {
                Draw.arc(ctx, x, y + r * 0.75f, r * 1.1f, lw, -Math.PI * 0.79, Math.PI * 0.58, c);
                Draw.arc(ctx, x, y - r * 0.75f, r * 1.1f, lw, Math.PI * 0.21, Math.PI * 0.58, c);
                Draw.circle(ctx, x, y, r * 0.28f, c);
            }
            case "hud" -> {
                Draw.outline(ctx, x - r * 0.85f, y - r * 0.65f, r * 1.7f, r * 1.2f, r * 0.2f, lw, c, c);
                Draw.line(ctx, x - r * 0.3f, y + r * 0.85f, x + r * 0.3f, y + r * 0.85f, lw, c);
                Draw.round(ctx, x - r * 0.55f, y - r * 0.35f, r * 0.5f, r * 0.2f, r * 0.08f, c);
            }
            case "grid" -> {
                for (int i = 0; i < 4; i++)
                    Draw.round(ctx, x - r * 0.75f + (i % 2) * r * 0.85f, y - r * 0.75f + (i / 2) * r * 0.85f, r * 0.65f, r * 0.65f, r * 0.18f, c);
            }
            default -> OverUi.icon(ctx, kind, x, y, r * 0.95f, c, SURF);
        }
    }

    private void tooltip(boolean hovered, String text, float x, float y, float w, float h) {
        if (hovered) {
            tipText = text;
            tipRect = new float[]{x, y, w, h};
        }
    }

    private void showToast(String msg) {
        toast = msg;
        toastAt = System.currentTimeMillis();
    }

    // ================= раскладка =================
    private void layout() {
        MinecraftClient mc = MinecraftClient.getInstance();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        float base = fh / 800f * Modules.MENU.f("menuScale") / 100f;
        float fit = Math.min((fw - 24) / W, (fh - 30) / TOTAL_H);
        u = Math.max(0.3f, Math.min(base, fit)) * (0.93f + 0.07f * back(pop));
        ox = (fw - W * u) / 2f;
        oy = (fh - TOTAL_H * u) / 2f;
    }

    private void mouse(double mouseX, double mouseY) {
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) ((mouseX * gs - ox) / u);
        my = (float) ((mouseY * gs - oy) / u);
    }

    private float screenW() { return MinecraftClient.getInstance().getWindow().getFramebufferWidth() / u; }

    private boolean moduleTab() { return tab < T_CONFIGS; }

    private List<Module> modules() {
        List<Module> list = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (Module m : Modules.ALL) {
            if (m == Modules.MENU || m.hidden) continue;
            if (!q.isEmpty()) {
                if (!m.name.toLowerCase(Locale.ROOT).contains(q) && !ModuleInfo.desc(m).toLowerCase(Locale.ROOT).contains(q)) continue;
            } else if (m.tab() != TAB_MODULES[tab]) continue;
            list.add(m);
        }
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    private static boolean hasSettings(Module m) { return m.settings.stream().anyMatch(Setting::shown); }

    private static String keyName(int k) {
        if (k == -1) return "";
        if (k <= -100) return switch (-100 - k) { case 0 -> "ЛКМ"; case 1 -> "ПКМ"; case 2 -> "СКМ"; default -> "Мышь " + (-99 - k); };
        return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(k).getLocalizedText().getString();
    }

    private List<String> wrap(float size, String s, float maxW, int maxLines) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        String cur = "";
        for (String word : s.split(" ")) {
            String t = cur.isEmpty() ? word : cur + " " + word;
            if (fW(size, t) <= maxW) cur = t;
            else {
                if (!cur.isEmpty()) out.add(cur);
                cur = word;
            }
        }
        if (!cur.isEmpty()) out.add(cur);
        if (out.size() > maxLines) {
            out = new ArrayList<>(out.subList(0, maxLines));
            out.set(maxLines - 1, fit(size, out.get(maxLines - 1) + "...", maxW));
        }
        return out;
    }

    private String fit(float size, String s, float maxW) {
        if (fW(size, s) <= maxW) return s;
        while (s.length() > 1 && fW(size, s + "...") > maxW) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    // ================= отрисовка =================
    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (net.minecraft.client.MinecraftClient.getInstance().world == null) MainMenu.sky(context, width, height);
        int a = (int) (0x70 * ease(pop));
        context.fill(0, 0, width, height, a << 24);
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        if (Modules.MENU.i("type") != 4 && !closing) {
            Config.save();
            MinecraftClient.getInstance().setScreen(ClickGui.menu());
            return;
        }
        renderBackground(c, mouseX, mouseY, delta);
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        pop = Math.max(0, Math.min(1, pop + (closing ? -dt / 0.16f : dt / 0.32f)));
        if (closing && pop <= 0) {
            Draw.fade = 1;
            super.close();
            return;
        }
        applyTheme();
        mouse(mouseX, mouseY);
        ctx = c;
        hits.clear();
        tipText = null;
        tipRect = null;
        scrollTo = Math.max(-Math.max(0, contentH - bodyH()), Math.min(0, scrollTo));
        scroll += (scrollTo - scroll) * Math.min(1, dt * 16);
        panelIn = Math.max(0, Math.min(1, panelIn + (panel != null ? dt * 6 : -dt * 8)));
        if (dragging != null) drag();

        Draw.begin(c);
        float base = Draw.fade;
        Draw.fade = ease(pop);
        window();
        header();
        if (tab == T_THEMES) chips();
        body();
        rail();
        if (panel != null) settingsPanel();
        listenOverlay();
        drawToast();
        drawTooltip();
        Draw.fade = base;
        Draw.end(c);
    }

    private void window() {
        for (int i = 5; i >= 1; i--) rect(-i * 3, -i * 3 + 6, W + i * 6, H + i * 6, 16 + i * 3, Draw.alpha(0xFF000000, DARK ? 0.07f : 0.03f));
        rect(0, 0, W, H, 16, WIN);
        outline(0, 0, W, H, 16, Draw.alpha(TX, 0.07f));
        // мягкое свечение цвета акцента сверху
        ctx.enableScissor((int) X(0), (int) Y(0), (int) X(W), (int) Y(H));
        for (int i = 0; i < 5; i++) Draw.circle(ctx, X(W * 0.82f), Y(-30), (150 - i * 26) * u, Draw.alpha(AC, 0.025f));
        ctx.disableScissor();
    }

    private void header() {
        float right = W - 20;
        boolean focused = searchFocus;
        float sf = animate("sf", focused, 12);
        float sw = 170 + sf * 30, sh = 28, sx = right - sw, sy = (HEADER_H - sh) / 2f;
        hits.add(new Object[]{"search", sx, sy, sw, sh, null});
        rect(sx, sy, sw, sh, 10, focused ? OFF : mix(PN, HV, animate("sh", hit(sx, sy, sw, sh))));
        boolean showShortcut = !focused && search.isEmpty();
        float shortW = 30 + fW(F_SMALL, "Ctrl + F"), badgeX = sx + sw - 5 - shortW;
        float textRight = showShortcut ? badgeX - 7 : sx + sw - 8;
        if (showShortcut) {
            rect(badgeX, sy + 4, shortW, 20, 6, OFF);
            icon("keyboard", badgeX + 13, sy + 14, 12, MU);
            textMid(F_SMALL, "Ctrl + F", badgeX + 23, sy + 4, 20, MU);
        }
        boolean clear = !search.isEmpty();
        boolean clearHover = clear && hit(sx + 4, sy, 24, sh);
        icon(clear ? "x" : "search", sx + 17.5f, sy + sh / 2f, clear ? 13 : 15, clear ? (clearHover ? TX : MU) : MU);
        if (clear) hits.add(new Object[]{"searchClear", sx + 4, sy, 24f, sh, null});
        tooltip(clearHover, "Очистить поиск", sx + 4, sy, 24, sh);
        String t = search.isEmpty() ? (focused ? "" : "Поиск") : search;
        float tw = fW(F_REG, t), shift = focused ? Math.max(0, tw + 2 - (textRight - sx - 32)) : 0;
        ctx.enableScissor((int) X(sx + 32), (int) Y(sy), (int) X(textRight), (int) Y(sy + sh));
        textMid(F_REG, t, sx + 32 - shift, sy, sh, search.isEmpty() ? MU : TX);
        if (focused && System.currentTimeMillis() / 500 % 2 == 0) rect(sx + 33 + tw - shift, sy + 7, 1, sh - 14, 0.5f, TX);
        ctx.disableScissor();
        // хлебные крошки: логотип / Over Visuals / вкладка
        float bx = 20;
        icon("logo", bx + 8, HEADER_H / 2f, 18, AC);
        float tx = bx + 26;
        textMid(F_MED, "Over Visuals", tx, 0, HEADER_H, TX);
        tx += fW(F_MED, "Over Visuals") + 6;
        textMid(F_MED, "/", tx, 0, HEADER_H, MU);
        tx += fW(F_MED, "/") + 6;
        String crumb = !search.isBlank() && moduleTab() ? "Поиск: " + modules().size() : TAB_NAMES[tab];
        textMid(F_CARD, crumb, tx, 0, HEADER_H, Draw.alpha(TX, 0.6f));
        rect(20, HEADER_H, W - 40, 1, 0, LN);
    }

    private void chips() {
        String[] labels = {"Все", "Тёмные", "Светлые"};
        float cx = 20, cy = HEADER_H + 12, ch = 22;
        for (int i = 0; i < labels.length; i++) {
            float cw = fW(F_REG, labels[i]) + 28;
            boolean act = themeFilter == i, hv = hit(cx, cy, cw, ch);
            if (act) rect(cx, cy, cw, ch, ch / 2f, TX);
            else if (hv) rect(cx, cy, cw, ch, ch / 2f, PN);
            textMid(F_REG, labels[i], cx + 14, cy, ch, act ? PRESETS[preset()].w | 0xFF000000 : hv ? TX : MU);
            hits.add(new Object[]{"chip", cx, cy, cw, ch, i});
            cx += cw + 6;
        }
    }

    private float bodyTop() { return HEADER_H + (tab == T_THEMES ? CHIPS_H : 0) + 14; }

    private float bodyH() { return H - 20 - bodyTop(); }

    private void body() {
        float top = bodyTop(), bottom = H - 20, left = 20, availW = W - 40;
        ctx.enableScissor((int) X(left - 4), (int) Y(top - 4), (int) X(left + availW + 4), (int) Y(bottom + 2));
        float oy2 = top + scroll;
        if (tab == T_CONFIGS) contentH = configs(left, oy2, availW);
        else if (tab == T_THEMES) contentH = themes(left, oy2, availW);
        else contentH = cards(left, oy2, availW);
        ctx.disableScissor();
        // затухание у нижнего края
        float maxScroll = Math.max(0, contentH - bodyH());
        if (maxScroll > 1) {
            float th = Math.max(20, bodyH() * bodyH() / contentH), ty = top + (-scroll / maxScroll) * (bodyH() - th);
            rect(left + availW + 6, ty, 3, th, 1.5f, OFF);
        }
    }

    // ---------- карточки функций ----------
    private float cardHeight(Module m) {
        int lines = wrap(F_SMALL, ModuleInfo.desc(m), CARD_W - 28, 4).size();
        return Math.max(84, 12 + fH(F_CARD) + 6 + lines * fH(F_SMALL) + 12);
    }

    private float cards(float x, float y0, float availW) {
        List<Module> list = modules();
        if (list.isEmpty()) {
            String msg = search.isBlank() ? "Здесь пока ничего нет" : "Ничего не найдено - попробуйте другое слово";
            text(F_REG, msg, x + 8, y0 + 6, MU);
            return 30;
        }
        long now = System.currentTimeMillis();
        float y = y0, gap = 10;
        boolean blockHover = my < bodyTop() || my > H - 20;
        for (int first = 0; first < list.size(); first += 4) {
            float rowH = 0;
            for (int i = first; i < Math.min(first + 4, list.size()); i++) rowH = Math.max(rowH, cardHeight(list.get(i)));
            for (int i = first; i < Math.min(first + 4, list.size()); i++) {
                Module m = list.get(i);
                float cx = x + (i - first) * (CARD_W + gap);
                float p = ease((now - appearStart - i * 22) / 260f);
                if (p <= 0.01f || y + rowH < bodyTop() - 10 || y > H) continue;
                float cy = y + (1 - p) * 10;
                card(m, cx, cy, CARD_W, rowH, p, !blockHover);
            }
            y += rowH + gap;
        }
        return y - y0 - gap;
    }

    private void card(Module m, float x, float y, float w, float h, float appear, boolean canHover) {
        float fade = Draw.fade;
        Draw.fade = fade * appear;
        boolean hovered = canHover && hit(x, y, w, h) && bindModule == null;
        float hv = animate("h" + m.id, hovered), on = animate("o" + m.id, m.enabled, 12), sel = animate("p" + m.id, panel == m);
        float lift = -2 * hv;
        if (hv > 0.01f) rect(x, y - 2, w, h, 12, Draw.alpha(TX, 0.025f * hv));
        rect(x, y + lift, w, h, 12, mix(PN, HV, hv * 0.6f));
        if (sel > 0.01f) outline(x, y + lift, w, h, 12, Draw.alpha(AC, 0.65f * sel));
        float tx = x + 14, ty = y + lift + 12;
        String key = bindModule == m ? "..." : keyName(m.key);
        float badgeW = key.isEmpty() ? 0 : fW(F_MICRO, key) + 12;
        float swX = x + w - 46, swY = y + lift + 12;
        float titleW = Math.max(20, w - 66 - (badgeW > 0 ? badgeW + 6 : 0));
        text(F_CARD, fit(F_CARD, m.name, titleW), tx, ty, mix(MU, TX, Math.max(on, hv * 0.6f)));
        toggleSwitch(swX, swY, on);
        if (badgeW > 0) {
            float bx = swX - 6 - badgeW;
            rect(bx, swY + 1, badgeW, 17, 5, bindModule == m ? Draw.alpha(AC, 0.35f) : OFF);
            textMid(F_MICRO, key, bx + 6, swY + 1, 17, bindModule == m ? TX : MU);
        }
        float dy = ty + fH(F_CARD) + 6;
        for (String line : wrap(F_SMALL, ModuleInfo.desc(m), w - 28, 4)) {
            text(F_SMALL, line, tx, dy, Draw.alpha(MU, Math.max(0.35f, appear)));
            dy += fH(F_SMALL);
        }
        // значок настроек в правом нижнем углу
        if (hasSettings(m)) {
            float gx = x + w - 22, gy = y + lift + h - 18;
            boolean gh = canHover && hit(gx - 9, gy - 9, 18, 18);
            float gv = Math.max(hv, sel);
            if (gv > 0.01f) {
                if (gh) rect(gx - 10, gy - 10, 20, 20, 6, HV);
                icon("sliders", gx, gy, 13, Draw.alpha(gh || sel > 0.5f ? TX : MU, gv));
                hits.add(new Object[]{"gear", gx - 10, gy - 10, 20f, 20f, m});
                tooltip(gh, "Настройки функции", gx - 10, gy - 10, 20, 20);
            }
        }
        hits.add(new Object[]{"card", x, y, w, h, m});
        if (hovered && tipText == null) tooltip(true, hasSettings(m) ? "ЛКМ - вкл/выкл  ·  ПКМ - настройки  ·  СКМ - клавиша" : "ЛКМ - вкл/выкл  ·  СКМ - клавиша", x, y + lift, w, h);
        Draw.fade = fade;
    }

    private void toggleSwitch(float x, float y, float on) {
        rect(x, y, 32, 19, 9.5f, mix(OFF, AC, on));
        float kx = x + 2 + 13 * on;
        rect(kx, y + 2, 15, 15, 7.5f, 0xFFFFFFFF);
    }

    // ---------- конфиги ----------
    private float configs(float x, float y0, float availW) {
        float y = y0;
        float barH = 44, btnW = Math.max(108, fW(F_CARD, "Создать") + 32), inW = availW - btnW - 8;
        hits.add(new Object[]{"cfgInput", x, y, inW, barH, null});
        rect(x, y, inW, barH, 10, nameFocus ? OFF : mix(PN, HV, animate("cin", hit(x, y, inW, barH))));
        boolean empty = newName.isEmpty();
        String ph = empty && !nameFocus ? "Название нового конфига" : newName;
        textMid(F_REG, ph, x + 14, y, barH, empty && !nameFocus ? MU : TX);
        if (nameFocus && System.currentTimeMillis() / 500 % 2 == 0) rect(x + 15 + fW(F_REG, newName), y + 13, 1, barH - 26, 0.5f, TX);
        float bx = x + inW + 8;
        boolean bh = hit(bx, y, btnW, barH);
        rect(bx, y, btnW, barH, 10, bh ? Draw.alpha(AC, 0.85f) : AC);
        textMid(F_CARD, "Создать", bx + (btnW - fW(F_CARD, "Создать")) / 2f, y, barH, ON);
        hits.add(new Object[]{"cfgCreate", bx, y, btnW, barH, null});
        tooltip(bh, "Сохранить текущие настройки под этим именем", bx, y, btnW, barH);
        y += barH + 12;
        float gbH = 38, gbW = (availW - 8) / 2f;
        ghost(x, y, gbW, gbH, "Открыть папку", "folder", "cfgFolder", "Папка с файлами конфигов");
        ghost(x + gbW + 8, y, gbW, gbH, "Быстрое сохранение", "save", "cfgQuick", "Сохранить как «Конфиг N»");
        y += gbH + 12;
        rect(x, y - 6, availW, 1, 0, LN);
        String q = search.toLowerCase(Locale.ROOT).trim();
        List<String[]> list = Config.profiles();
        if (list.isEmpty()) {
            text(F_REG, "Своих конфигов пока нет - введите название и нажмите «Создать»", x + 8, y + 6, MU);
            y += 30;
        }
        for (String[] p : list) {
            if (!q.isEmpty() && !p[0].toLowerCase(Locale.ROOT).contains(q)) continue;
            float rowH = 54;
            boolean active = p[0].equals(activeProfile), rh = hit(x, y, availW, rowH);
            rect(x, y, availW, rowH, 12, active ? OFF : mix(PN, HV, animate("cr" + p[0], rh) * 0.6f));
            rect(x + 10, y + 10, 34, 34, 10, OFF);
            icon("folder", x + 27, y + 27, 16, active ? AC : MU);
            float tx = x + 56;
            text(F_REG, p[0], tx, y + 11, TX);
            String meta = p[1].isEmpty() ? "" : "изменён " + p[1];
            text(F_SMALL, meta, tx, y + 13 + fH(F_REG), MU);
            if (active) text(F_SMALL, "  ·  активен", tx + fW(F_SMALL, meta), y + 13 + fH(F_REG), AC);
            String[] tips = {"Загрузить", "Перезаписать текущими настройками", deleteArmed.equals(p[0]) ? "Нажмите ещё раз, чтобы удалить" : "Удалить"};
            String[] icons = {"download", "save", "trash"};
            float abX = x + availW - 3 * 30 - 12, abY = y + 12;
            rect(abX - 8, abY + 4, 1, 22, 0, LN);
            for (int i = 0; i < 3; i++) {
                float ax = abX + i * 30;
                boolean ah = hit(ax, abY, 30, 30);
                boolean armed = i == 2 && deleteArmed.equals(p[0]);
                if (ah || armed) rect(ax, abY, 30, 30, 8, armed ? Draw.alpha(0xFFFF6B6B, 0.25f) : OFF);
                int col = i == 2 ? (ah || armed ? 0xFFFF7B7B : mix(MU, 0xFFFF7B7B, 0.4f)) : ah ? TX : MU;
                icon(icons[i], ax + 15, abY + 15, 17, col);
                hits.add(new Object[]{"cfgAct" + i, ax, abY, 30f, 30f, p[0]});
                tooltip(ah, tips[i], ax, abY, 30, 30);
            }
            hits.add(new Object[]{"cfgRow", x, y, abX - 10 - x, rowH, p[0]});
            if (rh && !hit(abX - 4, y, 100, rowH)) tooltip(true, "Нажмите, чтобы загрузить конфиг", x, y, availW, rowH);
            y += rowH + 10;
        }
        return y - y0;
    }

    private void ghost(float x, float y, float w, float h, String label, String ic, String id, String tip) {
        boolean hv = hit(x, y, w, h);
        rect(x, y, w, h, 10, mix(0x00000000, HV, animate(id, hv)));
        outline(x, y, w, h, 10, LN);
        float tw = fW(F_REG, label), total = 16 + 8 + tw, sx = x + (w - total) / 2f;
        icon(ic, sx + 8, y + h / 2f, 16, TX);
        textMid(F_REG, label, sx + 24, y, h, TX);
        hits.add(new Object[]{id, x, y, w, h, null});
        tooltip(hv, tip, x, y, w, h);
    }

    // ---------- темы ----------
    private List<Integer> themeList() {
        List<Integer> out = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (int i = 0; i < PRESETS.length; i++) {
            boolean dark = lum255(PRESETS[i].w) < 128;
            if (themeFilter == 1 && !dark || themeFilter == 2 && dark) continue;
            if (!q.isEmpty() && !PRESETS[i].name.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(i);
        }
        return out;
    }

    private float themes(float x, float y0, float availW) {
        List<Integer> list = themeList();
        float gap = 10, cw = CARD_W, ch = 130;
        int n = list.size() + 1;
        for (int k = 0; k < n; k++) {
            float cx = x + (k % 4) * (cw + gap), cy = y0 + (k / 4) * (ch + gap);
            boolean hv = hit(cx, cy, cw, ch) && my >= bodyTop();
            float h = animate("th" + k, hv);
            if (k == list.size()) { // свой цвет акцента
                rect(cx, cy, cw, ch, 12, mix(PN, HV, h));
                outline(cx, cy, cw, ch, 12, Draw.alpha(TX, 0.12f + 0.1f * h));
                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * 2 * i / 12;
                    int col = java.awt.Color.HSBtoRGB(i / 12f, 0.65f, 1f) | 0xFF000000;
                    Draw.circle(ctx, X(cx + cw / 2f + (float) Math.cos(a) * 20), Y(cy + 48 + (float) Math.sin(a) * 20), 4.5f * u, col);
                }
                rect(cx + cw / 2f - 9, cy + 39, 18, 18, 9, AC);
                String l = "Свой цвет акцента";
                text(F_REG, l, cx + (cw - fW(F_REG, l)) / 2f, cy + ch - 30, TX);
                hits.add(new Object[]{"accent", cx, cy, cw, ch, null});
                tooltip(hv, "Открыть настройки меню: оттенок и насыщенность", cx, cy, cw, ch);
                continue;
            }
            int idx = list.get(k);
            Preset p = PRESETS[idx];
            boolean cur = idx == preset();
            rect(cx, cy, cw, ch, 12, mix(PN, HV, h));
            if (cur) outline(cx, cy, cw, ch, 12, AC);
            // миниатюра окна
            float px = cx + 10, py = cy + 10, pw = cw - 20, phh = 78;
            rect(px, py, pw, phh, 8, p.w);
            outline(px, py, pw, phh, 8, Draw.alpha(p.t, 0.12f));
            rect(px + 8, py + 9, 40, 5, 2.5f, Draw.alpha(p.t, 0.8f));
            rect(px + pw - 38, py + 7, 30, 9, 4.5f, Draw.alpha(p.t, 0.1f));
            for (int r = 0; r < 2; r++)
                for (int c2 = 0; c2 < 2; c2++) {
                    float bx = px + 8 + c2 * (pw - 16) / 2f, by = py + 24 + r * 25;
                    float bw = (pw - 16) / 2f - 4;
                    rect(bx, by, bw, 21, 5, Draw.alpha(p.t, 0.06f));
                    rect(bx + 5, by + 6, bw * 0.45f, 3.5f, 1.75f, Draw.alpha(p.t, 0.7f));
                    rect(bx + 5, by + 12, bw * 0.3f, 3, 1.5f, Draw.alpha(p.t, 0.3f));
                    boolean onn = (r + c2) % 2 == 0;
                    rect(bx + bw - 16, by + 6, 12, 7, 3.5f, onn ? p.a : Draw.alpha(p.t, 0.15f));
                }
            text(F_REG, p.name, cx + 12, cy + 94, TX);
            String sub = lum255(p.w) < 128 ? "тёмная" : "светлая";
            text(F_SMALL, sub, cx + 12, cy + 96 + fH(F_REG), MU);
            if (cur) {
                rect(cx + cw - 32, cy + 98, 20, 20, 10, AC);
                icon("check", cx + cw - 22, cy + 108, 12, ON);
            } else rect(cx + cw - 26, cy + 104, 8, 8, 4, p.a);
            hits.add(new Object[]{"theme", cx, cy, cw, ch, idx});
            tooltip(hv && !cur, "Применить тему «" + p.name + "»", cx, cy, cw, ch);
        }
        return (float) Math.ceil(n / 4f) * (ch + gap) - gap;
    }

    // ================= нижняя панель вкладок =================
    private static final String[][] RAIL = {
            {"tab0"}, {"tab1"}, {"tab2"}, {"tab3"}, {"|"}, {"tab4"}, {"tab5"}, {"|"},
            {"wardrobe", "Гардероб", "shirt"}, {"hudedit", "Редактор HUD", "pencil"}, {"menu", "Настройки меню", "gear"}, {"|"}, {"dark"}};

    private void rail() {
        float cell = 46, gap = 12, inset = 8;
        float len = 2 * inset + cell; // логотип
        for (String[] r : RAIL) len += r[0].equals("|") ? gap : cell;
        float x = (W - len) / 2f, y = H + RAIL_GAP;
        rect(x, y, len, RAIL_H, 15, SURF);
        outline(x, y, len, RAIL_H, 15, Draw.alpha(TX, 0.07f));
        icon("logo", x + inset + cell / 2f, y + RAIL_H / 2f, 22, AC);
        boolean logoHover = hit(x + inset, y + 6, cell, RAIL_H - 12);
        tooltip(logoHover, "Over Visuals  ·  Right Shift - открыть / закрыть", x + inset, y + 6, cell, RAIL_H - 12);
        float cur = x + inset + cell;
        for (String[] r : RAIL) {
            if (r[0].equals("|")) {
                rect(cur + gap / 2f - 0.5f, y + 16, 1, 20, 0.5f, LN);
                cur += gap;
                continue;
            }
            float bx = cur, by = y + 6, bw = cell, bh = RAIL_H - 12;
            boolean hv = hit(bx, by, bw, bh);
            boolean sel;
            String ic, label;
            if (r[0].startsWith("tab")) {
                int t = r[0].charAt(3) - '0';
                sel = tab == t && (search.isBlank() || !moduleTab());
                ic = TAB_ICONS[t];
                label = TAB_NAMES[t];
            } else if (r[0].equals("dark")) {
                sel = false;
                ic = DARK ? "sun" : "moon";
                label = DARK ? "Светлая тема" : "Тёмная тема";
            } else {
                sel = r[0].equals("menu") && panel == Modules.MENU;
                ic = r[2];
                label = r[1];
            }
            float s = animate("rs" + r[0], sel), h = animate("rh" + r[0], hv);
            if (s > 0.01f || h > 0.01f) rect(bx + 2, by + 2, bw - 4, bh - 4, 9, mix(Draw.alpha(PN, h), OFF, s));
            if (s > 0.01f) rect(bx + bw / 2f - 7 * s, by + bh - 3, 14 * s, 2, 1, AC);
            icon(ic, bx + bw / 2f, by + bh / 2f, 20, mix(mix(MU, TX, h), AC, s));
            hits.add(new Object[]{"rail", bx, by, bw, bh, r[0]});
            tooltip(hv, label, bx, by, bw, bh);
            cur += cell;
        }
    }

    // ================= панель настроек =================
    private float panelX() {
        float right = W + 12;
        if (X(right + PANEL_W) <= MinecraftClient.getInstance().getWindow().getFramebufferWidth() - 4) return right;
        if (X(-12 - PANEL_W) >= 4) return -12 - PANEL_W;
        return W - PANEL_W - 10;
    }

    private float rowH(Setting st) {
        return switch (st.type) {
            case SLIDER, HUE -> 42;
            case MODE -> 34 + (st.modes.length * 30 + 6) * anim.getOrDefault("dd" + System.identityHashCode(st), 0f);
            default -> 34;
        };
    }

    private float panelContent() {
        float h = 0;
        if (panel != null) for (Setting st : panel.settings) if (st.shown()) h += rowH(st);
        return h;
    }

    private void settingsPanel() {
        float e = ease(panelIn);
        float fade = Draw.fade;
        Draw.fade = fade * e;
        String title = panel == Modules.MENU ? "Настройки меню" : panel.name;
        String desc = panel == Modules.MENU ? "Тип, размер и цвет интерфейса" : ModuleInfo.desc(panel);
        for (Setting st : panel.settings) if (st.type == Setting.Type.MODE) animate("dd" + System.identityHashCode(st), ddOpen.contains(st), 16);
        float headH = 50, content = panelContent();
        float ph = Math.min(H, headH + 8 + content + 6), px = panelX() + (1 - e) * 10 * (panelX() > 0 ? -1 : 1), py = 0;
        for (int i = 4; i >= 1; i--) rect(px - i * 3, py - i * 3 + 5, PANEL_W + i * 6, ph + i * 6, 14 + i * 3, Draw.alpha(0xFF000000, DARK ? 0.06f : 0.025f));
        rect(px, py, PANEL_W, ph, 14, SURF);
        outline(px, py, PANEL_W, ph, 14, Draw.alpha(TX, 0.08f));
        hits.add(new Object[]{"panel", px, py, PANEL_W, ph, null});
        text(F_CARD, fit(F_CARD, title, PANEL_W - 50), px + 12, py + 11, TX);
        text(F_SMALL, fit(F_SMALL, desc, PANEL_W - 24), px + 12, py + 13 + fH(F_CARD), MU);
        float bx = px + PANEL_W - 30, by = py + 8;
        boolean bh = hit(bx, by, 22, 22);
        if (bh) rect(bx, by, 22, 22, 7, HV);
        icon("x", bx + 11, by + 11, 14, TX);
        hits.add(new Object[]{"panelClose", bx, by, 22f, 22f, null});
        tooltip(bh, "Закрыть  ·  Esc", bx, by, 22, 22);
        rect(px + 12, py + headH - 4, PANEL_W - 24, 1, 0, LN);
        float top = py + headH, bottom = py + ph - 6, avail = bottom - top;
        panelScroll = Math.max(0, Math.min(Math.max(0, content - avail), panelScroll));
        ctx.enableScissor((int) X(px), (int) Y(top), (int) X(px + PANEL_W), (int) Y(bottom));
        float y = top - panelScroll, x = px + 12, w = PANEL_W - 24;
        for (Setting st : panel.settings) {
            if (!st.shown()) continue;
            float rh = rowH(st);
            if (y + rh > top && y < bottom) row(st, x, y, w, rh, my >= top && my <= bottom);
            y += rh;
        }
        ctx.disableScissor();
        if (content > avail) {
            float th = Math.max(12, avail * avail / content), ty = top + (avail - th) * panelScroll / (content - avail);
            rect(px + PANEL_W - 7, top, 2, avail, 1, LN);
            rect(px + PANEL_W - 7, ty, 2, th, 1, MU);
        }
        Draw.fade = fade;
    }

    private void row(Setting st, float x, float y, float w, float h, boolean canHover) {
        boolean hv = canHover && hit(x - 4, y, w + 8, Math.min(h, 34));
        String key = panel.id + "." + st.id;
        float hh = animate("r" + key, hv);
        if (st.type != Setting.Type.MODE && hh > 0.01f && st.type != Setting.Type.BUTTON) rect(x - 6, y + 2, w + 12, h - 4, 8, Draw.alpha(TX, 0.035f * hh));
        switch (st.type) {
            case TOGGLE -> {
                textMid(F_REG, fit(F_REG, st.name, w - 42), x + 2, y, h, TX);
                toggleSwitch(x + w - 34, y + (h - 19) / 2f, animate("t" + key, st.on(), 12));
                hits.add(new Object[]{"set", x - 4, y, w + 8, h, st});
            }
            case SLIDER -> {
                String v = st.step < 1 ? String.format(Locale.ROOT, "%.1f", st.value) : String.valueOf(st.i());
                float vw = fW(F_REG, v);
                text(F_REG, fit(F_REG, st.name, w - vw - 14), x + 2, y + 5, TX);
                text(F_REG, v, x + w - vw - 2, y + 5, dragging == st ? TX : MU);
                float ty = y + h - 15, t = (float) ((st.value - st.min) / Math.max(1e-6, st.max - st.min));
                slider(x + 2, ty, w - 4, t, dragging == st || hv);
                hits.add(new Object[]{"slider", x - 4, y, w + 8, h, st, x + 2, w - 4});
            }
            case HUE -> {
                int col = panel.color() | 0xFF000000;
                text(F_REG, fit(F_REG, st.name, w - 30), x + 2, y + 5, TX);
                rect(x + w - 16, y + 5, 14, 14, 7, col);
                float by = y + h - 13, bh = 6;
                int n = 24;
                for (int i = 0; i < n; i++) {
                    int c = java.awt.Color.HSBtoRGB(i / (float) n, 0.7f, 1f) | 0xFF000000;
                    rect(x + 2 + (w - 4) * i / n, by, (w - 4) / n + 0.6f, bh, i == 0 || i == n - 1 ? bh / 2f : 0, c);
                }
                float t = (float) (st.value / 360.0), kx = x + 2 + (w - 4) * t;
                rect(kx - 6.5f, by + 3 - 6.5f, 13, 13, 6.5f, 0xFFFFFFFF);
                rect(kx - 4, by + 3 - 4, 8, 8, 4, col);
                hits.add(new Object[]{"hue", x - 4, y, w + 8, h, st, x + 2, w - 4});
            }
            case MODE -> {
                boolean open = ddOpen.contains(st);
                float expand = h - 34;
                if (expand > 0.5f) rect(x - 4, y, w + 8, h, 9, PN);
                else if (hh > 0.01f) rect(x - 4, y + 2, w + 8, 30, 8, Draw.alpha(TX, 0.035f * hh));
                String v = st.modes[Math.max(0, Math.min(st.modes.length - 1, st.i()))];
                float tW = Math.min(fW(F_REG, st.name) + 1, w * 0.5f);
                textMid(F_REG, fit(F_REG, st.name, tW), x + 4, y, 34, TX);
                String vv = fit(F_REG, v, w - tW - 34);
                textMid(F_REG, vv, x + w - 22 - fW(F_REG, vv), y, 34, MU);
                icon(open ? "up" : "down", x + w - 9, y + 17, 12, MU);
                hits.add(new Object[]{"mode", x - 4, y, w + 8, 34f, st});
                if (expand > 0.5f) {
                    float oy2 = y + 34;
                    ctx.enableScissor((int) X(x), (int) Y(oy2), (int) X(x + w), (int) Y(y + h - 2));
                    rect(x + 4, oy2, w - 8, 1, 0, LN);
                    for (int i = 0; i < st.modes.length; i++) {
                        boolean selected = i == st.i();
                        boolean oh = canHover && open && hit(x, oy2, w, 30);
                        if (oh) rect(x + 2, oy2 + 2, w - 4, 26, 7, HV);
                        textMid(F_REG, fit(F_REG, st.modes[i], w - 40), x + 12, oy2, 30, selected ? AC : oh ? TX : MU);
                        if (selected) icon("check", x + w - 14, oy2 + 15, 12, AC);
                        if (open) hits.add(new Object[]{"option", x, oy2, w, 30f, st, i});
                        oy2 += 30;
                    }
                    ctx.disableScissor();
                }
            }
            case BUTTON -> {
                rect(x, y + 3, w, h - 6, 8, hv ? HV : OFF);
                textMid(F_REG, fit(F_REG, st.name, w - 16), x + (w - Math.min(w - 16, fW(F_REG, st.name))) / 2f, y, h, hv ? AC : TX);
                hits.add(new Object[]{"set", x, y, w, h, st});
            }
            case BIND -> {
                String k = binding == st ? "Нажмите клавишу..." : st.keyName();
                if (k.isEmpty()) k = "Нет";
                float kw = fW(F_SMALL, k) + 14;
                textMid(F_REG, fit(F_REG, st.name, w - kw - 10), x + 2, y, h, TX);
                rect(x + w - kw, y + (h - 20) / 2f, kw, 20, 6, binding == st ? Draw.alpha(AC, 0.35f) : OFF);
                textMid(F_SMALL, k, x + w - kw + 7, y + (h - 20) / 2f, 20, binding == st ? TX : MU);
                hits.add(new Object[]{"set", x - 4, y, w + 8, h, st});
                tooltip(hv && binding != st, "Нажмите и затем клавишу  ·  Esc - сбросить", x, y, w, h);
            }
            case TEXT -> {
                String v = st.text + (typing == st && System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "");
                float fw2 = Math.max(60, Math.min(w * 0.55f, fW(F_SMALL, v) + 16));
                textMid(F_REG, fit(F_REG, st.name, w - fw2 - 10), x + 2, y, h, TX);
                while (v.length() > 1 && fW(F_SMALL, v) > fw2 - 14) v = v.substring(1);
                rect(x + w - fw2, y + (h - 22) / 2f, fw2, 22, 6, typing == st ? Draw.alpha(AC, 0.25f) : OFF);
                textMid(F_SMALL, v, x + w - fw2 + 7, y + (h - 22) / 2f, 22, TX);
                hits.add(new Object[]{"set", x - 4, y, w + 8, h, st});
                tooltip(hv && typing != st, "Нажмите, чтобы ввести текст", x, y, w, h);
            }
        }
    }

    private void slider(float x, float y, float w, float t, boolean active) {
        float inset = 6.5f, usable = w - 2 * inset, c = x + inset + usable * Math.max(0, Math.min(1, t));
        rect(x + inset, y + 5, usable, 3, 1.5f, OFF);
        rect(x + inset, y + 5, c - x - inset, 3, 1.5f, AC);
        float k = active ? 7.5f : 6.5f;
        if (active) rect(c - k - 3, y + 6.5f - k - 3, (k + 3) * 2, (k + 3) * 2, k + 3, Draw.alpha(AC, 0.2f));
        rect(c - k, y + 6.5f - k, k * 2, k * 2, k, 0xFFFFFFFF);
    }

    private void drag() {
        Setting st = dragging;
        float t = Math.max(0, Math.min(1, (mx - dragX - (st.type == Setting.Type.HUE ? 0 : 6.5f)) / Math.max(1, dragW - (st.type == Setting.Type.HUE ? 0 : 13))));
        if (st.type == Setting.Type.HUE) {
            st.value = Math.round(t * 360);
            st.rgb = -1;
        } else st.set(st.min + (st.max - st.min) * t);
    }

    // ================= слои поверх =================
    private void listenOverlay() {
        float t = animate("listen", bindModule != null, 12);
        if (t <= 0.01f) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        Draw.round(ctx, 0, 0, fw, fh, 0, Draw.alpha(0xFF000000, 0.68f * t));
        String p = "Нажмите любую клавишу";
        String name = bindModule != null ? bindModule.name : "";
        Fonts.Atlas big = font(F_H1), sm = font(F_REG);
        Draw.text(ctx, big, p, (fw - big.width(p)) / 2f, fh / 2f - big.lineHeight, Draw.alpha(0xFFFFFFFF, t));
        String sub = name + "  ·  Esc - убрать клавишу  ·  кнопки мыши тоже можно";
        Draw.text(ctx, sm, sub, (fw - sm.width(sub)) / 2f, fh / 2f + 6 * u, Draw.alpha(0xFFB8B8C0, t));
    }

    private void drawToast() {
        if (toast.isEmpty()) return;
        long el = System.currentTimeMillis() - toastAt;
        if (el > 1700) {
            toast = "";
            return;
        }
        float appear = Math.min(1, el / 200f), fade = el > 1400 ? 1 - (el - 1400) / 300f : 1, a = ease(appear) * fade;
        float tw = fW(F_REG, toast) + 40, tx = (W - tw) / 2f, ty = H - 50 + (1 - ease(appear)) * 14;
        float f = Draw.fade;
        Draw.fade = f * a;
        rect(tx, ty, tw, 32, 10, TIP);
        outline(tx, ty, tw, 32, 10, Draw.alpha(TX, 0.1f));
        rect(tx + 14, ty + 13, 6, 6, 3, AC);
        textMid(F_REG, toast, tx + 26, ty, 32, TX);
        Draw.fade = f;
    }

    private void drawTooltip() {
        if (!java.util.Objects.equals(tipText, prevTip)) {
            prevTip = tipText;
            tipSince = System.currentTimeMillis();
        }
        if (tipText == null || tipRect == null || dragging != null) return;
        long hover = System.currentTimeMillis() - tipSince;
        long delay = tipText.startsWith("ЛКМ") ? 900 : 300;
        if (hover < delay) return;
        float a = Math.min(1, (hover - delay) / 150f);
        float tw = fW(F_SMALL, tipText) + 20, th = 24;
        float tx = tipRect[0] + tipRect[2] / 2f - tw / 2f;
        tx = Math.max(-ox / u + 6, Math.min(screenW() - ox / u - tw - 6, tx));
        float ty = tipRect[1] + tipRect[3] + 7;
        float sh = MinecraftClient.getInstance().getWindow().getFramebufferHeight();
        if (Y(ty + th) > sh - 6) ty = tipRect[1] - th - 7;
        float f = Draw.fade;
        Draw.fade = f * a;
        ty += (1 - a) * 4;
        rect(tx, ty, tw, th, 8, TIP);
        outline(tx, ty, tw, th, 8, Draw.alpha(TX, 0.1f));
        textMid(F_SMALL, tipText, tx + 10, ty, th, TX);
        Draw.fade = f;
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
        if (bindModule != null) {
            if (button > 2 || button == 2) bindModule.key = -100 - button;
            if (button < 2) {
                bindModule = null;
                return true;
            }
            showToast(bindModule.name + ": клавиша " + keyName(bindModule.key));
            bindModule = null;
            Config.save();
            return true;
        }
        if (binding != null) {
            binding.value = Setting.mouse(button);
            binding = null;
            Config.save();
            return true;
        }
        typing = null;
        boolean wasSearch = searchFocus;
        searchFocus = false;
        nameFocus = false;
        Object[] h = hitAt();
        // клик мимо панели закрывает выпадающие списки
        if (h == null || !"option".equals(h[0]) && !"mode".equals(h[0])) ddOpen.clear();
        if (h == null) {
            if (panel != null && !hit(0, 0, W, H)) {
                panel = null;
                OverUi.sound(0.9f, 0.3f);
            }
            return true;
        }
        String kind = (String) h[0];
        boolean inBody = my >= bodyTop() - 2 && my <= H - 18;
        switch (kind) {
            case "search" -> {
                searchFocus = true;
                if (button == 1) search = "";
            }
            case "searchClear" -> {
                search = "";
                searchFocus = wasSearch;
            }
            case "chip" -> {
                themeFilter = (int) h[5];
                OverUi.sound(1.6f, 0.25f);
            }
            case "card" -> {
                if (!inBody) return true;
                Module m = (Module) h[5];
                if (button == 2) {
                    bindModule = m;
                    OverUi.sound(1.5f, 0.3f);
                } else if (button == 1) openPanel(panel == m ? null : m);
                else if (button == 0) {
                    m.enabled = !m.enabled;
                    OverUi.sound(m.enabled ? 1.8f : 1.35f, 0.35f);
                    showToast(m.name + (m.enabled ? " включена" : " выключена"));
                    Config.save();
                }
            }
            case "gear" -> { if (inBody) openPanel(panel == h[5] ? null : (Module) h[5]); }
            case "rail" -> railClick((String) h[5]);
            case "panel" -> { }
            case "panelClose" -> {
                panel = null;
                OverUi.sound(0.9f, 0.3f);
            }
            case "set" -> {
                Setting st = (Setting) h[5];
                switch (st.type) {
                    case TOGGLE -> {
                        st.value = st.on() ? 0 : 1;
                        OverUi.sound(st.on() ? 1.8f : 1.35f, 0.3f);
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
                    int n = st.modes.length;
                    st.value = (st.i() + 1) % n;
                    Config.save();
                } else if (!ddOpen.remove(st)) {
                    ddOpen.clear();
                    ddOpen.add(st);
                }
                OverUi.sound(1.6f, 0.25f);
            }
            case "option" -> {
                Setting st = (Setting) h[5];
                st.value = (int) h[6];
                ddOpen.remove(st);
                OverUi.sound(1.7f, 0.3f);
                Config.save();
            }
            case "theme" -> {
                Modules.MENU.get("otheme").value = (int) h[5];
                OverUi.sound(1.6f, 0.3f);
                showToast("Тема «" + PRESETS[(int) h[5]].name + "»");
                Config.save();
            }
            case "accent" -> openPanel(Modules.MENU);
            case "cfgInput" -> nameFocus = true;
            case "cfgCreate" -> createProfile(newName.isBlank() ? null : newName);
            case "cfgQuick" -> createProfile(null);
            case "cfgFolder" -> net.minecraft.util.Util.getOperatingSystem().open(Config.folder().toFile());
            case "cfgRow", "cfgAct0" -> {
                if (!inBody) return true;
                String n = (String) h[5];
                if (Config.loadProfile(n)) {
                    activeProfile = n;
                    showToast("Конфиг «" + n + "» загружен");
                    OverUi.sound(1.5f, 0.35f);
                }
            }
            case "cfgAct1" -> {
                if (!inBody) return true;
                String n = (String) h[5];
                if (Config.saveProfile(n)) {
                    activeProfile = n;
                    showToast("Конфиг «" + n + "» перезаписан");
                    OverUi.sound(1.5f, 0.35f);
                }
            }
            case "cfgAct2" -> {
                if (!inBody) return true;
                String n = (String) h[5];
                if (!deleteArmed.equals(n)) {
                    deleteArmed = n;
                    showToast("Нажмите ещё раз, чтобы удалить «" + n + "»");
                } else {
                    Config.deleteProfile(n);
                    deleteArmed = "";
                    if (activeProfile.equals(n)) activeProfile = "";
                    showToast("Конфиг «" + n + "» удалён");
                    OverUi.sound(0.8f, 0.35f);
                }
                return true;
            }
            default -> { }
        }
        if (!kind.equals("cfgAct2")) deleteArmed = "";
        return true;
    }

    private void createProfile(String name) {
        if (name == null) {
            int n = 1;
            List<String[]> list = Config.profiles();
            while (true) {
                String nm = "Конфиг " + n;
                if (list.stream().noneMatch(p -> p[0].equalsIgnoreCase(nm))) break;
                n++;
            }
            name = "Конфиг " + n;
        }
        if (Config.saveProfile(name)) {
            activeProfile = Config.clean(name);
            showToast("Конфиг «" + activeProfile + "» сохранён");
            OverUi.sound(1.5f, 0.35f);
            newName = "";
        }
    }

    private void railClick(String id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (id.startsWith("tab")) {
            int t = id.charAt(3) - '0';
            SCROLL.put(tab, scrollTo);
            if (tab != t || !search.isBlank()) {
                tab = t;
                search = "";
                appearStart = System.currentTimeMillis();
                scroll = scrollTo = SCROLL.getOrDefault(tab, 0f);
                OverUi.sound(1.6f, 0.25f);
            }
            return;
        }
        switch (id) {
            case "wardrobe" -> {
                Config.save();
                mc.setScreen(new CosmeticsScreen());
            }
            case "hudedit" -> {
                Config.save();
                mc.setScreen(new HudEditor());
            }
            case "menu" -> openPanel(panel == Modules.MENU ? null : Modules.MENU);
            case "dark" -> {
                int target = DARK ? 1 : 0;
                Modules.MENU.get("otheme").value = target;
                OverUi.sound(1.6f, 0.3f);
                showToast("Тема «" + PRESETS[target].name + "»");
                Config.save();
            }
            default -> { }
        }
    }

    private void openPanel(Module m) {
        if (m != panel) {
            panelScroll = 0;
            panelIn = 0;
            ddOpen.clear();
        }
        panel = m;
        typing = null;
        binding = null;
        OverUi.sound(m == null ? 0.9f : 1.25f, 0.3f);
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
        if (panel != null) {
            float px = panelX();
            if (hit(px, 0, PANEL_W, H)) {
                panelScroll -= (float) v * 34;
                return true;
            }
        }
        scrollTo += (float) v * 48;
        return true;
    }

    // ================= клавиатура =================
    private boolean onChar(char c) {
        if (c < 32) return false;
        if (typing != null) {
            if (typing.text.length() < 48) typing.text += c;
            return true;
        }
        if (nameFocus) {
            if (newName.length() < 32) newName += c;
            return true;
        }
        if (bindModule != null || binding != null) return true;
        if (searchFocus || !search.isEmpty() || Character.isLetterOrDigit(c)) {
            if (search.length() < 32) search += c;
            searchFocus = true;
            scroll = scrollTo = 0;
            appearStart = System.currentTimeMillis() - 2000;
            return true;
        }
        return false;
    }

    private Boolean onKey(int keyCode) {
        if (bindModule != null) {
            bindModule.key = keyCode == 256 || keyCode == 259 || keyCode == 261 ? -1 : keyCode;
            showToast(bindModule.name + (bindModule.key == -1 ? ": клавиша убрана" : ": клавиша " + keyName(bindModule.key)));
            bindModule = null;
            OverUi.sound(1.5f, 0.3f);
            Config.save();
            return true;
        }
        if (binding != null) {
            binding.value = keyCode == 256 || keyCode == 259 || keyCode == 261 ? -1 : keyCode;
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
        if (nameFocus) {
            if (keyCode == 259 && !newName.isEmpty()) newName = newName.substring(0, newName.length() - 1);
            if (keyCode == 257 || keyCode == 335) createProfile(newName.isBlank() ? null : newName);
            if (keyCode == 256) nameFocus = false;
            return true;
        }
        boolean ctrl = dev.overvisuals.Compat.keyDown(341) || dev.overvisuals.Compat.keyDown(345);
        if (ctrl && keyCode == 70) {
            searchFocus = true;
            return true;
        }
        if (keyCode == 259 && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        if (keyCode == 256) {
            if (!ddOpen.isEmpty()) {
                ddOpen.clear();
                return true;
            }
            if (searchFocus || !search.isEmpty()) {
                search = "";
                searchFocus = false;
                return true;
            }
            if (panel != null) {
                openPanel(null);
                return true;
            }
            close();
            return true;
        }
        if (keyCode == 344) {
            close();
            return true;
        }
        // Tab - следующая вкладка
        if (keyCode == 258 && !searchFocus) {
            railClick("tab" + (tab + 1) % TAB_NAMES.length);
            return true;
        }
        return null;
    }

    @Override
    public void close() {
        if (closing) return;
        Config.save();
        SCROLL.put(tab, scrollTo);
        typing = null;
        binding = null;
        bindModule = null;
        dragging = null;
        closing = true;
        OverUi.sound(0.95f, 0.3f);
    }

    /** Для автоматических скриншотов. */
    public void debug(int t, String open) {
        tab = t;
        search = "";
        scroll = scrollTo = 0;
        appearStart = 0;
        pop = 1;
        if (open != null) for (Module m : Modules.ALL) if (m.id.equals(open)) {
            panel = m;
            panelIn = 1;
        }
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
