package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.screen.slot.Slot;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Анимация открытия инвентаря и сундуков (для обычного вида, без Custom Inventory):
 * окно мягко выезжает снизу и пружинит на место, а ячейки с предметами «впрыгивают» волной -
 * ряд за рядом, слева направо.
 */
public final class InvAnim {
    private InvAnim() { }

    private static final Map<Screen, Long> OPENED = new WeakHashMap<>();
    private static final float TIME = 0.42f;

    public static boolean enabled(Screen s) {
        return Modules.MENU.on("invanim") && !CustomInventory.active(s);
    }

    public static void reset(Screen s) {
        OPENED.put(s, System.nanoTime());
    }

    /** 0..1 с момента открытия. */
    public static float DEBUG_T = -1;

    public static float progress(Screen s) {
        if (DEBUG_T >= 0) return DEBUG_T;
        long now = System.nanoTime();
        long at = OPENED.computeIfAbsent(s, k -> now);
        return Math.min(1f, (now - at) / 1e9f / TIME);
    }

    private static float back(float t, float c) {
        t = Math.max(0, Math.min(1, t));
        float u = t - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    /** Сдвиг и масштаб всего окна (фон, ячейки, подписи). Всегда делает push - парный pop за вызывающим. */
    public static void push(Screen s, DrawContext ctx, int x, int y, int w, int h) {
        ctx.getMatrices().push();
        float t = progress(s);
        if (t >= 1f) return;
        float e = back(t / 0.75f, 1.4f);
        float k = 0.94f + 0.06f * e;
        ctx.getMatrices().translate(x + w / 2f, y + h / 2f + (1 - e) * 26, 0);
        ctx.getMatrices().scale(k, k, 1);
        ctx.getMatrices().translate(-(x + w / 2f), -(y + h / 2f), 0);
    }

    /** Ячейка «впрыгивает» со своей задержкой. Всегда делает push. */
    public static void pushSlot(Screen s, DrawContext ctx, Slot slot) {
        ctx.getMatrices().push();
        float t = progress(s);
        if (t >= 1f) return;
        float delay = 0.12f + (slot.y / 18f) * 0.045f + (slot.x / 18f) * 0.012f;
        float k = back((t - delay) / 0.38f, 2.2f);
        if (k >= 0.999f) return;
        float cx = slot.x + 8, cy = slot.y + 8;
        ctx.getMatrices().translate(cx, cy, 0);
        ctx.getMatrices().scale(Math.max(0.001f, k), Math.max(0.001f, k), 1);
        ctx.getMatrices().translate(-cx, -cy, 0);
    }
}
