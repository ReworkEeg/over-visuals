package dev.overvisuals.visual;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.io.DataInputStream;
import java.io.InputStream;

/**
 * Модель «Tung Tung Tung Sahur» (Eks.Art, CC-BY-4.0) для эффекта убийства.
 * Сетка лежит в models/tung.bin: вершины (позиция, UV, нормаль, вес руки) и индексы треугольников.
 * Правая рука с битой поворачивается вокруг плеча, вес сглаживает стык.
 */
public final class TungModel {
    private TungModel() { }

    private static final Identifier MESH = Identifier.of("overvisuals", "models/tung.bin");
    private static final Identifier TEX = Identifier.of("overvisuals", "textures/entity/tung.png");
    private static float[] v; // по 9: x y z u v nx ny nz w
    private static int[] idx;
    private static float px, py, pz;
    private static boolean failed;

    public static void preload() { load(); }

    private static boolean load() {
        if (v != null) return true;
        if (failed) return false;
        try {
            var res = MinecraftClient.getInstance().getResourceManager().getResource(MESH);
            if (res.isEmpty()) { failed = true; return false; }
            try (InputStream in = res.get().getInputStream(); DataInputStream d = new DataInputStream(new java.io.BufferedInputStream(in))) {
                int nv = d.readInt(), ni = d.readInt();
                px = d.readFloat(); py = d.readFloat(); pz = d.readFloat();
                float[] a = new float[nv * 9];
                for (int i = 0; i < a.length; i++) a[i] = d.readFloat();
                int[] b = new int[ni];
                for (int i = 0; i < ni; i++) b[i] = d.readUnsignedShort();
                v = a;
                idx = b;
            }
            return true;
        } catch (Exception e) {
            failed = true;
            return false;
        }
    }

    /**
     * Рисует модель: ноги в точке at, лицом по углу yaw (радианы, 0 - на +Z).
     * arm - поворот руки с битой (рад; плюс - назад-вверх, минус - вперёд), lean - наклон тела вперёд.
     */
    public static void render(MatrixStack ms, VertexConsumerProvider vcp, Vec3d at, float yaw, float arm, float lean,
                              float scale, int light, int overlay) {
        if (!load()) return;
        Vec3d cam = Mesh.camera();
        ms.push();
        ms.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ms.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
        ms.multiply(RotationAxis.POSITIVE_X.rotation(lean));
        ms.scale(scale, scale, scale);
        MatrixStack.Entry entry = ms.peek();
        VertexConsumer vc = vcp.getBuffer(layer());
        float c = (float) Math.cos(arm), s = (float) Math.sin(arm);
        int n = v.length / 9;
        float[] t = new float[n * 6];
        for (int i = 0; i < n; i++) {
            int o = i * 9;
            float x = v[o], y = v[o + 1], z = v[o + 2], nx = v[o + 5], ny = v[o + 6], nz = v[o + 7], w = v[o + 8];
            if (w > 0.001f) {
                float ry = y - py, rz = z - pz;
                float y2 = py + ry * c - rz * s, z2 = pz + ry * s + rz * c;
                y += (y2 - y) * w;
                z += (z2 - z) * w;
                float ny2 = ny * c - nz * s, nz2 = ny * s + nz * c;
                ny += (ny2 - ny) * w;
                nz += (nz2 - nz) * w;
            }
            int q = i * 6;
            t[q] = x; t[q + 1] = y; t[q + 2] = z; t[q + 3] = nx; t[q + 4] = ny; t[q + 5] = nz;
        }
        for (int i = 0; i + 2 < idx.length; i += 3) {
            put(vc, entry, t, idx[i], light, overlay);
            put(vc, entry, t, idx[i + 1], light, overlay);
            put(vc, entry, t, idx[i + 2], light, overlay);
            put(vc, entry, t, idx[i + 2], light, overlay); // треугольник как вырожденный квадрат
        }
        ms.pop();
    }

    private static void put(VertexConsumer vc, MatrixStack.Entry e, float[] t, int i, int light, int overlay) {
        int q = i * 6, o = i * 9;
        vc.vertex(e, t[q], t[q + 1], t[q + 2]).color(0xFFFFFFFF).texture(v[o + 3], v[o + 4]).overlay(overlay).light(light)
                .normal(e, t[q + 3], t[q + 4], t[q + 5]);
    }

    private static net.minecraft.client.render.RenderLayer layer() { return net.minecraft.client.render.RenderLayer.getEntityCutoutNoCull(TEX); }
}
