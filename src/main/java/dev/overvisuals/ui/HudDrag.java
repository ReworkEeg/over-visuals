package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.Map;

/** Перетаскивание элементов HUD мышью прямо в чате (T): тянуть ЛКМ, колесо - размер. */
public final class HudDrag {
    private HudDrag() { }

    private static Module dragging;
    private static float offX, offY;

    private static float gs() {
        return (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
    }

    private static Module at(float mx, float my) {
        Module found = null;
        for (Map.Entry<Module, float[]> e : Hud.RECTS.entrySet()) {
            float[] r = e.getValue();
            if (mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) found = e.getKey();
        }
        return found;
    }

    /** Нажатие в чате. true - нажали на элемент HUD (чат его не получает). */
    public static boolean press(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        float mx = (float) mouseX * gs(), my = (float) mouseY * gs();
        Module m = at(mx, my);
        if (m == null) return false;
        float[] r = rect(m);
        if (r == null || mx < r[0] || my < r[1] || mx > r[0] + r[2] || my > r[1] + r[3]) return false;
        if (m == dev.overvisuals.core.Modules.INFO && m.on("attach")) {
            m.get("attach").value = 0;
            m.get("x").value = r[0] / MinecraftClient.getInstance().getWindow().getFramebufferWidth() * 100;
            m.get("y").value = r[1] / MinecraftClient.getInstance().getWindow().getFramebufferHeight() * 100;
        }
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
        if (Math.abs(x + r[2] / 2 - pw / 2) < snap) x = pw / 2 - r[2] / 2;
        if (Math.abs(y + r[3] / 2 - ph / 2) < snap) y = ph / 2 - r[3] / 2;
        if (x < snap) x = 0;
        if (y < snap) y = 0;
        if (pw - r[2] - x < snap) x = pw - r[2];
        if (ph - r[3] - y < snap) y = ph - r[3];
        set(dragging.get("x"), x / pw * 100);
        set(dragging.get("y"), y / ph * 100);
        // остров по центру экрана остаётся ровно по центру, даже когда меняется его ширина
        if (dragging == dev.overvisuals.core.Modules.WATERMARK && Math.abs(x + r[2] / 2 - pw / 2) < snap) dragging.get("x").value = 50;
        return true;
    }

    /** У острова тянем только сам остров, без раскрытой под ним панели. */
    private static float[] rect(Module m) {
        if (m == dev.overvisuals.core.Modules.WATERMARK) return Island.rect();
        return Hud.RECTS.get(m);
    }

    private static void set(Setting st, double v) {
        st.value = Math.max(st.min, Math.min(st.max, v));
    }

    public static boolean release() {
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

    /** Подсказка в чате: рамка у элемента под курсором. Рисуется в пикселях Draw. */
    public static void outline(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float k = (float) mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getWidth());
        float mx = (float) mc.mouse.getX() * k, my = (float) mc.mouse.getY() * k;
        Module m = dragging != null ? dragging : at(mx, my);
        if (m == null) return;
        float[] r = Hud.RECTS.get(m);
        if (r == null) return;
        float s = Math.max(1f, mc.getWindow().getFramebufferHeight() / 720f);
        Draw.begin(ctx);
        Draw.outline(ctx, r[0] - 3 * s, r[1] - 3 * s, r[2] + 6 * s, r[3] + 6 * s, 10 * s, Math.max(1f, 1.5f * s),
                Draw.alpha(0xFFFFFFFF, dragging != null ? 0.8f : 0.45f), Draw.alpha(0xFFFFFFFF, dragging != null ? 0.5f : 0.25f));
        Draw.end(ctx);
    }
}
