package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Новые элементы HUD: инвентарь, зелья, броня, клавиши, координаты, список функций, инфо, хитмаркер. */
public final class HudElements {
    private static final int WHITE = Hud.WHITE, GREY = Hud.GREY;

    private HudElements() {}

    public static void render(DrawContext ctx, MinecraftClient mc, float dt) {
        if (Modules.INVENTORY.enabled) inventory(ctx, mc);
        if (Modules.POTIONS.enabled) potions(ctx, mc);
        if (Modules.ARMOR.enabled) armor(ctx, mc);
        if (Modules.KEYSTROKES.enabled) keystrokes(ctx, mc, dt);
        if (Modules.COORDS.enabled) coords(ctx, mc);
        if (Modules.ARRAY_LIST.enabled) arrayList(ctx, mc, dt);
        if (Modules.INFO.enabled) info(ctx, mc);
        if (Modules.HITMARKER.enabled) hitmarker(ctx, mc, dt);
        if (Modules.LOW_HP.enabled) lowHp(ctx, mc);
        if (Modules.COMBO.enabled) combo(ctx, mc, dt);
        trackDeaths(mc);
        if (Modules.STATS.enabled) stats(ctx, mc);
        if (Modules.CUSTOM_SCOREBOARD.enabled) CustomTab.scoreboard(ctx, mc);
    }

    // ---------------- общие мелочи ----------------
    private static float[] place(MinecraftClient mc, Module m, float w, float h) {
        float x = Hud.pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = Hud.pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        Hud.RECTS.put(m, new float[]{x, y, w, h});
        return new float[]{x, y};
    }

    /** Иконка предмета размером 16*k пикселей экрана; поверх - число и полоска прочности. */
    static void item(DrawContext ctx, ItemStack stack, float x, float y, float k, Fonts.Atlas small) {
        if (stack.isEmpty()) return;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(k, k, 1);
        ctx.drawItem(stack, 0, 0);
        ctx.getMatrices().pop();
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 200); // поверх иконки
        if (stack.isItemBarVisible()) {
            float bw = 13 * k, bx = x + 1.5f * k, by = y + 13.5f * k;
            Draw.round(ctx, bx, by, bw, 2 * k, k, 0xFF101012);
            Draw.round(ctx, bx, by, Math.max(k, bw * stack.getItemBarStep() / 13f), 2 * k, k, 0xFF000000 | stack.getItemBarColor());
        }
        if (stack.getCount() > 1) {
            String c = String.valueOf(stack.getCount());
            Draw.text(ctx, small, c, x + 17 * k - small.width(c), y + 16 * k - small.lineHeight, WHITE);
        }
        ctx.getMatrices().pop();
    }

    // ---------------- Inventory ----------------
    private static void inventory(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.INVENTORY;
        float s = Hud.scale(mc, m), slot = 20 * s, gap = 2 * s, pad = 8 * s;
        boolean title = m.on("title");
        Fonts.Atlas f = Fonts.get(Math.round(12 * s)), small = Fonts.get(Math.round(10 * s));
        float head = title ? 20 * s : 0;
        float w = pad * 2 + 9 * slot + 8 * gap, h = pad * 2 + head + 3 * slot + 2 * gap;
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 10 * s, s, a);
        if (title) Draw.text(ctx, f, "Инвентарь", x + pad, y + pad, WHITE);
        for (int i = 0; i < 27; i++) {
            float sx = x + pad + (i % 9) * (slot + gap), sy = y + pad + head + (i / 9) * (slot + gap);
            Draw.round(ctx, sx, sy, slot, slot, 5 * s, Draw.alpha(0xFFFFFFFF, Theme.glass() ? 0.08f : 0.05f));
            item(ctx, mc.player.getInventory().getStack(9 + i), sx + 2 * s, sy + 2 * s, s, small);
        }
        Draw.end(ctx);
    }

    // ---------------- Potions ----------------
    /** Самая большая длительность каждого эффекта, чтобы показать, сколько осталось. */
    private static final Map<String, Integer> FULL = new HashMap<>();

    private static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    private static void potions(DrawContext ctx, MinecraftClient mc) {
        if (QuickHud.on()) {
            QuickHud.potions(ctx, mc);
            return;
        }
        Module m = Modules.POTIONS;
        float s = Hud.scale(mc, m);
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(11 * s));
        List<StatusEffectInstance> list = new ArrayList<>(mc.player.getStatusEffects());
        list.sort((a, b) -> Integer.compare(b.getDuration(), a.getDuration()));
        boolean empty = list.isEmpty();
        if (empty && !Hud.editing()) return;
        float row = 26 * s, pad = 8 * s;
        List<String[]> lines = new ArrayList<>();
        float textW = 0;
        for (StatusEffectInstance e : list) {
            String name = e.getEffectType().value().getName().getString();
            if (e.getAmplifier() > 0) name += " " + roman(e.getAmplifier() + 1);
            String time;
            if (e.isInfinite()) time = "—";
            else {
                int sec = e.getDuration() / 20;
                time = sec >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)
                        : String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
            }
            lines.add(new String[]{name, time});
            textW = Math.max(textW, f.width(name) + 14 * s + small.width(time));
        }
        if (empty) textW = f.width("Нет эффектов");
        float w = pad * 2 + 22 * s + textW, h = pad * 2 + Math.max(1, list.size()) * row - 4 * s;
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 10 * s, s, a);
        if (empty) Draw.text(ctx, f, "Нет эффектов", x + pad + 22 * s, y + pad + (row - 4 * s - f.lineHeight) / 2, GREY);
        for (int i = 0; i < list.size(); i++) {
            StatusEffectInstance e = list.get(i);
            float ry = y + pad + i * row, cy = ry + (row - 4 * s) / 2;
            int color = 0xFF000000 | e.getEffectType().value().getColor();
            String key = e.getEffectType().getIdAsString();
            int full = Math.max(e.getDuration(), FULL.getOrDefault(key, 0));
            FULL.put(key, full);
            float left = e.isInfinite() ? 1f : Math.min(1f, e.getDuration() / (float) Math.max(1, full));
            // настоящая иконка эффекта (как в инвентаре), под ней - тонкая полоска оставшегося времени
            effectIcon(ctx, e, x + pad - 1 * s, cy - 9 * s, 18 * s);
            if (m.on("bar")) {
                Draw.round(ctx, x + pad, cy + 9.5f * s, 16 * s, 2 * s, s, Draw.alpha(0xFFFFFFFF, 0.12f));
                Draw.round(ctx, x + pad, cy + 9.5f * s, 16 * s * left, 2 * s, s, color);
            }
            boolean bad = !e.getEffectType().value().isBeneficial();
            Draw.text(ctx, f, lines.get(i)[0], x + pad + 22 * s, cy - f.lineHeight / 2f, bad ? 0xFFFF9A9A : WHITE);
            String t = lines.get(i)[1];
            // последние 10 секунд время мигает
            boolean ending = !e.isInfinite() && e.getDuration() < 200 && (System.currentTimeMillis() / 400) % 2 == 0;
            Draw.text(ctx, small, t, x + w - pad - small.width(t), cy - small.lineHeight / 2f, ending ? 0xFFFF6A6A : GREY);
        }
        Draw.end(ctx);
        if (FULL.size() > 64) FULL.clear();
    }

    /** Иконка эффекта из атласа игры (mob_effect/<имя>), size - сторона в пикселях экрана. */
    static void effectIcon(DrawContext ctx, StatusEffectInstance e, float x, float y, float size) {
        // иконки эффектов лежат в своём атласе (textures/mob_effect), а не в атласе интерфейса
        net.minecraft.client.texture.Sprite sprite = net.minecraft.client.MinecraftClient.getInstance()
                .getStatusEffectSpriteManager().getSprite(e.getEffectType());
        if (sprite == null) return;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(size / 18f, size / 18f, 1);
        ctx.drawSpriteStretched(net.minecraft.client.render.RenderLayer::getGuiTextured, sprite, 0, 0, 18, 18, Draw.alpha(0xFFFFFFFF, Draw.fade));
        ctx.getMatrices().pop();
    }

    // ---------------- Armor ----------------
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private static void armor(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.ARMOR;
        float s = Hud.scale(mc, m), cell = 30 * s, pad = 7 * s;
        Fonts.Atlas small = Fonts.get(Math.round(10 * s));
        List<ItemStack> items = new ArrayList<>();
        for (EquipmentSlot slot : ARMOR) items.add(mc.player.getEquippedStack(slot));
        if (m.on("hands")) for (EquipmentSlot slot : HANDS) items.add(mc.player.getEquippedStack(slot));
        boolean pct = m.on("percent");
        float w = pad * 2 + items.size() * cell, h = pad * 2 + cell + (pct ? 12 * s : 0);
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 10 * s, s, a);
        for (int i = 0; i < items.size(); i++) {
            ItemStack st = items.get(i);
            float cx = x + pad + i * cell;
            Draw.round(ctx, cx + 2 * s, y + pad, cell - 4 * s, cell - 4 * s, 6 * s, Draw.alpha(0xFFFFFFFF, 0.05f));
            item(ctx, st, cx + 3 * s, y + pad + s, 1.4f * s, small);
            if (pct && !st.isEmpty() && st.isDamageable()) {
                int left = Math.round(100f * (st.getMaxDamage() - st.getDamage()) / Math.max(1, st.getMaxDamage()));
                String t = left + "%";
                int col = left > 50 ? 0xFF8CE09A : left > 20 ? 0xFFF2C230 : 0xFFF0453A;
                Draw.text(ctx, small, t, cx + (cell - small.width(t)) / 2f, y + pad + cell, col);
            }
        }
        Draw.end(ctx);
    }

    // ---------------- Keystrokes ----------------
    private static final Map<String, Float> PRESS = new HashMap<>();
    private static final Deque<Long> LMB = new ArrayDeque<>(), RMB = new ArrayDeque<>();
    private static boolean lmbWas, rmbWas;

    private static int cps(Deque<Long> q, boolean down, boolean was) {
        long now = System.currentTimeMillis();
        if (down && !was) q.addLast(now);
        while (!q.isEmpty() && now - q.peekFirst() > 1000) q.removeFirst();
        return q.size();
    }

    private static void key(DrawContext ctx, Fonts.Atlas f, String id, String label, boolean down, float x, float y,
                            float w, float h, float s, float dt, int accent) {
        float v = PRESS.getOrDefault(id, 0f);
        v += ((down ? 1f : 0f) - v) * Math.min(1f, dt * 18f);
        PRESS.put(id, v);
        Draw.round(ctx, x, y, w, h, 7 * s, Draw.lerpColor(Draw.alpha(0xFFFFFFFF, 0.07f), Draw.alpha(accent, 0.85f), v));
        Draw.text(ctx, f, label, x + (w - f.width(label)) / 2f, y + (h - f.lineHeight) / 2f, Draw.lerpColor(WHITE, 0xFF0B0B0C, v * 0.85f));
    }

    private static void keystrokes(DrawContext ctx, MinecraftClient mc, float dt) {
        Module m = Modules.KEYSTROKES;
        float s = Hud.scale(mc, m), k = 30 * s, g = 4 * s, pad = 7 * s;
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(10 * s));
        boolean mouse = m.on("mouse"), space = m.on("space");
        float w = pad * 2 + 3 * k + 2 * g;
        float h = pad * 2 + 2 * k + g + (mouse ? k + g : 0) + (space ? 14 * s + g : 0);
        float[] p = place(mc, m, w, h);
        float x = p[0] + pad, y = p[1] + pad, a = m.f("alpha") / 100f;
        int accent = Theme.glass() ? Theme.accent() : WHITE;
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 10 * s, s, a);
        key(ctx, f, "w", "W", mc.options.forwardKey.isPressed(), x + k + g, y, k, k, s, dt, accent);
        y += k + g;
        key(ctx, f, "a", "A", mc.options.leftKey.isPressed(), x, y, k, k, s, dt, accent);
        key(ctx, f, "s", "S", mc.options.backKey.isPressed(), x + k + g, y, k, k, s, dt, accent);
        key(ctx, f, "d", "D", mc.options.rightKey.isPressed(), x + 2 * (k + g), y, k, k, s, dt, accent);
        y += k + g;
        boolean l = mc.options.attackKey.isPressed(), r = mc.options.useKey.isPressed();
        int lc = cps(LMB, l, lmbWas), rc = cps(RMB, r, rmbWas);
        lmbWas = l;
        rmbWas = r;
        if (mouse) {
            float half = (3 * k + g) / 2f;
            key(ctx, small, "lmb", "ЛКМ " + lc, l, x, y, half, k, s, dt, accent);
            key(ctx, small, "rmb", "ПКМ " + rc, r, x + half + g, y, half, k, s, dt, accent);
            y += k + g;
        }
        if (space) key(ctx, small, "space", "", mc.options.jumpKey.isPressed(), x, y, 3 * k + 2 * g, 14 * s, s, dt, accent);
        Draw.end(ctx);
    }

    // ---------------- Coordinates ----------------
    private static String facing(float yaw) {
        String[] names = {"Юг  +Z", "Юго-запад", "Запад  -X", "Северо-запад", "Север  -Z", "Северо-восток", "Восток  +X", "Юго-восток"};
        int i = Math.floorMod(Math.round(yaw / 45f), 8);
        return names[i];
    }

    private static void coords(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.COORDS;
        float s = Hud.scale(mc, m), pad = 9 * s;
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(11 * s));
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        String main = String.format(Locale.ROOT, "XYZ  %.0f  %.0f  %.0f", Math.floor(px), Math.floor(py), Math.floor(pz));
        String other = null;
        if (m.on("nether") && mc.world != null) {
            String dim = mc.world.getRegistryKey().getValue().getPath();
            if (dim.equals("the_nether")) other = String.format(Locale.ROOT, "Верхний мир  %.0f  %.0f", Math.floor(px * 8), Math.floor(pz * 8));
            else if (dim.equals("overworld")) other = String.format(Locale.ROOT, "Ад  %.0f  %.0f", Math.floor(px / 8), Math.floor(pz / 8));
        }
        String dir = m.on("facing") ? facing(mc.player.getYaw()) : null;
        float w = f.width(main);
        if (other != null) w = Math.max(w, small.width(other));
        if (dir != null) w = Math.max(w, small.width(dir));
        w += pad * 2;
        float h = pad * 2 + f.lineHeight + (other != null ? small.lineHeight + 3 * s : 0) + (dir != null ? small.lineHeight + 3 * s : 0);
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 10 * s, s, a);
        float ty = y + pad;
        Draw.text(ctx, f, main, x + pad, ty, WHITE);
        ty += f.lineHeight + 3 * s;
        if (other != null) {
            Draw.text(ctx, small, other, x + pad, ty, GREY);
            ty += small.lineHeight + 3 * s;
        }
        if (dir != null) Draw.text(ctx, small, dir, x + pad, ty, GREY);
        Draw.end(ctx);
    }

    // ---------------- ArrayList ----------------
    private static final Map<Module, Float> SLIDE = new HashMap<>();

    private static void arrayList(DrawContext ctx, MinecraftClient mc, float dt) {
        if (QuickHud.on()) {
            QuickHud.arrayList(ctx, mc);
            return;
        }
        Module m = Modules.ARRAY_LIST;
        float s = Hud.scale(mc, m), row = 20 * s, pad = 8 * s;
        Fonts.Atlas f = Fonts.get(Math.round(13 * s));
        List<Module> list = new ArrayList<>();
        for (Module mod : Modules.ALL) {
            if (mod == Modules.MENU || mod == m || mod.hidden) continue;
            float v = SLIDE.getOrDefault(mod, 0f);
            v += ((mod.enabled ? 1f : 0f) - v) * Math.min(1f, dt * 12f);
            SLIDE.put(mod, v);
            if (v > 0.02f) list.add(mod);
        }
        list.sort((a, b) -> Integer.compare(f.width(b.name), f.width(a.name)));
        float maxW = 0;
        for (Module mod : list) maxW = Math.max(maxW, f.width(mod.name));
        if (list.isEmpty()) maxW = f.width("ArrayList");
        float w = maxW + pad * 2 + 4 * s, h = Math.max(1, list.size()) * row;
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        // прижимаемся к той стороне экрана, к которой ближе
        boolean right = x + w / 2 > mc.getWindow().getFramebufferWidth() / 2f;
        Draw.begin(ctx);
        float ry = y;
        for (Module mod : list) {
            float v = SLIDE.get(mod), e = 1 - (1 - v) * (1 - v);
            float tw = f.width(mod.name) + pad * 2;
            float rx = right ? x + w - tw + (1 - e) * tw : x - (1 - e) * tw;
            Draw.fade = e;
            Hud.panel(ctx, rx, ry, tw, row * e, 5 * s, s * 0.5f, a);
            Draw.round(ctx, right ? rx + tw - 3 * s : rx, ry + 3 * s, 3 * s, row * e - 6 * s, 1.5f * s, m.color());
            Draw.text(ctx, f, mod.name, rx + pad, ry + (row * e - f.lineHeight) / 2f, WHITE);
            Draw.fade = 1f;
            ry += row * e;
        }
        Draw.end(ctx);
    }

    // ---------------- Info ----------------
    private static double lastX, lastZ;
    private static long lastPosTime;
    private static float speed;

    /** Info: маленькие островки-плашки в два ряда, по умолчанию прямо под Watermark. */
    private static void info(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.INFO;
        float s = Hud.scale(mc, m);
        Fonts.Atlas f = Fonts.get(Math.round(11 * s));
        long now = System.nanoTime();
        double dx = mc.player.getX() - lastX, dz = mc.player.getZ() - lastZ;
        float dt = (now - lastPosTime) / 1e9f;
        if (dt > 0.05f) { // скорость меряем по пройденному пути, сглаживаем
            float v = dt > 1f ? 0 : (float) (Math.sqrt(dx * dx + dz * dz) / dt);
            speed += (v - speed) * 0.5f;
            lastX = mc.player.getX();
            lastZ = mc.player.getZ();
            lastPosTime = now;
        }
        // каждый островок: цвет точки и текст
        List<Object[]> chips = new ArrayList<>();
        if (m.on("fps")) {
            int fps = mc.getCurrentFps();
            chips.add(new Object[]{fps >= 60 ? 0xFF5CDC78 : fps >= 30 ? 0xFFF2C230 : 0xFFF0453A, fps + " FPS"});
        }
        if (m.on("ping")) {
            net.minecraft.client.network.PlayerListEntry e = mc.getNetworkHandler() == null ? null
                    : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            int ping = e == null || mc.isInSingleplayer() ? -1 : e.getLatency();
            chips.add(new Object[]{ping < 0 ? GREY : ping < 80 ? 0xFF5CDC78 : ping < 160 ? 0xFFF2C230 : 0xFFF0453A,
                    ping < 0 ? "0 ms" : ping + " ms"});
        }
        if (m.on("speed")) chips.add(new Object[]{0xFF6FB6FF, String.format(Locale.ROOT, "%.1f б/с", speed)});
        if (m.on("time")) chips.add(new Object[]{0xFFC9A6FF, java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))});
        if (m.on("coords")) chips.add(new Object[]{0xFFF5F5F5, String.format(Locale.ROOT, "%d  %d  %d",
                (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()))});
        if (m.on("online") && mc.getNetworkHandler() != null) {
            chips.add(new Object[]{0xFFFFB86B, mc.getNetworkHandler().getPlayerList().size() + " онлайн"});
        }
        if (chips.isEmpty()) return;
        if (QuickHud.on()) {
            // "60 FPS" -> значение белым + подпись цветом акцента
            List<String[]> q = new ArrayList<>();
            for (Object[] c : chips) {
                String t = (String) c[1];
                int sp = t.lastIndexOf(' ');
                String tail = sp > 0 ? t.substring(sp + 1) : "";
                if (sp > 0 && tail.matches("[A-Za-zА-Яа-яё/]+")) {
                    String label = switch (tail) { case "FPS" -> "Fps"; case "ms" -> "Ping"; case "б/с" -> "Б/с"; case "онлайн" -> "Онлайн"; default -> tail; };
                    q.add(new String[]{t.substring(0, sp), label});
                } else q.add(new String[]{t.replace("  ", " "), ""});
            }
            QuickHud.info(ctx, mc, m, q, m.on("attach") ? Hud.RECTS.get(Modules.WATERMARK) : null);
            return;
        }
        float ch = 22 * s, gap = 5 * s, padX = 9 * s, dot = 10 * s;
        int firstRow = (chips.size() + 1) / 2;
        float[] widths = new float[chips.size()];
        float row1 = 0, row2 = 0;
        for (int i = 0; i < chips.size(); i++) {
            widths[i] = padX * 2 + dot + f.width((String) chips.get(i)[1]);
            if (i < firstRow) row1 += widths[i] + (i > 0 ? gap : 0);
            else row2 += widths[i] + (i > firstRow ? gap : 0);
        }
        float w = Math.max(row1, row2), h = chips.size() > 1 ? ch * 2 + gap : ch;
        float x, y;
        float[] wm = Hud.RECTS.get(Modules.WATERMARK);
        if (m.on("attach") && wm != null) {
            // прямо под Watermark, а если он внизу экрана - над ним
            x = wm[0];
            y = wm[1] + wm[3] + gap + h > mc.getWindow().getFramebufferHeight() ? wm[1] - gap - h : wm[1] + wm[3] + gap;
            Hud.RECTS.put(m, new float[]{x, y, w, h});
        } else {
            float[] p = place(mc, m, w, h);
            x = p[0];
            y = p[1];
        }
        float a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        float cx = x, cy = y;
        for (int i = 0; i < chips.size(); i++) {
            if (i == firstRow) {
                cx = x;
                cy = y + ch + gap;
            }
            Hud.panel(ctx, cx, cy, widths[i], ch, ch / 2, s * 0.7f, a);
            int col = (int) chips.get(i)[0];
            Draw.circle(ctx, cx + padX + 3 * s, cy + ch / 2, 4 * s, Draw.alpha(col, 0.25f));
            Draw.circle(ctx, cx + padX + 3 * s, cy + ch / 2, 2.3f * s, col);
            Draw.text(ctx, f, (String) chips.get(i)[1], cx + padX + dot, cy + (ch - f.lineHeight) / 2f, WHITE);
            cx += widths[i] + gap;
        }
        Draw.end(ctx);
    }

    // ---------------- Hitmarker ----------------
    private static float hitTime = 10f;
    private static boolean hitKill;

    /** Вызывается при ударе (kill = true - при убийстве). */
    public static void hit(boolean kill) {
        hitTime = 0;
        hitKill = kill;
        long now = System.currentTimeMillis();
        if (kill) {
            kills++;
            streak++;
            best = Math.max(best, streak);
            return;
        }
        // комбо: удары без долгой паузы
        if (now - lastCombo > Modules.COMBO.f("window") * 1000) combo = 0;
        combo++;
        lastCombo = now;
        comboPop = 0;
    }

    private static void hitmarker(DrawContext ctx, MinecraftClient mc, float dt) {
        hitTime += dt;
        float life = hitKill ? 0.55f : 0.32f;
        if (hitTime > life) return;
        Module m = Modules.HITMARKER;
        float k = hitTime / life, a = 1 - k * k;
        float s = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f) * m.f("size") / 100f;
        float cx = mc.getWindow().getFramebufferWidth() / 2f, cy = mc.getWindow().getFramebufferHeight() / 2f;
        float in = (6 + 3 * k) * s, out = (13 + 4 * k) * s;
        int color = hitKill && m.on("kill") ? 0xFFFF3B3B : m.color();
        Draw.begin(ctx);
        for (int i = 0; i < 4; i++) {
            double ang = Math.PI / 4 + i * Math.PI / 2;
            float c = (float) Math.cos(ang), sn = (float) Math.sin(ang);
            Draw.line(ctx, cx + c * in, cy + sn * in, cx + c * out, cy + sn * out, 2.4f * s, Draw.alpha(0xFF000000, a * 0.35f));
            Draw.line(ctx, cx + c * in, cy + sn * in, cx + c * out, cy + sn * out, 1.6f * s, Draw.alpha(color, a));
        }
        Draw.end(ctx);
    }

    // ---------------- Combo Counter ----------------
    private static int combo;
    private static long lastCombo;
    private static float comboPop = 1f, comboShow;

    private static void combo(DrawContext ctx, MinecraftClient mc, float dt) {
        Module m = Modules.COMBO;
        boolean alive = System.currentTimeMillis() - lastCombo < m.f("window") * 1000 && combo >= 2;
        boolean edit = Hud.editing();
        comboShow += ((alive || edit ? 1f : 0f) - comboShow) * Math.min(1f, dt * 10f);
        comboPop = Math.min(1f, comboPop + dt * 5f);
        if (comboShow < 0.02f) return;
        float s = Hud.scale(mc, m);
        int shown = alive ? combo : Math.max(2, combo);
        // число "подпрыгивает" при каждом ударе
        float pop = 1f + 0.35f * (1 - comboPop) * (1 - comboPop);
        Fonts.Atlas big = Fonts.get(Math.round(30 * s * pop)), small = Fonts.get(Math.round(11 * s));
        String num = "x" + shown, label = "КОМБО";
        float w = Math.max(big.width(num), small.width(label)) + 24 * s, h = 30 * s * 1.35f + small.lineHeight + 14 * s;
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1];
        int color = shown >= 10 ? 0xFFFF5A5A : shown >= 5 ? 0xFFFFC24A : WHITE;
        Draw.begin(ctx);
        Draw.fade = comboShow;
        float cx = x + w / 2;
        Draw.text(ctx, big, num, cx - big.width(num) / 2f + 1.5f * s, y + 8 * s + 1.5f * s, 0x80000000);
        Draw.text(ctx, big, num, cx - big.width(num) / 2f, y + 8 * s, color);
        Draw.text(ctx, small, label, cx - small.width(label) / 2f, y + h - small.lineHeight - 4 * s, GREY);
        // полоска: сколько осталось до сброса комбо
        float left = 1f - Math.min(1f, (System.currentTimeMillis() - lastCombo) / (m.f("window") * 1000f));
        if (alive) Draw.round(ctx, cx - w * 0.3f * left, y + h - 2 * s, w * 0.6f * left, 2 * s, s, Draw.alpha(color, 0.8f));
        Draw.fade = 1f;
        Draw.end(ctx);
    }

    // ---------------- Session Stats ----------------
    private static int kills, deaths, streak, best;
    private static boolean wasDead;
    private static final long SESSION = System.currentTimeMillis();

    private static void trackDeaths(MinecraftClient mc) {
        boolean dead = mc.player.isDead();
        if (dead && !wasDead) {
            deaths++;
            streak = 0;
        }
        wasDead = dead;
    }

    private static void stats(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.STATS;
        float s = Hud.scale(mc, m), pad = 9 * s;
        Fonts.Atlas f = Fonts.get(Math.round(12 * s)), title = Fonts.get(Math.round(13 * s));
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Убийства", String.valueOf(kills)});
        rows.add(new String[]{"Смерти", String.valueOf(deaths)});
        if (m.on("kd")) rows.add(new String[]{"K/D", String.format(Locale.ROOT, "%.2f", kills / (float) Math.max(1, deaths))});
        if (m.on("streak")) rows.add(new String[]{"Серия", streak + "  (лучшая " + best + ")"});
        if (m.on("time")) {
            long sec = (System.currentTimeMillis() - SESSION) / 1000;
            rows.add(new String[]{"В игре", String.format(Locale.ROOT, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)});
        }
        float labelW = 0, valueW = 0;
        for (String[] r : rows) {
            labelW = Math.max(labelW, f.width(r[0]));
            valueW = Math.max(valueW, f.width(r[1]));
        }
        float line = f.lineHeight + 4 * s, head = title.lineHeight + 8 * s;
        float w = Math.max(pad * 2 + labelW + 18 * s + valueW, title.width("Статистика") + pad * 2);
        float h = pad * 2 + head + rows.size() * line - 4 * s;
        float[] p = place(mc, m, w, h);
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 10 * s, s, a);
        Draw.text(ctx, title, "Статистика", x + pad, y + pad, WHITE);
        Draw.round(ctx, x + pad, y + pad + title.lineHeight + 3 * s, w - pad * 2, s, s * 0.5f, Draw.alpha(0xFFFFFFFF, 0.12f));
        float ty = y + pad + head;
        for (String[] r : rows) {
            Draw.text(ctx, f, r[0], x + pad, ty, GREY);
            Draw.text(ctx, f, r[1], x + w - pad - f.width(r[1]), ty, WHITE);
            ty += line;
        }
        Draw.end(ctx);
    }

    // ---------------- Low HP Warning ----------------
    private static void lowHp(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.LOW_HP;
        float hp = mc.player.getHealth(), limit = m.f("hp") * 2;
        if (hp <= 0 || hp > limit) return;
        float k = 1f - hp / limit; // чем меньше здоровья, тем сильнее
        float beat = 1f;
        if (m.on("pulse")) { // два удара сердца, пауза
            double ph = (System.currentTimeMillis() % 900) / 900.0;
            beat = (float) (0.55 + 0.45 * Math.max(Math.exp(-ph * 14), 0.7 * Math.exp(-Math.abs(ph - 0.22) * 14)));
        }
        float a = (0.25f + 0.75f * k) * beat * m.f("strength") / 100f;
        float W = mc.getWindow().getFramebufferWidth(), H = mc.getWindow().getFramebufferHeight();
        float edge = Math.min(W, H) * 0.22f;
        int red = 0xFFB0101A;
        Draw.begin(ctx);
        // красные края экрана, плавно уходящие в прозрачность
        Draw.gradient(ctx, 0, 0, W, edge, 0, Draw.alpha(red, a), Draw.alpha(red, 0));
        Draw.gradient(ctx, 0, H - edge, W, edge, 0, Draw.alpha(red, 0), Draw.alpha(red, a));
        for (int i = 0; i < 12; i++) { // бока: полосками, чтобы был плавный переход по горизонтали
            float f0 = i / 12f, sw = edge / 12f;
            float al = a * (1 - f0) * (1 - f0);
            Draw.round(ctx, i * sw, 0, sw + 1, H, 0, Draw.alpha(red, al * 0.35f));
            Draw.round(ctx, W - (i + 1) * sw, 0, sw + 1, H, 0, Draw.alpha(red, al * 0.35f));
        }
        Draw.end(ctx);
    }
}
