package dev.overvisuals.visual;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Копит четырёхугольники за кадр и выводит их по слоям: сначала плотные, затем свечение. */
public final class Mesh {
    private record Quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) {}

    private static final List<Quad> SOLID = new ArrayList<>();
    private static final List<Quad> GLOW = new ArrayList<>();
    /** Свечение без записи глубины: слои одной ленты не перекрывают друг друга и не рябят. */
    private static final List<Quad> SOFT = new ArrayList<>();
    static boolean soft;

    /** Грань только в глубину (прозрачная, но свет SOFT за ней не виден). */
    static void depth(Vec3d a, Vec3d b, Vec3d c, Vec3d d) {
        GLOW.add(new Quad(a, b, c, d, 0, 0, 0, 0));
    }
    private static net.minecraft.client.util.BufferAllocator softAlloc;
    private static net.minecraft.client.render.BufferBuilder softBuf;
    private static RenderLayer softLayer;

    private static void drawSoft() {
        net.minecraft.client.render.BufferBuilder b = softBuf;
        softBuf = null;
        if (b == null) return;
        net.minecraft.client.render.BuiltBuffer built = b.endNullable();
        if (built != null) softLayer.draw(built);
    }
    private record Sprite(net.minecraft.util.Identifier tex, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color,
                          float u0, float v0, float u1, float v1, boolean top) {}
    private static final List<Sprite> SPRITES = new ArrayList<>();

    /**
     * Светящаяся картинка (складывается со светом, как глаза эндермена) - квадрат с центром c, осями ax/ay (половины сторон).
     * Прозрачные места текстуры должны быть чёрными (альфа заранее умножена).
     */
    public static void sprite(net.minecraft.util.Identifier tex, Vec3d c, Vec3d ax, Vec3d ay, int color) {
        sprite(tex, c, ax, ay, color, 0, 0, 1, 1);
    }

    /** Кусок картинки u0..u1, v0..v1 (лист с фигурками). */
    public static void sprite(net.minecraft.util.Identifier tex, Vec3d c, Vec3d ax, Vec3d ay, int color, float u0, float v0, float u1, float v1) {
        if (dropGlow || capture != null) return;
        SPRITES.add(new Sprite(tex, c.subtract(ax).add(ay), c.add(ax).add(ay), c.add(ax).subtract(ay), c.subtract(ax).subtract(ay), color, u0, v0, u1, v1, onTop));
    }

    /** Пока true, картинки рисуются поверх моделей (без проверки глубины). */
    static boolean onTop;

    /** Как слой глаз, но без проверки глубины: картинка видна поверх модели, брони и рук. */
    private static final com.mojang.blaze3d.pipeline.RenderPipeline TOP = com.mojang.blaze3d.pipeline.RenderPipeline
            .builder(net.minecraft.client.gl.RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(net.minecraft.util.Identifier.of("overvisuals", "pipeline/top_sprite"))
            .withVertexShader("core/entity").withFragmentShader("core/entity")
            .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
            .withSampler("Sampler0")
            .withBlend(com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT)
            .withDepthWrite(false)
            .withDepthTestFunction(com.mojang.blaze3d.platform.DepthTestFunction.NO_DEPTH_TEST)
            .withVertexFormat(net.minecraft.client.render.VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                    com.mojang.blaze3d.vertex.VertexFormat.DrawMode.QUADS)
            .build();
    private static final java.util.Map<net.minecraft.util.Identifier, RenderLayer> TOP_LAYERS = new java.util.HashMap<>();

    private static RenderLayer topLayer(net.minecraft.util.Identifier tex) {
        return TOP_LAYERS.computeIfAbsent(tex, t -> RenderLayer.of("overvisuals_top",
                net.minecraft.client.render.RenderSetup.builder(TOP).texture("Sampler0", t).translucent().build()));
    }
    private static Vec3d camera = new Vec3d(0, 0, 0);
    private static Vec3d right = new Vec3d(1, 0, 0), up = new Vec3d(0, 1, 0);

    public static void camera(Vec3d pos, float yaw, float pitch) {
        camera = pos;
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        right = new Vec3d(-Math.cos(y), 0, -Math.sin(y));
        up = new Vec3d(-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p));
    }

    /** Вернуть камеру: {место, вправо, вверх}. */
    static void restore(Vec3d[] c) {
        camera = c[0];
        right = c[1];
        up = c[2];
    }

    public static Vec3d right() { return right; }
    public static Vec3d up() { return up; }
    public static Vec3d camera() { return camera; }

    /** Кэш готовых граней неподвижной геометрии (стол, доска...), чтобы не строить её заново каждый кадр. */
    public static final class Cache {
        private List<Quad> solid;
        private Object key;
        private Vec3d cam;
        public void clear() { solid = null; key = null; }
    }

    /**
     * Рисует из кэша, если ключ не изменился и камера сдвинулась меньше чем на 1.5 блока (блики почти не меняются),
     * иначе строит заново через draw и запоминает. Кэшируются только плотные грани.
     */
    public static void cached(Cache c, Object key, Runnable draw) {
        if (capture == null && c.solid != null && java.util.Objects.equals(key, c.key) && camera.squaredDistanceTo(c.cam) < 2.25) {
            SOLID.addAll(c.solid);
            return;
        }
        int start = SOLID.size();
        draw.run();
        if (capture != null) return;
        c.solid = new ArrayList<>(SOLID.subList(start, SOLID.size()));
        c.key = key;
        c.cam = camera;
    }

    /** Сырая (не освещённая) грань для превращения модели в кубики, см. {@link Voxel}. */
    public record Raw(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd, boolean emissive,
                      Vec3d na, Vec3d nb, Vec3d nc, Vec3d nd, float gloss, boolean thin) {}

    /** Когда не null - непрозрачные грани не рисуются, а собираются сюда. */
    static List<Raw> capture;

    /** Собирает непрозрачные грани, которые нарисовала функция (свечение отбрасывается). */
    public static List<Raw> captureAll(Runnable draw) {
        List<Raw> prev = capture;
        boolean prevGlow = dropGlow;
        capture = new ArrayList<>();
        dropGlow = true;
        try {
            draw.run();
            return capture;
        } finally {
            capture = prev;
            dropGlow = prevGlow;
        }
    }
    /** Пока строится кубическая модель для кэша, свечение не рисуется (его рисует сам эффект). */
    static boolean dropGlow;

    private static boolean grab(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd, boolean emissive) {
        return grab(a, b, c, d, ca, cb, cc, cd, emissive, null, null, null, null);
    }

    /** То же с нормалями: по ним гладкий режим моделей заново освещает грань при любом повороте. */
    private static boolean grab(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd, boolean emissive,
                                Vec3d na, Vec3d nb, Vec3d nc, Vec3d nd) {
        if (capture == null || (ca >>> 24) < 250 || (cc >>> 24) < 250) return false;
        capture.add(new Raw(a, b, c, d, ca, cb, cc, cd, emissive, na, nb, nc, nd, gloss, thin));
        return true;
    }

    public static void solid(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color) {
        if (grab(a, b, c, d, color, color, color, color, true)) return;
        SOLID.add(new Quad(a, b, c, d, color, color, color, color));
    }

    public static void solid(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) {
        if (grab(a, b, c, d, ca, cb, cc, cd, true)) return;
        SOLID.add(new Quad(a, b, c, d, ca, cb, cc, cd));
    }

    /** Мягкий клуб дыма: обычное смешивание, поэтому может быть чёрным. */
    public static void puff(Vec3d p, double r, int color, float a) {
        int n = 14;
        int in = alpha(color, a), out = alpha(color, 0);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d e1 = p.add(right.multiply(Math.cos(t) * r)).add(up.multiply(Math.sin(t) * r));
            Vec3d e2 = p.add(right.multiply(Math.cos(u) * r)).add(up.multiply(Math.sin(u) * r));
            solid(p, e1, e2, p, in, out, out, in);
        }
    }

    /** Непрозрачный шар с мягким затенением. */
    public static void ball(Vec3d c, double r, int color) {
        int n = 10;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * i / n - Math.PI / 2, b = Math.PI * (i + 1) / n - Math.PI / 2;
            float shade = 0.72f + 0.28f * (i + 0.5f) / n;
            for (int j = 0; j < n * 2; j++) {
                double u = Math.PI * j / n, v = Math.PI * (j + 1) / n;
                face(onBall(c, r, a, u), onBall(c, r, a, v), onBall(c, r, b, v), onBall(c, r, b, u), color, shade);
            }
        }
    }

    private static Vec3d onBall(Vec3d c, double r, double lat, double lon) {
        return c.add(Math.cos(lat) * Math.cos(lon) * r, Math.sin(lat) * r, Math.cos(lat) * Math.sin(lon) * r);
    }

    private static final Vec3d LIGHT = new Vec3d(0.35, 0.85, 0.4).normalize();

    private static float lit(Vec3d normal) {
        if (normal.lengthSquared() < 1e-12) return 1f;
        return (float) (0.72 + 0.28 * Math.max(0, normal.normalize().dotProduct(LIGHT)));
    }

    /** Гладкий эллипсоид с осями x, y, z (длина вектора = радиус). */
    public static void ellipsoid(Vec3d c, Vec3d x, Vec3d y, Vec3d z, int color) {
        int n = 12, m = 18;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * i / n - Math.PI / 2, b = Math.PI * (i + 1) / n - Math.PI / 2;
            for (int j = 0; j < m; j++) {
                double u = Math.PI * 2 * j / m, v = Math.PI * 2 * (j + 1) / m;
                Vec3d p = onEllipsoid(c, x, y, z, a, u), q = onEllipsoid(c, x, y, z, a, v);
                Vec3d s = onEllipsoid(c, x, y, z, b, v), t = onEllipsoid(c, x, y, z, b, u);
                face(p, q, s, t, color, lit(p.add(s).multiply(0.5).subtract(c)));
            }
        }
    }

    private static Vec3d onEllipsoid(Vec3d c, Vec3d x, Vec3d y, Vec3d z, double lat, double lon) {
        return c.add(x.multiply(Math.cos(lat) * Math.cos(lon))).add(y.multiply(Math.sin(lat)))
                .add(z.multiply(Math.cos(lat) * Math.sin(lon)));
    }

    /** Сужающаяся трубка от a (радиус ra) к b (радиус rb). */
    public static void tube(Vec3d a, Vec3d b, double ra, double rb, int color) {
        Vec3d dir = b.subtract(a);
        if (dir.lengthSquared() < 1e-8) return;
        Vec3d s = dir.crossProduct(new Vec3d(0, 1, 0));
        s = s.lengthSquared() < 1e-8 ? new Vec3d(1, 0, 0) : s.normalize();
        Vec3d u = s.crossProduct(dir).normalize();
        int n = 12;
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, v = Math.PI * 2 * (i + 1) / n;
            Vec3d d1 = s.multiply(Math.cos(t)).add(u.multiply(Math.sin(t)));
            Vec3d d2 = s.multiply(Math.cos(v)).add(u.multiply(Math.sin(v)));
            face(a.add(d1.multiply(ra)), a.add(d2.multiply(ra)), b.add(d2.multiply(rb)), b.add(d1.multiply(rb)),
                    color, lit(d1.add(d2)));
        }
    }

    /** Брус между двумя точками (сегменты рук). */
    public static void beam(Vec3d a, Vec3d b, double half, int color) {
        Vec3d dir = b.subtract(a);
        if (dir.lengthSquared() < 1e-8) return;
        Vec3d s = dir.crossProduct(new Vec3d(0, 1, 0));
        s = s.lengthSquared() < 1e-8 ? new Vec3d(1, 0, 0) : s.normalize();
        Vec3d u = s.crossProduct(dir).normalize().multiply(half);
        s = s.multiply(half);
        Vec3d[] o = {s.add(u), u.subtract(s), s.add(u).multiply(-1), s.subtract(u)};
        float[] shade = {1.0f, 0.75f, 0.55f, 0.8f};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            face(a.add(o[i]), a.add(o[j]), b.add(o[j]), b.add(o[i]), color, shade[i]);
        }
        face(b.add(o[0]), b.add(o[1]), b.add(o[2]), b.add(o[3]), color, 0.9f);
    }

    public static void glow(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) {
        if (dropGlow) return;
        (soft ? SOFT : GLOW).add(new Quad(a, b, c, d, ca, cb, cc, cd));
    }

    public static int alpha(int color, float a) {
        int al = (int) (255 * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (color & 0xFFFFFF);
    }

    /** Мягкий светящийся шар, повёрнутый к камере. */
    /** Мягкое свечение: яркость спадает по гауссу от центра, в середине белое ядро. */
    public static void orb(Vec3d p, double r, int color, float a) {
        if (a <= 0.003f) return;
        double[] rings = {0, 0.15, 0.35, 0.6, 1.0};
        int n = 16;
        for (int k = 0; k + 1 < rings.length; k++) {
            float a1 = (float) Math.exp(-4.2 * rings[k] * rings[k]) * a * 0.75f;
            float a2 = (float) (k + 2 == rings.length ? 0 : Math.exp(-4.2 * rings[k + 1] * rings[k + 1]) * a * 0.75f);
            int c1 = alpha(color, a1), c2 = alpha(color, a2);
            for (int i = 0; i < n; i++) {
                double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
                Vec3d d1 = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t))),
                        d2 = right.multiply(Math.cos(u)).add(up.multiply(Math.sin(u)));
                glow(p.add(d1.multiply(r * rings[k])), p.add(d2.multiply(r * rings[k])),
                        p.add(d2.multiply(r * rings[k + 1])), p.add(d1.multiply(r * rings[k + 1])), c1, c1, c2, c2);
            }
        }
        // раскалённое белое ядро
        disc(p, r * 0.22, alpha(0xFFFFFF, a * 0.9f), alpha(color, 0));
    }

    /** Широкий мягкий ореол без белой точки: яркость плавно сходит в ноль, край не виден. */
    static void halo(Vec3d p, double r, int color, float a) {
        if (a <= 0.003f) return;
        int n = 14, rings = 6;
        Vec3d[] dir = new Vec3d[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = Math.PI * 2 * i / n;
            dir[i] = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t)));
        }
        for (int k = 0; k < rings; k++) {
            double x = k / (double) rings, y = (k + 1) / (double) rings;
            int in = alpha(color, a * (float) Math.pow(1 - x, 2.4)), out = alpha(color, a * (float) Math.pow(1 - y, 2.4));
            for (int i = 0; i < n; i++) glow(p.add(dir[i].multiply(r * x)), p.add(dir[i + 1].multiply(r * x)),
                    p.add(dir[i + 1].multiply(r * y)), p.add(dir[i].multiply(r * y)), in, in, out, out);
        }
    }

    /** Искра-звёздочка: мягкое ядро и четыре тонких луча (для мерцаний). */
    public static void spark(Vec3d p, double r, int color, float a, double angle) {
        if (a <= 0.003f) return;
        orb(p, r * 0.45, color, a);
        for (int i = 0; i < 4; i++) {
            double t = angle + Math.PI / 2 * i;
            Vec3d d = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t)));
            Vec3d side = right.multiply(-Math.sin(t)).add(up.multiply(Math.cos(t))).multiply(r * 0.06);
            Vec3d tip = p.add(d.multiply(r * (i % 2 == 0 ? 1 : 0.7)));
            int in = alpha(mixWhite(color, 0.6f), a), out = alpha(color, 0);
            glow(p.add(side), tip, tip, p.subtract(side), in, out, out, in);
        }
    }

    private static int mixWhite(int c, float k) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        return (c & 0xFF000000) | ((int) (r + (255 - r) * k) << 16) | ((int) (g + (255 - g) * k) << 8) | (int) (b + (255 - b) * k);
    }

    /** Светящаяся лента между точками с мягкими краями и ярким ядром посередине (толщины в начале и конце). */
    public static void softLine(Vec3d a, Vec3d b, double wa, double wb, int ca, int cb) {
        Vec3d side = b.subtract(a).crossProduct(camera.subtract(a));
        if (side.lengthSquared() < 1e-12) return;
        side = side.normalize();
        Vec3d sa = side.multiply(wa / 2), sb = side.multiply(wb / 2);
        int ea = alpha(ca, 0), eb = alpha(cb, 0);
        glow(a.add(sa), b.add(sb), b, a, ea, eb, cb, ca);
        glow(a, b, b.subtract(sb), a.subtract(sa), ca, cb, eb, ea);
        // ядро
        int ka = alpha(mixWhite(ca, 0.55f), ((ca >>> 24) & 255) / 255f * 0.8f), kb = alpha(mixWhite(cb, 0.55f), ((cb >>> 24) & 255) / 255f * 0.8f);
        Vec3d qa = sa.multiply(0.22), qb = sb.multiply(0.22);
        glow(a.add(qa), b.add(qb), b.subtract(qb), a.subtract(qa), ka, kb, kb, ka);
    }


    private static void disc(Vec3d p, double r, int inner, int outer) {
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            Vec3d e1 = p.add(right.multiply(Math.cos(a) * r)).add(up.multiply(Math.sin(a) * r));
            Vec3d e2 = p.add(right.multiply(Math.cos(b) * r)).add(up.multiply(Math.sin(b) * r));
            glow(p, e1, e2, p, inner, outer, outer, inner);
        }
    }

    /** Тонкое светящееся колечко, повёрнутое к камере (пузырёк). */
    public static void glowRingFacing(Vec3d c, double radius, double width, int color, float a) {
        int n = 14;
        int full = alpha(color, a), none = alpha(color, 0);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d d1 = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t))), d2 = right.multiply(Math.cos(u)).add(up.multiply(Math.sin(u)));
            Vec3d m1 = c.add(d1.multiply(radius)), m2 = c.add(d2.multiply(radius));
            glow(c.add(d1.multiply(radius - width)), c.add(d2.multiply(radius - width)), m2, m1, none, none, full, full);
            glow(m1, m2, c.add(d2.multiply(radius + width)), c.add(d1.multiply(radius + width)), full, full, none, none);
        }
    }

    /** Плоское светящееся кольцо на земле: ярче в середине полосы, края мягко тают (без контура). */
    public static void glowRing(Vec3d center, double radius, double width, int color, float a) {
        int n = 72;
        int full = alpha(color, a), none = alpha(color, 0);
        double in = Math.max(0, radius - width / 2), out = radius + width / 2;
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            double ct = Math.cos(t), st = Math.sin(t), cu = Math.cos(u), su = Math.sin(u);
            Vec3d i1 = center.add(ct * in, 0, st * in), i2 = center.add(cu * in, 0, su * in);
            Vec3d m1 = center.add(ct * radius, 0, st * radius), m2 = center.add(cu * radius, 0, su * radius);
            Vec3d o1 = center.add(ct * out, 0, st * out), o2 = center.add(cu * out, 0, su * out);
            glow(i1, i2, m2, m1, none, none, full, full);
            glow(m1, m2, o2, o1, full, full, none, none);
        }
    }

    /** Горизонтальное кольцо со следом высотой trail (положительный — вверх). */
    public static void ring(Vec3d center, double radius, double thickness, double trail, int color, float a) {
        int n = 48;
        int full = alpha(color, a), none = alpha(color, 0);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d p = center.add(Math.cos(t) * radius, 0, Math.sin(t) * radius);
            Vec3d q = center.add(Math.cos(u) * radius, 0, Math.sin(u) * radius);
            glow(p.add(0, -thickness, 0), q.add(0, -thickness, 0), q.add(0, thickness, 0), p.add(0, thickness, 0),
                    full, full, full, full);
            if (trail != 0) {
                int soft = alpha(color, a * 0.5f);
                glow(p, q, q.add(0, trail, 0), p.add(0, trail, 0), soft, soft, none, none);
            }
        }
    }

    /** Отрезок-лента, развёрнутая к камере. */
    public static void line(Vec3d a, Vec3d b, double width, int color, boolean glowing) {
        Vec3d side = b.subtract(a).crossProduct(camera.subtract(a));
        if (side.lengthSquared() < 1e-9) return;
        side = side.normalize().multiply(width / 2);
        if (glowing) softLine(a, b, width * 1.6, width * 1.6, color, color);
        else solid(a.add(side), b.add(side), b.subtract(side), a.subtract(side), color);
    }

    /** Брусок в локальной системе (origin, yaw). Грани слегка затенены, чтобы читался объём. */
    public static void box(Vec3d origin, float yaw, double x1, double y1, double z1,
                           double x2, double y2, double z2, int color) {
        Vec3d[] v = new Vec3d[8];
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? x1 : x2, y = (i & 2) == 0 ? y1 : y2, z = (i & 4) == 0 ? z1 : z2;
            v[i] = origin.add(x * cos - z * sin, y, x * sin + z * cos);
        }
        face(v[2], v[3], v[7], v[6], color, 1.0f);   // верх
        face(v[0], v[4], v[5], v[1], color, 0.5f);   // низ
        face(v[0], v[1], v[3], v[2], color, 0.8f);
        face(v[4], v[6], v[7], v[5], color, 0.8f);
        face(v[0], v[2], v[6], v[4], color, 0.65f);
        face(v[1], v[5], v[7], v[3], color, 0.65f);
    }

    /** Объёмный брусок по 8 вершинам (биты индекса: x, y, z). */
    public static void hexahedron(Vec3d[] v, int color) {
        int[][] faces = {{2, 3, 7, 6}, {0, 4, 5, 1}, {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        Vec3d center = Vec3d.ZERO;
        for (Vec3d p : v) center = center.add(p.multiply(0.125));
        for (int[] f : faces) shaded(v[f[0]], v[f[1]], v[f[2]], v[f[3]], color, center);
    }

    private static final Vec3d SUN = new Vec3d(0.45, 0.8, 0.35).normalize();

    /** Грань со светом по её нормали; inside - точка внутри тела, чтобы нормаль смотрела наружу. */
    /** Сила блика (0 - матовое, 1 - глянец) и освещённость места для следующих фигур. */
    public static float gloss = 0f;
    public static float brightness = 1f;
    /** Тонкий материал (перо, перепонка): свет проходит насквозь, обе стороны освещены. */
    public static boolean thin = false;

    public static void shaded(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color, Vec3d inside) {
        Vec3d n = c.subtract(a).crossProduct(d.subtract(b));
        if (n.lengthSquared() < 1e-14) n = c.subtract(a).crossProduct(c.subtract(b));
        if (n.lengthSquared() < 1e-14) {
            grab(a, b, c, d, color, color, color, color, false);
            return;
        }
        n = n.normalize();
        Vec3d mid = a.add(b).add(c).add(d).multiply(0.25);
        if (n.dotProduct(mid.subtract(inside)) < 0) n = n.multiply(-1);
        if (grab(a, b, c, d, color, color, color, color, false, n, n, n, n)) return;
        solid(a, b, c, d, lit(mid, n, color));
    }

    /** Мягкий объёмный клуб дыма: развёрнут к камере, сверху светлее, снизу темнее, края тают. */
    public static void cloud(Vec3d p, double r, int color, float a) {
        if (a <= 0.01f || r <= 1e-4) return;
        int n = 12;
        int lightTop = shade(color, 1.18f), darkBottom = shade(color, 0.7f);
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d d1 = right.multiply(Math.cos(t)).add(up.multiply(Math.sin(t)));
            Vec3d d2 = right.multiply(Math.cos(u)).add(up.multiply(Math.sin(u)));
            int m1 = Shapes.blend(darkBottom, lightTop, 0.5 + 0.5 * Math.sin(t)), m2 = Shapes.blend(darkBottom, lightTop, 0.5 + 0.5 * Math.sin(u));
            int core = alpha(color, a * 0.92f);
            solid(p, p.add(d1.multiply(r * 0.62)), p.add(d2.multiply(r * 0.62)), p, core, alpha(m1, a * 0.8f), alpha(m2, a * 0.8f), core);
            solid(p.add(d1.multiply(r * 0.62)), p.add(d1.multiply(r)), p.add(d2.multiply(r)), p.add(d2.multiply(r * 0.62)),
                    alpha(m1, a * 0.8f), alpha(m1, 0), alpha(m2, 0), alpha(m2, a * 0.8f));
        }
    }

    private static int shade(int c, float k) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)),
                b = Math.min(255, (int) ((c & 255) * k));
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Цвет точки с рассеянным светом, светом неба, бликом и мягкой подсветкой контура. */
    public static int lit(Vec3d p, Vec3d n, int color) {
        Vec3d view = camera.subtract(p);
        double vl = view.length();
        view = vl < 1e-6 ? new Vec3d(0, 1, 0) : view.multiply(1 / vl);
        double dot = n.dotProduct(SUN);
        double diffuse = thin ? Math.max(0, dot) * 0.7 + Math.abs(dot) * 0.3 : Math.max(0, dot);
        double sky = thin ? 0.85 : 0.5 + 0.5 * n.y;
        double base = ((thin ? 0.42 : 0.3) + 0.52 * diffuse + 0.22 * sky) * brightness;
        double spec = 0;
        if (gloss > 0) {
            Vec3d h = SUN.add(view).normalize();
            spec = Math.pow(Math.max(0, n.dotProduct(h)), 28) * gloss * brightness;
        }
        double rim = Math.pow(1 - Math.abs(n.dotProduct(view)), 3) * 0.12 * brightness;
        int r = ch((color >> 16) & 255, base, spec, rim), g = ch((color >> 8) & 255, base, spec, rim),
                bl = ch(color & 255, base, spec, rim);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | bl;
    }

    private static int ch(int c, double base, double spec, double rim) {
        return (int) Math.max(0, Math.min(255, c * base + 255 * spec + c * rim));
    }

    /** Гладкая грань: нормаль и цвет в каждой вершине. */
    public static void smooth(Vec3d a, Vec3d b, Vec3d c, Vec3d d, Vec3d na, Vec3d nb, Vec3d nc, Vec3d nd,
                              int ca, int cb, int cc, int cd) {
        if (grab(a, b, c, d, ca, cb, cc, cd, false, na, nb, nc, nd)) return;
        solid(a, b, c, d, lit(a, na, ca), lit(b, nb, cb), lit(c, nc, cc), lit(d, nd, cd));
    }

    /** Тонкая двусторонняя поверхность (перо, перепонка): нормаль всегда смотрит на камеру. */
    public static Vec3d facing(Vec3d p, Vec3d n) {
        return n.dotProduct(camera.subtract(p)) < 0 ? n.multiply(-1) : n;
    }

    private static void face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color, float shade) {
        if (grab(a, b, c, d, color, color, color, color, false)) return;
        int r = (int) (((color >> 16) & 255) * shade), g = (int) (((color >> 8) & 255) * shade),
                bl = (int) ((color & 255) * shade);
        solid(a, b, c, d, (color & 0xFF000000) | (r << 16) | (g << 8) | bl);
    }

    private static net.minecraft.client.util.BufferAllocator glowAlloc;
    private static net.minecraft.client.render.BufferBuilder glowBuf;
    private static RenderLayer glowLayer;

    /** Рисует накопленное свечение (после остальных эффектов кадра). */
    public static void drawGlow() {
        net.minecraft.client.render.BufferBuilder b = glowBuf;
        glowBuf = null;
        net.minecraft.client.render.BuiltBuffer built = b == null ? null : b.endNullable();
        if (built != null) glowLayer.draw(built);
        drawSoft();
    }

    public static void flush(MatrixStack matrices, VertexConsumerProvider consumers) {
        Matrix4f m = matrices.peek().getPositionMatrix();
        if (!SOLID.isEmpty()) {
            VertexConsumer vc = consumers.getBuffer(net.minecraft.client.render.RenderLayers.debugQuads());
            for (Quad q : SOLID) {
                put(vc, m, q.a, q.ca);
                put(vc, m, q.b, q.cb);
                put(vc, m, q.c, q.cc);
                put(vc, m, q.d, q.cd);
            }
            SOLID.clear();
        }
        if (!SOFT.isEmpty()) {
            if (softAlloc == null) softAlloc = new net.minecraft.client.util.BufferAllocator(1 << 18);
            if (softBuf != null) drawSoft();
            softLayer = net.minecraft.client.render.RenderLayers.dragonRays();
            softBuf = new net.minecraft.client.render.BufferBuilder(softAlloc, softLayer.getDrawMode(), softLayer.getVertexFormat());
            for (Quad q : SOFT) {
                tri(softBuf, m, q.a, q.b, q.c, q.ca, q.cb, q.cc);
                tri(softBuf, m, q.a, q.c, q.d, q.ca, q.cc, q.cd);
            }
            SOFT.clear();
        }
        if (!GLOW.isEmpty()) {
            // своя очередь без сортировки: свечение складывается со светом, порядок не важен,
            // а сортировка тысяч граней каждый кадр давала много мусора и лаги
            if (glowAlloc == null) glowAlloc = new net.minecraft.client.util.BufferAllocator(1 << 18);
            if (glowBuf != null) drawGlow();
            glowLayer = net.minecraft.client.render.RenderLayers.lightning();
            glowBuf = new net.minecraft.client.render.BufferBuilder(glowAlloc, glowLayer.getDrawMode(), glowLayer.getVertexFormat());
            VertexConsumer vc = glowBuf;
            for (Quad q : GLOW) {
                put(vc, m, q.a, q.ca);
                put(vc, m, q.b, q.cb);
                put(vc, m, q.c, q.cc);
                put(vc, m, q.d, q.cd);
                // обратная сторона: слой молний отсекает задние грани
                put(vc, m, q.d, q.cd);
                put(vc, m, q.c, q.cc);
                put(vc, m, q.b, q.cb);
                put(vc, m, q.a, q.ca);
            }
            GLOW.clear();
        }
        for (Sprite sp : SPRITES) {
            VertexConsumer vc = consumers.getBuffer(sp.top ? topLayer(sp.tex) : net.minecraft.client.render.RenderLayers.eyes(sp.tex));
            float[][] uv = {{sp.u0, sp.v0}, {sp.u1, sp.v0}, {sp.u1, sp.v1}, {sp.u0, sp.v1}};
            Vec3d[] pts = {sp.a, sp.b, sp.c, sp.d};
            for (int side = 0; side < 2; side++) // обе стороны
                for (int k = 0; k < 4; k++) {
                    int i = side == 0 ? k : 3 - k;
                    Vec3d p = pts[i];
                    vc.vertex(m, (float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z)).color(sp.color)
                            .texture(uv[i][0], uv[i][1]).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV)
                            .light(0xF000F0).normal(0, 1, 0);
                }
        }
        SPRITES.clear();
    }

    /** Треугольник с обеих сторон. */
    private static void tri(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, Vec3d c, int ca, int cb, int cc) {
        put(vc, m, a, ca);
        put(vc, m, b, cb);
        put(vc, m, c, cc);
        put(vc, m, c, cc);
        put(vc, m, b, cb);
        put(vc, m, a, ca);
    }

    private static void put(VertexConsumer vc, Matrix4f m, Vec3d p, int color) {
        vc.vertex(m, (float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z)).color(color);
    }
}
