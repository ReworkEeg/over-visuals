package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Собственные модели мода из гладких фигур: без текстур и моделей игры. */
public final class Shapes {
    private static Vec3d at(Vec3d origin, Quaternionf rot, double x, double y, double z) {
        Vector3f p = rot.transform(new Vector3f((float) x, (float) y, (float) z));
        return origin.add(p.x, p.y, p.z);
    }

    public static Vec3d point(Vec3d origin, Quaternionf rot, double x, double y, double z) {
        return at(origin, rot, x, y, z);
    }

    public static Vec3d dir(Quaternionf rot, double x, double y, double z) {
        return at(Vec3d.ZERO, rot, x, y, z);
    }

    /** Параллелепипед в локальных осях: origin + rot * (x1..x2, y1..y2, z1..z2). */
    public static void box(Vec3d origin, Quaternionf rot, double x1, double y1, double z1,
                           double x2, double y2, double z2, int color) {
        Vec3d[] v = new Vec3d[8];
        for (int i = 0; i < 8; i++) {
            v[i] = at(origin, rot, (i & 1) == 0 ? x1 : x2, (i & 2) == 0 ? y1 : y2, (i & 4) == 0 ? z1 : z2);
        }
        Mesh.hexahedron(v, color);
    }

    /** Выпуклое тело по 8 произвольным вершинам (биты индекса: x, y, z), координаты подряд. */
    public static void hull(Vec3d origin, Quaternionf rot, double[] p, int color) {
        Vec3d[] v = new Vec3d[8];
        for (int i = 0; i < 8; i++) v[i] = at(origin, rot, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
        Mesh.hexahedron(v, color);
    }

    /** Брусок со скошенными рёбрами: выглядит гладким, а не кубическим. */
    public static void rbox(Vec3d origin, Quaternionf rot, double x1, double y1, double z1,
                            double x2, double y2, double z2, double bevel, int color) {
        double cx = (x1 + x2) / 2, cy = (y1 + y2) / 2, cz = (z1 + z2) / 2;
        double[] half = {Math.abs(x2 - x1) / 2, Math.abs(y2 - y1) / 2, Math.abs(z2 - z1) / 2};
        double e = Math.min(bevel, Math.min(half[0], Math.min(half[1], half[2])) * 0.95);
        Vec3d center = at(origin, rot, cx, cy, cz);
        // P(знаки углов, ось, по которой точка лежит на полной грани)
        java.util.function.BiFunction<int[], Integer, Vec3d> P = (sgn, full) -> {
            double[] c = new double[3];
            for (int i = 0; i < 3; i++) c[i] = sgn[i] * (i == full ? half[i] : half[i] - e);
            return at(origin, rot, cx + c[0], cy + c[1], cz + c[2]);
        };
        for (int ax = 0; ax < 3; ax++) {
            int u = (ax + 1) % 3, w = (ax + 2) % 3;
            for (int s = -1; s <= 1; s += 2) {
                Vec3d[] q = new Vec3d[4];
                int[][] uv = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
                for (int k = 0; k < 4; k++) {
                    int[] sg = new int[3];
                    sg[ax] = s; sg[u] = uv[k][0]; sg[w] = uv[k][1];
                    q[k] = P.apply(sg, ax);
                }
                Mesh.shaded(q[0], q[1], q[2], q[3], color, center);
                // скос вдоль ребра между гранью ax и гранью u
                for (int t = -1; t <= 1; t += 2) {
                    int[] a = new int[3], b = new int[3];
                    a[ax] = s; a[u] = t; a[w] = -1;
                    b[ax] = s; b[u] = t; b[w] = 1;
                    Mesh.shaded(P.apply(a, ax), P.apply(b, ax), P.apply(b, u), P.apply(a, u), color, center);
                }
            }
        }
        for (int i = 0; i < 8; i++) { // уголки
            int[] sg = {(i & 1) == 0 ? -1 : 1, (i & 2) == 0 ? -1 : 1, (i & 4) == 0 ? -1 : 1};
            Vec3d a = P.apply(sg, 0), b = P.apply(sg, 1), c = P.apply(sg, 2);
            Mesh.shaded(a, b, c, c, color, center);
        }
    }

    /** Тело вращения вдоль локальной оси Z: радиусы r[i] на высотах z[i], торцы закрыты. Гладкое освещение. */
    public static void lathe(Vec3d origin, Quaternionf rot, double[] z, double[] r, int seg, int color) {
        lathe(origin, rot, z, r, seg, color, color);
    }

    /** То же с плавным переходом цвета от первого кольца к последнему. */
    public static void lathe(Vec3d origin, Quaternionf rot, double[] z, double[] r, int seg, int from, int to) {
        int m = z.length;
        Vec3d[][] ring = new Vec3d[m][seg];
        Vec3d[][] norm = new Vec3d[m][seg];
        double total = Math.abs(z[m - 1] - z[0]) + 1e-9;
        for (int i = 0; i < m; i++) {
            // наклон профиля: средний по соседним отрезкам
            double dz = z[Math.min(m - 1, i + 1)] - z[Math.max(0, i - 1)];
            double dr = r[Math.min(m - 1, i + 1)] - r[Math.max(0, i - 1)];
            double nl = Math.sqrt(dz * dz + dr * dr) + 1e-9;
            double nr = dz / nl, nz = -dr / nl;
            if (z[m - 1] < z[0]) { nr = -nr; nz = -nz; }
            for (int j = 0; j < seg; j++) {
                double a = Math.PI * 2 * j / seg;
                ring[i][j] = at(origin, rot, Math.cos(a) * r[i], Math.sin(a) * r[i], z[i]);
                norm[i][j] = dir(rot, Math.cos(a) * nr, Math.sin(a) * nr, nz);
            }
        }
        for (int i = 0; i + 1 < m; i++) {
            int c1 = blend(from, to, Math.abs(z[i] - z[0]) / total), c2 = blend(from, to, Math.abs(z[i + 1] - z[0]) / total);
            for (int j = 0; j < seg; j++) {
                int k = (j + 1) % seg;
                Mesh.smooth(ring[i][j], ring[i][k], ring[i + 1][k], ring[i + 1][j],
                        norm[i][j], norm[i][k], norm[i + 1][k], norm[i + 1][j], c1, c1, c2, c2);
            }
        }
        for (int end = 0; end < 2; end++) {
            int i = end == 0 ? 0 : m - 1;
            if (r[i] <= 1e-4) continue;
            Vec3d c = at(origin, rot, 0, 0, z[i]);
            Vec3d inside = at(origin, rot, 0, 0, z[i] + (end == 0 ? 1 : -1) * (z[m - 1] >= z[0] ? 1 : -1));
            int col = end == 0 ? from : to;
            for (int j = 0; j < seg; j++) Mesh.shaded(c, ring[i][j], ring[i][(j + 1) % seg], c, col, inside);
        }
    }

    /**
     * Цельная гладкая трубка вдоль кривой: кольца связаны между собой, нормали общие,
     * поэтому нет швов и "кусочного" освещения. Основание закрыто, конец сходится в точку или закрыт.
     */
    public static void sweep(Vec3d[] axis, double[] radius, int seg, int from, int to) {
        sweep(axis, radius, seg, from, to, null);
    }

    /** То же, но цвет задаётся для каждого кольца (colors.length == axis.length). */
    public static void sweep(Vec3d[] axis, double[] radius, int seg, int[] colors) {
        sweep(axis, radius, seg, colors[0], colors[colors.length - 1], colors);
    }

    private static void sweep(Vec3d[] axis, double[] radius, int seg, int from, int to, int[] colors) {
        int m = axis.length;
        Vec3d[] t = new Vec3d[m];
        double[] len = new double[m];
        for (int i = 0; i < m; i++) {
            Vec3d d = axis[Math.min(m - 1, i + 1)].subtract(axis[Math.max(0, i - 1)]);
            t[i] = d.lengthSquared() < 1e-12 ? new Vec3d(0, 1, 0) : d.normalize();
            if (i > 0) len[i] = len[i - 1] + axis[i].distanceTo(axis[i - 1]);
        }
        double total = Math.max(1e-9, len[m - 1]);
        // рамки без скручивания (параллельный перенос)
        Vec3d n = t[0].crossProduct(Math.abs(t[0].y) < 0.9 ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0)).normalize();
        Vec3d[][] ring = new Vec3d[m][seg];
        Vec3d[][] norm = new Vec3d[m][seg];
        for (int i = 0; i < m; i++) {
            n = n.subtract(t[i].multiply(n.dotProduct(t[i])));
            n = n.lengthSquared() < 1e-12 ? t[i].crossProduct(new Vec3d(1, 0, 0)).normalize() : n.normalize();
            Vec3d b = t[i].crossProduct(n).normalize();
            double ds = len[Math.min(m - 1, i + 1)] - len[Math.max(0, i - 1)];
            double slope = ds > 1e-9 ? (radius[Math.min(m - 1, i + 1)] - radius[Math.max(0, i - 1)]) / ds : 0;
            for (int j = 0; j < seg; j++) {
                double a = Math.PI * 2 * j / seg;
                Vec3d radial = n.multiply(Math.cos(a)).add(b.multiply(Math.sin(a)));
                ring[i][j] = axis[i].add(radial.multiply(radius[i]));
                norm[i][j] = radial.subtract(t[i].multiply(slope)).normalize();
            }
        }
        for (int i = 0; i + 1 < m; i++) {
            int c1 = colors != null ? colors[i] : blend(from, to, len[i] / total);
            int c2 = colors != null ? colors[i + 1] : blend(from, to, len[i + 1] / total);
            for (int j = 0; j < seg; j++) {
                int k = (j + 1) % seg;
                Mesh.smooth(ring[i][j], ring[i][k], ring[i + 1][k], ring[i + 1][j],
                        norm[i][j], norm[i][k], norm[i + 1][k], norm[i + 1][j], c1, c1, c2, c2);
            }
        }
        Vec3d base = axis[0];
        Vec3d inside = base.add(t[0].multiply(0.05));
        for (int j = 0; j < seg; j++) Mesh.shaded(base, ring[0][j], ring[0][(j + 1) % seg], base, from, inside);
        if (radius[m - 1] > 1e-4) {
            Vec3d end = axis[m - 1];
            for (int j = 0; j < seg; j++) {
                Mesh.smooth(end, ring[m - 1][j], ring[m - 1][(j + 1) % seg], end, t[m - 1], norm[m - 1][j],
                        norm[m - 1][(j + 1) % seg], t[m - 1], to, to, to, to);
            }
        }
    }

    /** Детерминированный плавный шум 0..1 для меха. */
    private static double noise(double a, double b, int seed) {
        return 0.5 + 0.25 * Math.sin(a * 7.3 + seed) * Math.cos(b * 5.1 + seed * 1.7)
                + 0.15 * Math.sin(a * 13.7 + b * 3.1 + seed * 0.3) + 0.1 * Math.sin(b * 17.9 - a * 2.3);
    }

    /** Мягкий меховой валик: тор с плавными неровностями, одна поверхность. */
    public static void furTorus(Vec3d origin, Quaternionf rot, double big, double small, int seg, int color, int seed) {
        int m = 14;
        Vec3d[][] p = new Vec3d[seg][m];
        Vec3d[][] nn = new Vec3d[seg][m];
        for (int i = 0; i < seg; i++) {
            double a = Math.PI * 2 * i / seg;
            for (int j = 0; j < m; j++) {
                double u = Math.PI * 2 * j / m;
                double r = small * (0.88 + 0.24 * noise(a * 3, u, seed));
                double rr = big + Math.cos(u) * r;
                p[i][j] = at(origin, rot, Math.cos(a) * rr, Math.sin(u) * r, Math.sin(a) * rr);
                nn[i][j] = torN(rot, a, u);
            }
        }
        for (int i = 0; i < seg; i++) {
            int i2 = (i + 1) % seg;
            for (int j = 0; j < m; j++) {
                int j2 = (j + 1) % m;
                int c1 = blend(color, 0xFFC9C2B6, 0.25 * (1 - noise(i * 0.7, j, seed + 3)));
                Mesh.smooth(p[i][j], p[i2][j], p[i2][j2], p[i][j2], nn[i][j], nn[i2][j], nn[i2][j2], nn[i][j2],
                        c1, c1, c1, c1);
            }
        }
    }

    /** Пушистый помпон: сфера с плавными неровностями. */
    public static void furBall(Vec3d c, double r, int color, int seed) {
        int lat = 14, lon = 24;
        Vec3d[][] p = new Vec3d[lat + 1][lon];
        Vec3d[][] nn = new Vec3d[lat + 1][lon];
        for (int i = 0; i <= lat; i++) {
            double a = Math.PI * i / lat - Math.PI / 2;
            for (int j = 0; j < lon; j++) {
                double b = Math.PI * 2 * j / lon;
                Vec3d dir = new Vec3d(Math.cos(a) * Math.cos(b), Math.sin(a), Math.cos(a) * Math.sin(b));
                double rr = r * (0.9 + 0.2 * noise(a * 2, b, seed));
                p[i][j] = c.add(dir.multiply(rr));
                nn[i][j] = dir;
            }
        }
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int k = (j + 1) % lon;
                int col = blend(color, 0xFFC9C2B6, 0.22 * (1 - noise(i, j * 0.5, seed + 5)));
                Mesh.smooth(p[i][j], p[i][k], p[i + 1][k], p[i + 1][j], nn[i][j], nn[i][k], nn[i + 1][k], nn[i + 1][j],
                        col, col, col, col);
            }
        }
    }

    public static int blend(int a, int b, double k) {
        k = Math.max(0, Math.min(1, k));
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int x = (a >>> sh) & 255, y = (b >>> sh) & 255;
            r |= ((int) Math.round(x + (y - x) * k) & 255) << sh;
        }
        return r;
    }

    /** Сужающийся цилиндр от a к b с закрытыми торцами. */
    public static void rod(Vec3d a, Vec3d b, double ra, double rb, int seg, int color) {
        double len = a.distanceTo(b);
        if (len < 1e-5) return;
        lathe(a, look(b.subtract(a)), new double[]{0, len}, new double[]{ra, rb}, seg, color);
    }

    /** Эллипсоид в локальных осях, гладкое освещение. */
    public static void ball(Vec3d origin, Quaternionf rot, double cx, double cy, double cz,
                            double rx, double ry, double rz, int seg, int color) {
        int n = Math.max(3, seg / 2);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * i / n - Math.PI / 2, b = Math.PI * (i + 1) / n - Math.PI / 2;
            for (int j = 0; j < seg; j++) {
                double u = Math.PI * 2 * j / seg, v = Math.PI * 2 * (j + 1) / seg;
                Mesh.smooth(on(origin, rot, cx, cy, cz, rx, ry, rz, a, u), on(origin, rot, cx, cy, cz, rx, ry, rz, a, v),
                        on(origin, rot, cx, cy, cz, rx, ry, rz, b, v), on(origin, rot, cx, cy, cz, rx, ry, rz, b, u),
                        nOn(rot, rx, ry, rz, a, u), nOn(rot, rx, ry, rz, a, v), nOn(rot, rx, ry, rz, b, v),
                        nOn(rot, rx, ry, rz, b, u), color, color, color, color);
            }
        }
    }

    private static Vec3d nOn(Quaternionf rot, double rx, double ry, double rz, double lat, double lon) {
        double x = Math.cos(lat) * Math.cos(lon) / Math.max(rx, 1e-6), y = Math.sin(lat) / Math.max(ry, 1e-6),
                z = Math.cos(lat) * Math.sin(lon) / Math.max(rz, 1e-6);
        return dir(rot, x, y, z).normalize();
    }

    public static void ball(Vec3d c, double r, int seg, int color) {
        ball(c, new Quaternionf(), 0, 0, 0, r, r, r, seg, color);
    }

    private static Vec3d on(Vec3d o, Quaternionf rot, double cx, double cy, double cz,
                            double rx, double ry, double rz, double lat, double lon) {
        return at(o, rot, cx + Math.cos(lat) * Math.cos(lon) * rx, cy + Math.sin(lat) * ry,
                cz + Math.cos(lat) * Math.sin(lon) * rz);
    }

    /** Тор в локальной плоскости XZ, гладкое освещение. */
    public static void torus(Vec3d origin, Quaternionf rot, double big, double small, int seg, int color) {
        int m = 10;
        for (int i = 0; i < seg; i++) {
            double a = Math.PI * 2 * i / seg, b = Math.PI * 2 * (i + 1) / seg;
            for (int j = 0; j < m; j++) {
                double u = Math.PI * 2 * j / m, v = Math.PI * 2 * (j + 1) / m;
                Mesh.smooth(tor(origin, rot, big, small, a, u), tor(origin, rot, big, small, b, u),
                        tor(origin, rot, big, small, b, v), tor(origin, rot, big, small, a, v),
                        torN(rot, a, u), torN(rot, b, u), torN(rot, b, v), torN(rot, a, v), color, color, color, color);
            }
        }
    }

    private static Vec3d torN(Quaternionf rot, double a, double u) {
        return dir(rot, Math.cos(a) * Math.cos(u), Math.sin(u), Math.sin(a) * Math.cos(u));
    }

    private static Vec3d tor(Vec3d o, Quaternionf rot, double big, double small, double a, double u) {
        double r = big + Math.cos(u) * small;
        return at(o, rot, Math.cos(a) * r, Math.sin(u) * small, Math.sin(a) * r);
    }

    public static void cube(Vec3d center, Quaternionf rot, double size, int color) {
        double h = size / 2;
        box(center, rot, -h, -h, -h, h, h, h, color);
    }

    public static Quaternionf yaw(double radians) { return new Quaternionf().rotationY((float) -radians); }

    /** Поворот, у которого локальная ось Z смотрит вдоль forward. */
    public static Quaternionf look(Vec3d forward) {
        Vec3d f = forward.normalize();
        Vec3d x = new Vec3d(0, 1, 0).crossProduct(f);
        x = x.lengthSquared() < 1e-6 ? new Vec3d(1, 0, 0) : x.normalize();
        Vec3d y = f.crossProduct(x).normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(x.toVector3f(), y.toVector3f(), f.toVector3f()));
    }
}
