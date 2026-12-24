package dev.overvisuals.ui;

import dev.overvisuals.core.Accounts;
import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Главное меню: живой фон - шейдер звёздного неба, экран приветствия с ником игрока ("нажмите любую клавишу"),
 * затем кнопки слева, живой персонаж в косметике справа ({@link MenuDoll}) и экран аккаунтов.
 */
public class MainMenu extends Screen {
    private static final String[] BIG = {"Одиночная игра", "Сетевая игра", "Гардероб", "Аккаунты", "Начать сначала"};
    private static final int WHITE = 0xFFF2F2F5, GREY = 0xFF6E6E78;

    /** Открыт ли обычный экран Minecraft (кнопка "Vanilla"). */
    public static boolean vanilla;
    /** Меню уже разблокировано в этом запуске - при возврате из миров экран блокировки не показываем. */
    private static boolean unlockedOnce;

    private enum View { MAIN, ACCOUNTS }

    private View view = View.MAIN, target = View.MAIN;
    private float viewK = 1f; // 1 - текущий экран виден полностью
    private boolean unlocked = unlockedOnce;
    private float unlockK = unlockedOnce ? 1f : 0f, zoom = unlockedOnce ? 1f : 1.08f;
    private final Map<String, Float> anim = new HashMap<>();
    private String input = "";
    /** Один на все открытия меню: остаётся там, где его поставили. */
    private static final MenuDoll DOLL = new MenuDoll();
    private float s, mx, my, pw, ph, dt;
    private long last = System.nanoTime();
    private final long start = System.nanoTime();

    public MainMenu() {
        super(Text.literal("Over Visuals"));
    }

    // ================= раскладка =================
    private void layout(double mouseX, double mouseY) {
        MinecraftClient mc = MinecraftClient.getInstance();
        pw = mc.getWindow().getFramebufferWidth();
        ph = mc.getWindow().getFramebufferHeight();
        s = Math.max(0.55f, Math.min(pw / 960f, ph / 540f));
        mx = (float) (mouseX * mc.getWindow().getScaleFactor());
        my = (float) (mouseY * mc.getWindow().getScaleFactor());
    }

    private Fonts.Atlas font(float size) { return Fonts.get(Math.max(6, Math.round(size * s))); }

    private boolean inside(float[] r) { return mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]; }

    private float animate(String key, boolean on, float speed) {
        float v = anim.getOrDefault(key, 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * speed);
        anim.put(key, v);
        return v;
    }

    private static float ease(float x) { return 1 - (float) Math.pow(1 - Math.max(0, Math.min(1, x)), 3); }

    /** Верх левого столбца (логотип, кнопки, ряд иконок) с подъёмом при появлении. */
    private float menuTop() { return ph / 2f - 137 * s + (1 - ease(unlockK)) * 40 * s; }

    private float menuLeft() { return Math.max(24 * s, pw * 0.075f); }

    private float[] big(int i) { return new float[]{menuLeft(), menuTop() + 52 * s + i * 36 * s, 232 * s, 30 * s}; }

    private float[] small(int i) { return new float[]{menuLeft() + i * 34 * s, menuTop() + 242 * s, 28 * s, 28 * s}; }

    /** Место персонажа и пол под ним. */
    private float dollX() { return Math.max(menuLeft() + 330 * s, pw * 0.7f); }

    private float dollFloor() { return ph / 2f + 172 * s; }

    /** Кнопки справа сверху: 0 - фон меню, 1 - обычное меню Minecraft. */
    private float[] corner(int i) { return new float[]{pw - 32 * s - i * 20 * s, 16 * s, 16 * s, 16 * s}; }

    private float[] vanillaButton() { return corner(1); }

    private float[] accountChip() {
        String name = MinecraftClient.getInstance().getSession().getUsername();
        Fonts.Atlas f = font(6);
        return new float[]{16 * s, 16 * s, 4 * s + 8 * s + 4 * s + f.width(name) + 5 * s, 16 * s};
    }

    // ================= цвета =================
    private int accent() { return OverUi.accent(); }

    private int panel() { return 0xEE18181B; }

    private int border() { return 0xFF2A2A30; }

    private static final String[] SMALL = {"Настройки", "Язык", "Папка модов", "Обычное меню", "Выход"};
    private static final String[] SMALL_ICON = {"gear", "globe", "folder", "back", "power"};
    private static final String[] BIG_ICON = {"play", "people", "person", "card", "back"};

    // ================= отрисовка =================
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        LiquidGlass.newFrame();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        layout(mouseX, mouseY);
        float t = (now - start) / 1e9f;
        if (unlocked) unlockK = Math.min(1f, unlockK + dt / 0.8f);
        zoom += ((unlocked ? 1f : 1.08f) - zoom) * Math.min(1f, dt * 3f);
        // смена экрана: старый гаснет, новый появляется
        if (target != view) {
            viewK -= dt / 0.18f;
            if (viewK <= 0) {
                viewK = 0;
                view = target;
            }
        } else viewK = Math.min(1f, viewK + dt / 0.22f);

        float base = Draw.fade;
        // фон - шейдер звёздного неба, камера медленно плывёт
        dev.overvisuals.visual.SkyShader.menu(bgStyle(), bgColor());
        Draw.begin(ctx);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pw / 2, ph / 2);
        ctx.getMatrices().scale(zoom, zoom);
        ctx.getMatrices().translate(-pw / 2, -ph / 2);
        Backgrounds.draw(ctx, pw, ph);
        Draw.gradient(ctx, -20, -20, pw + 40, ph + 40, 0, bgStyle() == 6 ? 0x14000000 : 0x7A0E0E10, bgStyle() == 6 ? 0x50000000 : 0xC80E0E10);
        ctx.getMatrices().popMatrix();

        // экран приветствия
        float lockA = 1 - Math.min(1f, unlockK * 3f);
        if (lockA > 0.01f) {
            Draw.fade = lockA;
            welcome(ctx, t, ph / 2f - 90 * s);
            float pulse = 0.75f + 0.25f * (float) Math.sin(t * 3);
            Fonts.Atlas f = font(14);
            String hint = "Нажмите любую клавишу";
            Draw.text(ctx, f, hint, pw / 2 - f.width(hint) / 2f, ph / 2f + 40 * s, Draw.alpha(WHITE, pulse));
            float ay = ph / 2f + 70 * s + (float) Math.sin(t * 4.5) * 3 * s;
            Draw.line(ctx, pw / 2 - 7 * s, ay, pw / 2, ay + 6 * s, 2 * s, Draw.alpha(WHITE, pulse * 0.8f));
            Draw.line(ctx, pw / 2, ay + 6 * s, pw / 2 + 7 * s, ay, 2 * s, Draw.alpha(WHITE, pulse * 0.8f));
        }
        if (unlockK > 0.2f) {
            float a = ease((unlockK - 0.2f) / 0.8f);
            Draw.fade = a;
            corners(ctx);
            Draw.fade = a * ease(viewK);
            switch (view) {
                case MAIN -> mainView(ctx, t);
                case ACCOUNTS -> accountsView(ctx);
            }
        }
        Draw.fade = base;
        Draw.end(ctx);
        // персонаж - поверх всего, чтобы его можно было пронести над кнопками; при смене экрана уходит вправо
        if (unlocked) {
            DOLL.tick(dt, dollX(), dollFloor(), s, mx, my, pw);
            if (view == View.MAIN && viewK > 0.01f) DOLL.draw(ctx, dt, (1 - ease(viewK)) * pw * 0.45f);
        }
    }

    /** Приветствие при входе: «Добро пожаловать», под ним голова и ник игрока. Строки появляются по очереди. */
    private void welcome(DrawContext ctx, float t, float y) {
        float base = Draw.fade, a = ease((t - 0.15f) / 0.9f), b = ease((t - 0.55f) / 0.9f);
        String hi = "Добро пожаловать", name = MinecraftClient.getInstance().getSession().getUsername();
        Fonts.Atlas big = Fonts.get(64);
        float k = Math.min(50 * s / big.lineHeight, pw * 0.86f / big.width(hi));
        Draw.fade = base * a;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pw / 2, y + (1 - a) * 12 * s);
        ctx.getMatrices().scale(k, k);
        Draw.text(ctx, big, hi, -big.width(hi) / 2f, 0, WHITE);
        ctx.getMatrices().popMatrix();
        Draw.fade = base * b;
        Fonts.Atlas f = font(20);
        float head = 9 * s, gap = 8 * s, w = head * 2 + gap + f.width(name), x = pw / 2 - w / 2, cy = y + 74 * s + (1 - b) * 10 * s;
        Draw.face(ctx, skinOf(name), x + head, cy, head);
        Draw.text(ctx, f, name, x + head * 2 + gap, cy - f.lineHeight / 2f, Draw.alpha(WHITE, 0.85f));
        Draw.fade = base;
    }

    /** Снова показать приветствие (после первой настройки). */
    static void greet() { unlockedOnce = false; }

    private void glass(DrawContext ctx, float x, float y, float w, float h, float r, float hover) {
        Draw.round(ctx, x, y, w, h, r, Draw.lerpColor(panel(), 0xF027272C, hover));
    }

    private void mainView(DrawContext ctx, float t) {
        float a = Draw.fade;
        float top = menuTop();
        // логотип и название
        Draw.fade = a * ease(unlockK * 1.3f);
        Fonts.Atlas title = font(21);
        String name = "Over Visuals";
        float lx = menuLeft(), ly = top + 14 * s;
        OverUi.icon(ctx, "logo", lx + 14 * s, ly, 15 * s, accent(), OverUi.BG);
        Draw.text(ctx, title, name, lx + 38 * s, ly - title.lineHeight / 2f, OverUi.TEXT);
        int main = BIG.length;
        for (int i = 0; i < main + SMALL.length; i++) {
            float delay = i * 0.05f;
            float k = ease((unlockK - 0.15f - delay) / 0.6f);
            if (k <= 0.01f) continue;
            float[] r = i < main ? big(i) : small(i - main);
            boolean hov = inside(r) && !DOLL.busy() && unlockK >= 1 && view == target;
            float h = animate("b" + i, hov, 14);
            float y = r[1];
            r[0] -= (1 - k) * 26 * s; // выезжают слева
            Draw.fade = a * k;
            if (i < main) sideButton(ctx, r, BIG[i], BIG_ICON[i], h);
            else {
                OverUi.iconButton(ctx, r[0], y, r[2], s, SMALL_ICON[i - main], i == main + 4, h);
                if (h > 0.02f) { // подпись под иконкой
                    Fonts.Atlas tf = font(6);
                    String tip = SMALL[i - main];
                    Draw.text(ctx, tf, tip, r[0] + r[2] / 2 - tf.width(tip) / 2f, y + r[3] + 6 * s,
                            Draw.alpha(i == main + 4 ? OverUi.RED : OverUi.SOFT, h));
                }
            }
        }
        Draw.fade = a * ease(unlockK) * 0.8f;
        DOLL.shadow(ctx);
        Fonts.Atlas hf = font(8);
        String hint = "ЛКМ - взять или ткнуть  ·  ПКМ - покрутить";
        Draw.text(ctx, hf, hint, dollX() - hf.width(hint) / 2f, dollFloor() + 24 * s, OverUi.SOFT);
        Draw.fade = a;
    }

    /** Кнопка бокового столбца: значок и надпись слева, при наведении надпись чуть отъезжает. */
    private void sideButton(DrawContext ctx, float[] r, String label, String icon, float h) {
        int bg = Draw.lerpColor(OverUi.BTN, OverUi.BTN_H, h), fg = Draw.lerpColor(0xFFB4B4BC, OverUi.TEXT, h);
        Draw.round(ctx, r[0], r[1], r[2], r[3], 9 * s, bg);
        OverUi.icon(ctx, icon, r[0] + 17 * s, r[1] + r[3] / 2f, 5 * s, h > 0.5f ? accent() : fg, bg);
        Fonts.Atlas f = font(9.5f);
        Draw.text(ctx, f, label, r[0] + (32 + 3 * h) * s, r[1] + (r[3] - f.lineHeight) / 2f, fg);
    }

    /** Углы экрана: аккаунт, кнопки фона и обычного меню, версия, время. */
    private void corners(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        String name = mc.getSession().getUsername();
        float[] ac = accountChip();
        float ha = animate("chip", inside(ac), 14);
        Draw.round(ctx, ac[0], ac[1], ac[2], ac[3], 6 * s, Draw.lerpColor(OverUi.BTN, OverUi.BTN_H, ha));
        Draw.face(ctx, skinOf(name), ac[0] + 8 * s, ac[1] + 8 * s, 4 * s);
        Fonts.Atlas f = font(6);
        Draw.text(ctx, f, name, ac[0] + 16 * s, ac[1] + (ac[3] - f.lineHeight) / 2f, Draw.lerpColor(OverUi.SOFT, OverUi.TEXT, ha));
        Draw.circle(ctx, ac[0] + 11 * s, ac[1] + 11 * s, 1.6f * s, 0xFF35E58A);
        for (int i = 0; i < 2; i++) {
            float[] r = corner(i);
            float h = animate("cor" + i, inside(r), 14);
            OverUi.iconButton(ctx, r[0], r[1], r[2], s, i == 0 ? "theme" : "back", false, h);
            if (h > 0.02f) {
                String tip = i == 0 ? "Фон: " + BG_NAMES[bgStyle()] : "Обычное меню";
                Draw.text(ctx, f, tip, r[0] + r[2] - f.width(tip), r[1] + r[3] + 5 * s, Draw.alpha(OverUi.SOFT, h));
            }
        }
        String ver = "Over Visuals · Minecraft " + net.minecraft.SharedConstants.getGameVersion().name();
        Draw.text(ctx, f, ver, 16 * s, ph - 16 * s - f.lineHeight, OverUi.DIM);
        LocalDateTime now = LocalDateTime.now();
        String time = String.format("%02d:%02d", now.getHour(), now.getMinute());
        float cw = OverUi.chipWidth(s, "clock", time);
        OverUi.chip(ctx, pw - 16 * s - cw, ph - 32 * s, s, "clock", time, OverUi.BTN, OverUi.SOFT);
    }

    private static final String[] BG_NAMES = {"Потоки", "Каустика", "Облака", "Матрица", "Звёзды", "Тьма", "Жидкость"};

    /** Небо главного меню как фон любого экрана вне мира (настройки, выбор мира и т.д.). */
    public static void sky(DrawContext ctx, int w, int h) {
        dev.overvisuals.visual.SkyShader.menu(bgStyle(), bgColor());
        ctx.fill(0, 0, w, h, 0x38000000);
    }

    /** Жидкость фиолетовая, а при цветном меню - его цвета; остальные фоны берут цвет акцента. */
    private static int bgColor() { return bgStyle() < 6 ? OverUi.accent() : Theme.mono() ? 0xFF6B59F5 : Theme.menu(); }

    private static int bgStyle() { return Math.max(0, Math.min(6, (int) Modules.MENU.f("back"))); }

    private static Identifier skinOf(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (name.equals(mc.getSession().getUsername())) {
            try {
                return dev.overvisuals.Compat.skin(mc.getGameProfile());
            } catch (Exception ignored) { }
        }
        return dev.overvisuals.Compat.skin(Uuids.getOfflinePlayerUuid(name));
    }

    // ---------- аккаунты ----------
    private float[] accLeft() { return new float[]{pw / 2 - 215 * s, ph / 2 - 110 * s, 150 * s, 220 * s}; }

    private float[] accRight() { return new float[]{pw / 2 - 55 * s, ph / 2 - 110 * s, 270 * s, 220 * s}; }

    private float[] accField() { float[] l = accLeft(); return new float[]{l[0] + 10 * s, l[1] + 70 * s, l[2] - 20 * s, 26 * s}; }

    private float[] accAdd() { float[] l = accLeft(); return new float[]{l[0] + 10 * s, l[1] + 102 * s, l[2] - 20 * s, 26 * s}; }

    private float[] accMain() { float[] l = accLeft(); return new float[]{l[0] + 10 * s, l[1] + 134 * s, l[2] - 20 * s, 26 * s}; }

    private float[] accBack() { float[] l = accLeft(); return new float[]{l[0] + 10 * s, l[1] + l[3] - 36 * s, l[2] - 20 * s, 26 * s}; }

    private float[] accRow(int i) { float[] r = accRight(); return new float[]{r[0] + 10 * s, r[1] + 40 * s + i * 34 * s, r[2] - 20 * s, 30 * s}; }

    private void smallBtn(DrawContext ctx, float[] r, String label, String key, boolean primary) {
        float h = animate(key, inside(r), 12);
        if (primary) Draw.round(ctx, r[0], r[1], r[2], r[3], 6 * s, Draw.lerpColor(0xFFE8EAF2, 0xFFFFFFFF, h));
        else glass(ctx, r[0], r[1], r[2], r[3], 6 * s, h);
        Fonts.Atlas f = font(11);
        Draw.text(ctx, f, label, r[0] + r[2] / 2 - f.width(label) / 2f, r[1] + r[3] / 2 - f.lineHeight / 2f, primary ? 0xFF0B0C10 : WHITE);
    }

    private void accountsView(DrawContext ctx) {
        float[] l = accLeft(), r = accRight();
        Fonts.Atlas title = font(14), f = font(11), sm = font(9);
        glass(ctx, l[0], l[1], l[2], l[3], 10 * s, 0);
        String name = MinecraftClient.getInstance().getSession().getUsername();
        Draw.face(ctx, skinOf(name), l[0] + 24 * s, l[1] + 26 * s, 13 * s);
        Draw.text(ctx, f, name, l[0] + 44 * s, l[1] + 16 * s, WHITE);
        Draw.text(ctx, sm, "текущий аккаунт", l[0] + 44 * s, l[1] + 16 * s + f.lineHeight, GREY);
        Draw.text(ctx, sm, "Новый офлайн-ник", l[0] + 10 * s, l[1] + 56 * s, GREY);
        float[] fl = accField();
        Draw.round(ctx, fl[0], fl[1], fl[2], fl[3], 6 * s, 0x90000000);
        Draw.outline(ctx, fl[0], fl[1], fl[2], fl[3], 6 * s, Math.max(1f, 0.8f * s), Draw.alpha(accent(), 0.6f), Draw.alpha(accent(), 0.3f));
        String shown = input.isEmpty() ? "Ник..." : input + (System.currentTimeMillis() / 500 % 2 == 0 ? "|" : "");
        Draw.text(ctx, f, shown, fl[0] + 8 * s, fl[1] + fl[3] / 2 - f.lineHeight / 2f, input.isEmpty() ? GREY : WHITE);
        smallBtn(ctx, accAdd(), "Добавить", "add", true);
        smallBtn(ctx, accMain(), "Основной аккаунт", "main", false);
        smallBtn(ctx, accBack(), "Назад", "back", false);

        glass(ctx, r[0], r[1], r[2], r[3], 10 * s, 0);
        Draw.text(ctx, title, "Аккаунты", r[0] + 12 * s, r[1] + 12 * s, WHITE);
        String hint = "ЛКМ - войти, ПКМ - удалить";
        Draw.text(ctx, sm, hint, r[0] + r[2] - 12 * s - sm.width(hint), r[1] + 12 * s + (title.lineHeight - sm.lineHeight) / 2f, GREY);
        List<String> names = Accounts.names();
        if (names.isEmpty()) Draw.text(ctx, f, "Пока пусто - добавьте ник слева", r[0] + 12 * s, r[1] + 48 * s, GREY);
        for (int i = 0; i < names.size() && i < 5; i++) {
            float[] row = accRow(i);
            String n = names.get(i);
            boolean cur = n.equals(name);
            float h = animate("acc" + i, inside(row), 12);
            Draw.round(ctx, row[0], row[1], row[2], row[3], 6 * s, Draw.alpha(cur ? accent() : 0xFFFFFFFF, cur ? 0.18f : 0.04f + 0.06f * h));
            Draw.face(ctx, skinOf(n), row[0] + 16 * s, row[1] + row[3] / 2, 9 * s);
            Draw.text(ctx, f, n, row[0] + 32 * s, row[1] + row[3] / 2 - f.lineHeight / 2f, WHITE);
            if (cur) {
                String tag = "в игре";
                Draw.text(ctx, sm, tag, row[0] + row[2] - 10 * s - sm.width(tag), row[1] + row[3] / 2 - sm.lineHeight / 2f, accent());
            }
        }
    }

    // ================= ввод =================
    private void unlock() {
        if (unlocked) return;
        unlocked = true;
        unlockedOnce = true;
        DOLL.drop(); // появляется, падая сверху
    }

    private void go(View v) {
        if (view == target) target = v;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click$, boolean doubled$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        layout(mouseX, mouseY);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!unlocked) {
            unlock();
            return true;
        }
        if (unlockK < 0.7f || view != target) return true;
        if (button == 0 && inside(accountChip())) {
            go(view == View.ACCOUNTS ? View.MAIN : View.ACCOUNTS);
            return true;
        }
        if (button == 0 && inside(corner(0))) {
            Modules.MENU.get("back").set((bgStyle() + 1) % 7);
            Config.save();
            return true;
        }
        if (view == View.MAIN && DOLL.press(mx, my, button)) return true;
        if (inside(vanillaButton()) && button == 0) {
            vanilla = true;
            mc.setScreen(new TitleScreen());
            return true;
        }
        switch (view) {
            case MAIN -> {
                if (button != 0) return true;
                for (int i = 0; i < BIG.length; i++) if (inside(big(i))) {
                    if (i == 0) mc.setScreen(new SelectWorldScreen(this));
                    else if (i == 1) mc.setScreen(new MultiplayerScreen(this));
                    else if (i == 2) mc.setScreen(new CosmeticsScreen());
                    else if (i == 3) go(View.ACCOUNTS);
                    else mc.setScreen(new SetupScreen());
                    return true;
                }
                if (inside(small(0))) mc.setScreen(new OptionsScreen(this, mc.options));
                else if (inside(small(1))) mc.setScreen(new net.minecraft.client.gui.screen.option.LanguageOptionsScreen(this, mc.options, mc.getLanguageManager()));
                else if (inside(small(2))) net.minecraft.util.Util.getOperatingSystem().open(
                        net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("mods").toFile());
                else if (inside(small(3))) {
                    vanilla = true;
                    mc.setScreen(new TitleScreen());
                } else if (inside(small(4))) mc.scheduleStop();
            }
            case ACCOUNTS -> {
                if (button == 0 && inside(accAdd())) submit();
                else if (button == 0 && inside(accMain())) Accounts.restore();
                else if (button == 0 && inside(accBack())) go(View.MAIN);
                else {
                    List<String> names = Accounts.names();
                    for (int i = 0; i < names.size() && i < 5; i++) if (inside(accRow(i))) {
                        if (button == 0) Accounts.use(names.get(i));
                        else if (button == 1) Accounts.remove(names.get(i));
                        return true;
                    }
                }
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        DOLL.release();
        return true;
    }

    @Override
    public void removed() {
        super.removed();
        DOLL.stop();
    }

    private void submit() {
        if (!Accounts.valid(input)) return;
        Accounts.add(input);
        Accounts.use(input);
        input = "";
    }

    // если включена русская или украинская раскладка, берём латинскую букву с той же клавиши
    private static final String CYRILLIC = "йцукенгшщзфывапролдячсмитьіы";
    private static final String LATIN = "qwertyuiopasdfghjklzxcvbnmss";

    private static char latin(char c) {
        int i = CYRILLIC.indexOf(Character.toLowerCase(c));
        if (i < 0) return c;
        char l = LATIN.charAt(i);
        return Character.isUpperCase(c) ? Character.toUpperCase(l) : l;
    }

    private void type(char c) {
        c = latin(c);
        boolean ok = c == '_' || c < 128 && Character.isLetterOrDigit(c);
        if (ok && input.length() < 16) input += c;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input$) {
        char chr = (char) input$.codepoint();
        int modifiers = input$.modifiers();
        if (view != View.ACCOUNTS) return false;
        type(chr);
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input$) {
        int keyCode = input$.key(), scanCode = input$.scancode(), modifiers = input$.modifiers();
        if (!unlocked) {
            unlock();
            return true;
        }
        if (keyCode == 256 && view != View.MAIN) { // Esc - назад
            go(View.MAIN);
            return true;
        }
        if (view == View.ACCOUNTS) {
            if (input$.isPaste()) {
                for (char c : MinecraftClient.getInstance().keyboard.getClipboard().toCharArray()) type(c);
                return true;
            }
            if (keyCode == 259) {
                if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
                return true;
            }
            if (keyCode == 257 || keyCode == 335) {
                submit();
                return true;
            }
        }
        return super.keyPressed(input$);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    /** Для автоматических скриншотов. */
    static MenuDoll doll() { return DOLL; }

    /** Для автоматических скриншотов. */
    public void debug(boolean unlock, int v) {
        if (unlock) {
            unlocked = true;
            unlockK = 1;
            zoom = 1;
        }
        view = target = View.values()[v];
        viewK = 1;
    }

    // =====================================================================
    /** Поверх шейдера - только затемнение низа и краёв, чтобы кнопки читались. */
    public static final class Backgrounds {
        public static void draw(DrawContext ctx, float w, float h) {
            Draw.gradient(ctx, -20, h * 0.5f, w + 40, h * 0.5f + 20, 0, 0x00000000, 0x80000000);
            vignette(ctx, w, h, 0.55f);
        }

        /** Виньетка: тёмные края экрана. */
        private static void vignette(DrawContext ctx, float w, float h, float k) {
            int steps = 24;
            float band = w * 0.22f;
            for (int i = 0; i < steps; i++) {
                float u = 1 - i / (float) steps;
                int c = Draw.alpha(0xFF000000, k * 0.11f * u * u);
                Draw.round(ctx, -20 + i * band / steps, -20, band / steps + 1, h + 40, 0, c);
                Draw.round(ctx, w + 20 - (i + 1) * band / steps, -20, band / steps + 1, h + 40, 0, c);
            }
            Draw.gradient(ctx, -20, -20, w + 40, h * 0.2f, 0, Draw.alpha(0xFF000000, k * 0.6f), 0x00000000);
            Draw.gradient(ctx, -20, h * 0.82f, w + 40, h * 0.18f + 20, 0, 0x00000000, Draw.alpha(0xFF000000, k * 0.7f));
        }
    }
}
