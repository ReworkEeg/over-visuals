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
        PREV.clear();
        PREV.putAll(RECTS);
        gameZones(MinecraftClient.getInstance());
        RECTS.clear();
        if (mc.player == null || mc.options.hudHidden || mc.inGameHud.getDebugHud().shouldShowDebugHud()) return;
        if (Modules.WATERMARK.enabled) watermark(ctx, mc);
        if (Modules.TARGET_HUD.enabled && Modules.TARGET_HUD.i("style") != 2) { // вид «3D у цели» рисуется в мире: visual/TargetPlate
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
        if (mc.currentScreen instanceof ChatScreen) HudDrag.outline(ctx, false); // в чате элементы можно тянуть мышью
    }

    static float scale(MinecraftClient mc, Module m) {
        return Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f) * m.f("size") / 100f
                * Modules.MENU.f("hudScale") / 100f;
    }

    /** Основа всех панелей HUD: тёмная или стеклянная, см. {@link Theme}. */
    static void panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, float a) {
        Theme.panel(ctx, x, y, w, h, r, s, a);
    }

    private static final java.util.Map<Integer, net.minecraft.util.Identifier> LOGO = new java.util.HashMap<>();

    /** Картинка логотипа нужной величины. Берётся прямо из мода: на экране загрузки ресурсов игры ещё нет. */
    private static net.minecraft.util.Identifier logoTexture(int size) {
        return LOGO.computeIfAbsent(size, n -> {
            net.minecraft.util.Identifier id = net.minecraft.util.Identifier.of("overvisuals", "dyn/logo_" + n);
            try (var in = Hud.class.getResourceAsStream("/assets/overvisuals/textures/gui/logo_" + n + ".png")) {
                var img = net.minecraft.client.texture.NativeImage.read(in);
                var tex = new net.minecraft.client.texture.NativeImageBackedTexture(img);
                tex.setFilter(true, false);
                MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
            } catch (Exception e) {
                System.err.println("[Over Visuals] Логотип: " + e);
            }
            return id;
        });
    }

    /** Логотип Over Visuals: стеклянный шестиугольник с OV, на мелких размерах - упрощённый. r - радиус шестиугольника.
     *  Цвет берётся от меню, из color - только прозрачность. */
    static void logo(DrawContext ctx, float cx, float cy, float r, float s, int color) {
        float d = r * 2.12f, x = Math.round(cx - d / 2), y = Math.round(cy - d / 2);
        Draw.image(ctx, logoTexture(d <= 26 ? 24 : d <= 52 ? 48 : d <= 110 ? 96 : 256), x, y, d, d, 0, (px, py) -> new float[]{(px - x) / d, (py - y) / d},
                color & 0xFF000000 | Theme.logo() & 0xFFFFFF);
    }

    /** Сдвиг панелей, чтобы они не налезали друг на друга (плавно). */
    private static final java.util.Map<Module, float[]> SHIFT = new java.util.HashMap<>();
    /** Прямоугольники прошлого кадра: панели, которые рисуются позже, тоже надо обходить. */
    static final java.util.Map<Module, float[]> PREV = new java.util.HashMap<>();
    /** Панели, которые сами уступают место (остальные - закреплённые: Island, строка информации и т.п.). */
    private static final java.util.Set<Module> MOVABLE = new java.util.HashSet<>();

    /** Рабочие элементы игры (хотбар со шкалами, видимый чат) - панели HUD их обходят. В пикселях окна. */
    static final java.util.List<float[]> ZONES = new java.util.ArrayList<>();

    private static void gameZones(MinecraftClient mc) {
        ZONES.clear();
        if (mc.player == null || mc.options.hudHidden) return;
        float g = (float) mc.getWindow().getScaleFactor();
        float sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        // хотбар, сердца, броня, голод, опыт (в креативе - только хотбар)
        float hh = mc.interactionManager != null && mc.interactionManager.hasStatusBars() ? 56 : 26;
        ZONES.add(new float[]{(sw / 2 - 122) * g, (sh - hh) * g, 244 * g, hh * g});
        // чат: открытый - все видимые строки, закрытый - только свежие сообщения
        var chat = mc.inGameHud.getChatHud();
        if (chat instanceof dev.overvisuals.mixin.ChatHudAccess a) {
            int lines = 0, max = chat.getVisibleLineCount(), now = mc.inGameHud.getTicks();
            boolean open = chat.isChatFocused();
            for (var v : a.overvisuals$visible()) {
                if (lines >= max) break;
                if (open || now - v.addedTime() < 200) lines++;
                else break;
            }
            if (open) lines = Math.max(lines, 1);
            if (lines > 0) {
                double sc = a.overvisuals$scale();
                float cw = a.overvisuals$width() + 12, ch = (float) (lines * 9 * sc) + 4; // ширина уже с учётом масштаба чата
                float bottom = sh - 40 + (open ? 26 : 0);
                ZONES.add(new float[]{0, (bottom - ch - (open ? 26 : 0)) * g, cw * g, (ch + (open ? 26 : 0)) * g});
            }
        }
    }

    private static float[] overlap(Module m, float x, float y, float w, float h) {
        for (float[] r : ZONES)
            if (x < r[0] + r[2] && x + w > r[0] && y < r[1] + r[3] && y + h > r[1]) return r;
        for (var e : RECTS.entrySet()) {
            if (e.getKey() == m) continue;
            float[] r = e.getValue();
            if (x < r[0] + r[2] && x + w > r[0] && y < r[1] + r[3] && y + h > r[1]) return r;
        }
        for (var e : PREV.entrySet()) { // закреплённые панели, которые в этом кадре ещё не нарисованы
            Module k = e.getKey();
            if (k == m || MOVABLE.contains(k) || RECTS.containsKey(k)) continue;
            float[] r = e.getValue();
            if (x < r[0] + r[2] && x + w > r[0] && y < r[1] + r[3] && y + h > r[1]) return r;
        }
        return null;
    }

    /**
     * Занять место на экране: если панель налезает на уже нарисованную, она отъезжает вниз (в верхней половине экрана)
     * или вверх (в нижней), а если по вертикали места нет - вбок. В редакторе HUD - ровно где поставили.
     * @return {x, y}, по которым рисовать
     */
    static float[] claim(Module m, float x, float y, float w, float h) {
        MOVABLE.add(m);
        MinecraftClient mc = MinecraftClient.getInstance();
        float tx = x, ty = y;
        if (!editing()) {
            float sw = mc.getWindow().getFramebufferWidth(), sh = mc.getWindow().getFramebufferHeight();
            float gap = 4 * Math.max(0.75f, sh / 720f);
            if (overlap(m, x, y, w, h) != null) {
                // ближайшее свободное место: над, под, слева или справа от любой другой панели
                java.util.List<float[]> obst = new java.util.ArrayList<>(RECTS.values());
                obst.addAll(ZONES);
                for (var e : PREV.entrySet())
                    if (e.getKey() != m && !MOVABLE.contains(e.getKey()) && !RECTS.containsKey(e.getKey())) obst.add(e.getValue());
                float best = Float.MAX_VALUE;
                for (float[] r : obst) {
                    float[][] cand = {{x, r[1] + r[3] + gap}, {x, r[1] - h - gap}, {r[0] + r[2] + gap, y}, {r[0] - w - gap, y},
                            {r[0] + r[2] + gap, r[1]}, {r[0] - w - gap, r[1]}};
                    for (float[] c : cand) {
                        if (c[0] < 0 || c[1] < 0 || c[0] + w > sw || c[1] + h > sh) continue;
                        float dx = c[0] - x, dy = c[1] - y, dd = dx * dx * 1.5f + dy * dy; // по вертикали двигаться приятнее
                        if (dd >= best || overlap(m, c[0], c[1], w, h) != null) continue;
                        best = dd;
                        tx = c[0];
                        ty = c[1];
                    }
                }
            }
        }
        RECTS.put(m, new float[]{tx, ty, w, h});
        if (editing()) {
            SHIFT.remove(m);
            return new float[]{tx, ty};
        }
        float[] cur = SHIFT.computeIfAbsent(m, k -> new float[2]);
        float wx = tx - x, wy = ty - y;
        cur[0] += (wx - cur[0]) * 0.25f;
        cur[1] += (wy - cur[1]) * 0.25f;
        if (Math.abs(wx - cur[0]) < 0.5f) cur[0] = wx;
        if (Math.abs(wy - cur[1]) < 0.5f) cur[1] = wy;
        return new float[]{x + cur[0], y + cur[1]};
    }

    static float pos(float percent, float screen, float size) {
        return Math.round(Math.max(0, Math.min(screen - size, screen * percent / 100f)));
    }

    /** Dynamic Island - единственный вид водяного знака. */
    private static void watermark(DrawContext ctx, MinecraftClient mc) {
        Island.render(ctx, mc, Modules.WATERMARK, scale(mc, Modules.WATERMARK));
    }

    private static int hurtTint(float hurt) {
        int base = 0xFF202024;
        if (hurt <= 0) return base;
        int r = (int) (0x20 + (0x90 - 0x20) * hurt), g = (int) (0x20 * (1 - hurt) + 0x18 * hurt), b = (int) (0x24 * (1 - hurt) + 0x1C * hurt);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float shownW = -1, swap = 1, lastMax = 20;

    /** Ширина панели меняется плавно (у новой цели другое имя), а не скачком. */
    private static float smoothW(float want, float dt) {
        shownW = shownW < 0 || appear < 0.05f ? want : shownW + (want - shownW) * Math.min(1, dt * 10);
        return shownW;
    }

    /** Смена цели: полоска здоровья плавно переезжает к новому значению, имя и голова проявляются. */
    private static void switchTo(LivingEntity t, float hp, float max, float dt) {
        if (shownFor != t) {
            boolean had = shownFor != null && appear > 0.05f;
            shownFor = t;
            if (had) {
                float k = max / Math.max(1, lastMax);
                shownHealth *= k;
                lagHealth *= k;
                swap = 0;
            } else shownHealth = lagHealth = hp;
        }
        lastMax = max;
        swap = Math.min(1, swap + dt * 5);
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
        float w = smoothW(Math.max(170 * s, 66 * s + f.width(name) + 14 * s), dt), h = 50 * s, slot = 22 * s, gap = 4 * s;
        float x = pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h + slot + gap) + slot + gap;
        float a = m.f("alpha") / 100f;
        RECTS.put(m, new float[]{x, y - slot - gap, w, h + slot + gap});
        float hp = Math.max(0, t.getHealth()), max = Math.max(1, t.getMaxHealth());
        switchTo(t, hp, max, dt);
        shownHealth += (hp - shownHealth) * Math.min(1, dt * 12);
        lagHealth = Math.max(shownHealth, lagHealth + (hp - lagHealth) * Math.min(1, dt * 3));
        if (t.hurtTime > 0 && t.hurtTime >= t.maxHurtTime - 1) hurtFlash = 1;
        hurtFlash = Math.max(0, hurtFlash - dt * 3.5f);
        float show = 1 - (1 - appear) * (1 - appear);
        Draw.begin(ctx);
        Draw.fade = show;
        int bg = Draw.alpha(0xFF0E0E11, Math.max(0.55f, a));
        boolean lg = m.on("glass");
        if (lg) glass(ctx, x, y, w, h, 10 * s, s, a);
        else Draw.round(ctx, x, y, w, h, 10 * s, bg);
        // голова: скруглённый квадрат
        float hs = 34 * s, hx = x + 8 * s, hy = y + 8 * s;
        if (t instanceof AbstractClientPlayerEntity p) {
            net.minecraft.util.Identifier skin = p.getSkinTextures().texture();
            for (int layer = 0; layer < 2; layer++) {
                float u0 = layer == 0 ? 8 / 64f : 40 / 64f;
                Draw.image(ctx, skin, hx, hy, hs, hs, 7 * s, (px, py) -> new float[]{u0 + (px - hx) / hs * 8 / 64f, 8 / 64f + (py - hy) / hs * 8 / 64f},
                        0xFFFFFFFF);
            }
            if (hurtFlash > 0) Draw.round(ctx, hx, hy, hs, hs, 7 * s, Draw.alpha(0xFFE02828, hurtFlash * 0.5f));
        } else Draw.round(ctx, hx, hy, hs, hs, 7 * s, hurtTint(hurtFlash));
        float tx = hx + hs + 10 * s;
        Draw.text(ctx, f, name, tx, y + 7 * s + (1 - swap) * 4 * s, Draw.alpha(WHITE, 0.2f + 0.8f * swap));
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
            if (lg) glass(ctx, ix, y - slot - gap, slot, slot, 6 * s, s, a);
            else Draw.round(ctx, ix, y - slot - gap, slot, slot, 6 * s, bg);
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
                ctx.getMatrices().push();
                ctx.getMatrices().translate(ix + 3 * s, y - slot - gap + 3 * s, 0);
                float k = 16 * s / 16f;
                ctx.getMatrices().scale(k, k, 1);
                ctx.drawItem(st, 0, 0);
                ctx.getMatrices().pop();
                ix += slot + gap;
            }
            Draw.end(ctx);
        }
    }

    /** Жидкое стекло, как у острова: мир преломляется сквозь панель, тёмная дымка держит текст читаемым. */
    private static void glass(DrawContext ctx, float x, float y, float w, float h, float r, float s, float alpha) {
        float a = Math.max(0.35f, Math.min(1f, alpha));
        for (int i = 3; i >= 1; i--)
            Draw.round(ctx, x - i * 2 * s, y - i * 2 * s + s, w + i * 4 * s, h + i * 4 * s, r + i * 2 * s, Draw.alpha(0xFF000000, 0.05f * a));
        if (LiquidGlass.available() && LiquidGlass.panel(ctx, x, y, w, h, r, s, Draw.alpha(0xFF07080C, 0.2f + 0.3f * a), 1f)) return;
        Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF15171D, 0.55f * a));
        Draw.gradient(ctx, x, y, w, h * 0.6f, r, Draw.alpha(WHITE, 0.10f * a), Draw.alpha(WHITE, 0f));
        Draw.outline(ctx, x, y, w, h, r, 1 * s, Draw.alpha(WHITE, 0.45f * a), Draw.alpha(WHITE, 0.12f * a));
    }

    private static void targetRing(DrawContext ctx, MinecraftClient mc, LivingEntity t, float dt) {
        Module m = Modules.TARGET_HUD;
        float s = scale(mc, m);
        Fonts.Atlas f = Fonts.get(Math.round(14 * s));
        boolean player = t instanceof PlayerEntity;
        String name = t.getName().getString();
        float w = smoothW(Math.max(260 * s, 160 * s + f.width(name)), dt);
        float h = (player ? 80 : 58) * s;
        float x = pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        float a = m.f("alpha") / 100f;
        RECTS.put(m, new float[]{x, y, w, h});

        float hp = Math.max(0, t.getHealth());
        float max = Math.max(1, t.getMaxHealth());
        switchTo(t, hp, max, dt);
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
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x + w / 2, y + h / 2, 0);
        ctx.getMatrices().scale(zoom, zoom, 1);
        ctx.getMatrices().translate(-(x + w / 2), -(y + h / 2), 0);
        if (m.on("glass")) glass(ctx, x, y, w, h, 12 * s, s, a);
        else panel(ctx, x, y, w, h, 12 * s, s, a);
        if (t instanceof AbstractClientPlayerEntity p) {
            Draw.circle(ctx, x + 29 * s, y + 29 * s, 22.5f * s, 0xFF3A3A40);
            Draw.face(ctx, p.getSkinTextures().texture(), x + 29 * s, y + 29 * s, 21 * s);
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
        ctx.getMatrices().pop();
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
                ctx.getMatrices().push();
                ctx.getMatrices().translate(ix + 2 * s, iy + 2 * s, 0);
                float k = 16 * s / 16f;
                ctx.getMatrices().scale(k, k, 1);
                ctx.drawItem(stack, 0, 0);
                ctx.getMatrices().pop();
            }
            Draw.end(ctx);
        }
    }
}
