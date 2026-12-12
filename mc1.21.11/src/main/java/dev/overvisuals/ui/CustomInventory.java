package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import dev.overvisuals.mixin.CreativeScreenAccessor;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Rarity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Custom Inventory: инвентарь, сундуки, шалкеры, раздатчики и воронки в стиле меню мода (тёмный или Liquid Glass):
 * окно со скруглёнными углами, группы ячеек на отдельных карточках, мягкие скруглённые ячейки, подсветка редкости
 * предметов, цветная подсветка ячейки под курсором и анимация открытия. Остальные экраны (печь, наковальня...) не меняются:
 * у них на фоне нарисованы стрелки и шкалы, без которых не понятно, что происходит.
 */
public final class CustomInventory {
    private CustomInventory() {}

    private static final Map<Screen, Long> OPENED = new WeakHashMap<>();

    public static boolean active(Screen s) {
        if (!Modules.CUSTOM_INV.enabled) return false;
        if (s instanceof InventoryScreen) return true;
        if (s instanceof CreativeInventoryScreen) return Modules.CUSTOM_INV.on("creative");
        return Modules.CUSTOM_INV.on("chests") && (s instanceof GenericContainerScreen || s instanceof ShulkerBoxScreen
                || s instanceof Generic3x3ContainerScreen || s instanceof HopperScreen);
    }

    private static float gs() { return (float) MinecraftClient.getInstance().getWindow().getScaleFactor(); }

    private static boolean glass() { return Theme.glass(); }

    /** Прогресс анимации открытия 0..1. */
    private static float progress(Screen s) {
        if (!Modules.CUSTOM_INV.on("anim")) return 1f;
        long now = System.nanoTime();
        long at = OPENED.computeIfAbsent(s, k -> now);
        return Math.min(1f, (now - at) / 1e9f / 0.26f);
    }

    /** Окно "всплывает": растёт из 90% и поднимается на место (easeOutBack). */
    public static void pushAnim(Screen s, DrawContext ctx, int x, int y, int w, int h) {
        float t = progress(s);
        ctx.getMatrices().pushMatrix();
        if (t >= 1f) return;
        float c = 1.6f, e = 1 + (c + 1) * (float) Math.pow(t - 1, 3) + c * (float) Math.pow(t - 1, 2);
        float k = 0.9f + 0.1f * e;
        ctx.getMatrices().translate(x + w / 2f, y + h / 2f + (1 - e) * 12);
        ctx.getMatrices().scale(k, k);
        ctx.getMatrices().translate(-(x + w / 2f), -(y + h / 2f));
    }

    private static int slotColor() { return glass() ? 0x22FFFFFF : 0xFF1C1C21; }



    /** Окно: чистый фон темы без свечения. */
    private static void window(DrawContext ctx, float x, float y, float w, float h, float u) {
        if (!glass()) {
            Theme.window(ctx, x, y, w, h, 9 * u, u * 0.6f);
            return;
        }
        Draw.round(ctx, x, y, w, h, 9 * u, 0xC81A1D24);
        Draw.outline(ctx, x, y, w, h, 9 * u, Math.max(1f, u * 0.6f), 0x40FFFFFF, 0x40FFFFFF);
    }

    /** Ячейка: объёмная (светлее сверху), с подсветкой редкости предмета. */
    private static void slotBox(DrawContext ctx, float sx, float sy, float sz, float u, ItemStack st, boolean rarity) {
        // ровная ячейка без бликов и свечения
        Draw.round(ctx, sx, sy, sz, sz, 3.5f * u, slotColor());
        if (rarity && !st.isEmpty()) {
            int col = rarityColor(st.getRarity());
            if (col != 0) Draw.outline(ctx, sx, sy, sz, sz, 3.5f * u, Math.max(1f, u * 0.5f), Draw.alpha(col, 0.7f), Draw.alpha(col, 0.7f));
        }
    }

    /** Группы ячеек на карточках и сами ячейки. */
    private static void slots(DrawContext ctx, ScreenHandler handler, int x, int y, float g, float u) {
        List<Slot> slots = new ArrayList<>();
        for (Slot sl : handler.slots) if (sl.isEnabled()) slots.add(sl);
        for (int[] b : groups(slots)) {
            Draw.round(ctx, (x + b[0] - 3) * g, (y + b[1] - 3) * g, (b[2] - b[0] + 6) * g, (b[3] - b[1] + 6) * g, 5 * u, groupColor());
        }
        boolean rarity = Modules.CUSTOM_INV.on("rarity");
        for (Slot sl : slots) slotBox(ctx, (x + sl.x - 0.5f) * g, (y + sl.y - 0.5f) * g, 17 * g, u, sl.getStack(), rarity);
    }

    /** Креативный инвентарь: вкладки-карточки, окно, ячейки, поиск, своя полоса прокрутки, корзина. */
    private static void creative(CreativeInventoryScreen s, DrawContext ctx, int x, int y, int w, int h, ScreenHandler handler,
                                 int mouseX, int mouseY) {
        CreativeScreenAccessor acc = (CreativeScreenAccessor) s;
        ItemGroup sel = CreativeScreenAccessor.overvisuals$selectedTab();
        float g = gs(), u = g;
        int accent = Theme.accent();
        pushAnim(s, ctx, x, y, w, h);
        Draw.begin(ctx);
        List<ItemGroup> tabs = ItemGroups.getGroupsToDisplay();
        for (ItemGroup tab : tabs) {
            float tx = x + acc.overvisuals$tabX(tab) + 1, ty = tab.getRow() == ItemGroup.Row.TOP ? y - 27 : y + h + 3;
            boolean on = tab == sel, hov = mouseX >= tx && mouseX < tx + 24 && mouseY >= ty && mouseY < ty + 24;
            Draw.round(ctx, tx * g, ty * g, 24 * g, 24 * g, 6 * u, Theme.bg());
            Draw.round(ctx, tx * g, ty * g, 24 * g, 24 * g, 6 * u, on ? Draw.alpha(accent, 0.3f) : hov ? Theme.hover() : slotColor());
            Draw.outline(ctx, tx * g, ty * g, 24 * g, 24 * g, 6 * u, Math.max(1f, u * 0.6f),
                    on ? Draw.alpha(accent, 0.9f) : Theme.border(), on ? Draw.alpha(accent, 0.9f) : Theme.border());
        }
        window(ctx, x * g, y * g, w * g, h * g, u);
        slots(ctx, handler, x, y, g, u);
        if (sel.getType() == ItemGroup.Type.SEARCH) {
            Draw.round(ctx, (x + 80) * g, (y + 4) * g, 89 * g, 12 * g, 4 * u, glass() ? 0x30000000 : 0xFF08080A);
            Draw.outline(ctx, (x + 80) * g, (y + 4) * g, 89 * g, 12 * g, 4 * u, Math.max(1f, u * 0.5f), Theme.border(), Theme.border());
        }
        if (sel.hasScrollbar()) {
            float sx = x + 175, sy = y + 18;
            Draw.round(ctx, (sx + 4) * g, sy * g, 4 * g, 112 * g, 2 * u, glass() ? 0x22FFFFFF : 0xFF1C1C21);
            boolean can = acc.overvisuals$hasScrollbar();
            float ty = sy + (112 - 15) * acc.overvisuals$scroll();
            Draw.round(ctx, (sx + 1) * g, ty * g, 10 * g, 15 * g, 4 * u, can ? accent : Theme.dark());
        }
        if (sel.getType() == ItemGroup.Type.INVENTORY) {
            Draw.round(ctx, (x + 73) * g, (y + 6) * g, 32 * g, 43 * g, 5 * u, glass() ? 0x2A000000 : 0xFF08080A);
            Draw.outline(ctx, (x + 73) * g, (y + 6) * g, 32 * g, 43 * g, 5 * u, Math.max(1f, u * 0.5f),
                    Theme.border(), Theme.border());
            Slot del = acc.overvisuals$deleteSlot();
            if (del != null) { // корзина: красная ячейка с крестиком
                float dx = (x + del.x - 0.5f) * g, dy = (y + del.y - 0.5f) * g, ds = 17 * g;
                Draw.round(ctx, dx, dy, ds, ds, 3.5f * u, 0x60C83A3A);
                Draw.line(ctx, dx + 5 * u, dy + 5 * u, dx + ds - 5 * u, dy + ds - 5 * u, 1.6f * u, 0xE0FFFFFF);
                Draw.line(ctx, dx + ds - 5 * u, dy + 5 * u, dx + 5 * u, dy + ds - 5 * u, 1.6f * u, 0xE0FFFFFF);
            }
        }
        Draw.end(ctx);
        for (ItemGroup tab : tabs) {
            int tx = x + acc.overvisuals$tabX(tab) + 1, ty = tab.getRow() == ItemGroup.Row.TOP ? y - 27 : y + h + 3;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(0, 0);
            ctx.drawItem(tab.getIcon(), tx + 4, ty + 4);
            ctx.getMatrices().popMatrix();
        }
        if (sel.getType() == ItemGroup.Type.SEARCH && acc.overvisuals$searchBox() != null)
            acc.overvisuals$searchBox().render(ctx, mouseX, mouseY, 0);
        if (sel.getType() == ItemGroup.Type.INVENTORY && MinecraftClient.getInstance().player != null)
            InventoryScreen.drawEntity(ctx, x + 73, y + 6, x + 105, y + 49, 20, 0.0625f, mouseX, mouseY, MinecraftClient.getInstance().player);
        ctx.getMatrices().popMatrix();
    }

    private static int groupColor() { return glass() ? 0x12FFFFFF : 0xFF131316; }

    /** Фон вместо текстуры: окно, карточки групп ячеек, ячейки, подсветка редкости; для инвентаря - игрок и стрелка крафта. */
    public static void background(Screen s, DrawContext ctx, int x, int y, int w, int h, ScreenHandler handler, int mouseX, int mouseY) {
        if (s instanceof CreativeInventoryScreen cs) {
            creative(cs, ctx, x, y, w, h, handler, mouseX, mouseY);
            return;
        }
        float g = gs(), u = g; // 1 пиксель интерфейса в реальных пикселях
        pushAnim(s, ctx, x, y, w, h);
        Draw.begin(ctx);
        window(ctx, x * g, y * g, w * g, h * g, u);
        slots(ctx, handler, x, y, g, u);
        if (s instanceof InventoryScreen) {
            // окошко игрока
            Draw.round(ctx, (x + 26) * g, (y + 8) * g, 49 * g, 70 * g, 5 * u, glass() ? 0x2A000000 : 0xFF08080A);
            Draw.outline(ctx, (x + 26) * g, (y + 8) * g, 49 * g, 70 * g, 5 * u, Math.max(1f, u * 0.5f),
                    Theme.border(), Theme.border());
            // стрелка крафта
            float ay = (y + 36) * g, ax0 = (x + 137) * g, ax1 = (x + 150) * g;
            int ac = Draw.alpha(0xFFFFFFFF, 0.55f);
            Draw.line(ctx, ax0, ay, ax1, ay, 1.6f * u, ac);
            Draw.line(ctx, ax1 - 4 * u, ay - 4 * u, ax1, ay, 1.6f * u, ac);
            Draw.line(ctx, ax1 - 4 * u, ay + 4 * u, ax1, ay, 1.6f * u, ac);
        }
        Draw.end(ctx);
        if (s instanceof InventoryScreen && MinecraftClient.getInstance().player != null) {
            InventoryScreen.drawEntity(ctx, x + 26, y + 8, x + 75, y + 78, 30, 0.0625f, mouseX, mouseY,
                    MinecraftClient.getInstance().player);
        }
        ctx.getMatrices().popMatrix();
    }

    private static int rarityColor(Rarity r) {
        return switch (r) {
            case UNCOMMON -> 0xFFFFD84A;
            case RARE -> 0xFF4FE3FF;
            case EPIC -> 0xFFD46BFF;
            default -> 0;
        };
    }

    /** Границы групп ячеек (minX, minY, maxX, maxY) в координатах окна. */
    private static List<int[]> groups(List<Slot> slots) {
        int n = slots.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                Slot a = slots.get(i), b = slots.get(j);
                if (Math.abs(a.x - b.x) <= 18 && Math.abs(a.y - b.y) <= 18) {
                    int ra = find(parent, i), rb = find(parent, j);
                    if (ra != rb) parent[ra] = rb;
                }
            }
        }
        Map<Integer, int[]> box = new java.util.LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            Slot sl = slots.get(i);
            int[] b = box.computeIfAbsent(find(parent, i), k -> new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE});
            b[0] = Math.min(b[0], sl.x - 1);
            b[1] = Math.min(b[1], sl.y - 1);
            b[2] = Math.max(b[2], sl.x + 17);
            b[3] = Math.max(b[3], sl.y + 17);
        }
        return new ArrayList<>(box.values());
    }

    private static int find(int[] p, int i) {
        while (p[i] != i) i = p[i] = p[p[i]];
        return i;
    }

    /** Подсветка ячейки под курсором (под предметом): мягкий цвет акцента. Координаты - уже внутри окна. */
    public static void highlightBack(DrawContext ctx, Slot sl) {
        float g = gs(), u = g;
        Draw.begin(ctx);
        int acc = Modules.CUSTOM_INV.on("accent") ? Theme.accent() : 0xFFFFFFFF;
        Draw.round(ctx, (sl.x - 0.5f) * g, (sl.y - 0.5f) * g, 17 * g, 17 * g, 3.5f * u, Draw.alpha(acc, 0.22f));
        Draw.outline(ctx, (sl.x - 0.5f) * g, (sl.y - 0.5f) * g, 17 * g, 17 * g, 3.5f * u, Math.max(1f, u * 0.6f),
                Draw.alpha(acc, 0.8f), Draw.alpha(acc, 0.8f));
        Draw.end(ctx);
    }

    /** Поверх предмета ничего не рисуем (без блика). */
    public static void highlightFront(DrawContext ctx, Slot sl) { }

    private static float hotSel = -1;
    private static long hotLast;

    /**
     * Кастомный хотбар в том же стиле: панель со скруглёнными углами, скруглённые ячейки с подсветкой редкости,
     * выбранная ячейка - цветом акцента и плавно "переезжает" к новому слоту; вторая рука - отдельной панелью.
     * Занимает то же место, что и обычный хотбар, поэтому сердца, голод и опыт остаются на своих местах.
     */
    public static boolean hotbar(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Modules.CUSTOM_INV.enabled || !Modules.CUSTOM_INV.on("hotbar")
                || !(mc.getCameraEntity() instanceof net.minecraft.entity.player.PlayerEntity p)) return false;
        long now = System.nanoTime();
        float dt = hotLast == 0 ? 0 : Math.min(0.1f, (now - hotLast) / 1e9f);
        hotLast = now;
        int sel = p.getInventory().getSelectedSlot();
        // плавный переезд (через край - сразу, без пробега через весь хотбар)
        if (hotSel < 0 || Math.abs(hotSel - sel) > 4.5f) hotSel = sel;
        hotSel += (sel - hotSel) * Math.min(1f, dt * 18f);

        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        int x = sw / 2 - 91, y = sh - 22;
        float g = gs(), u = g;
        boolean rarity = Modules.CUSTOM_INV.on("rarity");
        Draw.begin(ctx);
        Theme.panel(ctx, x * g, y * g, 182 * g, 22 * g, 7 * u, u * 0.6f, 1f);
        for (int i = 0; i < 9; i++) slotBox(ctx, (x + 3 + i * 20) * g, (y + 3) * g, 16 * g, u, p.getInventory().getStack(i), rarity);
        // выбранный слот
        int acc = Modules.CUSTOM_INV.on("accent") ? Theme.accent() : 0xFFFFFFFF;
        float hx = (x + 1.5f + hotSel * 20) * g, hy = (y + 1.5f) * g, hs = 19 * g;
        Draw.round(ctx, hx, hy, hs, hs, 5 * u, Draw.alpha(acc, 0.2f));
        Draw.outline(ctx, hx, hy, hs, hs, 5 * u, Math.max(1f, u * 0.75f), Draw.alpha(acc, 0.9f), Draw.alpha(acc, 0.9f));
        // вторая рука
        net.minecraft.item.ItemStack off = p.getOffHandStack();
        boolean leftOff = p.getMainArm().getOpposite() == net.minecraft.util.Arm.LEFT;
        int ox = leftOff ? x - 29 : x + 182 + 7;
        if (!off.isEmpty()) {
            Theme.panel(ctx, ox * g, y * g, 22 * g, 22 * g, 7 * u, u * 0.6f, 1f);
            slotBox(ctx, (ox + 3) * g, (y + 3) * g, 16 * g, u, off, rarity);
        }
        Draw.end(ctx);
        for (int i = 0; i < 9; i++) hotItem(ctx, mc, p, p.getInventory().getStack(i), x + 3 + i * 20, y + 3, tickDelta, i + 1);
        if (!off.isEmpty()) hotItem(ctx, mc, p, off, ox + 3, y + 3, tickDelta, 10);
        return true;
    }

    private static void hotItem(DrawContext ctx, MinecraftClient mc, net.minecraft.entity.player.PlayerEntity p, ItemStack st,
                                int x, int y, float tickDelta, int seed) {
        if (st.isEmpty()) return;
        float bob = st.getBobbingAnimationTime() - tickDelta;
        if (bob > 0) { // предмет только что подобран - "подпрыгивает", как в обычном хотбаре
            float k = 1 + bob / 5f;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x + 8, y + 12);
            ctx.getMatrices().scale(1 / k, (k + 1) / 2);
            ctx.getMatrices().translate(-(x + 8), -(y + 12));
        }
        ctx.drawItem(p, st, x, y, seed);
        if (bob > 0) ctx.getMatrices().popMatrix();
        ctx.drawStackOverlay(mc.textRenderer, st, x, y);
    }

    /** Цвет подписей ("Инвентарь", название сундука): светлый вместо тёмно-серого. */
    public static int label(Screen s, int color) {
        return active(s) && (color & 0xFFFFFF) == 0x404040 ? 0xFFE4E4EA : color;
    }
}
