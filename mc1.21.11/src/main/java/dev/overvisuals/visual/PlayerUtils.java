package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Функции вкладки «Игрок»: NameProtect, AutoEat, LockSlot, CommandFix. */
public final class PlayerUtils {
    private PlayerUtils() { }

    // ---------- NameProtect ----------
    private static String cachedName;

    /** Заменяет ваш ник в любом тексте на экране. */
    public static String protect(String s) {
        if (s == null || !Modules.NAME_PROTECT.enabled) return s;
        MinecraftClient mc = MinecraftClient.getInstance();
        String name = mc.getSession() != null ? mc.getSession().getUsername() : null;
        if (name == null || name.isEmpty()) return s;
        cachedName = name;
        if (!s.contains(name)) return s;
        String to = Modules.NAME_PROTECT.get("name").text;
        if (to == null || to.isEmpty()) to = "Player";
        return s.replace(name, to);
    }

    // ---------- LockSlot ----------
    /** Слот хотбара 0..8 заблокирован от выброса. */
    public static boolean locked(int slot) {
        if (!Modules.LOCK_SLOT.enabled || slot < 0 || slot > 8) return false;
        return Modules.LOCK_SLOT.on("all") || Modules.LOCK_SLOT.on("s" + (slot + 1));
    }

    // ---------- CommandFix ----------
    private static final String RU = "йцукенгшщзхъфывапролджэячсмитьбю.ЙЦУКЕНГШЩЗХЪФЫВАПРОЛДЖЭЯЧСМИТЬБЮ,ё";
    private static final String EN = "qwertyuiop[]asdfghjkl;'zxcvbnm,./QWERTYUIOP{}ASDFGHJKL:\"ZXCVBNM<>?`";

    /** Команда, набранная в русской раскладке («.ызфцт» или «/ызфцт»), превращается в «/spawn». */
    public static String fixCommand(String msg) {
        if (!Modules.COMMAND_FIX.enabled || msg == null || msg.length() < 2) return msg;
        char first = msg.charAt(0);
        boolean dot = first == '.' && Modules.COMMAND_FIX.on("dot");
        if (first != '/' && !dot) return msg;
        int sp = msg.indexOf(' ');
        String word = msg.substring(1, sp < 0 ? msg.length() : sp);
        boolean cyr = false;
        for (char c : word.toCharArray()) if (Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CYRILLIC) cyr = true;
        if (!cyr) return msg;
        StringBuilder b = new StringBuilder("/");
        for (char c : word.toCharArray()) {
            int i = RU.indexOf(c);
            b.append(i >= 0 ? EN.charAt(i) : c);
        }
        // аргументы (ники, текст) не трогаем
        return b + (sp < 0 ? "" : msg.substring(sp));
    }

    // ---------- AutoEat ----------
    private static int eatPrev = -1;
    private static boolean eating;

    private static boolean badFood(ItemStack st) {
        return st.isOf(Items.ROTTEN_FLESH) || st.isOf(Items.SPIDER_EYE) || st.isOf(Items.POISONOUS_POTATO) || st.isOf(Items.PUFFERFISH)
                || st.isOf(Items.CHORUS_FRUIT) || st.isOf(Items.SUSPICIOUS_STEW) || st.isOf(Items.CHICKEN)
                || Modules.AUTO_EAT.on("gapple") && (st.isOf(Items.GOLDEN_APPLE) || st.isOf(Items.ENCHANTED_GOLDEN_APPLE));
    }

    private static boolean food(ItemStack st) {
        return !st.isEmpty() && st.get(DataComponentTypes.FOOD) != null && !badFood(st);
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.interactionManager == null) return;
        if (!Modules.AUTO_EAT.enabled) {
            stopEating(mc);
            return;
        }
        int hunger = mc.player.getHungerManager().getFoodLevel();
        boolean low = hunger < Modules.AUTO_EAT.f("hunger")
                || Modules.AUTO_EAT.on("health") && mc.player.getHealth() < Modules.AUTO_EAT.f("hp") && hunger < 20;
        if (eating) {
            ItemStack cur = mc.player.getInventory().getStack(SLOT.get(mc.player.getInventory()));
            if (!low || !food(cur) || mc.currentScreen != null) {
                stopEating(mc);
                return;
            }
            mc.options.useKey.setPressed(true);
            return;
        }
        if (!low || mc.currentScreen != null || mc.player.isUsingItem() || mc.player.getAbilities().creativeMode) return;
        PlayerInventory inv = mc.player.getInventory();
        int best = -1;
        for (int i = 0; i < 9; i++) if (food(inv.getStack(i))) {
            best = i;
            break;
        }
        if (best < 0) return;
        eatPrev = SLOT.get(inv);
        SLOT.set(inv, best);
        eating = true;
        mc.options.useKey.setPressed(true);
    }

    private static void stopEating(MinecraftClient mc) {
        if (!eating) return;
        eating = false;
        mc.options.useKey.setPressed(false);
        if (eatPrev >= 0 && mc.player != null) SLOT.set(mc.player.getInventory(), eatPrev);
        eatPrev = -1;
    }

    /** Выбранный слот хотбара (в 1.21.11 поле закрыто методами). */
    interface Slot {
        int get(PlayerInventory inv);
        void set(PlayerInventory inv, int slot);
    }

    static final Slot SLOT = new Slot() {
        public int get(PlayerInventory inv) { return inv.getSelectedSlot(); }
        public void set(PlayerInventory inv, int slot) { inv.setSelectedSlot(slot); }
    };
}
