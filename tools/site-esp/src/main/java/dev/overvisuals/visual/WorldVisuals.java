package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
import java.util.*;
public final class WorldVisuals {
    public static void targetEsp(int mode, int color, float speed, float sz, float dist, int kind, java.util.function.Supplier<List<ModelCapture.Part>> body, Vec3d base, double h, double w, float scale, float clock, boolean ground) {
        
        float time = clock * speed, size = sz * scale;
        double r = Math.max(0.45, w) * 1.15 * dist / 100f;
        switch (mode) {
            case 0 -> { // вертикальные кристаллы
                for (int i = 0; i < 8; i++) {
                    double a = time * 0.9 + i * Math.PI * 2 / 8;
                    double y = h * (0.2 + 0.65 * ((i * 0.618) % 1.0)) + Math.sin(time * 2 + i) * 0.06;
                    Vec3d c = base.add(Math.cos(a) * r, y, Math.sin(a) * r);
                    crystal(c, time * 1.5 + i, 0.2 * size, 0.065 * size, color);
                }
            }
            case 1 -> EspModes.ghosts(base, h, w, r, time, size, color); // призраки: потоки светящихся частиц
            case 2 -> scan(base, body.get(), time, size, color); // по самой модели
            case 4 -> EspModes.glow(base, body.get(), time, size, color);
            case 5 -> EspModes.cards(base, h, r, time, size, color);
            case 6 -> EspModes.atom(base, h, r, time, size, color);
            case 7 -> EspModes.hearts(base, h, r, time, size, color);
            case 8 -> EspModes.square(base, h, w, time, size, color);
            case 10 -> EspModes.lightning(base, h, r, time, size, color);
            case 11 -> { // Кристаллы 2.0: светятся сами и освещают цель, ауры на теле нет
                Mesh.soft = true;
                EspModes.crystals2(base, h, r, time, size, color, body.get(), ground);
                Mesh.soft = false;
            }
            case 12 -> Dove.flock(base, h, r, time, size, color); // птицы
            case 13 -> EspModes.frame(base, h, w, clock * speed, size, color); // рамка на груди
            case 14 -> EspModes.crosses(base, h, r, time, size, color, kind);
            default -> { // круг вверх-вниз со следом (режим 3)
                double wave = (Math.sin(time * 2.4) + 1) / 2;
                double y = h * wave;
                double trail = -Math.cos(time * 2.4) * 0.45;
                Mesh.ring(base.add(0, y, 0), r * 0.75 * size, 0.018, trail, color, 0.95f);
            }
        }
    }
    static void crystal(Vec3d c, double spin, double len, double wid, int color) {
        Vec3d[] mid = new Vec3d[4];
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            mid[i] = c.add(Math.cos(a) * wid, 0, Math.sin(a) * wid);
        }
        Vec3d top = c.add(0, len, 0), bottom = c.add(0, -len, 0);
        Vec3d g = c.subtract(Mesh.camera().subtract(c).normalize().multiply(wid * 1.6));
        float breath = 0.88f + 0.12f * (float) Math.sin(spin * 1.6);
        int pale = Fx.white(color, 0.45f), fill = Fx.white(color, 0.35f) | 0xFF000000;
        Mesh.soft = true;
        Mesh.halo(g, len * 2.7, color, 0.5f * breath);
        Mesh.softLine(g.add(0, -len * 1.45, 0), g, 0, wid * 4.6, Mesh.alpha(pale, 0), Mesh.alpha(pale, 0.5f * breath));
        Mesh.softLine(g, g.add(0, len * 1.45, 0), wid * 4.6, 0, Mesh.alpha(pale, 0.5f * breath), Mesh.alpha(pale, 0));
        Mesh.soft = false;
        for (int i = 0; i < 4; i++) {
            Vec3d a = mid[i], b = mid[(i + 1) % 4];
            // невидимый слой глубины прячет ореол за кристаллом
            Mesh.solid(top, a, b, top, fill);
            Mesh.solid(bottom, b, a, bottom, fill);
            Mesh.depth(top, a, b, top);
            Mesh.depth(bottom, b, a, bottom);
        }
    }
    private static void scan(Vec3d base, List<ModelCapture.Part> parts, float time, float size, int color) {
        List<Vec3d[]> quads = new ArrayList<>();
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (ModelCapture.Part part : parts) {
            if (part.layer().toString().contains("item")) continue;
            for (ModelCapture.Vertex[] q : part.quads()) {
                Vec3d[] p = {q[0].pos(), q[1].pos(), q[2].pos(), q[3].pos()};
                for (Vec3d v : p) {
                    min = Math.min(min, v.y);
                    max = Math.max(max, v.y);
                }
                quads.add(p);
            }
        }
        if (quads.isEmpty()) return;
        float phase = (time * 0.7f) % 2f;
        boolean down = phase <= 1f; // туда и обратно
        double y = max - (max - min) * (down ? phase : 2f - phase);
        double trail = 0.45 * size;
        Vec3d camera = Mesh.camera();
        for (Vec3d[] q : quads) {
            List<Vec3d> poly = clip(clip(List.of(q), down ? y : y - trail, true), down ? y + trail : y, false);
            if (poly.size() >= 3) {
                Vec3d[] p = new Vec3d[poly.size()];
                int[] col = new int[p.length];
                for (int i = 0; i < p.length; i++) {
                    Vec3d v = poly.get(i);
                    col[i] = Mesh.alpha(color, (float) (0.65 * (1 - Math.abs(v.y - y) / trail)));
                    p[i] = lift(base.add(v), camera);
                }
                for (int i = 1; i + 1 < p.length; i++) {
                    Mesh.glow(p[0], p[i], p[i + 1], p[0], col[0], col[i], col[i + 1], col[0]);
                }
            }
            Vec3d first = null;
            for (int i = 0; i < 4; i++) {
                Vec3d a = q[i], b = q[(i + 1) % 4];
                if ((a.y - y) * (b.y - y) >= 0) continue;
                Vec3d hit = a.add(b.subtract(a).multiply((y - a.y) / (b.y - a.y)));
                if (first == null) first = hit;
                else {
                    Mesh.line(lift(base.add(first), camera), lift(base.add(hit), camera), 0.022 * size,
                            Mesh.alpha(color, 1), true);
                    break;
                }
            }
        }
    }
    private static Vec3d lift(Vec3d p, Vec3d camera) {
        Vec3d d = camera.subtract(p);
        return d.lengthSquared() < 1e-6 ? p : p.add(d.normalize().multiply(0.01));
    }
    private static List<Vec3d> clip(List<Vec3d> poly, double y, boolean keepAbove) {
        List<Vec3d> out = new ArrayList<>();
        for (int i = 0; i < poly.size(); i++) {
            Vec3d a = poly.get(i), b = poly.get((i + 1) % poly.size());
            boolean inA = keepAbove ? a.y >= y : a.y <= y;
            boolean inB = keepAbove ? b.y >= y : b.y <= y;
            if (inA) out.add(a);
            if (inA != inB) out.add(a.add(b.subtract(a).multiply((y - a.y) / (b.y - a.y))));
        }
        return out;
    }
}
