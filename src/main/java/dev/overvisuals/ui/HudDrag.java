package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.core.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.Map;

/** Правка HUD мышью - одинаково в чате (T) и в редакторе: ЛКМ - двигать, колесо - размер, ПКМ - убрать. */
public final class HudDrag {
    private HudDrag() { }

    private static Module dragging;
    private static float offX, offY;
    private static boolean snapX, snapY;
    private static String removed = "";
    private static long removedAt;

    private static float gs() { return (float) MinecraftClient.getInstance().getWindow().getScaleFactor(); }

    private static Module at(float mx, float my) {
        Module found = null;
        for (Map.Entry<Module, float[]> e : Hud.RECTS.entrySet()) {
            float[] r = e.getValue();
            if (e.getKey().enabled && mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) found = e.getKey();
        }
        return found;
    }

    /** Нажатие. true - попали по элементу HUD (чат нажатие не получает). */
    public static boolean press(double mouseX, double mouseY, int button) {
        if (button > 1) return false;
        float mx = (float) mouseX * gs(), my = (float) mouseY * gs();
        Module m = at(mx, my);
        if (m == null) return false;
        if (button == 1) {
            dragging = null;
            m.enabled = false;
            removed = m.name;
            removedAt = System.currentTimeMillis();
            OverUi.sound(1.2f, 0.3f);
            Config.save();
            return true;
        }
        float[] r = rect(m);
        if (r == null || mx < r[0] || my < r[1] || mx > r[0] + r[2] || my > r[1] + r[3]) return false;
        // Info, приклеенный к острову, отклеивается, как только его начинают тянуть
        if (m == Modules.INFO && m.on("attach")) {
            m.get("attach").value = 0;
            m.get("x").value = r[0] / MinecraftClient.getInstance().getWindow().getFramebufferWidth() * 100;
            m.get("y").value = r[1] / MinecraftClient.getInstance().getWindow().getFramebufferHeight() * 100;
        }
        // Target HUD, который ходит за целью, перетащили - значит, он нужен на этом месте экрана
        if (m == Modules.TARGET_HUD) m.get("follow").value = 1;
        dragging = m;
        offX = mx - r[0];
        offY = my - r[1];
        return true;
    }

    public static boolean drag(double mouseX, double mouseY) {
        if (dragging == null) return false;
        float[] r = rect(dragging);
        if (r == null) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        float pw = mc.getWindow().getFramebufferWidth(), ph = mc.getWindow().getFramebufferHeight();
        float snap = 10 * Math.max(0.75f, ph / 720f);
        float x = (float) mouseX * gs() - offX, y = (float) mouseY * gs() - offY;
        x = Math.max(0, Math.min(pw - r[2], x));
        y = Math.max(0, Math.min(ph - r[3], y));
        snapX = Math.abs(x + r[2] / 2 - pw / 2) < snap;
        snapY = Math.abs(y + r[3] / 2 - ph / 2) < snap;
        if (snapX) x = pw / 2 - r[2] / 2;
        if (snapY) y = ph / 2 - r[3] / 2;
        if (x < snap) x = 0;
        if (y < snap) y = 0;
        if (pw - r[2] - x < snap) x = pw - r[2];
        if (ph - r[3] - y < snap) y = ph - r[3];
        set(dragging.get("x"), x / pw * 100);
        set(dragging.get("y"), y / ph * 100);
        // остров по центру экрана остаётся ровно по центру, даже когда меняется его ширина
        if (dragging == Modules.WATERMARK && snapX) dragging.get("x").value = 50;
        return true;
    }

    /** У острова тянем только сам остров, без раскрытой под ним панели. */
    private static float[] rect(Module m) { return m == Modules.WATERMARK ? Island.rect() : Hud.RECTS.get(m); }

    /** Без округления до шага ползунка, чтобы элемент не прыгал. */
    private static void set(Setting st, double v) { st.value = Math.max(st.min, Math.min(st.max, v)); }

    public static boolean release() {
        snapX = snapY = false;
        if (dragging == null) return false;
        Config.save();
        dragging = null;
        return true;
    }

    /** Колесо над элементом - его размер. */
    public static boolean scroll(double mouseX, double mouseY, double vertical) {
        Module m = at((float) mouseX * gs(), (float) mouseY * gs());
        if (m == null) return false;
        Setting size = m.get("size");
        size.set(size.value + Math.signum(vertical) * 5);
        Config.save();
        return true;
    }

    /** Рамка и подпись у элемента под курсором; all - рамки у всех (редактор). Рисуется в пикселях Draw. */
    public static void outline(DrawContext ctx, boolean all) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float pw = mc.getWindow().getFramebufferWidth(), ph = mc.getWindow().getFramebufferHeight();
        float mx = (float) mc.mouse.getX() * pw / Math.max(1, mc.getWindow().getWidth());
        float my = (float) mc.mouse.getY() * ph / Math.max(1, mc.getWindow().getHeight());
        Module hover = dragging != null ? dragging : at(mx, my);
        long gone = System.currentTimeMillis() - removedAt;
        if (hover == null && !all && gone > 2600) return;
        float s = Math.max(0.75f, ph / 720f), pad = 3 * s;
        Fonts.Atlas small = Fonts.get(Math.round(11 * s));
        Draw.begin(ctx);
        if (dragging != null && snapX) Draw.line(ctx, pw / 2, 0, pw / 2, ph, Math.max(1, s), 0x90FFFFFF);
        if (dragging != null && snapY) Draw.line(ctx, 0, ph / 2, pw, ph / 2, Math.max(1, s), 0x90FFFFFF);
        for (Map.Entry<Module, float[]> e : Hud.RECTS.entrySet()) {
            boolean on = e.getKey() == hover;
            if (!on && !all || !e.getKey().enabled) continue;
            float[] r = e.getValue();
            Draw.outline(ctx, r[0] - pad, r[1] - pad, r[2] + 2 * pad, r[3] + 2 * pad, 10 * s, Math.max(1f, (on ? 1.6f : 1) * s),
                    Draw.alpha(0xFFFFFFFF, on ? 0.9f : 0.3f), Draw.alpha(0xFFFFFFFF, on ? 0.6f : 0.18f));
        }
        if (hover != null && Hud.RECTS.get(hover) != null) {
            float[] r = Hud.RECTS.get(hover);
            String t = hover.name + "  " + hover.i("size") + "%  ·  "
                    + dev.overvisuals.core.Lang.t("ЛКМ двигать  ·  колесо размер  ·  ПКМ убрать");
            float lw = small.width(t) + 14 * s, lh = small.lineHeight + 8 * s, lx = r[0] - pad, ly = r[1] - pad - lh - 3 * s;
            if (ly < 2 * s) ly = r[1] + r[3] + pad + 3 * s;
            if (ly + lh > ph) ly = r[1] + pad;
            lx = Math.max(2 * s, Math.min(pw - lw - 2 * s, lx));
            Draw.round(ctx, lx, ly, lw, lh, 6 * s, 0xE6101014);
            Draw.text(ctx, small, t, lx + 7 * s, ly + 4 * s, 0xFFF5F5F5);
        }
        if (gone < 2600) {
            String t = removed + dev.overvisuals.core.Lang.t(" убран. Вернуть можно в меню, раздел HUD");
            float a = Math.min(1, (2600 - gone) / 400f), lw = small.width(t) + 20 * s, lh = small.lineHeight + 12 * s;
            Draw.round(ctx, (pw - lw) / 2, ph * 0.2f, lw, lh, 8 * s, Draw.alpha(0xFF101014, 0.92f * a));
            Draw.text(ctx, small, t, (pw - lw) / 2 + 10 * s, ph * 0.2f + 6 * s, Draw.alpha(0xFFF5F5F5, a));
        }
        Draw.end(ctx);
    }
}
