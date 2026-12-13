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
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Главное меню: живой фон на шейдере неба, экран блокировки с часами ("нажмите любую клавишу"),
 * затем кнопки и экран аккаунтов. Шейдер фона выбирается кнопкой "Фон".
 */
public class MainMenu extends Screen {
    public static final String[] BGS = {"Световые волны", "Каустика", "Облака", "Матрица", "Звёздное поле", "Тьма"};
    private static final String[] BIG = {"Одиночная игра", "Сетевая игра", "Аккаунты"};
    private static final String[] SMALL = {"Выход", "Фон", "Настройки"};
    private static final int WHITE = 0xFFF5F6FA, GREY = 0xFF8C90A0;

    /** Открыт ли обычный экран Minecraft (кнопка "Vanilla"). */
    public static boolean vanilla;
    /** Меню уже разблокировано в этом запуске - при возврате из миров экран блокировки не показываем. */
    private static boolean unlockedOnce;

    private enum View { MAIN, ACCOUNTS, THEMES }

    private View view = View.MAIN, target = View.MAIN;
    private float viewK = 1f; // 1 - текущий экран виден полностью
    private boolean unlocked = unlockedOnce;
    private float unlockK = unlockedOnce ? 1f : 0f, zoom = unlockedOnce ? 1f : 1.08f;
    private final Map<String, Float> anim = new HashMap<>();
    private String input = "";
    private float s, mx, my, pw, ph, dt;
    private long last = System.nanoTime();
    private final long start = System.nanoTime();

    public MainMenu() {
        super(Text.literal("Over Visuals"));
    }

    public static int bg() { return Math.max(0, Math.min(BGS.length - 1, Modules.MENU.i("mbg"))); }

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

    /** Верх блока кнопок (с подъёмом при появлении). */
    private float menuTop() { return ph / 2f - 4 * s + (1 - ease(unlockK)) * 50 * s; }

    private float[] big(int i) {
        float w = 210 * s, h = 34 * s;
        return new float[]{pw / 2f - w / 2, menuTop() + i * (h + 7 * s), w, h};
    }

    private float[] small(int i) {
        float w = 210 * s, gap = 7 * s, bw = (w - 2 * gap) / 3, h = 34 * s;
        return new float[]{pw / 2f - w / 2 + i * (bw + gap), menuTop() + 3 * (34 * s + 7 * s), bw, h};
    }

    private float[] vanillaButton() { return new float[]{pw - 92 * s, 12 * s, 80 * s, 24 * s}; }

    // ================= цвета =================
    private int accent() { return 0xFFB9C2FF; }

    private int panel() { return 0xC4111420; }

    private int border() { return 0xFF262B3A; }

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
        // фон - шейдер неба (как в Skybox), камера медленно плывёт
        dev.overvisuals.visual.SkyShader.menu(bg(), Modules.SKYBOX.color());
        Draw.begin(ctx);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pw / 2, ph / 2);
        ctx.getMatrices().scale(zoom, zoom);
        ctx.getMatrices().translate(-pw / 2, -ph / 2);
        Backgrounds.draw(ctx, pw, ph);
        ctx.getMatrices().popMatrix();

        // экран блокировки
        float lockA = 1 - Math.min(1f, unlockK * 3f);
        if (lockA > 0.01f) {
            Draw.fade = lockA;
            clock(ctx, ph / 2f - 120 * s);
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
            vanillaBtn(ctx);
            status(ctx);
            Draw.fade = a * ease(viewK);
            switch (view) {
                case MAIN -> mainView(ctx, t);
                case ACCOUNTS -> accountsView(ctx);
                case THEMES -> themesView(ctx, t);
            }
        }
        Draw.fade = 1f;
        Fonts.Atlas tiny = font(8);
        String copy = "Over Visuals  -  Minecraft " + net.minecraft.SharedConstants.getGameVersion().name();
        Draw.text(ctx, tiny, copy, pw / 2 - tiny.width(copy) / 2f, ph - tiny.lineHeight - 6 * s, 0x60FFFFFF);
        Draw.fade = base;
        Draw.end(ctx);
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("ru"));

    private void clock(DrawContext ctx, float y) {
        LocalDateTime now = LocalDateTime.now();
        String time = String.format("%02d:%02d", now.getHour(), now.getMinute());
        Fonts.Atlas big = Fonts.get(64);
        float k = 74 * s / big.lineHeight;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(pw / 2, y);
        ctx.getMatrices().scale(k, k);
        Draw.text(ctx, big, time, -big.width(time) / 2f, 0, WHITE);
        ctx.getMatrices().popMatrix();
        String date = now.format(DATE);
        date = Character.toUpperCase(date.charAt(0)) + date.substring(1);
        Fonts.Atlas f = font(12);
        Draw.text(ctx, f, date, pw / 2 - f.width(date) / 2f, y + 74 * s + 6 * s, Draw.alpha(WHITE, 0.75f));
    }

    private void glass(DrawContext ctx, float x, float y, float w, float h, float r, float hover) {
        if (Theme.glass()) {
            Theme.glassButton(ctx, x, y, w, h, r, s, hover);
            return;
        }
        Draw.round(ctx, x, y, w, h, r, Draw.lerpColor(panel(), Draw.alpha(Draw.lerpColor(panel(), 0xFF3A4060, 0.35f), 0.9f), hover));
        Draw.outline(ctx, x, y, w, h, r, Math.max(1f, 0.8f * s), Draw.lerpColor(border(), accent(), hover * 0.6f),
                Draw.lerpColor(border(), accent(), hover * 0.3f));
    }

    private void mainView(DrawContext ctx, float t) {
        float a = Draw.fade;
        float top = menuTop();
        Draw.fade = a * ease(unlockK);
        clock(ctx, top - 128 * s);
        Fonts.Atlas f = font(13);
        for (int i = 0; i < 6; i++) {
            float delay = i * 0.1f;
            float k = ease((unlockK - 0.2f - delay) / 0.6f);
            if (k <= 0.01f) continue;
            float[] r = i < 3 ? big(i) : small(i - 3);
            boolean hov = inside(r) && unlockK >= 1 && view == target;
            float h = animate("b" + i, hov, 12);
            float sc = 1 + 0.05f * h;
            float w = r[2] * sc, hh = r[3] * sc, x = r[0] + (r[2] - w) / 2, y = r[1] + (r[3] - hh) / 2 + (1 - k) * 18 * s;
            Draw.fade = a * k;
            boolean exit = i == 3;
            glass(ctx, x, y, w, hh, 8 * s, h);
            if (exit && h > 0.01f) Draw.round(ctx, x, y, w, hh, 8 * s, Draw.alpha(0xFFE0484E, 0.28f * h));
            int col = exit ? Draw.lerpColor(WHITE, 0xFFFF8A8E, h) : WHITE;
            float cy = y + hh / 2;
            if (i < 3) {
                icon(ctx, i, x + 22 * s, cy, 7 * s, col);
                Draw.text(ctx, f, BIG[i], x + w / 2 - f.width(BIG[i]) / 2f, cy - f.lineHeight / 2f, col);
            } else {
                icon(ctx, i, x + w / 2, cy, 7.5f * s, col);
            }
            if (hov && i >= 3) { // подпись маленькой кнопки
                Fonts.Atlas tf = font(10);
                String tip = SMALL[i - 3];
                Draw.text(ctx, tf, tip, x + w / 2 - tf.width(tip) / 2f, y + hh + 6 * s, Draw.alpha(WHITE, 0.7f * h));
            }
        }
        Draw.fade = a;
    }

    /** Простые иконки кнопок. */
    private void icon(DrawContext ctx, int i, float cx, float cy, float r, int col) {
        float lw = Math.max(1.2f, 1.6f * s);
        switch (i) {
            case 0 -> { // человек
                Draw.circle(ctx, cx, cy - r * 0.45f, r * 0.38f, col);
                Draw.arc(ctx, cx, cy + r * 0.75f, r * 0.7f, lw, Math.PI, Math.PI, col);
            }
            case 1 -> { // двое
                Draw.circle(ctx, cx - r * 0.35f, cy - r * 0.4f, r * 0.32f, col);
                Draw.circle(ctx, cx + r * 0.45f, cy - r * 0.5f, r * 0.27f, Draw.alpha(col, 0.7f));
                Draw.arc(ctx, cx - r * 0.35f, cy + r * 0.75f, r * 0.6f, lw, Math.PI, Math.PI, col);
                Draw.arc(ctx, cx + r * 0.5f, cy + r * 0.6f, r * 0.5f, lw, Math.PI * 1.2, Math.PI * 0.8, Draw.alpha(col, 0.7f));
            }
            case 2 -> { // карточка
                Draw.outline(ctx, cx - r, cy - r * 0.7f, r * 2, r * 1.4f, r * 0.25f, lw, col, col);
                Draw.circle(ctx, cx - r * 0.4f, cy - r * 0.1f, r * 0.28f, col);
                Draw.line(ctx, cx + r * 0.1f, cy - r * 0.2f, cx + r * 0.65f, cy - r * 0.2f, lw, col);
                Draw.line(ctx, cx + r * 0.1f, cy + r * 0.2f, cx + r * 0.5f, cy + r * 0.2f, lw, col);
            }
            case 3 -> { // выключение
                Draw.arc(ctx, cx, cy + r * 0.1f, r * 0.8f, lw, -Math.PI / 2 + 0.7, Math.PI * 2 - 1.4, col);
                Draw.line(ctx, cx, cy - r, cx, cy - r * 0.05f, lw, col);
            }
            case 4 -> { // фон: палитра
                Draw.arc(ctx, cx, cy, r * 0.8f, lw, 0, Math.PI * 2, col);
                Draw.circle(ctx, cx - r * 0.3f, cy - r * 0.25f, r * 0.17f, 0xFFFF6B6B);
                Draw.circle(ctx, cx + r * 0.25f, cy - r * 0.3f, r * 0.17f, 0xFF6BCBFF);
                Draw.circle(ctx, cx + r * 0.3f, cy + r * 0.2f, r * 0.17f, 0xFF9BE15D);
            }
            default -> { // шестерёнка
                for (int k = 0; k < 8; k++) {
                    double a = Math.PI / 4 * k;
                    Draw.line(ctx, cx + (float) Math.cos(a) * r * 0.55f, cy + (float) Math.sin(a) * r * 0.55f,
                            cx + (float) Math.cos(a) * r * 0.95f, cy + (float) Math.sin(a) * r * 0.95f, lw * 1.5f, col);
                }
                Draw.arc(ctx, cx, cy, r * 0.55f, lw, 0, Math.PI * 2, col);
            }
        }
    }

    private void vanillaBtn(DrawContext ctx) {
        float[] r = vanillaButton();
        float h = animate("van", inside(r), 12);
        glass(ctx, r[0], r[1], r[2], r[3], 6 * s, h);
        Fonts.Atlas f = font(10);
        Draw.text(ctx, f, "Vanilla", r[0] + 10 * s, r[1] + r[3] / 2 - f.lineHeight / 2f, WHITE);
        float cx = r[0] + r[2] - 14 * s, cy = r[1] + r[3] / 2;
        Draw.line(ctx, cx - 4 * s, cy, cx + 4 * s, cy, 1.4f * s, Draw.alpha(WHITE, 0.8f));
        Draw.line(ctx, cx + 1 * s, cy - 3 * s, cx + 4 * s, cy, 1.4f * s, Draw.alpha(WHITE, 0.8f));
        Draw.line(ctx, cx + 1 * s, cy + 3 * s, cx + 4 * s, cy, 1.4f * s, Draw.alpha(WHITE, 0.8f));
    }

    private static Identifier skinOf(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (name.equals(mc.getSession().getUsername())) {
            try {
                return dev.overvisuals.Compat.skin(mc.getGameProfile());
            } catch (Exception ignored) { }
        }
        return dev.overvisuals.Compat.skin(Uuids.getOfflinePlayerUuid(name));
    }

    private void status(DrawContext ctx) {
        String name = MinecraftClient.getInstance().getSession().getUsername();
        Fonts.Atlas f = font(11), sm = font(9);
        String sub = "Over Visuals  /  фон: " + BGS[bg()];
        float w = Math.max(f.width(name), sm.width(sub)) + 48 * s, h = 34 * s, x = 12 * s, y = ph - h - 12 * s;
        glass(ctx, x, y, w, h, 7 * s, 0);
        Draw.face(ctx, skinOf(name), x + 18 * s, y + h / 2, 11 * s);
        Draw.circle(ctx, x + 26 * s, y + h / 2 + 8 * s, 3.2f * s, 0xFF35E58A);
        Draw.text(ctx, f, name, x + 36 * s, y + 6 * s, WHITE);
        Draw.text(ctx, sm, sub, x + 36 * s, y + 6 * s + f.lineHeight, GREY);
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

    // ---------- выбор фона ----------
    private float[] themeCard(int i) {
        float w = 150 * s, h = 92 * s, gap = 12 * s, total = 3 * w + 2 * gap;
        return new float[]{pw / 2 - total / 2 + (i % 3) * (w + gap), ph / 2 - h - gap / 2 - 10 * s + (i / 3) * (h + gap), w, h};
    }

    /** Цвета мини-превью шейдера: верх, низ, пятно. */
    private static final int[][] PREVIEW = {
            {0xFF1A1240, 0xFF05040E, 0xFF9A6BFF}, {0xFF0B2A40, 0xFF03101A, 0xFF5FD8FF}, {0xFF5A6E8E, 0xFF2A3246, 0xFFEAF0FF},
            {0xFF04140A, 0xFF010603, 0xFF3BFF7A}, {0xFF0A0C22, 0xFF020208, 0xFFFFFFFF}, {0xFF0A0A0E, 0xFF000000, 0xFF5A4A7A}};

    private void themesView(DrawContext ctx, float t) {
        Fonts.Atlas title = font(18), f = font(12);
        String tt = "Фон меню";
        Draw.text(ctx, title, tt, pw / 2 - title.width(tt) / 2f, themeCard(0)[1] - 44 * s, WHITE);
        for (int i = 0; i < BGS.length; i++) {
            float[] r = themeCard(i);
            boolean on = bg() == i;
            float h = animate("th" + i, inside(r), 12);
            float y = r[1] - h * 4 * s;
            int[] g = PREVIEW[i];
            Draw.gradient(ctx, r[0], y, r[2], r[3], 10 * s, g[0], g[1]);
            float cx = r[0] + r[2] / 2, cy = y + r[3] * 0.38f;
            for (int k = 0; k < 3; k++) {
                float ph2 = t * (0.6f + k * 0.25f) + k * 2.1f + i;
                Draw.circle(ctx, cx + (float) Math.sin(ph2) * 34 * s, cy + (float) Math.cos(ph2 * 0.8f) * 10 * s, (14 - k * 3) * s, Draw.alpha(g[2], 0.22f - k * 0.05f));
            }
            Draw.round(ctx, r[0], y + r[3] - 28 * s, r[2], 28 * s, 10 * s, 0x90000000);
            Draw.text(ctx, f, BGS[i], r[0] + 12 * s, y + r[3] - 14 * s - f.lineHeight / 2f, WHITE);
            if (on) {
                Draw.outline(ctx, r[0] - 3 * s, y - 3 * s, r[2] + 6 * s, r[3] + 6 * s, 12 * s, 2 * s, WHITE, WHITE);
                Draw.circle(ctx, r[0] + r[2] - 16 * s, y + r[3] - 14 * s, 6 * s, WHITE);
                Draw.line(ctx, r[0] + r[2] - 19 * s, y + r[3] - 14 * s, r[0] + r[2] - 16.5f * s, y + r[3] - 11.5f * s, 1.5f * s, 0xFF0B0C10);
                Draw.line(ctx, r[0] + r[2] - 16.5f * s, y + r[3] - 11.5f * s, r[0] + r[2] - 12.5f * s, y + r[3] - 16.5f * s, 1.5f * s, 0xFF0B0C10);
            } else Draw.outline(ctx, r[0], y, r[2], r[3], 10 * s, Math.max(1f, s), Draw.alpha(WHITE, 0.15f + 0.35f * h), Draw.alpha(WHITE, 0.08f));
        }
        float[] back = themeBack();
        smallBtn(ctx, back, "Готово", "thback", true);
    }

    private float[] themeBack() { float[] c = themeCard(3); return new float[]{pw / 2 - 60 * s, c[1] + c[3] + 22 * s, 120 * s, 28 * s}; }

    // ================= ввод =================
    private void unlock() {
        if (unlocked) return;
        unlocked = true;
        unlockedOnce = true;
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
        if (inside(vanillaButton()) && button == 0) {
            vanilla = true;
            mc.setScreen(new TitleScreen());
            return true;
        }
        switch (view) {
            case MAIN -> {
                if (button != 0) return true;
                for (int i = 0; i < 3; i++) if (inside(big(i))) {
                    if (i == 0) mc.setScreen(new SelectWorldScreen(this));
                    else if (i == 1) mc.setScreen(new MultiplayerScreen(this));
                    else go(View.ACCOUNTS);
                    return true;
                }
                if (inside(small(0))) mc.scheduleStop();
                else if (inside(small(1))) go(View.THEMES);
                else if (inside(small(2))) mc.setScreen(new OptionsScreen(this, mc.options));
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
            case THEMES -> {
                for (int i = 0; i < BGS.length; i++) if (inside(themeCard(i)) && button == 0) {
                    Modules.MENU.get("mbg").value = i;
                    Config.save();
                    return true;
                }
                if (inside(themeBack())) go(View.MAIN);
            }
        }
        return true;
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
