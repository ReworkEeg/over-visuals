package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;
import net.minecraft.client.gui.DrawContext;

/** Общие кнопки и цвета для главного меню, меню паузы и окна подтверждения выхода (графит + цвет Over). */
public final class OverUi {
    private OverUi() { }

    public static final int BG = 0xFF0E0E10, BTN = 0xFF18181B, BTN_H = 0xFF27272C, DIM = 0xFF6E6E78, TEXT = 0xFFF2F2F5,
            SOFT = 0xFFDCDCE2, RED = 0xFFF35242;

    /** Тихий щелчок интерфейса (если в настройках меню включены звуки). */
    public static void sound(float pitch, float volume) {
        try {
            if (!Modules.MENU.on("sounds")) return;
            dev.overvisuals.visual.Sounds.vanilla("ui.button.click", pitch, volume);
        } catch (Exception ignored) { }
    }

    /** Цвет Over: цвет акцента меню, а если он серый - светлое серебро. */
    public static int accent() {
        return Modules.MENU.f("sat") > 8 ? Theme.accent() | 0xFF000000 : 0xFFE9E9EE;
    }

    public static int mix(int a, int b, float t) { return Draw.lerpColor(a, b, Math.max(0, Math.min(1, t))); }

    public static boolean in(float mx, float my, float x, float y, float w, float h) { return mx >= x && my >= y && mx <= x + w && my <= y + h; }

    /** Большая кнопка с иконкой и текстом по центру. kind: 0 обычная, 1 акцентная, 2 красная. */
    public static void button(DrawContext ctx, float x, float y, float w, float h, float u, String label, String icon, int kind, float hover) {
        int bg, fg;
        if (kind == 1) {
            bg = Draw.alpha(accent(), 0.20f + 0.12f * hover);
            fg = accent();
        } else if (kind == 2) {
            bg = mix(BTN, Draw.alpha(RED, 0.4f), hover);
            fg = mix(DIM, RED, hover);
        } else {
            bg = mix(BTN, BTN_H, hover);
            fg = mix(0xFFA6A6AE, TEXT, hover);
        }
        Draw.round(ctx, x, y, w, h, 8 * u, bg);
        Fonts.Atlas f = Fonts.get(Math.max(6, Math.round(8 * u)));
        float iw = icon != null ? 8 * u + 6 * u : 0, tw = f.width(label) + iw, tx = x + (w - tw) / 2f;
        if (icon != null) icon(ctx, icon, tx + 4 * u, y + h / 2f, 4 * u, fg, bg);
        Draw.text(ctx, f, label, tx + iw, y + (h - f.lineHeight) / 2f, fg);
    }

    /** Квадратная кнопка-иконка. */
    public static void iconButton(DrawContext ctx, float x, float y, float size, float u, String icon, boolean red, float hover) {
        int bg = red ? mix(BTN, Draw.alpha(RED, 0.4f), hover) : mix(BTN, BTN_H, hover);
        int fg = red ? mix(0xFFE87A6E, RED, hover) : mix(0xFFA6A6AE, TEXT, hover);
        Draw.round(ctx, x, y, size, size, Math.min(8 * u, size * 0.33f), bg);
        icon(ctx, icon, x + size / 2f, y + size / 2f, size * 0.22f, fg, bg);
    }

    /** Маленькая плашка с иконкой и текстом (высота 16 единиц). */
    public static float chip(DrawContext ctx, float x, float y, float u, String icon, String text, int bg, int fg) {
        Fonts.Atlas f = Fonts.get(Math.max(6, Math.round(6 * u)));
        float w = 4 * u + (icon != null ? 8 * u + 4 * u : 0) + f.width(text) + 4 * u, h = 16 * u;
        Draw.round(ctx, x, y, w, h, 6 * u, bg);
        float tx = x + 4 * u;
        if (icon != null) {
            icon(ctx, icon, tx + 4 * u, y + h / 2f, 3.6f * u, fg, bg);
            tx += 12 * u;
        }
        Draw.text(ctx, f, text, tx, y + (h - f.lineHeight) / 2f, fg);
        return w;
    }

    public static float chipWidth(float u, String icon, String text) {
        Fonts.Atlas f = Fonts.get(Math.max(6, Math.round(6 * u)));
        return 4 * u + (icon != null ? 12 * u : 0) + f.width(text) + 4 * u;
    }

    /** Простые векторные иконки, r - половина размера. */
    public static void icon(DrawContext ctx, String kind, float cx, float cy, float r, int col, int bg) {
        float lw = Math.max(1.2f, r * 0.22f);
        switch (kind) {
            case "person" -> {
                Draw.circle(ctx, cx, cy - r * 0.42f, r * 0.4f, col);
                Draw.round(ctx, cx - r * 0.78f, cy + r * 0.12f, r * 1.56f, r * 0.86f, r * 0.43f, col);
            }
            case "people" -> {
                Draw.circle(ctx, cx + r * 0.42f, cy - r * 0.5f, r * 0.3f, Draw.alpha(col, 0.6f));
                Draw.round(ctx, cx - r * 0.05f, cy + r * 0.02f, r * 1.05f, r * 0.72f, r * 0.36f, Draw.alpha(col, 0.6f));
                Draw.circle(ctx, cx - r * 0.3f, cy - r * 0.38f, r * 0.36f, col);
                Draw.round(ctx, cx - r, cy + r * 0.15f, r * 1.4f, r * 0.8f, r * 0.4f, col);
            }
            case "card" -> {
                Draw.round(ctx, cx - r, cy - r * 0.72f, r * 2, r * 1.44f, r * 0.3f, col);
                Draw.round(ctx, cx - r + lw, cy - r * 0.72f + lw, r * 2 - lw * 2, r * 1.44f - lw * 2, r * 0.2f, bg);
                Draw.circle(ctx, cx - r * 0.38f, cy - r * 0.08f, r * 0.26f, col);
                Draw.line(ctx, cx + r * 0.1f, cy - r * 0.2f, cx + r * 0.62f, cy - r * 0.2f, lw, col);
                Draw.line(ctx, cx + r * 0.1f, cy + r * 0.2f, cx + r * 0.45f, cy + r * 0.2f, lw, col);
            }
            case "power" -> {
                Draw.arc(ctx, cx, cy + r * 0.1f, r * 0.8f, lw, -Math.PI / 2 + 0.7, Math.PI * 2 - 1.4, col);
                Draw.line(ctx, cx, cy - r, cx, cy - r * 0.05f, lw, col);
            }
            case "globe" -> {
                Draw.arc(ctx, cx, cy, r * 0.9f, lw, 0, Math.PI * 2, col);
                Draw.line(ctx, cx - r * 0.9f, cy, cx + r * 0.9f, cy, lw * 0.85f, col);
                int n = 16;
                for (int side = -1; side <= 1; side += 2)
                    for (int i = 0; i < n; i++) {
                        double a = -Math.PI / 2 + Math.PI * i / n, b = -Math.PI / 2 + Math.PI * (i + 1) / n;
                        Draw.line(ctx, cx + side * (float) Math.cos(a) * r * 0.42f, cy + (float) Math.sin(a) * r * 0.9f,
                                cx + side * (float) Math.cos(b) * r * 0.42f, cy + (float) Math.sin(b) * r * 0.9f, lw * 0.85f, col);
                    }
            }
            case "folder" -> {
                Draw.round(ctx, cx - r, cy - r * 0.7f, r * 0.9f, r * 0.5f, r * 0.15f, col);
                Draw.round(ctx, cx - r, cy - r * 0.45f, r * 2, r * 1.2f, r * 0.2f, col);
            }
            case "back" -> {
                Draw.line(ctx, cx - r * 0.8f, cy, cx + r * 0.8f, cy, lw, col);
                Draw.line(ctx, cx - r * 0.8f, cy, cx - r * 0.25f, cy - r * 0.55f, lw, col);
                Draw.line(ctx, cx - r * 0.8f, cy, cx - r * 0.25f, cy + r * 0.55f, lw, col);
            }
            case "theme" -> {
                Draw.arc(ctx, cx, cy, r * 0.9f, lw, 0, Math.PI * 2, col);
                Draw.circle(ctx, cx - r * 0.35f, cy - r * 0.3f, r * 0.17f, col);
                Draw.circle(ctx, cx + r * 0.2f, cy - r * 0.42f, r * 0.17f, col);
                Draw.circle(ctx, cx + r * 0.45f, cy + r * 0.05f, r * 0.17f, col);
                Draw.circle(ctx, cx - r * 0.2f, cy + r * 0.4f, r * 0.22f, col);
            }
            case "clock" -> {
                Draw.arc(ctx, cx, cy, r * 0.9f, lw, 0, Math.PI * 2, col);
                Draw.line(ctx, cx, cy, cx, cy - r * 0.5f, lw, col);
                Draw.line(ctx, cx, cy, cx + r * 0.4f, cy + r * 0.2f, lw, col);
            }
            case "play" -> {
                for (int i = 0; i < 6; i++) {
                    float k = i / 6f;
                    Draw.line(ctx, cx - r * 0.5f, cy - r * 0.75f * (1 - k), cx - r * 0.5f + r * 1.3f * k, cy, lw, col);
                    Draw.line(ctx, cx - r * 0.5f, cy + r * 0.75f * (1 - k), cx - r * 0.5f + r * 1.3f * k, cy, lw, col);
                }
            }
            case "logo" -> Hud.logo(ctx, cx, cy, r, r / 9f, col);
            default -> ClickGui.icon(ctx, kind, cx, cy, r / 12f, col, bg);
        }
    }
}
