package dev.overvisuals.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/**
 * Анимированные небеса на шейдере (Skybox, стили со 2-го): световые волны, каустика, облака, матрица,
 * звёздное поле, тьма. Рисуется вместо солнца и луны, до блоков - мир ложится поверх.
 */
public final class SkyShader {
    private SkyShader() { }

    private static final ShaderProgramKey KEY = new ShaderProgramKey(Identifier.of("overvisuals", "core/ov_sky"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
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
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            ShaderProgram p = RenderSystem.setShader(KEY);
            if (p == null) {
                broken = true;
                return;
            }
            set(p, "CamF", fx, fy, fz);
            set(p, "CamR", rx, 0, rz);
            set(p, "CamU", ux, uy, uz);
            set(p, "Lens", lx, ly);
            set(p, "Time", time);
            set(p, "Mode", mode);
            set(p, "Tint", ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f);
            set(p, "Params", scale, inten, 1f);
            set(p, "Fog", ((fog >> 16) & 255) / 255f, ((fog >> 8) & 255) / 255f, (fog & 255) / 255f, fogK);
            BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
            b.vertex(-1, -1, 0).texture(0, 0);
            b.vertex(1, -1, 0).texture(1, 0);
            b.vertex(1, 1, 0).texture(1, 1);
            b.vertex(-1, 1, 0).texture(0, 1);
            BufferRenderer.drawWithGlobalProgram(b.end());
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Шейдерное небо выключено: " + t);
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void set(ShaderProgram p, String name, float... v) {
        GlUniform u = p.getUniform(name);
        if (u == null) return;
        switch (v.length) {
            case 1 -> u.set(v[0]);
            case 2 -> u.set(v[0], v[1]);
            case 3 -> u.set(v[0], v[1], v[2]);
            default -> u.set(v[0], v[1], v[2], v[3]);
        }
    }
}
