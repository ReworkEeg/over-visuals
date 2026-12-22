package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;

/** Target ESP «Птицы»: белые голуби с перьями кружат вокруг цели, машут крыльями и планируют. */
final class Dove {
    private Dove() { }

    private static final Vec3d LIGHT = new Vec3d(0.36, 0.84, 0.4);
    private static final int SHADE = 0xFF7F88A6, WHITE = 0xFFFFFFFF;

    /** Стая: у каждой птицы своя высота, радиус, скорость и ритм крыльев. После удара по цели птицы шарахаются в стороны. */
    static void flock(Vec3d base, double h, double r, float time, float size, int color, int hurt) {
        int n = 5;
        double kick = Math.pow(hurt / 10.0, 2) * 0.35;
        for (int i = 0; i < n; i++) {
            double way = i == 3 ? -1 : 1, ph = i * 2.399;
            double a = way * time * 1.05 + i * Math.PI * 2 / n + 0.3 * Math.sin(time * 0.6 + ph); // одна скорость, чтобы стая не сбивалась в кучу
            double rad = (r + 0.35) * (1.0 + 0.16 * Math.sin(ph * 1.7 + time * 0.4)) + kick;
            double y = h * (0.22 + 0.8 * ((i * 0.618 + 0.35) % 1.0)) + 0.13 * Math.sin(time * 1.1 + ph);
            Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a));
            Vec3d go = new Vec3d(-out.z * way, 0.12 * Math.cos(time * 1.1 + ph), out.x * way).normalize();
            Vec3d up = new Vec3d(0, 1, 0).subtract(out.multiply(0.45)).normalize(); // крен в сторону поворота
            Vec3d right = go.crossProduct(up).normalize();
            up = right.crossProduct(go).normalize();
            double glide = smooth(0.5 + 1.1 * Math.sin(time * 0.75 + ph)), beat = time * 11 + ph * 3; // то машет, то планирует
            double lift = glide * Math.sin(beat);
            bird(base.add(out.multiply(rad)).add(0, y - 0.03 * lift, 0), go, right, up, 0.22 + 0.72 * lift - 0.05 * glide,
                    0.08 + 0.75 * glide * Math.sin(beat - 0.95), 1.12 * size, Fx.white(color, 0.95f));
        }
    }

    private static double smooth(double k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); }

    // длина туловища: от хвоста к голове; радиус и подъём оси
    private static final double[] BX = {-0.17, -0.12, -0.06, 0.01, 0.065, 0.10, 0.128, 0.155, 0.176},
            BR = {0.010, 0.029, 0.048, 0.055, 0.047, 0.035, 0.034, 0.029, 0.010}, BY = {0.012, 0.006, 0, 0, 0.008, 0.022, 0.032, 0.034, 0.030};

    private static void bird(Vec3d c, Vec3d f, Vec3d r, Vec3d u, double a1, double a2, double k, int white) {
        Vec3d view = Mesh.camera().subtract(c).normalize();
        int m = 9;
        Vec3d[] prev = null, pn = null;
        for (int i = 0; i < BX.length; i++) {
            Vec3d o = c.add(f.multiply(BX[i] * k)).add(u.multiply(BY[i] * k));
            Vec3d[] ring = new Vec3d[m], nr = new Vec3d[m];
            for (int j = 0; j < m; j++) {
                double t = Math.PI * 2 * j / m;
                nr[j] = r.multiply(Math.cos(t)).add(u.multiply(Math.sin(t)));
                ring[j] = o.add(nr[j].multiply(BR[i] * k));
            }
            if (prev != null) for (int j = 0; j < m; j++) {
                int q = (j + 1) % m;
                if (nr[j].add(nr[q]).dotProduct(view) < -0.9) continue; // дальняя сторона не видна
                face(prev[j], prev[q], ring[q], ring[j], lit(pn[j], white), lit(pn[q], white), lit(nr[q], white), lit(nr[j], white));
            }
            prev = ring;
            pn = nr;
        }
        // клюв и глаза
        Vec3d head = c.add(f.multiply(0.150 * k)).add(u.multiply(0.034 * k)), tip = c.add(f.multiply(0.212 * k)).add(u.multiply(0.018 * k));
        Vec3d[] b = {head.add(f.multiply(0.018 * k)).add(r.multiply(0.013 * k)), head.add(f.multiply(0.018 * k)).add(u.multiply(0.012 * k)),
                head.add(f.multiply(0.018 * k)).subtract(r.multiply(0.013 * k)), head.add(f.multiply(0.018 * k)).subtract(u.multiply(0.014 * k))};
        for (int i = 0; i < 4; i++) flat(b[i], b[(i + 1) % 4], tip, i < 2 ? 0xFFC98B78 : 0xFF9C6656);
        for (int s = -1; s <= 1; s += 2) {
            Vec3d e = head.add(r.multiply(0.0315 * s * k)).add(u.multiply(0.006 * k)), x = f.multiply(0.0065 * k), y = u.multiply(0.0065 * k);
            face(e.subtract(x), e.add(y), e.add(x), e.subtract(y), 0xFF17171C, 0xFF17171C, 0xFF17171C, 0xFF17171C);
        }
        // хвост веером
        Vec3d root = c.add(f.multiply(-0.145 * k)).add(u.multiply(0.014 * k));
        for (int i = -4; i <= 4; i++) {
            double t = i * 0.125;
            Vec3d d = f.multiply(-Math.cos(t)).add(r.multiply(Math.sin(t))).add(u.multiply(0.04 - 0.012 * Math.abs(i)));
            feather(root.add(u.multiply(0.0012 * (4 - Math.abs(i)) * k)), d, r, (0.155 - 0.004 * Math.abs(i)) * k, 0.023 * k, view, white, i & 1);
        }
        wing(c, f, r, u, a1, a2, k, view, white);
        wing(c, f, r.multiply(-1), u, a1, a2, k, view, white);
    }

    /** Крыло из двух частей: у плеча короткие широкие перья, на конце длинные маховые, расходящиеся веером. */
    private static void wing(Vec3d c, Vec3d f, Vec3d r, Vec3d u, double a1, double a2, double k, Vec3d view, int white) {
        Vec3d in = r.multiply(Math.cos(a1)).add(u.multiply(Math.sin(a1))), out = r.multiply(Math.cos(a2)).add(u.multiply(Math.sin(a2)));
        Vec3d shoulder = c.add(f.multiply(0.052 * k)).add(r.multiply(0.028 * k)).add(u.multiply(0.022 * k));
        Vec3d wrist = shoulder.add(in.multiply(0.175 * k)).add(f.multiply(0.045 * k)), end = wrist.add(out.multiply(0.15 * k)).subtract(f.multiply(0.03 * k));
        Vec3d back = f.multiply(-1), nIn = in.crossProduct(back).normalize(), nOut = out.crossProduct(back).normalize();
        if (nIn.dotProduct(u) < 0) nIn = nIn.multiply(-1);
        if (nOut.dotProduct(u) < 0) nOut = nOut.multiply(-1);
        int n = 19;
        for (int i = 0; i < n; i++) {
            double t = i / (n - 1.0);
            boolean hand = t > 0.5;
            double p = hand ? (t - 0.5) * 2 : t * 2, turn = hand ? 0.12 + 1.12 * Math.pow(p, 0.85) : 0.12 * p;
            Vec3d span = hand ? out : in, n0 = hand ? nOut : nIn;
            Vec3d at = (hand ? wrist.lerp(end, p) : shoulder.lerp(wrist, p)).subtract(n0.multiply(0.0009 * i * k));
            Vec3d d = back.multiply(Math.cos(turn)).add(span.multiply(Math.sin(turn))).normalize();
            double len = hand ? 0.150 + 0.085 * Math.sin(p * 2.5) : 0.125 + 0.025 * p;
            feather(at, d, d.crossProduct(n0).normalize(), len * k, (hand ? 0.0245 : 0.0265) * k, view, white, i & 1);
            // короткие кроющие перья в два ряда поверх
            Vec3d top = at.add(n0.multiply(0.006 * k));
            if (i % 2 == 0) feather(top, d, d.crossProduct(n0).normalize(), len * 0.56 * k, 0.034 * k, view, white, 2);
            if (i % 2 == 1) feather(top.add(n0.multiply(0.003 * k)), d, d.crossProduct(n0).normalize(), len * 0.30 * k, 0.036 * k, view, white, 3);
        }
        // передний край крыла: плавный валик
        Vec3d[] line = {shoulder, wrist, end};
        for (int i = 0; i < 2; i++) {
            Vec3d nn = i == 0 ? nIn : nOut, x = f.multiply(0.016 * k), a = line[i], b = line[i + 1];
            double wa = i == 0 ? 1.2 : 1, wb = i == 0 ? 1 : 0.35;
            int ca = lit(turned(nn, view), white);
            Vec3d y = nn.multiply(0.008 * k);
            face(a.add(x.multiply(wa)), b.add(x.multiply(wb)), b.add(y), a.add(y), ca, ca, WHITE, WHITE);
            face(a.add(x.multiply(wa)), b.add(x.multiply(wb)), b.subtract(y), a.subtract(y), ca, ca, ca, ca);
        }
    }

    /** Перо: узкое у основания, шире к середине, с закруглённым кончиком и тёмной кромкой с одной стороны. */
    private static void feather(Vec3d at, Vec3d d, Vec3d side, double len, double w, Vec3d view, int white, int kind) {
        Vec3d n = turned(d.crossProduct(side).normalize(), view);
        int full = lit(n, white), base = Shapes.blend(full, SHADE, kind >= 2 ? 0.02 : 0.20) | 0xFF000000, dark = Shapes.blend(full, SHADE, kind == 1 ? 0.30 : 0.20) | 0xFF000000;
        double[] q = {0, 0.45, 0.82, 1}, wd = {0.55, 1, 0.82, 0.22};
        Vec3d pl = null, pr = null;
        for (int i = 0; i < 4; i++) {
            Vec3d o = at.add(d.multiply(len * q[i])), x = side.multiply(w * 0.5 * wd[i]), l = o.subtract(x), g = o.add(x);
            if (pl != null) face(pl, pr, g, l, i == 1 ? base : full, i == 1 ? base : dark, dark, full);
            pl = l;
            pr = g;
        }
    }

    private static Vec3d turned(Vec3d n, Vec3d view) { return n.dotProduct(view) < 0 ? n.multiply(-1) : n; }

    private static int lit(Vec3d n, int white) {
        double k = 0.5 + 0.5 * n.dotProduct(LIGHT);
        return Shapes.blend(SHADE, white, Math.min(1, 0.22 + 0.95 * k)) | 0xFF000000;
    }

    private static void flat(Vec3d a, Vec3d b, Vec3d c, int col) { face(a, b, c, a, col, col, col, col); }

    /** Грань видна с обеих сторон. */
    private static void face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) {
        Mesh.solid(a, b, c, d, ca, cb, cc, cd);
        Mesh.solid(d, c, b, a, cd, cc, cb, ca);
    }
}
