package dev.overvisuals.visual;

import dev.overvisuals.ui.Fonts;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Надписи в мире тем же жирным Arial. */
public final class WorldText {
    private record Label(String text, Vec3d center, Vec3d right, Vec3d up, double height, int color) {}

    private static final List<Label> QUEUE = new ArrayList<>();

    public static void add(String text, Vec3d center, Vec3d right, Vec3d up, double height, int color) {
        QUEUE.add(new Label(text, center, right, up, height, color));
    }

    public static void billboard(String text, Vec3d center, double height, int color) {
        add(text, center, Mesh.right(), Mesh.up(), height, color);
    }

    public static void flush(MatrixStack matrices, VertexConsumerProvider consumers) {
        if (QUEUE.isEmpty()) return;
        Fonts.Atlas font = Fonts.get(32);
        VertexConsumer vc = consumers.getBuffer(net.minecraft.client.render.RenderLayers.text(font.id));
        Matrix4f m = matrices.peek().getPositionMatrix();
        for (Label l : QUEUE) {
            double k = l.height / font.lineHeight;
            double x = -font.width(l.text) * k / 2;
            for (int i = 0; i < l.text.length(); i++) {
                Fonts.Glyph g = font.glyph(l.text.charAt(i));
                Vec3d tl = l.center.add(l.right.multiply(x)).add(l.up.multiply(l.height / 2));
                Vec3d tr = tl.add(l.right.multiply(g.width * k));
                Vec3d bl = tl.subtract(l.up.multiply(l.height));
                Vec3d br = tr.subtract(l.up.multiply(l.height));
                put(vc, m, tl, l.color, g.u0, g.v0);
                put(vc, m, bl, l.color, g.u0, g.v1);
                put(vc, m, br, l.color, g.u1, g.v1);
                put(vc, m, tr, l.color, g.u1, g.v0);
                x += g.advance * k;
            }
        }
        QUEUE.clear();
    }

    private static void put(VertexConsumer vc, Matrix4f m, Vec3d p, int color, float u, float v) {
        Vec3d c = Mesh.camera();
        vc.vertex(m, (float) (p.x - c.x), (float) (p.y - c.y), (float) (p.z - c.z))
                .color(color).texture(u, v).light(0xF000F0);
    }
}
