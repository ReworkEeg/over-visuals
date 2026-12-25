package dev.overvisuals.visual;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Запоминает геометрию модели вместе с текстурными координатами. При повторной отрисовке
 * прозрачные пиксели остаются прозрачными, поэтому предметы и слои скина видны по форме, а не квадратами.
 */
public final class ModelCapture {
    public static final class Vertex {
        float x, y, z, u, v, nx, ny, nz;

        Vertex lerp(Vertex o, float k) {
            Vertex r = new Vertex();
            r.x = x + (o.x - x) * k;
            r.y = y + (o.y - y) * k;
            r.z = z + (o.z - z) * k;
            r.u = u + (o.u - u) * k;
            r.v = v + (o.v - v) * k;
            r.nx = nx;
            r.ny = ny;
            r.nz = nz;
            return r;
        }

        public float y() { return y; }

        public Vec3d pos() { return new Vec3d(x, y, z); }
    }

    public record Part(RenderLayer layer, List<Vertex[]> quads) {}

    private static final class Collector implements VertexConsumer {
        final List<Vertex[]> quads = new ArrayList<>();
        private Vertex[] quad = new Vertex[4];
        private Vertex current;
        private int n;

        void finish() {
            if (n == 4) {
                quads.add(quad);
                quad = new Vertex[4];
                n = 0;
            }
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            finish();
            current = new Vertex();
            current.x = x;
            current.y = y;
            current.z = z;
            quad[n++] = current;
            return this;
        }

        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }

        @Override
        public VertexConsumer texture(float u, float v) {
            current.u = u;
            current.v = v;
            return this;
        }

        @Override public VertexConsumer overlay(int u, int v) { return this; }
        @Override public VertexConsumer light(int u, int v) { return this; }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            current.nx = x;
            current.ny = y;
            current.nz = z;
            return this;
        }
    }

    public static List<Part> capture(Entity entity, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        Map<RenderLayer, Collector> layers = new LinkedHashMap<>();
        // только слои моделей и предметов: без теней, ников, бликов и линий хитбокса
        VertexConsumerProvider provider = layer -> {
            boolean model = layer.getDrawMode() == VertexFormat.DrawMode.QUADS
                    && layer.getVertexFormat() == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
            // для ненужных слоёв каждый раз новый приёмник: игра запрещает объединять один и тот же дважды
            return model ? layers.computeIfAbsent(layer, k -> new Collector()) : new Collector();
        };
        dispatcher.setRenderShadows(false);
        Vec3d base = entity.getLerpedPos(tickDelta);
        for (Entity e : ServerModels.withParts(entity)) {
            Vec3d d = e.getLerpedPos(tickDelta).subtract(base);
            dispatcher.render(e, d.x, d.y, d.z, tickDelta, new MatrixStack(), provider, 0xF000F0);
        }
        dispatcher.setRenderShadows(mc.options.getEntityShadows().getValue());
        List<Part> parts = new ArrayList<>();
        layers.forEach((layer, c) -> {
            c.finish();
            parts.add(new Part(layer, c.quads));
        });
        return parts;
    }

    /** Грани, которые рисует draw: {xyz четырёх вершин, uv четырёх вершин}. */
    public static List<float[][]> shape(java.util.function.Consumer<VertexConsumerProvider> draw) {
        Collector c = new Collector();
        draw.accept(layer -> c);
        c.finish();
        List<float[][]> out = new ArrayList<>();
        for (Vertex[] q : c.quads) {
            float[] p = new float[12], uv = new float[8];
            for (int i = 0; i < 4; i++) {
                p[i * 3] = q[i].x;
                p[i * 3 + 1] = q[i].y;
                p[i * 3 + 2] = q[i].z;
                uv[i * 2] = q[i].u;
                uv[i * 2 + 1] = q[i].v;
            }
            out.add(new float[][]{p, uv});
        }
        return out;
    }

    /** Модель, которую рисует draw одним слоем, в том же виде, что и {@link #capture}. */
    public static List<Part> parts(RenderLayer layer, java.util.function.Consumer<VertexConsumerProvider> draw) {
        Collector c = new Collector();
        draw.accept(any -> c);
        c.finish();
        return List.of(new Part(layer, c.quads));
    }

    public static int plainOverlay() { return OverlayTexture.DEFAULT_UV; }

    public static int whiteOverlay() {
        return OverlayTexture.packUv(OverlayTexture.getU(1f), OverlayTexture.getV(false));
    }

    /** Одна вершина копии в мировых координатах base + v. */
    public static void emit(VertexConsumer vc, Matrix4f m, Vec3d base, Vertex v, int color, int overlay, double lift) {
        Vec3d camera = Mesh.camera();
        double x = base.x + v.x - camera.x, y = base.y + v.y - camera.y, z = base.z + v.z - camera.z;
        if (lift > 0) {
            double len = Math.max(0.001, Math.sqrt(x * x + y * y + z * z));
            double k = 1 - lift / len;
            x *= k;
            y *= k;
            z *= k;
        }
        vc.vertex(m, (float) x, (float) y, (float) z).color(color).texture(v.u, v.v)
                .overlay(overlay).light(0xF000F0).normal(v.nx, v.ny, v.nz);
    }

    public static void draw(MatrixStack matrices, VertexConsumerProvider consumers, List<Part> parts, Vec3d base,
                            int color, int overlay) {
        Matrix4f m = matrices.peek().getPositionMatrix();
        for (Part part : parts) {
            VertexConsumer vc = consumers.getBuffer(part.layer);
            for (Vertex[] q : part.quads) {
                for (Vertex v : q) emit(vc, m, base, v, color, overlay, 0);
            }
        }
    }
}
