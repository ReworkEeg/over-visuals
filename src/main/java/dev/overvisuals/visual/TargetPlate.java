package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.ui.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Locale;

/**
 * Target HUD, вид «3D у цели»: настоящая табличка в мире сбоку от цели. Стоит под углом, поворачивается за вами с
 * лёгким отставанием, уменьшается с расстоянием и закрывается блоками, как любой предмет.
 */
final class TargetPlate {
    private TargetPlate() { }

    /** Размеры в блоках при размере 100%. */
    private static final double H = 0.5, PAD = 0.055, FACE = 0.27;
    private static final double TILT = Math.toRadians(24);
    private static final int WHITE = 0xFFF5F5F5;

    private static LivingEntity target;
    private static float show, hp, lag, better;
    private static double angle;

    /** Плоскость таблички: левый верхний угол, оси вправо и вниз (длиной в блок), нормаль к зрителю. */
    private static Vec3d origin, right, normal;
    private static final Vec3d DOWN = new Vec3d(0, -1, 0);
    private static double scale;
    /** Что рисовать в квадрате лица в этом кадре. */
    private static boolean ready;
    private static float alpha;

    static void tick(MinecraftClient mc, float delta, float dt) {
        ready = false;
        for (List<Quad> l : LAYERS) l.clear();
        Module m = Modules.TARGET_HUD;
        if (!m.enabled || m.i("style") != 2 || mc.player == null || mc.options.hudHidden) {
            show = 0;
            target = null;
            return;
        }
        LivingEntity t = Combat.target(mc);
        if (t == mc.player) t = null;
        if (t != null && t != target) { // у новой цели табличка появляется заново
            target = t;
            show = 0;
            hp = lag = t.getHealth();
        }
        show = MathHelper.clamp(show + (t != null ? dt / 0.22f : -dt / 0.2f), 0, 1);
        if (target == null || show <= 0.01f) {
            if (t == null) target = null;
            return;
        }
        draw(mc, m, target, delta, dt);
    }

    private static void draw(MinecraftClient mc, Module m, LivingEntity t, float delta, float dt) {
        float max = Math.max(1, t.getMaxHealth()), now = MathHelper.clamp(t.getHealth(), 0, max);
        hp += (now - hp) * Math.min(1, dt * 12);
        lag = Math.max(hp, lag + (now - lag) * Math.min(1, dt * 3));
        boolean win = mc.player.getHealth() / Math.max(1, mc.player.getMaxHealth()) >= now / max;
        better += ((win ? 1 : -1) - better) * Math.min(1, dt * 9);

        float e = 1 - (1 - show) * (1 - show) * (1 - show);
        scale = m.f("size") / 100.0 * (0.75 + 0.25 * e);
        alpha = e;

        String name = PlayerUtils.protect(t.getName().getString());
        String sub = String.format(Locale.ROOT, now >= 10 ? "%.0f HP" : "%.1f HP", now)
                + String.format(Locale.ROOT, "  ·  %.1f м", mc.player.distanceTo(t));
        double tx = PAD + FACE + 0.06, w = Math.max(1.42, tx + Math.max(width(name, 0.15), width(sub, 0.105)) + 0.22);

        // куда смотрит табличка: на зрителя, но с небольшим запаздыванием
        Vec3d feet = t.getLerpedPos(delta), mid = feet.add(0, t.getHeight() * 0.66, 0), cam = Mesh.camera();
        double want = Math.atan2(cam.z - mid.z, cam.x - mid.x);
        if (show < 0.1f) angle = want;
        angle += Math.IEEEremainder(want - angle, Math.PI * 2) * (1 - Math.exp(-9 * dt));
        Vec3d front = new Vec3d(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3d(front.z, 0, -front.x);
        int s = m.i("side") == 0 ? -1 : 1; // дальний от цели край уходит вглубь
        right = side.multiply(Math.cos(TILT)).subtract(front.multiply(s * Math.sin(TILT)));
        normal = front.multiply(Math.cos(TILT)).add(side.multiply(s * Math.sin(TILT)));
        Vec3d inner = mid.add(side.multiply(s * (t.getWidth() * (t instanceof AbstractClientPlayerEntity ? 0.5 : 0.72) + 0.24 + 0.12 * (1 - e))));
        origin = inner.add(right.multiply(s < 0 ? -w * scale : 0)).add(0, H * scale / 2, 0);

        float a = m.f("alpha") / 100f;
        plate(0, 0, w, H, 0.045, 0, c(0xFF26262B, 0.93f * a), c(0xFF131316, 0.93f * a));
        rim(w, H, 0.045, 0.035, c(0xFF000000, 0.32f * a));
        // полоса здоровья: зелёная - жёлтая - красная
        double bx = PAD, bw = w - PAD * 2, by = H - PAD - 0.036, bh = 0.036;
        plate(bx, by, bw, bh, bh / 2, 1, c(0xFF3A3A41, 1), c(0xFF3A3A41, 1));
        float k = MathHelper.clamp(hp / max, 0, 1), old = MathHelper.clamp(lag / max, 0, 1);
        if (old > k + 0.004f) plate(bx, by, Math.max(bh, bw * old), bh, bh / 2, 2, c(0xFFF2F2F5, 0.75f), c(0xFFF2F2F5, 0.75f));
        if (k > 0.005f) {
            int col = life(k);
            plate(bx, by, Math.max(bh, bw * k), bh, bh / 2, 3, c(Fx.white(col, 0.18f) | 0xFF000000, 1), c(col, 1));
        }
        // стрелка: зелёная вверх - у вас здоровья больше, красная вниз - меньше
        double ax = w - PAD - 0.05, ay = PAD + 0.062, r = 0.046, d = better;
        int arrow = c(better >= 0 ? 0xFF35E060 : 0xFFFF4D5E, 1);
        if (Math.abs(d) > 0.05) quad(3, at(ax - r, ay + r * 0.75 * d, 3), at(ax + r, ay + r * 0.75 * d, 3), at(ax, ay - r * d, 3), at(ax, ay - r * d, 3), arrow, arrow, arrow, arrow);

        write(name, tx, PAD + 0.075, 0.15, c(WHITE, 1));
        write(sub, tx, PAD + 0.205, 0.105, c(0xFFB4B4BC, 1));
        if (!(t instanceof AbstractClientPlayerEntity)) plate(PAD, PAD, FACE, FACE, 0.03, 1, c(0xFF34343B, 1), c(0xFF2A2A30, 1));
        ready = true;
    }

    private static int life(float k) {
        int g = 0xFF3BE266, y = 0xFFF2D21F, r = 0xFFF2413B;
        return k > 0.75f ? mix(y, g, (k - 0.75f) * 4) : mix(r, y, MathHelper.clamp((k - 0.15f) / 0.45f, 0, 1));
    }

    private static int mix(int a, int b, float t) { return dev.overvisuals.ui.Draw.lerpColor(a, b, t); }

    private static int c(int color, float a) { return Mesh.alpha(color, a * alpha); }

    /** Точка таблички: x вправо, y вниз от левого верхнего угла (в блоках при 100%), layer - насколько ближе к зрителю. */
    private static Vec3d at(double x, double y, double layer) {
        return origin.add(right.multiply(x * scale)).add(DOWN.multiply(y * scale)).add(normal.multiply(layer * 0.004));
    }

    /** Слои рисуются по очереди: иначе игра сортирует полупрозрачные грани, и подложка закрывала бы полосу здоровья. */
    private record Quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) { }

    @SuppressWarnings("unchecked")
    private static final List<Quad>[] LAYERS = new List[]{new java.util.ArrayList<Quad>(), new java.util.ArrayList<Quad>(), new java.util.ArrayList<Quad>(), new java.util.ArrayList<Quad>()};

    private static void quad(int layer, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) {
        LAYERS[layer].add(new Quad(a, b, c, d, ca, cb, cc, cd));
    }

    private static void point(VertexConsumer vc, Matrix4f m, Vec3d p, int color) {
        Vec3d c = Mesh.camera();
        vc.vertex(m, (float) (p.x - c.x), (float) (p.y - c.y), (float) (p.z - c.z)).color(color);
    }

    private static final int CORNER = 5;

    /** Точки скруглённого прямоугольника по кругу: {x, y}. */
    private static double[][] round(double x, double y, double w, double h, double r) {
        double[][] p = new double[4 * (CORNER + 1)][];
        double[][] c = {{x + w - r, y + r, -90}, {x + w - r, y + h - r, 0}, {x + r, y + h - r, 90}, {x + r, y + r, 180}};
        int n = 0;
        for (double[] q : c) for (int i = 0; i <= CORNER; i++) {
            double a = Math.toRadians(q[2] + 90.0 * i / CORNER);
            p[n++] = new double[]{q[0] + Math.cos(a) * r, q[1] + Math.sin(a) * r};
        }
        return p;
    }

    /** Скруглённый прямоугольник с переходом цвета сверху вниз. */
    private static void plate(double x, double y, double w, double h, double r, int layer, int top, int bottom) {
        double[][] p = round(x, y, w, h, r);
        Vec3d mid = at(x + w / 2, y + h / 2, layer);
        int cm = mixA(top, bottom, 0.5f);
        for (int i = 0; i < p.length; i++) {
            double[] a = p[i], b = p[(i + 1) % p.length];
            quad(layer, mid, at(a[0], a[1], layer), at(b[0], b[1], layer), mid, cm, mixA(top, bottom, (float) ((a[1] - y) / h)),
                    mixA(top, bottom, (float) ((b[1] - y) / h)), cm);
        }
    }

    /** Мягкая тень по краю: сглаживает кромку и отделяет табличку от фона. */
    private static void rim(double w, double h, double r, double wide, int color) {
        double[][] p = round(0, 0, w, h, r), q = round(-wide, -wide, w + wide * 2, h + wide * 2, r + wide);
        int out = Mesh.alpha(color, 0);
        for (int i = 0; i < p.length; i++) {
            int j = (i + 1) % p.length;
            quad(0, at(p[i][0], p[i][1], 0), at(p[j][0], p[j][1], 0), at(q[j][0], q[j][1], 0), at(q[i][0], q[i][1], 0), color, color, out, out);
        }
    }

    private static int mixA(int a, int b, float t) {
        t = MathHelper.clamp(t, 0, 1);
        int al = Math.round((a >>> 24) + ((b >>> 24) - (a >>> 24)) * t);
        return al << 24 | mix(a | 0xFF000000, b | 0xFF000000, t) & 0xFFFFFF;
    }

    private static double width(String t, double h) {
        Fonts.Atlas f = Fonts.get(32);
        return f.width(t) * h / f.lineHeight;
    }

    /** Надпись от x вправо, y - середина строки, h - высота строки. */
    private static void write(String t, double x, double y, double h, int color) {
        WorldText.add(t, at(x + width(t, h) / 2, y, 3), right, new Vec3d(0, 1, 0), h * scale, color);
    }

    // ---------------- лицо игрока или сам моб ----------------
    static void pictures(MatrixStack ms, VertexConsumerProvider.Immediate vcp) {
        if (!ready || target == null) return;
        ready = false;
        Matrix4f m = ms.peek().getPositionMatrix();
        vcp.draw();
        for (List<Quad> layer : LAYERS) {
            if (layer.isEmpty()) continue;
            VertexConsumer vc = vcp.getBuffer(net.minecraft.client.render.RenderLayer.getDebugQuads());
            for (Quad q : layer) {
                point(vc, m, q.a, q.ca);
                point(vc, m, q.b, q.cb);
                point(vc, m, q.c, q.cc);
                point(vc, m, q.d, q.cd);
            }
            vcp.draw();
        }
        if (target instanceof AbstractClientPlayerEntity p) {
            VertexConsumer vc = vcp.getBuffer(net.minecraft.client.render.RenderLayer.getText(p.getSkinTextures().texture()));
            face(vc, m, 8 / 64f, 0, 2);
            face(vc, m, 40 / 64f, 0.012, 3);
        } else mob(vcp, m);
    }

    private static void face(VertexConsumer vc, Matrix4f m, float u, double grow, double layer) {
        double a = PAD - grow, b = PAD + FACE + grow;
        put(vc, m, at(a, a, layer), u, 8 / 64f);
        put(vc, m, at(a, b, layer), u, 16 / 64f);
        put(vc, m, at(b, b, layer), u + 8 / 64f, 16 / 64f);
        put(vc, m, at(b, a, layer), u + 8 / 64f, 8 / 64f);
    }

    private static void put(VertexConsumer vc, Matrix4f m, Vec3d p, float u, float v) {
        Vec3d c = Mesh.camera();
        vc.vertex(m, (float) (p.x - c.x), (float) (p.y - c.y), (float) (p.z - c.z)).color(c(0xFFFFFFFF, 1)).texture(u, v).light(0xF000F0);
    }

    /** Модель моба, сплющенная в картинку: повёрнута вполоборота и вписана в квадрат. */
    private static void mob(VertexConsumerProvider vcp, Matrix4f m) {
        if (alpha < 0.6f) return;
        List<ModelCapture.Part> parts = ModelCapture.capture(target, dev.overvisuals.Compat.tickDelta());
        double yaw = Math.toRadians(target.bodyYaw + 28), cos = Math.cos(yaw), sin = Math.sin(yaw);
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (ModelCapture.Part part : parts) for (ModelCapture.Vertex[] q : part.quads()) for (ModelCapture.Vertex v : q) {
            double x = -(v.x * cos + v.z * sin), z = -v.x * sin + v.z * cos;
            x0 = Math.min(x0, x); x1 = Math.max(x1, x);
            y0 = Math.min(y0, v.y); y1 = Math.max(y1, v.y);
            z0 = Math.min(z0, z); z1 = Math.max(z1, z);
        }
        if (x1 <= x0) return;
        double k = (FACE - 0.03) / Math.max(x1 - x0, y1 - y0), flat = 2.0 / Math.max(1e-3, z1 - z0);
        Vec3d c = Mesh.camera();
        for (ModelCapture.Part part : parts) {
            VertexConsumer vc = vcp.getBuffer(part.layer());
            for (ModelCapture.Vertex[] q : part.quads()) for (ModelCapture.Vertex v : q) {
                double x = -(v.x * cos + v.z * sin), z = -v.x * sin + v.z * cos;
                Vec3d p = at(PAD + FACE / 2 + (x - (x0 + x1) / 2) * k, PAD + FACE / 2 - (v.y - (y0 + y1) / 2) * k, 2 + (z - z0) * flat);
                vc.vertex(m, (float) (p.x - c.x), (float) (p.y - c.y), (float) (p.z - c.z)).color(0xFFFFFFFF).texture(v.u, v.v)
                        .overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(0, 1, 0);
            }
        }
    }
}
