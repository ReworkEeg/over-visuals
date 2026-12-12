package dev.overvisuals.model;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Модель Blockbench (.bbmodel, формат "free" или Figura): кости, кубы с UV по граням, текстуры и анимации.
 * Здесь только математика: из модели и времени анимаций получаются текстурированные четырёхугольники.
 */
public final class BBModel {
    public final String name;
    public final List<byte[]> textures = new ArrayList<>(); // PNG каждой текстуры
    public final List<int[]> textureSize = new ArrayList<>();
    final List<Bone> roots = new ArrayList<>();
    final Map<String, Bone> bones = new HashMap<>();
    public final Map<String, Anim> anims = new HashMap<>();
    final double resW, resH;
    public double minY = 0, maxY = 32;
    /**
     * Плавный режим (эффекты New Anims): линейные ключи идут по гладкой кривой без рывков на ключах,
     * мгновенные (step) появления кусочков заменяются коротким "выпрыгиванием" с лёгким перелётом,
     * а исчезновения - мягким сжатием. Масштаб никогда не уходит в минус.
     */
    public boolean smooth;

    static final class Cube {
        double[] from, to, origin, rotation;
        double inflate;
        final Face[] faces = new Face[6]; // north, east, south, west, up, down
    }

    static final class Face {
        double u1, v1, u2, v2;
        int rotation, texture;
    }

    static final class Bone {
        String name, uuid;
        double[] origin, rotation;
        boolean visible = true;
        final List<Cube> cubes = new ArrayList<>();
        final List<Bone> children = new ArrayList<>();
    }

    static final class Key {
        double time;
        double[] value;
        String interp;
    }

    public static final class Anim {
        public final String name;
        public final double length;
        public final String loop;
        final Map<String, List<Key>> rot = new HashMap<>(), pos = new HashMap<>(), scale = new HashMap<>();

        Anim(String name, double length, String loop) {
            this.name = name;
            this.length = length;
            this.loop = loop;
        }
    }

    /** Получатель четырёхугольника: 4 вершины (x,y,z), их UV (0..1), нормаль и номер текстуры. */
    public interface QuadSink {
        void quad(float[] xyz, float[] uv, float nx, float ny, float nz, int texture);
    }

    // ---------------- загрузка ----------------
    public BBModel(String name, String json) {
        this.name = name;
        Map<String, Object> root = MiniJson.obj(MiniJson.parse(json));
        Map<String, Object> res = MiniJson.obj(root.get("resolution"));
        resW = MiniJson.num(res.get("width"), 16);
        resH = MiniJson.num(res.get("height"), 16);

        for (Object t : MiniJson.arr(root.get("textures"))) {
            Map<String, Object> tex = MiniJson.obj(t);
            String src = MiniJson.str(tex.get("source"), "");
            int comma = src.indexOf(',');
            byte[] png = comma >= 0 ? Base64.getDecoder().decode(src.substring(comma + 1)) : new byte[0];
            textures.add(png);
            textureSize.add(new int[]{(int) MiniJson.num(tex.get("uv_width"), MiniJson.num(tex.get("width"), resW)),
                    (int) MiniJson.num(tex.get("uv_height"), MiniJson.num(tex.get("height"), resH))});
        }

        Map<String, Cube> cubes = new HashMap<>();
        for (Object e : MiniJson.arr(root.get("elements"))) {
            Map<String, Object> el = MiniJson.obj(e);
            if (!"cube".equals(MiniJson.str(el.get("type"), "cube"))) continue;
            if (Boolean.FALSE.equals(el.get("visibility"))) continue;
            Cube c = new Cube();
            c.from = MiniJson.vec(el.get("from"), 0);
            c.to = MiniJson.vec(el.get("to"), 0);
            c.origin = MiniJson.vec(el.get("origin"), 0);
            c.rotation = MiniJson.vec(el.get("rotation"), 0);
            c.inflate = MiniJson.num(el.get("inflate"), 0);
            Map<String, Object> faces = MiniJson.obj(el.get("faces"));
            String[] dirs = {"north", "east", "south", "west", "up", "down"};
            for (int k = 0; k < 6; k++) {
                Map<String, Object> f = MiniJson.obj(faces.get(dirs[k]));
                if (f.isEmpty() || f.get("texture") == null) continue;
                List<Object> uv = MiniJson.arr(f.get("uv"));
                if (uv.size() < 4) continue;
                Face face = new Face();
                face.u1 = MiniJson.num(uv.get(0), 0);
                face.v1 = MiniJson.num(uv.get(1), 0);
                face.u2 = MiniJson.num(uv.get(2), 0);
                face.v2 = MiniJson.num(uv.get(3), 0);
                face.rotation = (int) MiniJson.num(f.get("rotation"), 0);
                face.texture = (int) MiniJson.num(f.get("texture"), 0);
                c.faces[k] = face;
            }
            cubes.put(MiniJson.str(el.get("uuid"), ""), c);
            minY = Math.min(minY, c.from[1]);
            maxY = Math.max(maxY, c.to[1]);
        }

        Bone top = new Bone();
        top.name = "root";
        top.origin = new double[3];
        top.rotation = new double[3];
        for (Object o : MiniJson.arr(root.get("outliner"))) add(top, o, cubes);
        roots.add(top);

        for (Object a : MiniJson.arr(root.get("animations"))) {
            Map<String, Object> an = MiniJson.obj(a);
            Anim anim = new Anim(MiniJson.str(an.get("name"), "anim"), MiniJson.num(an.get("length"), 1),
                    MiniJson.str(an.get("loop"), "once"));
            for (Map.Entry<String, Object> en : MiniJson.obj(an.get("animators")).entrySet()) {
                for (Object k : MiniJson.arr(MiniJson.obj(en.getValue()).get("keyframes"))) {
                    Map<String, Object> kf = MiniJson.obj(k);
                    Key key = new Key();
                    key.time = MiniJson.num(kf.get("time"), 0);
                    key.interp = MiniJson.str(kf.get("interpolation"), "linear");
                    Map<String, Object> dp = MiniJson.obj(MiniJson.arr(kf.get("data_points")).isEmpty() ? null
                            : MiniJson.arr(kf.get("data_points")).get(0));
                    key.value = new double[]{MiniJson.num(dp.get("x"), 0), MiniJson.num(dp.get("y"), 0), MiniJson.num(dp.get("z"), 0)};
                    String ch = MiniJson.str(kf.get("channel"), "");
                    Map<String, List<Key>> target = ch.equals("rotation") ? anim.rot : ch.equals("position") ? anim.pos
                            : ch.equals("scale") ? anim.scale : null;
                    if (target != null) target.computeIfAbsent(en.getKey(), x -> new ArrayList<>()).add(key);
                }
            }
            for (Map<String, List<Key>> m : List.of(anim.rot, anim.pos, anim.scale))
                for (List<Key> l : m.values()) l.sort((x, y) -> Double.compare(x.time, y.time));
            anims.put(anim.name.toLowerCase(), anim);
        }
    }

    private void add(Bone parent, Object node, Map<String, Cube> cubes) {
        if (node instanceof String uuid) {
            Cube c = cubes.get(uuid);
            if (c != null) parent.cubes.add(c);
            return;
        }
        Map<String, Object> g = MiniJson.obj(node);
        if (g.isEmpty()) return;
        Bone b = new Bone();
        b.name = MiniJson.str(g.get("name"), "");
        b.uuid = MiniJson.str(g.get("uuid"), "");
        b.origin = MiniJson.vec(g.get("origin"), 0);
        b.rotation = MiniJson.vec(g.get("rotation"), 0);
        b.visible = !Boolean.FALSE.equals(g.get("visibility"));
        bones.put(b.uuid, b);
        parent.children.add(b);
        for (Object c : MiniJson.arr(g.get("children"))) add(b, c, cubes);
    }

    // ---------------- анимации ----------------
    /** Текущее смещение кости: rx, ry, rz (градусы), px, py, pz (пиксели), sx, sy, sz. */
    private double[] sample(Anim a, String bone, double t, double weight, double[] out) {
        add(a.rot.get(bone), t, weight, out, 0, 0, false);
        add(a.pos.get(bone), t, weight, out, 3, 0, false);
        add(a.scale.get(bone), t, weight, out, 6, 1, true);
        return out;
    }

    private void add(List<Key> keys, double t, double w, double[] out, int at, double rest, boolean scale) {
        if (keys == null || keys.isEmpty()) return;
        double[] v = interpolate(keys, t, smooth, scale);
        for (int k = 0; k < 3; k++) out[at + k] += (v[k] - rest) * w;
    }

    private static double[] interpolate(List<Key> keys, double t, boolean smooth, boolean scale) {
        if (t <= keys.get(0).time) return keys.get(0).value;
        Key last = keys.get(keys.size() - 1);
        if (t >= last.time) return last.value;
        int i = 0;
        while (i + 1 < keys.size() && keys.get(i + 1).time < t) i++;
        Key a = keys.get(i), b = keys.get(i + 1);
        double span = Math.max(1e-6, b.time - a.time);
        double k = (t - a.time) / span;
        double[] r = new double[3];
        if ("step".equals(a.interp)) {
            if (!smooth || !scale) return a.value;
            // вместо мгновенного щелчка - короткий переход прямо перед ключом
            double win = Math.min(0.14, span * 0.5), from = b.time - win;
            if (t < from) return a.value;
            double u = (t - from) / win;
            for (int c = 0; c < 3; c++) {
                double e = b.value[c] > a.value[c] ? easeOutBack(u) : easeInBack(u);
                r[c] = Math.max(0, a.value[c] + (b.value[c] - a.value[c]) * e);
            }
            return r;
        }
        if ("catmullrom".equals(a.interp) || "catmullrom".equals(b.interp)) {
            double[] p0 = keys.get(Math.max(0, i - 1)).value, p3 = keys.get(Math.min(keys.size() - 1, i + 2)).value;
            double k2 = k * k, k3 = k2 * k;
            for (int c = 0; c < 3; c++) {
                r[c] = 0.5 * (2 * a.value[c] + (-p0[c] + b.value[c]) * k + (2 * p0[c] - 5 * a.value[c] + 4 * b.value[c] - p3[c]) * k2
                        + (-p0[c] + 3 * a.value[c] - 3 * b.value[c] + p3[c]) * k3);
                if (smooth && scale) r[c] = Math.max(0, r[c]);
            }
        } else if (smooth) {
            // монотонная кубическая кривая (PCHIP): гладко проходит через ключи и не перелетает их
            double k2 = k * k, k3 = k2 * k;
            double h00 = 2 * k3 - 3 * k2 + 1, h10 = k3 - 2 * k2 + k, h01 = -2 * k3 + 3 * k2, h11 = k3 - k2;
            for (int c = 0; c < 3; c++) {
                double ma = tangent(keys, i, c), mb = tangent(keys, i + 1, c);
                r[c] = h00 * a.value[c] + h10 * span * ma + h01 * b.value[c] + h11 * span * mb;
                if (scale) r[c] = Math.max(0, r[c]);
            }
        } else {
            for (int c = 0; c < 3; c++) r[c] = a.value[c] + (b.value[c] - a.value[c]) * k;
        }
        return r;
    }

    /** Наклон кривой в ключе j (Fritsch-Butland): 0 на краях и на пиках, чтобы движение мягко тормозило. */
    private static double tangent(List<Key> keys, int j, int c) {
        if (j <= 0 || j >= keys.size() - 1) return 0;
        Key p = keys.get(j - 1), q = keys.get(j), n = keys.get(j + 1);
        if ("step".equals(p.interp)) return 0;
        double h0 = Math.max(1e-6, q.time - p.time), h1 = Math.max(1e-6, n.time - q.time);
        double d0 = (q.value[c] - p.value[c]) / h0, d1 = (n.value[c] - q.value[c]) / h1;
        if (d0 * d1 <= 0) return 0;
        return 3 * (h0 + h1) / ((2 * h1 + h0) / d0 + (h1 + 2 * h0) / d1);
    }

    /** Появление с лёгким перелётом за 1 и возвратом. */
    private static double easeOutBack(double u) {
        double c1 = 1.4, c3 = c1 + 1, v = u - 1;
        return 1 + c3 * v * v * v + c1 * v * v;
    }

    /** Исчезновение: кусочек чуть набухает и быстро схлопывается. */
    private static double easeInBack(double u) {
        double c1 = 1.2;
        return u * u * ((c1 + 1) * u - c1);
    }

    /** Время внутри анимации с учётом повтора. */
    public static double localTime(Anim a, double t) {
        if (a == null || a.length <= 0) return 0;
        return "loop".equals(a.loop) ? t % a.length : Math.min(t, a.length);
    }

    /** Активная анимация с весом и временем. */
    public record Play(String name, double time, double weight) { }

    // ---------------- построение ----------------
    /**
     * Строит модель: world - матрица "пиксели модели -> мир" (масштаб, поворот и позиция).
     * Модель Blockbench смотрит в -Z, поэтому снаружи её поворачивают на 180°.
     */
    public void build(Matrix4f world, List<Play> plays, QuadSink sink) {
        build(world, plays, sink, null);
    }

    /** Подменяет матрицу родителя для группы по имени (привязка к голове, рукам и т.д.); null - оставить как есть. */
    public interface Anchor {
        Matrix4f at(String bone, Matrix4f parent);
    }

    /** Имена всех групп модели (в нижнем регистре). */
    public java.util.Set<String> groupNames() {
        java.util.Set<String> out = new java.util.HashSet<>();
        java.util.ArrayDeque<Bone> q = new java.util.ArrayDeque<>(roots);
        while (!q.isEmpty()) {
            Bone b = q.poll();
            if (b.name != null) out.add(b.name.toLowerCase(java.util.Locale.ROOT));
            q.addAll(b.children);
        }
        return out;
    }

    /** Скрывает группы по предикату имени (камера, интерфейс фигуры и т.п.). */
    public void hide(java.util.function.Predicate<String> p) {
        java.util.ArrayDeque<Bone> q = new java.util.ArrayDeque<>(roots);
        while (!q.isEmpty()) {
            Bone b = q.poll();
            if (b.name != null && p.test(b.name)) b.visible = false;
            q.addAll(b.children);
        }
    }

    private Anchor anchor;

    /** Точка поворота группы по имени (без учёта регистра) или null. */
    public double[] origin(String name) {
        java.util.ArrayDeque<Bone> q = new java.util.ArrayDeque<>(roots);
        while (!q.isEmpty()) {
            Bone b = q.poll();
            if (b.name != null && b.name.equalsIgnoreCase(name)) return b.origin;
            q.addAll(b.children);
        }
        return null;
    }

    public void build(Matrix4f world, List<Play> plays, QuadSink sink, Anchor anchor) {
        this.anchor = anchor;
        for (Bone b : roots) bone(b, new Matrix4f(world), plays, sink);
        this.anchor = null;
    }

    private void bone(Bone b, Matrix4f parent, List<Play> plays, QuadSink sink) {
        if (!b.visible) return;
        if (anchor != null && b.name != null) {
            Matrix4f a = anchor.at(b.name, parent);
            if (a != null) parent = a;
        }
        double[] off = {0, 0, 0, 0, 0, 0, 1, 1, 1};
        if (b.uuid != null) {
            for (Play p : plays) {
                Anim a = anims.get(p.name());
                if (a != null && p.weight() > 0) sample(a, b.uuid, localTime(a, p.time()), p.weight(), off);
            }
        }
        // как в Blockbench: позиция x инвертирована, повороты x и y анимации вычитаются
        Matrix4f m = new Matrix4f(parent)
                .translate((float) (b.origin[0] - off[3]), (float) (b.origin[1] + off[4]), (float) (b.origin[2] + off[5]))
                .rotateZ((float) Math.toRadians(b.rotation[2] + off[2]))
                .rotateY((float) Math.toRadians(b.rotation[1] - off[1]))
                .rotateX((float) Math.toRadians(b.rotation[0] - off[0]))
                .scale((float) off[6], (float) off[7], (float) off[8])
                .translate((float) -b.origin[0], (float) -b.origin[1], (float) -b.origin[2]);
        for (Cube c : b.cubes) cube(c, m, sink);
        for (Bone ch : b.children) bone(ch, m, plays, sink);
    }

    private void cube(Cube c, Matrix4f bone, QuadSink sink) {
        Matrix4f m = new Matrix4f(bone)
                .translate((float) c.origin[0], (float) c.origin[1], (float) c.origin[2])
                .rotateZ((float) Math.toRadians(c.rotation[2]))
                .rotateY((float) Math.toRadians(c.rotation[1]))
                .rotateX((float) Math.toRadians(c.rotation[0]))
                .translate((float) -c.origin[0], (float) -c.origin[1], (float) -c.origin[2]);
        double x1 = Math.min(c.from[0], c.to[0]) - c.inflate, y1 = Math.min(c.from[1], c.to[1]) - c.inflate,
                z1 = Math.min(c.from[2], c.to[2]) - c.inflate;
        double x2 = Math.max(c.from[0], c.to[0]) + c.inflate, y2 = Math.max(c.from[1], c.to[1]) + c.inflate,
                z2 = Math.max(c.from[2], c.to[2]) + c.inflate;
        // углы граней: верх-лево, верх-право, низ-право, низ-лево (как смотрит текстура)
        double[][][] corners = {
                {{x2, y2, z1}, {x1, y2, z1}, {x1, y1, z1}, {x2, y1, z1}}, // north (-Z)
                {{x2, y2, z2}, {x2, y2, z1}, {x2, y1, z1}, {x2, y1, z2}}, // east (+X)
                {{x1, y2, z2}, {x2, y2, z2}, {x2, y1, z2}, {x1, y1, z2}}, // south (+Z)
                {{x1, y2, z1}, {x1, y2, z2}, {x1, y1, z2}, {x1, y1, z1}}, // west (-X)
                {{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}}, // up
                {{x1, y1, z2}, {x2, y1, z2}, {x2, y1, z1}, {x1, y1, z1}}, // down
        };
        double[][] normals = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        for (int k = 0; k < 6; k++) {
            Face f = c.faces[k];
            if (f == null) continue;
            int[] ts = f.texture < textureSize.size() ? textureSize.get(f.texture) : new int[]{(int) resW, (int) resH};
            double tw = ts[0], th = ts[1];
            float[][] uv = {{(float) (f.u1 / tw), (float) (f.v1 / th)}, {(float) (f.u2 / tw), (float) (f.v1 / th)},
                    {(float) (f.u2 / tw), (float) (f.v2 / th)}, {(float) (f.u1 / tw), (float) (f.v2 / th)}};
            int steps = Math.floorMod(f.rotation / 90, 4);
            float[] xyz = new float[12], uvs = new float[8];
            for (int v = 0; v < 4; v++) {
                Vector4f p = m.transform(new Vector4f((float) corners[k][v][0], (float) corners[k][v][1], (float) corners[k][v][2], 1));
                xyz[v * 3] = p.x;
                xyz[v * 3 + 1] = p.y;
                xyz[v * 3 + 2] = p.z;
                float[] t = uv[(v + 4 - steps) % 4];
                uvs[v * 2] = t[0];
                uvs[v * 2 + 1] = t[1];
            }
            Vector3f n = m.transformDirection(new Vector3f((float) normals[k][0], (float) normals[k][1], (float) normals[k][2])).normalize();
            sink.quad(xyz, uvs, n.x, n.y, n.z, f.texture);
        }
    }
}
