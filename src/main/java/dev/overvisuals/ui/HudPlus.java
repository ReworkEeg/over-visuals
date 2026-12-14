package dev.overvisuals.ui;

import dev.overvisuals.Compat;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.PlayerPlus;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** HUD v93: Nametags, Notifications, Cooldowns, Radar, Totem Counter, Durability Warning, Server Info, Music Player, превью скриншота. */
public final class HudPlus {
    private HudPlus() { }

    private static final int WHITE = Hud.WHITE, GREY = Hud.GREY;
    private static float dt;
    private static long last = System.nanoTime();

    public static void render(DrawContext ctx, MinecraftClient mc) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (mc.player == null) return;
        watch(mc);
        if (Modules.NAMETAGS.enabled) nametags(ctx, mc);
        if (Modules.WAYPOINTS.enabled) waypointLabels(ctx, mc);
        if (Modules.COOLDOWNS.enabled) cooldowns(ctx, mc);
        if (Modules.BETTER_NEAR.enabled) betterNear(ctx, mc);
        if (Modules.RADAR.enabled) radar(ctx, mc);
        if (Modules.TOTEMS.enabled) totems(ctx, mc);
        if (Modules.DURABILITY.enabled) durability(ctx, mc);
        if (Modules.SERVER_INFO.enabled) serverInfo(ctx, mc);
        if (Modules.MUSIC.enabled) music(ctx, mc);
        if (PlayerPlus.sneakShown()) sneak(ctx, mc);
        if (Modules.NOTIFICATIONS.enabled) notifications(ctx, mc);
        if (Modules.SCREENSHOT.enabled && Modules.SCREENSHOT.on("preview")) preview(ctx, mc);
    }

    private static float[] place(MinecraftClient mc, Module m, float w, float h) {
        float x = Hud.pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = Hud.pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        Hud.RECTS.put(m, new float[]{x, y, w, h});
        return new float[]{x, y};
    }

    private static Fonts.Atlas font(float px) { return Fonts.get(Math.max(6, Math.round(px))); }

    // ===================== Waypoints (подписи) =====================
    private static void waypointLabels(DrawContext ctx, MinecraftClient mc) {
        if (mc.options.hudHidden) return;
        Module m = Modules.WAYPOINTS;
        var list = dev.overvisuals.visual.WorldPlus.here(mc);
        if (list.isEmpty()) return;
        Proj.begin(mc);
        float s = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f);
        int color = m.color();
        Fonts.Atlas f = font(13 * s), small = font(10.5f * s);
        Vec3d eye = Proj.camera();
        Draw.begin(ctx);
        for (var w : list) {
            Vec3d at = new Vec3d(w.x(), w.y() + 2.2, w.z());
            float[] p = Proj.project(mc, at);
            if (p == null) continue;
            double dist = eye.distanceTo(new Vec3d(w.x(), w.y(), w.z()));
            if (dist > m.f("range")) continue;
            String d = m.on("dist") ? String.format(Locale.ROOT, "%.0f м", dist) : null;
            float tw = f.width(w.name()), dw = d == null ? 0 : small.width(d) + 8 * s;
            float bw = tw + dw + 24 * s, bh = 20 * s, x = p[0] - bw / 2, y = p[1] - bh / 2;
            Draw.round(ctx, x, y, bw, bh, bh / 2, 0xB0101014);
            Draw.circle(ctx, x + 10 * s, y + bh / 2, 3.5f * s, color | 0xFF000000);
            Draw.text(ctx, f, w.name(), x + 18 * s, y + (bh - f.lineHeight) / 2, 0xFFFFFFFF);
            if (d != null) Draw.text(ctx, small, d, x + 18 * s + tw + 8 * s, y + (bh - small.lineHeight) / 2, Draw.lerpColor(0xFFB0B0B8, color | 0xFF000000, 0.35f));
        }
        Draw.end(ctx);
    }

    // ===================== Nametags =====================
    private static void nametags(DrawContext ctx, MinecraftClient mc) {
        if (mc.options.hudHidden) return;
        Module m = Modules.NAMETAGS;
        Proj.begin(mc);
        float delta = Compat.tickDelta();
        List<LivingEntity> list = new ArrayList<>();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || !e.isAlive() || e.isInvisible()) continue;
            if (e == mc.player && (mc.options.getPerspective().isFirstPerson() || !Modules.SELF_NAMETAG.enabled)) continue;
            if (!(e instanceof PlayerEntity) && (!m.on("mobs") || !(e instanceof net.minecraft.entity.mob.MobEntity))) continue;
            double d = e.distanceTo(mc.player);
            if (d > (e instanceof PlayerEntity ? m.f("range") : m.f("mobrange"))) continue;
            list.add(le);
        }
        list.sort((a, b) -> Double.compare(b.squaredDistanceTo(mc.player), a.squaredDistanceTo(mc.player)));
        float base = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f) * m.f("scale") / 100f;
        Draw.begin(ctx);
        for (LivingEntity e : list) {
            Vec3d at = e.getLerpedPos(delta).add(0, e.getHeight() + (e.isSneaking() ? 0.35 : 0.5), 0);
            float[] p = Proj.project(mc, at);
            if (p == null) continue;
            float s = base * Math.max(0.6f, Math.min(1.1f, 1.25f - p[2] / 50f));
            tag(ctx, mc, m, e, p[0], p[1], s, p[2]);
        }
        Draw.end(ctx);
    }

    private static void tag(DrawContext ctx, MinecraftClient mc, Module m, LivingEntity e, float cx, float by, float s, float dist) {
        Fonts.Atlas f = font(13 * s), small = font(10.5f * s);
        String name = e.getDisplayName().getString();
        if (e instanceof PlayerEntity && name.equals(mc.player.getName().getString())) name = dev.overvisuals.visual.PlayerUtils.protect(name);
        float hp = e.getHealth() + e.getAbsorptionAmount(), max = Math.max(1, e.getMaxHealth());
        String hpS = m.on("health") ? String.format(Locale.ROOT, hp >= 10 ? "%.0f" : "%.1f", hp) : null;
        String ping = null;
        if (m.on("ping") && e instanceof PlayerEntity pe && mc.getNetworkHandler() != null && !mc.isInSingleplayer()) {
            PlayerListEntry pl = mc.getNetworkHandler().getPlayerListEntry(pe.getUuid());
            if (pl != null) ping = pl.getLatency() + "ms";
        }
        String dS = m.on("dist") ? String.format(Locale.ROOT, "%.0fм", dist) : null;
        float pad = 7 * s, gap = 6 * s;
        float w = f.width(name) + pad * 2;
        if (hpS != null) w += gap + small.width(hpS) + 9 * s;
        if (ping != null) w += gap + small.width(ping);
        if (dS != null) w += gap + small.width(dS);
        float h = 20 * s + (m.on("health") ? 3 * s : 0);
        float x = cx - w / 2, y = by - h;
        boolean visible = mc.player.canSee(e);
        float a = m.f("alpha") / 100f * (visible ? 1 : 0.6f);
        Draw.round(ctx, x, y, w, h, 6 * s, Draw.alpha(0xFF0C0C10, a));
        int accent = Theme.accent();
        Draw.outline(ctx, x, y, w, h, 6 * s, Math.max(1, s), Draw.alpha(accent, 0.45f * a), Draw.alpha(accent, 0.1f * a));
        float tx = x + pad, ty = y + (20 * s - f.lineHeight) / 2;
        Draw.text(ctx, f, name, tx, ty, visible ? WHITE : 0xFFBBBBBB);
        tx += f.width(name);
        int hc = hp / max > 0.6f ? 0xFF5BE37D : hp / max > 0.3f ? 0xFFFFC93A : 0xFFFF4A3A;
        float sy = y + (20 * s - small.lineHeight) / 2;
        if (hpS != null) {
            tx += gap;
            Draw.text(ctx, small, hpS, tx, sy, hc);
            tx += small.width(hpS);
            heart(ctx, tx + 5 * s, y + 10 * s, 3.2f * s, hc);
            tx += 9 * s;
        }
        if (ping != null) {
            tx += gap;
            Draw.text(ctx, small, ping, tx, sy, GREY);
            tx += small.width(ping);
        }
        if (dS != null) {
            tx += gap;
            Draw.text(ctx, small, dS, tx, sy, GREY);
        }
        if (m.on("health")) { // полоска здоровья по низу плашки
            float bw = w - 12 * s, bx = x + 6 * s, byy = y + h - 4.5f * s;
            Draw.round(ctx, bx, byy, bw, 2 * s, s, Draw.alpha(0xFFFFFFFF, 0.12f * a));
            Draw.round(ctx, bx, byy, Math.max(s, bw * Math.min(1, hp / max)), 2 * s, s, hc);
        }
        if (m.on("armor")) {
            List<ItemStack> items = new ArrayList<>();
            for (EquipmentSlot sl : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
                ItemStack st = e.getEquippedStack(sl);
                if (!st.isEmpty()) items.add(st);
            }
            float k = 0.95f * s, iw = 17 * k;
            float ix = cx - items.size() * iw / 2;
            for (ItemStack st : items) {
                HudElements.item(ctx, st, ix, y - 18 * k, k, small);
                ix += iw;
            }
        }
    }

    private static void heart(DrawContext ctx, float cx, float cy, float r, int c) {
        Draw.circle(ctx, cx - r * 0.5f, cy - r * 0.25f, r * 0.55f, c);
        Draw.circle(ctx, cx + r * 0.5f, cy - r * 0.25f, r * 0.55f, c);
        Draw.poly(ctx, new float[]{cx - r * 1.02f, cx + r * 1.02f, cx}, new float[]{cy - r * 0.1f, cy - r * 0.1f, cy + r}, c);
    }

    // ===================== Notifications =====================
    private static final class Toast {
        String title, sub;
        int color;
        long at;
        float k;
    }

    private static final List<Toast> TOASTS = new ArrayList<>();
    private static final Map<Module, Boolean> STATES = new HashMap<>();
    private static boolean hadTotem;
    private static int lastTotems;
    private static final Set<String> WARNED = new HashSet<>();

    public static void push(String title, String sub, int color) {
        Toast t = new Toast();
        t.title = title;
        t.sub = sub;
        t.color = color;
        t.at = System.currentTimeMillis();
        TOASTS.add(0, t);
        while (TOASTS.size() > 6) TOASTS.remove(TOASTS.size() - 1);
    }

    private static void watch(MinecraftClient mc) {
        Module n = Modules.NOTIFICATIONS;
        for (Module m : Modules.ALL) {
            Boolean was = STATES.put(m, m.enabled);
            if (was == null || was == m.enabled || m.hidden || m == Modules.MENU || m == Modules.NOTIFICATIONS) continue;
            if (n.enabled && n.on("modules"))
                push(m.name, m.enabled ? "Включено" : "Выключено", m.enabled ? 0xFF5BE37D : 0xFFFF5A5A);
        }
        // тотем сработал: был в руке, исчез, а игрок жив
        // (только при получении урона и уменьшении общего числа тотемов — не при смене предмета в руке)
        boolean has = mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
        int cnt = countTotems(mc);
        if (hadTotem && !has && cnt < lastTotems && mc.player.hurtTime > 0 && mc.player.isAlive() && n.enabled && n.on("totem"))
            push("Тотем сработал!", "Осталось тотемов: " + cnt, 0xFFFFC93A);
        hadTotem = has;
        lastTotems = cnt;
    }

    private static void notifications(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.NOTIFICATIONS;
        float s = Hud.scale(mc, m);
        long now = System.currentTimeMillis();
        long life = (long) (m.f("time") * 1000);
        TOASTS.removeIf(t -> now - t.at > life + 400);
        boolean edit = Hud.editing();
        List<Toast> list = new ArrayList<>(TOASTS);
        if (list.isEmpty() && edit) {
            Toast t = new Toast();
            t.title = "Уведомления";
            t.sub = "Здесь появляются события";
            t.color = Theme.accent();
            t.at = now;
            t.k = 1;
            list.add(t);
        }
        Fonts.Atlas f = font(13 * s), small = font(10.5f * s);
        float w = 190 * s, h = 38 * s, gap = 6 * s;
        float[] p = place(mc, m, w, h);
        if (list.isEmpty()) return;
        boolean up = p[1] > mc.getWindow().getFramebufferHeight() / 2f; // снизу экрана - стопка растёт вверх
        float a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        float y = p[1];
        for (Toast t : list) {
            long age = now - t.at;
            float target = age > life ? 0 : 1;
            t.k += (target - t.k) * Math.min(1, dt * 12);
            if (edit) t.k = 1;
            float slide = (1 - t.k) * (w + 20 * s);
            boolean right = p[0] > mc.getWindow().getFramebufferWidth() / 2f;
            float x = p[0] + (right ? slide : -slide);
            float base = Draw.fade;
            Draw.fade = base * t.k;
            Hud.panel(ctx, x, y, w, h, 9 * s, s, a);
            Draw.round(ctx, x + 8 * s, y + 9 * s, 3 * s, h - 18 * s, 1.5f * s, t.color);
            Draw.text(ctx, f, t.title, x + 18 * s, y + 7 * s, WHITE);
            Draw.text(ctx, small, t.sub, x + 18 * s, y + 21 * s, GREY);
            float prog = edit ? 1 : 1 - Math.min(1, age / (float) life);
            Draw.round(ctx, x + 8 * s, y + h - 3 * s, (w - 16 * s) * prog, 1.5f * s, 0.75f * s, Draw.alpha(t.color, 0.7f));
            Draw.fade = base;
            y += (up ? -1 : 1) * (h + gap) * t.k;
        }
        Draw.end(ctx);
    }

    // ===================== Cooldowns =====================
    private static void cooldowns(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.COOLDOWNS;
        float s = Hud.scale(mc, m);
        record Row(ItemStack icon, String name, float p) { }
        List<Row> rows = new ArrayList<>();
        if (m.on("attack")) {
            float p = mc.player.getAttackCooldownProgress(0.5f);
            if (p < 1) rows.add(new Row(mc.player.getMainHandStack(), "Удар", p));
        }
        if (m.on("items")) {
            Set<net.minecraft.item.Item> seen = new HashSet<>();
            var cd = mc.player.getItemCooldownManager();
            for (int i = 0; i < mc.player.getInventory().size(); i++) {
                ItemStack st = mc.player.getInventory().getStack(i);
                if (st.isEmpty() || !seen.add(st.getItem()) || !cd.isCoolingDown(st)) continue;
                rows.add(new Row(st, st.getName().getString(), 1 - cd.getCooldownProgress(st, Compat.tickDelta())));
            }
        }
        if (rows.isEmpty() && Hud.editing()) rows.add(new Row(new ItemStack(Items.ENDER_PEARL), "Эндер-жемчуг", 0.6f));
        if (QuickHud.on()) {
            List<Object[]> q = new ArrayList<>();
            for (Row r : rows) q.add(new Object[]{r.icon, r.name, r.p,
                    r.name.equals("Удар") ? (Float) ((1 - r.p) * mc.player.getAttackCooldownProgressPerTick() / 20f) : null});
            QuickHud.cooldowns(ctx, mc, q);
            return;
        }
        float w = 150 * s, row = 24 * s, pad = 7 * s;
        float h = pad * 2 + Math.max(1, rows.size()) * row - 4 * s;
        float[] p = place(mc, m, w, h);
        if (rows.isEmpty()) return;
        Fonts.Atlas f = font(11.5f * s), small = font(9 * s);
        float a = m.f("alpha") / 100f;
        int accent = Theme.accent();
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 9 * s, s, a);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            float y = p[1] + pad + i * row;
            HudElements.item(ctx, r.icon, p[0] + pad, y + 1 * s, s, small);
            String nm = r.name.length() > 18 ? r.name.substring(0, 16) + "..." : r.name;
            Draw.text(ctx, f, nm, p[0] + pad + 22 * s, y + 1 * s, WHITE);
            float bx = p[0] + pad + 22 * s, bw = w - pad * 2 - 22 * s, byy = y + 15 * s;
            Draw.round(ctx, bx, byy, bw, 3 * s, 1.5f * s, 0x30FFFFFF);
            Draw.round(ctx, bx, byy, Math.max(s, bw * r.p), 3 * s, 1.5f * s, Draw.lerpColor(0xFFFF5A5A, accent, r.p));
        }
        Draw.end(ctx);
    }

    // ===================== Radar =====================
    private static void radar(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.RADAR;
        float s = Hud.scale(mc, m);
        float size = 110 * s, r = size / 2;
        float[] p = place(mc, m, size, size);
        float cx = p[0] + r, cy = p[1] + r, a = m.f("alpha") / 100f;
        float range = m.f("range");
        int accent = Theme.accent();
        Draw.begin(ctx);
        Draw.circle(ctx, cx, cy, r, Draw.alpha(0xFF0C0C10, a));
        Draw.arc(ctx, cx, cy, r - 0.5f * s, Math.max(1, s), 0, Math.PI * 2, Draw.alpha(accent, 0.55f));
        Draw.arc(ctx, cx, cy, r * 0.5f, Math.max(1, 0.6f * s), 0, Math.PI * 2, 0x22FFFFFF);
        Draw.line(ctx, cx - r + 4 * s, cy, cx + r - 4 * s, cy, Math.max(1, 0.6f * s), 0x18FFFFFF);
        Draw.line(ctx, cx, cy - r + 4 * s, cx, cy + r - 4 * s, Math.max(1, 0.6f * s), 0x18FFFFFF);
        float delta = Compat.tickDelta();
        double yaw = Math.toRadians(mc.player.getYaw(delta));
        Vec3d me = mc.player.getLerpedPos(delta);
        Fonts.Atlas small = font(8.5f * s);
        // сторона света сверху вращается вместе со взглядом
        String[] dirs = {"Ю", "З", "С", "В"};
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(i * 90) - yaw;
            float dx = (float) -Math.sin(ang), dy = (float) Math.cos(ang);
            float lx = cx - dx * (r - 8 * s), ly = cy - dy * (r - 8 * s);
            Draw.text(ctx, small, dirs[i], lx - small.width(dirs[i]) / 2f, ly - small.lineHeight / 2f, i == 2 ? 0xFFFF6A6A : 0x99FFFFFF);
        }
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player || !(e instanceof LivingEntity) || !e.isAlive()) continue;
            int c;
            boolean player = e instanceof PlayerEntity;
            if (player) {
                if (!m.on("players")) continue;
                c = 0xFFFFFFFF;
            } else if (e instanceof Monster) {
                if (!m.on("mobs")) continue;
                c = 0xFFFF5050;
            } else if (e instanceof AnimalEntity) {
                if (!m.on("animals")) continue;
                c = 0xFF5BE37D;
            } else continue;
            Vec3d ep = e.getLerpedPos(delta);
            double dx = ep.x - me.x, dz = ep.z - me.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > range) continue;
            // поворот так, чтобы направление взгляда было вверх
            double sx = dx * Math.cos(yaw) + dz * Math.sin(yaw), sz = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
            float px = cx - (float) (sx / range) * (r - 6 * s), py = cy - (float) (sz / range) * (r - 6 * s);
            Draw.circle(ctx, px, py, (player ? 3 : 2.3f) * s, c);
            if (player && m.on("names")) {
                String n = e.getName().getString();
                Draw.text(ctx, small, n, px - small.width(n) / 2f, py - 5 * s - small.lineHeight, 0xCCFFFFFF);
            }
        }
        // вы - стрелка в центре
        Draw.poly(ctx, new float[]{cx, cx - 4 * s, cx + 4 * s}, new float[]{cy - 6 * s, cy + 4 * s, cy + 4 * s}, accent);
        Draw.end(ctx);
    }

    // ===================== Totem Counter =====================
    private static int countTotems(MinecraftClient mc) {
        int n = 0;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isOf(Items.TOTEM_OF_UNDYING)) n += st.getCount();
        }
        return n;
    }

    private static void totems(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.TOTEMS;
        float s = Hud.scale(mc, m);
        int n = countTotems(mc);
        Fonts.Atlas f = font(15 * s), small = font(9 * s);
        String t = String.valueOf(n);
        float w = 34 * s + f.width(t), h = 30 * s;
        float[] p = place(mc, m, w, h);
        if (n == 0 && m.on("hide") && !Hud.editing()) return;
        float a = m.f("alpha") / 100f;
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 9 * s, s, a);
        HudElements.item(ctx, new ItemStack(Items.TOTEM_OF_UNDYING), p[0] + 6 * s, p[1] + 7 * s, s, small);
        Draw.text(ctx, f, t, p[0] + 26 * s, p[1] + (h - f.lineHeight) / 2, n == 0 ? 0xFFFF5A5A : n <= 2 ? 0xFFFFC93A : WHITE);
        Draw.end(ctx);
    }

    // ===================== Durability Warning =====================
    private static void durability(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.DURABILITY;
        float s = Hud.scale(mc, m);
        float thr = m.f("percent") / 100f;
        ItemStack worst = null;
        float worstP = 1;
        for (EquipmentSlot sl : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            ItemStack st = mc.player.getEquippedStack(sl);
            if (st.isEmpty() || !st.isDamageable()) continue;
            float pr = 1 - st.getDamage() / (float) st.getMaxDamage();
            String key = sl.getName() + st.getItem();
            if (pr <= thr) {
                if (WARNED.add(key)) {
                    if (m.on("sound")) dev.overvisuals.visual.Sounds.vanilla("block.note_block.pling", 1f, 0.6f);
                    if (Modules.NOTIFICATIONS.enabled && Modules.NOTIFICATIONS.on("lowdura"))
                        push("Прочность " + Math.round(pr * 100) + "%", st.getName().getString(), 0xFFFF8A3A);
                }
                if (pr < worstP) {
                    worstP = pr;
                    worst = st;
                }
            } else if (pr > thr + 0.05f) WARNED.remove(key);
        }
        if (worst == null && Hud.editing()) {
            worst = new ItemStack(Items.DIAMOND_CHESTPLATE);
            worstP = 0.1f;
        }
        Fonts.Atlas f = font(13 * s), small = font(10 * s);
        String t = worst == null ? "" : "Ломается: " + Math.round(worstP * 100) + "%";
        float w = 34 * s + Math.max(f.width("Ломается: 100%"), f.width(t)), h = 30 * s;
        float[] p = place(mc, m, w, h);
        if (worst == null) return;
        float pulse = 0.65f + 0.35f * (float) Math.abs(Math.sin(System.currentTimeMillis() / 260.0));
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 9 * s, s, m.f("alpha") / 100f);
        Draw.outline(ctx, p[0], p[1], w, h, 9 * s, Math.max(1, 1.2f * s), Draw.alpha(0xFFFF4A3A, pulse), Draw.alpha(0xFFFF4A3A, pulse * 0.5f));
        HudElements.item(ctx, worst, p[0] + 7 * s, p[1] + 7 * s, s, small);
        Draw.text(ctx, f, t, p[0] + 28 * s, p[1] + (h - f.lineHeight) / 2, Draw.alpha(0xFFFF6A5A, 0.6f + 0.4f * pulse));
        Draw.end(ctx);
    }

    // ===================== Better Near =====================
    private static final Map<java.util.UUID, Float> NEAR_ANIM = new HashMap<>();

    private static void betterNear(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.BETTER_NEAR;
        float s = Hud.scale(mc, m);
        float delta = Compat.tickDelta();
        Vec3d me = mc.player.getLerpedPos(delta);
        List<net.minecraft.client.network.AbstractClientPlayerEntity> list = new ArrayList<>();
        for (var pl : mc.world.getPlayers()) {
            if (pl == mc.player || !pl.isAlive() || pl.isSpectator()) continue;
            if (pl.getLerpedPos(delta).distanceTo(me) > m.f("range")) continue;
            list.add(pl);
        }
        list.sort((a, c) -> Double.compare(a.squaredDistanceTo(mc.player), c.squaredDistanceTo(mc.player)));
        int max = m.i("max");
        if (list.size() > max) list = list.subList(0, max);
        boolean editing = Hud.editing();
        if (list.isEmpty() && m.on("hide") && !editing) return;
        Fonts.Atlas title = font(12.5f * s), f = font(12 * s), small = font(10 * s);
        float pad = 8 * s, head = 22 * s, row = (m.on("health") ? 26 : 22) * s;
        float w = 168 * s;
        for (var pl : list) w = Math.max(w, 40 * s + f.width(pl.getName().getString()) + 64 * s);
        float h = head + pad + Math.max(1, list.size()) * row;
        float[] p = place(mc, m, w, h);
        float a = m.f("alpha") / 100f;
        int accent = Theme.accent() | 0xFF000000;
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 10 * s, s, a);
        // заголовок: иконка-радар, надпись и счётчик
        float hx = p[0] + pad, hy = p[1] + 7 * s;
        Draw.circle(ctx, hx + 5 * s, hy + 6 * s, 5 * s, Draw.alpha(accent, 0.25f));
        Draw.circle(ctx, hx + 5 * s, hy + 6 * s, 2.2f * s, accent);
        Draw.text(ctx, title, "Рядом", hx + 15 * s, hy, WHITE);
        String cnt = String.valueOf(list.size());
        float cw = small.width(cnt) + 10 * s;
        Draw.round(ctx, p[0] + w - pad - cw, hy - s, cw, 14 * s, 7 * s, Draw.alpha(accent, 0.22f));
        Draw.text(ctx, small, cnt, p[0] + w - pad - cw + 5 * s, hy + 0.5f * s, WHITE);
        Draw.round(ctx, p[0] + pad, p[1] + head, w - pad * 2, Math.max(0.5f, 0.6f * s), 0.3f * s, Draw.alpha(0xFFFFFFFF, 0.07f));
        if (list.isEmpty()) {
            Draw.text(ctx, f, "Никого рядом", p[0] + pad, p[1] + head + pad, GREY);
            Draw.end(ctx);
            return;
        }
        float camYaw = mc.player.getYaw(delta);
        Set<java.util.UUID> seen = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            var pl = list.get(i);
            seen.add(pl.getUuid());
            float k = NEAR_ANIM.merge(pl.getUuid(), 0f, (o, n) -> o);
            k = Math.min(1, k + dt * 5);
            NEAR_ANIM.put(pl.getUuid(), k);
            float ry = p[1] + head + pad * 0.6f + i * row;
            float ox = (1 - k) * -12 * s;
            Draw.fade = k;
            float fx = p[0] + pad + 9 * s + ox, fy = ry + row / 2 - 1 * s;
            Draw.circle(ctx, fx, fy, 10 * s, Draw.alpha(accent, 0.35f));
            Draw.face(ctx, Compat.skin(pl), fx, fy, 8.5f * s);
            double dist = pl.getLerpedPos(delta).distanceTo(me);
            int dc = dist < 8 ? 0xFFFF5A5A : dist < 24 ? 0xFFFFC93A : 0xFF5BE37D;
            String name = pl.getName().getString();
            float nx = fx + 15 * s;
            Draw.text(ctx, f, name, nx, ry + (m.on("health") ? 3 : 5) * s, WHITE);
            String ds = String.format(Locale.ROOT, "%.0f м", dist);
            float rx = p[0] + w - pad + ox;
            if (m.on("arrow")) {
                // направление на игрока относительно взгляда
                Vec3d d = pl.getLerpedPos(delta).subtract(me);
                double ang = Math.toRadians(Math.toDegrees(Math.atan2(d.z, d.x)) - 90 - camYaw);
                float ax = rx - 6 * s, ay = fy;
                float sx = (float) Math.sin(ang), sy = (float) -Math.cos(ang);
                float tipX = ax + sx * 5.5f * s, tipY = ay + sy * 5.5f * s;
                float bx = ax - sx * 3.5f * s, by = ay - sy * 3.5f * s;
                Draw.line(ctx, bx, by, tipX, tipY, 1.6f * s, dc);
                Draw.line(ctx, tipX, tipY, tipX - (sx * 3 - sy * 2.4f) * s, tipY - (sy * 3 + sx * 2.4f) * s, 1.6f * s, dc);
                Draw.line(ctx, tipX, tipY, tipX - (sx * 3 + sy * 2.4f) * s, tipY - (sy * 3 - sx * 2.4f) * s, 1.6f * s, dc);
                rx -= 17 * s;
            }
            float dw = small.width(ds) + 10 * s;
            Draw.round(ctx, rx - dw, fy - 7 * s, dw, 14 * s, 7 * s, Draw.alpha(dc, 0.16f));
            Draw.text(ctx, small, ds, rx - dw + 5 * s, fy - 6 * s, dc);
            if (m.on("health")) {
                float hp = pl.getHealth() + pl.getAbsorptionAmount(), mx = Math.max(1, pl.getMaxHealth());
                float bw = rx - dw - 6 * s - nx, by = ry + 18 * s;
                Draw.round(ctx, nx, by, bw, 2.5f * s, 1.25f * s, 0x30FFFFFF);
                Draw.round(ctx, nx, by, Math.max(s, bw * Math.min(1, hp / mx)), 2.5f * s, 1.25f * s,
                        Draw.lerpColor(0xFFFF5A5A, 0xFF5BE37D, Math.min(1, hp / mx)));
            }
            Draw.fade = 1;
        }
        NEAR_ANIM.keySet().retainAll(seen);
        Draw.end(ctx);
    }

    // ===================== Server Info =====================
    private static void serverInfo(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.SERVER_INFO;
        float s = Hud.scale(mc, m);
        List<String[]> lines = new ArrayList<>();
        boolean sp = mc.isInSingleplayer() || mc.getCurrentServerEntry() == null;
        if (m.on("ip")) lines.add(new String[]{"Сервер", sp ? "Одиночная игра" : mc.getCurrentServerEntry().address});
        if (m.on("tps")) lines.add(new String[]{"TPS", String.format(Locale.ROOT, "%.1f", Island.Tps.get())});
        if (m.on("ping") && !sp && mc.getNetworkHandler() != null) {
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (e != null) lines.add(new String[]{"Пинг", e.getLatency() + " мс"});
        }
        if (m.on("online") && mc.getNetworkHandler() != null)
            lines.add(new String[]{"Онлайн", String.valueOf(mc.getNetworkHandler().getPlayerList().size())});
        if (m.on("brand") && mc.getNetworkHandler() != null && mc.getNetworkHandler().getBrand() != null)
            lines.add(new String[]{"Ядро", mc.getNetworkHandler().getBrand()});
        if (QuickHud.on()) {
            QuickHud.server(ctx, mc, lines);
            return;
        }
        Fonts.Atlas f = font(12 * s), b = font(12 * s);
        float tw = 0;
        for (String[] l : lines) tw = Math.max(tw, f.width(l[0]) + 14 * s + b.width(l[1]));
        float pad = 8 * s, row = 17 * s;
        float w = Math.max(110 * s, tw + pad * 2), h = pad * 2 + Math.max(1, lines.size()) * row - 3 * s;
        float[] p = place(mc, m, w, h);
        int accent = Theme.accent();
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 9 * s, s, m.f("alpha") / 100f);
        for (int i = 0; i < lines.size(); i++) {
            String[] l = lines.get(i);
            float y = p[1] + pad + i * row;
            Draw.text(ctx, f, l[0], p[0] + pad, y, GREY);
            int vc = WHITE;
            if (l[0].equals("TPS")) {
                double v = Island.Tps.get();
                vc = v >= 18 ? 0xFF5BE37D : v >= 13 ? 0xFFFFC93A : 0xFFFF5A5A;
            }
            Draw.text(ctx, b, l[1], p[0] + w - pad - b.width(l[1]), y, i == 0 ? accent | 0xFF000000 : vc);
        }
        Draw.end(ctx);
    }

    // ===================== Music Player =====================
    private static void music(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.MUSIC;
        Media.poll();
        float s = Hud.scale(mc, m);
        boolean has = !Media.title.isEmpty();
        float w = 230 * s, h = 64 * s;
        float[] p = place(mc, m, w, h);
        if (!has && m.on("hide") && !Hud.editing()) return;
        String title = has ? Media.title : "Ничего не играет";
        String artist = has ? Media.artist : "Включите музыку в браузере или плеере";
        Fonts.Atlas f = font(13.5f * s), small = font(10.5f * s);
        float a = m.f("alpha") / 100f;
        int accent = Theme.accent();
        Draw.begin(ctx);
        Hud.panel(ctx, p[0], p[1], w, h, 12 * s, s, a);
        float pad = 8 * s, art = h - pad * 2, tx = p[0] + pad;
        if (m.on("cover")) {
            net.minecraft.util.Identifier cov = has ? Island.coverTexture(mc) : null;
            float ax = p[0] + pad, ay = p[1] + pad;
            if (cov != null) Draw.image(ctx, cov, ax, ay, art, art, 8 * s, (qx, qy) -> new float[]{(qx - ax) / art, (qy - ay) / art},
                    Draw.alpha(0xFFFFFFFF, Island.coverAlpha()));
            else {
                Draw.gradient(ctx, ax, ay, art, art, 8 * s, Draw.alpha(accent, 0.6f), Draw.alpha(accent, 0.2f));
                float nx = ax + art / 2, ny = ay + art / 2; // нота
                Draw.circle(ctx, nx - 4 * s, ny + 7 * s, 4 * s, WHITE);
                Draw.round(ctx, nx - 0.5f * s, ny - 9 * s, 2.2f * s, 17 * s, s, WHITE);
                Draw.line(ctx, nx + 1 * s, ny - 8 * s, nx + 7 * s, ny - 4 * s, 2.2f * s, WHITE);
            }
            tx += art + 9 * s;
        }
        float maxW = p[0] + w - pad - tx;
        Draw.text(ctx, f, cut(f, title, maxW), tx, p[1] + 10 * s, WHITE);
        Draw.text(ctx, small, cut(small, artist, maxW), tx, p[1] + 27 * s, GREY);
        if (m.on("bar") && has && Media.duration > 0) {
            double pos = Math.max(0, Math.min(Media.duration, Media.now()));
            float by = p[1] + h - 15 * s;
            Draw.round(ctx, tx, by, maxW, 3 * s, 1.5f * s, 0x30FFFFFF);
            Draw.round(ctx, tx, by, Math.max(s, maxW * (float) (pos / Media.duration)), 3 * s, 1.5f * s, accent);
            String t1 = time(pos), t2 = time(Media.duration);
            Fonts.Atlas tf = font(8.5f * s);
            Draw.text(ctx, tf, t1, tx, by + 5 * s, GREY);
            Draw.text(ctx, tf, t2, tx + maxW - tf.width(t2), by + 5 * s, GREY);
        } else if (has) {
            String app = Media.appName(Media.source);
            if (!app.isEmpty()) Draw.text(ctx, small, app, tx, p[1] + 43 * s, Draw.alpha(accent, 0.9f));
        }
        Draw.end(ctx);
    }

    private static String time(double sec) {
        int t = (int) sec;
        return t / 60 + ":" + String.format(Locale.ROOT, "%02d", t % 60);
    }

    private static String cut(Fonts.Atlas f, String s, float max) {
        if (f.width(s) <= max) return s;
        while (s.length() > 1 && f.width(s + "...") > max) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    // ===================== Toggle Sneak =====================
    private static void sneak(DrawContext ctx, MinecraftClient mc) {
        float s = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f);
        Fonts.Atlas f = font(11 * s);
        String t = "Присед";
        float w = f.width(t) + 16 * s, h = 18 * s;
        float x = mc.getWindow().getFramebufferWidth() / 2f - w / 2, y = mc.getWindow().getFramebufferHeight() - 80 * s;
        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 9 * s, s, 0.7f);
        Draw.text(ctx, f, t, x + 8 * s, y + (h - f.lineHeight) / 2, WHITE);
        Draw.end(ctx);
    }

    // ===================== превью скриншота =====================
    private static final net.minecraft.util.Identifier SHOT = net.minecraft.util.Identifier.of("overvisuals", "dynamic/screenshot");
    private static net.minecraft.client.texture.NativeImageBackedTexture shotTex;
    private static final java.util.concurrent.atomic.AtomicReference<net.minecraft.client.texture.NativeImage> SHOT_PENDING = new java.util.concurrent.atomic.AtomicReference<>();
    private static java.io.File shotLoaded;
    private static long shotShown;
    private static float shotW = 1, shotH = 1;

    private static void preview(DrawContext ctx, MinecraftClient mc) {
        java.io.File f = PlayerPlus.shot;
        if (f != null && f != shotLoaded) {
            shotLoaded = f;
            Thread t = new Thread(() -> {
                try {
                    java.awt.image.BufferedImage img = null;
                    for (int i = 0; i < 10 && img == null; i++) {
                        try {
                            img = javax.imageio.ImageIO.read(f);
                        } catch (Exception ignored) { }
                        if (img == null) Thread.sleep(100);
                    }
                    if (img == null) return;
                    int W = 320, H = Math.max(1, img.getHeight() * W / img.getWidth());
                    java.awt.image.BufferedImage sm = new java.awt.image.BufferedImage(W, H, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    java.awt.Graphics2D g = sm.createGraphics();
                    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g.drawImage(img, 0, 0, W, H, null);
                    g.dispose();
                    var ni = new net.minecraft.client.texture.NativeImage(W, H, false);
                    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) ni.setColorArgb(x, y, sm.getRGB(x, y) | 0xFF000000);
                    var old = SHOT_PENDING.getAndSet(ni);
                    if (old != null) old.close();
                } catch (Throwable ignored) { }
            }, "Over Visuals screenshot preview");
            t.setDaemon(true);
            t.start();
        }
        var ni = SHOT_PENDING.getAndSet(null);
        if (ni != null) {
            try {
                if (shotTex != null) shotTex.close();
                shotW = ni.getWidth();
                shotH = ni.getHeight();
                shotTex = Compat.texture(ni);
                mc.getTextureManager().registerTexture(SHOT, shotTex);
                shotShown = System.currentTimeMillis();
            } catch (Throwable e) {
                shotShown = 0;
            }
        }
        long age = System.currentTimeMillis() - shotShown;
        if (shotShown == 0 || age > 3500) return;
        float k = age < 250 ? age / 250f : age > 3100 ? (3500 - age) / 400f : 1;
        float s = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f);
        float w = 200 * s, h = w * shotH / shotW;
        float x = mc.getWindow().getFramebufferWidth() - w - 14 * s + (1 - k) * 40 * s, y = mc.getWindow().getFramebufferHeight() - h - 40 * s;
        Draw.begin(ctx);
        float base = Draw.fade;
        Draw.fade = base * k;
        Hud.panel(ctx, x - 5 * s, y - 5 * s, w + 10 * s, h + 26 * s, 10 * s, s, 0.85f);
        float fx2 = x, fy2 = y;
        Draw.image(ctx, SHOT, x, y, w, h, 7 * s, (qx, qy) -> new float[]{(qx - fx2) / w, (qy - fy2) / h}, 0xFFFFFFFF);
        Fonts.Atlas pf = font(10.5f * s);
        String t = Modules.SCREENSHOT.on("copy") ? "Скриншот скопирован" : "Скриншот сохранён";
        Draw.text(ctx, pf, t, x + 2 * s, y + h + 5 * s, WHITE);
        Draw.fade = base;
        Draw.end(ctx);
    }
}
