package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.Combat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

public final class Hud {
    static final int WHITE = 0xFFF5F5F5, GREY = 0xFF8B8B90;
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private static float shownHealth, lagHealth, shownAbsorb, appear, hurtFlash;
    private static LivingEntity shownFor, lastTarget;
    private static long last = System.nanoTime();

    /** Где сейчас нарисован каждый элемент (пиксели экрана) - для редактора HUD. */
    public static final java.util.Map<Module, float[]> RECTS = new java.util.LinkedHashMap<>();

    /** Открыт ли редактор HUD (элементы показываются даже пустыми). */
    public static boolean editing() {
        return MinecraftClient.getInstance().currentScreen instanceof HudEditor;
    }

    public static void render(DrawContext ctx) {
        LiquidGlass.newFrame();
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        QuickHud.dt = dt;
        RECTS.clear();
        if (mc.player == null || mc.options.hudHidden || mc.inGameHud.getDebugHud().shouldShowDebugHud()) return;
        if (Modules.WATERMARK.enabled) watermark(ctx, mc);
        if (Modules.TARGET_HUD.enabled) {
            LivingEntity target = Combat.target(mc);
            // при открытом чате, меню или редакторе показываем себя, чтобы было удобно настраивать позицию
            if (target == null && (mc.currentScreen instanceof ChatScreen || editing())) target = mc.player;
            // плавное появление и исчезание панели
            if (target != null) lastTarget = target;
            appear = Math.max(0, Math.min(1, appear + (target != null ? dt / 0.18f : -dt / 0.22f)));
            if (lastTarget != null && appear > 0.01f) targetHud(ctx, mc, lastTarget, dt);
            if (appear <= 0) lastTarget = null;
        }
        HudElements.render(ctx, mc, dt);
        HudPlus.render(ctx, mc);
        if (Modules.HOTKEYS.enabled) QuickHud.hotkeys(ctx, mc);
        if (Modules.STAFF.enabled) QuickHud.staff(ctx, mc);
        if (mc.currentScreen instanceof ChatScreen) HudDrag.outline(ctx); // в чате элементы можно тянуть мышью
    }

    static float scale(MinecraftClient mc, Module m) {
        return Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f) * m.f("size") / 100f
                * Modules.MENU.f("hudScale") / 100f;
    }

    /** Основа всех панелей HUD: тёмная или стеклянная, см. {@link Theme}. */
    static void panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, float a) {
        Theme.panel(ctx, x, y, w, h, r, s, a);
    }

    /** Маленький значок Over Visuals - шестиугольник. */
    static void logo(DrawContext ctx, float cx, float cy, float r, float s, int color) {
        for (int i = 0; i < 6; i++) {
            double a1 = Math.PI / 3 * i + Math.PI / 6, a2 = Math.PI / 3 * (i + 1) + Math.PI / 6;
            Draw.line(ctx, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r,
                    cx + (float) Math.cos(a2) * r, cy + (float) Math.sin(a2) * r, 2.2f * s, color);
        }
        Draw.circle(ctx, cx, cy, r * 0.32f, color);
    }

    static float pos(float percent, float screen, float size) {
        return Math.round(Math.max(0, Math.min(screen - size, screen * percent / 100f)));
    }

    private static void watermark(DrawContext ctx, MinecraftClient mc) {
        if (QuickHud.on()) {
            QuickHud.watermark(ctx, mc);
            return;
        }
        Module m = Modules.WATERMARK;
        float s = scale(mc, m);
        if (m.i("style") == 4) {
            ModernIsland.render(ctx, mc, m, s);
            return;
        }
        if (m.i("style") == 0) {
            Island.render(ctx, mc, m, s);
            return;
        }
        int style = m.i("style") - 1;
        Fonts.Atlas f = Fonts.get(Math.round(14 * s));
        String nick = m.on("nick") && style == 0 ? mc.player.getName().getString() : null;
        String title = m.get("title").text.isBlank() ? "Over Visuals" : m.get("title").text;
        int fpsValue = mc.getCurrentFps();
        String fps = m.on("fps") && style != 2 ? fpsValue + " FPS" : null;
        net.minecraft.client.network.PlayerListEntry entry = mc.getNetworkHandler() == null ? null
                : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        String ping = !m.on("ping") || style == 2 || entry == null || mc.isInSingleplayer() ? null : entry.getLatency() + " ms";
        String time = m.on("time") && style != 2 ? java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) : null;
        String server = null;
        if (m.on("server") && style == 0) {
            server = mc.isInSingleplayer() || mc.getCurrentServerEntry() == null ? "Одиночная игра" : mc.getCurrentServerEntry().address;
        }
        float gap = 22 * s;
        // собираем строку из кусков: ник | логотип + надпись | FPS | пинг | время | сервер
        java.util.List<String> tail = new java.util.ArrayList<>();
        if (fps != null) tail.add(fps);
        if (ping != null) tail.add(ping);
        if (time != null) tail.add(time);
        if (server != null) tail.add(server);
        float w = 16 * s + 20 * s + f.width(title);
        if (nick != null) w += 26 * s + f.width(nick) + gap;
        for (String t : tail) w += gap + f.width(t) + (t == fps ? 14 * s : 0);
        float h = 32 * s;
        float x = pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        float a = m.f("alpha") / 100f;
        RECTS.put(m, new float[]{x, y, w, h});

        Draw.begin(ctx);
        panel(ctx, x, y, w, h, 10 * s, s, a);

        float cy = y + h / 2, ty = cy - f.lineHeight / 2f;
        float tx = x + 10 * s;
        if (nick != null) {
            Draw.circle(ctx, tx + 8 * s, cy, 12.2f * s, 0xFF3A3A40);
            Draw.face(ctx, dev.overvisuals.Compat.skin(mc.player), tx + 8 * s, cy, 11 * s);
            tx += 26 * s;
            Draw.text(ctx, f, nick, tx, ty, WHITE);
            tx += f.width(nick);
            Draw.circle(ctx, tx + gap / 2, cy, 2 * s, GREY);
            tx += gap;
        }
        logo(ctx, tx + 7 * s, cy, 7 * s, s, WHITE);
        tx += 20 * s;
        Draw.text(ctx, f, title, tx, ty, WHITE);
        tx += f.width(title);
        for (String t : tail) {
            Draw.circle(ctx, tx + gap / 2, cy, 2 * s, GREY);
            tx += gap;
            if (t == fps) {
                // цветная точка: зелёная - плавно, жёлтая - средне, красная - лагает
                int fc = fpsValue >= 60 ? 0xFF5CDC78 : fpsValue >= 30 ? 0xFFF2C230 : 0xFFF0453A;
                Draw.circle(ctx, tx + 4 * s, cy, 4.5f * s, Draw.alpha(fc, 0.25f));
                Draw.circle(ctx, tx + 4 * s, cy, 2.6f * s, fc);
                tx += 14 * s;
                Draw.text(ctx, f, t, tx, ty, WHITE);
            } else {
                Draw.text(ctx, f, t, tx, ty, GREY);
            }
            tx += f.width(t);
        }
        Draw.end(ctx);
        Island.plate(ctx, mc, m, s, x + w / 2, y + h, w);
    }

    private static int hurtTint(float hurt) {
        int base = 0xFF202024;
        if (hurt <= 0) return base;
        int r = (int) (0x20 + (0x90 - 0x20) * hurt), g = (int) (0x20 * (1 - hurt) + 0x18 * hurt), b = (int) (0x24 * (1 - hurt) + 0x1C * hurt);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static void targetHud(DrawContext ctx, MinecraftClient mc, LivingEntity t, float dt) {
        if (Modules.TARGET_HUD.i("style") == 0) {
            compactHud(ctx, mc, t, dt);
            return;
        }
        targetRing(ctx, mc, t, dt);
    }

    /** Компактный вид: голова, имя, сердце с HP, полоска здоровья; над панелью - предмет в руке и броня. */
    private static void compactHud(DrawContext ctx, MinecraftClient mc, LivingEntity t, float dt) {
        Module m = Modules.TARGET_HUD;
        float s = scale(mc, m);
        Fonts.Atlas f = Fonts.get(Math.round(14 * s)), small = Fonts.get(Math.round(12 * s));
        String name = t.getName().getString();
        float w = Math.max(170 * s, 66 * s + f.width(name) + 14 * s), h = 50 * s, slot = 22 * s, gap = 4 * s;
        float x = pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h + slot + gap) + slot + gap;
        float a = m.f("alpha") / 100f;
        RECTS.put(m, new float[]{x, y - slot - gap, w, h + slot + gap});
        float hp = Math.max(0, t.getHealth()), max = Math.max(1, t.getMaxHealth());
        if (shownFor != t) {
            shownFor = t;
            shownHealth = lagHealth = hp;
        }
        shownHealth += (hp - shownHealth) * Math.min(1, dt * 12);
        lagHealth = Math.max(shownHealth, lagHealth + (hp - lagHealth) * Math.min(1, dt * 3));
        if (t.hurtTime > 0 && t.hurtTime >= t.maxHurtTime - 1) hurtFlash = 1;
        hurtFlash = Math.max(0, hurtFlash - dt * 3.5f);
        float show = 1 - (1 - appear) * (1 - appear);
        Draw.begin(ctx);
        Draw.fade = show;
        int bg = Draw.alpha(0xFF0E0E11, Math.max(0.55f, a));
        Draw.round(ctx, x, y, w, h, 10 * s, bg);
        // голова: скруглённый квадрат
        float hs = 34 * s, hx = x + 8 * s, hy = y + 8 * s;
        if (t instanceof AbstractClientPlayerEntity p) {
            net.minecraft.util.Identifier skin = dev.overvisuals.Compat.skin(p);
            for (int layer = 0; layer < 2; layer++) {
                float u0 = layer == 0 ? 8 / 64f : 40 / 64f;
                Draw.image(ctx, skin, hx, hy, hs, hs, 7 * s, (px, py) -> new float[]{u0 + (px - hx) / hs * 8 / 64f, 8 / 64f + (py - hy) / hs * 8 / 64f},
                        0xFFFFFFFF);
            }
            if (hurtFlash > 0) Draw.round(ctx, hx, hy, hs, hs, 7 * s, Draw.alpha(0xFFE02828, hurtFlash * 0.5f));
        } else Draw.round(ctx, hx, hy, hs, hs, 7 * s, hurtTint(hurtFlash));
        float tx = hx + hs + 10 * s;
        Draw.text(ctx, f, name, tx, y + 7 * s, WHITE);
        // сердце и число
        float cy = y + 30 * s, hr = 3.4f * s, hxx = tx + hr;
        int red = 0xFFFF4D5E;
        Draw.circle(ctx, hxx - hr * 0.55f, cy - hr * 0.25f, hr * 0.62f, red);
        Draw.circle(ctx, hxx + hr * 0.55f, cy - hr * 0.25f, hr * 0.62f, red);
        Draw.poly(ctx, new float[]{hxx - hr * 1.12f, hxx + hr * 1.12f, hxx}, new float[]{cy, cy, cy + hr * 1.15f}, red);
        String hpText = String.format(java.util.Locale.ROOT, hp >= 10 ? "%.0f" : "%.1f", hp);
        Draw.text(ctx, small, hpText, hxx + hr * 2, cy - small.lineHeight / 2f - 0.5f * s, hurtFlash > 0.3f ? 0xFFFF8A8A : WHITE);
        // полоска здоровья
        float bx = tx, bw = x + w - 10 * s - tx, by = y + h - 11 * s, bh = 4 * s;
        Draw.round(ctx, bx, by, bw, bh, bh / 2, 0xFF26262C);
        float lag = Math.min(1, lagHealth / max), cur = Math.min(1, shownHealth / max);
        if (lag > 0.01f) Draw.round(ctx, bx, by, bw * lag, bh, bh / 2, 0xFFB8434A);
        if (cur > 0.01f) Draw.gradient(ctx, bx, by, Math.max(bh, bw * cur), bh, bh / 2, 0xFFFFFFFF, 0xFFDADAE0);
        // ячейки предметов над панелью
        ItemStack[] items = {t.getMainHandStack(), t.getEquippedStack(EquipmentSlot.HEAD), t.getEquippedStack(EquipmentSlot.CHEST),
                t.getEquippedStack(EquipmentSlot.LEGS), t.getEquippedStack(EquipmentSlot.FEET)};
        int shown = 0;
        for (ItemStack st : items) if (!st.isEmpty()) shown++;
        float ix = x;
        for (ItemStack st : items) {
            if (st.isEmpty()) continue;
            Draw.round(ctx, ix, y - slot - gap, slot, slot, 6 * s, bg);
            ix += slot + gap;
        }
        Draw.end(ctx);
        Draw.fade = 1f;
        if (!(t instanceof AbstractClientPlayerEntity) && show > 0.6f) {
            // модель моба с его текстурой, вписанная в квадрат головы (координаты GUI)
            double gs = mc.getWindow().getScaleFactor();
            int x1 = (int) (hx / gs), y1 = (int) (hy / gs), x2 = (int) ((hx + hs) / gs), y2 = (int) ((hy + hs) / gs);
            float fit = Math.max(0.6f, Math.max(t.getHeight(), t.getWidth() * 1.4f));
            int size = Math.max(1, (int) ((y2 - y1) * 0.85f / fit));
            InventoryScreen.drawEntity(ctx, x1, y1, x2, y2, size, 0.0625f, (x1 + x2) / 2f + 20, (y1 + y2) / 2f, t);
        }
        if (show > 0.6f && shown > 0) {
            Draw.begin(ctx);
            ix = x;
            for (ItemStack st : items) {
                if (st.isEmpty()) continue;
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(ix + 3 * s, y - slot - gap + 3 * s);
                float k = 16 * s / 16f;
                ctx.getMatrices().scale(k, k);
                ctx.drawItem(st, 0, 0);
                ctx.getMatrices().popMatrix();
                ix += slot + gap;
            }
            Draw.end(ctx);
        }
    }

    private static void targetRing(DrawContext ctx, MinecraftClient mc, LivingEntity t, float dt) {
        Module m = Modules.TARGET_HUD;
        float s = scale(mc, m);
        Fonts.Atlas f = Fonts.get(Math.round(14 * s));
        boolean player = t instanceof PlayerEntity;
        String name = t.getName().getString();
        float w = Math.max(260 * s, 160 * s + f.width(name));
        float h = (player ? 80 : 58) * s;
        float x = pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        float a = m.f("alpha") / 100f;
        RECTS.put(m, new float[]{x, y, w, h});

        float hp = Math.max(0, t.getHealth());
        float max = Math.max(1, t.getMaxHealth());
        if (shownFor != t) {
            shownFor = t;
            shownHealth = lagHealth = hp;
        }
        shownHealth += (hp - shownHealth) * Math.min(1, dt * 12);
        lagHealth = Math.max(shownHealth, lagHealth + (hp - lagHealth) * Math.min(1, dt * 3));
        shownAbsorb += (t.getAbsorptionAmount() - shownAbsorb) * Math.min(1, dt * 10);
        if (t.hurtTime > 0 && t.hurtTime >= t.maxHurtTime - 1) hurtFlash = 1;
        hurtFlash = Math.max(0, hurtFlash - dt * 3.5f);

        // появление: лёгкое увеличение из 92% и проявление
        float show = 1 - (1 - appear) * (1 - appear);
        float zoom = 0.92f + 0.08f * show;
        Draw.begin(ctx);
        Draw.fade = show;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + w / 2, y + h / 2);
        ctx.getMatrices().scale(zoom, zoom);
        ctx.getMatrices().translate(-(x + w / 2), -(y + h / 2));
        panel(ctx, x, y, w, h, 12 * s, s, a);
        if (t instanceof AbstractClientPlayerEntity p) {
            Draw.circle(ctx, x + 29 * s, y + 29 * s, 22.5f * s, 0xFF3A3A40);
            Draw.face(ctx, dev.overvisuals.Compat.skin(p), x + 29 * s, y + 29 * s, 21 * s);
            if (hurtFlash > 0) Draw.circle(ctx, x + 29 * s, y + 29 * s, 21 * s, Draw.alpha(0xFFE02828, hurtFlash * 0.55f));
        } else {
            Draw.round(ctx, x + 8 * s, y + 8 * s, 42 * s, 42 * s, 9 * s, hurtTint(hurtFlash));
        }
        Draw.text(ctx, f, name, x + 60 * s, y + 10 * s, WHITE);
        Fonts.Atlas small = Fonts.get(Math.round(11 * s));
        float dist = mc.player == t ? 0 : mc.player.distanceTo(t);
        String sub = dist > 0 ? String.format(java.util.Locale.ROOT, "%.1f м", dist) : "Вы";
        if (t.getAbsorptionAmount() > 0) sub += String.format(java.util.Locale.ROOT, "  +%.0f", t.getAbsorptionAmount());
        Draw.text(ctx, small, sub, x + 60 * s, y + 32 * s, GREY);

        // здоровье: круг в круге справа - кольцо убывает при уроне, ушедшая часть тает красным
        float rr = Math.min(24 * s, h / 2 - 8 * s), cx = x + w - rr - 14 * s, cyy = y + h / 2;
        double top = -Math.PI / 2, full = Math.PI * 2;
        Draw.circle(ctx, cx, cyy, rr + 7 * s, 0xFF141417);
        Draw.arc(ctx, cx, cyy, rr, 6 * s, top, full - 0.001, 0xFF232327);
        float lag = Math.min(1, lagHealth / max), cur = Math.min(1, shownHealth / max);
        if (lag > 0.002f) Draw.arc(ctx, cx, cyy, rr, 6 * s, top, full * lag, 0xFFB8434A);
        if (cur > 0.002f) {
            Draw.arc(ctx, cx, cyy, rr, 10 * s, top, full * cur, Draw.alpha(WHITE, 0.12f)); // свечение
            Draw.arc(ctx, cx, cyy, rr, 6 * s, top, full * cur, hurtFlash > 0.3f ? 0xFFFF8A8A : WHITE);
        }
        if (shownAbsorb > 0.05f) {
            Draw.arc(ctx, cx, cyy, rr - 7 * s, 2.5f * s, top, full * Math.min(1, shownAbsorb / max), 0xFFF2C230);
        }
        Fonts.Atlas big = Fonts.get(Math.round(16 * s));
        String hpText = String.format(java.util.Locale.ROOT, hp >= 10 ? "%.0f" : "%.1f", hp);
        Draw.text(ctx, big, hpText, cx - big.width(hpText) / 2f, cyy - big.lineHeight / 2f - 4 * s, hurtFlash > 0.3f ? 0xFFFF6A6A : WHITE);
        Draw.text(ctx, small, "HP", cx - small.width("HP") / 2f, cyy + 6 * s, GREY);
        ctx.getMatrices().popMatrix();
        Draw.end(ctx);
        Draw.fade = 1f;

        double gs = mc.getWindow().getScaleFactor();
        if (!(t instanceof AbstractClientPlayerEntity)) {
            // модель моба с его текстурой, вписанная в квадрат (координаты GUI)
            int x1 = (int) ((x + 8 * s) / gs), y1 = (int) ((y + 8 * s) / gs);
            int x2 = (int) ((x + 50 * s) / gs), y2 = (int) ((y + 50 * s) / gs);
            float fit = Math.max(0.6f, Math.max(t.getHeight(), t.getWidth() * 1.4f));
            int size = Math.max(1, (int) ((y2 - y1) * 0.85f / fit));
            InventoryScreen.drawEntity(ctx, x1, y1, x2, y2, size, 0.0625f, (x1 + x2) / 2f + 20, (y1 + y2) / 2f, t);
        }
        if (player && appear > 0.6f) {
            Draw.begin(ctx);
            for (int i = 0; i < SLOTS.length; i++) {
                float ix = x + (8 + i * 23) * s, iy = y + 56 * s;
                Draw.round(ctx, ix, iy, 20 * s, 20 * s, 5 * s, 0xFF1C1C20);
                ItemStack stack = t.getEquippedStack(SLOTS[i]);
                if (stack.isEmpty()) continue;
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(ix + 2 * s, iy + 2 * s);
                float k = 16 * s / 16f;
                ctx.getMatrices().scale(k, k);
                ctx.drawItem(stack, 0, 0);
                ctx.getMatrices().popMatrix();
            }
            Draw.end(ctx);
        }
    }
}
