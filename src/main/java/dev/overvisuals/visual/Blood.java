package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Hit Particles, режим «Кровь»: капли вылетают из места удара, падают и остаются пятнами на блоках. */
public final class Blood {
    private Blood() { }

    private static final int MAX_DROPS = 420, MAX_SPOTS = 260;
    private static final int FRESH = 0xFFB01010, DARK = 0xFF7A0808, DRY = 0xFF3E0606;
    private static final Random RND = new Random();

    private static final class Drop {
        Vec3d p, v;
        double size;
        float age, light;
        int color;
    }

    /** Пятно: заранее построенный многоугольник на грани блока. */
    private static final class Spot {
        Vec3d c, down; // down - куда стекает по стене, null на полу
        Vec3d[] edge;
        List<Vec3d[]> specks;
        BlockPos block;
        BlockState state;
        double run;
        float age, light, life;
    }

    /** С цели ещё немного капает после удара. */
    private record Drip(LivingEntity who, float[] left) { }

    private static final List<Drop> DROPS = new ArrayList<>();
    private static final List<Spot> SPOTS = new ArrayList<>();
    private static final List<Drip> DRIPS = new ArrayList<>();
    private static ClientWorld world;

    public static void reset() {
        DROPS.clear();
        SPOTS.clear();
        DRIPS.clear();
        world = null;
    }

    static void burst(LivingEntity target) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        if (world != mc.world) reset();
        world = mc.world;
        Module m = Modules.HIT_PARTICLES;
        Vec3d mid = new Vec3d(target.getX(), target.getY() + target.getHeight() * 0.62, target.getZ());
        Vec3d at = mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == target ? hit.getPos().lerp(mid, 0.25) : mid;
        Vec3d away = new Vec3d(target.getX() - mc.player.getX(), 0, target.getZ() - mc.player.getZ());
        away = away.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : away.normalize();
        Vec3d side = new Vec3d(-away.z, 0, away.x);
        boolean crit = mc.player.fallDistance > 0 && !mc.player.isOnGround();
        // частые слабые удары дают меньше крови
        float power = (0.35f + 0.65f * mc.player.getAttackCooldownProgress(0.5f)) * (crit ? 1.4f : 1);
        int n = Math.max(3, Math.round(m.i("count") * power));
        double lash = RND.nextBoolean() ? 1 : -1; // брызги тянутся за ударом меча
        float light = light(BlockPos.ofFloored(mid));
        for (int i = 0; i < n && DROPS.size() < MAX_DROPS; i++) {
            Drop d = new Drop();
            d.p = at.add(RND.nextGaussian() * 0.07, RND.nextGaussian() * 0.09, RND.nextGaussian() * 0.07);
            double k = RND.nextDouble(), s = 0.7 + RND.nextDouble() * 0.6;
            d.v = away.multiply((0.4 + 2.6 * k) * s).add(side.multiply((lash * 1.5 * k + RND.nextGaussian() * 1.1) * s))
                    .add(0, (0.8 + RND.nextDouble() * 2.6) * s, 0);
            if (RND.nextInt(4) == 0) d.v = new Vec3d(-d.v.x * 0.55, d.v.y * 0.8, -d.v.z * 0.55); // часть летит к нам
            double r = RND.nextDouble();
            d.size = (0.016 + 0.034 * r * r) * m.f("size");
            d.color = RND.nextInt(3) == 0 ? DARK : FRESH;
            d.light = light;
            DROPS.add(d);
        }
        DRIPS.removeIf(q -> q.who == target);
        DRIPS.add(new Drip(target, new float[]{1.3f, 0.15f}));
    }

    static void render(MinecraftClient mc, float dt) {
        if (DROPS.isEmpty() && SPOTS.isEmpty() && DRIPS.isEmpty()) return;
        if (mc.world != world || !Modules.HIT_PARTICLES.enabled || Modules.HIT_PARTICLES.i("mode") != 2) {
            reset();
            return;
        }
        drip(dt);
        for (Iterator<Drop> it = DROPS.iterator(); it.hasNext(); ) {
            Drop d = it.next();
            d.age += dt;
            if (d.age > 5 || !fly(d, dt)) {
                it.remove();
                continue;
            }
            // капля вытянута по скорости: тонкий хвост и круглая голова
            int c = shade(d.color, d.light);
            double len = Math.min(0.26, d.v.length() * 0.04);
            Vec3d tail = d.v.lengthSquared() < 1e-6 ? d.p : d.p.subtract(d.v.normalize().multiply(len + d.size));
            streak(tail, d.p, d.size * 0.72, c);
        }
        spots(dt);
    }

    private static void drip(float dt) {
        for (Iterator<Drip> it = DRIPS.iterator(); it.hasNext(); ) {
            Drip q = it.next();
            q.left[0] -= dt;
            q.left[1] -= dt;
            if (q.left[0] <= 0 || q.who.isRemoved()) {
                it.remove();
                continue;
            }
            if (q.left[1] > 0 || DROPS.size() >= MAX_DROPS) continue;
            q.left[1] = 0.1f + RND.nextFloat() * 0.16f;
            Drop d = new Drop();
            double w = q.who.getWidth() * 0.4;
            d.p = new Vec3d(q.who.getX() + (RND.nextDouble() * 2 - 1) * w, q.who.getY() + q.who.getHeight() * (0.4 + 0.2 * RND.nextDouble()),
                    q.who.getZ() + (RND.nextDouble() * 2 - 1) * w);
            d.v = new Vec3d(RND.nextGaussian() * 0.15, 0, RND.nextGaussian() * 0.15);
            d.size = (0.014 + RND.nextDouble() * 0.014) * Modules.HIT_PARTICLES.f("size");
            d.color = FRESH;
            d.light = light(BlockPos.ofFloored(d.p));
            DROPS.add(d);
        }
    }

    /** Полёт капли; false - упала (или растворилась в воде). */
    private static boolean fly(Drop d, float dt) {
        d.v = d.v.multiply(Math.exp(-0.5 * dt)).add(0, -13 * dt, 0);
        Vec3d to = d.p.add(d.v.multiply(dt));
        BlockPos pos = BlockPos.ofFloored(to);
        BlockState s = world.getBlockState(pos);
        if (s.isAir()) {
            d.p = to;
            return true;
        }
        if (!s.getFluidState().isEmpty()) return false;
        if (!s.getCollisionShape(world, pos).isEmpty()) {
            // луч точно находит грань: ступени, плиты и ковры тоже
            BlockHitResult hit = world.raycast(new RaycastContext(d.p, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, ShapeContext.absent()));
            if (hit.getType() == HitResult.Type.BLOCK) {
                if (hit.getSide() != Direction.DOWN && !hit.isInsideBlock()) land(d, hit);
                return false;
            }
        }
        d.p = to;
        return true;
    }

    private static void land(Drop d, BlockHitResult hit) {
        Direction side = hit.getSide();
        Spot s = new Spot();
        s.block = hit.getBlockPos();
        s.state = world.getBlockState(s.block);
        Vec3d n = new Vec3d(side.getOffsetX(), side.getOffsetY(), side.getOffsetZ());
        boolean floor = side == Direction.UP;
        // оси пятна в плоскости грани
        Direction du = side.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST, dv = floor ? Direction.SOUTH : Direction.UP;
        Vec3d h = hit.getPos(), u = new Vec3d(du.getOffsetX(), 0, du.getOffsetZ()), v = floor ? new Vec3d(0, 0, 1) : new Vec3d(0, 1, 0);
        double plane = h.dotProduct(n), hu = h.dotProduct(u), hv = h.dotProduct(v);
        // пятно не должно висеть над краем блока
        double u0 = limit(s.block, side, du.getOpposite(), plane), u1 = limit(s.block, side, du, plane);
        double v0 = limit(s.block, side, dv.getOpposite(), plane), v1 = limit(s.block, side, dv, plane);
        double r = d.size * (2.3 + RND.nextDouble() * 1.9), fast = Math.min(1, d.v.length() / 9);
        double along = Math.atan2(d.v.dotProduct(v), d.v.dotProduct(u)); // косой удар вытягивает пятно
        double flat = Math.hypot(d.v.dotProduct(v), d.v.dotProduct(u)) / Math.max(1e-3, d.v.length()), pull = floor ? 1 + 0.9 * flat : 1;
        double lift = 0.004 + RND.nextDouble() * 0.005;
        s.c = place(n, u, v, plane + lift, hu, hv, u0, u1, v0, v1);
        s.edge = blob(n, u, v, plane + lift, hu, hv, r, pull, along, d.size > 0.026 ? 18 : 11, u0, u1, v0, v1);
        s.specks = new ArrayList<>();
        if (d.size > 0.026) for (int i = 0; i < 2 + RND.nextInt(3); i++) {
            double a = along + RND.nextGaussian() * 0.9, q = r * (1.5 + RND.nextDouble() * 1.3 * (0.6 + fast));
            s.specks.add(blob(n, u, v, plane + lift, hu + Math.cos(a) * q, hv + Math.sin(a) * q, r * (0.13 + 0.16 * RND.nextDouble()), 1, 0, 6, u0, u1, v0, v1));
        }
        if (!floor) {
            s.run = Math.min(d.size * (5 + RND.nextDouble() * 9), hv - v0);
            s.down = new Vec3d(0, -1, 0);
        }
        s.light = light(s.block.offset(side));
        s.life = Modules.HIT_PARTICLES.f("stain") * (0.85f + 0.3f * RND.nextFloat());
        SPOTS.add(s);
        if (SPOTS.size() > MAX_SPOTS) for (int i = 0; i < SPOTS.size() - MAX_SPOTS; i++) SPOTS.get(i).life = Math.min(SPOTS.get(i).life, SPOTS.get(i).age + 0.5f);
    }

    /** Докуда тянется ровная поверхность в сторону dir: край блока или дальше, если сосед вровень. */
    private static double limit(BlockPos b, Direction side, Direction dir, double plane) {
        boolean plus = dir.getDirection() == Direction.AxisDirection.POSITIVE;
        BlockPos q = b.offset(dir);
        BlockState s = world.getBlockState(q);
        var shape = s.getCollisionShape(world, q);
        boolean flush = !shape.isEmpty() && world.getBlockState(q.offset(side)).getCollisionShape(world, q.offset(side)).isEmpty();
        if (flush) {
            boolean out = side.getDirection() == Direction.AxisDirection.POSITIVE;
            double face = (out ? shape.getMax(side.getAxis()) : shape.getMin(side.getAxis())) + q.getComponentAlongAxis(side.getAxis());
            flush = Math.abs((out ? face : -face) - plane) < 0.01;
        }
        if (flush) return b.getComponentAlongAxis(dir.getAxis()) + (plus ? 2 : -1);
        var own = world.getBlockState(b).getCollisionShape(world, b);
        if (own.isEmpty()) return b.getComponentAlongAxis(dir.getAxis()) + (plus ? 1 : 0);
        return b.getComponentAlongAxis(dir.getAxis()) + (plus ? own.getMax(dir.getAxis()) : own.getMin(dir.getAxis()));
    }

    private static Vec3d place(Vec3d n, Vec3d u, Vec3d v, double plane, double a, double b, double u0, double u1, double v0, double v1) {
        a = Math.max(u0, Math.min(u1, a));
        b = Math.max(v0, Math.min(v1, b));
        return n.multiply(plane).add(u.multiply(a)).add(v.multiply(b));
    }

    /** Неровный круг; pull вытягивает его вдоль угла along. */
    private static Vec3d[] blob(Vec3d n, Vec3d u, Vec3d v, double plane, double cu, double cv, double r, double pull, double along, int k,
                                double u0, double u1, double v0, double v1) {
        Vec3d[] out = new Vec3d[k];
        double ca = Math.cos(along), sa = Math.sin(along), ph = RND.nextDouble() * 6.28;
        for (int i = 0; i < k; i++) {
            double t = Math.PI * 2 * i / k, q = r * (0.86 + 0.14 * Math.sin(t * 3 + ph) + (RND.nextDouble() - 0.4) * 0.15);
            double x = Math.cos(t) * q * pull, y = Math.sin(t) * q;
            out[i] = place(n, u, v, plane, cu + x * ca - y * sa, cv + x * sa + y * ca, u0, u1, v0, v1);
        }
        return out;
    }

    private static void spots(float dt) {
        for (Iterator<Spot> it = SPOTS.iterator(); it.hasNext(); ) {
            Spot s = it.next();
            s.age += dt;
            if (s.age >= s.life || world.getBlockState(s.block) != s.state) { // время вышло или блок сломали
                it.remove();
                continue;
            }
            double grow = 1 - Math.pow(1 - Math.min(1, s.age / 0.22), 3);
            float a = Math.min(1, (s.life - s.age) / 1.5f), dry = Math.min(1, s.age / 9);
            int base = Shapes.blend(FRESH, DRY, dry);
            int in = Mesh.alpha(shade(base, s.light), 0.95f * a), out = Mesh.alpha(shade(base, s.light * 0.72f), 0.9f * a);
            fan(s.c, s.edge, grow, in, out);
            for (Vec3d[] q : s.specks) fan(q[0].lerp(q[3], 0.5), q, grow, out, out);
            if (s.down != null && s.run > 0.02) { // потёк по стене, с каплей на конце
                double len = s.run * (1 - Math.exp(-s.age * 1.6)), w = s.c.distanceTo(s.edge[0]) * 0.32;
                Vec3d end = s.c.add(s.down.multiply(len)), sx = s.edge[0].subtract(s.c);
                sx = new Vec3d(sx.x, 0, sx.z);
                if (sx.lengthSquared() < 1e-8) continue;
                sx = sx.normalize().multiply(w);
                Mesh.solid(s.c.subtract(sx), s.c.add(sx), end.add(sx.multiply(0.7)), end.subtract(sx.multiply(0.7)), in, in, out, out);
                Vec3d tip = end.add(s.down.multiply(w * 1.4));
                Mesh.solid(end.subtract(sx.multiply(0.7)), end.add(sx.multiply(0.7)), tip, tip, out);
            }
        }
    }

    private static void fan(Vec3d c, Vec3d[] e, double k, int in, int out) {
        Vec3d prev = c.lerp(e[e.length - 1], k);
        for (Vec3d q : e) {
            Vec3d next = c.lerp(q, k);
            Mesh.solid(c, prev, next, c, in, out, out, in);
            prev = next;
        }
    }

    /** Капля в полёте: хвост сходит в точку, голова скруглена. */
    private static void streak(Vec3d tail, Vec3d head, double r, int color) {
        Vec3d dir = head.subtract(tail), x = dir.crossProduct(Mesh.camera().subtract(head));
        if (x.lengthSquared() < 1e-10) x = Mesh.right();
        x = x.normalize().multiply(r);
        Mesh.solid(tail, head.subtract(x), head.add(x), tail, color);
        Vec3d f = dir.lengthSquared() < 1e-10 ? Mesh.up().multiply(-r) : dir.normalize().multiply(r);
        Vec3d prev = head.subtract(x);
        for (int i = 1; i <= 4; i++) {
            double t = Math.PI * i / 4;
            Vec3d next = head.subtract(x.multiply(Math.cos(t))).add(f.multiply(Math.sin(t)));
            Mesh.solid(head, prev, next, head, color);
            prev = next;
        }
    }

    /** Освещённость места: ночью и в пещере кровь темнее. */
    private static float light(BlockPos p) {
        int l = Math.max(world.getLightLevel(LightType.BLOCK, p), world.getLightLevel(LightType.SKY, p) - world.getAmbientDarkness());
        return 0.4f + 0.6f * Math.max(0, Math.min(15, l)) / 15f;
    }

    private static int shade(int c, float k) {
        return 0xFF000000 | ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }
}
