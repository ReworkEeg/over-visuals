package dev.overvisuals.visual;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Перевод точки мира в пиксели экрана (по матрицам последнего кадра мира) - для HUD, привязанного к сущностям. */
public final class Projector {
    private Projector() { }

    private static final Matrix4f VIEW = new Matrix4f(), PROJ = new Matrix4f();
    private static Vec3d cam = Vec3d.ZERO;
    private static float yaw;
    private static boolean ready;

    /** Запомнить матрицы кадра (вызывается из рендера мира). */
    public static void capture(WorldRenderContext c) {
        if (c.positionMatrix() == null || c.projectionMatrix() == null) return;
        VIEW.set(c.positionMatrix());
        PROJ.set(c.projectionMatrix());
        cam = c.camera().getPos();
        yaw = c.camera().getYaw();
        ready = true;
    }

    /** Вектор «вправо» от камеры по горизонтали. */
    public static Vec3d right() {
        double r = Math.toRadians(yaw);
        return new Vec3d(-Math.cos(r), 0, -Math.sin(r));
    }

    public static Vec3d camera() { return cam; }

    /** Пиксели окна {x, y} или null, если точка за камерой. */
    public static float[] toScreen(Vec3d p) {
        if (!ready) return null;
        Vector4f v = new Vector4f((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z), 1f);
        VIEW.transform(v);
        PROJ.transform(v);
        if (v.w <= 0.05f) return null;
        var win = MinecraftClient.getInstance().getWindow();
        float nx = v.x / v.w, ny = v.y / v.w;
        return new float[]{(nx * 0.5f + 0.5f) * win.getFramebufferWidth(), (1 - (ny * 0.5f + 0.5f)) * win.getFramebufferHeight()};
    }
}
