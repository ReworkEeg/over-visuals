package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;
import net.minecraft.client.gui.DrawContext;

/**
 * Оформление меню и HUD: "Тёмный" (как раньше) или "Liquid Glass" - полупрозрачное стекло
 * с мягким бликом сверху, светлой кромкой и лёгким оттенком цвета акцента.
 */
public final class Theme {
    public static boolean glass() { return Modules.MENU.i("style") == 1; }

    /** Цвет акцента из настроек меню. */
    public static int accent() { return Modules.MENU.color(); }

    private static final int[] MENU = {0xFFF1F1F4, 0, 0xFFA585F5, 0xFF5C9DFF, 0xFF43D6E0, 0xFF55D68A, 0xFFFFB44D, 0xFFFF6B6B, 0xFFFF7EB8};

    /** Цвет меню и логотипа: чёрно-белый, цвет акцента или один из готовых. */
    public static int menu() {
        int i = Modules.MENU.i("mcolor");
        return i == 1 ? accent() | 0xFF000000 : MENU[Math.max(0, Math.min(MENU.length - 1, i))];
    }

    /** Меню без цвета: чёрно-белое. */
    public static boolean mono() {
        int c = menu(), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 14;
    }

    /** Цвет логотипа: белое стекло, а при цветном меню - стекло того же цвета. */
    public static int logo() { return mono() ? 0xFFFFFFFF : Draw.lerpColor(menu(), 0xFFFFFFFF, 0.12f) | 0xFF000000; }

    private static float glassAlpha() { return Modules.MENU.f("glass") / 100f; }

    /** Фон окна меню. */
    public static int bg() { return glass() ? Draw.alpha(0xFF16181E, 0.35f + glassAlpha() * 0.6f) : 0xF20B0B0C; }

    public static int card() { return glass() ? 0x1CFFFFFF : 0xFF17171A; }

    public static int hover() { return glass() ? 0x30FFFFFF : 0xFF222226; }

    public static int dark() { return glass() ? 0x40FFFFFF : 0xFF35353A; }

    public static int border() { return glass() ? 0x55FFFFFF : 0xFF2C2C31; }

    /** Окно меню (ClickGui, панель настроек). */
    public static void window(DrawContext ctx, float x, float y, float w, float h, float r, float s) {
        if (!glass()) {
            Draw.round(ctx, x - s, y - s, w + 2 * s, h + 2 * s, r + s, 0xFF2C2C31);
            Draw.round(ctx, x, y, w, h, r, 0xF20B0B0C);
            return;
        }
        glassPanel(ctx, x, y, w, h, r, s, 1f, 0.14f + glassAlpha() * 0.44f);
    }

    /** Вид панелей HUD: 0 обычный, 1 Liquid Glass, 2 неон, 3 минимал. */
    public static int hudPanel() { return Modules.MENU.i("hudpanel"); }

    /** Панель HUD с прозрачностью a. */
    public static void panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, float a) {
        switch (hudPanel()) {
            case 1 -> { // настоящее жидкое стекло: прозрачнее меню, чтобы сквозь панель было видно мир
                glassPanel(ctx, x, y, w, h, r, s, a, (0.16f + glassAlpha() * 0.42f) * a);
                return;
            }
            case 2 -> { // неон: тёмное стекло, светящаяся кромка цвета акцента
                int ac = accent();
                for (int i = 3; i >= 1; i--) {
                    float e = i * 2.2f * s;
                    Draw.round(ctx, x - e, y - e, w + e * 2, h + e * 2, r + e, Draw.alpha(ac, a * 0.07f * (4 - i) / 3f));
                }
                Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF0B0B10, a * 0.86f));
                Draw.gradient(ctx, x, y, w, h, r, Draw.alpha(ac, a * 0.10f), Draw.alpha(ac, 0f));
                Draw.outline(ctx, x, y, w, h, r, Math.max(1f, s * 0.9f), Draw.alpha(ac, a * 0.95f), Draw.alpha(ac, a * 0.45f));
                return;
            }
            case 3 -> { // минимал: одна плоская полупрозрачная плашка - самый быстрый вид
                Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF000000, a * 0.55f));
                return;
            }
            default -> { }
        }
        if (QuickHud.on()) {
            QuickHud.panel(ctx, x, y, w, h, r, s, a);
            return;
        }
        // мягкая тень
        for (int i = 3; i >= 1; i--) {
            float e = i * 3.5f * s;
            Draw.round(ctx, x - e, y - e + 3 * s, w + e * 2, h + e * 2, r + e, Draw.alpha(0xFF000000, a * 0.07f));
        }
        // фон: нейтральный градиент сверху вниз (без цветной подсветки)
        Draw.gradient(ctx, x, y, w, h, r, Draw.alpha(0xFF17171C, a), Draw.alpha(0xFF0A0A0D, a));
        // обводка: светлее сверху и почти невидимая снизу
        Draw.outline(ctx, x, y, w, h, r, Math.max(1f, s), Draw.alpha(0xFF34343C, a * 0.95f),
                Draw.alpha(0xFF1C1C22, a * 0.8f));
        // стеклянный блик в верхней части
        Draw.gradient(ctx, x + s, y + s, w - 2 * s, Math.min(h - 2 * s, Math.max(r * 2, h * 0.5f)), Math.max(0.5f, r - s),
                Draw.alpha(0xFFFFFFFF, a * 0.06f), Draw.alpha(0xFFFFFFFF, 0f));
    }

    /**
     * Стеклянная кнопка/плашка (главное меню и т.п.): настоящее жидкое стекло с подсветкой при наведении.
     * @param hover 0..1
     */
    public static void glassButton(DrawContext ctx, float x, float y, float w, float h, float r, float s, float hover) {
        int tint = Draw.alpha(Draw.lerpColor(0xFF161A22, accent(), 0.15f + hover * 0.2f), 0.22f + glassAlpha() * 0.25f - hover * 0.08f);
        if (LiquidGlass.available() && LiquidGlass.panel(ctx, x, y, w, h, r, s, tint, 1f)) {
            if (hover > 0.01f) Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFFFFFFFF, 0.06f * hover));
            return;
        }
        glassPanel(ctx, x, y, w, h, r, s, 1f, 0.35f + glassAlpha() * 0.5f);
    }

    private static void glassPanel(DrawContext ctx, float x, float y, float w, float h, float r, float s, float a, float fill) {
        // мягкая тень под стеклом
        for (int i = 3; i >= 1; i--) {
            float e = i * 3 * s;
            Draw.round(ctx, x - e, y - e + 3 * s, w + e * 2, h + e * 2, r + e, Draw.alpha(0xFF000000, a * 0.05f));
        }
        // настоящее жидкое стекло: преломление того, что под панелью
        int lgTint = Draw.alpha(Draw.lerpColor(0xFF10131A, accent(), 0.10f), Math.min(0.8f, fill));
        if (LiquidGlass.available() && LiquidGlass.panel(ctx, x, y, w, h, r, s, lgTint, a)) return;
        // тело стекла с лёгким оттенком акцента снизу
        int tint = Draw.lerpColor(0xFF1A1D24, accent(), 0.18f);
        Draw.gradient(ctx, x, y, w, h, r, Draw.alpha(0xFF262A33, fill), Draw.alpha(tint, fill));
        // блик сверху: светлая полоса, плавно уходящая в прозрачность
        Draw.gradient(ctx, x + s, y + s, w - 2 * s, Math.max(r * 2, h * 0.5f), Math.max(0.5f, r - s),
                Draw.alpha(0xFFFFFFFF, a * 0.16f), Draw.alpha(0xFFFFFFFF, 0f));
        // светлая кромка: ярче сверху, почти исчезает снизу
        Draw.outline(ctx, x, y, w, h, r, Math.max(1f, s), Draw.alpha(0xFFFFFFFF, a * 0.5f), Draw.alpha(0xFFFFFFFF, a * 0.1f));
    }
}
