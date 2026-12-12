package dev.overvisuals.visual;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;

/**
 * Размытие в движении: к новому кадру подмешивается накопленная картинка прошлых кадров.
 * Работает после отрисовки мира, интерфейс не размывается.
 */
public final class MotionBlur {
    private static Framebuffer acc;

    private MotionBlur() {}

    public static void apply() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Modules.MOTION_BLUR.enabled || mc.world == null) {
            if (acc != null) {
                acc.delete();
                acc = null;
            }
            return;
        }
        Framebuffer main = mc.getFramebuffer();
        int w = main.textureWidth, h = main.textureHeight;
        if (acc == null || acc.textureWidth != w || acc.textureHeight != h) {
            if (acc != null) acc.delete();
            acc = new SimpleFramebuffer(w, h, false);
            copy(main, w, h);
            return;
        }
        float a = Math.min(0.92f, Modules.MOTION_BLUR.f("strength") / 100f);
        main.beginWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        // альфа самого кадра бывает 0 (небо), поэтому смешиваем постоянной альфой, а не альфой текстуры
        org.lwjgl.opengl.GL14.glBlendColor(0, 0, 0, a);
        RenderSystem.blendFunc(0x8003, 0x8004); // GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, 1, 0, 1, -1, 1), ProjectionType.ORTHOGRAPHIC);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX);
        RenderSystem.setShaderTexture(0, acc.getColorAttachment());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        b.vertex(0, 0, 0).texture(0, 0);
        b.vertex(1, 0, 0).texture(1, 0);
        b.vertex(1, 1, 0).texture(1, 1);
        b.vertex(0, 1, 0).texture(0, 1);
        BufferRenderer.drawWithGlobalProgram(b.end());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.restoreProjectionMatrix();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        copy(main, w, h);
    }

    /** Текущий кадр -> накопитель (быстрое копирование видеокартой). */
    private static void copy(Framebuffer main, int w, int h) {
        GlStateManager._glBindFramebuffer(0x8CA8, main.fbo); // GL_READ_FRAMEBUFFER
        GlStateManager._glBindFramebuffer(0x8CA9, acc.fbo); // GL_DRAW_FRAMEBUFFER
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, 0x4000, 0x2600); // GL_COLOR_BUFFER_BIT, GL_NEAREST
        main.beginWrite(true);
    }
}
