package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Фигурки частиц (звёзды, сердечки, молнии, каркасные фигуры...) и Trail Particles - частицы за игроком. */
public final class Motes {
    public static final String[] NAMES = {"Шарики", "Звёзды", "Сердечки", "Молнии", "Снежинки", "Месяцы", "Бабочки", "Огоньки", "Фигуры 3D"};
    public static final int BALL = 0, WIRE = 8;

    static Identifier tex(String name) { return Identifier.of("overvisuals", "textures/fx/" + name + ".png"); }

    private static final Identifier SHEET = tex("shapes");

    /** Мягкое круглое пятно света с осями ax/ay: можно положить на землю или вытянуть в луч. */
    public static void light(Vec3d c, Vec3d ax, Vec3d ay, int color, float a) {
        if (a > 0.004f) Mesh.sprite(SHEET, c, ax, ay, Mesh.alpha(color, Math.min(1, a)), 7 / 8f, 0.5f, 1f, 0.75f);
    }

    /**
     * Фигурка лицом к камере: цветное сияние, сама форма и светлая серединка.
     * r - половина размера, t - возраст в секундах (взмахи крыльев, дрожание огня), glow - сила сияния.
     */
    public static void shape(int kind, Vec3d p, double r, double spin, double t, int color, float a, float glow) {
        if (a <= 0.004f || r <= 0.0005) return;
        if (kind == WIRE) {
            wire(p, r, spin, t, color, a, glow);
            return;
        }
        // звёзды и снежинки крутятся, остальное только покачивается, чтобы форма читалась
        double ang = kind == 1 || kind == 4 ? spin + t * (spin > 3.14 ? 1.3 : -1.3) : kind == 0 ? 0 : Math.sin(spin + t * 2.2) * 0.32;
        double sx = r, sy = r;
        if (kind == 6) sx *= 0.3 + 0.7 * Math.abs(Math.cos(t * 8 + spin)); // взмахи крыльев
        if (kind == 7) { // язычок пламени дрожит
            sy *= 1 + 0.1 * Math.sin(t * 17 + spin * 3);
            sx *= 1 - 0.08 * Math.sin(t * 17 + spin * 3);
        }
        Vec3d rt = Mesh.right(), up = Mesh.up(), to = Mesh.camera().subtract(p);
        double c = Math.cos(ang), s = Math.sin(ang), dist = Math.max(0.05, to.length());
        Vec3d ux = rt.multiply(c).add(up.multiply(s)), uy = up.multiply(c).subtract(rt.multiply(s));
        Vec3d ax = ux.multiply(sx), ay = uy.multiply(sy);
        Vec3d near = p.add(to.multiply(Math.min(0.3, 0.004 / dist)));
        int cell = kind == 0 ? 7 : kind - 1;
        if (glow > 0) Mesh.sprite(SHEET, p, ax.multiply(2), ay.multiply(2), Mesh.alpha(color, Math.min(1, a * glow)),
                cell / 8f, 0.5f, (cell + 1) / 8f, 0.75f);
        // чем меньше фигурка на экране, тем меньше картинка: края не рябят
        double px = r * 2 * MinecraftClient.getInstance().getWindow().getFramebufferHeight() / (dist * 1.4);
        float w, v0, v1, k0, u0, kv0, kv1;
        if (px > 90) {
            w = 1 / 8f; v0 = 0; v1 = 0.25f; k0 = 0; kv0 = 0.25f; kv1 = 0.5f;
        } else if (px > 44) {
            w = 1 / 16f; v0 = kv0 = 0.75f; v1 = kv1 = 0.875f; k0 = 0.5f;
        } else {
            w = 1 / 32f; v0 = kv0 = 0.875f; v1 = kv1 = 0.9375f; k0 = 0.25f;
        }
        u0 = cell * w;
        Mesh.sprite(SHEET, near, ax, ay, Mesh.alpha(color, a), u0, v0, u0 + w, v1);
        Mesh.sprite(SHEET, near, ax, ay, Mesh.alpha(Fx.white(color, 0.8f), a * 0.8f), k0 + u0, kv0, k0 + u0 + w, kv1);
    }

    // ================= Каркасные фигуры =================
    private static final double[][][] POINTS = {
            {{1, 1, 1}, {1, -1, -1}, {-1, 1, -1}, {-1, -1, 1}}, // пирамидка
            {{1.4, 0, 0}, {-1.4, 0, 0}, {0, 1.4, 0}, {0, -1.4, 0}, {0, 0, 1.4}, {0, 0, -1.4}}, // восьмигранник
            {{1, 1, 1}, {1, 1, -1}, {1, -1, 1}, {1, -1, -1}, {-1, 1, 1}, {-1, 1, -1}, {-1, -1, 1}, {-1, -1, -1}}, // куб
            hexagon()};
    private static final int[][] EDGES = {edges(POINTS[0], 9), edges(POINTS[1], 2.2), edges(POINTS[2], 2.1), hexEdges()};

    /** Шестигранный кристалл: две вершины и пояс из шести точек. */
    private static double[][] hexagon() {
        double[][] p = new double[8][];
        for (int i = 0; i < 6; i++) p[i] = new double[]{1.5 * Math.cos(i * Math.PI / 3), 0, 1.5 * Math.sin(i * Math.PI / 3)};
        p[6] = new double[]{0, 0.9, 0};
        p[7] = new double[]{0, -0.9, 0};
        return p;
    }

    private static int[] hexEdges() {
        int[] e = new int[36];
        for (int i = 0; i < 6; i++) {
            int[] six = {i, (i + 1) % 6, i, 6, i, 7};
            System.arraycopy(six, 0, e, i * 6, 6);
        }
        return e;
    }

    /** Рёбра - пары вершин не дальше max друг от друга. */
    private static int[] edges(double[][] p, double max) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < p.length; i++) for (int j = i + 1; j < p.length; j++) {
            double x = p[i][0] - p[j][0], y = p[i][1] - p[j][1], z = p[i][2] - p[j][2];
            if (Math.sqrt(x * x + y * y + z * z) <= max) {
                l.add(i);
                l.add(j);
            }
        }
        return l.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Фигура из тонких светящихся линий, медленно кувыркается, вокруг мягкое сияние. */
    private static void wire(Vec3d p, double r, double spin, double t, int color, float a, float glow) {
        int kind = (int) (spin * 7.3) & 3;
        double way = spin > 3.14 ? 1 : -1, y = spin + t * 0.8 * way, x = spin * 2 + t * 0.55;
        double cy = Math.cos(y), sy = Math.sin(y), cx = Math.cos(x), sx = Math.sin(x), k = r * 0.62;
        double[][] src = POINTS[kind];
        Vec3d[] v = new Vec3d[src.length];
        for (int i = 0; i < v.length; i++) {
            double[] q = src[i];
            double yy = q[1] * cx - q[2] * sx, zz = q[1] * sx + q[2] * cx;
            v[i] = p.add((q[0] * cy + zz * sy) * k, yy * k, (zz * cy - q[0] * sy) * k);
        }
        Vec3d cam = Mesh.camera();
        double dist = p.distanceTo(cam), half = Math.max(r * 0.028, dist * 0.0009); // вдали линия не тоньше пикселя
        int c = Mesh.alpha(Fx.white(color, 0.45f), a);
        boolean was = Mesh.soft;
        Mesh.soft = true;
        int[] e = EDGES[kind];
        for (int i = 0; i < e.length; i += 2) {
            Vec3d m = v[e[i]], n = v[e[i + 1]], side = n.subtract(m).crossProduct(cam.subtract(m));
            if (side.lengthSquared() < 1e-14) continue;
            side = side.normalize().multiply(half);
            Mesh.glow(m.add(side), n.add(side), n.subtract(side), m.subtract(side), c, c, c, c);
        }
        Mesh.soft = was;
        light(p, Mesh.right().multiply(r * 5), Mesh.up().multiply(r * 5), color, a * glow * 0.6f);
    }

    // ================= Trail Particles =================
    private static final class Mote {
        Vec3d pos, vel;
        float age, life;
        double spin, size;
        int color, shape;
    }

    private static final int MAX = 700;
    private static final List<Mote> TRAIL = new ArrayList<>();
    private static final Random RND = new Random();
    private static Vec3d before;
    private static float debt;

    public static void reset() {
        TRAIL.clear();
        before = null;
        debt = 0;
    }

    /** Пока игрок движется, за ним остаются частицы - по всему пути, а не кучками в точках тиков. */
    public static void tick(MinecraftClient mc) {
        Module m = Modules.TRAIL_PARTICLES;
        if (!m.enabled) {
            if (!TRAIL.isEmpty() || before != null) reset();
            return;
        }
        var pl = mc.player;
        Vec3d pos = new Vec3d(pl.getX(), pl.getY(), pl.getZ()), from = before;
        before = pos;
        if (from == null || pl.isSpectator()) return;
        double moved = from.distanceTo(pos);
        if (moved < 0.03 || moved > 10) return; // стоим на месте или телепорт
        debt += m.i("count") / 20f;
        int n = (int) debt;
        debt -= n;
        double wide = 0.35 * m.f("spread") / 100;
        Vec3d go = pos.subtract(from).multiply(1 / moved);
        for (int i = 0; i < n && TRAIL.size() < MAX; i++) {
            Mote o = new Mote();
            Vec3d at = from.lerp(pos, (i + RND.nextDouble()) / n).subtract(go.multiply(0.25));
            o.pos = at.add(RND.nextGaussian() * wide, pl.getHeight() * (0.08 + RND.nextDouble() * 0.8), RND.nextGaussian() * wide);
            double y = switch (m.i("motion")) {
                case 1 -> -0.25 - RND.nextDouble() * 0.35; // падают
                case 2 -> 0.35 + RND.nextDouble() * 0.45;  // взлетают
                default -> RND.nextGaussian() * 0.08;      // парят
            };
            o.vel = new Vec3d(RND.nextGaussian() * 0.16, y, RND.nextGaussian() * 0.16).add(go.multiply(0.25));
            o.life = m.f("life") * (0.65f + RND.nextFloat() * 0.5f);
            o.spin = RND.nextDouble() * 6.28;
            o.size = 0.75 + RND.nextDouble() * 0.5;
            o.shape = m.i("shape");
            o.color = WorldVisuals.palette(m, (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() % 100000 / 700.0)));
            TRAIL.add(o);
        }
    }

    public static void render(MinecraftClient mc, float dt) {
        Module m = Modules.TRAIL_PARTICLES;
        if (!m.enabled || TRAIL.isEmpty()) return;
        boolean show = m.on("first") || !mc.options.getPerspective().isFirstPerson();
        float glow = m.f("glow") / 100f;
        double size = 0.11 * m.f("size");
        Iterator<Mote> it = TRAIL.iterator();
        while (it.hasNext()) {
            Mote o = it.next();
            o.age += dt;
            if (o.age > o.life) {
                it.remove();
                continue;
            }
            o.vel = o.vel.multiply(Math.exp(-0.9 * dt));
            o.pos = o.pos.add(o.vel.multiply(dt)).add(Math.sin(o.age * 2.1 + o.spin) * 0.12 * dt, 0, Math.cos(o.age * 1.7 + o.spin) * 0.12 * dt);
            if (!show) continue;
            float k = o.age / o.life, in = Math.min(1, o.age / 0.18f), out = Math.min(1, (1 - k) / 0.45f);
            double grow = 1 - Math.pow(1 - in, 3);
            // прямо перед камерой частицы не закрывают обзор
            float near = (float) Math.max(0, Math.min(1, (o.pos.distanceTo(Mesh.camera()) - 0.5) / 0.7));
            shape(o.shape, o.pos, size * o.size * grow * (0.55 + 0.45 * out), o.spin, o.age, o.color, out * near, glow);
        }
    }
}
