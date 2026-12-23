package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Первый запуск в духе настройки нового компьютера:
 * «Привет» на разных языках - выбор языка - выбор вида меню - набор функций - загрузка - главное меню.
 * Всё выбранное потом меняется в «Настройках меню».
 */
public class SetupScreen extends Screen {
    private static final String[] HELLO = {"Привет", "Hello", "Hola", "Bonjour", "Hallo", "Ciao", "Olá", "Cześć", "Merhaba", "Hej", "Привіт"};
    private static final String[][] STYLES = {
            {"Тёмный", "Dark", "Плотное тёмное окно, всё хорошо читается", "A solid dark window, easy to read"},
            {"Liquid Glass", "Liquid Glass", "Полупрозрачное стекло, сквозь него видно игру", "See-through glass, the game shows behind it"}};
    private static final String[][] ANIMS = {{"Плавная", "Smooth"}, {"Разбитое стекло", "Shattered glass"}, {"Разрыв бумаги", "Torn paper"}};

    private int stage; // 0 привет, 1 язык, 2 вид меню, 3 функции, 4 загрузка
    private float stageK = 1, t, loadT, mx, my, k;
    private static final String[][] SETS = {
            {"Оставить как есть", "Keep as is", "Функции и их настройки не меняются", "Features and their settings stay the same"},
            {"PvP", "PvP", "Всё для боя и минимум лишнего", "Everything for combat, nothing extra"},
            {"Красивый", "Beautiful", "Эффекты, частицы и небо", "Effects, particles and sky"},
            {"Максимум FPS", "Max FPS", "Только лёгкие функции", "Lightweight features only"}};
    private int set;
    private int prevStage = -1;
    private long last = System.nanoTime();
    private DrawContext ctx;
    private final java.util.List<float[]> hits = new java.util.ArrayList<>();
    private final java.util.Map<String, Float> anim = new java.util.HashMap<>();

    public SetupScreen() {
        super(Text.literal("Over Visuals"));
    }

    private static boolean en() { return Modules.MENU.i("lang") == 1; }

    private static String tr(String ru, String en) { return en() ? en : ru; }

    private float animate(String key, boolean on, float dt) {
        float v = anim.getOrDefault(key, 0f);
        v += ((on ? 1 : 0) - v) * Math.min(1, dt * 12);
        anim.put(key, v);
        return v;
    }

    private static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        return 1 - (float) Math.pow(1 - x, 3);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    private Fonts.Atlas f(float px) { return Fonts.get(Math.round(px * k)); }

    private void text(float px, String s, float x, float y, int c) { Draw.text(ctx, f(px), s, x, y, c); }

    private void center(float px, String s, float cx, float y, int c) { text(px, s, cx - f(px).width(s) / 2f, y, c); }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        t += dt;
        float W = mc.getWindow().getFramebufferWidth(), H = mc.getWindow().getFramebufferHeight();
        k = Math.max(0.55f, Math.min(W / 1920f, H / 1080f));
        double gs = mc.getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        ctx = c;
        hits.clear();
        stageK = Math.min(1, stageK + dt / 0.45f);
        Draw.begin(c);
        float base = Draw.fade;
        background(W, H);
        // плавная смена шагов: старый уходит, новый появляется
        if (prevStage >= 0 && stageK < 0.5f) {
            Draw.fade = base * (1 - ease(stageK * 2));
            stage(prevStage, W, H, dt, false);
        } else {
            Draw.fade = base * ease(prevStage >= 0 ? (stageK - 0.5f) * 2 : stageK);
            stage(stage, W, H, dt, true);
        }
        Draw.fade = base;
        Draw.end(c);
    }

    private void stage(int s, float W, float H, float dt, boolean live) {
        switch (s) {
            case 0 -> hello(W, H);
            case 1 -> language(W, H, dt, live);
            case 2 -> menus(W, H, dt, live);
            case 3 -> functions(W, H, dt);
            default -> loading(W, H, dt);
        }
    }

    private void go(int s) {
        if (s == stage) return;
        prevStage = stage;
        stage = s;
        stageK = 0;
        if (s == 4) loadT = 0;
        OverUi.sound(1.3f + s * 0.1f, 0.3f);
    }

    // ---------- фон: тёмный, с медленно плывущими цветными пятнами ----------
    private void background(float W, float H) {
        Draw.gradient(ctx, 0, 0, W, H, 0, 0xFF0B0C14, 0xFF07070B);
        int[] cols = {0xFF3A6BFF, 0xFFB04DFF, 0xFF19C6C9, 0xFFFF6A88};
        for (int i = 0; i < cols.length; i++) {
            float a = t * (0.07f + i * 0.02f) + i * 1.7f;
            float cx = W * (0.5f + 0.32f * (float) Math.cos(a)), cy = H * (0.5f + 0.3f * (float) Math.sin(a * 1.3f));
            float r = Math.min(W, H) * (0.38f + 0.06f * i);
            // много тонких слоёв - мягкое пятно без колец
            for (int j = 0; j < 28; j++) {
                float q = j / 28f;
                Draw.circle(ctx, cx, cy, r * (1 - q * q * 0.95f), Draw.alpha(cols[i], 0.0075f));
            }
        }
    }

    // ---------- 1. «Привет» на разных языках ----------
    private void hello(float W, float H) {
        float per = 1.7f;
        int i = (int) (t / per) % HELLO.length;
        float p = (t % per) / per;
        float a = p < 0.15f ? ease(p / 0.15f) : p > 0.85f ? 1 - ease((p - 0.85f) / 0.15f) : 1;
        float sc = 1 + (1 - a) * 0.06f;
        String w = HELLO[i];
        Fonts.Atlas big = Fonts.get(Math.round(120 * k * sc));
        Draw.text(ctx, big, w, W / 2f - big.width(w) / 2f, H / 2f - big.lineHeight / 2f - 30 * k, Draw.alpha(0xFFFFFFFF, a));
        if (t > 2.2f) {
            float b = ease((t - 2.2f) / 0.8f) * (0.55f + 0.2f * (float) Math.sin(t * 2.5f));
            center(26, "Нажмите любую клавишу, чтобы продолжить  ·  Press any key", W / 2f, H / 2f + 80 * k, Draw.alpha(0xFFFFFFFF, b));
        }
        hits.add(new float[]{0, 0, W, H, 100});
    }

    // ---------- окно шага ----------
    private float[] window(float W, float H, float w, float h) {
        float x = (W - w) / 2f, y = (H - h) / 2f;
        for (int i = 4; i >= 1; i--) Draw.round(ctx, x - i * 8, y - i * 8 + 10, w + i * 16, h + i * 16, (28 + i * 8) * k, Draw.alpha(0xFF000000, 0.06f));
        Draw.round(ctx, x, y, w, h, 28 * k, 0xE6131319);
        Draw.outline(ctx, x, y, w, h, 28 * k, Math.max(1, k), 0x1CFFFFFF, 0x0AFFFFFF);
        return new float[]{x, y};
    }

    private boolean button(float x, float y, float w, float h, String label, boolean primary, int id, float dt) {
        boolean hv = mx >= x && mx <= x + w && my >= y && my <= y + h;
        float a = animate("b" + id, hv, dt);
        int bg = primary ? Draw.lerpColor(0xFFF2F2F5, 0xFFFFFFFF, a) : Draw.lerpColor(0x14FFFFFF, 0x26FFFFFF, a);
        Draw.round(ctx, x, y, w, h, h / 2f, bg);
        Fonts.Atlas fn = f(24);
        Draw.text(ctx, fn, label, x + (w - fn.width(label)) / 2f, y + (h - fn.lineHeight) / 2f, primary ? 0xFF0E0E12 : 0xFFF2F2F5);
        hits.add(new float[]{x, y, w, h, id});
        return hv;
    }

    // ---------- 2. язык ----------
    private void language(float W, float H, float dt, boolean live) {
        float w = 760 * k, h = 560 * k;
        float[] o = window(W, H, w, h);
        float x = o[0], y = o[1];
        Hud.logo(ctx, W / 2f, y + 72 * k, 40 * k, 2.4f * k, 0xFFFFFFFF);
        center(44, tr("Выберите язык", "Choose your language"), W / 2f, y + 120 * k, 0xFFF4F4F7);
        center(22, tr("Его можно поменять потом в настройках меню", "You can change it later in the menu settings"), W / 2f, y + 180 * k, 0x80FFFFFF);
        String[][] opts = {{"Русский", "Russian"}, {"English", "Английский"}};
        for (int i = 0; i < 2; i++) {
            float ox = x + 60 * k, oy = y + (240 + i * 92) * k, ow = w - 120 * k, oh = 76 * k;
            boolean sel = Modules.MENU.i("lang") == i, hv = mx >= ox && mx <= ox + ow && my >= oy && my <= oy + oh;
            float s = animate("l" + i, sel, dt), hh = animate("lh" + i, hv, dt);
            Draw.round(ctx, ox, oy, ow, oh, oh / 2f, Draw.lerpColor(Draw.lerpColor(0x0CFFFFFF, 0x16FFFFFF, hh), 0x26FFFFFF, s));
            Fonts.Atlas fn = f(30);
            Draw.text(ctx, fn, opts[i][0], ox + 40 * k, oy + (oh - fn.lineHeight) / 2f, 0xFFF4F4F7);
            Fonts.Atlas sm = f(20);
            Draw.text(ctx, sm, opts[i][1], ox + 40 * k + fn.width(opts[i][0]) + 18 * k, oy + (oh - sm.lineHeight) / 2f + 2 * k, 0x66FFFFFF);
            float cx = ox + ow - 44 * k, cy = oy + oh / 2f;
            Draw.circle(ctx, cx, cy, 15 * k, Draw.lerpColor(0x20FFFFFF, 0xFFFFFFFF, s));
            if (s > 0.05f) {
                int ck = Draw.alpha(0xFF0E0E12, s);
                Draw.line(ctx, cx - 7 * k, cy, cx - 2 * k, cy + 5 * k, 3 * k, ck);
                Draw.line(ctx, cx - 2 * k, cy + 5 * k, cx + 7 * k, cy - 5 * k, 3 * k, ck);
            }
            hits.add(new float[]{ox, oy, ow, oh, 10 + i});
        }
        button(x + w / 2f - 150 * k, y + h - 104 * k, 300 * k, 64 * k, tr("Продолжить", "Continue"), true, 1, dt);
    }

    // ---------- 3. вид меню ----------
    private void menus(float W, float H, float dt, boolean live) {
        float w = 1100 * k, h = 680 * k;
        float[] o = window(W, H, w, h);
        float x = o[0], y = o[1];
        center(44, tr("Выберите вид меню", "Choose the menu look"), W / 2f, y + 54 * k, 0xFFF4F4F7);
        center(22, tr("Меню открывается на правый Shift. Вид можно сменить в любой момент", "The menu opens with Right Shift. You can switch the look any time"), W / 2f, y + 114 * k, 0x80FFFFFF);
        float tw = (w - 120 * k - 24 * k) / 2f, th = 300 * k, ty = y + 166 * k;
        for (int i = 0; i < STYLES.length; i++) {
            float tx = x + 60 * k + i * (tw + 24 * k);
            boolean sel = Modules.MENU.i("style") == i, hv = mx >= tx && mx <= tx + tw && my >= ty && my <= ty + th;
            float s = animate("m" + i, sel, dt), hh = animate("mh" + i, hv, dt);
            float lift = hh * 6 * k;
            Draw.round(ctx, tx, ty - lift, tw, th, 22 * k, Draw.lerpColor(Draw.lerpColor(0x0CFFFFFF, 0x14FFFFFF, hh), 0x22FFFFFF, s));
            if (s > 0.01f) Draw.outline(ctx, tx, ty - lift, tw, th, 22 * k, Math.max(1.5f, 2 * k), Draw.alpha(0xFFFFFFFF, 0.7f * s), Draw.alpha(0xFFFFFFFF, 0.35f * s));
            preview(i, tx + 18 * k, ty - lift + 18 * k, tw - 36 * k, 170 * k);
            Draw.text(ctx, f(28), en() ? STYLES[i][1] : STYLES[i][0], tx + 22 * k, ty - lift + 206 * k, 0xFFF4F4F7);
            Draw.text(ctx, f(18), en() ? STYLES[i][3] : STYLES[i][2], tx + 22 * k, ty - lift + 248 * k, 0x80FFFFFF);
            hits.add(new float[]{tx, ty, tw, th, 20 + i});
        }
        // анимация открытия меню
        Fonts.Atlas fl = f(20);
        String lab = tr("Анимация открытия", "Opening animation");
        float ay = ty + th + 34 * k;
        Draw.text(ctx, fl, lab, x + 60 * k, ay + 14 * k, 0x99FFFFFF);
        float ax = x + 60 * k + fl.width(lab) + 24 * k;
        for (int i = 0; i < ANIMS.length; i++) {
            String n = en() ? ANIMS[i][1] : ANIMS[i][0];
            float pw = f(20).width(n) + 44 * k, ph = 50 * k;
            boolean sel = Modules.MENU.i("anim") == i, hv = mx >= ax && mx <= ax + pw && my >= ay && my <= ay + ph;
            float s = animate("a" + i, sel, dt), hh = animate("ah" + i, hv, dt);
            Draw.round(ctx, ax, ay, pw, ph, ph / 2f, Draw.lerpColor(Draw.lerpColor(0x0CFFFFFF, 0x16FFFFFF, hh), 0xF2F4F4F7, s));
            Draw.text(ctx, f(20), n, ax + 22 * k, ay + (ph - f(20).lineHeight) / 2f, Draw.lerpColor(0xCCFFFFFF, 0xFF101014, s));
            hits.add(new float[]{ax, ay, pw, ph, 30 + i});
            ax += pw + 12 * k;
        }
        button(x + 60 * k, y + h - 104 * k, 200 * k, 64 * k, tr("Назад", "Back"), false, 2, dt);
        button(x + w - 360 * k, y + h - 104 * k, 300 * k, 64 * k, tr("Продолжить", "Continue"), true, 3, dt);
    }

    /** Маленькая схема меню Deck: тёмное окно или стекло, сквозь которое видно фон. */
    private void preview(int i, float x, float y, float w, float h) {
        // «игра» за окном
        Draw.gradient(ctx, x, y, w, h, 14 * k, 0xFF2B4A6E, 0xFF3C6B3A);
        Draw.round(ctx, x + w * 0.62f, y + h * 0.18f, w * 0.1f, w * 0.1f, w * 0.05f, 0xCCFFE9A8);
        float p = 12 * k;
        int win = i == 0 ? 0xF20D0D11 : 0x55FFFFFF, a = i == 0 ? 0x22FFFFFF : 0x40FFFFFF, b = i == 0 ? 0x40FFFFFF : 0x70FFFFFF;
        Draw.round(ctx, x + p, y + p, w - 2 * p, h - 2 * p, 12 * k, win);
        if (i == 1) Draw.outline(ctx, x + p, y + p, w - 2 * p, h - 2 * p, 12 * k, Math.max(1, k), 0x99FFFFFF, 0x33FFFFFF);
        float q = p + 8 * k, sw = (w - 2 * q) * 0.28f, cx0 = x + q + sw + 8 * k, cw = (x + w - q - cx0 - 6 * k) / 2f, ch = (h - 2 * q) / 4f;
        Draw.round(ctx, x + q, y + q, sw, h - 2 * q, 8 * k, a);
        for (int r = 0; r < 4; r++) for (int cc = 0; cc < 2; cc++)
            Draw.round(ctx, cx0 + cc * (cw + 6 * k), y + q + r * ch, cw, ch - 6 * k, (ch - 6 * k) / 2f, cc == 0 && r % 2 == 0 ? b : a);
    }

    // ---------- 4. набор функций ----------
    private void functions(float W, float H, float dt) {
        float w = 820 * k, h = 700 * k;
        float[] o = window(W, H, w, h);
        float x = o[0], y = o[1];
        center(44, tr("Выберите набор функций", "Choose your features"), W / 2f, y + 54 * k, 0xFFF4F4F7);
        center(22, tr("В меню: ЛКМ включает функцию, ПКМ открывает её настройки", "In the menu: left click toggles, right click opens settings"), W / 2f, y + 114 * k, 0x80FFFFFF);
        for (int i = 0; i < SETS.length; i++) {
            float ox = x + 60 * k, oy = y + (166 + i * 98) * k, ow = w - 120 * k, oh = 84 * k;
            boolean hv = mx >= ox && mx <= ox + ow && my >= oy && my <= oy + oh;
            float s = animate("f" + i, set == i, dt), hh = animate("fh" + i, hv, dt);
            Draw.round(ctx, ox, oy, ow, oh, 24 * k, Draw.lerpColor(Draw.lerpColor(0x0CFFFFFF, 0x16FFFFFF, hh), 0x26FFFFFF, s));
            Draw.text(ctx, f(28), SETS[i][en() ? 1 : 0], ox + 32 * k, oy + 12 * k, 0xFFF4F4F7);
            Draw.text(ctx, f(19), SETS[i][en() ? 3 : 2], ox + 32 * k, oy + 48 * k, 0x80FFFFFF);
            float cx = ox + ow - 44 * k, cy = oy + oh / 2f;
            Draw.circle(ctx, cx, cy, 15 * k, Draw.lerpColor(0x20FFFFFF, 0xFFFFFFFF, s));
            if (s > 0.05f) {
                int ck = Draw.alpha(0xFF0E0E12, s);
                Draw.line(ctx, cx - 7 * k, cy, cx - 2 * k, cy + 5 * k, 3 * k, ck);
                Draw.line(ctx, cx - 2 * k, cy + 5 * k, cx + 7 * k, cy - 5 * k, 3 * k, ck);
            }
            hits.add(new float[]{ox, oy, ow, oh, 40 + i});
        }
        button(x + 60 * k, y + h - 104 * k, 200 * k, 64 * k, tr("Назад", "Back"), false, 4, dt);
        button(x + w - 360 * k, y + h - 104 * k, 300 * k, 64 * k, tr("Готово", "Done"), true, 5, dt);
    }

    // ---------- 5. загрузка ----------
    private void loading(float W, float H, float dt) {
        loadT += dt;
        float p = ease(loadT / 2.8f);
        float cy = H / 2f - 40 * k;
        float spin = t * 2.2f;
        Draw.arc(ctx, W / 2f, cy - 60 * k, 34 * k, 4 * k, spin, Math.PI * 1.2, 0xCCFFFFFF);
        Hud.logo(ctx, W / 2f, cy - 60 * k, 25 * k, 2 * k, 0xFFFFFFFF);
        center(40, tr("Настраиваем Over Visuals", "Setting up Over Visuals"), W / 2f, cy + 10 * k, 0xFFF4F4F7);
        center(22, tr("Все настройки можно поменять в игре", "Every setting can be changed in game"), W / 2f, cy + 70 * k, 0x8CFFFFFF);
        float bw = 420 * k, bh = 8 * k, bx = (W - bw) / 2f, by = cy + 130 * k;
        Draw.round(ctx, bx, by, bw, bh, bh / 2f, 0x1AFFFFFF);
        Draw.round(ctx, bx, by, Math.max(bh, bw * p), bh, bh / 2f, 0xFFFFFFFF);
        String[] steps = en() ? new String[]{"Preparing the menu", "Loading the font", "Applying your choice", "Done"}
                : new String[]{"Готовим меню", "Загружаем шрифт", "Применяем выбор", "Готово"};
        String st = steps[Math.min(steps.length - 1, (int) (p * steps.length))];
        center(18, st, W / 2f, by + 24 * k, 0x66FFFFFF);
        if (loadT > 3.1f) finish();
    }

    private void finish() {
        Modules.MENU.get("setup").value = 1;
        if (set > 0) dev.overvisuals.core.Presets.apply(set - 1);
        Config.save();
        MinecraftClient mc = MinecraftClient.getInstance();
        MainMenu.greet(); // сначала «Добро пожаловать» и ник, потом меню
        mc.setScreen(mc.world == null ? new MainMenu() : null); // запущено из игры - возвращаемся в игру
    }

    /** Для автоматических скриншотов. */
    public void debug(int s) {
        stage = s;
        prevStage = -1;
        stageK = 1;
        t = 3;
    }

    // ================= ввод =================
    private boolean onClick(double mouseX, double mouseY, int button) {
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        float x = (float) (mouseX * gs), y = (float) (mouseY * gs);
        if (stageK < 1) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            float[] h = hits.get(i);
            if (x < h[0] || x > h[0] + h[2] || y < h[1] || y > h[1] + h[3]) continue;
            int id = (int) h[4];
            if (id == 100) go(1);
            else if (id == 10 || id == 11) {
                Modules.MENU.get("lang").value = id - 10;
                OverUi.sound(1.6f, 0.25f);
            } else if (id == 1) go(2);
            else if (id >= 30 && id < 40) {
                Modules.MENU.get("anim").value = id - 30;
                OverUi.sound(1.6f, 0.25f);
            } else if (id >= 20 && id < 30) {
                Modules.MENU.get("style").value = id - 20;
                OverUi.sound(1.6f, 0.25f);
            } else if (id == 2) go(1);
            else if (id == 3) go(3);
            else if (id == 4) go(2);
            else if (id == 5) go(4);
            else if (id >= 40 && id < 44) {
                set = id - 40;
                OverUi.sound(1.6f, 0.25f);
            }
            return true;
        }
        return true;
    }

    private void onDrag(double mouseX, double mouseY) { }

    private void onRelease() { }

    private boolean onScroll(double mouseX, double mouseY, double v) { return true; }

    private boolean onChar(char c) { return true; }

    private Boolean onKey(int keyCode) {
        if (stageK < 1) return true;
        if (stage == 0) go(1);
        else if (keyCode == 257 || keyCode == 335) go(Math.min(4, stage + 1));
        else if (keyCode == 256 && (stage == 2 || stage == 3)) go(stage - 1);
        else if (stage == 1 && (keyCode == 265 || keyCode == 264)) Modules.MENU.get("lang").value = 1 - Modules.MENU.i("lang");
        return true;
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
