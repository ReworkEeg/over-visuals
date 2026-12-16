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
 * Меню «Пульс»: тёмное окно с текстовыми вкладками через «/», поиском и цветом справа,
 * функции карточками в две колонки с переключателями. Под окном - док со значками разделов.
 * Настройки функции открываются отдельной панелью сбоку от окна (ПКМ или шестерёнка).
 */
public class PulseGui extends Screen {
    // размеры в «единицах» (u ~ 2 пикселя на 1080p)
    private static final float W = 411, H = 243.5f, PAD = 19, CARD_H = 26, GAP = 6.5f, LIST_TOP = 48, PANEL_W = 150;
    private static final int[] TABS = {0, 4, 1, 2};
    private static final String[] TAB_NAMES = {"Визуалы", "Игрок", "HUD", "Утилиты"};
    private static final String[][] DOCK = {
            {"modules", "Функции", "grid"}, {"configs", "Конфиги", "folder"}, {"wardrobe", "Гардероб", "shirt"},
            {"hud", "Редактор HUD", "hud"}, {"menu", "Настройки меню", "gear"}};

    private static final int TEXT_OFF = 0xFF5A5A78, TEXT_HOVER = 0xFF8C8CAA, TEXT_ON = 0xFFDFDFF3, SEP = 0xFF313145;
    private static final int BG_TOP = 0xFF111117, BG_BOT = 0xFF0D0D11, CARD_TOP = 0xFF151517, CARD_BOT = 0xFF1A1A23, INK = 0xFF0D0D11;

    private static int tabIdx = 0, page = 0;
    private static String search = "";
    private static final Map<Integer, Float> SCROLL = new HashMap<>();

    private final Map<String, Float> anim = new HashMap<>();
    private float u, x0, y0, mx, my, dt, shown, scroll, scrollTo, panelScroll, panelIn;
    private long last = System.nanoTime();
    private boolean closing, searchFocus;
    private Module panel;            // открытая панель настроек
    private Module bindModule;       // назначение клавиши функции (СКМ)
    private Setting binding;         // назначение клавиши в настройке
    private Setting typing;          // ввод текста в настройке
    private Setting dragging;        // перетаскиваемый слайдер
    private float dragX, dragW;
    private boolean draggingHue;

    public PulseGui() {
        super(Text.literal("Over Visuals"));
        scroll = scrollTo = SCROLL.getOrDefault(key(), 0f);
    }

    // ================= основа =================
    private int key() { return page * 10 + tabIdx; }

    private static float ease(float t) { return 1 - (float) Math.pow(1 - Math.max(0, Math.min(1, t)), 3); }

    private float animate(String k, boolean on, float speed) {
        float v = anim.getOrDefault(k, on ? 1f : 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * speed);
        anim.put(k, v);
        return v;
    }

    private float animate(String k, boolean on) { return animate(k, on, 14); }

    private boolean inside(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    private static int mix(int a, int b, float t) { return Draw.lerpColor(a, b, Math.max(0, Math.min(1, t))); }

    /** Цвет акцента: цвет меню, а если он серый - фиолетовый. */
    private static int acc() {
        return Modules.MENU.f("sat") > 8 ? Theme.accent() | 0xFF000000 : 0xFF7353FF;
    }

    private static int acc2() { return mix(acc(), 0xFF000000, 0.4f); }

    private Fonts.Atlas font(float px) { return Fonts.get(Math.max(6, Math.round(px * u))); }

    private void layout() {
        MinecraftClient mc = MinecraftClient.getInstance();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        u = Math.max(0.8f, fh / 540f) * Modules.MENU.f("menuScale") / 100f;
        // окно, док и панель настроек должны помещаться
        float need = (W + (panel != null ? (PANEL_W + 12) * 2 : 0) + 20) * u;
        if (need > fw) u *= fw / need;
        if ((H + 70) * u > fh) u *= fh / ((H + 70) * u);
        x0 = (fw - W * u) / 2f;
        y0 = (fh - H * u) / 2f - 14 * u;
    }

    private void mouse(double mouseX, double mouseY) {
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
    }

    private boolean searching() { return page == 0 && !search.isBlank(); }

    private List<Module> modules() {
        List<Module> list = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (Module m : Modules.ALL) {
            if (m == Modules.MENU || m.hidden) continue;
            if (!q.isEmpty()) {
                if (!m.name.toLowerCase(Locale.ROOT).contains(q) && !ModuleInfo.desc(m).toLowerCase(Locale.ROOT).contains(q)) continue;
            } else if (m.tab() != TABS[tabIdx]) continue;
            list.add(m);
        }
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    private static boolean hasSettings(Module m) { return m.settings.stream().anyMatch(Setting::shown); }

    private float listX() { return x0 + PAD * u; }

    private float listY() { return y0 + LIST_TOP * u; }

    private float listH() { return (H - LIST_TOP - 8) * u; }

    private float colW() { return (W - PAD * 2 - GAP) / 2f * u; }

    private int rows() {
        if (page == 1) return Config.profiles().size() + 1;
        return modules().size();
    }

    private float maxScroll() {
        int n = rows();
        float content = page == 1 ? n * (CARD_H + GAP) : (float) Math.ceil(n / 2f) * (CARD_H + GAP);
        return Math.max(0, content * u - listH() + 4 * u);
    }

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
        if (net.minecraft.client.MinecraftClient.getInstance().world == null) MainMenu.sky(context, width, height);
        int a = (int) (0x90 * ease(shown));
        context.fill(0, 0, width, height, a << 24);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (Modules.MENU.i("type") != 2 && !closing) {
            Config.save();
            MinecraftClient.getInstance().setScreen(ClickGui.menu());
            return;
        }
        renderBackground(ctx, mouseX, mouseY, delta);
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        mouse(mouseX, mouseY);
        shown = Math.max(0, Math.min(1, shown + (closing ? -dt / 0.15f : dt / 0.22f)));
        if (closing && shown <= 0) {
            Draw.fade = 1;
            super.close();
            return;
        }
        float e = ease(shown);
        scrollTo = Math.max(0, Math.min(maxScroll(), scrollTo));
        scroll += (scrollTo - scroll) * Math.min(1, dt * 16);
        panelIn = Math.max(0, Math.min(1, panelIn + (panel != null ? dt * 6 : -dt * 8)));
        if (dragging != null) drag();

        Draw.begin(ctx);
        Draw.fade = e;
        float lift = (1 - e) * 16 * u;
        y0 += lift;
        window(ctx);
        dock(ctx);
        if (panel != null || panelIn > 0.01f) settingsPanel(ctx);
        Draw.fade = 1;
        Draw.end(ctx);
    }

    private void window(DrawContext ctx) {
        float w = W * u, h = H * u, r = 9.5f * u;
        // тень
        for (int i = 6; i >= 1; i--) {
            float ex = i * 3 * u;
            Draw.round(ctx, x0 - ex, y0 - ex + 4 * u, w + ex * 2, h + ex * 2, r + ex, Draw.alpha(0xFF000000, 0.06f));
        }
        Draw.round(ctx, x0 - 0.5f * u, y0 - 0.5f * u, w + u, h + u, r + 0.5f * u, 0x14FFFFFF);
        Draw.gradient(ctx, x0, y0, w, h, r, BG_TOP, BG_BOT);
        // мягкое цветное свечение в правом верхнем углу
        ctx.enableScissor((int) x0, (int) y0, (int) (x0 + w), (int) (y0 + h));
        for (int i = 0; i < 6; i++) {
            float rr = (90 - i * 13) * u;
            Draw.circle(ctx, x0 + w - 30 * u, y0 - 10 * u, rr, Draw.alpha(acc(), 0.035f));
        }
        ctx.disableScissor();
        // логотип над окном
        Fonts.Atlas lf = font(10);
        String title = "Over Visuals";
        float tw = lf.width(title) + 16 * u, tx = x0 + (w - tw) / 2f, ty = y0 - 12 * u - lf.lineHeight;
        Hud.logo(ctx, tx + 5 * u, ty + lf.lineHeight / 2f, 4.5f * u, u * 0.5f, acc());
        Draw.text(ctx, lf, title, tx + 16 * u, ty, TEXT_ON);

        header(ctx);
        ctx.enableScissor((int) x0, (int) listY() - 2, (int) (x0 + w), (int) (y0 + h - 4 * u));
        if (page == 1) configs(ctx);
        else cards(ctx);
        ctx.disableScissor();
        // затухание снизу, чтобы список не обрывался
        Draw.gradient(ctx, x0 + u, y0 + h - 26 * u, w - 2 * u, 25 * u, r, 0x000D0D11, BG_BOT);
        // полоса прокрутки
        float ms = maxScroll();
        if (ms > 1) {
            float th = listH() * listH() / (listH() + ms), ty2 = listY() + (listH() - th) * (scroll / ms);
            Draw.round(ctx, x0 + w - 8 * u, ty2, 2 * u, th, u, Draw.alpha(0xFFFFFFFF, 0.08f + 0.1f * animate("sb", inside(x0 + w - 14 * u, listY(), 14 * u, listH()))));
        }
    }

    private void header(DrawContext ctx) {
        Fonts.Atlas f = font(7.5f);
        float x = x0 + PAD * u, y = y0 + PAD * u - 1 * u;
        if (page == 1) {
            Draw.text(ctx, f, "Конфиги", x, y, TEXT_ON);
        } else if (searching()) {
            Draw.text(ctx, f, "Поиск", x, y, TEXT_ON);
            Draw.text(ctx, f, "  /  " + modules().size(), x + f.width("Поиск"), y, SEP);
        } else {
            float slash = f.width("/");
            for (int i = 0; i < TAB_NAMES.length; i++) {
                float tw = f.width(TAB_NAMES[i]);
                boolean act = i == tabIdx;
                float hv = animate("tab" + i, !act && inside(x - 2 * u, y - 3 * u, tw + 4 * u, f.lineHeight + 6 * u));
                float on = animate("tabOn" + i, act);
                Draw.text(ctx, f, TAB_NAMES[i], x, y, mix(mix(SEP, TEXT_HOVER, hv), 0xFFFFFFFF, on));
                if (on > 0.01f) Draw.round(ctx, x, y + f.lineHeight + 3 * u, tw * on, 1.2f * u, 0.6f * u, Draw.alpha(acc(), on));
                x += tw;
                if (i < TAB_NAMES.length - 1) {
                    x += 6 * u;
                    Draw.text(ctx, f, "/", x, y, SEP);
                    x += slash + 6 * u;
                }
            }
        }
        // поиск и кнопка цвета справа
        float cb = 15 * u, sx = x0 + (W - PAD) * u - cb - 4 * u - 117.5f * u, sy = y0 + (PAD - 3) * u, sw = 117.5f * u;
        float sf = animate("sf", searchFocus, 18), sh = animate("sh", inside(sx, sy, sw, cb));
        Draw.round(ctx, sx - 0.5f * u, sy - 0.5f * u, sw + u, cb + u, 5 * u, mix(0xFF1C1C26, acc(), sf * 0.6f));
        Draw.gradient(ctx, sx, sy, sw, cb, 4.5f * u, mix(0xFF16161E, 0xFF1C1C26, sh), 0xFF101016);
        ClickGui.icon(ctx, "search", sx + 8 * u, sy + cb / 2f, 0.3f * u, mix(TEXT_OFF, TEXT_ON, sf), 0xFF13131A);
        Fonts.Atlas sm = font(6.5f);
        String st = search.isEmpty() && !searchFocus ? (page == 1 ? "Поиск конфигов" : "Поиск функций") : search;
        boolean caret = searchFocus && (System.currentTimeMillis() / 500) % 2 == 0;
        Draw.text(ctx, sm, st + (caret ? "|" : ""), sx + 15 * u, sy + (cb - sm.lineHeight) / 2f, search.isEmpty() && !searchFocus ? TEXT_OFF : TEXT_ON);
        float cx = x0 + (W - PAD) * u - cb;
        float ch = animate("cb", inside(cx, sy, cb, cb));
        Draw.circle(ctx, cx + cb / 2f, sy + cb / 2f, cb / 2f, mix(0xFF1C1C26, 0xFF2A2A38, ch));
        Draw.circle(ctx, cx + cb / 2f, sy + cb / 2f, cb / 2f - 3 * u, acc());
        // линия под заголовком
        Draw.round(ctx, x0 + PAD * u, y0 + 35.5f * u, (W - PAD * 2) * u, Math.max(1, 0.5f * u), 0, 0x19FFFFFF);
    }

    private void cards(DrawContext ctx) {
        List<Module> list = modules();
        Fonts.Atlas f = font(7), sm = font(5.5f);
        float cw = colW(), ch = CARD_H * u;
        if (list.isEmpty()) {
            String t = "Ничего не найдено";
            Draw.text(ctx, f, t, x0 + (W * u - f.width(t)) / 2f, listY() + 40 * u, TEXT_OFF);
        }
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            float cx = listX() + (i % 2) * (cw + GAP * u), cy = listY() + (i / 2) * (ch + GAP * u) - scroll;
            if (cy + ch < listY() - 4 * u || cy > y0 + H * u) continue;
            boolean in = my >= listY() && my <= y0 + H * u - 4 * u && inside(cx, cy, cw, ch);
            float hv = animate("h" + m.id, in);
            float on = animate("o" + m.id, m.enabled, 12);
            float sel = animate("p" + m.id, panel == m);
            int b = (int) (hv * 10);
            Draw.gradient(ctx, cx - 0.5f * u, cy - 0.5f * u, cw + u, ch + u, 9.5f * u,
                    mix(lighten(CARD_TOP, b), acc(), sel * 0.7f), mix(lighten(CARD_BOT, b), acc2(), sel * 0.7f));
            Draw.round(ctx, cx, cy, cw, ch, 9.5f * u, lighten(0xFF111117, (int) (hv * 5)));
            // название
            float tx = cx + 11 * u;
            int tc = mix(mix(TEXT_OFF, TEXT_HOVER, hv * (1 - on)), TEXT_ON, on);
            Draw.text(ctx, f, m.name, tx, cy + (ch - f.lineHeight) / 2f, tc);
            // клавиша
            String kl = bindModule == m ? "..." : keyName(m.key);
            float right = cx + cw - 11 * u - 18 * u;
            if (!kl.isEmpty()) {
                float kw = sm.width(kl) + 8 * u, kx = right - (hasSettings(m) ? 20 : 6) * u - kw;
                if (kx > tx + f.width(m.name) + 4 * u) {
                    Draw.round(ctx, kx, cy + (ch - 11 * u) / 2f, kw, 11 * u, 4 * u, bindModule == m ? Draw.alpha(acc(), 0.35f) : 0xFF1C1C26);
                    Draw.text(ctx, sm, kl, kx + 4 * u, cy + (ch - sm.lineHeight) / 2f, bindModule == m ? TEXT_ON : TEXT_HOVER);
                }
            }
            // шестерёнка при наведении
            if (hasSettings(m)) {
                float gx = right - 4 * u - 6 * u, gy = cy + ch / 2f;
                float gv = Math.max(hv, sel);
                if (gv > 0.01f) {
                    boolean gh = inside(gx - 7 * u, gy - 7 * u, 14 * u, 14 * u);
                    Draw.fade *= gv;
                    ClickGui.icon(ctx, "gear", gx, gy, 0.3f * u, mix(SEP, TEXT_HOVER, gh ? 1 : sel), 0xFF111117, sel * 0.8f);
                    Draw.fade /= Math.max(0.001f, gv);
                }
            }
            toggle(ctx, cx + cw - 11 * u - 18 * u, cy + ch / 2f - 5 * u, on);
        }
    }

    private static int lighten(int c, int add) {
        if (add <= 0) return c;
        int r = Math.min(255, ((c >> 16) & 255) + add), g = Math.min(255, ((c >> 8) & 255) + add), b = Math.min(255, (c & 255) + add);
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    /** Переключатель 18x10 единиц. */
    private void toggle(DrawContext ctx, float x, float y, float on) {
        if (on > 0.01f) Draw.circle(ctx, x + 9 * u, y + 5 * u, 11 * u, Draw.alpha(acc(), 0.12f * on));
        Draw.gradient(ctx, x - 0.5f * u, y - 0.5f * u, 19 * u, 11 * u, 5.5f * u, mix(0xFF151517, acc(), on), mix(0xFF1A1A23, acc2(), on));
        Draw.gradient(ctx, x, y, 18 * u, 10 * u, 5 * u, mix(0xFF0D0D11, acc(), on), mix(0xFF07070A, acc2(), on));
        float k = 9 * u, kx = x + 0.5f * u + (18 * u - k - u) * on;
        Draw.circle(ctx, kx + k / 2f, y + 0.5f * u + k / 2f, k / 2f, mix(SEP, TEXT_ON, on));
    }

    private void configs(DrawContext ctx) {
        List<String[]> list = Config.profiles();
        String q = search.toLowerCase(Locale.ROOT).trim();
        Fonts.Atlas f = font(7), sm = font(5.5f);
        float w = (W - PAD * 2) * u, ch = CARD_H * u;
        float y = listY() - scroll;
        // «сохранить текущие»
        boolean in = inside(listX(), y, w, ch) && my >= listY();
        float hv = animate("cfgNew", in);
        Draw.gradient(ctx, listX() - 0.5f * u, y - 0.5f * u, w + u, ch + u, 9.5f * u, mix(CARD_TOP, acc(), 0.3f + hv * 0.3f), mix(CARD_BOT, acc2(), 0.3f + hv * 0.3f));
        Draw.round(ctx, listX(), y, w, ch, 9.5f * u, lighten(0xFF111117, (int) (hv * 6)));
        Draw.text(ctx, f, "+  Сохранить текущие настройки", listX() + 11 * u, y + (ch - f.lineHeight) / 2f, mix(TEXT_HOVER, TEXT_ON, hv));
        y += ch + GAP * u;
        for (String[] p : list) {
            if (!q.isEmpty() && !p[0].toLowerCase(Locale.ROOT).contains(q)) continue;
            boolean h = inside(listX(), y, w, ch) && my >= listY();
            float hh = animate("cfg" + p[0], h);
            Draw.gradient(ctx, listX() - 0.5f * u, y - 0.5f * u, w + u, ch + u, 9.5f * u, lighten(CARD_TOP, (int) (hh * 10)), lighten(CARD_BOT, (int) (hh * 10)));
            Draw.round(ctx, listX(), y, w, ch, 9.5f * u, lighten(0xFF111117, (int) (hh * 5)));
            ClickGui.icon(ctx, "folder", listX() + 14 * u, y + ch / 2f, 0.3f * u, mix(TEXT_OFF, acc(), hh), 0xFF111117);
            Draw.text(ctx, f, p[0], listX() + 26 * u, y + (ch - f.lineHeight) / 2f, mix(TEXT_HOVER, TEXT_ON, hh));
            String hint = h ? "ЛКМ - загрузить   ПКМ - удалить" : p[1];
            Draw.text(ctx, sm, hint, listX() + w - 11 * u - sm.width(hint), y + (ch - sm.lineHeight) / 2f, TEXT_OFF);
            y += ch + GAP * u;
        }
    }

    // ================= док под окном =================
    private float dockX() { return x0 + (W * u - dockW()) / 2f; }

    private float dockY() { return y0 + (H + 12) * u; }

    private float dockW() { return (12 + DOCK.length * 28 - 6) * u; }

    private void dock(DrawContext ctx) {
        float x = dockX(), y = dockY(), w = dockW(), h = 34 * u;
        Draw.gradient(ctx, x - 0.5f * u, y - 0.5f * u, w + u, h + u, 9.5f * u, 0xFF151517, 0xFF1A1A23);
        Draw.gradient(ctx, x, y, w, h, 9.5f * u, 0xFF0D0D11, BG_TOP);
        String tip = null;
        float tipX = 0;
        for (int i = 0; i < DOCK.length; i++) {
            float bx = x + (6 + i * 28) * u, by = y + 6 * u, bs = 22 * u;
            boolean act = i == 0 && page == 0 || i == 1 && page == 1 || i == 4 && panel == Modules.MENU;
            boolean hv = inside(bx, by, bs, bs);
            float a = animate("dock" + i, act), hh = animate("dockh" + i, hv);
            if (a > 0.01f) Draw.circle(ctx, bx + bs / 2f, by + bs / 2f + 1.5f * u, 12 * u, Draw.alpha(acc(), 0.18f * a));
            Draw.gradient(ctx, bx - 0.5f * u, by - 0.5f * u, bs + u, bs + u, 6 * u, mix(0xFF151517, acc(), a), mix(0xFF1A1A23, acc2(), a));
            Draw.gradient(ctx, bx, by, bs, bs, 6 * u, mix(lighten(0xFF0D0D11, (int) (hh * 8)), acc(), a * 0.85f), mix(lighten(0xFF111117, (int) (hh * 8)), acc2(), a * 0.85f));
            int ink = mix(mix(SEP, TEXT_HOVER, hh), 0xFFFFFFFF, a);
            ClickGui.icon(ctx, DOCK[i][2], bx + bs / 2f, by + bs / 2f, 0.42f * u, ink, mix(lighten(0xFF0D0D11, (int) (hh * 8)), acc(), a * 0.85f));
            if (hv) {
                tip = DOCK[i][1];
                tipX = bx + bs / 2f;
            }
        }
        if (tip != null) {
            Fonts.Atlas f = font(6.5f);
            float tw = f.width(tip) + 12 * u, th = 15 * u, tx = tipX - tw / 2f, ty = y + h + 6 * u;
            Draw.round(ctx, tx, ty, tw, th, 5 * u, 0xF0151519);
            Draw.text(ctx, f, tip, tx + 6 * u, ty + (th - f.lineHeight) / 2f, TEXT_ON);
        }
    }

    // ================= панель настроек =================
    private float panelX() {
        MinecraftClient mc = MinecraftClient.getInstance();
        float right = x0 + (W + 12) * u;
        if (right + PANEL_W * u > mc.getWindow().getFramebufferWidth() - 4) return x0 - (PANEL_W + 12) * u;
        return right;
    }

    private float panelY() { return y0; }

    private float panelH() { return H * u; }

    private static float rowH(Setting st) {
        return switch (st.type) {
            case SLIDER, HUE -> 28;
            case MODE -> 25;
            default -> 20;
        };
    }

    private float panelContent() {
        float h = 0;
        if (panel != null) for (Setting st : panel.settings) if (st.shown()) h += rowH(st);
        return h * u;
    }

    private void settingsPanel(DrawContext ctx) {
        if (panel == null) return;
        float e = ease(panelIn);
        float fade = Draw.fade;
        Draw.fade = fade * e;
        float px = panelX() + (1 - e) * 10 * u * (panelX() > x0 ? -1 : 1), py = panelY(), pw = PANEL_W * u, ph = panelH();
        Draw.round(ctx, px - 0.5f * u, py - 0.5f * u, pw + u, ph + u, 10 * u, 0x14FFFFFF);
        Draw.gradient(ctx, px, py, pw, ph, 9.5f * u, BG_TOP, BG_BOT);
        // заголовок
        Fonts.Atlas f = font(7.5f), sm = font(5.5f);
        Draw.text(ctx, f, panel == Modules.MENU ? "Настройки меню" : panel.name, px + 8 * u, py + 8 * u, TEXT_ON);
        String d = panel == Modules.MENU ? "Вид и размер интерфейса" : ModuleInfo.desc(panel);
        if (sm.width(d) > pw - 30 * u) {
            while (d.length() > 1 && sm.width(d + "...") > pw - 30 * u) d = d.substring(0, d.length() - 1);
            d = d.stripTrailing() + "...";
        }
        Draw.text(ctx, sm, d, px + 8 * u, py + 8 * u + f.lineHeight + 2 * u, TEXT_OFF);
        float xh = animate("px", inside(px + pw - 18 * u, py + 6 * u, 12 * u, 12 * u));
        float xc = px + pw - 12 * u, yc = py + 12 * u;
        int xcol = mix(TEXT_OFF, TEXT_ON, xh);
        Draw.line(ctx, xc - 3 * u, yc - 3 * u, xc + 3 * u, yc + 3 * u, 1.2f * u, xcol);
        Draw.line(ctx, xc + 3 * u, yc - 3 * u, xc - 3 * u, yc + 3 * u, 1.2f * u, xcol);
        Draw.round(ctx, px + 8 * u, py + 30 * u, pw - 16 * u, Math.max(1, 0.5f * u), 0, 0x19FFFFFF);
        // строки
        float top = py + 33 * u, bottom = py + ph - 4 * u;
        panelScroll = Math.max(0, Math.min(Math.max(0, panelContent() - (bottom - top)), panelScroll));
        ctx.enableScissor((int) px, (int) top, (int) (px + pw), (int) bottom);
        float y = top - panelScroll;
        for (Setting st : panel.settings) {
            if (!st.shown()) continue;
            float rh = rowH(st) * u;
            if (y + rh > top && y < bottom) row(ctx, st, px + 8 * u, y, pw - 16 * u, rh);
            y += rh;
        }
        ctx.disableScissor();
        Draw.fade = fade;
    }

    private void row(DrawContext ctx, Setting st, float x, float y, float w, float h) {
        Fonts.Atlas f = font(6.5f), sm = font(5.5f);
        boolean hv = inside(x, y, w, h);
        float hh = animate("r" + panel.id + st.id, hv);
        int name = mix(TEXT_HOVER, TEXT_ON, hh);
        float room = switch (st.type) { case TOGGLE -> w - 24 * u; case MODE, BIND, TEXT -> w * 0.42f; default -> w - 24 * u; };
        String label = st.name;
        if (f.width(label) > room) {
            while (label.length() > 1 && f.width(label + "...") > room) label = label.substring(0, label.length() - 1);
            label = label.stripTrailing() + "...";
        }
        switch (st.type) {
            case TOGGLE -> {
                Draw.text(ctx, f, label, x, y + (h - f.lineHeight) / 2f, name);
                toggle(ctx, x + w - 18 * u, y + h / 2f - 5 * u, animate("t" + panel.id + st.id, st.on(), 12));
            }
            case SLIDER -> {
                String v = st.step < 1 ? String.format(Locale.ROOT, "%.1f", st.value) : String.valueOf(st.i());
                Draw.text(ctx, f, label, x, y + 5 * u, name);
                Draw.text(ctx, sm, v, x + w - sm.width(v), y + 6 * u, TEXT_HOVER);
                float by = y + 19 * u, t = (float) ((st.value - st.min) / Math.max(1e-6, st.max - st.min));
                Draw.round(ctx, x, by, w, 3 * u, 1.5f * u, 0xFF23233A);
                Draw.round(ctx, x, by, Math.max(3 * u, w * t), 3 * u, 1.5f * u, acc());
                float kh = animate("k" + st.id, dragging == st || hv);
                Draw.circle(ctx, x + w * t, by + 1.5f * u, (3 + kh) * u, 0xFFFFFFFF);
            }
            case HUE -> {
                int col = panel.color();
                Draw.text(ctx, f, label, x, y + 5 * u, name);
                Draw.circle(ctx, x + w - 4 * u, y + 5 * u + f.lineHeight / 2f, 4 * u, col | 0xFF000000);
                float by = y + 18 * u, bh = 4 * u;
                int n = 24;
                for (int i = 0; i < n; i++) {
                    int c = java.awt.Color.HSBtoRGB(i / (float) n, 0.75f, 1f);
                    float sx = x + w * i / n;
                    Draw.round(ctx, sx, by, w / n + 0.6f, bh, i == 0 || i == n - 1 ? bh / 2f : 0, c | 0xFF000000);
                }
                float t = (float) (st.value / 360.0);
                Draw.circle(ctx, x + w * t, by + bh / 2f, 3.5f * u, 0xFFFFFFFF);
                Draw.circle(ctx, x + w * t, by + bh / 2f, 2.2f * u, col | 0xFF000000);
            }
            case MODE -> {
                Draw.text(ctx, f, label, x, y + (h - f.lineHeight) / 2f, name);
                String v = st.modes[Math.max(0, Math.min(st.modes.length - 1, st.i()))];
                float maxW = w * 0.55f;
                while (v.length() > 1 && sm.width(v) > maxW) v = v.substring(0, v.length() - 1);
                float cw = sm.width(v) + 22 * u, cx = x + w - cw, cy = y + (h - 15 * u) / 2f;
                Draw.round(ctx, cx, cy, cw, 15 * u, 5 * u, mix(0xFF1A1A26, 0xFF23233A, hh));
                Draw.text(ctx, sm, v, cx + 7 * u, cy + (15 * u - sm.lineHeight) / 2f, TEXT_ON);
                float ax = cx + cw - 9 * u, ay = cy + 7.5f * u;
                Draw.line(ctx, ax - 2 * u, ay - 1.2f * u, ax, ay + 1.2f * u, 1f * u, acc());
                Draw.line(ctx, ax, ay + 1.2f * u, ax + 2 * u, ay - 1.2f * u, 1f * u, acc());
            }
            case BUTTON -> {
                float by = y + 2.5f * u, bh = h - 5 * u;
                Draw.round(ctx, x, by, w, bh, 5 * u, mix(0xFF1A1A26, Draw.alpha(acc(), 0.5f), hh));
                Draw.text(ctx, f, st.name, x + (w - f.width(st.name)) / 2f, by + (bh - f.lineHeight) / 2f, TEXT_ON);
            }
            case BIND -> {
                Draw.text(ctx, f, label, x, y + (h - f.lineHeight) / 2f, name);
                String k = binding == st ? "..." : st.keyName();
                float kw = sm.width(k) + 10 * u, kx = x + w - kw, ky = y + (h - 13 * u) / 2f;
                Draw.round(ctx, kx, ky, kw, 13 * u, 4 * u, binding == st ? Draw.alpha(acc(), 0.4f) : 0xFF1A1A26);
                Draw.text(ctx, sm, k, kx + 5 * u, ky + (13 * u - sm.lineHeight) / 2f, TEXT_ON);
            }
            case TEXT -> {
                Draw.text(ctx, f, label, x, y + (h - f.lineHeight) / 2f, name);
                String v = st.text + (typing == st && (System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "");
                while (v.length() > 1 && sm.width(v) > w * 0.5f) v = v.substring(1);
                float kw = Math.max(30 * u, sm.width(v) + 10 * u), kx = x + w - kw, ky = y + (h - 13 * u) / 2f;
                Draw.round(ctx, kx, ky, kw, 13 * u, 4 * u, typing == st ? Draw.alpha(acc(), 0.3f) : 0xFF1A1A26);
                Draw.text(ctx, sm, v, kx + 5 * u, ky + (13 * u - sm.lineHeight) / 2f, TEXT_ON);
            }
        }
    }

    private void drag() {
        Setting st = dragging;
        float t = Math.max(0, Math.min(1, (mx - dragX) / dragW));
        if (draggingHue) {
            st.value = Math.round(t * 360);
            st.rgb = -1;
        } else st.set(st.min + (st.max - st.min) * t);
    }

    // ================= мышь =================
    private boolean onClick(double mouseX, double mouseY, int button) {
        if (closing) return true;
        mouse(mouseX, mouseY);
        if (bindModule != null) {
            if (button > 2) bindModule.key = -100 - button;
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
        // поиск
        float cb = 15 * u, sx = x0 + (W - PAD) * u - cb - 4 * u - 117.5f * u, sy = y0 + (PAD - 3) * u;
        searchFocus = inside(sx, sy, 117.5f * u, cb);
        if (searchFocus) {
            if (button == 1) search = "";
            return true;
        }
        // кнопка цвета: следующий оттенок акцента
        if (inside(x0 + (W - PAD) * u - cb, sy, cb, cb)) {
            Setting hue = Modules.MENU.get("hue"), sat = Modules.MENU.get("sat");
            if (sat.value < 8) {
                sat.set(70);
                hue.value = 255;
            } else hue.value = (hue.value + (button == 1 ? -30 : 30) + 360) % 360;
            hue.rgb = -1;
            Config.save();
            return true;
        }
        // панель настроек
        if (panel != null && clickPanel(button)) return true;
        // док
        for (int i = 0; i < DOCK.length; i++) {
            float bx = dockX() + (6 + i * 28) * u, by = dockY() + 6 * u;
            if (!inside(bx, by, 22 * u, 22 * u)) continue;
            switch (DOCK[i][0]) {
                case "modules" -> setPage(0);
                case "configs" -> setPage(1);
                case "wardrobe" -> {
                    Config.save();
                    MinecraftClient.getInstance().setScreen(new CosmeticsScreen());
                }
                case "hud" -> {
                    Config.save();
                    MinecraftClient.getInstance().setScreen(new HudEditor());
                }
                default -> openPanel(panel == Modules.MENU ? null : Modules.MENU);
            }
            return true;
        }
        // вкладки
        if (page == 0 && !searching()) {
            Fonts.Atlas f = font(7.5f);
            float x = x0 + PAD * u, y = y0 + PAD * u - 1 * u, slash = f.width("/");
            for (int i = 0; i < TAB_NAMES.length; i++) {
                float tw = f.width(TAB_NAMES[i]);
                if (inside(x - 3 * u, y - 4 * u, tw + 6 * u, f.lineHeight + 8 * u)) {
                    setTab(i);
                    return true;
                }
                x += tw + 12 * u + slash;
            }
        }
        // список
        if (my >= listY() && my <= y0 + H * u - 4 * u && mx >= x0 && mx <= x0 + W * u) {
            if (page == 1) return clickConfigs(button);
            List<Module> list = modules();
            float cw = colW(), ch = CARD_H * u;
            for (int i = 0; i < list.size(); i++) {
                Module m = list.get(i);
                float cx = listX() + (i % 2) * (cw + GAP * u), cy = listY() + (i / 2) * (ch + GAP * u) - scroll;
                if (!inside(cx, cy, cw, ch)) continue;
                float gx = cx + cw - 11 * u - 18 * u - 10 * u;
                boolean gear = hasSettings(m) && inside(gx - 8 * u, cy, 16 * u, ch);
                if (button == 2) bindModule = m;
                else if (button == 1 || button == 0 && gear) {
                    if (hasSettings(m)) openPanel(panel == m ? null : m);
                } else if (button == 0) m.enabled = !m.enabled;
                Config.save();
                return true;
            }
        }
        return true;
    }

    private void openPanel(Module m) {
        if (m != panel) {
            panelScroll = 0;
            panelIn = 0;
        }
        panel = m;
        typing = null;
        binding = null;
    }

    private void setTab(int i) {
        SCROLL.put(key(), scrollTo);
        tabIdx = i;
        scroll = scrollTo = SCROLL.getOrDefault(key(), 0f);
    }

    private void setPage(int p) {
        SCROLL.put(key(), scrollTo);
        page = p;
        search = "";
        scroll = scrollTo = SCROLL.getOrDefault(key(), 0f);
    }

    private boolean clickConfigs(int button) {
        float w = (W - PAD * 2) * u, ch = CARD_H * u, y = listY() - scroll;
        if (inside(listX(), y, w, ch)) {
            if (button == 0) {
                int n = 1;
                List<String[]> list = Config.profiles();
                while (true) {
                    String name = "Конфиг " + n;
                    if (list.stream().noneMatch(p -> p[0].equalsIgnoreCase(name))) break;
                    n++;
                }
                Config.saveProfile("Конфиг " + n);
            }
            return true;
        }
        y += ch + GAP * u;
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (String[] p : Config.profiles()) {
            if (!q.isEmpty() && !p[0].toLowerCase(Locale.ROOT).contains(q)) continue;
            if (inside(listX(), y, w, ch)) {
                if (button == 0) Config.loadProfile(p[0]);
                else if (button == 1) Config.deleteProfile(p[0]);
                return true;
            }
            y += ch + GAP * u;
        }
        return true;
    }

    private boolean clickPanel(int button) {
        float px = panelX(), py = panelY(), pw = PANEL_W * u, ph = panelH();
        if (!inside(px, py, pw, ph)) return false;
        if (inside(px + pw - 18 * u, py + 6 * u, 12 * u, 12 * u)) {
            panel = null;
            return true;
        }
        float top = py + 33 * u, y = top - panelScroll, x = px + 8 * u, w = pw - 16 * u;
        if (my < top) return true;
        for (Setting st : panel.settings) {
            if (!st.shown()) continue;
            float rh = rowH(st) * u;
            if (inside(x - 4 * u, y, w + 8 * u, rh)) {
                switch (st.type) {
                    case TOGGLE -> st.value = st.on() ? 0 : 1;
                    case SLIDER, HUE -> {
                        if (button == 0) {
                            dragging = st;
                            draggingHue = st.type == Setting.Type.HUE;
                            dragX = x;
                            dragW = w;
                            drag();
                        }
                    }
                    case MODE -> {
                        int n = st.modes.length;
                        st.value = ((st.i() + (button == 1 ? -1 : 1)) % n + n) % n;
                    }
                    case BUTTON -> { if (button == 0 && st.action != null) st.action.run(); }
                    case BIND -> binding = st;
                    case TEXT -> typing = st;
                }
                Config.save();
                return true;
            }
            y += rh;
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
        if (panel != null && inside(panelX(), panelY(), PANEL_W * u, panelH())) {
            panelScroll -= (float) v * 30 * u;
            return true;
        }
        scrollTo = Math.max(0, Math.min(maxScroll(), scrollTo - (float) v * 40 * u));
        return true;
    }

    // ================= клавиатура =================
    private boolean onChar(char c) {
        if (c < 32) return false;
        if (typing != null) {
            if (typing.text.length() < 48) typing.text += c;
            return true;
        }
        if (searchFocus || !search.isEmpty() || Character.isLetterOrDigit(c)) {
            if (search.length() < 32) search += c;
            searchFocus = true;
            scroll = scrollTo = 0;
            return true;
        }
        return false;
    }

    private Boolean onKey(int keyCode) {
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
        if (typing != null) {
            if (keyCode == 259 && !typing.text.isEmpty()) typing.text = typing.text.substring(0, typing.text.length() - 1);
            if (keyCode == 257 || keyCode == 256) {
                typing = null;
                Config.save();
            }
            return true;
        }
        if (keyCode == 259 && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            return true;
        }
        if (keyCode == 256) {
            if (searchFocus || !search.isEmpty()) {
                search = "";
                searchFocus = false;
                return true;
            }
            if (panel != null) {
                panel = null;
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
        SCROLL.put(key(), scrollTo);
        typing = null;
        binding = null;
        bindModule = null;
        dragging = null;
        closing = true;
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
