package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 3D Items: плоские предметы (мечи, инструменты, еда, жемчуг...) превращаются в объёмные модели из маленьких
 * кубиков (кубик = пиксель текстуры), как питомцы: силуэт "надувается" в объём - яблоко и жемчуг становятся шарами. Цвета берутся прямо из текстуры (работает и с ресурспаками), зачарованные блестят как обычно.
 * Блоки и предметы со своей 3D-моделью (щит, трезубец, сундук) не трогаются.
 */
public final class Items3D {
    private Items3D() {}

    private record Layer(Sprite sprite, int tintIndex) { }

    /** Слои плоской модели; пустой список - модель не плоская, рисуется как обычно. */
    private static final Map<BakedModel, List<Layer>> LAYERS = Collections.synchronizedMap(new WeakHashMap<>());
    /** Объём модели: толщина каждого пикселя в кубиках (0 - пусто). Общий для всех слоёв (зелье и бутылка - одна форма). */
    private static final Map<List<Layer>, int[]> DEPTH = Collections.synchronizedMap(new WeakHashMap<>());
    private static int depthKey = -1;

    /** Вызывается вместо обычной отрисовки модели предмета; true - предмет нарисован объёмным. */
    public static boolean render(ModelTransformationMode mode, MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                 int overlay, int[] tints, BakedModel model, RenderLayer layer, ItemRenderState.Glint glint) {
        if (!Modules.ITEMS_3D.enabled || model == null) return false;
        boolean hand = mode.isFirstPerson()
                || (Modules.ITEMS_3D.on("third") && (mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND));
        boolean ground = Modules.ITEMS_3D.on("ground") && (mode == ModelTransformationMode.GROUND || mode == ModelTransformationMode.FIXED);
        if (!hand && !ground) return false;
        List<Layer> layers = LAYERS.computeIfAbsent(model, Items3D::layers);
        if (layers.isEmpty()) return false;
        // настройки объёма поменялись - пересчитываем
        int key = Modules.ITEMS_3D.i("shape") * 1000 + (int) Math.round(Modules.ITEMS_3D.f("puff") * 100);
        if (key != depthKey) {
            DEPTH.clear();
            depthKey = key;
        }
        int[] depth = DEPTH.computeIfAbsent(layers, Items3D::depth);
        VertexConsumer vc = ItemRenderer.getItemGlintConsumer(consumers, layer, true, glint != ItemRenderState.Glint.NONE);
        MatrixStack.Entry entry = matrices.peek();
        for (int i = 0; i < layers.size(); i++) {
            Layer l = layers.get(i);
            int tint = l.tintIndex() >= 0 && tints != null && l.tintIndex() < tints.length ? tints[l.tintIndex()] : -1;
            if ((tint >>> 24) == 0) tint |= 0xFF000000;
            draw(entry, vc, l.sprite(), depth, tint, light, overlay, i * 0.0015f);
        }
        return true;
    }

    /** Плоская ли модель (как у обычных предметов): все грани в тонком слое посередине. Возвращает её слои-текстуры. */
    private static List<Layer> layers(BakedModel model) {
        List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, Random.create(42)));
        for (Direction d : Direction.values()) quads.addAll(model.getQuads(null, d, Random.create(42)));
        if (quads.isEmpty()) return List.of();
        List<Layer> out = new ArrayList<>();
        for (BakedQuad q : quads) {
            int[] data = q.getVertexData();
            int stride = data.length / 4;
            for (int v = 0; v < 4; v++) {
                float x = Float.intBitsToFloat(data[v * stride]), y = Float.intBitsToFloat(data[v * stride + 1]),
                        z = Float.intBitsToFloat(data[v * stride + 2]);
                if (z < 0.4f || z > 0.6f || x < -0.01f || x > 1.01f || y < -0.01f || y > 1.01f) return List.of();
            }
            if (q.getFace() == Direction.SOUTH) {
                Layer l = new Layer(q.getSprite(), q.getTintIndex());
                boolean dup = false;
                for (Layer o : out) dup |= o.sprite() == l.sprite() && o.tintIndex() == l.tintIndex();
                if (!dup) out.add(l);
            }
        }
        // слои разного размера (редкие ресурспаки) не совмещаются в одну форму - рисуем как обычно
        for (Layer l : out) {
            SpriteContents a = l.sprite().getContents(), b = out.get(0).sprite().getContents();
            if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return List.of();
        }
        return out;
    }

    /**
     * Объём модели из маленьких кубиков. "Круглый": силуэт "надувается" - каждый пиксель становится шаром радиусом
     * до ближайшего края, и толщина в точке - высота объединения этих шаров. Яблоко и жемчуг выходят шарами,
     * клинок меча - округлым и тонким к краям, рукоять - палочкой. Толщина округляется до целых кубиков,
     * поэтому поверхность ступенчатая, как у блоков. "Плоский": везде одинаковая толщина.
     */
    private static int[] depth(List<Layer> layers) {
        SpriteContents c0 = layers.get(0).sprite().getContents();
        int w = c0.getWidth(), h = c0.getHeight(), n = w * h;
        boolean[] solid = new boolean[n];
        for (Layer l : layers) {
            SpriteContents c = l.sprite().getContents();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (!c.isPixelTransparent(0, x, y)) solid[y * w + x] = true;
        }
        float puff = Modules.ITEMS_3D.f("puff");
        int[] out = new int[n];
        if (Modules.ITEMS_3D.i("shape") == 1) {
            int t = Math.max(1, Math.round(2 * puff * Math.max(1, w / 16f)));
            for (int i = 0; i < n; i++) if (solid[i]) out[i] = t;
            return out;
        }
        // расстояние от центра пикселя до ближайшего пустого (за картинкой - пусто), евклидово
        List<int[]> empty = new ArrayList<>();
        for (int y = -1; y <= h; y++) for (int x = -1; x <= w; x++) {
            boolean in = x >= 0 && y >= 0 && x < w && y < h;
            if (!in || !solid[y * w + x]) {
                // только пустые клетки рядом с заполненными - их достаточно для расстояния
                boolean edge = false;
                for (int dy = -1; dy <= 1 && !edge; dy++) for (int dx = -1; dx <= 1 && !edge; dx++) {
                    int nx = x + dx, ny = y + dy;
                    edge = nx >= 0 && ny >= 0 && nx < w && ny < h && solid[ny * w + nx];
                }
                if (edge) empty.add(new int[]{x, y});
            }
        }
        float[] r = new float[n];
        float rMax = 0;
        for (int i = 0; i < n; i++) {
            if (!solid[i]) continue;
            int x = i % w, y = i / w;
            float best = Float.MAX_VALUE;
            for (int[] e : empty) {
                float dx = e[0] - x, dy = e[1] - y;
                best = Math.min(best, dx * dx + dy * dy);
            }
            r[i] = (float) Math.sqrt(best) - 0.5f; // от края пикселя, а не от центра
            rMax = Math.max(rMax, r[i]);
        }
        // высота объединения шаров: h(p) = max по центрам c: sqrt(r(c)^2 - |p - c|^2)
        int win = (int) Math.ceil(rMax);
        for (int i = 0; i < n; i++) {
            if (!solid[i]) continue;
            int x = i % w, y = i / w;
            float best = 0;
            for (int cy = Math.max(0, y - win); cy <= Math.min(h - 1, y + win); cy++) {
                for (int cx = Math.max(0, x - win); cx <= Math.min(w - 1, x + win); cx++) {
                    float rc = r[cy * w + cx];
                    if (rc <= best) continue;
                    float dd = (cx - x) * (cx - x) + (cy - y) * (cy - y);
                    float v = rc * rc - dd;
                    if (v > best * best) best = (float) Math.sqrt(v);
                }
            }
            // полная толщина = 2 * высота; не меньше одного кубика
            out[i] = Math.max(1, Math.round(2 * best * puff));
        }
        return out;
    }

    private static void draw(MatrixStack.Entry e, VertexConsumer vc, Sprite sprite, int[] d, int color, int light, int overlay,
                             float grow) {
        SpriteContents c = sprite.getContents();
        int w = c.getWidth(), h = c.getHeight();
        float u0 = sprite.getMinU(), du = sprite.getMaxU() - u0, v0 = sprite.getMinV(), dv = sprite.getMaxV() - v0;
        float cube = 1f / w; // размер кубика = пиксель текстуры
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (d[y * w + x] <= 0 || c.isPixelTransparent(0, x, y)) continue;
                float half = d[y * w + x] * cube / 2 + grow;
                float x0 = x / (float) w, x1 = (x + 1) / (float) w, y0 = 1 - (y + 1) / (float) h, y1 = 1 - y / (float) h;
                float z0 = 0.5f - half, z1 = 0.5f + half;
                float ua = u0 + du * x / w, ub = u0 + du * (x + 1) / w, va = v0 + dv * y / h, vb = v0 + dv * (y + 1) / h;
                // лицо и спина
                quad(e, vc, color, light, overlay, 0, 0, 1,
                        x0, y0, z1, ua, vb, x1, y0, z1, ub, vb, x1, y1, z1, ub, va, x0, y1, z1, ua, va);
                quad(e, vc, color, light, overlay, 0, 0, -1,
                        x1, y0, z0, ub, vb, x0, y0, z0, ua, vb, x0, y1, z0, ua, va, x1, y1, z0, ub, va);
                // бока: там, где сосед тоньше (или его нет в этом слое), цветом этого пикселя
                float uc = u0 + du * (x + 0.5f) / w, vcen = v0 + dv * (y + 0.5f) / h;
                side(e, vc, color, light, overlay, c, d, w, h, x, y, -1, 0, half, grow, cube, x0, y0, y1, uc, vcen);
                side(e, vc, color, light, overlay, c, d, w, h, x, y, 1, 0, half, grow, cube, x1, y0, y1, uc, vcen);
                side(e, vc, color, light, overlay, c, d, w, h, x, y, 0, -1, half, grow, cube, y1, x0, x1, uc, vcen);
                side(e, vc, color, light, overlay, c, d, w, h, x, y, 0, 1, half, grow, cube, y0, x0, x1, uc, vcen);
            }
        }
    }

    /** Боковая стенка пикселя к соседу (dx, dy): закрывает разницу толщины с двух сторон. */
    private static void side(MatrixStack.Entry e, VertexConsumer vc, int color, int light, int overlay, SpriteContents c, int[] d,
                             int w, int h, int x, int y, int dx, int dy, float half, float grow, float cube, float at, float a0,
                             float a1, float u, float v) {
        int nx = x + dx, ny = y + dy;
        int nd = nx < 0 || ny < 0 || nx >= w || ny >= h || c.isPixelTransparent(0, nx, ny) ? 0 : d[ny * w + nx];
        float nhalf = nd <= 0 ? 0 : nd * cube / 2 + grow;
        if (nhalf >= half) return;
        // в координатах модели y растёт вверх, а строки текстуры - вниз
        float ny3 = -dy;
        for (int s = -1; s <= 1; s += 2) {
            float za = 0.5f + s * nhalf, zb = 0.5f + s * half;
            if (dx != 0) {
                quad(e, vc, color, light, overlay, dx, 0, 0,
                        at, a0, za, u, v, at, a1, za, u, v, at, a1, zb, u, v, at, a0, zb, u, v);
            } else {
                quad(e, vc, color, light, overlay, 0, ny3, 0,
                        a0, at, za, u, v, a1, at, za, u, v, a1, at, zb, u, v, a0, at, zb, u, v);
            }
        }
    }

    /** Четырёхугольник с нормалью; порядок вершин сам разворачивается лицом наружу (у предметов включено отсечение). */
    private static void quad(MatrixStack.Entry e, VertexConsumer vc, int color, int light, int overlay, float nx, float ny, float nz,
                             float ax, float ay, float az, float au, float av, float bx, float by, float bz, float bu, float bv,
                             float cx, float cy, float cz, float cu, float cv, float dx, float dy, float dz, float du, float dv) {
        float ex = bx - ax, ey = by - ay, ez = bz - az, fx = cx - ax, fy = cy - ay, fz = cz - az;
        float dot = (ey * fz - ez * fy) * nx + (ez * fx - ex * fz) * ny + (ex * fy - ey * fx) * nz;
        if (dot >= 0) {
            vertex(e, vc, ax, ay, az, au, av, color, light, overlay, nx, ny, nz);
            vertex(e, vc, bx, by, bz, bu, bv, color, light, overlay, nx, ny, nz);
            vertex(e, vc, cx, cy, cz, cu, cv, color, light, overlay, nx, ny, nz);
            vertex(e, vc, dx, dy, dz, du, dv, color, light, overlay, nx, ny, nz);
        } else {
            vertex(e, vc, dx, dy, dz, du, dv, color, light, overlay, nx, ny, nz);
            vertex(e, vc, cx, cy, cz, cu, cv, color, light, overlay, nx, ny, nz);
            vertex(e, vc, bx, by, bz, bu, bv, color, light, overlay, nx, ny, nz);
            vertex(e, vc, ax, ay, az, au, av, color, light, overlay, nx, ny, nz);
        }
    }

    private static void vertex(MatrixStack.Entry e, VertexConsumer vc, float x, float y, float z, float u, float v, int color,
                               int light, int overlay, float nx, float ny, float nz) {
        vc.vertex(e, x, y, z).color(color).texture(u, v).overlay(overlay).light(light).normal(e, nx, ny, nz);
    }
}
