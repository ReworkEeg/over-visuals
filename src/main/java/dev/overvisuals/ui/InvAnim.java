package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Better Animations для окон с ячейками (инвентарь, сундуки, печи...):
 * - окно мягко выезжает снизу и пружинит на место, ячейки «впрыгивают» волной;
 * - ячейка под курсором плавно увеличивается;
 * - когда в ячейке меняется предмет (положили, забрали часть, скрафтили) - он «впрыгивает».
 */
public final class InvAnim {
    private InvAnim() { }

    private static final Map<Screen, Long> OPENED = new WeakHashMap<>();
    /** Для каждой ячейки: {увеличение 0..1, время смены предмета (сек), отпечаток предмета, время кадра}. */
    private static final Map<Slot, double[]> SLOTS = new WeakHashMap<>();

    private static float speed() { return Modules.BETTER_ANIM.f("speed") / 100f; }

    public static boolean enabled(Screen s) {
        return Modules.BETTER_ANIM.enabled && Modules.BETTER_ANIM.on("inv") && !CustomInventory.active(s);
    }

    /** Нужно ли трогать ячейки (открытие, курсор, смена предмета). */
    public static boolean slots(Screen s) {
        var m = Modules.BETTER_ANIM;
        return m.enabled && (m.on("inv") || m.on("slots") || m.on("pop")) && !CustomInventory.active(s);
    }

    public static void reset(Screen s) {
        OPENED.put(s, System.nanoTime());
        SLOTS.clear();
    }

    /** 0..1 с момента открытия. */
    public static float DEBUG_T = -1;

    public static float progress(Screen s) {
        if (DEBUG_T >= 0) return DEBUG_T;
        long now = System.nanoTime();
        long at = OPENED.computeIfAbsent(s, k -> now);
        return Math.min(1f, (now - at) / 1e9f / (0.42f / speed()));
    }

    private static float back(float t, float c) {
        t = Math.max(0, Math.min(1, t));
        float u = t - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    /** Сдвиг и масштаб всего окна (фон, ячейки, подписи). Всегда делает push - парный pop за вызывающим. */
    public static void push(Screen s, DrawContext ctx, int x, int y, int w, int h) {
        GuiMat.push(ctx);
        float t = progress(s);
        if (t >= 1f) return;
        float e = back(t / 0.75f, 1.4f);
        float k = 0.94f + 0.06f * e;
        GuiMat.translate(ctx, x + w / 2f, y + h / 2f + (1 - e) * 26);
        GuiMat.scale(ctx, k, k);
        GuiMat.translate(ctx, -(x + w / 2f), -(y + h / 2f));
    }

    private static long print(ItemStack st) {
        return st.isEmpty() ? 0 : (long) net.minecraft.registry.Registries.ITEM.getRawId(st.getItem()) * 1000 + st.getCount();
    }

    /** Ячейка: волна при открытии, увеличение под курсором, прыжок при смене предмета. Всегда делает push. */
    public static void pushSlot(Screen s, DrawContext ctx, Slot slot, boolean hovered) {
        GuiMat.push(ctx);
        var m = Modules.BETTER_ANIM;
        double now = System.nanoTime() / 1e9;
        float sp = speed();
        double[] d = SLOTS.get(slot);
        long pr = print(slot.getStack());
        if (d == null) {
            d = new double[]{0, -10, pr, now};
            SLOTS.put(slot, d);
        }
        float dt = (float) Math.min(0.1, now - d[3]);
        d[3] = now;
        if ((long) d[2] != pr) {
            if (pr != 0) d[1] = now; // положили / изменилось количество - прыжок
            d[2] = pr;
        }
        d[0] += ((hovered && m.on("slots") ? 1 : 0) - d[0]) * Math.min(1, dt * 16 * sp);

        float k = 1;
        float t = progress(s);
        if (m.on("inv") && t < 1f) {
            float delay = 0.12f + (slot.y / 18f) * 0.045f + (slot.x / 18f) * 0.012f;
            k *= back((t - delay) / 0.38f, 2.2f);
        }
        k *= 1 + 0.12f * (float) d[0];
        float pop = (float) ((now - d[1]) * sp / 0.32);
        if (m.on("pop") && pop < 1 && t >= 1f) k *= 1 + 0.28f * (float) Math.sin(pop * Math.PI) * (1 - pop);
        if (Math.abs(k - 1) < 0.001f) return;
        float cx = slot.x + 8, cy = slot.y + 8;
        GuiMat.translate(ctx, cx, cy);
        GuiMat.scale(ctx, Math.max(0.001f, k), Math.max(0.001f, k));
        GuiMat.translate(ctx, -cx, -cy);
    }

    // ---------------- хотбар ----------------
    private static float hotSel = -1;
    private static final float[] LIFT = new float[9];
    private static long hotLast;

    /** Вызывается перед рисованием хотбара: двигает рамку выбора и приподнятость предметов. */
    public static void hotbarFrame(int sel) {
        long now = System.nanoTime();
        float dt = hotLast == 0 ? 0 : Math.min(0.1f, (now - hotLast) / 1e9f);
        hotLast = now;
        float sp = speed();
        if (hotSel < 0 || Math.abs(hotSel - sel) > 4.5f) hotSel = sel; // через край - сразу
        hotSel += (sel - hotSel) * Math.min(1f, dt * 20 * sp);
        for (int i = 0; i < 9; i++) LIFT[i] += ((i == sel ? 1 : 0) - LIFT[i]) * Math.min(1f, dt * 14 * sp);
    }

    public static boolean hotbarOn() { return Modules.BETTER_ANIM.enabled && Modules.BETTER_ANIM.on("hotbar"); }

    /** Сдвиг рамки выбранного слота в пикселях интерфейса. */
    public static int selectionShift(int sel) { return hotbarOn() ? Math.round((hotSel - sel) * 20) : 0; }

    /** Насколько поднять предмет слота (0..8). */
    public static int lift(int slot) { return hotbarOn() && slot >= 0 && slot < 9 ? Math.round(LIFT[slot] * 2) : 0; }

    // ---------------- таб ----------------
    private static boolean tabWas;
    private static long tabAt;

    public static void tabVisible(boolean visible) {
        if (visible && !tabWas) tabAt = System.nanoTime();
        tabWas = visible;
    }

    /** Сдвиг таба: выезжает сверху и пружинит. Всегда делает push. */
    public static void pushTab(DrawContext ctx, int width) {
        GuiMat.push(ctx);
        if (!Modules.BETTER_ANIM.enabled || !Modules.BETTER_ANIM.on("tab")) return;
        float t = Math.min(1f, (System.nanoTime() - tabAt) / 1e9f / (0.35f / speed()));
        if (t >= 1f) return;
        float e = back(t, 1.6f);
        float k = 0.85f + 0.15f * e;
        GuiMat.translate(ctx, width / 2f, 10 - (1 - e) * 40);
        GuiMat.scale(ctx, k, k);
        GuiMat.translate(ctx, -width / 2f, -10);
    }
}
