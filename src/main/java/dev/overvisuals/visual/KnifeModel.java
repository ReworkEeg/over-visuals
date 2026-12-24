package dev.overvisuals.visual;

import dev.overvisuals.model.MiniJson;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * Модель ножа в исходном формате набора (Bedrock-геометрия и Bedrock-анимации), без промежуточной конвертации.
 * Оси как в Blockbench: X отражён относительно файла, Y вверх, -Z вперёд. Повороты костей - Z, Y, X вокруг точки
 * поворота; у X и Y знак меняется (как в GeckoLib). Единица - пиксель (1/16 блока).
 */
public final class KnifeModel {
    static final class Cube {
        float x1, y1, z1, x2, y2, z2;
        float[] pivot, rot;
        /** north, east, south, west, up, down: u, v, du, dv (в пикселях текстуры). */
        final float[][] uv = new float[6][];
    }

    static final class Bone {
        String name;
        float[] pivot = new float[3], rot = new float[3];
        final List<Cube> cubes = new ArrayList<>();
        final List<Bone> children = new ArrayList<>();
        boolean root = true;
    }

    /** Ключи канала: [время, x, y, z]. */
    static final class Clip {
        double length;
        boolean loop;
        final Map<String, float[][][]> bones = new HashMap<>(); // кость -> {rotation, position, scale}
        final List<Object[]> sounds = new ArrayList<>(); // {время, имя}
    }

    final List<Bone> bones = new ArrayList<>();
    final Map<String, Bone> byName = new HashMap<>();
    final Map<String, Clip> clips = new HashMap<>();
    final float texW, texH;

    public KnifeModel(String geoJson, String animJson) {
        Map<String, Object> g = MiniJson.obj(MiniJson.arr(MiniJson.obj(MiniJson.parse(geoJson)).get("minecraft:geometry")).get(0));
        Map<String, Object> desc = MiniJson.obj(g.get("description"));
        texW = (float) MiniJson.num(desc.get("texture_width"), 64);
        texH = (float) MiniJson.num(desc.get("texture_height"), 64);
        Map<Bone, String> parents = new HashMap<>();
        for (Object o : MiniJson.arr(g.get("bones"))) {
            Map<String, Object> b = MiniJson.obj(o);
            Bone bone = new Bone();
            bone.name = MiniJson.str(b.get("name"), "");
            bone.pivot = flipX(vec(b.get("pivot")));
            bone.rot = vec(b.get("rotation"));
            if (b.get("parent") instanceof String p) parents.put(bone, p);
            for (Object co : MiniJson.arr(b.get("cubes"))) {
                Map<String, Object> c = MiniJson.obj(co);
                float[] origin = vec(c.get("origin")), size = vec(c.get("size"));
                float inf = (float) MiniJson.num(c.get("inflate"), 0);
                Cube cube = new Cube();
                cube.x1 = -(origin[0] + size[0]) - inf;
                cube.x2 = -origin[0] + inf;
                cube.y1 = origin[1] - inf;
                cube.y2 = origin[1] + size[1] + inf;
                cube.z1 = origin[2] - inf;
                cube.z2 = origin[2] + size[2] + inf;
                if (c.containsKey("rotation")) {
                    cube.rot = vec(c.get("rotation"));
                    cube.pivot = flipX(vec(c.get("pivot")));
                }
                Map<String, Object> faces = MiniJson.obj(c.get("uv"));
                String[] dirs = {"north", "east", "south", "west", "up", "down"};
                for (int k = 0; k < 6; k++) {
                    Map<String, Object> f = MiniJson.obj(faces.get(dirs[k]));
                    if (f.isEmpty()) continue;
                    float[] uv = vec(f.get("uv")), us = vec(f.get("uv_size"));
                    cube.uv[k] = new float[]{uv[0], uv[1], us[0], us[1]};
                }
                bone.cubes.add(cube);
            }
            bones.add(bone);
            byName.put(bone.name, bone);
        }
        for (Map.Entry<Bone, String> e : parents.entrySet()) {
            Bone p = byName.get(e.getValue());
            if (p == null) continue;
            p.children.add(e.getKey());
            e.getKey().root = false;
        }
        if (animJson != null) {
            Map<String, Object> anims = MiniJson.obj(MiniJson.obj(MiniJson.parse(animJson)).get("animations"));
            for (Map.Entry<String, Object> e : anims.entrySet()) {
                Map<String, Object> a = MiniJson.obj(e.getValue());
                Clip clip = new Clip();
                clip.length = MiniJson.num(a.get("animation_length"), 0);
                String name = e.getKey();
                clip.loop = name.startsWith("static_idle") || name.equals("idle");
                for (Map.Entry<String, Object> be : MiniJson.obj(a.get("bones")).entrySet()) {
                    Map<String, Object> ch = MiniJson.obj(be.getValue());
                    clip.bones.put(be.getKey(), new float[][][]{keys(ch.get("rotation")), keys(ch.get("position")), keys(ch.get("scale"))});
                    for (float[][] k : clip.bones.get(be.getKey()))
                        if (k != null && k.length > 0) clip.length = Math.max(clip.length, k[k.length - 1][0]);
                }
                for (Map.Entry<String, Object> se : MiniJson.obj(a.get("sound_effects")).entrySet()) {
                    String eff = MiniJson.str(MiniJson.obj(se.getValue()).get("effect"), "");
                    eff = eff.substring(eff.lastIndexOf('/') + 1);
                    try {
                        clip.sounds.add(new Object[]{Double.parseDouble(se.getKey()), eff});
                    } catch (NumberFormatException ignored) {}
                }
                clip.sounds.sort(Comparator.comparingDouble(o -> (double) o[0]));
                clips.put(name, clip);
            }
        }
    }

    private static float[] flipX(float[] v) {
        v[0] = -v[0];
        return v;
    }

    private static float[] vec(Object o) {
        float[] r = new float[3];
        List<Object> l = MiniJson.arr(o);
        for (int i = 0; i < Math.min(3, l.size()); i++) r[i] = (float) MiniJson.num(l.get(i), 0);
        return r;
    }

    private static float[] keyValue(Object v) {
        if (v instanceof Map<?, ?> m) {
            Object p = m.containsKey("post") ? m.get("post") : m.get("pre");
            return keyValue(p);
        }
        if (v instanceof Number n) return new float[]{n.floatValue(), n.floatValue(), n.floatValue()};
        if (v instanceof List<?> l) {
            float[] r = new float[3];
            for (int i = 0; i < Math.min(3, l.size()); i++) r[i] = (float) MiniJson.num(l.get(i), 0);
            return r;
        }
        return new float[3];
    }

    private static float[][] keys(Object ch) {
        if (ch == null) return null;
        if (!(ch instanceof Map<?, ?> m)) {
            float[] v = keyValue(ch);
            return new float[][]{{0, v[0], v[1], v[2]}};
        }
        // {"vector": [...]} или одно значение без времени
        boolean timed = false;
        for (Object k : m.keySet()) if (k.toString().matches("[0-9.]+")) timed = true;
        if (!timed) {
            float[] v = keyValue(m.containsKey("vector") ? m.get("vector") : m);
            return new float[][]{{0, v[0], v[1], v[2]}};
        }
        List<float[]> out = new ArrayList<>();
        for (Map.Entry<?, ?> e : m.entrySet()) {
            float t;
            try {
                t = Float.parseFloat(e.getKey().toString());
            } catch (NumberFormatException ex) {
                continue;
            }
            float[] v = keyValue(e.getValue());
            out.add(new float[]{t, v[0], v[1], v[2]});
        }
        out.sort(Comparator.comparingDouble(a -> a[0]));
        return out.toArray(new float[0][]);
    }

    public boolean has(String clip) { return clips.containsKey(clip); }

    public Clip clip(String name) { return clips.get(name); }

    private static float[] sample(float[][] k, double t) {
        if (k == null || k.length == 0) return null;
        if (k.length == 1 || t <= k[0][0]) return new float[]{k[0][1], k[0][2], k[0][3]};
        int n = k.length;
        if (t >= k[n - 1][0]) return new float[]{k[n - 1][1], k[n - 1][2], k[n - 1][3]};
        int i = 0;
        while (i + 2 < n && k[i + 1][0] < t) i++;
        float[] a = k[i], b = k[i + 1];
        float f = (float) ((t - a[0]) / Math.max(1e-6, b[0] - a[0]));
        return new float[]{a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f, a[3] + (b[3] - a[3]) * f};
    }

    private static float wrap(float deg) {
        deg %= 360f;
        if (deg >= 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    /** Проигрываемый клип с весом (для плавного перехода). */
    public record Play(String clip, double time, float weight) {}

    /** rx ry rz, px py pz, sx sy sz кости от клипов. */
    private float[] offsets(String bone, List<Play> plays) {
        float[] o = {0, 0, 0, 0, 0, 0, 1, 1, 1};
        if (plays == null) return o;
        for (Play p : plays) {
            Clip c = clips.get(p.clip());
            if (c == null || p.weight() <= 0) continue;
            float[][][] ch = c.bones.get(bone);
            if (ch == null) continue;
            double t = c.loop && c.length > 0 ? p.time() % c.length : Math.min(p.time(), c.length);
            float[] r = sample(ch[0], t), q = sample(ch[1], t), s = sample(ch[2], t);
            for (int k = 0; k < 3; k++) {
                // поворот приводим к -180..180: при переходе между клипами нож не делает лишний оборот (720° → 0°)
                if (r != null) o[k] += wrap(r[k]) * p.weight();
                if (q != null) o[3 + k] += q[k] * p.weight();
                if (s != null) o[6 + k] += (s[k] - 1) * p.weight();
            }
        }
        return o;
    }

    public interface Spot { void at(String bone, Matrix4f m); }

    /** Рисует все кости (кроме skip) от текущей матрицы. */
    public void render(MatrixStack m, VertexConsumer vc, int light, List<Play> plays, Spot spots, Set<String> skip) {
        for (Bone b : bones) if (b.root) bone(b, m, vc, light, plays, spots, skip);
    }

    private void bone(Bone b, MatrixStack m, VertexConsumer vc, int light, List<Play> plays, Spot spots, Set<String> skip) {
        if (skip != null && skip.contains(b.name)) return;
        float[] o = offsets(b.name, plays);
        m.push();
        m.translate(-o[3] / 16f, o[4] / 16f, o[5] / 16f);
        m.translate(b.pivot[0] / 16f, b.pivot[1] / 16f, b.pivot[2] / 16f);
        float rx = -(b.rot[0] + o[0]), ry = -(b.rot[1] + o[1]), rz = b.rot[2] + o[2];
        if (rx != 0 || ry != 0 || rz != 0)
            m.multiply(new Quaternionf().rotationZYX((float) Math.toRadians(rz), (float) Math.toRadians(ry), (float) Math.toRadians(rx)));
        if (o[6] != 1 || o[7] != 1 || o[8] != 1) m.scale(o[6], o[7], o[8]);
        m.translate(-b.pivot[0] / 16f, -b.pivot[1] / 16f, -b.pivot[2] / 16f);
        if (spots != null) {
            Matrix4f at = new Matrix4f(m.peek().getPositionMatrix()).translate(b.pivot[0] / 16f, b.pivot[1] / 16f, b.pivot[2] / 16f);
            spots.at(b.name, at);
        }
        // кубы в точках рук - заглушки, на их месте рисуется рука игрока
        if (vc != null && !b.name.endsWith("hand_pos")) for (Cube c : b.cubes) cube(c, m.peek(), vc, light);
        for (Bone ch : b.children) bone(ch, m, vc, light, plays, spots, skip);
        m.pop();
    }

    private void cube(Cube c, MatrixStack.Entry e, VertexConsumer vc, int light) {
        Matrix4f mat = new Matrix4f(e.getPositionMatrix());
        org.joml.Matrix3f nm = new org.joml.Matrix3f(e.getNormalMatrix());
        if (c.rot != null && (c.rot[0] != 0 || c.rot[1] != 0 || c.rot[2] != 0)) {
            Quaternionf q = new Quaternionf().rotationZYX((float) Math.toRadians(c.rot[2]), (float) Math.toRadians(-c.rot[1]),
                    (float) Math.toRadians(-c.rot[0]));
            mat.translate(c.pivot[0] / 16f, c.pivot[1] / 16f, c.pivot[2] / 16f).rotate(q)
                    .translate(-c.pivot[0] / 16f, -c.pivot[1] / 16f, -c.pivot[2] / 16f);
            nm.rotate(q);
        }
        float x1 = c.x1 / 16f, x2 = c.x2 / 16f, y1 = c.y1 / 16f, y2 = c.y2 / 16f, z1 = c.z1 / 16f, z2 = c.z2 / 16f;
        // вершины каждой грани: левый верх, правый верх, правый низ, левый низ (если смотреть на грань снаружи)
        float[][][] f = {
                {{x2, y2, z1}, {x1, y2, z1}, {x1, y1, z1}, {x2, y1, z1}}, // north (-Z)
                {{x2, y2, z2}, {x2, y2, z1}, {x2, y1, z1}, {x2, y1, z2}}, // east (+X)
                {{x1, y2, z2}, {x2, y2, z2}, {x2, y1, z2}, {x1, y1, z2}}, // south (+Z)
                {{x1, y2, z1}, {x1, y2, z2}, {x1, y1, z2}, {x1, y1, z1}}, // west (-X)
                {{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}}, // up (+Y)
                {{x1, y1, z2}, {x2, y1, z2}, {x2, y1, z1}, {x1, y1, z1}}, // down (-Y)
        };
        float[][] normals = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        for (int k = 0; k < 6; k++) {
            float[] uv = c.uv[k];
            if (uv == null || uv[2] == 0 && uv[3] == 0) continue;
            float u0 = uv[0] / texW, v0 = uv[1] / texH, u1 = (uv[0] + uv[2]) / texW, v1 = (uv[1] + uv[3]) / texH;
            float[][] us = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
            Vector3f n = nm.transform(new Vector3f(normals[k][0], normals[k][1], normals[k][2]));
            for (int i = 3; i >= 0; i--) {
                float[] p = f[k][i];
                vc.vertex(mat, p[0], p[1], p[2]).color(0xFFFFFFFF).texture(us[i][0], us[i][1]).overlay(OverlayTexture.DEFAULT_UV)
                        .light(light).normal(n.x, n.y, n.z);
            }
        }
    }
}
