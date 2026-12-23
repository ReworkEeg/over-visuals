package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/** Полезные функции: Zoom, Toggle Sprint, Death Point, Item Highlight, Weather. */
public final class Utilities {
    private Utilities() {}

    // ================= Zoom =================
    private static boolean zoomHeld, zoomToggled, keyWas;
    private static float zoomNow = 1f;
    private static long zoomLast = System.nanoTime();

    /** Вызывается каждый тик с состоянием клавиши зума. */
    public static void zoomKey(boolean down) {
        Module m = Modules.ZOOM;
        if (m.i("mode") == 1) {
            if (down && !keyWas) zoomToggled = !zoomToggled;
            zoomHeld = zoomToggled;
        } else zoomHeld = down;
        keyWas = down;
    }

    /** Сейчас рисуются руки (их зум не трогает). */
    public static boolean inHand;

    /** Текущее увеличение без шага анимации. */
    public static float zoomNow() { return zoomNow; }

    /** Во сколько раз сейчас увеличена картинка (1 - без зума), плавно. */
    public static float zoom() {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - zoomLast) / 1e9f);
        zoomLast = now;
        float want = zoomHeld && MinecraftClient.getInstance().currentScreen == null ? Modules.ZOOM.f("factor") : 1f;
        if (Modules.ZOOM.on("smooth")) zoomNow += (want - zoomNow) * Math.min(1f, dt * 12f);
        else zoomNow = want;
        if (Math.abs(zoomNow - 1f) < 0.002f) zoomNow = 1f;
        return zoomNow;
    }

    // ================= тик =================
    private static boolean wasDead;
    private static Vec3d deathPos;
    private static String deathDim = "";
    private static long deathTime;

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        findBehind(mc);
        // Toggle Sprint: бег включается сам, когда идёте вперёд
        if (Modules.TOGGLE_SPRINT.enabled && mc.options.forwardKey.isPressed() && !mc.player.isSneaking()
                && !mc.player.isSprinting() && !mc.player.isUsingItem() && !mc.player.horizontalCollision
                && (mc.player.getHungerManager().getFoodLevel() > 6 || mc.player.getAbilities().allowFlying)) {
            mc.player.setSprinting(true);
        }
        // Death Point: запоминаем, где умерли
        boolean dead = mc.player.isDead();
        if (dead && !wasDead) {
            deathPos = mc.player.getEntityPos();
            deathDim = mc.world.getRegistryKey().getValue().toString();
            deathTime = System.currentTimeMillis();
        }
        wasDead = dead;
        if (deathPos != null && Modules.DEATH_POINT.on("clear") && !dead
                && mc.world.getRegistryKey().getValue().toString().equals(deathDim) && mc.player.getEntityPos().distanceTo(deathPos) < 2.5) {
            deathPos = null; // дошли до места смерти
        }
    }

    // ================= отрисовка в мире =================
    private static float clock;
    private static long last = System.nanoTime();

    public static void render(MinecraftClient mc, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        clock += dt;
        if (mc.player == null || mc.world == null) return;
        if (Modules.DEATH_POINT.enabled) deathPoint(mc);
        if (Modules.ITEM_HIGHLIGHT.enabled) items(mc, delta);
        if (Modules.WEATHER.enabled) weather(mc);
    }

    private static void deathPoint(MinecraftClient mc) {
        if (deathPos == null || !mc.world.getRegistryKey().getValue().toString().equals(deathDim)) return;
        Module m = Modules.DEATH_POINT;
        int color = m.color();
        Vec3d eye = mc.player.getCameraPosVec(1f);
        double dist = eye.distanceTo(deathPos);
        // столб света виден издалека, вблизи становится мягче
        float a = (float) Math.min(1, 0.35 + dist / 40);
        Fx.lightColumn(deathPos, 60, 0.6, color, 0.45f * a, clock);
        Mesh.glowRing(deathPos.add(0, 0.05, 0), 0.7 + 0.08 * Math.sin(clock * 3), 0.08, color, 0.8f);
        // подпись держим не дальше 12 блоков от глаз, чтобы её было видно на любом расстоянии
        Vec3d label = deathPos.add(0, 2.4, 0);
        Vec3d dir = label.subtract(eye);
        double shown = Math.min(dir.length(), 12);
        Vec3d at = eye.add(dir.normalize().multiply(shown));
        double h = 0.22 * shown / 8;
        long ago = (System.currentTimeMillis() - deathTime) / 60000;
        WorldText.billboard("Место смерти", at, h, 0xFFFFFFFF);
        WorldText.billboard(String.format(Locale.ROOT, "%.0f м  ·  %d мин назад", dist, ago), at.add(Mesh.up().multiply(-h * 1.3)), h * 0.75,
                Fx.white(color, 0.5f));
    }

    /** Предметы за стеной: контур рисуется только им, на виду остаётся мягкий свет без обводки. */
    private static final java.util.Set<Integer> BEHIND = new java.util.HashSet<>();
    private static int wallTick;

    private static void findBehind(MinecraftClient mc) {
        Module m = Modules.ITEM_HIGHLIGHT;
        if (!m.enabled || !m.on("walls")) {
            BEHIND.clear();
            return;
        }
        if (wallTick++ % 4 != 0) return;
        BEHIND.clear();
        double r = m.f("radius");
        Vec3d eye = Mesh.camera();
        int checked = 0;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity) || e.squaredDistanceTo(mc.player) > r * r || checked++ > 80) continue;
            Vec3d to = new Vec3d(e.getX(), e.getY() + 0.3, e.getZ());
            if (mc.world.raycast(new net.minecraft.world.RaycastContext(eye, to, net.minecraft.world.RaycastContext.ShapeType.VISUAL,
                    net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player)).getType() != net.minecraft.util.hit.HitResult.Type.MISS) BEHIND.add(e.getId());
        }
    }

    public static boolean itemGlow(Entity e) {
        return e instanceof ItemEntity && Modules.ITEM_HIGHLIGHT.enabled && BEHIND.contains(e.getId());
    }

    /** Цвет предмета: свой у необычных, редких и эпических, остальные - выбранный. */
    private static int itemColor(ItemStack stack) {
        if (Modules.ITEM_HIGHLIGHT.on("rare")) switch (stack.getRarity()) {
            case UNCOMMON -> { return 0xFFFFD968; }
            case RARE -> { return 0xFF62DCFF; }
            case EPIC -> { return 0xFFD98BFF; }
            default -> { }
        }
        return Modules.ITEM_HIGHLIGHT.color();
    }

    public static int itemGlowColor(Entity e, int vanilla) {
        if (!(e instanceof ItemEntity item) || !itemGlow(e)) return vanilla;
        return itemColor(item.getStack()) & 0xFFFFFF;
    }

    private static void items(MinecraftClient mc, float delta) {
        Module m = Modules.ITEM_HIGHLIGHT;
        double radius = m.f("radius");
        Vec3d eye = Mesh.camera(), rt = Mesh.right(), up = Mesh.up();
        int shown = 0;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || shown > 80) continue;
            Vec3d p = e.getLerpedPos(delta);
            double d = p.distanceTo(eye);
            if (d > radius) continue;
            shown++;
            ItemStack stack = item.getStack();
            int color = itemColor(stack), id = e.getId();
            // появляется плавно, вместе с предметом, и плавно гаснет к краю радиуса
            float fade = (float) Math.min(1, (radius - d) / 4) * Math.min(1, (item.age + delta) / 10f);
            float breath = (float) (0.88 + 0.12 * Math.sin(clock * 1.8 + id));
            Vec3d mid = p.add(0, 0.28, 0);
            if (m.on("aura")) {
                // пятно света на земле и мягкий ореол позади предмета, сам предмет не засвечен
                if (e.isOnGround()) Motes.light(p.add(0, 0.02, 0), new Vec3d(0.95, 0, 0), new Vec3d(0, 0, 0.95), color, 0.55f * fade * breath);
                Vec3d back = mid.subtract(eye.subtract(mid).multiply(0.22 / Math.max(0.5, d)));
                Motes.light(back, rt.multiply(1.15), up.multiply(1.15), color, 0.6f * fade * breath);
                for (int i = 0; i < 4; i++) { // пылинки неторопливо поднимаются вокруг
                    double k = (clock * (0.28 + 0.1 * Fx.hash(id + i)) + Fx.hash(id * 1.3 + i * 7.7)) % 1.0, a = Fx.hash(id + i * 3.1) * 6.28 + clock * 0.6;
                    Motes.shape(Motes.BALL, p.add(Math.cos(a) * 0.24, 0.05 + k * 0.7, Math.sin(a) * 0.24), 0.013, 0, 0, Fx.white(color, 0.4f),
                            fade * (float) Math.sin(k * Math.PI) * 0.9f, 1f);
                }
            }
            if (m.on("beam")) {
                double tall = 0.8;
                Motes.light(p.add(0, tall * 0.8, 0), rt.multiply(0.16), new Vec3d(0, tall, 0), color, 0.42f * fade * breath);
                Motes.light(p.add(0, tall * 0.7, 0), rt.multiply(0.05), new Vec3d(0, tall * 0.8, 0), Fx.white(color, 0.6f), 0.5f * fade * breath);
            }
            if (m.on("names") && d < radius * 0.75) {
                String name = stack.getName().getString() + (stack.getCount() > 1 ? "  x" + stack.getCount() : "");
                WorldText.billboard(name, p.add(0, 0.78, 0), 0.14 * Math.max(1, d / 9), Mesh.alpha(Fx.white(color, 0.72f), Math.max(0.1f, fade)));
            }
        }
    }

    // ================= Weather =================
    private static void weather(MinecraftClient mc) {
        Module m = Modules.WEATHER;
        Vec3d cam = Mesh.camera();
        // под крышей погоды нет
        boolean open = mc.world.isSkyVisible(BlockPos.ofFloored(cam));
        weatherFade += ((open ? 1f : 0f) - weatherFade) * 0.05f;
        if (weatherFade < 0.02f) return;
        int mode = m.i("mode");
        if (mode == 5) return; // своей погоды нет - только убрать обычную
        int count = (int) (m.f("amount") * 3);
        double box = 14;
        Vec3d right = Mesh.right(), up = Mesh.up();
        for (int i = 0; i < count; i++) {
            double hx = Fx.hash(i * 1.31), hz = Fx.hash(i * 2.73), hy = Fx.hash(i * 4.17);
            double speed = switch (mode) {
                case 0 -> 0.9 + hy * 0.5;   // снег
                case 1, 2 -> 0.7 + hy * 0.4; // сакура, листья
                case 3 -> 0.15;             // звёзды почти висят
                default -> 9 + hy * 3;      // дождь
            };
            double fall = (clock * speed + hy * box * 2) % (box * 2);
            double sway = mode == 4 ? 0 : Math.sin(clock * (0.8 + hx) + i) * (mode == 0 ? 0.4 : 0.8);
            // частицы привязаны к сетке мира, поэтому не "ездят" вместе с камерой
            double x = Math.floor((cam.x - hx * box * 2) / (box * 2)) * box * 2 + hx * box * 2 + box * 2 + sway;
            double z = Math.floor((cam.z - hz * box * 2) / (box * 2)) * box * 2 + hz * box * 2 + box * 2 + Math.cos(clock * 0.7 + i) * 0.3;
            if (x - cam.x > box) x -= box * 2;
            if (z - cam.z > box) z -= box * 2;
            double y = cam.y + box - fall;
            Vec3d p = new Vec3d(x, y, z);
            double d = p.distanceTo(cam);
            if (d > box) continue;
            float a = (float) Math.min(1, (box - d) / 3) * weatherFade;
            switch (mode) {
                case 0 -> petal(p, 0.035 + hx * 0.025, i, 0xFFFFFFFF, 0.9f * a, right, up);
                case 1 -> petal(p, 0.07, clock * 2 + i, 0xFFFFB7D5, a, right, up);
                case 2 -> petal(p, 0.09, clock * 1.5 + i, hx > 0.5 ? 0xFFE0912C : 0xFFC4561E, a, right, up);
                case 3 -> {
                    float tw = (float) (0.5 + 0.5 * Math.sin(clock * 3 + i * 2.1));
                    Mesh.spark(p, 0.12, 0xFFFFF2B0, a * tw, i);
                }
                default -> Mesh.softLine(p.add(0, 0.5, 0), p, 0.012, 0.02, Mesh.alpha(0xFFAFC8E8, 0f), Mesh.alpha(0xFFCFE2FF, 0.6f * a));
            }
        }
    }

    private static float weatherFade;

    /** Лепесток или лист: маленький вращающийся ромбик. */
    private static void petal(Vec3d p, double r, double spin, int color, float a, Vec3d right, Vec3d up) {
        double c = Math.cos(spin), s = Math.sin(spin), flip = Math.abs(Math.cos(spin * 0.7));
        Vec3d ax = right.multiply(c * r).add(up.multiply(s * r)), ay = up.multiply(c * r * 0.55 * flip).subtract(right.multiply(s * r * 0.55 * flip));
        int col = Mesh.alpha(color, a);
        Mesh.solid(p.add(ax), p.add(ay), p.subtract(ax), p.subtract(ay), col);
    }
}
