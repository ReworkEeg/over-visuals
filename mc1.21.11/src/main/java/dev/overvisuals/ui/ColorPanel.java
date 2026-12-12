package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Setting;
import net.minecraft.client.gui.DrawContext;

import java.util.HashMap;
import java.util.Map;

/**
 * Панель выбора цвета прямо в меню, справа от настроек функции. Её можно перетаскивать за заголовок.
 * Готовые цвета-квадратики (белый, серые, чёрный, цвета) и своя палитра: квадрат насыщенность/яркость + полоса оттенка.
 */
public final class ColorPanel {
    public static final int[] PRESETS = {
            0xFFFFFF, 0xD6D6D6, 0xA3A3A3, 0x6E6E6E, 0x3A3A3A, 0x000000,
            0xFF3B30, 0xFF6B6B, 0xB71C1C, 0x5C0F0F, 0xFF9500, 0xFFB86B,
            0xFFD60A, 0xFFF08A, 0x9BE15D, 0x34C759, 0x1B7F3A, 0x00E5A0,
            0x00C7BE, 0x64D2FF, 0x0A84FF, 0x1E3A8A, 0x5E5CE6, 0x3F2A9E,
            0xBF5AF2, 0x7B1FA2, 0xFF2D92, 0xFF9EC4, 0x8D5524, 0xD4AF37,
    };
    public static final float W = 236, H = 382;
    private static final float CELL = 30, GAP = 6, PAD = 13;

    public Module module;
    public Setting setting;
    public boolean open;
    /** true - панель перетащили мышкой, тогда она больше не следует за меню. */
    public boolean moved;
    private float x, y, grabX, grabY, h, sa, br;
    private int drag; // 0 нет, 1 квадрат, 2 оттенок, 3 перенос панели
    private final Map<String, Float> anim = new HashMap<>();
    private float appear;

    public void open(Module m, Setting st, float px, float py) {
        if (open && st == setting) { // повторный клик по той же строке - закрыть
            open = false;
            return;
        }
        boolean wasOpen = open;
        module = m;
        setting = st;
        open = true;
        if (!wasOpen) {
            moved = false;
            x = px;
            y = py;
            appear = 0;
        }
        int c = m.color() & 0xFFFFFF;
        float[] hsb = java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
        h = st.rgb < 0 ? st.f() / 360f : hsb[0];
        sa = hsb[1];
        br = hsb[2];
    }

    /** Пока панель не двигали - стоит справа от окна настроек. */
    public void anchor(float px, float py) {
        if (moved) return;
        x = px;
        y = py;
    }

    public void close() { open = false; drag = 0; }

    private float[] cell(int i, float s) {
        int c = i % 6, r = i / 6;
        return new float[]{x + (PAD + c * (CELL + GAP)) * s, y + (40 + r * (CELL + GAP)) * s, CELL * s, CELL * s};
    }

    private float[] square(float s) { return new float[]{x + PAD * s, y + 226 * s, 178 * s, 110 * s}; }

    private float[] hueBar(float s) { return new float[]{x + (PAD + 188) * s, y + 226 * s, 22 * s, 110 * s}; }

    private float[] closeBtn(float s) { return new float[]{x + (W - 30) * s, y + 6 * s, 24 * s, 24 * s}; }

    private float[] header(float s) { return new float[]{x, y, (W - 34) * s, 34 * s}; }

    private float[] reset(float s) { return new float[]{x + (W - PAD - 70) * s, y + (H - 36) * s, 70 * s, 24 * s}; }

    private static boolean in(float[] r, float mx, float my) { return mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]; }

    public boolean inside(float mx, float my, float s) { return open && mx >= x && my >= y && mx < x + W * s && my < y + H * s; }

    private float animate(String key, boolean on, float dt) {
        float v = anim.getOrDefault(key, 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 14f);
        anim.put(key, v);
        return v;
    }

    private void apply(int rgb) {
        setting.rgb = rgb & 0xFFFFFF;
        float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
        if (hsb[1] > 0.02f && hsb[2] > 0.02f) setting.set(hsb[0] * 360);
        for (Setting st : module.settings) if (st.id.equals("sat")) st.set(hsb[1] * 100);
    }

    public void pick(int rgb) {
        apply(rgb);
        float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
        if (hsb[1] > 0.02f && hsb[2] > 0.02f) h = hsb[0];
        sa = hsb[1];
        br = hsb[2];
    }

    public void render(DrawContext ctx, float s, float mx, float my, float dt, float pw, float ph, Fonts.Atlas font, Fonts.Atlas small) {
        if (!open) return;
        appear = Math.min(1f, appear + dt / 0.18f);
        dragTo(mx, my, s);
        x = Math.max(4, Math.min(pw - W * s - 4, x));
        y = Math.max(4, Math.min(ph - H * s - 4, y));
        float base = Draw.fade;
        Draw.fade = base * (1 - (1 - appear) * (1 - appear));
        int cur = module.color() & 0xFFFFFF;
        // окно
        for (int i = 4; i >= 1; i--) {
            float g = i * 4 * s;
            Draw.round(ctx, x - g, y - g + 5 * s, W * s + 2 * g, H * s + 2 * g, 14 * s + g, Draw.alpha(0xFF000000, 0.06f));
        }
        Theme.window(ctx, x, y, W * s, H * s, 14 * s, s);
        // заголовок - за него панель двигается
        float hh = animate("hdr", in(header(s), mx, my) || drag == 3, dt);
        for (int i = 0; i < 3; i++) Draw.circle(ctx, x + (PAD + 3 + i * 6) * s, y + 17 * s, 1.4f * s, Draw.alpha(0xFFFFFFFF, 0.25f + 0.4f * hh));
        Draw.text(ctx, font, "Цвет", x + (PAD + 20) * s, y + 17 * s - font.lineHeight / 2f, 0xFFF5F5F5);
        String sub = module.name;
        float subX = x + (PAD + 26) * s + font.width("Цвет");
        while (sub.length() > 1 && subX + small.width(sub) > x + (W - 36) * s) sub = sub.substring(0, sub.length() - 1);
        Draw.text(ctx, small, sub, subX, y + 17 * s - small.lineHeight / 2f, 0xFF85858C);
        float[] cb = closeBtn(s);
        float ch = animate("close", in(cb, mx, my), dt);
        Draw.round(ctx, cb[0], cb[1], cb[2], cb[3], 6 * s, Draw.alpha(0xFFFFFFFF, 0.06f + 0.1f * ch));
        float ccx = cb[0] + cb[2] / 2, ccy = cb[1] + cb[3] / 2, a = 4.5f * s;
        Draw.line(ctx, ccx - a, ccy - a, ccx + a, ccy + a, 1.5f * s, 0xFFD0D0D6);
        Draw.line(ctx, ccx + a, ccy - a, ccx - a, ccy + a, 1.5f * s, 0xFFD0D0D6);

        for (int i = 0; i < PRESETS.length; i++) {
            float[] r = cell(i, s);
            boolean on = setting.rgb >= 0 && (setting.rgb & 0xFFFFFF) == PRESETS[i];
            float hv = animate("c" + i, in(r, mx, my), dt);
            float g = hv * 1.5f * s;
            if (on) {
                Draw.round(ctx, r[0] - 3 * s, r[1] - 3 * s, r[2] + 6 * s, r[3] + 6 * s, 9 * s, 0xFFF5F5F5);
                Draw.round(ctx, r[0] - 1.5f * s, r[1] - 1.5f * s, r[2] + 3 * s, r[3] + 3 * s, 8 * s, 0xFF101012);
            }
            Draw.round(ctx, r[0] - g, r[1] - g, r[2] + 2 * g, r[3] + 2 * g, 7 * s, PRESETS[i] | 0xFF000000);
            if (PRESETS[i] == 0 || PRESETS[i] == 0x3A3A3A)
                Draw.outline(ctx, r[0] - g, r[1] - g, r[2] + 2 * g, r[3] + 2 * g, 7 * s, Math.max(1f, s * 0.8f), 0x40FFFFFF, 0x30FFFFFF);
        }

        float[] q = square(s);
        int cols = 36;
        for (int k = 0; k < cols; k++) {
            float x0 = q[0] + q[2] * k / cols, x1 = q[0] + q[2] * (k + 1) / cols;
            int topC = java.awt.Color.HSBtoRGB(h, (k + 0.5f) / cols, 1f) | 0xFF000000;
            Draw.gradient(ctx, x0, q[1], x1 - x0 + 0.6f, q[3], 0, topC, 0xFF000000);
        }
        Draw.outline(ctx, q[0], q[1], q[2], q[3], 2 * s, Math.max(1f, s * 0.8f), 0x30FFFFFF, 0x30FFFFFF);
        float px = q[0] + q[2] * sa, py = q[1] + q[3] * (1 - br);
        Draw.circle(ctx, px, py, 6 * s, 0xFFF5F5F5);
        Draw.circle(ctx, px, py, 4.2f * s, cur | 0xFF000000);

        float[] hb = hueBar(s);
        int n = 36;
        for (int k = 0; k < n; k++) {
            int c0 = java.awt.Color.HSBtoRGB(k / (float) n, 1f, 1f) | 0xFF000000, c1 = java.awt.Color.HSBtoRGB((k + 1) / (float) n, 1f, 1f) | 0xFF000000;
            Draw.gradient(ctx, hb[0], hb[1] + hb[3] * k / n, hb[2], hb[3] / n + 0.6f, 0, c0, c1);
        }
        float hy = hb[1] + hb[3] * h;
        Draw.round(ctx, hb[0] - 2.5f * s, hy - 2.5f * s, hb[2] + 5 * s, 5 * s, 2.5f * s, 0xFFF5F5F5);

        float by = y + (H - 36) * s;
        Draw.round(ctx, x + PAD * s, by, 24 * s, 24 * s, 6 * s, cur | 0xFF000000);
        Draw.outline(ctx, x + PAD * s, by, 24 * s, 24 * s, 6 * s, Math.max(1f, s * 0.8f), 0x40FFFFFF, 0x30FFFFFF);
        Draw.text(ctx, font, String.format("#%06X", cur), x + (PAD + 32) * s, by + 12 * s - font.lineHeight / 2f, 0xFFF5F5F5);
        float[] rs = reset(s);
        float rh = animate("reset", in(rs, mx, my), dt);
        Draw.round(ctx, rs[0], rs[1], rs[2], rs[3], 6 * s, Draw.lerpColor(Theme.card(), Theme.hover(), rh));
        Draw.text(ctx, small, "Сбросить", rs[0] + rs[2] / 2 - small.width("Сбросить") / 2f, rs[1] + rs[3] / 2 - small.lineHeight / 2f, 0xFFF5F5F5);
        Draw.fade = base;
    }

    /** true - клик забрала панель. */
    public boolean click(float mx, float my, float s, int button) {
        if (!inside(mx, my, s)) return false;
        if (in(closeBtn(s), mx, my)) {
            close();
            return true;
        }
        if (in(header(s), mx, my)) {
            drag = 3;
            grabX = mx - x;
            grabY = my - y;
            return true;
        }
        for (int i = 0; i < PRESETS.length; i++) if (in(cell(i, s), mx, my)) {
            pick(PRESETS[i]);
            Config.save();
            return true;
        }
        if (in(square(s), mx, my)) drag = 1;
        else if (in(hueBar(s), mx, my)) drag = 2;
        else if (in(reset(s), mx, my)) {
            setting.rgb = -1;
            int c = module.color() & 0xFFFFFF;
            float[] hsb = java.awt.Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
            h = setting.f() / 360f;
            sa = hsb[1];
            br = hsb[2];
            Config.save();
        }
        dragTo(mx, my, s);
        return true;
    }

    public void dragTo(float mx, float my, float s) {
        if (drag == 3) {
            moved = true;
            x = mx - grabX;
            y = my - grabY;
        } else if (drag == 1) {
            float[] r = square(s);
            sa = Math.max(0, Math.min(1, (mx - r[0]) / r[2]));
            br = 1 - Math.max(0, Math.min(1, (my - r[1]) / r[3]));
            apply(java.awt.Color.HSBtoRGB(h, sa, br));
        } else if (drag == 2) {
            float[] r = hueBar(s);
            h = Math.max(0, Math.min(0.999f, (my - r[1]) / r[3]));
            apply(java.awt.Color.HSBtoRGB(h, sa, br));
        }
    }

    public boolean release() {
        boolean was = drag == 1 || drag == 2;
        drag = 0;
        if (was) Config.save();
        return was;
    }
}
