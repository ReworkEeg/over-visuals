package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Click Pearl: по назначенной в меню клавише или кнопке мыши (по умолчанию средняя) бросает эндер-жемчуг из хотбара
 * и сразу возвращает слот, который был в руке. Это обычный бросок: сервер видит смену слота и использование предмета.
 */
public final class ClickPearl {
    private ClickPearl() {}

    private static boolean held;

    /** Каждый тик: бросок в момент нажатия назначенной клавиши (из настроек функции). */
    public static void tick(MinecraftClient mc) {
        boolean down = Modules.CLICK_PEARL.enabled && mc.currentScreen == null && Modules.CLICK_PEARL.get("key").down();
        if (down && !held && mc.player != null && mc.interactionManager != null) throwPearl(mc);
        held = down;
    }

    private static void throwPearl(MinecraftClient mc) {
        ClientPlayerEntity pl = mc.player;
        if (pl.isSpectator()) return;
        if (pl.getOffHandStack().isOf(Items.ENDER_PEARL)) { // жемчуг во второй руке - просто бросаем
            use(mc, Hand.OFF_HAND);
            return;
        }
        PlayerInventory inv = pl.getInventory();
        int slot = -1;
        if (inv.getStack(inv.getSelectedSlot()).isOf(Items.ENDER_PEARL)) slot = inv.getSelectedSlot();
        for (int i = 0; i < 9 && slot < 0; i++) if (inv.getStack(i).isOf(Items.ENDER_PEARL)) slot = i;
        if (slot < 0) {
            if (Modules.CLICK_PEARL.on("msg")) pl.sendMessage(Text.literal("§7[Over Visuals] Нет эндер-жемчуга в хотбаре"), true);
            return;
        }
        if (pl.getItemCooldownManager().isCoolingDown(inv.getStack(slot))) return;
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(slot);
        use(mc, Hand.MAIN_HAND); // перед броском клиент сам сообщает серверу новый слот
        // обратно - со следующим тиком (клиент отправит смену слота сам)
        if (Modules.CLICK_PEARL.on("back")) inv.setSelectedSlot(prev);
    }

    private static void use(MinecraftClient mc, Hand hand) {
        ActionResult r = mc.interactionManager.interactItem(mc.player, hand);
        if (r.isAccepted()) mc.player.swingHand(hand);
    }
}
