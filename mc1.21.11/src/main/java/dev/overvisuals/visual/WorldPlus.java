package dev.overvisuals.visual;

import dev.overvisuals.Compat;
import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** Мировые функции v93: Breadcrumbs, Trajectories, Waypoints, Damage Numbers, Block Break, Time Changer. */
public final class WorldPlus {
    private WorldPlus() { }

    private static final Random RND = new Random();
    private static long last = System.nanoTime();
    private static float clock;

    // ===================== общий цикл =====================
    public static void reset() {
        CRUMBS.clear();
        HEALTH.clear();
        NUMBERS.clear();
        PIECES.clear();
        breakPos = null;
        timeWasOn = false;
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        if (Modules.BREADCRUMBS.enabled) crumbsTick(mc);
        if (Modules.DAMAGE_NUMBERS.enabled) damageTick(mc);
        if (Modules.BLOCK_BREAK.enabled) breakTick(mc);
        time(mc, 1f / 20f);
    }

    public static void render(MinecraftClient mc, float delta) {
        long now = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        clock += dt;
        if (mc.player == null || mc.world == null) return;
        time(mc, 0);
        if (Modules.BREADCRUMBS.enabled) crumbs(mc, delta);
        if (Modules.TRAJECTORIES.enabled) trajectory(mc, delta);
        if (Modules.WAYPOINTS.enabled) waypoints(mc);
        numbers(dt);
        if (Modules.BLOCK_BREAK.enabled) breaking(mc, dt);
    }

    // ===================== Time Changer =====================
    private static boolean timeWasOn;
    private static double cycle = -1;

    private static void time(MinecraftClient mc, float dt) {
        Module m = Modules.TIME_CHANGER;
        if (!m.enabled) {
            if (timeWasOn) { // вернуть ход времени - сервер сам пришлёт настоящее время
                mc.world.setTime(mc.world.getTime(), mc.world.getTimeOfDay(), true);
                timeWasOn = false;
                cycle = -1;
            }
            return;
        }
        timeWasOn = true;
        long t;
        switch (m.i("mode")) {
            case 0 -> t = 23500;
            case 1 -> t = 6000;
            case 2 -> t = 12600;
            case 3 -> t = 18000;
            case 4 -> t = (long) m.f("time");
            default -> {
                if (cycle < 0) cycle = mc.world.getTimeOfDay() % 24000;
                cycle = (cycle + dt * 20 * m.f("speed")) % 24000;
                t = (long) cycle;
            }
        }
        mc.world.setTime(mc.world.getTime(), t, false);
    }

    // ===================== Breadcrumbs =====================
    private static final ArrayDeque<Vec3d> CRUMBS = new ArrayDeque<>();
    private static String crumbDim = "";

    public static void clearCrumbs() { CRUMBS.clear(); }

    private static void crumbsTick(MinecraftClient mc) {
        String dim = mc.world.getRegistryKey().getValue().toString();
        if (!dim.equals(crumbDim)) {
            CRUMBS.clear();
            crumbDim = dim;
        }
        Vec3d p = Compat.pos(mc.player).add(0, 0.08, 0);
        Vec3d lastP = CRUMBS.peekLast();
        if (lastP != null && lastP.distanceTo(p) > 20) CRUMBS.clear(); // телепорт
        if (lastP == null || lastP.distanceTo(p) > 0.3) CRUMBS.addLast(p);
        int max = (int) Modules.BREADCRUMBS.f("length");
        while (CRUMBS.size() > max) CRUMBS.removeFirst();
    }

    private static void crumbs(MinecraftClient mc, float delta) {
        Module m = Modules.BREADCRUMBS;
        int color = m.color();
        double w = m.f("width");
        boolean fade = m.on("fade");
        int n = CRUMBS.size(), i = 0;
        Vec3d prev = null;
        for (Vec3d p : CRUMBS) {
            if (prev != null) {
                float a = fade ? 0.15f + 0.85f * i / (float) n : 1f;
                Mesh.line(prev, p, w, Mesh.alpha(color, a), true);
            }
            prev = p;
            i++;
        }
        if (prev != null) { // от последней точки - к ногам игрока
            Vec3d feet = mc.player.getLerpedPos(delta).add(0, 0.08, 0);
            Mesh.line(prev, feet, w, color, true);
        }
    }

    // ===================== Trajectories =====================
    private record Throw(double speed, double gravity, double drag, boolean arrow) { }

    private static Throw kind(MinecraftClient mc, ItemStack s, boolean using) {
        Module m = Modules.TRAJECTORIES;
        if (s.isEmpty()) return null;
        if (s.getItem() instanceof BowItem) {
            if (!m.on("bow") || !using) return null;
            float p = BowItem.getPullProgress(mc.player.getItemUseTime());
            return p < 0.1f ? null : new Throw(3.0 * p, 0.05, 0.99, true);
        }
        if (s.getItem() instanceof CrossbowItem) {
            if (!m.on("bow") || !CrossbowItem.isCharged(s)) return null;
            return new Throw(3.15, 0.05, 0.99, true);
        }
        if (s.isOf(Items.ENDER_PEARL)) return m.on("pearl") ? new Throw(1.5, 0.03, 0.99, false) : null;
        if (!m.on("throw")) return null;
        if (s.isOf(Items.SNOWBALL) || s.isOf(Items.EGG)) return new Throw(1.5, 0.03, 0.99, false);
        if (s.isOf(Items.TRIDENT)) return using ? new Throw(2.5, 0.05, 0.99, true) : null;
        if (s.isOf(Items.SPLASH_POTION) || s.isOf(Items.LINGERING_POTION)) return new Throw(0.5, 0.05, 0.99, false);
        if (s.isOf(Items.EXPERIENCE_BOTTLE)) return new Throw(0.7, 0.07, 0.99, false);
        return null;
    }

    private static void trajectory(MinecraftClient mc, float delta) {
        PlayerEntity pl = mc.player;
        Throw t = null;
        for (Hand h : Hand.values()) {
            ItemStack s = pl.getStackInHand(h);
            t = kind(mc, s, pl.isUsingItem() && pl.getActiveHand() == h);
            if (t != null) break;
        }
        if (t == null) return;
        Module m = Modules.TRAJECTORIES;
        int color = m.color();
        float yaw = pl.getYaw(delta), pitch = pl.getPitch(delta) - (t.speed < 1 ? 20 : 0);
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        Vec3d dir = new Vec3d(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr));
        Vec3d eye = pl.getCameraPosVec(delta);
        // снаряд вылетает чуть правее и ниже глаз (как в игре); от 1-го лица линия так не загораживает прицел
        Vec3d side = new Vec3d(-Math.cos(yr), 0, -Math.sin(yr)).multiply(0.16);
        Vec3d pos = eye.add(side).add(0, -0.1, 0);
        Vec3d vel = dir.multiply(t.speed);
        Vec3d pv = pl.getVelocity();
        vel = vel.add(pv.x, pl.isOnGround() ? 0 : pv.y, pv.z);
        Vec3d hit = null;
        Entity hitEntity = null;
        Vec3d prev = pos;
        for (int i = 0; i < 300; i++) {
            Vec3d next = pos.add(vel);
            BlockHitResult bh = mc.world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, pl));
            Vec3d end = bh.getType() == HitResult.Type.MISS ? next : bh.getPos();
            // попадание в сущность
            Box area = new Box(pos, end).expand(1);
            double best = Double.MAX_VALUE;
            for (Entity e : mc.world.getOtherEntities(pl, area, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
                var r = e.getBoundingBox().expand(0.3).raycast(pos, end);
                if (r.isPresent() && r.get().distanceTo(pos) < best) {
                    best = r.get().distanceTo(pos);
                    hitEntity = e;
                    end = r.get();
                }
            }
            float a = Math.max(0.25f, 1f - i / 120f);
            // у самых глаз линию не рисуем — иначе она толстая и засвечивает пол-экрана
            Vec3d from = pos;
            double de = end.distanceTo(eye);
            if (de > 1.6) {
                if (from.distanceTo(eye) < 1.6) {
                    double k = 0;
                    for (int q = 1; q <= 16; q++) { k = q / 16.0; if (from.lerp(end, k).distanceTo(eye) >= 1.6) break; }
                    from = from.lerp(end, k);
                }
                Mesh.line(from, end, 0.022, Mesh.alpha(color, a * Math.min(1f, (float) (from.distanceTo(eye) - 1.2))), true);
            }
            if (hitEntity != null || bh.getType() != HitResult.Type.MISS) {
                hit = end;
                break;
            }
            prev = pos;
            pos = next;
            vel = vel.multiply(t.drag).add(0, -t.gravity, 0);
            if (pos.y < mc.world.getBottomY() - 10) break;
        }
        if (hit != null && m.on("hit")) {
            int hc = hitEntity != null ? 0xFFFF4A4A : color;
            float pulse = 0.8f + 0.2f * (float) Math.sin(clock * 6);
            Mesh.orb(hit, 0.35 * pulse, hc, 0.9f);
            Mesh.glowRingFacing(hit, 0.3 * pulse, 0.05, hc, 0.9f);
            if (hitEntity != null) outline(hitEntity.getBoundingBox(), hc);
        }
    }

    private static void outline(Box b, int c) {
        Vec3d[] v = new Vec3d[8];
        for (int i = 0; i < 8; i++)
            v[i] = new Vec3d((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
        int[][] e = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] p : e) Mesh.line(v[p[0]], v[p[1]], 0.025, c, true);
    }

    // ===================== Waypoints =====================
    public record Waypoint(String world, String dim, String name, double x, double y, double z) { }

    private static String worldId(MinecraftClient mc) {
        if (mc.getCurrentServerEntry() != null) return mc.getCurrentServerEntry().address.toLowerCase(Locale.ROOT);
        if (mc.getServer() != null) return "sp:" + mc.getServer().getSaveProperties().getLevelName();
        return "?";
    }

    public static List<Waypoint> waypointsAll() {
        List<Waypoint> out = new ArrayList<>();
        for (String e : Modules.WAYPOINTS.get("list").text.split(";")) {
            String[] p = e.split("\\|");
            if (p.length != 6) continue;
            try {
                out.add(new Waypoint(p[0], p[1], p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]), Double.parseDouble(p[5])));
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    private static void save(List<Waypoint> list) {
        StringBuilder b = new StringBuilder();
        for (Waypoint w : list) {
            if (b.length() > 0) b.append(';');
            b.append(clean(w.world)).append('|').append(w.dim).append('|').append(clean(w.name)).append('|')
                    .append(String.format(Locale.ROOT, "%.1f|%.1f|%.1f", w.x, w.y, w.z));
        }
        Modules.WAYPOINTS.get("list").text = b.toString();
        Config.save();
    }

    private static String clean(String s) { return s.replace("|", " ").replace(";", " "); }

    /** Точки текущего мира и измерения. */
    public static List<Waypoint> here(MinecraftClient mc) {
        List<Waypoint> out = new ArrayList<>();
        if (mc.world == null) return out;
        String w = worldId(mc), d = mc.world.getRegistryKey().getValue().toString();
        for (Waypoint p : waypointsAll()) if (p.world.equals(clean(w)) && p.dim.equals(d)) out.add(p);
        return out;
    }

    public static String addWaypoint(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return "Нет мира";
        List<Waypoint> all = waypointsAll();
        if (name == null || name.isBlank()) name = "Точка " + (here(mc).size() + 1);
        Vec3d p = Compat.pos(mc.player);
        String n = name.trim();
        all.removeIf(w -> w.name.equalsIgnoreCase(n) && w.world.equals(clean(worldId(mc))));
        all.add(new Waypoint(clean(worldId(mc)), mc.world.getRegistryKey().getValue().toString(), n, p.x, p.y, p.z));
        save(all);
        if (!Modules.WAYPOINTS.enabled) Modules.WAYPOINTS.enabled = true;
        return "Точка «" + n + "» поставлена";
    }

    public static boolean removeWaypoint(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<Waypoint> all = waypointsAll();
        boolean r = all.removeIf(w -> w.name.equalsIgnoreCase(name.trim()) && w.world.equals(clean(worldId(mc))));
        save(all);
        return r;
    }

    public static void clearWaypoints() {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<Waypoint> all = waypointsAll();
        all.removeIf(w -> w.world.equals(clean(worldId(mc))));
        save(all);
    }

    private static void waypoints(MinecraftClient mc) {
        Module m = Modules.WAYPOINTS;
        int color = m.color();
        Vec3d eye = mc.player.getCameraPosVec(1f);
        for (Waypoint w : here(mc)) {
            Vec3d base = new Vec3d(w.x, w.y, w.z);
            double dist = eye.distanceTo(base);
            if (dist > m.f("range")) continue;
            if (m.on("beam")) Fx.lightColumn(base, 80, 0.5, color, 0.4f * (float) Math.min(1, 0.4 + dist / 40), clock);
            Mesh.glowRing(base.add(0, 0.05, 0), 0.6 + 0.06 * Math.sin(clock * 3), 0.07, color, 0.8f);
        }
    }

    // ===================== Damage Numbers =====================
    private static final Map<Integer, Float> HEALTH = new HashMap<>();
    private static final List<Num> NUMBERS = new ArrayList<>();
    private static int critTarget = -1;
    private static long critAt;

    private static final class Num {
        Vec3d pos, vel;
        String text;
        int color;
        float age, life, scale;
    }

    /** Удар игрока: запоминаем, был ли он критическим (в падении). */
    public static void onAttack(Entity e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        PlayerEntity p = mc.player;
        if (p == null) return;
        boolean crit = p.fallDistance > 0 && !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater() && !p.hasVehicle();
        critTarget = crit ? e.getId() : -1;
        critAt = System.currentTimeMillis();
    }

    private static void damageTick(MinecraftClient mc) {
        Module m = Modules.DAMAGE_NUMBERS;
        Vec3d me = Compat.pos(mc.player);
        Map<Integer, Float> seen = new HashMap<>();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || e == mc.player) continue;
            if (Compat.pos(e).squaredDistanceTo(me) > 48 * 48) continue;
            float hp = le.getHealth() + le.getAbsorptionAmount();
            Float was = HEALTH.get(e.getId());
            seen.put(e.getId(), hp);
            if (was == null) continue;
            float d = hp - was;
            if (Math.abs(d) < 0.05f) continue;
            if (d > 0 && !m.on("heal")) continue;
            boolean crit = d < 0 && m.on("crit") && critTarget == e.getId() && System.currentTimeMillis() - critAt < 600;
            Num n = new Num();
            n.pos = new Vec3d(e.getX() + RND.nextGaussian() * 0.25, e.getY() + e.getHeight() * 0.9, e.getZ() + RND.nextGaussian() * 0.25);
            n.vel = new Vec3d(RND.nextGaussian() * 0.5, 2.4, RND.nextGaussian() * 0.5);
            n.life = m.f("life");
            n.scale = crit ? 1.45f : 1f;
            float amt = Math.abs(d);
            n.text = (d > 0 ? "+" : "") + (amt >= 10 || Math.abs(amt - Math.round(amt)) < 0.05f
                    ? String.valueOf(Math.round(amt)) : String.format(Locale.ROOT, "%.1f", amt)) + (crit ? "!" : "");
            n.color = d > 0 ? 0xFF5BE37D : crit ? 0xFFFFC93A : amt >= 8 ? 0xFFFF4A3A : 0xFFFFFFFF;
            if (NUMBERS.size() < 200) NUMBERS.add(n);
        }
        HEALTH.clear();
        HEALTH.putAll(seen);
    }

    private static void numbers(float dt) {
        if (NUMBERS.isEmpty()) return;
        float size = Modules.DAMAGE_NUMBERS.f("size") / 100f;
        Iterator<Num> it = NUMBERS.iterator();
        while (it.hasNext()) {
            Num n = it.next();
            n.age += dt;
            if (n.age > n.life) {
                it.remove();
                continue;
            }
            n.vel = n.vel.add(0, -4.5 * dt, 0).multiply(Math.exp(-1.5 * dt));
            n.pos = n.pos.add(n.vel.multiply(dt));
            float k = Math.min(1, n.age / 0.1f);
            double pop = k < 1 ? k * 1.5 : 1 + 0.5 * Math.exp(-(n.age - 0.1) * 10) * Math.cos((n.age - 0.1) * 22);
            float fade = Math.min(1, (n.life - n.age) * 3);
            double h = 0.32 * size * n.scale * pop * Math.max(1, Mesh.camera().distanceTo(n.pos) / 7);
            Vec3d toCam = Mesh.camera().subtract(n.pos).normalize();
            // тень чуть позади и ниже - цифры читаются на любом фоне
            WorldText.billboard(n.text, n.pos.add(Mesh.up().multiply(-h * 0.07)).add(Mesh.right().multiply(h * 0.06)),
                    h, Mesh.alpha(0xFF000000, 0.55f * fade));
            WorldText.billboard(n.text, n.pos.add(toCam.multiply(0.01)), h, Mesh.alpha(n.color, fade));
        }
    }

    // ===================== Block Break =====================
    private static BlockPos breakPos;
    private static BlockState breakState;
    private static float progress, shownProgress;
    private static final List<Piece> PIECES = new ArrayList<>();

    private static final class Piece {
        Vec3d pos, vel;
        double size;
        float yaw, spin, age, life;
        int color;
    }

    private static void breakTick(MinecraftClient mc) {
        var im = (dev.overvisuals.mixin.InteractionManagerAccessor) mc.interactionManager;
        if (mc.interactionManager.isBreakingBlock() && im.overvisuals$pos() != null) {
            BlockPos p = im.overvisuals$pos();
            if (!p.equals(breakPos)) shownProgress = 0;
            breakPos = p;
            breakState = mc.world.getBlockState(p);
            progress = im.overvisuals$progress();
            return;
        }
        breakPos = null; // сам блок рассыпается в onBroken (его вызывает игра, когда блок сломан)
        progress = 0;
    }

    /** Мгновенно сломанный блок (креатив, ломание с одного удара). */
    public static void onBroken(BlockPos pos, BlockState state) {
        if (!Modules.BLOCK_BREAK.enabled || !Modules.BLOCK_BREAK.on("shatter") || state == null || state.isAir()) return;
        shatter(MinecraftClient.getInstance(), pos, state);
    }

    private static void shatter(MinecraftClient mc, BlockPos pos, BlockState state) {
        int base = 0xFF000000 | state.getMapColor(mc.world, pos).color;
        if ((base & 0xFFFFFF) == 0) base = 0xFF8A8A8A;
        int n = (int) Modules.BLOCK_BREAK.f("pieces");
        for (int i = 0; i < n && PIECES.size() < 400; i++) {
            Piece p = new Piece();
            p.pos = Vec3d.ofCenter(pos).add(RND.nextGaussian() * 0.22, RND.nextGaussian() * 0.22, RND.nextGaussian() * 0.22);
            p.vel = new Vec3d(RND.nextGaussian() * 1.6, 2 + RND.nextDouble() * 2.5, RND.nextGaussian() * 1.6);
            p.size = 0.07 + RND.nextDouble() * 0.12;
            p.yaw = RND.nextFloat() * 6.28f;
            p.spin = (RND.nextFloat() - 0.5f) * 14;
            p.life = 0.9f + RND.nextFloat() * 0.8f;
            float shade = 0.75f + RND.nextFloat() * 0.35f;
            p.color = Fx.white(darken(base, shade), 0f);
            PIECES.add(p);
        }
    }

    private static int darken(int c, float k) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)), b = Math.min(255, (int) ((c & 255) * k));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void breaking(MinecraftClient mc, float dt) {
        Module m = Modules.BLOCK_BREAK;
        if (breakPos != null && m.on("progress")) {
            shownProgress += (progress - shownProgress) * Math.min(1, dt * 18);
            double g = 0.002, p = Math.max(0.02, shownProgress);
            Vec3d o = new Vec3d(breakPos.getX(), breakPos.getY(), breakPos.getZ());
            int c = m.color();
            Mesh.box(o, 0, -g, -g, -g, 1 + g, p, 1 + g, Mesh.alpha(c, 0.28f));
            outline(new Box(breakPos).expand(0.004), Mesh.alpha(c, 0.9f));
            // трещины: блок слегка «дрожит» сеткой линий в такт ударам
            float shake = (float) Math.sin(clock * 40) * 0.01f * shownProgress;
            outline(new Box(breakPos).expand(0.01 + shake), Mesh.alpha(0xFFFFFFFF, 0.25f * shownProgress));
        }
        Iterator<Piece> it = PIECES.iterator();
        while (it.hasNext()) {
            Piece p = it.next();
            p.age += dt;
            if (p.age > p.life) {
                it.remove();
                continue;
            }
            p.vel = p.vel.add(0, -14 * dt, 0).multiply(Math.exp(-0.8 * dt));
            Vec3d next = p.pos.add(p.vel.multiply(dt));
            BlockPos bp = BlockPos.ofFloored(next.x, next.y - p.size, next.z);
            if (!mc.world.getBlockState(bp).getCollisionShape(mc.world, bp).isEmpty()) { // отскок от пола
                p.vel = new Vec3d(p.vel.x * 0.5, Math.abs(p.vel.y) * 0.3, p.vel.z * 0.5);
                next = p.pos;
                p.spin *= 0.6f;
            }
            p.pos = next;
            p.yaw += p.spin * dt;
            float fade = Math.min(1, (p.life - p.age) * 3);
            double s = p.size * (0.5 + 0.5 * fade);
            Mesh.box(p.pos, p.yaw, -s, -s, -s, s, s, s, p.color);
        }
    }
}
