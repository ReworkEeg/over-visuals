package dev.overvisuals.visual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.minecraft.client.gl.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.overvisuals.compat.Gpu;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.MappableRingBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/**
 * Анимированные небеса на шейдере (Skybox, стили со 2-го): световые волны, каустика, облака, матрица,
 * звёздное поле, тьма. Рисуется вместо солнца и луны, до блоков - мир ложится поверх.
 */
public final class SkyShader {
    private SkyShader() { }

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of("overvisuals", "pipeline/sky"))
            .withVertexShader(Identifier.of("overvisuals", "core/ov_screen"))
            .withFragmentShader(Identifier.of("overvisuals", "core/ov_sky"))
            .withUniform("OvSky", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();
    private static final int SIZE = 16 * 6;
    private static MappableRingBuffer ubo;

    /** Номер первого шейдерного стиля в настройке "Стиль". */
    public static final int FIRST = 2;
    private static float time;
    private static long last;
    private static boolean broken;

    /** Стили Skybox с шейдерным куполом: 5 волны, 6 каустика, 7 матрица, 8 звёздное поле, 9 Interstellar, 10 BetterSky, 11 Space. */
    public static final int[] MODES = {0, 1, 3, 4, 7, 8, 9};

    public static boolean active() {
        return Modules.SKYBOX.enabled && Modules.SKYBOX.i("style") >= 5 && !broken;
    }

    /** Небо тёмное (ночной свет мира и т.п.): сияние и все шейдерные стили, кроме облаков. */
    public static boolean dark() {
        if (!Modules.SKYBOX.enabled) return false;
        int s = Modules.SKYBOX.i("style");
        return s == 1 || s == 4 || s >= 5;
    }

    /**
     * Купол в мире: направление взгляда и поле зрения берутся ровно как у камеры игры (с учётом динамического FOV),
     * поэтому рисунок не "плавает" при беге и повороте, а у горизонта сливается с туманом.
     */
    public static void render() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Module m = Modules.SKYBOX;
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        time += dt * m.f("sspeed") / 100f;
        net.minecraft.client.render.Camera cam = mc.gameRenderer.getCamera();
        double yaw = Math.toRadians(cam.getYaw()), pitch = Math.toRadians(cam.getPitch());
        float fx = (float) (-Math.sin(yaw) * Math.cos(pitch)), fy = (float) -Math.sin(pitch), fz = (float) (Math.cos(yaw) * Math.cos(pitch));
        float rx = (float) -Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        dev.overvisuals.ui.Proj.begin(mc);
        float lx = 1f / Math.max(1e-4f, dev.overvisuals.ui.Proj.m00()), ly = 1f / Math.max(1e-4f, dev.overvisuals.ui.Proj.m11());
        int style = Math.max(5, Math.min(11, m.i("style")));
        fog = Sky.shaderFog() | 0xFF000000;
        fogK = 1f;
        draw(fx, fy, fz, rx, rz, ux, uy, uz, lx, ly, time, MODES[style - 5], style >= 9 ? Sky.tint(style) : m.color(), m.f("sscale") / 100f, m.f("sint") / 100f);
        fogK = 0f;
    }

    private static int fog;
    private static float fogK;


    private static float menuTime;
    private static long menuLast;

    /** Фон главного меню: тот же шейдер неба, своя медленно плывущая камера. mode - 0..5 (Световые волны..Тьма). */
    public static void menu(int mode, int color) {
        if (broken) return;
        long now = System.nanoTime();
        float dt = menuLast == 0 ? 0 : Math.min(0.1f, (now - menuLast) / 1e9f);
        menuLast = now;
        menuTime += dt;
        MinecraftClient mc = MinecraftClient.getInstance();
        double yaw = Math.toRadians(menuTime * 2.2), pitch = Math.toRadians(-22 + Math.sin(menuTime * 0.05) * 6);
        float fx = (float) (-Math.sin(yaw) * Math.cos(pitch)), fy = (float) -Math.sin(pitch), fz = (float) (Math.cos(yaw) * Math.cos(pitch));
        float rx = (float) -Math.cos(yaw), rz = (float) -Math.sin(yaw);
        float ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        float ly = (float) Math.tan(Math.toRadians(35));
        float aspect = mc.getWindow().getFramebufferHeight() == 0 ? 1 : mc.getWindow().getFramebufferWidth() / (float) mc.getWindow().getFramebufferHeight();
        draw(fx, fy, fz, rx, rz, ux, uy, uz, ly * aspect, ly, menuTime, mode, color, 1f, 1f);
    }

    private static void draw(float fx, float fy, float fz, float rx, float rz, float ux, float uy, float uz,
                             float lx, float ly, float time, int mode, int c, float scale, float inten) {
        try {
            if (ubo == null) ubo = new MappableRingBuffer(() -> "Over Visuals sky", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, SIZE);
            ubo.rotate();
            try (GpuBuffer.MappedView v = RenderSystem.getDevice().createCommandEncoder().mapBuffer(ubo.getBlocking(), false, true)) {
                Std140Builder.intoBuffer(v.data())
                        .putVec4(fx, fy, fz, ((fog >> 16) & 255) / 255f)
                        .putVec4(rx, 0, rz, ((fog >> 8) & 255) / 255f)
                        .putVec4(ux, uy, uz, (fog & 255) / 255f)
                        .putVec4(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, fogK)
                        .putVec4(scale, inten, 1f, 0)
                        .putVec4(lx, ly, time, mode);
            }
            Gpu.fullscreen(PIPELINE, pass -> pass.setUniform("OvSky", ubo.getBlocking()));
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Шейдерное небо выключено: " + t);
        }
    }
}
