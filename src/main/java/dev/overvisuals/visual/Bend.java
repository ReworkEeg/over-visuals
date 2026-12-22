package dev.overvisuals.visual;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Сгиб конечности посередине (локоть, колено). Коробка части разрезается пополам, нижняя половина
 * поворачивается, а кольцо вершин на сгибе лежит в плоскости-биссектрисе, поэтому щели не появляются.
 */
public final class Bend {
    private Bend() { }

    /** Примешан к ModelPart. */
    public interface Part {
        float overvisuals$bend();
        void overvisuals$bend(float angle);
        float overvisuals$mid();
    }

    /** angle в радианах: плюс - назад (колено), минус - вперёд (локоть). Слои скина гнутся вместе с частью. */
    public static void set(ModelPart p, float angle) {
        Part b = (Part) (Object) p;
        if (b.overvisuals$bend() == angle) return;
        p.traverse().forEach(c -> ((Part) (Object) c).overvisuals$bend(angle));
    }

    /** Переносит матрицу на нижнюю половину: предмет остаётся в ладони согнутой руки. */
    public static void follow(ModelPart p, MatrixStack ms) {
        Part b = (Part) (Object) p;
        float a = b.overvisuals$bend();
        if (a == 0) return;
        float mid = b.overvisuals$mid() / 16f;
        ms.translate(0, mid, 0);
        ms.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotation(a));
        ms.translate(0, -mid, 0);
    }

    private static final Vector3f P = new Vector3f(), N = new Vector3f();

    public static void draw(ModelPart.Cuboid c, float angle, MatrixStack.Entry e, VertexConsumer vc, int light, int overlay, int color) {
        float mid = (c.minY + c.maxY) / 2, zc = (c.minZ + c.maxZ) / 2;
        float sin = (float) Math.sin(angle), cos = (float) Math.cos(angle), tan = (float) Math.tan(angle / 2);
        for (ModelPart.Quad q : c.sides) {
            ModelPart.Vertex[] v = q.vertices();
            boolean up = false, down = false;
            for (ModelPart.Vertex a : v) if (a.pos().y < mid) up = true; else down = true;
            if (up) half(v, q, false, down, mid, zc, sin, cos, tan, e, vc, light, overlay, color);
            if (down) half(v, q, true, up, mid, zc, sin, cos, tan, e, vc, light, overlay, color);
        }
    }

    private static void half(ModelPart.Vertex[] v, ModelPart.Quad q, boolean lower, boolean cut, float mid, float zc, float sin, float cos, float tan,
                             MatrixStack.Entry e, VertexConsumer vc, int light, int overlay, int color) {
        Matrix4f m = e.getPositionMatrix();
        float nx = q.direction().x(), ny = q.direction().y(), nz = q.direction().z();
        if (lower) {
            float t = ny * cos - nz * sin;
            nz = ny * sin + nz * cos;
            ny = t;
        }
        e.transformNormal(nx, ny, nz, N);
        for (int i = 0; i < 4; i++) {
            ModelPart.Vertex a = v[i];
            float x = a.pos().x, y = a.pos().y, z = a.pos().z, u = a.u(), w = a.v();
            if (cut && y >= mid != lower) { // вершина с другой половины - вместо неё точка на сгибе
                ModelPart.Vertex b = v[(i + 1) % 4];
                if (b.pos().y >= mid == y >= mid) b = v[(i + 3) % 4];
                float t = (mid - y) / (b.pos().y - y);
                u += (b.u() - u) * t;
                w += (b.v() - w) * t;
                y = mid - (z - zc) * tan;
            } else if (lower) {
                float dy = y - mid, dz = z - zc;
                y = mid + dy * cos - dz * sin;
                z = zc + dy * sin + dz * cos;
            }
            m.transformPosition(x / 16f, y / 16f, z / 16f, P);
            vc.vertex(P.x, P.y, P.z, color, u, w, overlay, light, N.x, N.y, N.z);
        }
    }
}
