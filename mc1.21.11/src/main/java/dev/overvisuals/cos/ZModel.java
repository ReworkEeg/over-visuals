package dev.overvisuals.cos;

import dev.overvisuals.model.MiniJson;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Модель косметики Zenith: кости в системе Java-моделей Minecraft (пиксели, Y вниз), кубы с UV на каждую грань,
 * анимации (клипы с ключами поворота, сдвига и масштаба), частицы, настройки питомца, оружия и персонажа.
 * Корневые кости с "anchor" (HEAD, BODY, RIGHT_ARM...) крепятся к частям модели игрока.
 */
public final class ZModel {
    public final String id;
    public final int texW, texH;
    public final Identifier texture;
    public final List<Bone> bones = new ArrayList<>();
    public final Map<String, Clip> clips = new HashMap<>();
    public final List<Map<String, Object>> effects = new ArrayList<>();
    public final Map<String, Object> pet, weapon, skin;
    public final List<String> hides = new ArrayList<>();
    /** Точки-локаторы (пиксели Java-модели, абсолютные): камера, руки, хват от третьего лица. */
    public final Map<String, float[]> locators = new HashMap<>();

    public static final class Bone {
        public String name, anchor;
        public int parent = -1;
        float[] pivot, rot;
        String driver;
        double[] driverArgs;
        final List<Cube> cubes = new ArrayList<>();
        final List<Bone> children = new ArrayList<>();
    }

    static final class Cube {
        float[] from, size, origin, rot;
        float inflate;
        boolean glow, translucent;
        final float[][] faces = new float[6][]; // north, east, south, west, up, down: u1 v1 u2 v2 (пиксели)
    }

    public static final class Clip {
        public final double length;
        public final boolean loop;
        final Map<String, float[][][]> bones = new HashMap<>(); // кость -> [rotation, position, scale] -> ключи [t,x,y,z]
        final Map<String, Boolean> linear = new HashMap<>();
        /** Звуки клипа: [время (Double), имя (String)]. */
        public final List<Object[]> sounds = new ArrayList<>();

        Clip(double length, boolean loop) {
            this.length = length;
            this.loop = loop;
        }
    }

    /** Что сейчас проигрывается: клип, время в секундах, вес (для плавного перехода между клипами). */
    public record Play(String clip, double time, float weight) { }

    /** Состояние для "водителей" костей: время, шаг ног, скорость, развевание плаща. */
    public static final class Drive {
        public double time, limbPos, limbAmount, speed, capeLift, capeSway;
    }

    /** Ставит матрицу части тела (HEAD, BODY, RIGHT_ARM...) для корневых костей с привязкой. */
    public interface Anchors {
        void apply(String anchor, MatrixStack m);
    }

    /** Получает положение кости (в координатах матрицы) - для частиц. */
    public interface BoneSpot {
        void spot(String bone, Matrix4f m);
    }

    public ZModel(String id, String json, Identifier texture) {
        this.id = id;
        this.texture = texture;
        Map<String, Object> root = MiniJson.obj(MiniJson.parse(json));
        double[] ts = MiniJson.vec(MiniJson.obj(root.get("texture")).get("size"), 64);
        texW = (int) ts[0];
        texH = ts.length > 1 ? (int) ts[1] : (int) ts[0];
        Map<String, Integer> byName = new HashMap<>();
        for (Object o : MiniJson.arr(root.get("bones"))) {
            Map<String, Object> b = MiniJson.obj(o);
            Bone bone = new Bone();
            bone.name = MiniJson.str(b.get("name"), "");
            bone.pivot = f3(b.get("pivot"));
            bone.rot = f3(b.get("rotation"));
            bone.anchor = b.get("anchor") instanceof String s ? s : null;
            Map<String, Object> drv = MiniJson.obj(b.get("driver"));
            if (!drv.isEmpty()) {
                bone.driver = MiniJson.str(drv.get("type"), "");
                List<Object> args = MiniJson.arr(drv.get("args"));
                bone.driverArgs = new double[args.size()];
                for (int i = 0; i < args.size(); i++) bone.driverArgs[i] = MiniJson.num(args.get(i), 0);
            }
            String parent = b.get("parent") instanceof String s ? s : null;
            if (parent != null && byName.containsKey(parent)) bone.parent = byName.get(parent);
            for (Object c : MiniJson.arr(b.get("cubes"))) {
                Map<String, Object> cm = MiniJson.obj(c);
                Cube cube = new Cube();
                cube.from = f3(cm.get("from"));
                cube.size = f3(cm.get("size"));
                cube.origin = cm.containsKey("origin") ? f3(cm.get("origin")) : null;
                cube.rot = cm.containsKey("rotation") ? f3(cm.get("rotation")) : null;
                cube.inflate = (float) MiniJson.num(cm.get("inflate"), 0);
                cube.glow = Boolean.TRUE.equals(cm.get("glow"));
                cube.translucent = Boolean.TRUE.equals(cm.get("translucent")) || Boolean.TRUE.equals(cm.get("glass"));
                Map<String, Object> faces = MiniJson.obj(cm.get("faces"));
                String[] dirs = {"north", "east", "south", "west", "up", "down"};
                for (int k = 0; k < 6; k++) {
                    List<Object> uv = MiniJson.arr(faces.get(dirs[k]));
                    if (uv.size() >= 4) cube.faces[k] = new float[]{(float) MiniJson.num(uv.get(0), 0), (float) MiniJson.num(uv.get(1), 0),
                            (float) MiniJson.num(uv.get(2), 0), (float) MiniJson.num(uv.get(3), 0)};
                }
                bone.cubes.add(cube);
            }
            byName.put(bone.name, bones.size());
            bones.add(bone);
        }
        // родитель мог идти позже ребёнка - связываем по второму проходу
        List<Object> raw = MiniJson.arr(root.get("bones"));
        for (int i = 0; i < bones.size(); i++) {
            String parent = MiniJson.obj(raw.get(i)).get("parent") instanceof String s ? s : null;
            if (parent != null && byName.containsKey(parent)) bones.get(i).parent = byName.get(parent);
            if (bones.get(i).parent >= 0) bones.get(bones.get(i).parent).children.add(bones.get(i));
        }
        for (Map.Entry<String, Object> e : MiniJson.obj(root.get("clips")).entrySet()) {
            Map<String, Object> c = MiniJson.obj(e.getValue());
            Clip clip = new Clip(MiniJson.num(c.get("length"), 1), !Boolean.FALSE.equals(c.get("loop")));
            for (Map.Entry<String, Object> be : MiniJson.obj(c.get("bones")).entrySet()) {
                Map<String, Object> ch = MiniJson.obj(be.getValue());
                float[][][] k = {keys(ch.get("rotation")), keys(ch.get("position")), keys(ch.get("scale"))};
                clip.bones.put(be.getKey(), k);
                if (Boolean.TRUE.equals(ch.get("linear"))) clip.linear.put(be.getKey(), true);
            }
            for (Object so : MiniJson.arr(c.get("sounds"))) {
                List<Object> sv = MiniJson.arr(so);
                if (sv.size() >= 2) clip.sounds.add(new Object[]{MiniJson.num(sv.get(0), 0), MiniJson.str(sv.get(1), "")});
            }
            clips.put(e.getKey(), clip);
        }
        for (Map.Entry<String, Object> e : MiniJson.obj(root.get("locators")).entrySet()) locators.put(e.getKey(), f3(e.getValue()));
        for (Object o : MiniJson.arr(root.get("effects"))) effects.add(MiniJson.obj(o));
        pet = MiniJson.obj(root.get("pet"));
        weapon = MiniJson.obj(root.get("weapon"));
        skin = MiniJson.obj(root.get("skin"));
        for (Object o : MiniJson.arr(root.get("hides"))) if (o instanceof String s) hides.add(s);
    }

    private static float[] f3(Object o) {
        double[] d = MiniJson.vec(o, 0);
        return new float[]{(float) (d.length > 0 ? d[0] : 0), (float) (d.length > 1 ? d[1] : 0), (float) (d.length > 2 ? d[2] : 0)};
    }

    private static float[][] keys(Object o) {
        List<Object> l = MiniJson.arr(o);
        if (l.isEmpty()) return null;
        float[][] k = new float[l.size()][];
        for (int i = 0; i < l.size(); i++) {
            List<Object> v = MiniJson.arr(l.get(i));
            k[i] = new float[]{(float) MiniJson.num(v.size() > 0 ? v.get(0) : 0, 0), (float) MiniJson.num(v.size() > 1 ? v.get(1) : 0, 0),
                    (float) MiniJson.num(v.size() > 2 ? v.get(2) : 0, 0), (float) MiniJson.num(v.size() > 3 ? v.get(3) : 0, 0)};
        }
        return k;
    }

    public Clip clip(String name) { return clips.get(name); }

    /** Примерные габариты в покое (пиксели Java-модели, без поворотов): minX minY minZ maxX maxY maxZ. */
    public float[] bounds() {
        float[] b = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        for (Bone r : bones) if (r.parent < 0) {
            float[] base = switch (r.anchor == null ? "" : r.anchor) {
                case "RIGHT_ARM" -> new float[]{-5, 2, 0};
                case "LEFT_ARM" -> new float[]{5, 2, 0};
                case "RIGHT_LEG" -> new float[]{-1.9f, 12, 0};
                case "LEFT_LEG" -> new float[]{1.9f, 12, 0};
                default -> new float[]{0, 0, 0};
            };
            bounds(r, base, b);
        }
        if (b[0] > b[3]) return new float[]{-8, -8, -8, 8, 8, 8};
        return b;
    }

    /** Смещение верхней части модели (Y вниз) от нижней по X - в какую сторону смотрит лезвие топора и т.п. */
    public double headX() {
        List<float[]> pts = new ArrayList<>();
        for (Bone r : bones) if (r.parent < 0) centers(r, new float[]{0, 0, 0}, pts);
        if (pts.isEmpty()) return 0;
        double y0 = 1e9, y1 = -1e9;
        for (float[] p : pts) {
            y0 = Math.min(y0, p[1]);
            y1 = Math.max(y1, p[1]);
        }
        double h = y1 - y0, tx = 0, tw = 0, bx = 0, bw = 0;
        for (float[] p : pts) {
            if (p[1] < y0 + h * 0.3) { tx += p[0] * p[3]; tw += p[3]; }
            else if (p[1] > y0 + h * 0.55) { bx += p[0] * p[3]; bw += p[3]; }
        }
        return tw == 0 || bw == 0 ? 0 : tx / tw - bx / bw;
    }

    private static void centers(Bone bone, float[] at, List<float[]> out) {
        float[] p = {at[0] + bone.pivot[0], at[1] + bone.pivot[1], at[2] + bone.pivot[2]};
        for (Cube c : bone.cubes) {
            float v = Math.max(0.05f, c.size[0]) * Math.max(0.05f, c.size[1]) * Math.max(0.05f, c.size[2]);
            out.add(new float[]{p[0] + c.from[0] + c.size[0] / 2, p[1] + c.from[1] + c.size[1] / 2, p[2] + c.from[2] + c.size[2] / 2, v});
        }
        for (Bone ch : bone.children) centers(ch, p, out);
    }

    private static void bounds(Bone bone, float[] at, float[] b) {
        float[] p = {at[0] + bone.pivot[0], at[1] + bone.pivot[1], at[2] + bone.pivot[2]};
        for (Cube c : bone.cubes) for (int k = 0; k < 3; k++) {
            b[k] = Math.min(b[k], p[k] + c.from[k]);
            b[k + 3] = Math.max(b[k + 3], p[k] + c.from[k] + c.size[k]);
        }
        for (Bone ch : bone.children) bounds(ch, p, b);
    }

    public boolean has(String clip) { return clips.containsKey(clip); }

    public double length(String clip) {
        Clip c = clips.get(clip);
        return c == null ? 0 : c.length;
    }

    // ---------------- анимация ----------------
    private static float[] sample(float[][] keys, double t, boolean linear) {
        if (keys == null) return null;
        if (keys.length == 1 || t <= keys[0][0]) return new float[]{keys[0][1], keys[0][2], keys[0][3]};
        int n = keys.length;
        if (t >= keys[n - 1][0]) return new float[]{keys[n - 1][1], keys[n - 1][2], keys[n - 1][3]};
        int i = 0;
        while (i + 2 < n && keys[i + 1][0] < t) i++;
        float[] a = keys[i], b = keys[i + 1];
        float k = (float) ((t - a[0]) / Math.max(1e-6, b[0] - a[0]));
        float[] r = new float[3];
        if (linear) {
            for (int c = 0; c < 3; c++) r[c] = a[c + 1] + (b[c + 1] - a[c + 1]) * k;
            return r;
        }
        float[] p0 = keys[Math.max(0, i - 1)], p3 = keys[Math.min(n - 1, i + 2)];
        float k2 = k * k, k3 = k2 * k;
        for (int c = 0; c < 3; c++) {
            float x0 = p0[c + 1], x1 = a[c + 1], x2 = b[c + 1], x3 = p3[c + 1];
            r[c] = 0.5f * (2 * x1 + (-x0 + x2) * k + (2 * x0 - 5 * x1 + 4 * x2 - x3) * k2 + (-x0 + 3 * x1 - 3 * x2 + x3) * k3);
        }
        return r;
    }

    /** Смещения кости от клипов: rx ry rz (градусы), px py pz (пиксели), sx sy sz. */
    private float[] offsets(String bone, List<Play> plays) {
        float[] o = {0, 0, 0, 0, 0, 0, 1, 1, 1};
        if (plays == null) return o;
        for (Play p : plays) {
            Clip c = clips.get(p.clip());
            if (c == null || p.weight() <= 0) continue;
            float[][][] ch = c.bones.get(bone);
            if (ch == null) continue;
            double t = c.loop && c.length > 0 ? p.time() % c.length : Math.min(p.time(), c.length);
            boolean lin = c.linear.containsKey(bone);
            float[] r = sample(ch[0], t, lin), q = sample(ch[1], t, lin), s = sample(ch[2], t, lin);
            for (int k = 0; k < 3; k++) {
                if (r != null) o[k] += r[k] * p.weight();
                if (q != null) o[3 + k] += q[k] * p.weight();
                if (s != null) o[6 + k] += (s[k] - 1) * p.weight();
            }
        }
        return o;
    }

    /** Повороты от "водителей": ноги питомца, стрелки часов, ткань плаща, пружинки. Градусы. */
    private static float[] drive(Bone b, Drive d) {
        if (b.driver == null || d == null) return null;
        double a0 = b.driverArgs.length > 0 ? b.driverArgs[0] : 1;
        switch (b.driver) {
            case "legs_front", "legs_back" -> {
                double sign = b.driver.equals("legs_front") ? 1 : -1;
                if (b.name.endsWith("r") || b.name.contains("_r") || b.name.contains("right")) sign = -sign;
                return new float[]{(float) (Math.sin(d.limbPos * 0.6662) * 40 * d.limbAmount * a0 * sign), 0, 0};
            }
            case "clock" -> {
                java.time.LocalTime now = java.time.LocalTime.now();
                double frac = switch ((int) a0) {
                    case 0 -> (now.getHour() % 12 + now.getMinute() / 60.0) / 12.0;
                    case 1 -> (now.getMinute() + now.getSecond() / 60.0) / 60.0;
                    default -> (now.getSecond() + now.getNano() / 1e9) / 60.0;
                };
                return new float[]{(float) (frac * 360), 0, 0};
            }
            case "cloth" -> {
                double stiff = a0, phase = b.driverArgs.length > 3 ? b.driverArgs[3] : 0;
                double wave = Math.sin(d.time * 2.4 - phase * 3) * (6 + d.speed * 30) * (1 - stiff * 0.5);
                return new float[]{(float) (d.capeLift * 70 * (0.4 + phase) + wave), 0, (float) (d.capeSway * 20 * phase)};
            }
            case "cape" -> {
                return new float[]{(float) (d.capeLift * 80 * a0 + Math.sin(d.time * 2) * 3), 0, (float) (d.capeSway * 15 * a0)};
            }
            case "spring" -> {
                double amp = a0 * 0.15;
                return new float[]{(float) (Math.sin(d.time * 3.1) * amp * (0.3 + d.speed * 4)), 0, (float) (Math.cos(d.time * 2.3) * amp * 0.5)};
            }
            default -> {
                return null;
            }
        }
    }

    // ---------------- отрисовка ----------------
    /**
     * Рисует модель. Корневые кости с привязкой ставятся через anchors (если null - как есть, от текущей матрицы);
     * only - рисовать только корни с этой привязкой (null - все).
     */
    /** Есть ли корневые кости, привязанные к частям тела. */
    public boolean anchored() {
        for (Bone b : bones) if (b.parent < 0 && b.anchor != null) return true;
        return false;
    }

    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, int color, List<Play> plays, Drive drive,
                       Anchors anchors, BoneSpot spots) {
        for (Bone b : bones) {
            if (b.parent >= 0) continue;
            m.push();
            if (b.anchor != null && anchors != null) anchors.apply(b.anchor, m);
            bone(b, m, vcp, light, overlay, color, plays, drive, spots);
            m.pop();
        }
    }

    private void bone(Bone b, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, int color, List<Play> plays,
                      Drive drive, BoneSpot spots) {
        float[] o = offsets(b.name, plays);
        float[] dr = drive(b, drive);
        m.push();
        m.translate((b.pivot[0] + o[3]) / 16f, (b.pivot[1] + o[4]) / 16f, (b.pivot[2] + o[5]) / 16f);
        float rx = b.rot[0] + o[0] + (dr != null ? dr[0] : 0), ry = b.rot[1] + o[1] + (dr != null ? dr[1] : 0),
                rz = b.rot[2] + o[2] + (dr != null ? dr[2] : 0);
        if (rx != 0 || ry != 0 || rz != 0)
            m.multiply(new Quaternionf().rotationZYX((float) Math.toRadians(rz), (float) Math.toRadians(ry), (float) Math.toRadians(rx)));
        if (o[6] != 1 || o[7] != 1 || o[8] != 1) m.scale(o[6], o[7], o[8]);
        if (spots != null) spots.spot(b.name, new Matrix4f(m.peek().getPositionMatrix()));
        if (!b.cubes.isEmpty() && texture != null) {
            MatrixStack.Entry e = m.peek();
            for (Cube c : b.cubes) {
                boolean tr = c.translucent || (color >>> 24) < 250;
                // буфер берём каждый раз: при смене слоя прежний буфер закрывается
                VertexConsumer vc = vcp.getBuffer(tr ? net.minecraft.client.render.RenderLayers.entityTranslucent(texture) : net.minecraft.client.render.RenderLayers.entityCutoutNoCull(texture));
                cube(c, e, vc, c.glow ? 0xF000F0 : light, overlay, color);
            }
        }
        for (Bone ch : b.children) bone(ch, m, vcp, light, overlay, color, plays, drive, spots);
        m.pop();
    }

    /**
     * Куб: координаты Java-модели (Y вниз). Грани подписаны как в Blockbench, поэтому куб строится в его осях
     * (X и Y развёрнуты) и переводится обратно - так текстуры ложатся правильно.
     */
    private void cube(Cube c, MatrixStack.Entry e, VertexConsumer vc, int light, int overlay, int color) {
        Matrix4f mat = new Matrix4f(e.getPositionMatrix());
        if (c.rot != null && c.origin != null && (c.rot[0] != 0 || c.rot[1] != 0 || c.rot[2] != 0)) {
            mat.translate(c.origin[0] / 16f, c.origin[1] / 16f, c.origin[2] / 16f)
                    .rotateZ((float) Math.toRadians(c.rot[2]))
                    .rotateY((float) Math.toRadians(c.rot[1]))
                    .rotateX((float) Math.toRadians(c.rot[0]))
                    .translate(-c.origin[0] / 16f, -c.origin[1] / 16f, -c.origin[2] / 16f);
        }
        float inf = c.inflate;
        // в осях Blockbench: x' = -x, y' = -y
        float x1 = -(c.from[0] + c.size[0]) - inf, x2 = -c.from[0] + inf;
        float y1 = -(c.from[1] + c.size[1]) - inf, y2 = -c.from[1] + inf;
        float z1 = c.from[2] - inf, z2 = c.from[2] + c.size[2] + inf;
        float[][][] corners = {
                {{x2, y2, z1}, {x1, y2, z1}, {x1, y1, z1}, {x2, y1, z1}}, // north
                {{x2, y2, z2}, {x2, y2, z1}, {x2, y1, z1}, {x2, y1, z2}}, // east
                {{x1, y2, z2}, {x2, y2, z2}, {x2, y1, z2}, {x1, y1, z2}}, // south
                {{x1, y2, z1}, {x1, y2, z2}, {x1, y1, z2}, {x1, y1, z1}}, // west
                {{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}}, // up
                {{x1, y1, z2}, {x2, y1, z2}, {x2, y1, z1}, {x1, y1, z1}}, // down
        };
        float[][] normals = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        Matrix4f nm = mat;
        for (int k = 0; k < 6; k++) {
            float[] f = c.faces[k];
            if (f == null) continue;
            float u1 = f[0] / texW, v1 = f[1] / texH, u2 = f[2] / texW, v2 = f[3] / texH;
            float[][] uv = {{u1, v1}, {u2, v1}, {u2, v2}, {u1, v2}};
            Vector3f n = nm.transformDirection(new Vector3f(-normals[k][0], -normals[k][1], normals[k][2])).normalize();
            for (int v = 3; v >= 0; v--) { // обход вершин - как у моделей Minecraft: по нему игра решает, какая сторона грани освещена
                float[] p = corners[k][v];
                Vector4f w = mat.transform(new Vector4f(-p[0] / 16f, -p[1] / 16f, p[2] / 16f, 1));
                vc.vertex(w.x, w.y, w.z).color(color).texture(uv[v][0], uv[v][1]).overlay(overlay).light(light).normal(n.x, n.y, n.z);
            }
        }
    }
}
