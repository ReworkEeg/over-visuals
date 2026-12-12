package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Пингвин из маленьких кубиков (как пиксели скина Minecraft), собственные цвета без текстур игры.
 * Части (тело с головой, ласты, лапки) двигаются отдельно: переваливается, машет ластами, моргает.
 */
public final class Penguin {
    /** Размер кубика в "пикселях" при росте 1.8 блока: 1/16 блока. */
    private static final double V = 1 / 16.0;

    private static final int BLACK = 0xFF1C2028, BLACK2 = 0xFF262B35, WHITE = 0xFFF2F2EE, ORANGE = 0xFFF29A1F,
            ORANGE_DARK = 0xFFD47610, EYE = 0xFF08080A, CHEEK = 0xFFFF9FB4;

    /** Кубик части: координаты в кубиках относительно точки вращения части, цвет, видимые грани. */
    private record Vox(int x, int y, int z, int color, int faces) { }

    private interface Shape { int color(double x, double y, double z); } // 0 - пусто

    private static final class Part {
        final List<Vox> voxels = new ArrayList<>();
        final double px, py, pz; // точка вращения в блоках (рост 1.8)

        Part(double px, double py, double pz) {
            this.px = px;
            this.py = py;
            this.pz = pz;
        }
    }

    private static Part bodyOpen, bodyShut, leftFlipper, rightFlipper, leftFoot, rightFoot;

    private static boolean in(double x, double y, double z, double cx, double cy, double cz, double rx, double ry, double rz) {
        double a = (x - cx) / rx, b = (y - cy) / ry, c = (z - cz) / rz;
        return a * a + b * b + c * c <= 1;
    }

    /** Лёгкая "пиксельная" неровность цвета, как на текстуре. */
    private static int noise(int c, int x, int y, int z) {
        double h = Fx.hash(x * 7.13 + y * 3.71 + z * 11.3);
        float k = (float) (0.9 + h * 0.16);
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)),
                b = Math.min(255, (int) ((c & 255) * k));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Заполняет часть кубиками внутри формы и оставляет только видимые грани. */
    private static Part voxelize(double px, double py, double pz, double minX, double maxX, double minY, double maxY,
                                 double minZ, double maxZ, Shape shape) {
        Part p = new Part(px, py, pz);
        int x0 = (int) Math.floor(minX / V), x1 = (int) Math.ceil(maxX / V), y0 = (int) Math.floor(minY / V),
                y1 = (int) Math.ceil(maxY / V), z0 = (int) Math.floor(minZ / V), z1 = (int) Math.ceil(maxZ / V);
        int nx = x1 - x0 + 1, ny = y1 - y0 + 1, nz = z1 - z0 + 1;
        int[][][] grid = new int[nx][ny][nz];
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < ny; j++)
                for (int k = 0; k < nz; k++)
                    grid[i][j][k] = shape.color((x0 + i + 0.5) * V, (y0 + j + 0.5) * V, (z0 + k + 0.5) * V);
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < ny; j++)
                for (int k = 0; k < nz; k++) {
                    int c = grid[i][j][k];
                    if (c == 0) continue;
                    int faces = 0;
                    for (int d = 0; d < 6; d++) {
                        int a = i + dirs[d][0], b = j + dirs[d][1], e = k + dirs[d][2];
                        boolean empty = a < 0 || b < 0 || e < 0 || a >= nx || b >= ny || e >= nz || grid[a][b][e] == 0;
                        if (empty) faces |= 1 << d;
                    }
                    if (faces == 0) continue;
                    int gx = x0 + i, gy = y0 + j, gz = z0 + k;
                    // координаты относительно точки вращения (в кубиках, с половинкой)
                    p.voxels.add(new Vox(gx, gy, gz, (c & 0xFF000000) == 0x01000000 ? c | 0xFF000000 : noise(c, gx, gy, gz), faces));
                }
        return p;
    }

    /** Тело и голова: спина и голова чёрные, брюшко и маска белые, глаза, клюв и щёчки. */
    private static Part bodyPart(boolean shut) {
        return voxelize(0, 0, 0, -0.5, 0.5, 0.0, 1.75, -0.45, 0.55, (x, y, z) -> {
            boolean torso = in(x, y, z, 0, 0.72, -0.02, 0.42, 0.66, 0.38);
            boolean head = in(x, y, z, 0, 1.42, 0.02, 0.3, 0.28, 0.29);
            boolean tail = in(x, y, z, 0, 0.14, -0.34, 0.12, 0.05, 0.12);
            boolean beak = z > 0.24 && in(x, y, z, 0, 1.36, 0.3, 0.07, 0.045, 0.13);
            if (beak) return y < 1.345 ? ORANGE_DARK : ORANGE;
            if (!torso && !head && !tail) return 0;
            if (head) {
                double ex = Math.abs(x);
                if (z > 0.12 && ex > 0.05 && ex < 0.16 && y > 1.4 && y < 1.53) { // глаз 2x2 кубика
                    if (shut) return y < 1.47 ? 0x0108080A : WHITE;
                    boolean glint = ex < 0.1 && y > 1.47;
                    return glint ? 0x01FFFFFF : 0x0108080A;
                }
                if (z > 0.1 && Math.abs(ex - 0.19) < 0.05 && Math.abs(y - 1.33) < 0.035) return CHEEK;
                if (in(x, y, z, 0, 1.39, 0.14, 0.27, 0.19, 0.21) && z > 0.12) return WHITE; // маска
                return y > 1.6 ? BLACK2 : BLACK;
            }
            if (torso && in(x, y, z, 0, 0.66, 0.14, 0.33, 0.55, 0.27) && z > 0.05) return WHITE; // брюшко
            return BLACK;
        });
    }

    private static void build() {
        if (bodyOpen != null) return;
        // тело и голова одним куском; два варианта - с открытыми и закрытыми глазами (моргание)
        bodyOpen = bodyPart(false);
        bodyShut = bodyPart(true);
        // ласты: вращаются у плеча
        rightFlipper = voxelize(0.36, 1.02, -0.02, 0.3, 0.48, 0.42, 1.08, -0.15, 0.12,
                (x, y, z) -> in(x, y, z, 0.39, 0.76, -0.02, 0.07, 0.3, 0.13) ? BLACK : 0);
        leftFlipper = voxelize(-0.36, 1.02, -0.02, -0.48, -0.3, 0.42, 1.08, -0.15, 0.12,
                (x, y, z) -> in(x, y, z, -0.39, 0.76, -0.02, 0.07, 0.3, 0.13) ? BLACK : 0);
        // лапки с пальцами
        rightFoot = voxelize(0.15, 0, 0, 0.02, 0.3, 0.0, 0.09, -0.1, 0.24, (x, y, z) ->
                in(x, y, z, 0.15, 0.03, 0.06, 0.1, 0.04, 0.16) ? (z > 0.16 ? ORANGE_DARK : ORANGE) : 0);
        leftFoot = voxelize(-0.15, 0, 0, -0.3, -0.02, 0.0, 0.09, -0.1, 0.24, (x, y, z) ->
                in(x, y, z, -0.15, 0.03, 0.06, 0.1, 0.04, 0.16) ? (z > 0.16 ? ORANGE_DARK : ORANGE) : 0);
    }

    /**
     * pos - ступни, forward - куда смотрит, height - рост в блоках, walk - фаза шага (радианы),
     * walkAmount 0..1, flap 0..1 - взмах ластами (удар), time - секунды, blink 0..1.
     */
    public static void draw(Vec3d pos, Vec3d forward, double height, double walk, double walkAmount, double flap,
                            double time, double blink) {
        build();
        double k = height / 1.8;
        double roll = Math.sin(walk) * 0.16 * walkAmount;
        double bob = Math.abs(Math.cos(walk)) * 0.05 * walkAmount * k;
        Quaternionf base = Shapes.look(forward);
        Quaternionf q = new Quaternionf(base).rotateZ((float) roll);
        Vec3d o = pos.add(0, bob, 0);

        Mesh.gloss = 0.15f;
        part(blink > 0.5 ? bodyShut : bodyOpen, o, q, new Quaternionf(), k);

        double idleFlap = Math.max(0, Math.sin(time * 0.9) - 0.85) * 4;
        for (int s = -1; s <= 1; s += 2) {
            double swing = Math.sin(walk + (s > 0 ? 0 : Math.PI)) * 0.25 * walkAmount;
            double out = 0.1 + flap * 1.1 + idleFlap * 0.5;
            Quaternionf rot = new Quaternionf().rotateZ((float) (s * out)).rotateX((float) (swing - flap * 0.6));
            part(s > 0 ? rightFlipper : leftFlipper, o, q, rot, k);
        }
        for (int s = -1; s <= 1; s += 2) {
            double step = Math.sin(walk + (s > 0 ? 0 : Math.PI)) * walkAmount;
            Vec3d at = pos.add(Shapes.dir(base, 0, Math.max(0, step) * 0.06 * k, step * 0.06 * k));
            part(s > 0 ? rightFoot : leftFoot, at, base, new Quaternionf().rotateY((float) (s * 0.15)), k);
        }
        Mesh.gloss = 0f;
    }

    /** Рисует видимые грани кубиков части: whole - поворот всего пингвина, local - поворот части у её точки вращения. */
    private static void part(Part p, Vec3d origin, Quaternionf whole, Quaternionf local, double k) {
        double h = V * k / 2;
        // углы граней куба (±1) для направлений +x, -x, +y, -y, +z, -z
        int[][][] face = {
                {{1, -1, -1}, {1, 1, -1}, {1, 1, 1}, {1, -1, 1}}, {{-1, -1, -1}, {-1, -1, 1}, {-1, 1, 1}, {-1, 1, -1}},
                {{-1, 1, -1}, {-1, 1, 1}, {1, 1, 1}, {1, 1, -1}}, {{-1, -1, -1}, {1, -1, -1}, {1, -1, 1}, {-1, -1, 1}},
                {{-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}}, {{-1, -1, -1}, {-1, 1, -1}, {1, 1, -1}, {1, -1, -1}}};
        Vec3d pivot = origin.add(dir(whole, p.px * k, p.py * k, p.pz * k));
        Quaternionf q = new Quaternionf(whole).mul(local);
        for (Vox v : p.voxels) {
            double cx = (v.x() + 0.5) * V * k - p.px * k, cy = (v.y() + 0.5) * V * k - p.py * k, cz = (v.z() + 0.5) * V * k - p.pz * k;
            Vec3d c = pivot.add(dir(q, cx, cy, cz));
            for (int d = 0; d < 6; d++) {
                if ((v.faces() & (1 << d)) == 0) continue;
                Vec3d[] pts = new Vec3d[4];
                for (int i = 0; i < 4; i++) pts[i] = c.add(dir(q, face[d][i][0] * h, face[d][i][1] * h, face[d][i][2] * h));
                Mesh.shaded(pts[0], pts[1], pts[2], pts[3], v.color(), c);
            }
        }
    }

    private static Vec3d dir(Quaternionf q, double x, double y, double z) {
        Vector3f v = q.transform(new Vector3f((float) x, (float) y, (float) z));
        return new Vec3d(v.x, v.y, v.z);
    }
}
