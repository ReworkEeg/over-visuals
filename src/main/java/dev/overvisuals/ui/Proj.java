package dev.overvisuals.ui;

import dev.overvisuals.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Точка мира -> пиксели окна (та же камера и проекция, что у игры). */
public final class Proj {
    private Proj() { }

    private static final Vector4f V = new Vector4f();
    private static Matrix4f proj;
    private static Vec3d camPos;
    private static float fx, fy, fz, rx, rz, ux, uy, uz;

    public static void begin(MinecraftClient mc) {
        Camera cam = mc.gameRenderer.getCamera();
        float delta = Compat.tickDelta();
        float fov = ((dev.overvisuals.mixin.GameRendererFovAccessor) mc.gameRenderer).overvisuals$fov(cam, delta, true);
        proj = mc.gameRenderer.getBasicProjectionMatrix(fov);
        camPos = Compat.camPos(cam);
        double yaw = Math.toRadians(cam.getYaw()), pitch = Math.toRadians(cam.getPitch());
        fx = (float) (-Math.sin(yaw) * Math.cos(pitch));
        fy = (float) -Math.sin(pitch);
        fz = (float) (Math.cos(yaw) * Math.cos(pitch));
        rx = (float) -Math.cos(yaw);
        rz = (float) -Math.sin(yaw);
        ux = -rz * fy;
        uy = rz * fx - rx * fz;
        uz = rx * fy;
    }

    public static Vec3d camera() { return camPos; }

    /** Масштабы проекции по X и Y (для экранных отражений Ground Shader). */
    public static float m00() { return proj == null ? 1f : proj.m00(); }

    public static float m11() { return proj == null ? 1f : proj.m11(); }

    /** {x, y, глубина} в пикселях окна или null, если точка позади камеры. */
    public static float[] project(MinecraftClient mc, Vec3d p) {
        return dir(mc, p.x - camPos.x, p.y - camPos.y, p.z - camPos.z);
    }

    /** То же для направления от камеры (для солнца и луны). */
    public static float[] dir(MinecraftClient mc, double vx, double vy, double vz) {
        float x = (float) (vx * rx + vz * rz), y = (float) (vx * ux + vy * uy + vz * uz), z = (float) (vx * fx + vy * fy + vz * fz);
        if (z < 0.1f) return null;
        V.set(x, y, -z, 1f);
        proj.transform(V);
        if (V.w <= 0) return null;
        float nx = V.x / V.w, ny = V.y / V.w;
        return new float[]{(nx + 1) / 2 * mc.getWindow().getFramebufferWidth(), (1 - ny) / 2 * mc.getWindow().getFramebufferHeight(), z};
    }
}
