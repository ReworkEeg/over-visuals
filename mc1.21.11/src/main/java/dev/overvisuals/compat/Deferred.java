package dev.overvisuals.compat;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * В 1.21.11 модели сущностей рисуются через очередь команд, а не через VertexConsumerProvider.
 * Этот провайдер записывает вершины (уже преобразованные матрицами) и отдаёт их в очередь
 * как "пользовательскую" команду для каждого слоя.
 */
public final class Deferred implements VertexConsumerProvider {
    private final Map<RenderLayer, Rec> recs = new LinkedHashMap<>();

    @Override
    public VertexConsumer getBuffer(RenderLayer layer) {
        return recs.computeIfAbsent(layer, l -> new Rec());
    }

    public void submit(OrderedRenderCommandQueue queue) {
        MatrixStack id = new MatrixStack();
        for (Map.Entry<RenderLayer, Rec> e : recs.entrySet()) {
            Rec r = e.getValue();
            if (r.n == 0) continue;
            queue.submitCustom(id, e.getKey(), (entry, vc) -> r.replay(vc));
        }
        recs.clear();
    }

    private static final class Rec implements VertexConsumer {
        byte[] op = new byte[256];
        float[] a = new float[256 * 3];
        int[] c = new int[256];
        int n;

        private Rec add(int o, float x, float y, float z) {
            if (n == op.length) {
                op = java.util.Arrays.copyOf(op, n * 2);
                a = java.util.Arrays.copyOf(a, n * 6);
                c = java.util.Arrays.copyOf(c, n * 2);
            }
            op[n] = (byte) o;
            a[n * 3] = x; a[n * 3 + 1] = y; a[n * 3 + 2] = z;
            n++;
            return this;
        }

        void replay(VertexConsumer vc) {
            for (int i = 0; i < n; i++) {
                float x = a[i * 3], y = a[i * 3 + 1], z = a[i * 3 + 2];
                switch (op[i]) {
                    case 0 -> vc.vertex(x, y, z);
                    case 1 -> vc.color(c[i]);
                    case 2 -> vc.texture(x, y);
                    case 3 -> vc.overlay((int) x, (int) y);
                    case 4 -> vc.light((int) x, (int) y);
                    case 5 -> vc.normal(x, y, z);
                    case 6 -> vc.lineWidth(x);
                    default -> { }
                }
            }
        }

        @Override public VertexConsumer vertex(float x, float y, float z) { return add(0, x, y, z); }
        @Override public VertexConsumer color(int r, int g, int b, int al) {
            return color((al & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
        }
        @Override public VertexConsumer color(int argb) { add(1, 0, 0, 0); c[n - 1] = argb; return this; }
        @Override public VertexConsumer texture(float u, float v) { return add(2, u, v, 0); }
        @Override public VertexConsumer overlay(int u, int v) { return add(3, u, v, 0); }
        @Override public VertexConsumer light(int u, int v) { return add(4, u, v, 0); }
        @Override public VertexConsumer normal(float x, float y, float z) { return add(5, x, y, z); }
        @Override public VertexConsumer lineWidth(float w) { return add(6, w, 0, 0); }
    }
}
