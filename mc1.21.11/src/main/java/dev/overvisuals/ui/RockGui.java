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
 * Вид меню «Rockstar»: в ряд стоят тёмные панели-столбцы по разделам, в каждой - список функций.
 * ЛКМ включает функцию, ПКМ сдвигает панель на её настройки (назад - стрелка в шапке), СКМ - клавиша.
 * Над панелями плавно меняется описание функции под курсором, под панелями - поиск (Ctrl+F или просто начать печатать).
 * Пока меню открыто, можно ходить (WASD и прыжок работают).
 */
public class RockGui extends Screen {
    private static final float PW = 140, PH = 290, GAP = 10, HEAD = 24, ROW = 23;
    private static final String[] NAMES = {"Визуалы", "Игрок", "HUD", "Утилиты", "Меню"};
    private static final int[] TABS = {0, 4, 1, 2, -1};
    private static final String[] ICONS = {"eye", "person", "hud", "grid", "gear"};
    private static final String[] TYPES = {"Deck", "Обычное", "Пульс", "Rockstar", "Over"};

    private static final int BG = 0xF2101014, TXT = 0xFFF2F2F5, DIMT = 0xFF8A8A94;

    private static String search = "";

    private final Map<String, Float> anim = new HashMap<>();
    private final float[] scroll = new float[5], scrollTo = new float[5], setScroll = new float[5];
    private final Module[] open = new Module[5], lastOpen = new Module[5];
    private final Map<Setting, Boolean> modeOpen = new HashMap<>();
    private float u, mx, my, dt, shown, sw, sh;
    private long last = System.nanoTime(), openedAt = System.currentTimeMillis();
    private boolean closing, searchFocus;
    private Module bindModule;
    private Setting binding, typing, dragging;
    private float dragX, dragW;
    private String desc = "", shownDesc = "";
    private float descK;
    private DrawContext ctx;
    private final List<Object[]> hits = new ArrayList<>();

    public RockGui() {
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

    private static int mix(int a, int b, float t) { return Draw.lerpColor(a, b, Math.max(0, Math.min(1, t))); }

    private static int acc() { return Modules.MENU.f("sat") > 8 ? Theme.accent() | 0xFF000000 : 0xFFFFFFFF; }

    private boolean hit(float x, float y, float w, float h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }

    private Fonts.Atlas font(float s) { return Fonts.get(Math.max(6, Math.round(s * u))); }

    private float fW(float s, String t) { return font(s).width(t) / u; }

    private float fH(float s) { return font(s).lineHeight / u; }

    private void rect(float x, float y, float w, float h, float r, int c) {
        if ((c >>> 24) == 0 || w <= 0 || h <= 0) return;
        Draw.round(ctx, x * u, y * u, w * u, h * u, Math.min(r, Math.min(w, h) / 2f) * u, c);
    }

    private void text(float s, String t, float x, float y, int c) { Draw.text(ctx, font(s), t, x * u, y * u, c); }

    private void textMid(float s, String t, float x, float y, float h, int c) { text(s, t, x, y + (h - fH(s)) / 2f, c); }

    private String fit(float s, String t, float w) {
        if (fW(s, t) <= w) return t;
        while (t.length() > 1 && fW(s, t + "...") > w) t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    private void scissor(float x, float y, float w, float h) { ctx.enableScissor((int) (x * u), (int) (y * u), (int) ((x + w) * u), (int) ((y + h) * u)); }

    private void layout() {
        MinecraftClient mc = MinecraftClient.getInstance();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        u = Math.max(0.8f, fh / 540f) * Modules.MENU.f("menuScale") / 100f;
        float need = 5 * PW + 4 * GAP + 20;
        if (need * u > fw) u = fw / need;
        if ((PH + 180) * u > fh) u = fh / (PH + 180);
        sw = fw / u;
        sh = fh / u;
    }

    private void mouse(double mouseX, double mouseY) {
        layout();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs / u);
        my = (float) (mouseY * gs / u);
    }

    private float panelsX() { return (sw - (PW * 5 + GAP * 4)) / 2f; }

    private float panelsY() { return (sh - PH) / 2f - 22; }

    private List<Module> modules(int p) {
        List<Module> list = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (Module m : Modules.ALL) {
            if (m == Modules.MENU || m.hidden || m.tab() != TABS[p]) continue;
            if (!q.isEmpty() && !m.name.toLowerCase(Locale.ROOT).replace(" ", "").contains(q.replace(" ", ""))) continue;
            list.add(m);
        }
        list.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    private Module firstMatch() {
        if (search.isBlank()) return null;
        String q = search.toLowerCase(Locale.ROOT).replace(" ", "");
        for (int p = 0; p < 4; p++)
            for (Module m : modules(p)) if (m.name.toLowerCase(Locale.ROOT).replace(" ", "").startsWith(q)) return m;
        for (int p = 0; p < 4; p++) {
            List<Module> l = modules(p);
            if (!l.isEmpty()) return l.get(0);
        }
        return null;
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
        if (net.minecraft.client.MinecraftClient.getInstance().world == null) MainMenu.sky(context, width, height);
        int a = (int) (0x50 * ease(shown));
        context.fill(0, 0, width, height, a << 24);
    }

    @Override
    public void tick() {
        super.tick();
        // ходить с открытым меню
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || searchFocus || typing != null) return;
        for (var key : new net.minecraft.client.option.KeyBinding[]{mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey, mc.options.jumpKey}) {
            var bound = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(key);
            if (bound.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM)
                key.setPressed(dev.overvisuals.Compat.keyDown(bound.getCode()));
        }
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        if (Modules.MENU.i("type") != 3 && !closing) {
            Config.save();
            MinecraftClient.getInstance().setScreen(ClickGui.menu());
            return;
        }
        renderBackground(c, mouseX, mouseY, delta);
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        shown = Math.max(0, Math.min(1, shown + (closing ? -dt / 0.25f : dt / 0.45f)));
        if (closing && shown <= 0) {
            Draw.fade = 1;
            super.close();
            return;
        }
        mouse(mouseX, mouseY);
        ctx = c;
        hits.clear();
        desc = "";
        if (dragging != null) drag();
        Draw.begin(c);
        float base = Draw.fade;
        float px0 = panelsX(), py = panelsY();
        for (int p = 0; p < 5; p++) {
            float k = ease((shown * 1.25f) - p * 0.06f);
            if (k <= 0.001f) continue;
            float x = px0 + p * (PW + GAP);
            // при открытии и закрытии панели съезжаются к центру
            float cx = sw / 2f - PW / 2f;
            x = cx + (x - cx) * (closing ? ease(shown) : (0.75f + 0.25f * k));
            Draw.fade = k;
            panel(p, x, py + (1 - k) * 12);
        }
        Draw.fade = ease(shown);
        descLine(py);
        dock(py + PH + 12);
        searchArea(py + PH + 52);
        bindOverlay();
        Draw.fade = base;
        Draw.end(c);
    }

    private void panel(int p, float x, float y) {
        // тень и фон
        for (int i = 4; i >= 1; i--) rect(x - i * 2, y - i * 2 + 3, PW + i * 4, PH + i * 4, 10 + i * 2, Draw.alpha(0xFF000000, 0.06f));
        rect(x, y, PW, PH, 10, BG);
        rect(x + 0.5f, y + 0.5f, PW - 1, 1, 0.5f, 0x0CFFFFFF);
        // шапка: название раздела и значок
        textMid(10, NAMES[p], x + 11, y, HEAD, TXT);
        OverUi.icon(ctx, ICONS[p], (x + PW - 14.5f) * u, (y + HEAD / 2f) * u, 4.8f * u, Draw.alpha(TXT, 0.85f), 0xFF101014);
        float lk = ease(shown * 1.5f);
        float lw = (PW - 20) * lk;
        rect(x + 10 + (PW - 20 - lw) / 2f, y + HEAD + 1.5f, lw, 1, 0.5f, Draw.alpha(TXT, 0.16f));
        hits.add(new Object[]{"panel", x, y, PW, PH, p});
        if (open[p] != null) lastOpen[p] = open[p];
        float swap = animate("swap" + p, open[p] != null, 9);
        // список функций уезжает влево, настройки приезжают справа
        if (swap < 0.999f) {
            float ox = x - PW * swap;
            float fade = Draw.fade;
            Draw.fade = fade * (1 - swap);
            if (p == 4) configs(ox, y, x);
            else moduleList(p, ox, y, x);
            Draw.fade = fade;
        }
        if (swap > 0.001f && lastOpen[p] != null) {
            float ox = x + PW * (1 - swap);
            float fade = Draw.fade;
            Draw.fade = fade * swap;
            settingsList(p, lastOpen[p], ox, y, x);
            Draw.fade = fade;
        }
    }

    private void moduleList(int p, float x, float y, float clipX) {
        List<Module> list = modules(p);
        float top = y + HEAD + 4, h = PH - HEAD - 4.5f;
        float max = Math.max(0, list.size() * ROW - h + 4);
        scrollTo[p] = Math.max(0, Math.min(max, scrollTo[p]));
        scroll[p] += (scrollTo[p] - scroll[p]) * Math.min(1, dt * 14);
        scissor(clipX, top, PW, h);
        float ry = top - scroll[p];
        if (list.isEmpty()) textMid(8, search.isBlank() ? "Пусто" : "Нет совпадений", x + 11, ry, ROW, DIMT);
        for (Module m : list) {
            if (ry + ROW >= top && ry <= top + h) {
                boolean hv = hit(x, ry, PW, ROW) && hit(clipX, top, PW, h) && open[p] == null;
                float hh = animate("h" + m.id, hv), on = animate("o" + m.id, m.enabled, 10);
                if (hh > 0.01f) rect(x + 3, ry + 1.5f, PW - 6, ROW - 3, 6, Draw.alpha(0xFFFFFFFF, 0.06f * hh));
                boolean bindMode = bindModule == m;
                String name = bindMode ? (m.key == -1 ? "Нажмите клавишу..." : "Клавиша: " + keyName(m.key)) : m.name;
                float shake = animate("shake" + m.id, false, 8);
                float sx = (float) Math.sin(shake * 40) * 3 * shake;
                int col = bindMode ? acc() : Draw.alpha(mix(DIMT, TXT, on), 0.82f + 0.18f * on + 0.08f * hh);
                textMid(9, fit(9, name, PW - 40), x + 11 + 2 * on + sx, ry, ROW, col);
                // включённая функция - точка справа
                if (on > 0.01f) {
                    float dx = x + PW - 13 - on * 1.5f, dy = ry + ROW / 2f;
                    Draw.circle(ctx, dx * u, dy * u, (2.2f + 1.2f * on) * u, Draw.alpha(acc(), 0.18f * on));
                    Draw.circle(ctx, dx * u, dy * u, 1.8f * on * u, Draw.alpha(acc(), on));
                }
                if (m.key != -1 && !bindMode && hh > 0.01f) {
                    String k = keyName(m.key);
                    float kw = fW(6.5f, k) + 6;
                    float kx = x + PW - 22 - kw;
                    rect(kx, ry + (ROW - 10) / 2f, kw, 10, 3, Draw.alpha(0xFF2A2A32, hh));
                    textMid(6.5f, k, kx + 3, ry + (ROW - 10) / 2f, 10, Draw.alpha(DIMT, hh));
                }
                if (hv) desc = ModuleInfo.desc(m);
                hits.add(new Object[]{"module", x, ry, PW, ROW, m, p});
            }
            ry += ROW;
        }
        ctx.disableScissor();
    }

    // ---------- настройки внутри панели ----------
    private float rowH(Setting st) {
        return switch (st.type) {
            case SLIDER, HUE -> 29;
            case MODE -> 19 + (12 + st.modes.length * 12) * anim.getOrDefault("mo" + System.identityHashCode(st), 0f);
            default -> 19;
        };
    }

    private void settingsList(int p, Module m, float x, float y, float clipX) {
        float top = y + HEAD + 4;
        // строка «назад»
        scissor(clipX, y, PW, PH);
        boolean bh = hit(x, top, PW, HEAD) && open[p] != null;
        float bk = animate("back" + p, bh);
        if (bk > 0.01f) rect(x + 3, top + 2, PW - 6, HEAD - 4, 6, Draw.alpha(0xFFFFFFFF, 0.06f * bk));
        float ax = x + 10, ay = top + HEAD / 2f - 1;
        Draw.line(ctx, (ax + 2.5f) * u, (ay - 3) * u, (ax - 0.5f) * u, ay * u, 1.1f * u, TXT);
        Draw.line(ctx, (ax - 0.5f) * u, ay * u, (ax + 2.5f) * u, (ay + 3) * u, 1.1f * u, TXT);
        textMid(8, fit(8, m.name, PW - 30), x + 18, top - 1, HEAD, TXT);
        hits.add(new Object[]{"back", x, top, PW, HEAD, p});
        ctx.disableScissor();
        for (Setting st : m.settings) if (st.type == Setting.Type.MODE) animate("mo" + System.identityHashCode(st), Boolean.TRUE.equals(modeOpen.get(st)), 12);
        float listTop = top + HEAD, h = y + PH - 4 - listTop;
        float content = 0;
        for (Setting st : m.settings) if (st.shown()) content += rowH(st);
        setScroll[p] = Math.max(0, Math.min(Math.max(0, content - h), setScroll[p]));
        scissor(clipX, listTop, PW, h);
        float ry = listTop - setScroll[p];
        for (Setting st : m.settings) {
            if (!st.shown()) continue;
            float rh = rowH(st);
            if (ry + rh > listTop && ry < listTop + h) setting(m, st, x, ry, rh, open[p] != null && hit(clipX, listTop, PW, h));
            ry += rh;
            rect(x + 8, ry - 0.5f, PW - 16, 0.5f, 0, 0x0DFFFFFF);
        }
        ctx.disableScissor();
    }

    private void setting(Module m, Setting st, float x, float y, float h, boolean canHover) {
        float lp = 11, w = PW - 2 * lp;
        boolean hv = canHover && hit(x, y, PW, Math.min(h, st.type == Setting.Type.MODE ? 19 : h));
        float hh = animate("s" + m.id + st.id, hv);
        int name = Draw.alpha(TXT, 0.75f + 0.25f * hh);
        switch (st.type) {
            case TOGGLE -> {
                textMid(8, fit(8, st.name, w - 20), x + lp, y, 19, name);
                float on = animate("t" + m.id + st.id, st.on(), 12);
                float tx = x + PW - 13 - 9, ty = y + 5.5f;
                rect(tx, ty, 13, 8, 4, mix(0xFF34343C, acc(), on));
                rect(tx + 1 + 5 * on, ty + 1, 6, 6, 3, 0xFFFFFFFF);
                hits.add(new Object[]{"set", x, y, PW, h, st});
            }
            case SLIDER -> {
                String v = st.step < 1 ? String.format(Locale.ROOT, "%.1f", st.value) : String.valueOf(st.i());
                text(8, fit(8, st.name, w - fW(7, v) - 6), x + lp, y + 11 - fH(8), name);
                text(7, v, x + lp + w - fW(7, v), y + 11 - fH(7), name);
                float t = (float) ((st.value - st.min) / Math.max(1e-6, st.max - st.min));
                float ty = y + h - 12;
                rect(x + lp, ty, w, 2, 1, 0xB3303038);
                rect(x + lp, ty, w * t, 2, 1, acc());
                float mv = animate("drag" + m.id + st.id, dragging == st, 16);
                float kr = 3 + 1.5f * mv;
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 1) * u, (kr + 1.5f) * u, 0x30000000);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 1) * u, kr * u, 0xFFFFFFFF);
                hits.add(new Object[]{"slider", x, y, PW, h, st, x + lp, w});
            }
            case HUE -> {
                int col = m.color() | 0xFF000000;
                text(8, fit(8, st.name, w - 12), x + lp, y + 11 - fH(8), name);
                Draw.circle(ctx, (x + lp + w - 3) * u, (y + 11 - fH(8) / 2f) * u, 3 * u, col);
                float ty = y + h - 13;
                int n = 20;
                for (int i = 0; i < n; i++) rect(x + lp + w * i / n, ty, w / n + 0.4f, 3, i == 0 || i == n - 1 ? 1.5f : 0, java.awt.Color.HSBtoRGB(i / (float) n, 0.7f, 1f) | 0xFF000000);
                float t = (float) (st.value / 360.0);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 1.5f) * u, 3.5f * u, 0xFFFFFFFF);
                Draw.circle(ctx, (x + lp + w * t) * u, (ty + 1.5f) * u, 2.2f * u, col);
                hits.add(new Object[]{"hue", x, y, PW, h, st, x + lp, w});
            }
            case MODE -> {
                String v = st.modes[Math.max(0, Math.min(st.modes.length - 1, st.i()))];
                textMid(8, fit(8, st.name, w * 0.5f), x + lp, y - 1, 19, name);
                String vv = fit(7, v, w * 0.48f);
                textMid(7, vv, x + lp + w - fW(7, vv), y - 1, 19, DIMT);
                hits.add(new Object[]{"mode", x, y, PW, 19f, st});
                float ex = h - 19;
                if (ex > 0.5f) {
                    rect(x + lp - 1, y + 17, w + 2, Math.min(ex - 2, 8 + st.modes.length * 12), 6, 0x4D000000);
                    scissor(x, y + 17, PW, ex - 1);
                    float oy = y + 21;
                    for (int i = 0; i < st.modes.length; i++) {
                        boolean sel = i == st.i(), oh = canHover && hit(x + lp, oy, w, 12);
                        float ohh = animate("mopt" + System.identityHashCode(st) + i, oh);
                        if (sel) Draw.circle(ctx, (x + lp + 4) * u, (oy + 6) * u, 1.5f * u, acc());
                        textMid(7, fit(7, st.modes[i], w - 14), x + lp + 9, oy, 12, sel ? TXT : Draw.alpha(TXT, 0.55f + 0.3f * ohh));
                        if (Boolean.TRUE.equals(modeOpen.get(st))) hits.add(new Object[]{"option", x + lp, oy, w, 12f, st, i});
                        oy += 12;
                    }
                    ctx.disableScissor();
                }
            }
            case BUTTON -> {
                rect(x + lp - 2, y + 2, w + 4, 15, 4, mix(0xFF22222A, Draw.alpha(acc(), 0.45f), hh));
                textMid(8, fit(8, st.name, w), x + lp + (w - Math.min(w, fW(8, st.name))) / 2f, y + 2, 15, TXT);
                hits.add(new Object[]{"set", x, y, PW, h, st});
            }
            case BIND -> {
                String k = binding == st ? "..." : st.keyName();
                if (k.isEmpty()) k = "Нет";
                float kw = fW(7, k) + 8, target = animate("bw" + st.id, true);
                textMid(8, fit(8, st.name, w - kw - 6), x + lp, y, 19, name);
                rect(x + PW - 9 - kw, y + 4, kw * Math.max(0.3f, target), 11, 3, binding == st ? Draw.alpha(acc(), 0.4f) : 0xFF26262E);
                textMid(7, k, x + PW - 9 - kw + 4, y + 4, 11, binding == st ? TXT : DIMT);
                hits.add(new Object[]{"set", x, y, PW, h, st});
            }
            case TEXT -> {
                String v = st.text + (typing == st && System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "");
                float fw = Math.max(30, Math.min(w * 0.55f, fW(7, v) + 8));
                while (v.length() > 1 && fW(7, v) > fw - 8) v = v.substring(1);
                textMid(8, fit(8, st.name, w - fw - 4), x + lp, y, 19, name);
                rect(x + PW - 9 - fw, y + 4, fw, 11, 3, typing == st ? Draw.alpha(acc(), 0.3f) : 0xFF26262E);
                textMid(7, v, x + PW - 9 - fw + 4, y + 4, 11, TXT);
                hits.add(new Object[]{"set", x, y, PW, h, st});
            }
        }
    }

    // ---------- конфиги ----------
    private void configs(float x, float y, float clipX) {
        float top = y + HEAD + 4, h = PH - HEAD - 4.5f;
        List<String[]> list = Config.profiles();
        String q = search.toLowerCase(Locale.ROOT).trim();
        List<String[]> shownList = new ArrayList<>();
        for (String[] p : list) if (q.isEmpty() || p[0].toLowerCase(Locale.ROOT).contains(q)) shownList.add(p);
        float max = Math.max(0, (shownList.size() + 3) * ROW + 6 - h + 4);
        scrollTo[4] = Math.max(0, Math.min(max, scrollTo[4]));
        scroll[4] += (scrollTo[4] - scroll[4]) * Math.min(1, dt * 14);
        scissor(clipX, top, PW, h);
        float ry = top - scroll[4];
        boolean live = open[4] == null && hit(clipX, top, PW, h);
        // вид меню: ЛКМ - следующий, ПКМ - предыдущий
        boolean th = live && hit(x, ry, PW, ROW);
        float tk = animate("typeRow", th);
        if (tk > 0.01f) rect(x + 3, ry + 1.5f, PW - 6, ROW - 3, 6, Draw.alpha(0xFFFFFFFF, 0.06f * tk));
        textMid(9, "Вид меню", x + 11, ry, ROW, Draw.alpha(TXT, 0.82f + 0.18f * tk));
        String tn = TYPES[Math.max(0, Math.min(4, Modules.MENU.i("type")))];
        rect(x + PW - 11 - fW(7, tn) - 10, ry + 6, fW(7, tn) + 10, ROW - 12, 4, mix(0xFF26262E, Draw.alpha(acc(), 0.45f), tk));
        textMid(7, tn, x + PW - 11 - fW(7, tn) - 5, ry + 6, ROW - 12, TXT);
        if (th) desc = "ЛКМ - следующий вид меню, ПКМ - предыдущий (Over, Обычное, Пульс, Rockstar)";
        if (live) hits.add(new Object[]{"menuType", x, ry, PW, ROW, null});
        ry += ROW;
        boolean sh = live && hit(x, ry, PW, ROW);
        float sk = animate("menuSet", sh);
        if (sk > 0.01f) rect(x + 3, ry + 1.5f, PW - 6, ROW - 3, 6, Draw.alpha(0xFFFFFFFF, 0.06f * sk));
        textMid(9, "Настройки меню", x + 11, ry, ROW, Draw.alpha(TXT, 0.82f + 0.18f * sk));
        float ax = x + PW - 14, ay = ry + ROW / 2f;
        Draw.line(ctx, (ax - 1.5f) * u, (ay - 3) * u, (ax + 1.5f) * u, ay * u, 1.1f * u, DIMT);
        Draw.line(ctx, (ax + 1.5f) * u, ay * u, (ax - 1.5f) * u, (ay + 3) * u, 1.1f * u, DIMT);
        if (sh) desc = "Размер, цвет акцента, звуки и меню паузы";
        if (live) hits.add(new Object[]{"menuSettings", x, ry, PW, ROW, null});
        ry += ROW;
        rect(x + 10, ry + 2.5f, PW - 20, 0.5f, 0, Draw.alpha(TXT, 0.12f));
        ry += 6;
        boolean nh = live && hit(x, ry, PW, ROW);
        float nk = animate("cfgNew", nh);
        if (nk > 0.01f) rect(x + 3, ry + 1.5f, PW - 6, ROW - 3, 6, Draw.alpha(0xFFFFFFFF, 0.06f * nk));
        textMid(9, "+ Сохранить текущие", x + 11, ry, ROW, mix(DIMT, TXT, nk));
        if (nh) desc = "Сохранить все настройки в новый конфиг";
        if (live) hits.add(new Object[]{"cfgNew", x, ry, PW, ROW, null});
        ry += ROW;
        for (String[] p : shownList) {
            boolean hv = live && hit(x, ry, PW, ROW);
            float hh = animate("cfg" + p[0], hv);
            if (hh > 0.01f) rect(x + 3, ry + 1.5f, PW - 6, ROW - 3, 6, Draw.alpha(0xFFFFFFFF, 0.06f * hh));
            textMid(9, fit(9, p[0], PW - 50), x + 11, ry, ROW, Draw.alpha(TXT, 0.82f + 0.18f * hh));
            textMid(6.5f, p[1], x + PW - 9 - fW(6.5f, p[1]), ry, ROW, DIMT);
            if (hv) desc = "ЛКМ - загрузить «" + p[0] + "»,  ПКМ - удалить";
            if (live) hits.add(new Object[]{"cfg", x, ry, PW, ROW, p[0]});
            ry += ROW;
        }
        ctx.disableScissor();
    }

    // ---------- описание и поиск ----------
    private void descLine(float py) {
        if (!desc.equals(shownDesc)) {
            descK -= dt * 8;
            if (descK <= 0) {
                descK = 0;
                shownDesc = desc;
            }
        } else descK = Math.min(1, descK + dt * 6);
        if (shownDesc.isEmpty() || descK <= 0.01f) return;
        float k = ease(descK);
        String d = fit(10, shownDesc, PW * 5);
        float fade = Draw.fade;
        Draw.fade = fade * k;
        text(10, d, sw / 2f - fW(10, d) / 2f, py - 22 + (1 - k) * 4, Draw.alpha(0xFFFFFFFF, 0.9f));
        Draw.fade = fade;
    }

    private void searchArea(float y) {
        float f = animate("search", searchFocus || !search.isEmpty(), 10);
        float w = 200, h = 24, x = sw / 2f - w / 2f;
        hits.add(new Object[]{"search", x, y, w, h, null});
        if (f < 0.99f) {
            float fade = Draw.fade;
            Draw.fade = fade * (1 - f);
            String hint = "Нажмите Ctrl+F или начните печатать для поиска";
            text(8, hint, sw / 2f - fW(8, hint) / 2f, y + 5, Draw.alpha(0xFFFFFFFF, 0.6f));
            Draw.fade = fade;
        }
        if (f <= 0.01f) return;
        float fade = Draw.fade;
        Draw.fade = fade * f;
        float pulse = searchFocus ? 1 + 0.01f * (float) Math.sin(System.currentTimeMillis() / 300.0) : 1;
        float pw = w * pulse, ph = h * pulse, px = sw / 2f - pw / 2f, py = y + (h - ph) / 2f;
        rect(px - 1, py - 1, pw + 2, ph + 2, 7, 0x14FFFFFF);
        rect(px, py, pw, ph, 6, 0xE6101014);
        OverUi.icon(ctx, "search", (px + 11) * u, (py + ph / 2f) * u, 4 * u, DIMT, 0xFF101014);
        boolean caret = searchFocus && System.currentTimeMillis() / 500 % 2 == 0;
        String s = search.isEmpty() ? "Поиск функций" : search;
        String fs = fit(9, s, pw - 30);
        textMid(9, fs, px + 20, py, ph, search.isEmpty() ? DIMT : TXT);
        if (caret) rect(px + 20 + (search.isEmpty() ? 0 : fW(9, fs)) + 0.5f, py + 6, 0.6f, ph - 12, 0.3f, TXT);
        Module first = firstMatch();
        float ak = animate("append", first != null, 10);
        if (first != null && first.name.toLowerCase(Locale.ROOT).startsWith(search.toLowerCase(Locale.ROOT)) && first.name.length() > search.length()) {
            String rest = first.name.substring(search.length());
            textMid(9, rest, px + 20 + fW(9, search), py, ph, Draw.alpha(DIMT, 0.6f));
        }
        if (ak > 0.01f) {
            String t1 = "Tab - дополнить название", t2 = "Enter - " + (first != null && first.enabled ? "выключить" : "включить") + (first != null ? " «" + first.name + "»" : "");
            text(8, t1, sw / 2f - fW(8, t1) / 2f, y + h + 6, Draw.alpha(0xFFFFFFFF, 0.6f * ak));
            text(8, t2, sw / 2f - fW(8, t2) / 2f, y + h + 18, Draw.alpha(0xFFFFFFFF, 0.6f * ak));
        }
        Draw.fade = fade;
    }

    // ---------- нижняя панель ----------
    private static final String[][] DOCK = {
            {"wardrobe", "Гардероб", "shirt"}, {"hudedit", "Редактор HUD", "hud"},
            {"menuSettings", "Настройки меню", "gear"}, {"menuType", "", "theme"}};

    private void dock(float y) {
        float h = 26, pad = 4, gap = 3;
        float[] ws = new float[DOCK.length];
        float total = pad * 2;
        for (int i = 0; i < DOCK.length; i++) {
            String l = label(i);
            ws[i] = 8 + 10 + 5 + fW(8, l) + 9;
            total += ws[i] + (i > 0 ? gap : 0);
        }
        float x = sw / 2f - total / 2f;
        for (int i = 3; i >= 1; i--) rect(x - i * 2, y - i * 2 + 2, total + i * 4, h + i * 4, 9 + i * 2, Draw.alpha(0xFF000000, 0.06f));
        rect(x, y, total, h, 9, BG);
        rect(x + 0.5f, y + 0.5f, total - 1, 1, 0.5f, 0x0CFFFFFF);
        float bx = x + pad;
        for (int i = 0; i < DOCK.length; i++) {
            if (i > 0) {
                if (i == 3) rect(bx + gap / 2f - 0.25f, y + 7, 0.5f, h - 14, 0, Draw.alpha(TXT, 0.15f));
                bx += gap;
            }
            boolean hv = hit(bx, y + 3, ws[i], h - 6);
            boolean act = i == 2 && open[4] == Modules.MENU;
            float hh = animate("dock" + i, hv), a = animate("docka" + i, act);
            if (hh > 0.01f || a > 0.01f) rect(bx, y + 3, ws[i], h - 6, 6, Draw.alpha(0xFFFFFFFF, 0.06f * hh + 0.08f * a));
            int col = Draw.alpha(mix(TXT, acc(), a), 0.75f + 0.25f * Math.max(hh, a));
            OverUi.icon(ctx, DOCK[i][2], (bx + 8 + 5) * u, (y + h / 2f) * u, 4.6f * u, col, 0xFF101014);
            textMid(8, label(i), bx + 8 + 10 + 5, y, h, col);
            hits.add(new Object[]{DOCK[i][0], bx, y + 3, ws[i], h - 6, null});
            if (hv) desc = switch (i) {
                case 0 -> "Косметика: плащи, шапки, питомцы и другое";
                case 1 -> "Перетащить и настроить элементы HUD";
                case 2 -> "Тип, размер и цвет меню, звуки, меню паузы";
                default -> "ЛКМ - следующий вид меню, ПКМ - предыдущий";
            };
            bx += ws[i];
        }
    }

    private String label(int i) {
        return i == 3 ? "Вид: " + TYPES[Math.max(0, Math.min(4, Modules.MENU.i("type")))] : DOCK[i][1];
    }

    private void bindOverlay() {
        float t = animate("bindov", bindModule != null, 12);
        if (t <= 0.01f) return;
        String s = "СКМ, кнопка мыши или клавиша  ·  Esc - убрать";
        text(8, s, sw / 2f - fW(8, s) / 2f, panelsY() - 40, Draw.alpha(acc(), 0.85f * t));
    }

    private void drag() {
        Setting st = dragging;
        float t = Math.max(0, Math.min(1, (mx - dragX) / dragW));
        if (st.type == Setting.Type.HUE) {
            st.value = Math.round(t * 360);
            st.rgb = -1;
        } else st.set(st.min + (st.max - st.min) * t);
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
        typing = null;
        Object[] h = hitAt();
        if (bindModule != null) {
            if (button >= 2) {
                bindModule.key = -100 - button;
                Config.save();
            }
            bindModule = null;
            if (button >= 2) return true;
        }
        if (h == null || !"search".equals(h[0])) searchFocus = false;
        if (h == null) return true;
        switch ((String) h[0]) {
            case "search" -> searchFocus = true;
            case "module" -> {
                Module m = (Module) h[5];
                int p = (int) h[6];
                if (button == 0) {
                    m.enabled = !m.enabled;
                    OverUi.sound(m.enabled ? 1.8f : 1.35f, 0.3f);
                    Config.save();
                } else if (button == 1) {
                    if (hasSettings(m)) {
                        open[p] = m;
                        setScroll[p] = 0;
                        OverUi.sound(1.25f, 0.3f);
                    } else {
                        anim.put("shake" + m.id, 1f);
                        OverUi.sound(0.7f, 0.3f);
                    }
                } else if (button == 2) {
                    bindModule = m;
                    OverUi.sound(1.5f, 0.3f);
                }
            }
            case "back" -> {
                open[(int) h[5]] = null;
                OverUi.sound(0.95f, 0.3f);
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
            case "menuType" -> {
                Setting ty = Modules.MENU.get("type");
                ty.value = ((ty.i() + (button == 1 ? -1 : 1)) % 5 + 5) % 5;
                OverUi.sound(1.6f, 0.3f);
                Config.save();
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
                if (open[4] == Modules.MENU) {
                    open[4] = null;
                    return true;
                }
                open[4] = Modules.MENU;
                setScroll[4] = 0;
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
        float px0 = panelsX(), py = panelsY();
        for (int p = 0; p < 5; p++) {
            float x = px0 + p * (PW + GAP);
            if (!hit(x, py, PW, PH)) continue;
            if (open[p] != null) setScroll[p] -= (float) v * 20;
            else scrollTo[p] -= (float) v * 24;
        }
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
            for (int i = 0; i < 5; i++) scrollTo[i] = 0;
            return true;
        }
        return false;
    }

    private Boolean onKey(int keyCode) {
        if (bindModule != null) {
            bindModule.key = keyCode == 256 || keyCode == 259 || keyCode == 261 ? -1 : keyCode;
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
        boolean ctrl = dev.overvisuals.Compat.keyDown(341) || dev.overvisuals.Compat.keyDown(345);
        if (ctrl && keyCode == 70) {
            searchFocus = true;
            return true;
        }
        if (searchFocus || !search.isEmpty()) {
            Module first = firstMatch();
            if (keyCode == 258 && first != null) { // Tab - дополнить
                search = first.name;
                return true;
            }
            if ((keyCode == 257 || keyCode == 335) && first != null) { // Enter - переключить
                first.enabled = !first.enabled;
                OverUi.sound(first.enabled ? 1.8f : 1.35f, 0.3f);
                Config.save();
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
            for (int p = 0; p < 5; p++) if (open[p] != null) {
                for (int q = 0; q < 5; q++) open[q] = null;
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
    public void debug(String openId, String q) {
        shown = 1;
        search = q == null ? "" : q;
        searchFocus = q != null;
        if (openId != null) for (Module m : Modules.ALL) if (m.id.equals(openId)) {
            for (int p = 0; p < 5; p++) if (m == Modules.MENU ? p == 4 : p < 4 && TABS[p] == m.tab()) {
                open[p] = m;
                lastOpen[p] = m;
                anim.put("swap" + p, 1f);
            }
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
