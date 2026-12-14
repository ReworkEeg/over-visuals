package dev.overvisuals.visual;

import dev.overvisuals.Compat;
import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Функции игрока и утилиты v93: Freelook, Toggle Sneak, Auto Respawn, Auto GG, Auto Tool, Chat+, Screenshot+, клавиши функций. */
public final class PlayerPlus {
    private PlayerPlus() { }

    // ===================== клавиши функций =====================
    private static final Set<String> HELD = new HashSet<>();

    /** Зажата ли клавиша/кнопка мыши из настройки-бинда. */
    public static boolean down(int code) {
        long h = MinecraftClient.getInstance().getWindow().getHandle();
        if (code <= -100) return org.lwjgl.glfw.GLFW.glfwGetMouseButton(h, -100 - code) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (code < 0) return false;
        return org.lwjgl.glfw.GLFW.glfwGetKey(h, code) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    private static void binds(MinecraftClient mc) {
        boolean free = mc.currentScreen == null && mc.player != null;
        for (Module m : Modules.ALL) {
            if (m.key == -1) continue;
            boolean d = free && down(m.key);
            if (d && HELD.add(m.id)) {
                m.enabled = !m.enabled;
                Config.save();
            } else if (!d) HELD.remove(m.id);
        }
    }

    // ===================== общий тик =====================
    public static void tick(MinecraftClient mc) {
        binds(mc);
        freelookTick(mc);
        if (mc.player == null || mc.world == null) return;
        sneak(mc);
        respawn(mc);
        gg(mc);
        autoToolBack(mc);
        screenshot(mc);
    }

    // ===================== Freelook =====================
    public static float lookYaw, lookPitch;
    private static boolean active, keyWas, toggled;
    private static Perspective before;

    public static boolean freelook() { return active; }

    public static void look(double dx, double dy) {
        lookYaw += (float) dx * 0.15f;
        lookPitch = Math.max(-90, Math.min(90, lookPitch + (float) dy * 0.15f * (Compat.invertY() ? -1 : 1)));
    }

    private static void freelookTick(MinecraftClient mc) {
        Module m = Modules.FREELOOK;
        boolean want = false;
        if (m.enabled && mc.player != null && mc.currentScreen == null) {
            boolean d = down(m.get("key").i());
            if (m.i("mode") == 1) {
                if (d && !keyWas) toggled = !toggled;
                want = toggled;
            } else want = d;
            keyWas = d;
        } else if (mc.currentScreen == null) {
            toggled = false;
            keyWas = false;
        } else want = active; // в открытом окне режим не меняем
        if (want && !active) {
            active = true;
            lookYaw = mc.player.getYaw();
            lookPitch = mc.player.getPitch();
            before = mc.options.getPerspective();
            if (m.on("third") && before.isFirstPerson()) mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        } else if (!want && active) {
            active = false;
            if (before != null) mc.options.setPerspective(before);
        }
    }

    // ===================== Toggle Sneak =====================
    private static boolean sneaking, sneakKeyWas;

    public static boolean sneakShown() { return Modules.TOGGLE_SNEAK.enabled && sneaking && Modules.TOGGLE_SNEAK.on("show"); }

    private static void sneak(MinecraftClient mc) {
        if (!Modules.TOGGLE_SNEAK.enabled) {
            if (sneaking) {
                sneaking = false;
                mc.options.sneakKey.setPressed(false);
            }
            return;
        }
        int code = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(mc.options.sneakKey).getCode();
        boolean d = mc.currentScreen == null && down(code);
        if (d && !sneakKeyWas) sneaking = !sneaking;
        sneakKeyWas = d;
        if (mc.player.getAbilities().flying || mc.player.isTouchingWater()) {
            if (sneaking && !d) mc.options.sneakKey.setPressed(false);
            return;
        }
        if (sneaking) mc.options.sneakKey.setPressed(true);
    }

    // ===================== Auto Respawn =====================
    private static long deadSince;

    private static void respawn(MinecraftClient mc) {
        if (!Modules.AUTO_RESPAWN.enabled || !(mc.currentScreen instanceof DeathScreen)) {
            deadSince = 0;
            return;
        }
        long now = System.currentTimeMillis();
        if (deadSince == 0) {
            deadSince = now;
            if (Modules.AUTO_RESPAWN.on("coords")) {
                var p = Compat.pos(mc.player);
                mc.player.sendMessage(Text.literal(String.format(Locale.ROOT, "Over Visuals: вы умерли на %d %d %d",
                        (int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z))).formatted(Formatting.GRAY), false);
            }
        }
        if (now - deadSince >= Modules.AUTO_RESPAWN.f("delay") * 1000) {
            mc.player.requestRespawn();
            mc.setScreen(null);
            deadSince = 0;
        }
    }

    // ===================== Auto GG =====================
    private static long ggAt, ggLast;

    /** Каждое сообщение чата: ищем слова конца игры. */
    public static void onMessage(String text) {
        if (!Modules.AUTO_GG.enabled || text == null) return;
        String low = text.toLowerCase(Locale.ROOT);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && low.contains("<" + mc.player.getName().getString().toLowerCase(Locale.ROOT) + ">")) return;
        for (String w : Modules.AUTO_GG.get("words").text.split(";")) {
            String k = w.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty() && low.contains(k)) {
                long now = System.currentTimeMillis();
                if (now - ggLast > 15000 && ggAt == 0) ggAt = now + (long) (Modules.AUTO_GG.f("delay") * 1000);
                return;
            }
        }
    }

    private static void gg(MinecraftClient mc) {
        if (ggAt == 0 || System.currentTimeMillis() < ggAt) return;
        ggAt = 0;
        ggLast = System.currentTimeMillis();
        String msg = Modules.AUTO_GG.get("message").text.trim();
        if (!msg.isEmpty() && mc.getNetworkHandler() != null) mc.getNetworkHandler().sendChatMessage(msg);
    }

    // ===================== Auto Tool =====================
    private static int prevSlot = -1;
    private static long toolAt;

    /** Начали ломать блок: берём лучший инструмент из хотбара. */
    public static void onAttackBlock(BlockPos pos) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Modules.AUTO_TOOL.enabled || mc.player == null || mc.world == null || mc.player.isCreative()) return;
        BlockState st = mc.world.getBlockState(pos);
        if (st.isAir()) return;
        int cur = Compat.slot(mc.player), best = cur;
        float bestSpeed = mc.player.getInventory().getStack(cur).getMiningSpeedMultiplier(st);
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getStack(i);
            if (!Modules.AUTO_TOOL.on("sword") && s.getItem().toString().contains("sword")) continue;
            if (s.isDamageable() && s.getMaxDamage() - s.getDamage() < 3) continue; // не ломаем последний инструмент
            float sp = s.getMiningSpeedMultiplier(st);
            if (sp > bestSpeed + 0.01f) {
                bestSpeed = sp;
                best = i;
            }
        }
        if (best != cur) {
            if (prevSlot < 0) prevSlot = cur;
            Compat.setSlot(mc.player, best);
        }
        toolAt = System.currentTimeMillis();
    }

    private static void autoToolBack(MinecraftClient mc) {
        if (prevSlot < 0) return;
        if (!Modules.AUTO_TOOL.enabled || !Modules.AUTO_TOOL.on("back")) {
            prevSlot = -1;
            return;
        }
        boolean breaking = mc.interactionManager != null && mc.interactionManager.isBreakingBlock();
        if (!breaking && !mc.options.attackKey.isPressed() && System.currentTimeMillis() - toolAt > 300) {
            Compat.setSlot(mc.player, prevSlot);
            prevSlot = -1;
        }
    }

    // ===================== Chat+ =====================
    public record ChatResult(Text text, boolean removeLast) { }

    private static String lastRaw = "";
    private static int repeat = 1;

    public static boolean chatHistory() { return Modules.CHAT_PLUS.enabled && Modules.CHAT_PLUS.on("history"); }

    public static ChatResult chat(Text message) {
        onMessage(message.getString());
        Module m = Modules.CHAT_PLUS;
        if (!m.enabled) return new ChatResult(message, false);
        String raw = message.getString();
        boolean remove = false;
        Text out = message;
        if (m.on("stack") && raw.equals(lastRaw) && !raw.isBlank()) {
            repeat++;
            remove = true;
            out = Text.empty().append(message).append(Text.literal(" x" + repeat).formatted(Formatting.GRAY));
        } else repeat = 1;
        lastRaw = raw;
        if (m.on("time")) {
            String t = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            out = Text.empty().append(Text.literal(t + " ").formatted(Formatting.DARK_GRAY)).append(out);
        }
        return new ChatResult(out, remove);
    }

    // ===================== Screenshot+ =====================
    private static boolean shotKeyWas, bindWas;
    private static long shotWatch, shotSince;
    public static volatile File shot;
    public static volatile long shotAt;

    private static void screenshot(MinecraftClient mc) {
        if (!Modules.SCREENSHOT.enabled) return;
        int code = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(mc.options.screenshotKey).getCode();
        boolean d = down(code);
        long now = System.currentTimeMillis();
        if (d && !shotKeyWas) {
            shotWatch = now + 4000;
            shotSince = now - 1000;
        }
        shotKeyWas = d;
        // своя клавиша скриншота (не в чате и не при вводе текста)
        boolean bd = Modules.SCREENSHOT.get("key").down()
                && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen);
        if (bd && !bindWas) {
            shotWatch = now + 4000;
            shotSince = now - 1000;
            try {
                dev.overvisuals.Compat.screenshot(mc, msg -> {
                    if (Modules.SCREENSHOT.on("chat")) mc.execute(() -> mc.inGameHud.getChatHud().addMessage(msg));
                });
            } catch (Throwable e) {
                System.err.println("[Over Visuals] Скриншот не удался: " + e);
            }
        }
        bindWas = bd;
        if (shotWatch == 0 || now % 250 > 60) return;
        if (now > shotWatch) {
            shotWatch = 0;
            return;
        }
        File dir = new File(mc.runDirectory, "screenshots");
        File[] files = dir.listFiles((f, n) -> n.endsWith(".png"));
        if (files == null) return;
        File newest = null;
        for (File f : files) if (f.lastModified() >= shotSince && (newest == null || f.lastModified() > newest.lastModified())) newest = f;
        if (newest == null || newest.length() == 0) return;
        shotWatch = 0;
        File got = newest;
        shot = got;
        shotAt = now;
        if (Modules.SCREENSHOT.on("copy")) copy(got);
    }

    private static void copy(File f) {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(300);
                String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
                String path = f.getAbsolutePath().replace("'", "''");
                ProcessBuilder pb;
                if (os.contains("win")) {
                    pb = new ProcessBuilder("powershell", "-NoProfile", "-STA", "-Command",
                            "Add-Type -AssemblyName System.Windows.Forms; Add-Type -AssemblyName System.Drawing; "
                                    + "[System.Windows.Forms.Clipboard]::SetImage([System.Drawing.Image]::FromFile('" + path + "'))");
                } else if (os.contains("mac")) {
                    pb = new ProcessBuilder("osascript", "-e", "set the clipboard to (read (POSIX file \"" + f.getAbsolutePath() + "\") as «class PNGf»)");
                } else {
                    pb = new ProcessBuilder("sh", "-c", "xclip -selection clipboard -t image/png -i \"$0\"", f.getAbsolutePath());
                }
                pb.redirectErrorStream(true);
                Process p = pb.start();
                p.getInputStream().readAllBytes();
                p.waitFor();
            } catch (Throwable ignored) { }
        }, "Over Visuals screenshot copy");
        t.setDaemon(true);
        t.start();
    }
}
