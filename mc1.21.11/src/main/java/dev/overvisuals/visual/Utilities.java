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

    /** Предмет подсвечивается контуром-аурой сквозь блоки. */
    public static boolean itemGlow(Entity e) {
        Module m = Modules.ITEM_HIGHLIGHT;
        if (!m.enabled || !m.on("walls") || !(e instanceof ItemEntity)) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return false;
        double r = m.f("radius");
        return e.squaredDistanceTo(mc.player) <= r * r;
    }

    public static int itemGlowColor(Entity e, int vanilla) {
        if (!(e instanceof ItemEntity item) || !itemGlow(e)) return vanilla;
        return (item.getStack().hasGlint() ? 0xFFC94A : Modules.ITEM_HIGHLIGHT.color()) & 0xFFFFFF;
    }

    private static void items(MinecraftClient mc, float delta) {
        Module m = Modules.ITEM_HIGHLIGHT;
        double radius = m.f("radius");
        Vec3d eye = mc.player.getCameraPosVec(1f);
        int base = m.color();
        int shown = 0;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item) || shown > 80) continue;
            Vec3d p = e.getLerpedPos(delta);
            double d = p.distanceTo(eye);
            if (d > radius) continue;
            shown++;
            ItemStack stack = item.getStack();
            // зачарованные и редкие предметы - золотые
            int color = stack.hasGlint() ? 0xFFFFC94A : base;
            float fade = (float) Math.min(1, (radius - d) / 4);
            double bob = Math.sin(clock * 2.5 + e.getId()) * 0.03;
            if (m.on("aura")) Mesh.orb(p.add(0, 0.25 + bob, 0), 0.55, color, 0.35f * fade);
            Mesh.glowRing(p.add(0, 0.03, 0), 0.32, 0.05, color, 0.7f * fade);
            if (m.on("names") && d < radius * 0.75) {
                String name = stack.getName().getString() + (stack.getCount() > 1 ? "  x" + stack.getCount() : "");
                WorldText.billboard(name, p.add(0, 0.75 + bob, 0), 0.16 * Math.max(1, d / 10), Fx.white(color, 0.6f));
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
