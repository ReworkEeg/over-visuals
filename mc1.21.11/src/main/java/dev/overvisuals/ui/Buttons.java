package dev.overvisuals.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.Map;
import java.util.WeakHashMap;

/** Свои кнопки и слайдеры вместо ванильных текстур: скруглённое тёмное стекло, плавная подсветка при наведении. */
public final class Buttons {
    private static final Map<ClickableWidget, Float> HOVER = new WeakHashMap<>();

    private static float hover(ClickableWidget w) {
        float to = w.active && (w.isHovered() || w.isSelected()) ? 1f : 0f;
        float v = HOVER.getOrDefault(w, to);
        v += (to - v) * 0.3f;
        if (Math.abs(to - v) < 0.01f) v = to;
        HOVER.put(w, v);
        return v;
    }

    private static float s() { return (float) MinecraftClient.getInstance().getWindow().getScaleFactor(); }

    private static void base(DrawContext ctx, ClickableWidget wd, float x, float y, float w, float h, float a, float hv) {
        float r = Math.min(h / 2f, 6 * s());
        int bg = wd.active ? Draw.lerpColor(0xC0141419, 0xE0262630, hv) : 0x700F0F12;
        float f = Draw.fade;
        Draw.fade = f * a;
        Draw.round(ctx, x, y, w, h, r, bg);
        Draw.outline(ctx, x, y, w, h, r, Math.max(1f, s() * 0.5f),
                Draw.alpha(0xFFFFFFFF, wd.active ? 0.10f + 0.18f * hv : 0.05f),
                Draw.alpha(0xFFFFFFFF, wd.active ? 0.04f + 0.08f * hv : 0.02f));
        Draw.fade = f;
    }

    public static void button(DrawContext ctx, ClickableWidget wd, int x, int y, int w, int h, int color) {
        float a = (color >>> 24) / 255f, hv = hover(wd), s = s();
        Draw.begin(ctx);
        base(ctx, wd, x * s, y * s, w * s, h * s, a, hv);
        Draw.end(ctx);
    }

    public static void track(DrawContext ctx, ClickableWidget wd, double value, int x, int y, int w, int h, int color) {
        float a = (color >>> 24) / 255f, hv = hover(wd), s = s();
        Draw.begin(ctx);
        base(ctx, wd, x * s, y * s, w * s, h * s, a, hv);
        // заполненная часть до ползунка
        float fw = (float) (4 + value * (w - 8)) * s;
        if (wd.active && fw > 2 * s) {
            float f = Draw.fade;
            Draw.fade = f * a;
            float r = Math.min(h / 2f, 6) * s - s;
            Draw.round(ctx, x * s + s, y * s + s, fw, h * s - 2 * s, r, Draw.alpha(OverUi.accent(), 0.28f + 0.12f * hv));
            Draw.fade = f;
        }
        Draw.end(ctx);
    }

    public static void handle(DrawContext ctx, ClickableWidget wd, int x, int y, int w, int h, int color) {
        float a = (color >>> 24) / 255f, hv = HOVER.getOrDefault(wd, 0f), s = s();
        Draw.begin(ctx);
        float f = Draw.fade;
        Draw.fade = f * a;
        float kw = 4 * s, kh = (h - 6) * s;
        Draw.round(ctx, (x + w / 2f) * s - kw / 2f, y * s + 3 * s, kw, kh, kw / 2f,
                wd.active ? Draw.lerpColor(0xE6D8D8DE, 0xFFFFFFFF, hv) : 0x80808088);
        Draw.fade = f;
        Draw.end(ctx);
    }

    public static void field(DrawContext ctx, ClickableWidget wd, int x, int y, int w, int h, int color) {
        float a = (color >>> 24) / 255f, hv = hover(wd), s = s();
        boolean foc = wd.isFocused();
        Draw.begin(ctx);
        float f = Draw.fade;
        Draw.fade = f * a;
        float r = Math.min(h / 2f, 6) * s;
        Draw.round(ctx, x * s, y * s, w * s, h * s, r, Draw.lerpColor(0xD00E0E12, 0xE0181820, hv));
        int oc = foc ? Draw.alpha(OverUi.accent(), 0.7f) : Draw.alpha(0xFFFFFFFF, 0.12f + 0.12f * hv);
        Draw.outline(ctx, x * s, y * s, w * s, h * s, r, Math.max(1f, s * 0.5f), oc, oc);
        Draw.fade = f;
        Draw.end(ctx);
    }
}
