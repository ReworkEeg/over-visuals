package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Световые отпечатки игрока: цветное стекло с широкими белыми рёбрами, между отпечатками тянутся мягкие ленты. */
final class Echo {
    private Echo() { }

    /** Грань отпечатка: четыре угла и нормаль относительно ног игрока. */
    record Face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, Vec3d n) { }

    /** Готовый отпечаток. fine - модель из множества мелких граней: у неё рёбра не обводятся. */
    record Shape(List<Face> faces, List<ModelCapture.Part> items, boolean fine) { }

    static Shape build(List<ModelCapture.Part> parts) {
        List<ModelCapture.Part> items = new ArrayList<>(), body = new ArrayList<>();
        int total = 0;
        for (ModelCapture.Part p : parts) {
            String s = p.layer().toString();
            if (s.contains("armor")) continue; // броня шире тела и давала бы второй контур
            boolean item = s.contains("item") || s.contains("atlas/blocks");
            (item ? items : body).add(p);
            if (!item) total += p.quads().size();
        }
        boolean fine = total > 420;
        List<Face> out = new ArrayList<>();
        for (ModelCapture.Part p : body) for (ModelCapture.Vertex[] q : p.quads()) {
            Vec3d a = q[0].pos(), b = q[1].pos(), c = q[2].pos(), d = q[3].pos(), n = new Vec3d(q[0].nx, q[0].ny, q[0].nz);
            if (c.subtract(a).crossProduct(d.subtract(b)).lengthSquared() < 1e-9) continue;
            // второй слой скина и броня повторяют тело - одной оболочки достаточно
            if (!fine && twin(out, a.add(c).multiply(0.5), n)) continue;
            out.add(new Face(a, b, c, d, n));
        }
        return new Shape(out, items, fine);
    }

    private static boolean twin(List<Face> list, Vec3d mid, Vec3d n) {
        for (Face f : list) if (f.n.dotProduct(n) > 0.95 && f.a.add(f.c).multiply(0.5).squaredDistanceTo(mid) < 0.009) return true;
        return false;
    }

    static void draw(Shape s, Vec3d base, int color, float a) {
        Vec3d cam = Mesh.camera();
        int soft = Fx.white(color, 0.45f), white = Fx.white(color, 0.93f);
        for (Face f : s.faces) {
            Vec3d p0 = base.add(f.a), p1 = base.add(f.b), p2 = base.add(f.c), p3 = base.add(f.d);
            Vec3d view = cam.subtract(p0.add(p2).multiply(0.5)).normalize();
            double dot = f.n.dotProduct(view);
            float k = a * (dot < 0 ? 0.22f : 1f); // дальние стенки только просвечивают
            if (s.fine) {
                double rim = Math.pow(1 - Math.min(1, Math.abs(dot)), 1.6);
                int c = Mesh.alpha(Shapes.blend(color, white, rim), k * (float) (0.35 + 0.6 * rim));
                Mesh.glow(p0, p1, p2, p3, c, c, c, c);
                continue;
            }
            double w = p0.distanceTo(p1), h = p1.distanceTo(p2);
            Vec3d[] o = {p0, p1, p2, p3}, m = inset(o, Math.min(0.24, 0.055 / w), Math.min(0.24, 0.055 / h)),
                    in = inset(o, Math.min(0.42, 0.13 / w), Math.min(0.42, 0.13 / h));
            if (dot > 0) { // плотный слой держит цвет и на траве, и на светлом небе
                int e2 = Mesh.alpha(white, a * 0.62f), c2 = Mesh.alpha(color, a * 0.60f);
                Vec3d back = view.multiply(-0.012);
                for (int i = 0; i < 4; i++) {
                    int j = (i + 1) % 4;
                    Mesh.solid(o[i].add(back), o[j].add(back), in[j].add(back), in[i].add(back), e2, e2, c2, c2);
                }
                Mesh.solid(in[0].add(back), in[1].add(back), in[2].add(back), in[3].add(back), c2, c2, c2, c2);
            }
            int edge = Mesh.alpha(white, k * 0.72f), mid = Mesh.alpha(soft, k * 0.34f), core = Mesh.alpha(color, k * 0.16f);
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                Mesh.glow(o[i], o[j], m[j], m[i], edge, edge, mid, mid);
                Mesh.glow(m[i], m[j], in[j], in[i], mid, mid, core, core);
            }
            Mesh.glow(in[0], in[1], in[2], in[3], core, core, core, core);
        }
    }

    private static Vec3d[] inset(Vec3d[] q, double u, double v) {
        double[][] t = {{u, v}, {1 - u, v}, {1 - u, 1 - v}, {u, 1 - v}};
        Vec3d[] r = new Vec3d[4];
        for (int i = 0; i < 4; i++) r[i] = q[0].lerp(q[1], t[i][0]).lerp(q[3].lerp(q[2], t[i][0]), t[i][1]);
        return r;
    }

    /** Лента одной ноги между двумя точками пути: яркая жилка в широкой прозрачной дымке. */
    static void band(Vec3d a, Vec3d b, int color, float ka, float kb) {
        Vec3d side = b.subtract(a).crossProduct(Mesh.camera().subtract(a));
        if (side.lengthSquared() < 1e-10) return;
        side = side.normalize();
        veil(a, b, side.multiply(0.30), color, ka * 0.42f, kb * 0.42f);
        veil(a, b, side.multiply(0.085), Fx.white(color, 0.45f), ka * 0.6f, kb * 0.6f);
        Mesh.softLine(a, b, 0.22, 0.22, Mesh.alpha(color, ka * 0.35f), Mesh.alpha(color, kb * 0.35f));
    }

    private static void veil(Vec3d a, Vec3d b, Vec3d s, int color, float ka, float kb) {
        int ca = Mesh.alpha(color, ka), cb = Mesh.alpha(color, kb), none = Mesh.alpha(color, 0);
        Mesh.solid(a.add(s), b.add(s), b, a, none, none, cb, ca);
        Mesh.solid(a, b, b.subtract(s), a.subtract(s), ca, cb, none, none);
    }
}
