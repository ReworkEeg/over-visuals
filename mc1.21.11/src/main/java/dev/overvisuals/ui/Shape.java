package dev.overvisuals.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.jetbrains.annotations.Nullable;

/**
 * Одна фигура интерфейса для 1.21.11: набор четырёхугольников (позиция, цвет, при текстуре - UV),
 * которые игра рисует позже вместе с остальным интерфейсом (отложенная отрисовка GUI).
 */
public final class Shape implements SimpleGuiElementRenderState {
    private final RenderPipeline pipeline;
    private final TextureSetup texture;
    private final Matrix3x2f pose;
    private final ScreenRect scissor;
    private float[] data = take(64);
    private boolean inUse;

    // ---- пул массивов вершин: интерфейс строится каждый кадр, и без пула это гигабайты мусора в минуту ----
    @SuppressWarnings("unchecked")
    private static final java.util.ArrayDeque<float[]>[] POOL = new java.util.ArrayDeque[14];
    private static final java.util.ArrayList<float[]> USED = new java.util.ArrayList<>();

    private static int slot(int len) { return Integer.numberOfTrailingZeros(len) - 6; }

    private static float[] take(int len) {
        int k = slot(len);
        if (k >= 0 && k < POOL.length && POOL[k] != null) {
            float[] a = POOL[k].pollFirst();
            if (a != null) return a;
        }
        return new float[len];
    }

    private static void give(float[] a) {
        int k = slot(a.length);
        if (Integer.bitCount(a.length) != 1 || k < 0 || k >= POOL.length) return;
        if (POOL[k] == null) POOL[k] = new java.util.ArrayDeque<>();
        if (POOL[k].size() < Math.max(16, (1 << 21) / a.length)) POOL[k].addFirst(a);
    }

    /** В начале кадра: массивы фигур прошлого кадра (он уже нарисован) снова свободны. */
    public static void recycle() {
        for (float[] a : USED) give(a);
        USED.clear();
    }
    private int size;
    private final boolean textured;
    private float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

    private Shape(RenderPipeline pipeline, TextureSetup texture, boolean textured, Matrix3x2f pose) {
        this.pipeline = pipeline;
        this.texture = texture;
        this.textured = textured;
        this.pose = pose;
        this.scissor = null;
    }

    /** Фигура в координатах inv (обычно пиксели Draw), уже с отсечением по своей области scissor. */
    Prepared prepare(Matrix3x2f inv) {
        if (size == 0) return null;
        Matrix3x2f to = new Matrix3x2f(inv).mul(pose);
        int n = size / 5;
        float[] pts = new float[n * 8];
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        org.joml.Vector2f v = new org.joml.Vector2f();
        for (int i = 0; i < n; i++) {
            to.transformPosition(data[i * 5], data[i * 5 + 1], v);
            int c = Float.floatToRawIntBits(data[i * 5 + 4]);
            int o = i * 8;
            pts[o] = v.x; pts[o + 1] = v.y; pts[o + 2] = data[i * 5 + 2]; pts[o + 3] = data[i * 5 + 3];
            pts[o + 4] = (c >>> 16) & 0xFF; pts[o + 5] = (c >>> 8) & 0xFF; pts[o + 6] = c & 0xFF; pts[o + 7] = (c >>> 24) & 0xFF;
            x0 = Math.min(x0, v.x); y0 = Math.min(y0, v.y); x1 = Math.max(x1, v.x); y1 = Math.max(y1, v.y);
        }
        float[] sc = null;
        if (scissor != null) {
            org.joml.Vector2f a = inv.transformPosition(scissor.getLeft(), scissor.getTop(), new org.joml.Vector2f());
            org.joml.Vector2f b = inv.transformPosition(scissor.getRight(), scissor.getBottom(), new org.joml.Vector2f());
            sc = new float[]{Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y)};
            x0 = Math.max(x0, sc[0]); y0 = Math.max(y0, sc[1]); x1 = Math.min(x1, sc[2]); y1 = Math.min(y1, sc[3]);
            if (x0 >= x1 || y0 >= y1) return null;
        }
        return new Prepared(this, pts, sc, x0, y0, x1, y1);
    }

    /** Подготовленная фигура: вершины по 8 чисел (x, y, u, v, r, g, b, a). */
    static final class Prepared {
        final Shape src;
        final float[] pts, sc;
        final float x0, y0, x1, y1;

        Prepared(Shape src, float[] pts, float[] sc, float x0, float y0, float x1, float y1) {
            this.src = src; this.pts = pts; this.sc = sc;
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
        }

        /** Часть фигуры внутри выпуклых областей regions, сдвинутая матрицей tr, прозрачность умножается на alpha. */
        void emit(DrawContext ctx, Matrix3x2f pose, Matrix3x2f tr, java.util.List<float[]> regions,
                  float rx0, float ry0, float rx1, float ry1, float alpha) {
            if (x1 < rx0 || x0 > rx1 || y1 < ry0 || y0 > ry1) return;
            Shape out = new Shape(src.pipeline, src.texture, src.textured, pose);
            org.joml.Vector2f v = new org.joml.Vector2f();
            int n = pts.length / 32;
            for (int q = 0; q < n; q++) {
                int base = q * 32;
                float qx0 = Float.MAX_VALUE, qy0 = Float.MAX_VALUE, qx1 = -Float.MAX_VALUE, qy1 = -Float.MAX_VALUE;
                for (int k = 0; k < 4; k++) {
                    float x = pts[base + k * 8], y = pts[base + k * 8 + 1];
                    qx0 = Math.min(qx0, x); qy0 = Math.min(qy0, y); qx1 = Math.max(qx1, x); qy1 = Math.max(qy1, y);
                }
                if (qx1 < rx0 || qx0 > rx1 || qy1 < ry0 || qy0 > ry1) continue;
                float[] quad = java.util.Arrays.copyOfRange(pts, base, base + 32);
                if (sc != null) {
                    if (qx1 < sc[0] || qx0 > sc[2] || qy1 < sc[1] || qy0 > sc[3]) continue;
                    quad = Clip.rect(quad, sc[0], sc[1], sc[2], sc[3]);
                    if (quad == null) continue;
                }
                for (float[] r : regions) {
                    float[] poly = Clip.convex(quad, r);
                    if (poly == null) continue;
                    int m = poly.length / 8;
                    for (int i = 1; i + 1 < m; i++) {
                        put(out, poly, 0, tr, v, alpha);
                        put(out, poly, i, tr, v, alpha);
                        put(out, poly, i + 1, tr, v, alpha);
                        put(out, poly, i + 1, tr, v, alpha);
                    }
                }
            }
            if (out.size > 0) ctx.state.addSimpleElement(out);
        }

        /** Объёмное меню: каждая вершина проецируется с плоскости в мире на экран. */
        void emitHolo(DrawContext ctx, Matrix3x2f pose, float alpha, float[] buf) {
            Shape out = new Shape(src.pipeline, src.texture, src.textured, pose);
            int n = pts.length / 32;
            float[] proj = new float[64];
            float[] np = Holo.near();
            for (int q = 0; q < n; q++) {
                int base = q * 32;
                float[] poly = java.util.Arrays.copyOfRange(pts, base, base + 32);
                if (sc != null) {
                    float qx0 = Float.MAX_VALUE, qy0 = Float.MAX_VALUE, qx1 = -Float.MAX_VALUE, qy1 = -Float.MAX_VALUE;
                    for (int k = 0; k < 4; k++) {
                        float x = poly[k * 8], y = poly[k * 8 + 1];
                        qx0 = Math.min(qx0, x); qy0 = Math.min(qy0, y); qx1 = Math.max(qx1, x); qy1 = Math.max(qy1, y);
                    }
                    if (qx1 < sc[0] || qx0 > sc[2] || qy1 < sc[1] || qy0 > sc[3]) continue;
                    poly = Clip.rect(poly, sc[0], sc[1], sc[2], sc[3]);
                    if (poly == null) continue;
                }
                poly = Clip.plane(poly, np[0], np[1], np[2]); // часть за камерой обрезается, а не пропадает
                if (poly == null) continue;
                int m = poly.length / 8;
                if (proj.length < m * 2) proj = new float[m * 2];
                boolean ok = true;
                for (int i = 0; i < m && ok; i++) ok = Holo.project(poly[i * 8], poly[i * 8 + 1], proj, i * 2);
                if (!ok) continue;
                for (int i = 1; i + 1 < m; i++) {
                    holoPut(out, poly, proj, 0, alpha);
                    holoPut(out, poly, proj, i, alpha);
                    holoPut(out, poly, proj, i + 1, alpha);
                    holoPut(out, poly, proj, i + 1, alpha);
                }
            }
            if (out.size > 0) ctx.state.addSimpleElement(out);
        }

        private static void holoPut(Shape out, float[] p, float[] proj, int i, float alpha) {
            int o = i * 8;
            int a = Math.round(Math.max(0, Math.min(255, p[o + 7] * alpha)));
            int r = Math.round(p[o + 4]), g = Math.round(p[o + 5]), b = Math.round(p[o + 6]);
            out.v(proj[i * 2], proj[i * 2 + 1], p[o + 2], p[o + 3], (a << 24) | (r << 16) | (g << 8) | b);
        }

        private static void put(Shape out, float[] p, int i, Matrix3x2f tr, org.joml.Vector2f v, float alpha) {
            int o = i * 8;
            tr.transformPosition(p[o], p[o + 1], v);
            int a = Math.round(Math.max(0, Math.min(255, p[o + 7] * alpha)));
            int c = (a << 24) | (Math.round(p[o + 4]) << 16) | (Math.round(p[o + 5]) << 8) | Math.round(p[o + 6]);
            out.v(v.x, v.y, p[o + 2], p[o + 3], c);
        }
    }

    /** Отсечение многоугольника с атрибутами (по 8 чисел на вершину). */
    static final class Clip {
        static float[] rect(float[] poly, float x0, float y0, float x1, float y1) {
            poly = plane(poly, 1, 0, -x0);
            if (poly == null) return null;
            poly = plane(poly, -1, 0, x1);
            if (poly == null) return null;
            poly = plane(poly, 0, 1, -y0);
            if (poly == null) return null;
            return plane(poly, 0, -1, y1);
        }

        /** region - выпуклый многоугольник x0,y0,x1,y1,... в любом порядке обхода. */
        static float[] convex(float[] poly, float[] r) {
            int n = r.length / 2;
            float area = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                area += r[i * 2] * r[j * 2 + 1] - r[j * 2] * r[i * 2 + 1];
            }
            if (Math.abs(area) < 1e-3f) return null;
            float sgn = area > 0 ? 1 : -1;
            for (int i = 0; i < n && poly != null; i++) {
                int j = (i + 1) % n;
                float ax = r[i * 2], ay = r[i * 2 + 1], bx = r[j * 2], by = r[j * 2 + 1];
                // внутренняя сторона: знак векторного произведения (b-a)x(p-a) совпадает с обходом
                float nx = -(by - ay) * sgn, ny = (bx - ax) * sgn;
                poly = plane(poly, nx, ny, -(nx * ax + ny * ay));
            }
            return poly;
        }

        /** Оставляет часть, где nx*x + ny*y + d >= 0. */
        static float[] plane(float[] poly, float nx, float ny, float d) {
            int n = poly.length / 8;
            float[] out = new float[(n + 2) * 8];
            int m = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float da = nx * poly[i * 8] + ny * poly[i * 8 + 1] + d, db = nx * poly[j * 8] + ny * poly[j * 8 + 1] + d;
                if (da >= 0) { System.arraycopy(poly, i * 8, out, m * 8, 8); m++; }
                if ((da >= 0) != (db >= 0)) {
                    float t = da / (da - db);
                    for (int k = 0; k < 8; k++) out[m * 8 + k] = poly[i * 8 + k] + (poly[j * 8 + k] - poly[i * 8 + k]) * t;
                    m++;
                }
            }
            if (m < 3) return null;
            return java.util.Arrays.copyOf(out, m * 8);
        }
    }

    private Shape(DrawContext ctx, RenderPipeline pipeline, TextureSetup texture, boolean textured) {
        this.pipeline = pipeline;
        this.texture = texture;
        this.textured = textured;
        this.pose = new Matrix3x2f(ctx.getMatrices());
        this.scissor = ctx.scissorStack.peekLast();
    }

    public static Shape color(DrawContext ctx) {
        return new Shape(ctx, RenderPipelines.GUI, TextureSetup.empty(), false);
    }

    public static Shape textured(DrawContext ctx, Identifier tex) {
        AbstractTexture t = MinecraftClient.getInstance().getTextureManager().getTexture(tex);
        return new Shape(ctx, RenderPipelines.GUI_TEXTURED, TextureSetup.of(t.getGlTextureView(), t.getSampler()), true);
    }

    /** Вершина: x, y, u, v, цвет. Четыре вершины подряд - один четырёхугольник. */
    public Shape v(float x, float y, float u, float vv, int color) {
        if (size + 5 > data.length && !inUse) {
            float[] n = take(data.length * 2);
            System.arraycopy(data, 0, n, 0, size);
            give(data);
            data = n;
        } else if (size + 5 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
        data[size++] = x;
        data[size++] = y;
        data[size++] = u;
        data[size++] = vv;
        data[size++] = Float.intBitsToFloat(color);
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
        return this;
    }

    public Shape v(float x, float y, int color) { return v(x, y, 0, 0, color); }

    public void submit(DrawContext ctx) {
        if (size == 0) return;
        if (GuiFx.capture != null) { GuiFx.capture.add(this); return; }
        ctx.state.addSimpleElement(this);
        if (!inUse) {
            inUse = true;
            USED.add(data);
        }
    }

    @Override
    public void setupVertices(VertexConsumer vc) {
        for (int i = 0; i < size; i += 5) {
            VertexConsumer c = vc.vertex(pose, data[i], data[i + 1]);
            if (textured) c.texture(data[i + 2], data[i + 3]);
            c.color(Float.floatToRawIntBits(data[i + 4]));
        }
    }

    @Override
    public RenderPipeline pipeline() { return pipeline; }

    @Override
    public TextureSetup textureSetup() { return texture; }

    @Override
    public @Nullable ScreenRect scissorArea() { return scissor; }

    @Override
    public @Nullable ScreenRect bounds() {
        if (size == 0) return null;
        // игра спрашивает границы много раз за кадр (поиск слоя) - считаем один раз
        if (boundsSize == size) return cachedBounds;
        boundsSize = size;
        return cachedBounds = computeBounds();
    }

    private ScreenRect cachedBounds;
    private int boundsSize = -1;

    private @Nullable ScreenRect computeBounds() {
        int x0 = (int) Math.floor(minX), y0 = (int) Math.floor(minY);
        ScreenRect r = new ScreenRect(x0, y0, Math.max(1, (int) Math.ceil(maxX) - x0), Math.max(1, (int) Math.ceil(maxY) - y0)).transformEachVertex(pose);
        return scissor != null ? scissor.intersection(r) : r;
    }
}
