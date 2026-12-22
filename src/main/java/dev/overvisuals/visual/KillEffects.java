package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Эффекты убийства по настоящей модели жертвы. В момент убийства мод запоминает геометрию тела
 * (с текстурой, бронёй и предметами), прячет настоящую сущность и дальше рисует только свою копию:
 * она замерзает, каменеет, стекленеет или сгорает, трескается и разбивается на куски тела,
 * которые разлетаются, падают на землю и тают. Сервер ничего не замечает.
 */
public final class KillEffects {
    public static final String[] NAMES = {"Заморозка", "Камень", "Стекло", "Угли", "Разлёт", "Разрыв", "Разрез", "Тунг-тунг"};

    private static final int FREEZE = 0, STONE = 1, GLASS = 2, EMBER = 3, SCATTER = 4, BURST = 5, SLICE = 6, TUNG = 7;

    /** Кусок тела: часть поверхности модели вокруг своего центра и его движение. */
    private static final class Piece {
        final Map<RenderLayer, List<ModelCapture.Vertex[]>> quads = new LinkedHashMap<>();
        Vec3d center = Vec3d.ZERO; // в осях модели (от ног жертвы)
        double radius;
        Vec3d offset = Vec3d.ZERO, vel = Vec3d.ZERO;
        Vector3f axis = new Vector3f(0, 1, 0);
        float angle, spin;
        boolean resting;
        int count;
    }

    /** Сосулька: растёт из поверхности тела и после разлома летит вместе со своим куском. */
    private record Spike(int piece, Vec3d base, Vec3d dir, double len, double wid, float delay) {}

    /** Мелкий осколок или крошка. */
    private static final class Bit {
        Vec3d p, v;
        double size;
        int color;
        float life, max, spin;
        boolean blood, landed;
    }

    /** Пятно крови на земле. */
    private record Splat(Vec3d at, double radius, float born, int seed) {}

    private static final class Effect {
        LivingEntity victim;
        Vec3d pos, forward;
        double ground, height;
        int mode, seed;
        float time, speed, last = -1;
        long lastNanos;
        int stage;
        /** Мелко нарезанная поверхность тела. */
        final List<RenderLayer> layers = new ArrayList<>();
        final List<ModelCapture.Vertex[]> faces = new ArrayList<>();
        final List<Integer> owner = new ArrayList<>();
        final List<Piece> pieces = new ArrayList<>();
        final List<Spike> spikes = new ArrayList<>();
        final List<Bit> bits = new ArrayList<>();
        final List<Vec3d[]> cracks = new ArrayList<>();
        final List<Splat> splats = new ArrayList<>();
        /** Разрез: точка и нормаль плоскости (в осях модели). */
        Vec3d cutAt, cutNormal;
    }

    private static final List<Effect> ACTIVE = new ArrayList<>();
    /** Сущности, которые не нужно рисовать обычным способом. */
    private static final Map<Entity, Long> HIDDEN = new IdentityHashMap<>();
    private static final Random RND = new Random();

    public static boolean isHidden(Entity e) {
        if (HIDDEN.isEmpty()) return false;
        Entity owner = ServerModels.owner(e); // части серверной модели исчезают вместе с мобом
        if (owner != null) e = owner;
        Long until = HIDDEN.get(e);
        if (until == null) return false;
        if (System.currentTimeMillis() < until) return true;
        HIDDEN.remove(e);
        return false;
    }

    public static void reset() {
        ACTIVE.clear();
        HIDDEN.clear();
        Smoke.clear();
    }

    // ================= Запуск =================

    public static void start(MinecraftClient mc, LivingEntity victim) {
        if (ACTIVE.size() >= 6 || mc.player == null || mc.world == null || HIDDEN.containsKey(victim)) return;
        Effect e = new Effect();
        e.victim = victim;
        e.pos = new Vec3d(victim.getX(), victim.getY(), victim.getZ());
        Vec3d look = e.pos.subtract(new Vec3d(mc.player.getX(), e.pos.y, mc.player.getZ()));
        e.forward = look.lengthSquared() < 0.01 ? new Vec3d(0, 0, 1) : look.normalize();
        e.mode = Math.floorMod(Modules.KILL_EFFECT.i("mode"), NAMES.length);
        e.speed = Modules.KILL_EFFECT.f("speed");
        e.seed = RND.nextInt(100000);
        e.height = Math.max(0.3, victim.getHeight());
        e.ground = ground(mc, e.pos);

        List<ModelCapture.Part> parts = capture(victim);
        if (parts.isEmpty()) return;
        cut(e, parts);
        if (e.faces.isEmpty()) return;
        if (e.mode == SLICE) slice(e);
        else if (e.mode == TUNG) { }
        else split(e, Math.max(6, (int) Math.round(Modules.KILL_EFFECT.f("pieces") * Math.min(2.2, Math.max(0.6, e.height / 1.8)))));
        if (e.mode == FREEZE) spikes(e);
        if (e.mode <= EMBER) cracks(e);

        e.lastNanos = System.nanoTime();
        ACTIVE.add(e);
        HIDDEN.put(victim, System.currentTimeMillis() + 20000);
        switch (e.mode) {
            case FREEZE -> sound("entity.player.hurt_freeze", 0.8f, 1f);
            case STONE -> sound("block.stone.place", 0.6f, 1f);
            case GLASS -> sound("block.amethyst_block.chime", 1.3f, 1f);
            case EMBER -> sound("item.firecharge.use", 0.8f, 0.8f);
            case SLICE -> sound("item.trident.throw", 1.4f, 1f);
            default -> {
            }
        }
    }

    private static final Map<LivingEntity, List<ModelCapture.Part>> REMEMBERED = new java.util.WeakHashMap<>();

    /** Запоминает серверную модель при ударе. */
    public static void remember(LivingEntity v) {
        if (Modules.KILL_EFFECT.enabled && ServerModels.custom(v)) REMEMBERED.put(v, capture(v));
    }

    /** Геометрия жертвы в живой позе на момент убийства. */
    private static List<ModelCapture.Part> capture(LivingEntity v) {
        int deathTime = v.deathTime, hurtTime = v.hurtTime;
        EntityPose pose = v.getPose();
        v.deathTime = 0;
        v.hurtTime = 0;
        if (pose == EntityPose.DYING) v.setPose(EntityPose.STANDING);
        try {
            List<ModelCapture.Part> parts = ModelCapture.capture(v, 1f);
            // сервер мог убрать части модели раньше, чем пришла смерть - берём вид на момент удара
            return parts.isEmpty() && REMEMBERED.containsKey(v) ? REMEMBERED.get(v) : parts;
        } catch (Throwable t) {
            return List.of();
        } finally {
            v.deathTime = deathTime;
            v.hurtTime = hurtTime;
            if (pose == EntityPose.DYING) v.setPose(pose);
        }
    }

    /** Высота земли под жертвой (верх ближайшего твёрдого блока снизу). */
    private static double ground(MinecraftClient mc, Vec3d p) {
        BlockPos.Mutable bp = new BlockPos.Mutable();
        for (int dy = 0; dy < 8; dy++) {
            bp.set(p.x, p.y + 0.2 - dy, p.z);
            BlockState s = mc.world.getBlockState(bp);
            VoxelShape shape = s.getCollisionShape(mc.world, bp);
            if (!shape.isEmpty()) {
                double top = bp.getY() + shape.getMax(net.minecraft.util.math.Direction.Axis.Y);
                if (top <= p.y + 0.25) return top;
            }
        }
        return p.y;
    }

    private static void sound(String id, float pitch, float volume) {
        Sounds.vanilla(id, pitch, volume * Modules.KILL_EFFECT.f("volume") / 100f);
    }

    /** Режет каждую грань модели на кусочки не больше ~0.16 блока, чтобы тело ломалось не по граням кубов. */
    private static void cut(Effect e, List<ModelCapture.Part> parts) {
        final double step = 0.16;
        for (ModelCapture.Part part : parts) {
            for (ModelCapture.Vertex[] q : part.quads()) {
                if (q == null || q[0] == null || q[3] == null) continue;
                double l01 = dist(q[0], q[1]), l03 = dist(q[0], q[3]);
                int nu = Math.max(1, Math.min(6, (int) Math.ceil(l01 / step)));
                int nv = Math.max(1, Math.min(6, (int) Math.ceil(l03 / step)));
                for (int i = 0; i < nu; i++) {
                    for (int j = 0; j < nv; j++) {
                        float s0 = (float) i / nu, s1 = (float) (i + 1) / nu, t0 = (float) j / nv, t1 = (float) (j + 1) / nv;
                        ModelCapture.Vertex[] sub = {at(q, s0, t0), at(q, s1, t0), at(q, s1, t1), at(q, s0, t1)};
                        e.faces.add(sub);
                        e.layers.add(part.layer());
                    }
                }
            }
        }
    }

    private static double dist(ModelCapture.Vertex a, ModelCapture.Vertex b) {
        double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Точка грани по долям s (от v0 к v1) и t (от v0 к v3). */
    private static ModelCapture.Vertex at(ModelCapture.Vertex[] q, float s, float t) {
        return q[0].lerp(q[1], s).lerp(q[3].lerp(q[2], s), t);
    }

    private static Vec3d mid(ModelCapture.Vertex[] q) {
        return new Vec3d((q[0].x + q[1].x + q[2].x + q[3].x) / 4, (q[0].y + q[1].y + q[2].y + q[3].y) / 4,
                (q[0].z + q[1].z + q[2].z + q[3].z) / 4);
    }

    /** Делит поверхность на куски: центры раскиданы по телу как можно равномернее, грань идёт к ближайшему. */
    private static void split(Effect e, int count) {
        Random r = new Random(e.seed);
        int n = e.faces.size();
        Vec3d[] mids = new Vec3d[n];
        for (int i = 0; i < n; i++) mids[i] = mid(e.faces.get(i));
        count = Math.min(count, n);
        List<Vec3d> seeds = new ArrayList<>();
        seeds.add(mids[r.nextInt(n)]);
        double[] best = new double[n];
        java.util.Arrays.fill(best, Double.MAX_VALUE);
        while (seeds.size() < count) {
            Vec3d last = seeds.get(seeds.size() - 1);
            int far = 0;
            double farD = -1;
            for (int i = 0; i < n; i++) {
                best[i] = Math.min(best[i], weighted(mids[i], last));
                double d = best[i] * (0.75 + 0.5 * r.nextDouble()); // немного случайности: куски разного размера
                if (d > farD) {
                    farD = d;
                    far = i;
                }
            }
            seeds.add(mids[far]);
        }
        for (int s = 0; s < seeds.size(); s++) e.pieces.add(new Piece());
        for (int i = 0; i < n; i++) {
            int bestS = 0;
            double bd = Double.MAX_VALUE;
            for (int s = 0; s < seeds.size(); s++) {
                double d = weighted(mids[i], seeds.get(s));
                if (d < bd) {
                    bd = d;
                    bestS = s;
                }
            }
            Piece p = e.pieces.get(bestS);
            p.quads.computeIfAbsent(e.layers.get(i), k -> new ArrayList<>()).add(e.faces.get(i));
            p.center = p.center.add(mids[i]);
            p.count++;
            e.owner.add(bestS);
        }
        for (int i = 0; i < n; i++) {
            Piece p = e.pieces.get(e.owner.get(i));
            p.radius = Math.max(p.radius, mids[i].distanceTo(p.center.multiply(1.0 / p.count)));
        }
        for (Piece p : e.pieces) {
            if (p.count > 0) p.center = p.center.multiply(1.0 / p.count);
            p.axis = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian());
            if (p.axis.lengthSquared() < 1e-4f) p.axis.set(1, 0, 0);
            p.axis.normalize();
        }
    }

    private static double weighted(Vec3d a, Vec3d b) {
        double dx = a.x - b.x, dy = (a.y - b.y) * 1.15, dz = a.z - b.z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Сосульки: свисают с низа рук и тела, торчат вбок и вверх с остальных граней. */
    private static void spikes(Effect e) {
        Random r = new Random(e.seed * 31L + 7);
        int want = (int) Math.round(Math.min(46, 16 + e.faces.size() / 40.0) * KillFx.density());
        for (int tries = 0; tries < want * 6 && e.spikes.size() < want; tries++) {
            int i = r.nextInt(e.faces.size());
            ModelCapture.Vertex[] q = e.faces.get(i);
            if (e.layers.get(i).toString().contains("item")) continue;
            Vec3d n = new Vec3d(q[0].nx, q[0].ny, q[0].nz);
            if (n.lengthSquared() < 0.1) continue;
            n = n.normalize();
            Vec3d m = mid(q);
            if (m.y < 0.15 && n.y < 0.5) continue; // у ступней шипы растут из земли отдельно
            Vec3d dir;
            double len;
            if (n.y < -0.6) { // свисающие сосульки
                dir = new Vec3d(r.nextGaussian() * 0.12, -1, r.nextGaussian() * 0.12).normalize();
                len = 0.2 + r.nextDouble() * 0.3;
            } else {
                dir = n.add(r.nextGaussian() * 0.35, 0.25 + r.nextDouble() * 0.4, r.nextGaussian() * 0.35).normalize();
                len = 0.14 + r.nextDouble() * 0.24;
            }
            double wid = len * (0.2 + r.nextDouble() * 0.08);
            float delay = (float) (m.y / e.height) * 0.6f + r.nextFloat() * 0.25f;
            e.spikes.add(new Spike(e.owner.get(i), m.subtract(n.multiply(0.01)), dir, len, wid, delay));
        }
    }

    /** Трещины: ломаные по поверхности тела, по которым потом пойдёт разлом. */
    private static void cracks(Effect e) {
        Random r = new Random(e.seed * 17L + 3);
        int lines = 7 + (int) (e.height * 3);
        int n = e.faces.size();
        for (int l = 0; l < lines; l++) {
            int cur = r.nextInt(n);
            Vec3d dir = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            for (int step = 0; step < 7; step++) {
                Vec3d a = lift(e.faces.get(cur));
                int next = -1;
                double bestScore = Double.MAX_VALUE;
                for (int k = 0; k < 40; k++) {
                    int j = r.nextInt(n);
                    Vec3d b = lift(e.faces.get(j));
                    Vec3d d = b.subtract(a);
                    double len = d.length();
                    if (len < 0.05 || len > 0.3) continue;
                    double score = len - d.normalize().dotProduct(dir) * 0.15;
                    if (score < bestScore) {
                        bestScore = score;
                        next = j;
                    }
                }
                if (next < 0) break;
                Vec3d b = lift(e.faces.get(next));
                e.cracks.add(new Vec3d[]{a, b, new Vec3d(l, step, 0)});
                dir = b.subtract(a).normalize().add(r.nextGaussian() * 0.4, r.nextGaussian() * 0.4, r.nextGaussian() * 0.4).normalize();
                cur = next;
            }
        }
    }

    /** Середина грани, чуть приподнятая над поверхностью по нормали. */
    private static Vec3d lift(ModelCapture.Vertex[] q) {
        return mid(q).add(q[0].nx * 0.012, q[0].ny * 0.012, q[0].nz * 0.012);
    }

    // ================= Кадр =================

    public static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Smoke.render(mc.isPaused());
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (matrices == null || consumers == null || mc.world == null) return;
        Iterator<Effect> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Effect e = it.next();
            long now = System.nanoTime();
            float real = mc.isPaused() ? 0 : Math.min(0.05f, (now - e.lastNanos) / 1e9f);
            e.lastNanos = now;
            float dt = real * e.speed;
            e.time += dt;
            boolean done;
            try {
                done = switch (e.mode) {
                    case FREEZE -> freeze(mc, matrices, consumers, e, dt);
                    case STONE -> stone(mc, matrices, consumers, e, dt);
                    case GLASS -> glass(mc, matrices, consumers, e, dt);
                    case EMBER -> ember(mc, matrices, consumers, e, dt);
                    case BURST -> burstFx(mc, matrices, consumers, e, dt);
                    case SLICE -> sliceFx(mc, matrices, consumers, e, dt);
                    case TUNG -> tung(mc, matrices, consumers, e, dt);
                    default -> scatter(mc, matrices, consumers, e, dt);
                };
            } catch (RuntimeException ex) {
                done = true;
            }
            if (done || e.time > 14f) {
                HIDDEN.put(e.victim, System.currentTimeMillis() + 3000); // труп больше не показываем
                it.remove();
            }
        }
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float ease(float v) { v = clamp(v); return v * v * (3 - 2 * v); }

    private static int light(MinecraftClient mc, Vec3d p) {
        return WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(p.x, p.y + 0.5, p.z));
    }

    /** Насколько грань "побелела" (0..1): через белую часть текстуры оверлея. */
    private static int whiten(float k) {
        int v = Math.round(clamp(k / 0.75f) * 15);
        return OverlayTexture.packUv(15, v);
    }

    /** Окраска вершины тела до разлома: tint ниже/выше уровня level. */
    private interface Paint {
        int color(double y);
    }

    /** Рисует всё тело целиком (до разлома), с дрожью shake. */
    private static void body(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, Paint paint,
                             int overlay, Vec3d shake) {
        Matrix4f m = ms.peek().getPositionMatrix();
        Vec3d cam = Mesh.camera();
        int light = light(mc, e.pos);
        double bx = e.pos.x + shake.x - cam.x, by = e.pos.y + shake.y - cam.y, bz = e.pos.z + shake.z - cam.z;
        RenderLayer cur = null;
        VertexConsumer vc = null;
        for (int i = 0; i < e.faces.size(); i++) {
            RenderLayer layer = e.layers.get(i);
            if (layer != cur) {
                cur = layer;
                vc = vcp.getBuffer(layer);
            }
            for (ModelCapture.Vertex v : e.faces.get(i)) {
                vc.vertex(m, (float) (bx + v.x), (float) (by + v.y), (float) (bz + v.z)).color(paint.color(v.y))
                        .texture(v.u, v.v).overlay(overlay).light(light).normal(v.nx, v.ny, v.nz);
            }
        }
    }

    /** Мировые координаты точки куска (local — в осях модели). */
    private static Vec3d place(Effect e, Piece p, Quaternionf rot, Vec3d local, float scale) {
        Vector3f d = new Vector3f((float) (local.x - p.center.x), (float) (local.y - p.center.y), (float) (local.z - p.center.z));
        rot.transform(d.mul(scale));
        return e.pos.add(p.center).add(p.offset).add(d.x, d.y, d.z);
    }

    private static Quaternionf rot(Piece p) {
        return new Quaternionf().rotationAxis(p.angle, p.axis);
    }

    /** Рисует один кусок тела с его поворотом и масштабом. */
    private static void piece(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, Piece p,
                              float scale, int color, int overlay) {
        if (scale <= 0.02f || p.count == 0) return;
        Matrix4f m = ms.peek().getPositionMatrix();
        Vec3d cam = Mesh.camera();
        Quaternionf q = rot(p);
        Vec3d c = e.pos.add(p.center).add(p.offset);
        int light = light(mc, c);
        Vector3f d = new Vector3f(), n = new Vector3f();
        for (Map.Entry<RenderLayer, List<ModelCapture.Vertex[]>> en : p.quads.entrySet()) {
            VertexConsumer vc = vcp.getBuffer(en.getKey());
            for (ModelCapture.Vertex[] f : en.getValue()) {
                for (ModelCapture.Vertex v : f) {
                    d.set((float) (v.x - p.center.x), (float) (v.y - p.center.y), (float) (v.z - p.center.z)).mul(scale);
                    q.transform(d);
                    n.set(v.nx, v.ny, v.nz);
                    q.transform(n);
                    vc.vertex(m, (float) (c.x + d.x - cam.x), (float) (c.y + d.y - cam.y), (float) (c.z + d.z - cam.z))
                            .color(color).texture(v.u, v.v).overlay(overlay).light(light).normal(n.x, n.y, n.z);
                }
            }
        }
    }

    /** Полупрозрачная оболочка (лёд, стекло) поверх куска или всего тела. */
    private static void shell(Effect e, Piece p, float scale, double grow, int color, int edge, double level) {
        Quaternionf q = p == null ? null : rot(p);
        for (int i = 0; i < e.faces.size(); i++) {
            if (p != null && e.pieces.get(e.owner.get(i)) != p) continue;
            ModelCapture.Vertex[] f = e.faces.get(i);
            if (p == null && mid(f).y > level) continue;
            Vec3d[] w = new Vec3d[4];
            for (int k = 0; k < 4; k++) {
                ModelCapture.Vertex v = f[k];
                Vec3d local = new Vec3d(v.x + v.nx * grow, v.y + v.ny * grow, v.z + v.nz * grow);
                w[k] = p == null ? e.pos.add(local) : place(e, p, q, local, scale);
            }
            boolean rim = p == null && mid(f).y > level - 0.08;
            Mesh.solid(w[0], w[1], w[2], w[3], rim ? edge : color);
        }
    }

    /** Сосулька в мире. */
    private static void icicle(Vec3d base, Vec3d dir, double len, double wid, int a, int b) {
        if (len < 0.01) return;
        Vec3d side = dir.crossProduct(new Vec3d(0, 0, 1));
        if (side.lengthSquared() < 1e-4) side = dir.crossProduct(new Vec3d(1, 0, 0));
        side = side.normalize().multiply(wid);
        Vec3d other = dir.crossProduct(side).normalize().multiply(wid);
        Vec3d tip = base.add(dir.multiply(len));
        Vec3d[] ring = {base.add(side), base.add(other), base.subtract(side), base.subtract(other)};
        Vec3d inside = base.add(dir.multiply(len * 0.3));
        for (int i = 0; i < 4; i++) Mesh.shaded(ring[i], ring[(i + 1) % 4], tip, tip, i % 2 == 0 ? a : b, inside);
    }

    /** Разлом: куски получают скорость от центра тела и от направления удара. */
    private static void burst(Effect e, double out, double up, double push, double tumble) {
        Random r = new Random(e.seed * 7L + 1);
        Vec3d core = new Vec3d(0, e.height * 0.5, 0);
        for (Piece p : e.pieces) {
            Vec3d dir = p.center.subtract(core);
            dir = new Vec3d(dir.x, dir.y * 0.5, dir.z);
            dir = dir.lengthSquared() < 1e-4 ? new Vec3d(r.nextGaussian(), 0, r.nextGaussian()).normalize() : dir.normalize();
            double k = out * (0.6 + 0.8 * r.nextDouble());
            p.vel = dir.multiply(k).add(e.forward.multiply(push * (0.5 + r.nextDouble())))
                    .add(r.nextGaussian() * out * 0.2, up * (0.4 + 0.9 * r.nextDouble()) + p.center.y / e.height * up * 0.4, r.nextGaussian() * out * 0.2);
            p.spin = (float) (tumble * (0.5 + r.nextDouble()) * (r.nextBoolean() ? 1 : -1));
        }
    }

    /** Физика кусков: тяжесть, отскок от земли, трение, кувырок. */
    private static void simulate(Effect e, float dt, double gravity, double bounce) {
        int steps = Math.max(1, (int) Math.ceil(dt / 0.01f));
        float h = dt / steps;
        for (int s = 0; s < steps; s++) {
            for (Piece p : e.pieces) {
                if (p.resting) continue;
                p.vel = p.vel.add(0, -gravity * h, 0);
                p.offset = p.offset.add(p.vel.multiply(h));
                p.angle += p.spin * h;
                double floor = e.ground - e.pos.y + (p.radius > 0.3 ? -lowest(e, p) : Math.min(0.09, p.radius * 0.4));
                double y = p.center.y + p.offset.y;
                if (y < floor) {
                    p.offset = new Vec3d(p.offset.x, floor - p.center.y, p.offset.z);
                    if (p.vel.y < -0.6) {
                        p.vel = new Vec3d(p.vel.x * 0.62, -p.vel.y * bounce, p.vel.z * 0.62);
                        p.spin *= 0.55f;
                    } else {
                        p.vel = new Vec3d(p.vel.x * 0.86, 0, p.vel.z * 0.86);
                        p.spin *= 0.85f;
                        if (p.vel.lengthSquared() < 0.01) p.resting = true;
                    }
                }
            }
            for (Bit b : e.bits) {
                b.v = b.v.add(0, -gravity * 0.8 * h, 0).multiply(1 - 0.6 * h);
                b.p = b.p.add(b.v.multiply(h));
                if (b.p.y < e.ground + b.size * 0.5 && b.v.y < 0) {
                    if (b.blood && !b.landed) {
                        b.landed = true;
                        b.max = Math.min(b.max, b.life + 0.05f);
                        e.splats.add(new Splat(new Vec3d(b.p.x, e.ground, b.p.z), b.size * (2.2 + Fx.hash(e.splats.size() * 1.3 + e.seed) * 2.5),
                                e.time, e.seed + e.splats.size() * 7));
                    }
                    b.p = new Vec3d(b.p.x, e.ground + b.size * 0.5, b.p.z);
                    b.v = new Vec3d(b.v.x * 0.5, -b.v.y * 0.25, b.v.z * 0.5);
                }
                b.life += h;
            }
        }
    }

    private static void bits(Effect e, int count, Vec3d at, double speed, double up, double size, int c1, int c2, float life) {
        Random r = new Random(e.seed * 13L + count);
        int n = KillFx.count(count);
        for (int i = 0; i < n; i++) {
            Bit b = new Bit();
            b.p = at.add(r.nextGaussian() * 0.25, r.nextDouble() * e.height - at.y + e.pos.y, r.nextGaussian() * 0.25);
            Vec3d d = new Vec3d(r.nextGaussian(), 0, r.nextGaussian());
            d = d.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : d.normalize();
            b.v = d.multiply(speed * (0.4 + r.nextDouble())).add(e.forward.multiply(speed * 0.3)).add(0, up * (0.3 + r.nextDouble()), 0);
            b.size = size * (0.5 + r.nextDouble());
            b.color = r.nextInt(3) == 0 ? c2 : c1;
            b.max = life * (0.6f + 0.6f * r.nextFloat());
            b.spin = r.nextFloat() * 6;
            e.bits.add(b);
        }
    }

    private static void drawBits(Effect e, boolean glow) {
        for (Bit b : e.bits) {
            float k = 1 - clamp((b.life - b.max * 0.6f) / (b.max * 0.4f));
            if (k <= 0) continue;
            double s = b.size * k;
            if (glow) Mesh.orb(b.p, s * 2.2, b.color, k * 0.9f);
            else {
                float sp = b.spin + b.life * 9;
                Shapes.cube(b.p, new Quaternionf().rotationXYZ(sp, sp * 0.7f, b.spin), s, b.color);
            }
        }
    }

    /** Трещины, проступающие по телу (k: 0..1 — какая доля уже видна). */
    private static void drawCracks(Effect e, float k, int color, double width, boolean glow, Vec3d shake) {
        int total = e.cracks.size();
        for (Vec3d[] c : e.cracks) {
            float show = clamp(k * 1.4f - (float) (c[2].y / 7.0) * 0.4f);
            if (show <= 0) continue;
            Vec3d a = e.pos.add(c[0]).add(shake), b = e.pos.add(c[1]).add(shake);
            Mesh.line(a, a.add(b.subtract(a).multiply(show)), width, color, glow);
        }
        if (total == 0) return;
    }

    private static Vec3d jitter(Effect e, float amount) {
        if (amount <= 0) return Vec3d.ZERO;
        double t = e.time * 60;
        return new Vec3d(Math.sin(t * 1.7) * amount, 0, Math.cos(t * 2.3) * amount);
    }

    /** Насколько кусок ещё виден: в конце сжимается и исчезает. */
    private static float fade(Effect e, Piece p, float since, float lie) {
        int i = e.pieces.indexOf(p);
        float start = lie + (float) Fx.hash(i * 3.7 + e.seed) * 0.6f;
        return 1 - ease((since - start) / 0.6f);
    }

    /** Самая нижняя точка куска относительно его центра (с учётом поворота). */
    private static double lowest(Effect e, Piece p) {
        Quaternionf q = rot(p);
        Vector3f d = new Vector3f();
        double min = 0;
        for (List<ModelCapture.Vertex[]> l : p.quads.values()) {
            for (int i = 0; i < l.size(); i += 3) {
                ModelCapture.Vertex v = l.get(i)[0];
                d.set((float) (v.x - p.center.x), (float) (v.y - p.center.y), (float) (v.z - p.center.z));
                q.transform(d);
                min = Math.min(min, d.y);
            }
        }
        return min;
    }

    /** Наледь под ногами: полупрозрачное пятно с неровным краем и лучиками инея. */
    private static void frost(Vec3d c, double r, float a, int seed) {
        if (a <= 0.01f) return;
        int n = 20;
        int core = Mesh.alpha(0xFFDDF2FF, 0.55f * a), edge = Mesh.alpha(0xFFF4FBFF, 0.25f * a);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            double r1 = r * (0.8 + 0.35 * Fx.hash(i * 3.1 + seed)), r2 = r * (0.8 + 0.35 * Fx.hash(((i + 1) % n) * 3.1 + seed));
            Mesh.solid(c, c.add(Math.cos(t) * r1, 0, Math.sin(t) * r1), c.add(Math.cos(u) * r2, 0, Math.sin(u) * r2), c, core, edge, edge, core);
        }
        for (int i = 0; i < 7; i++) {
            double t = i * 0.9 + seed, len = r * (0.9 + 0.5 * Fx.hash(i * 5.3 + seed));
            Vec3d tip = c.add(Math.cos(t) * len, 0.003, Math.sin(t) * len);
            Mesh.line(c.add(0, 0.003, 0), tip, 0.02, Mesh.alpha(0xFFFFFFFF, 0.5f * a), false);
        }
    }

    // ================= Заморозка =================

    private static boolean freeze(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        final float creep = 0.85f, crack = 1.45f, shatter = 1.9f;
        float t = e.time;
        int ice = 0xFFAEE0FF;
        if (t < shatter) {
            float lvl = ease(t / creep);
            double level = -0.05 + lvl * (e.height + 0.15);
            float tremble = t > crack ? (t - crack) / (shatter - crack) : 0;
            Vec3d shake = jitter(e, tremble * 0.018f);
            body(mc, ms, vcp, e, y -> y < level ? ice : 0xFFFFFFFF, whiten(0.3f * lvl), shake);
            shell(e, null, 1, 0.025, Mesh.alpha(0xFFCDEEFF, 0.32f), Mesh.alpha(0xFFFFFFFF, 0.6f), level);
            // иней на земле
            frost(new Vec3d(e.pos.x, e.pos.y + 0.012, e.pos.z), 0.3 + 0.4 * lvl, 0.75f * lvl, e.seed);
            // сосульки на теле
            for (Spike s : e.spikes) {
                float g = ease((t - 0.35f - s.delay()) / 0.55f);
                if (g <= 0) continue;
                icicle(e.pos.add(s.base()).add(shake), s.dir(), s.len() * g, s.wid() * g, 0xFFF4FBFF, 0xFFCDEBFA);
            }
            // ледяные шипы из земли вокруг ног
            float grow = ease((t - 0.1f) / 0.6f);
            for (int i = 0; i < 9; i++) {
                double a = i * 2.39 + e.seed, d = 0.25 + Fx.hash(i * 2.3 + e.seed) * 0.3;
                Vec3d b = new Vec3d(e.pos.x + Math.cos(a) * d * 0.8, e.pos.y, e.pos.z + Math.sin(a) * d * 0.8);
                Vec3d dir = new Vec3d(Math.cos(a) * 0.5, 1, Math.sin(a) * 0.5).normalize();
                icicle(b, dir, (0.2 + 0.3 * Fx.hash(i * 7.1 + e.seed)) * grow, 0.07 * grow, 0xFFEEF9FF, 0xFFC2E4F6);
            }
            if (tremble > 0) drawCracks(e, tremble, 0xFFFFFFFF, 0.018, false, shake);
            if (t > creep) {
                int n = (int) Math.floor(t * 6);
                Vec3d glint = e.pos.add((Fx.hash(n + e.seed) - 0.5) * 0.6, e.height * Fx.hash(n * 1.7), (Fx.hash(n * 2.9) - 0.5) * 0.6);
                Mesh.spark(glint, 0.16, 0xFFFFFFFF, (float) Math.sin((t * 6 % 1) * Math.PI) * 0.8f, 0.6);
            }
            if (e.stage == 0 && t > crack) {
                e.stage = 1;
                sound("block.glass.hit", 0.7f, 0.9f);
            }
            return false;
        }
        Vec3d mid = e.pos.add(0, e.height / 2, 0);
        if (e.stage < 2) {
            e.stage = 2;
            burst(e, 1.8, 2.3, 0.8, 9);
            bits(e, 46, e.pos, 3.0, 4.0, 0.07, 0xFFEFFAFF, 0xFFB8E2F6, 1.4f);
            sound("block.glass.break", 0.75f, 1f);
            sound("entity.player.hurt_freeze", 1.3f, 0.6f);
            KillFx.kick(0.4f, mid);
        }
        float since = t - shatter;
        simulate(e, dt, 14, 0.32);
        boolean alive = false;
        for (Piece p : e.pieces) {
            float k = fade(e, p, since, 1.9f);
            if (k <= 0) continue;
            alive = true;
            piece(mc, ms, vcp, e, p, k, ice, whiten(0.3f));
            shell(e, p, k, 0.025, Mesh.alpha(0xFFCDEEFF, 0.35f), 0, 0);
            Vec3d c = e.pos.add(p.center).add(p.offset);
            // ледяная сердцевина куска, чтобы он не казался пустым внутри
            Shapes.cube(c, rot(p), p.radius * 0.9 * k, Mesh.alpha(0xFFBFE7FF, 0.75f));
        }
        Quaternionf[] rots = new Quaternionf[e.pieces.size()];
        for (Spike s : e.spikes) {
            Piece p = e.pieces.get(s.piece());
            float k = fade(e, p, since, 1.9f);
            if (k <= 0) continue;
            Quaternionf q = rots[s.piece()] == null ? (rots[s.piece()] = rot(p)) : rots[s.piece()];
            Vector3f d = new Vector3f((float) s.dir().x, (float) s.dir().y, (float) s.dir().z);
            q.transform(d);
            icicle(place(e, p, q, s.base(), k), new Vec3d(d.x, d.y, d.z), s.len() * k, s.wid() * k, 0xFFF4FBFF, 0xFFCDEBFA);
        }
        drawBits(e, false);
        if (since < 0.45f) {
            float k = since / 0.45f;
            Mesh.orb(mid, e.height * (0.6 + k), 0xFFCFEFFF, (1 - k) * 0.4f);
            for (int i = 0; i < 6; i++) {
                double a = i * 1.047 + e.seed;
                Mesh.puff(mid.add(Math.cos(a) * k * 0.9, (Fx.hash(i) - 0.4) * e.height * 0.6, Math.sin(a) * k * 0.9), 0.25 + k * 0.35, 0xFFFFFFFF, (1 - k) * 0.5f);
            }
        }
        float frost = 1 - clamp((since - 1.5f) / 1f);
        if (frost > 0) frost(new Vec3d(e.pos.x, e.pos.y + 0.012, e.pos.z), 0.7, 0.75f * frost, e.seed);
        return !alive && since > 0.5f;
    }

    // ================= Камень =================

    private static boolean stone(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        final float creep = 1.0f, crack = 1.15f, crumble = 1.7f;
        float t = e.time;
        int rock = 0xFF8C8A86;
        if (t < crumble) {
            float lvl = ease(t / creep);
            double level = -0.05 + lvl * (e.height + 0.15);
            float tremble = t > crack ? (t - crack) / (crumble - crack) : 0;
            Vec3d shake = jitter(e, tremble * 0.012f);
            body(mc, ms, vcp, e, y -> y < level ? rock : (y < level + 0.12 ? 0xFFB8B4AE : 0xFFFFFFFF), whiten(0.12f * lvl), shake);
            stoneSkin(e, null, 1, level, shake);
            if (tremble > 0) {
                drawCracks(e, tremble, 0xFF2A2724, 0.022, false, shake);
                if (e.stage == 0) {
                    e.stage = 1;
                    sound("block.stone.hit", 0.6f, 1f);
                }
                if (Fx.hash(Math.floor(t * 14) + e.seed) > 0.6) {
                    Vec3d p = e.pos.add((Fx.hash(t * 3) - 0.5) * 0.5, e.height * Fx.hash(t * 5.1), (Fx.hash(t * 7.3) - 0.5) * 0.5);
                    Mesh.cloud(p, 0.12, 0xFF8E8A84, 0.5f);
                }
            }
            return false;
        }
        Vec3d mid = e.pos.add(0, e.height / 2, 0);
        if (e.stage < 2) {
            e.stage = 2;
            burst(e, 0.7, 1.0, 0.25, 4);
            bits(e, 40, e.pos, 1.0, 1.5, 0.06, 0xFF7E7A74, 0xFF5E5A55, 1.6f);
            sound("block.deepslate.break", 0.6f, 1f);
            sound("block.stone.break", 0.8f, 1f);
            KillFx.kick(0.3f, mid);
        }
        float since = t - crumble;
        simulate(e, dt, 18, 0.18);
        boolean alive = false;
        for (Piece p : e.pieces) {
            float k = fade(e, p, since, 2.2f);
            if (k <= 0) continue;
            alive = true;
            piece(mc, ms, vcp, e, p, k, rock, whiten(0.12f));
            stoneSkin(e, p, k, 0, Vec3d.ZERO);
            Shapes.cube(e.pos.add(p.center).add(p.offset), rot(p), p.radius * 0.95 * k, 0xFF77736D);
        }
        drawBits(e, false);
        // клубы пыли от обвала
        for (int i = 0; i < 8; i++) {
            float k = clamp(since / 1.6f - i * 0.03f);
            if (k <= 0 || k >= 1) continue;
            double a = i * 0.785 + e.seed;
            Vec3d p = new Vec3d(e.pos.x + Math.cos(a) * (0.3 + k * 0.9), e.ground + 0.15 + k * 0.35, e.pos.z + Math.sin(a) * (0.3 + k * 0.9));
            Mesh.cloud(p, 0.25 + k * 0.4, 0xFF9A958E, (1 - k) * 0.55f);
        }
        return !alive && since > 1.6f;
    }

    /** Каменная корка: почти непрозрачная, с пятнами, чтобы тело любого цвета выглядело камнем. */
    private static void stoneSkin(Effect e, Piece p, float scale, double level, Vec3d shake) {
        Quaternionf q = p == null ? null : rot(p);
        for (int i = 0; i < e.faces.size(); i++) {
            if (p != null && e.pieces.get(e.owner.get(i)) != p) continue;
            ModelCapture.Vertex[] f = e.faces.get(i);
            Vec3d m = mid(f);
            if (p == null && m.y > level) continue;
            Vec3d[] w = new Vec3d[4];
            for (int k = 0; k < 4; k++) {
                ModelCapture.Vertex v = f[k];
                Vec3d local = new Vec3d(v.x + v.nx * 0.008, v.y + v.ny * 0.008, v.z + v.nz * 0.008);
                w[k] = p == null ? e.pos.add(shake).add(local) : place(e, p, q, local, scale);
            }
            double n = Fx.hash(m.x * 41 + m.y * 73 + m.z * 29 + e.seed);
            int c = Shapes.blend(0xFF6F6B66, 0xFFA29D96, n);
            boolean edge = p == null && m.y > level - 0.06;
            Mesh.solid(w[0], w[1], w[2], w[3], Mesh.alpha(edge ? 0xFFC8C3BB : c, edge ? 0.6f : 0.88f));
        }
    }

    // ================= Стекло =================

    private static boolean glass(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        final float sweep = 0.45f, crack = 0.9f, shatter = 1.25f;
        float t = e.time;
        int tint = 0xFFCFF3FF;
        if (t < shatter) {
            float lvl = ease(t / sweep);
            double level = e.height + 0.1 - lvl * (e.height + 0.2); // сверху вниз
            float tremble = t > crack ? (t - crack) / (shatter - crack) : 0;
            Vec3d shake = jitter(e, tremble * 0.01f);
            body(mc, ms, vcp, e, y -> y > level ? tint : 0xFFFFFFFF, whiten(0.25f * lvl), shake);
            for (int i = 0; i < e.faces.size(); i++) {
                ModelCapture.Vertex[] f = e.faces.get(i);
                if (mid(f).y < level) continue;
                Vec3d[] w = new Vec3d[4];
                for (int k = 0; k < 4; k++) {
                    ModelCapture.Vertex v = f[k];
                    w[k] = e.pos.add(shake).add(v.x + v.nx * 0.02, v.y + v.ny * 0.02, v.z + v.nz * 0.02);
                }
                Mesh.solid(w[0], w[1], w[2], w[3], Mesh.alpha(0xFFE8FBFF, 0.28f));
            }
            // блик бежит по телу
            if (t > sweep * 0.6f) {
                double band = ((t - sweep * 0.6f) / 0.6f % 1) * (e.height + 0.6) - 0.3;
                for (int i = 0; i < 4; i++) {
                    Vec3d g = e.pos.add((Fx.hash(i + e.seed) - 0.5) * 0.5, band + (Fx.hash(i * 3.3) - 0.5) * 0.2, (Fx.hash(i * 5.1) - 0.5) * 0.5);
                    Mesh.spark(g, 0.14, 0xFFFFFFFF, 0.8f, i);
                }
            }
            if (tremble > 0) {
                drawCracks(e, tremble, 0xFFFFFFFF, 0.012, true, shake);
                if (e.stage == 0) {
                    e.stage = 1;
                    sound("block.glass.hit", 1.4f, 1f);
                }
            }
            return false;
        }
        Vec3d mid = e.pos.add(0, e.height / 2, 0);
        if (e.stage < 2) {
            e.stage = 2;
            burst(e, 3.0, 2.4, 1.2, 13);
            bits(e, 60, e.pos, 3.8, 3.5, 0.05, 0xFFF4FDFF, 0xFFB5E8FF, 1.2f);
            sound("block.glass.break", 1.1f, 1f);
            sound("block.amethyst_cluster.break", 1.2f, 0.8f);
            KillFx.kick(0.35f, mid);
        }
        float since = t - shatter;
        simulate(e, dt, 15, 0.35);
        boolean alive = false;
        for (Piece p : e.pieces) {
            float k = fade(e, p, since, 1.3f);
            if (k <= 0) continue;
            alive = true;
            piece(mc, ms, vcp, e, p, k, tint, whiten(0.25f));
            shell(e, p, k, 0.02, Mesh.alpha(0xFFE8FBFF, 0.3f), 0, 0);
            Vec3d c = e.pos.add(p.center).add(p.offset);
            if (!p.resting && Fx.hash(e.pieces.indexOf(p) + Math.floor(since * 8)) > 0.75)
                Mesh.spark(c, 0.1, 0xFFFFFFFF, 0.7f * k, since * 3);
        }
        drawBits(e, false);
        if (since < 0.3f) Mesh.orb(mid, e.height * (0.5 + since * 2), 0xFFE8FBFF, (1 - since / 0.3f) * 0.45f);
        return !alive && since > 0.4f;
    }

    // ================= Угли =================

    private static boolean ember(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        final float burn = 1.1f, crumble = 1.35f;
        float t = e.time;
        int charred = 0xFF3B2C26, glow = 0xFFFF7A1E;
        if (t < crumble) {
            float lvl = ease(t / burn);
            double level = e.height + 0.1 - lvl * (e.height + 0.25); // сгорает сверху вниз
            body(mc, ms, vcp, e, y -> y > level + 0.1 ? charred : (y > level ? 0xFFFF9A55 : 0xFFFFFFFF), OverlayTexture.DEFAULT_UV, Vec3d.ZERO);
            // светящаяся кромка огня на границе
            for (int i = 0; i < e.faces.size(); i += 2) {
                Vec3d m = mid(e.faces.get(i));
                if (Math.abs(m.y - level - 0.03) > 0.07) continue;
                Mesh.orb(e.pos.add(lift(e.faces.get(i))), 0.07, glow, 0.6f);
            }
            drawCracks(e, clamp(lvl * 1.2f), 0xFFFF8A2A, 0.014, true, Vec3d.ZERO);
            // искры и дымок
            for (int i = 0; i < 5; i++) {
                double ph = (t * 1.6 + Fx.hash(i * 2.1 + e.seed)) % 1;
                Vec3d p = e.pos.add((Fx.hash(i * 4.3 + e.seed) - 0.5) * 0.6, Math.max(level, 0) + ph * 0.8, (Fx.hash(i * 6.7) - 0.5) * 0.6);
                Mesh.orb(p, 0.05, glow, (float) (1 - ph) * 0.9f);
            }
            if (t > 0.3f && Fx.hash(Math.floor(t * 10) + e.seed) > 0.5)
                Mesh.cloud(e.pos.add(0, e.height + 0.1 + (t * 0.6 % 0.5), 0), 0.25, 0xFF3A3532, 0.35f);
            return false;
        }
        if (e.stage < 2) {
            e.stage = 2;
            burst(e, 0.6, 0.8, 0.2, 3);
            bits(e, 50, e.pos, 0.6, 2.4, 0.05, 0xFFFF8A2A, 0xFFFFC266, 1.6f);
            for (Bit b : e.bits) b.v = new Vec3d(b.v.x * 0.5, Math.abs(b.v.y) + 0.8, b.v.z * 0.5);
            sound("block.fire.extinguish", 0.7f, 0.8f);
            KillFx.kick(0.15f, e.pos.add(0, e.height / 2, 0));
        }
        float since = t - crumble;
        simulate(e, dt, 12, 0.1);
        for (Bit b : e.bits) b.v = b.v.add(0, 1.4 * dt, 0); // угольки поднимаются с жаром
        boolean alive = false;
        for (Piece p : e.pieces) {
            float k = fade(e, p, since, 0.7f);
            if (k <= 0) continue;
            alive = true;
            piece(mc, ms, vcp, e, p, k, charred, OverlayTexture.DEFAULT_UV);
            Vec3d c = e.pos.add(p.center).add(p.offset);
            Mesh.orb(c, p.radius * 1.1 * k, glow, 0.35f * k);
            if (Fx.hash(e.pieces.indexOf(p) * 1.3 + Math.floor(since * 6)) > 0.7)
                Mesh.cloud(c.add(0, 0.15, 0), 0.12 * k + 0.05, 0xFF2E2A28, 0.4f * k);
        }
        drawBits(e, true);
        return !alive && since > 1.6f;
    }

    // ================= Разлёт =================

    private static boolean scatter(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        Vec3d mid = e.pos.add(0, e.height / 2, 0);
        if (e.stage == 0) {
            e.stage = 2;
            burst(e, 2.4, 3.0, 2.4, 11);
            bits(e, 24, e.pos, 2.5, 3.0, 0.06, 0xFFB8B0A6, 0xFF7C746C, 1.0f);
            sound("entity.generic.explode", 1.4f, 0.45f);
            sound("block.bone_block.break", 0.8f, 1f);
            KillFx.kick(0.45f, mid);
        }
        float since = e.time;
        simulate(e, dt, 16, 0.3);
        boolean alive = false;
        for (Piece p : e.pieces) {
            float k = fade(e, p, since, 2.6f);
            if (k <= 0) continue;
            alive = true;
            piece(mc, ms, vcp, e, p, k, 0xFFFFFFFF, OverlayTexture.DEFAULT_UV);
            Shapes.cube(e.pos.add(p.center).add(p.offset), rot(p), p.radius * 0.85 * k, 0xFF4A3C38);
        }
        drawBits(e, false);
        if (since < 0.35f) {
            float k = since / 0.35f;
            Mesh.puff(mid, 0.4 + k * 1.1, 0xFFE8E0D8, (1 - k) * 0.6f);
        }
        return !alive && since > 0.4f;
    }

    // ================= Тунг-тунг: из земли вылезает деревянный Тунг и бьёт жертву битой =================

    private static boolean tung(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        float t = e.time;
        // Тунг встаёт за жертвой чуть сбоку (если смотреть от игрока), чтобы удар было хорошо видно
        if (e.stage == 0) {
            Vec3d c = Mesh.camera();
            Vec3d d = new Vec3d(e.pos.x - c.x, 0, e.pos.z - c.z);
            e.forward = d.lengthSquared() < 1e-4 ? e.forward : d.normalize();
        }
        Vec3d f = e.forward;
        Vec3d side = new Vec3d(-f.z, 0, f.x);
        Vec3d at = new Vec3d(e.pos.x - side.x * 1.3 + f.x * 0.9, e.ground, e.pos.z - side.z * 1.3 + f.z * 0.9);
        float yaw = (float) Math.atan2(side.x, side.z);
        Vec3d mid = e.pos.add(0, e.height / 2, 0);
        if (e.stage == 0) {
            e.stage = 1;
            sound("block.rooted_dirt.break", 0.7f, 1f);
            sound("block.wood.place", 0.6f, 1f);
            bits(e, 18, at, 1.6, 2.4, 0.06, 0xFF6B4A2E, 0xFF3E2A18, 0.9f);
        }
        // поза Тунга: вылез -> замах -> удар -> держит -> уходит под землю
        float rise = ease(t / 0.35f), sink = ease((t - 2.6f) / 0.5f);
        float arm, lean;
        if (t < 0.35f) { arm = 0; lean = 0; }
        else if (t < 0.8f) { float k = ease((t - 0.35f) / 0.45f); arm = 2.5f * k; lean = -0.12f * k; }
        else if (t < 0.92f) { float k = (t - 0.8f) / 0.12f; k = k * k; arm = 2.5f + (-1.15f - 2.5f) * k; lean = -0.12f + 0.32f * k; }
        else { float k = ease((t - 0.92f) / 0.5f); arm = -1.15f + 0.65f * k; lean = 0.2f - 0.2f * k; }
        // удар
        if (e.stage == 1 && t >= 0.9f) {
            e.stage = 2;
            sound("entity.zombie.attack_wooden_door", 0.8f, 1f);
            sound("block.wood.break", 0.7f, 1f);
            sound("entity.player.attack.crit", 1f, 0.8f);
            bits(e, 22, mid, 3.2, 2.6, 0.05, 0xFF8A6238, 0xFFD9B98A, 1.1f);
            KillFx.kick(0.7f, mid);
            e.cutAt = Vec3d.ZERO;                                       // смещение тела
            e.cutNormal = side.multiply(7.5).add(0, 5.5, 0);            // скорость тела
        }
        int light = light(mc, at);
        double up = -2.9 * (1 - rise) - 2.9 * sink;
        if (sink < 0.999f) TungModel.render(ms, vcp, at.add(0, up, 0), yaw, arm, lean, 1f, light, OverlayTexture.DEFAULT_UV);
        if (t < 0.3f) Mesh.puff(at.add(0, 0.2, 0), 0.5 + t * 3, 0xFF8A6A48, (0.3f - t) * 1.6f);
        // жертва: стоит до удара, потом улетает кувырком и падает
        Vec3d off = Vec3d.ZERO;
        float roll = 0;
        if (e.stage == 2) {
            Vec3d o = e.cutAt, v = e.cutNormal;
            if (o.y > 0 || v.y > 0 || o.lengthSquared() < 0.01) {
                v = v.add(0, -18 * dt, 0);
                o = o.add(v.multiply(dt));
                if (o.y < 0) { o = new Vec3d(o.x, 0, o.z); v = new Vec3d(v.x * 0.3, 0, v.z * 0.3); }
            } else v = v.multiply(Math.max(0, 1 - dt * 6));
            e.cutAt = o;
            e.cutNormal = v;
            off = o;
            roll = (float) Math.min(Math.PI / 2, (t - 0.9f) * 7);
        }
        int overlay = e.stage == 2 && t < 1.25f ? OverlayTexture.packUv(0, 3) : OverlayTexture.DEFAULT_UV;
        Vec3d cam = Mesh.camera();
        Vec3d piv = e.pos.add(off).add(0, 0.05, 0);
        ms.push();
        ms.translate(piv.x - cam.x, piv.y - cam.y, piv.z - cam.z);
        ms.multiply(new Quaternionf().rotationAxis(-roll, (float) f.x, 0, (float) f.z));
        ms.translate(-(piv.x - cam.x), -(piv.y - cam.y), -(piv.z - cam.z));
        if (t < 3.0f) body(mc, ms, vcp, e, y -> 0xFFFFFFFF, overlay, off);
        ms.pop();
        simulate(e, dt, 16, 0.3);
        drawBits(e, false);
        return t > 3.3f;
    }

    // ================= Кровь (общие части) =================

    private static void blood(Effect e, int count, Vec3d at, double speed, double up, double spread) {
        Random r = new Random(e.seed * 29L + count + e.bits.size());
        int n = KillFx.count(count);
        for (int i = 0; i < n; i++) {
            Bit b = new Bit();
            b.blood = true;
            b.p = at.add(r.nextGaussian() * spread, r.nextGaussian() * spread, r.nextGaussian() * spread);
            Vec3d d = new Vec3d(r.nextGaussian(), r.nextGaussian() * 0.4, r.nextGaussian());
            d = d.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : d.normalize();
            b.v = d.multiply(speed * (0.3 + r.nextDouble())).add(0, up * (0.2 + r.nextDouble()), 0);
            b.size = 0.035 + r.nextDouble() * 0.05;
            b.color = r.nextInt(3) == 0 ? 0xFF5E0606 : 0xFF9A0E0E;
            b.max = 4f;
            e.bits.add(b);
        }
    }

    /** Капли крови в полёте: вытянутые по скорости. */
    private static void drawBlood(Effect e) {
        for (Bit b : e.bits) {
            if (!b.blood || b.landed) continue;
            Vec3d tail = b.p.subtract(b.v.multiply(0.035));
            Mesh.line(tail, b.p, b.size, b.color, false);
            Mesh.puff(b.p, b.size * 0.8, b.color, 0.95f);
        }
    }

    /** Пятна крови на земле: растекаются, темнеют и медленно исчезают. */
    private static void drawSplats(Effect e, float until) {
        for (Splat sp : e.splats) {
            float age = e.time - sp.born();
            float grow = ease(age / 0.25f);
            float a = 1 - clamp((e.time - until) / 1.5f);
            if (a <= 0 || grow <= 0) continue;
            int col = Shapes.blend(0xFF8E0B0B, 0xFF4A0505, clamp(age / 3f));
            Vec3d c = sp.at().add(0, 0.006 + (sp.seed() % 7) * 0.0004, 0);
            blob(c, sp.radius() * grow, Mesh.alpha(col, 0.92f * a), sp.seed());
            // брызги вокруг
            for (int i = 0; i < 4; i++) {
                double t = Fx.hash(sp.seed() + i * 1.7) * Math.PI * 2, d = sp.radius() * (1.2 + Fx.hash(sp.seed() * 0.3 + i) * 1.3) * grow;
                blob(c.add(Math.cos(t) * d, 0, Math.sin(t) * d), sp.radius() * 0.22 * grow, Mesh.alpha(col, 0.9f * a), sp.seed() + i * 13);
            }
        }
    }

    private static void blob(Vec3d c, double r, int color, int seed) {
        if (r < 0.004) return;
        int n = 12;
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            double r1 = r * (0.7 + 0.5 * Fx.hash(seed + i * 2.3)), r2 = r * (0.7 + 0.5 * Fx.hash(seed + ((i + 1) % n) * 2.3));
            Mesh.solid(c, c.add(Math.cos(t) * r1, 0, Math.sin(t) * r1), c.add(Math.cos(u) * r2, 0, Math.sin(u) * r2), c, color);
        }
    }

    // ================= Разрыв =================

    private static boolean burstFx(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        final float swell = 0.32f;
        float t = e.time;
        Vec3d mid = e.pos.add(0, e.height / 2, 0);
        if (t < swell) {
            // тело раздувается и дёргается перед разрывом
            float k = t / swell;
            Vec3d shake = jitter(e, 0.02f * k);
            body(mc, ms, vcp, e, y -> Shapes.blend(0xFFFFFFFF, 0xFFFF8080, k * 0.6), OverlayTexture.DEFAULT_UV, shake);
            return false;
        }
        if (e.stage == 0) {
            e.stage = 2;
            burst(e, 3.6, 3.4, 1.6, 14);
            blood(e, 90, mid, 4.2, 3.0, e.height * 0.25);
            sound("entity.generic.explode", 1.6f, 0.5f);
            sound("entity.slime.squish", 0.6f, 1f);
            sound("block.honey_block.break", 0.7f, 1f);
            KillFx.kick(0.5f, mid);
        }
        float since = t - swell;
        simulate(e, dt, 16, 0.25);
        boolean alive = false;
        for (Piece p : e.pieces) {
            float k = fade(e, p, since, 3.2f);
            if (k <= 0) continue;
            alive = true;
            piece(mc, ms, vcp, e, p, k, 0xFFFFFFFF, OverlayTexture.DEFAULT_UV);
            Vec3d c = e.pos.add(p.center).add(p.offset);
            Shapes.cube(c, rot(p), p.radius * 0.85 * k, 0xFF7A0C0C);
            // из летящих кусков капает кровь
            if (!p.resting && since < 1.2f && Fx.hash(e.pieces.indexOf(p) * 2.1 + Math.floor(since * 12)) > 0.86 && e.bits.size() < 400)
                blood(e, 1, c, 0.3, 0.2, 0.02);
        }
        drawBlood(e);
        drawSplats(e, 6f);
        if (since < 0.35f) {
            float k = since / 0.35f;
            Mesh.puff(mid, 0.5 + k * 1.3, 0xFF8A0A0A, (1 - k) * 0.7f);
            Mesh.puff(mid, 0.3 + k * 0.8, 0xFFC01818, (1 - k) * 0.5f);
        }
        return !alive && e.time > 7.5f;
    }

    // ================= Разрез =================

    /** Тело режется наискось на две половины по плоскости. */
    private static void slice(Effect e) {
        Random r = new Random(e.seed);
        double tiltDeg = 25 + r.nextDouble() * 30;
        double side = r.nextBoolean() ? 1 : -1;
        Vec3d across = new Vec3d(-e.forward.z, 0, e.forward.x).multiply(side);
        double tr = Math.toRadians(tiltDeg);
        e.cutNormal = new Vec3d(0, Math.cos(tr), 0).add(across.multiply(Math.sin(tr))).normalize();
        e.cutAt = new Vec3d(0, e.height * (0.45 + r.nextDouble() * 0.15), 0);
        Piece top = new Piece(), bottom = new Piece();
        e.pieces.add(bottom);
        e.pieces.add(top);
        for (int i = 0; i < e.faces.size(); i++) {
            Vec3d m = mid(e.faces.get(i));
            boolean up = m.subtract(e.cutAt).dotProduct(e.cutNormal) > 0;
            Piece p = up ? top : bottom;
            p.quads.computeIfAbsent(e.layers.get(i), k -> new ArrayList<>()).add(e.faces.get(i));
            p.center = p.center.add(m);
            p.count++;
            e.owner.add(up ? 1 : 0);
        }
        for (Piece p : e.pieces) {
            if (p.count > 0) p.center = p.center.multiply(1.0 / p.count);
            for (int i = 0; i < e.faces.size(); i++)
                if (e.pieces.get(e.owner.get(i)) == p) p.radius = Math.max(p.radius, mid(e.faces.get(i)).distanceTo(p.center));
            // падают боком, поперёк направления удара
            p.axis = new Vector3f((float) e.forward.x, 0, (float) e.forward.z);
            if (p.axis.lengthSquared() < 1e-4f) p.axis.set(1, 0, 0);
            p.axis.normalize();
        }
    }

    private static boolean sliceFx(MinecraftClient mc, MatrixStack ms, VertexConsumerProvider vcp, Effect e, float dt) {
        final float cut = 0.22f;
        float t = e.time;
        Vec3d across = e.cutNormal.subtract(0, e.cutNormal.y, 0);
        across = across.lengthSquared() < 1e-6 ? new Vec3d(1, 0, 0) : across.normalize();
        Vec3d along = new Vec3d(-across.z, 0, across.x); // вдоль плоскости разреза, горизонтально
        Vec3d slopeDir = along.crossProduct(e.cutNormal).normalize(); // вниз по склону разреза
        if (slopeDir.y > 0) slopeDir = slopeDir.multiply(-1);
        Vec3d cutWorld = e.pos.add(e.cutAt);
        // вспышка-лезвие
        if (t < cut + 0.25f) {
            float k = clamp(t / cut);
            Vec3d a = cutWorld.add(along.multiply(-0.9)).add(slopeDir.multiply(-0.0)), b = cutWorld.add(along.multiply(0.9));
            Vec3d head = a.add(b.subtract(a).multiply(k));
            float fadeLine = 1 - clamp((t - cut) / 0.25f);
            Mesh.line(a, head, 0.05, Mesh.alpha(0xFFFFFFFF, 0.9f * fadeLine), true);
            Mesh.line(a, head, 0.02, Mesh.alpha(0xFFFFFFFF, fadeLine), false);
        }
        if (t < cut) {
            body(mc, ms, vcp, e, y -> 0xFFFFFFFF, OverlayTexture.DEFAULT_UV, Vec3d.ZERO);
            return false;
        }
        Piece bottom = e.pieces.get(0), top = e.pieces.get(1);
        if (e.stage == 0) {
            e.stage = 2;
            // верхняя половина съезжает по срезу, нижняя медленно заваливается
            top.vel = slopeDir.multiply(1.1).add(e.forward.multiply(0.6)).add(0, 0.6, 0);
            top.spin = (float) (2.2 * (slopeDir.dotProduct(new Vec3d(top.axis.z, 0, -top.axis.x)) >= 0 ? 1 : -1));
            bottom.vel = slopeDir.multiply(-0.15);
            bottom.spin = -top.spin * 0.45f;
            blood(e, 50, cutWorld, 2.2, 2.0, 0.12);
            sound("entity.player.attack.sweep", 0.8f, 1f);
            sound("entity.slime.squish", 0.7f, 0.9f);
            KillFx.kick(0.35f, cutWorld);
        }
        float since = t - cut;
        simulate(e, dt, 13, 0.15);
        // поворот нижней половины ограничиваем, чтобы она легла, а не крутилась
        if (Math.abs(bottom.angle) > 1.5f) {
            bottom.angle = Math.signum(bottom.angle) * 1.5f;
            bottom.spin = 0;
        }
        if (Math.abs(top.angle) > 1.6f && top.resting) top.spin = 0;
        float k = 1 - ease((since - 4.5f) / 0.8f);
        boolean alive = k > 0;
        if (alive) {
            for (Piece p : e.pieces) {
                piece(mc, ms, vcp, e, p, k, 0xFFFFFFFF, OverlayTexture.DEFAULT_UV);
                // срез: красная "плоскость" по месту разреза
                Quaternionf q = rot(p);
                Vec3d n = e.cutNormal.multiply(p == top ? -1 : 1);
                Vec3d c = place(e, p, q, e.cutAt.add(n.multiply(-0.01)), k);
                Vector3f nn = new Vector3f((float) n.x, (float) n.y, (float) n.z);
                q.transform(nn);
                Vec3d nw = new Vec3d(nn.x, nn.y, nn.z);
                Vec3d u = nw.crossProduct(new Vec3d(0, 1, 0));
                if (u.lengthSquared() < 1e-4) u = nw.crossProduct(new Vec3d(1, 0, 0));
                u = u.normalize().multiply(0.22 * k);
                Vec3d v = nw.crossProduct(u).normalize().multiply(0.13 * k);
                Mesh.solid(c.add(u).add(v), c.subtract(u).add(v), c.subtract(u).subtract(v), c.add(u).subtract(v), 0xFF8A0D0D);
                Mesh.solid(c.add(u.multiply(0.6)).add(v.multiply(0.5)), c.subtract(u.multiply(0.6)).add(v.multiply(0.5)),
                        c.subtract(u.multiply(0.6)).subtract(v.multiply(0.5)), c.add(u.multiply(0.6)).subtract(v.multiply(0.5)), 0xFFB31B1B);
                // кровь из среза, пока куски двигаются
                if (since < 1.6f && Fx.hash(e.pieces.indexOf(p) * 3.3 + Math.floor(since * 14)) > 0.55 && e.bits.size() < 300)
                    blood(e, 2, c, 0.6, 0.5, 0.03);
            }
        }
        drawBlood(e);
        drawSplats(e, 6f);
        return !alive && e.time > 7.5f;
    }
}
