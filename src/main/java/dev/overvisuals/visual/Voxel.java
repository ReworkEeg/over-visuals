package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Превращает любую модель мода в маленькие кубики, как в Minecraft.
 * Между begin() и end() модель рисуется как обычно, но её грани не выводятся, а собираются;
 * end() раскладывает их по сетке кубиков (в осях модели, поэтому кубики поворачиваются вместе с ней),
 * заполняет внутренность и рисует только видимые грани кубиков с освещением.
 */
public final class Voxel {
    private static Vec3d origin;
    private static Quaternionf rot;
    private static double size;
    private static final int MAX_CELLS = 2_500_000;

    /** Вид моделей эффектов: 0 - кубики 1/16, 1 - кубики HD 1/32, 2 - гладкие (без кубиков, честный свет). */
    public static int style = 1;
    /** Между begin() и end() в гладком режиме грани рисуются сразу, без сборки. */
    private static boolean passthrough;

    public static boolean smooth() { return style >= 2; }

    /** Размер кубика с учётом детализации. */
    private static double scaled(double cube) { return style == 1 ? cube * 0.5 : cube; }

    public static void begin(Vec3d o, Quaternionf r, double cube) {
        if (Mesh.capture != null) end();
        origin = o;
        rot = new Quaternionf(r);
        size = cube; // анимированные части пересобираются каждый кадр, поэтому без HD
        passthrough = smooth();
        if (!passthrough) Mesh.capture = new ArrayList<>();
    }

    /** Кубики, выровненные по осям мира (для гибких частей: руки, змея). */
    public static void begin(Vec3d o, double cube) { begin(o, new Quaternionf(), cube); }

    public static void end() {
        if (passthrough) {
            passthrough = false;
            return;
        }
        List<Mesh.Raw> raw = Mesh.capture;
        Mesh.capture = null;
        if (raw == null || raw.isEmpty()) return;
        draw(build(raw, origin, rot, size, false), origin, rot);
    }

    private static Built build(List<Mesh.Raw> raw, Vec3d origin, Quaternionf rot, double size, boolean hd) {
        if (raw == null || raw.isEmpty()) return new Built(new int[0][], size);
        Quaternionf inv = new Quaternionf(rot).conjugate();
        // все вершины в локальные координаты модели (в кубиках)
        int n = raw.size();
        float[] pts = new float[n * 12];
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            Mesh.Raw q = raw.get(i);
            Vec3d[] v = {q.a(), q.b(), q.c(), q.d()};
            for (int k = 0; k < 4; k++) {
                Vector3f l = inv.transform(new Vector3f((float) (v[k].x - origin.x), (float) (v[k].y - origin.y), (float) (v[k].z - origin.z)));
                pts[i * 12 + k * 3] = l.x;
                pts[i * 12 + k * 3 + 1] = l.y;
                pts[i * 12 + k * 3 + 2] = l.z;
                minX = Math.min(minX, l.x); minY = Math.min(minY, l.y); minZ = Math.min(minZ, l.z);
                maxX = Math.max(maxX, l.x); maxY = Math.max(maxY, l.y); maxZ = Math.max(maxZ, l.z);
            }
        }
        double cube = size;
        // слишком большая модель - кубики крупнее, чтобы не тормозило
        while (((maxX - minX) / cube + 3) * ((maxY - minY) / cube + 3) * ((maxZ - minZ) / cube + 3) > MAX_CELLS) cube *= 1.25;
        // сетка выровнена по кратным размеру кубика, чтобы кубики не "ползали" при изменении границ
        int x0 = (int) Math.floor(minX / cube) - 1, y0 = (int) Math.floor(minY / cube) - 1, z0 = (int) Math.floor(minZ / cube) - 1;
        int nx = (int) Math.floor(maxX / cube) + 2 - x0, ny = (int) Math.floor(maxY / cube) + 2 - y0, nz = (int) Math.floor(maxZ / cube) + 2 - z0;
        int cells = nx * ny * nz;
        int[] color = new int[cells];
        boolean[] glow = new boolean[cells];
        // раскладываем треугольники по клеткам
        for (int i = 0; i < n; i++) {
            Mesh.Raw q = raw.get(i);
            int[] cs = {q.ca(), q.cb(), q.cc(), q.cd()};
            for (int t = 0; t < 2; t++) {
                int ia = 0, ib = t == 0 ? 1 : 2, ic = t == 0 ? 2 : 3;
                float ax = pts[i * 12 + ia * 3], ay = pts[i * 12 + ia * 3 + 1], az = pts[i * 12 + ia * 3 + 2];
                float bx = pts[i * 12 + ib * 3], by = pts[i * 12 + ib * 3 + 1], bz = pts[i * 12 + ib * 3 + 2];
                float cx = pts[i * 12 + ic * 3], cy = pts[i * 12 + ic * 3 + 1], cz = pts[i * 12 + ic * 3 + 2];
                double l1 = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                double l2 = Math.sqrt((cx - ax) * (cx - ax) + (cy - ay) * (cy - ay) + (cz - az) * (cz - az));
                double l3 = Math.sqrt((cx - bx) * (cx - bx) + (cy - by) * (cy - by) + (cz - bz) * (cz - bz));
                int steps = (int) Math.ceil(Math.max(l1, Math.max(l2, l3)) / cube * 2) + 1;
                for (int u = 0; u <= steps; u++) {
                    for (int w = 0; w <= steps - u; w++) {
                        float fu = u / (float) steps, fw = w / (float) steps, fv = 1 - fu - fw;
                        float px = ax * fv + bx * fu + cx * fw, py = ay * fv + by * fu + cy * fw, pz = az * fv + bz * fu + cz * fw;
                        int gx = (int) Math.floor(px / cube) - x0, gy = (int) Math.floor(py / cube) - y0, gz = (int) Math.floor(pz / cube) - z0;
                        if (gx < 0 || gy < 0 || gz < 0 || gx >= nx || gy >= ny || gz >= nz) continue;
                        int idx = (gx * ny + gy) * nz + gz;
                        int col = fv >= fu && fv >= fw ? cs[ia] : fu >= fw ? cs[ib] : cs[ic];
                        color[idx] = col | 0xFF000000;
                        glow[idx] = q.emissive();
                    }
                }
            }
        }
        // всё, до чего нельзя дойти снаружи, - внутренность модели
        byte[] outside = new byte[cells];
        int[] queue = new int[cells];
        int head = 0, tail = 0;
        for (int gx = 0; gx < nx; gx++)
            for (int gy = 0; gy < ny; gy++)
                for (int gz = 0; gz < nz; gz++) {
                    if (gx != 0 && gy != 0 && gz != 0 && gx != nx - 1 && gy != ny - 1 && gz != nz - 1) continue;
                    int idx = (gx * ny + gy) * nz + gz;
                    if (color[idx] == 0 && outside[idx] == 0) {
                        outside[idx] = 1;
                        queue[tail++] = idx;
                    }
                }
        int[] step = {ny * nz, -ny * nz, nz, -nz, 1, -1};
        while (head < tail) {
            int idx = queue[head++];
            int gx = idx / (ny * nz), gy = (idx / nz) % ny, gz = idx % nz;
            for (int d = 0; d < 6; d++) {
                if (d == 0 && gx == nx - 1 || d == 1 && gx == 0 || d == 2 && gy == ny - 1 || d == 3 && gy == 0
                        || d == 4 && gz == nz - 1 || d == 5 && gz == 0) continue;
                int j = idx + step[d];
                if (outside[j] == 0 && color[j] == 0) {
                    outside[j] = 1;
                    queue[tail++] = j;
                }
            }
        }
        // видимые грани кубиков: рядом с пустотой снаружи
        int[] tex = new int[cells];
        byte[] faces = new byte[cells];
        for (int gx = 0; gx < nx; gx++) {
            for (int gy = 0; gy < ny; gy++) {
                for (int gz = 0; gz < nz; gz++) {
                    int idx = (gx * ny + gy) * nz + gz;
                    if (color[idx] == 0) continue;
                    int f = 0;
                    for (int d = 0; d < 6; d++) if (outside[idx + step[d]] == 1) f |= 1 << d;
                    if (f == 0) continue;
                    faces[idx] = (byte) f;
                    int x = gx + x0, y = gy + y0, z = gz + z0;
                    // в HD "пиксели" текстуры остаются размером с обычный кубик, а контур - в два раза точнее
                    tex[idx] = hd ? texture(color[idx], x >> 1, y >> 1, z >> 1) : texture(color[idx], x, y, z);
                }
            }
        }
        // соседние грани одного цвета склеиваются в один прямоугольник (жадное объединение)
        List<int[]> out = new ArrayList<>();
        int[] dims = {nx, ny, nz}, g = new int[3];
        for (int d = 0; d < 6; d++) {
            int a = d / 2, ua = (a + 1) % 3, va = (a + 2) % 3;
            int nu = dims[ua], nv = dims[va];
            long[] mask = new long[nu * nv];
            for (int sl = 0; sl < dims[a]; sl++) {
                boolean any = false;
                for (int u = 0; u < nu; u++) {
                    for (int v = 0; v < nv; v++) {
                        g[a] = sl; g[ua] = u; g[va] = v;
                        int idx = (g[0] * ny + g[1]) * nz + g[2];
                        long m = 0;
                        if ((faces[idx] & (1 << d)) != 0) {
                            m = (tex[idx] & 0xFFFFFFFFL) | (glow[idx] ? 1L << 32 : 0) | 1L << 33;
                            any = true;
                        }
                        mask[u * nv + v] = m;
                    }
                }
                if (!any) continue;
                for (int u = 0; u < nu; u++) {
                    for (int v = 0; v < nv; ) {
                        long m = mask[u * nv + v];
                        if (m == 0) {
                            v++;
                            continue;
                        }
                        int lv = 1;
                        while (v + lv < nv && mask[u * nv + v + lv] == m) lv++;
                        int lu = 1;
                        grow:
                        while (u + lu < nu) {
                            for (int k = 0; k < lv; k++) if (mask[(u + lu) * nv + v + k] != m) break grow;
                            lu++;
                        }
                        for (int i = 0; i < lu; i++) for (int k = 0; k < lv; k++) mask[(u + i) * nv + v + k] = 0;
                        g[a] = sl; g[ua] = u; g[va] = v;
                        out.add(new int[]{d, g[0] + x0, g[1] + y0, g[2] + z0, lu, lv, (int) m, (m >>> 32 & 1) != 0 ? 1 : 0});
                        v += lv;
                    }
                }
            }
        }
        return new Built(out.toArray(new int[0][]), cube);
    }

    /** Готовая кубическая модель в своих осях: прямоугольники граней (сторона, x, y, z, длины по u и v, цвет, свечение). */
    public record Built(int[][] cells, double cube) {}

    /** Рисует готовые кубики в точке origin с поворотом rot. */
    public static void draw(Built built, Vec3d origin, Quaternionf rot) {
        if (built == null) return;
        double cube = built.cube();
        Vector3f ex = rot.transform(new Vector3f((float) cube, 0, 0)), ey = rot.transform(new Vector3f(0, (float) cube, 0)),
                ez = rot.transform(new Vector3f(0, 0, (float) cube));
        Vec3d[] axes = {new Vec3d(ex.x, ex.y, ex.z), new Vec3d(ey.x, ey.y, ey.z), new Vec3d(ez.x, ez.y, ez.z)};
        Vec3d[] normals = new Vec3d[6];
        for (int d = 0; d < 6; d++) normals[d] = axes[d / 2].normalize().multiply(d % 2 == 0 ? 1 : -1);
        for (int[] q : built.cells()) {
            int d = q[0], a = d / 2;
            Vec3d A = axes[a], U = axes[(a + 1) % 3].multiply(q[4]), W = axes[(a + 2) % 3].multiply(q[5]);
            Vec3d base = origin.add(axes[0].multiply(q[1])).add(axes[1].multiply(q[2])).add(axes[2].multiply(q[3]));
            if (d % 2 == 0) base = base.add(A);
            Vec3d b = base.add(U), c = b.add(W), dd = base.add(W);
            int col = q[6];
            if (q[7] != 0) Mesh.solid(base, b, c, dd, col);
            else Mesh.solid(base, b, c, dd, Mesh.lit(base.add(c).multiply(0.5), normals[d], col));
        }
    }

    // ---------------- кэш: одна и та же модель не пересчитывается каждый кадр ----------------
    private static final java.util.LinkedHashMap<String, Built> CACHE = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, Built> e) { return size() > 96; }
    };

    /**
     * Кубическая версия модели: draw рисует модель в начале координат без поворота (ось модели),
     * результат запоминается по ключу и потом ставится в origin с поворотом rot.
     */
    public static void cached(String key, double cube, Vec3d origin, Quaternionf rot, Runnable draw) {
        if (smooth()) {
            List<Mesh.Raw> raw = RAW.get(key);
            if (raw == null) {
                raw = collect(draw);
                RAW.put(key, raw);
            }
            drawSmooth(raw, origin, rot);
            return;
        }
        String full = key + "@" + style;
        Built b = CACHE.get(full);
        if (b == null) {
            // кубики собираются в фоновом потоке, чтобы игра не подвисала; пока - гладкая версия
            List<Mesh.Raw> raw = RAW.get(key);
            if (raw == null) {
                raw = collect(draw);
                RAW.put(key, raw);
            }
            java.util.concurrent.Future<Built> job = PENDING.get(full);
            if (job == null) {
                List<Mesh.Raw> src = raw;
                double c = scaled(cube);
                boolean hd = style == 1;
                job = WORKER.submit(() -> build(src, Vec3d.ZERO, new Quaternionf(), c, hd));
                PENDING.put(full, job);
            }
            if (!job.isDone()) {
                drawSmooth(raw, origin, rot);
                return;
            }
            PENDING.remove(full);
            try {
                b = job.get();
            } catch (Exception ex) {
                b = new Built(new int[0][], cube);
            }
            CACHE.put(full, b);
        }
        draw(b, origin, rot);
    }

    private static final java.util.Map<String, java.util.concurrent.Future<Built>> PENDING = new java.util.HashMap<>();
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "OverVisuals voxels");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    /** Грани модели в её собственных осях (без свечения). */
    private static List<Mesh.Raw> collect(Runnable draw) {
        List<Mesh.Raw> prev = Mesh.capture;
        boolean prevGlow = Mesh.dropGlow;
        Mesh.capture = new ArrayList<>();
        Mesh.dropGlow = true;
        try {
            draw.run();
            return Mesh.capture;
        } finally {
            Mesh.capture = prev;
            Mesh.dropGlow = prevGlow;
        }
    }

    private static final java.util.LinkedHashMap<String, List<Mesh.Raw>> RAW = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, List<Mesh.Raw>> e) { return size() > 160; }
    };

    private static Vec3d put(Vec3d o, Quaternionf r, Vec3d v) {
        Vector3f p = r.transform(new Vector3f((float) v.x, (float) v.y, (float) v.z));
        return o.add(p.x, p.y, p.z);
    }

    private static Vec3d turn(Quaternionf r, Vec3d n) {
        Vector3f p = r.transform(new Vector3f((float) n.x, (float) n.y, (float) n.z));
        return new Vec3d(p.x, p.y, p.z);
    }

    /** Гладкая модель: грани ставятся на место и освещаются заново по повёрнутым нормалям. */
    private static void drawSmooth(List<Mesh.Raw> raw, Vec3d origin, Quaternionf rot) {
        float gloss = Mesh.gloss;
        boolean thin = Mesh.thin;
        for (Mesh.Raw q : raw) {
            Vec3d a = put(origin, rot, q.a()), b = put(origin, rot, q.b()), c = put(origin, rot, q.c()), d = put(origin, rot, q.d());
            if (q.emissive() || q.na() == null) {
                Mesh.solid(a, b, c, d, q.ca(), q.cb(), q.cc(), q.cd());
                continue;
            }
            Mesh.gloss = q.gloss();
            Mesh.thin = q.thin();
            Mesh.smooth(a, b, c, d, turn(rot, q.na()), turn(rot, q.nb()), turn(rot, q.nc()), turn(rot, q.nd()),
                    q.ca(), q.cb(), q.cc(), q.cd());
        }
        Mesh.gloss = gloss;
        Mesh.thin = thin;
    }

    /** Лёгкая "пиксельная" неровность цвета каждого кубика. */
    private static int texture(int c, int x, int y, int z) {
        double h = Fx.hash(x * 7.13 + y * 3.71 + z * 11.3);
        float k = (float) (0.92 + h * 0.12);
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)),
                b = Math.min(255, (int) ((c & 255) * k));
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Светящийся кубик (огонь, осколки души): без затенения, грани чуть различаются по яркости. */
    public static void glowCube(Vec3d c, Quaternionf rot, double side, int color) {
        double h = side / 2;
        Vec3d[] v = new Vec3d[8];
        for (int i = 0; i < 8; i++) v[i] = Shapes.point(c, rot, (i & 1) == 0 ? -h : h, (i & 2) == 0 ? -h : h, (i & 4) == 0 ? -h : h);
        int[][] faces = {{2, 3, 7, 6}, {0, 4, 5, 1}, {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        float[] k = {1f, 0.72f, 0.9f, 0.9f, 0.82f, 0.82f};
        for (int f = 0; f < 6; f++) {
            int col = Shapes.blend(0xFF000000 | (color & 0xFFFFFF), 0xFF000000, 1 - k[f]);
            Mesh.solid(v[faces[f][0]], v[faces[f][1]], v[faces[f][2]], v[faces[f][3]], col);
        }
    }

    /** Огонь: в кубическом режиме светящийся кубик, в гладком - яркий клуб; a - сколько осталось. */
    public static void fire(Vec3d p, double r, int color, float a, double spin) {
        if (a <= 0.03f) return;
        if (smooth()) {
            Mesh.cloud(p, r * 1.5, 0xFF000000 | (color & 0xFFFFFF), Math.min(1f, a) * 0.9f);
            return;
        }
        double side = r * 1.2 * Math.sqrt(Math.min(1, a));
        glowCube(p, new Quaternionf().rotationXYZ((float) spin, (float) (spin * 1.3), (float) (spin * 0.7)), side, color);
    }

    /** Дым из кубиков: непрозрачный кубик, который уменьшается по мере исчезновения. */
    public static void smoke(Vec3d p, double r, int color, float a, double spin) {
        if (a <= 0.03f) return;
        if (smooth()) {
            Mesh.cloud(p, r * 1.45, 0xFF000000 | (color & 0xFFFFFF), Math.min(1f, a) * 0.85f);
            return;
        }
        double side = r * 1.2 * Math.sqrt(Math.min(1, a));
        Shapes.cube(p, new Quaternionf().rotationXYZ((float) spin, (float) (spin * 1.3), (float) (spin * 0.7)), side,
                0xFF000000 | (color & 0xFFFFFF));
    }
}
