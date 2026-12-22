package dev.overvisuals.visual;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

/** «Шейдеры»: один полноэкранный проход по готовому кадру мира (до рук и интерфейса). */
public final class Shaders {
    private Shaders() { }

    private static final ShaderProgramKey KEY = new ShaderProgramKey(Identifier.of("overvisuals", "core/ov_post"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    private static SimpleFramebuffer copy;
    private static boolean broken;
    private static final long START = System.nanoTime();

    public static void apply() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!PostParams.active() || broken || mc.world == null) {
            if (copy != null) {
                copy.delete();
                copy = null;
            }
            Mirror.free();
            return;
        }
        Mirror.render(mc, dev.overvisuals.Compat.tickDelta());
        Framebuffer main = mc.getFramebuffer();
        int w = main.textureWidth, h = main.textureHeight;
        try {
            if (copy == null) {
                copy = new SimpleFramebuffer(w, h, true);
                copy.setTexFilter(org.lwjgl.opengl.GL11.GL_LINEAR);
            } else if (copy.textureWidth != w || copy.textureHeight != h) {
                copy.resize(w, h);
                copy.setTexFilter(org.lwjgl.opengl.GL11.GL_LINEAR);
            }
            // кадр и глубина -> копия (видеокарта копирует сама)
            GlStateManager._glBindFramebuffer(0x8CA8, main.fbo);
            GlStateManager._glBindFramebuffer(0x8CA9, copy.fbo);
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, 0x4000, 0x2601); // цвет, GL_LINEAR
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, 0x100, 0x2600); // глубина, GL_NEAREST
            main.beginWrite(true);

            float time = (System.nanoTime() - START) / 1e9f % 1000f;
            float[] v = PostParams.effects(), sun = PostParams.sun(mc), g = PostParams.ground(mc, time), e = PostParams.extra(mc);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            ShaderProgram p = RenderSystem.setShader(KEY);
            if (p == null) throw new IllegalStateException("нет шейдера ov_post");
            RenderSystem.setShaderTexture(0, copy.getColorAttachment());
            RenderSystem.setShaderTexture(1, copy.getDepthAttachment());
            RenderSystem.setShaderTexture(2, Mirror.ready ? Mirror.texture() : copy.getColorAttachment());
            set(p, "InSize", w, h);
            set(p, "NearFar", 0.05f, PostParams.far(mc));
            set(p, "P1", v[0], v[1], v[2], v[3]);
            set(p, "P2", v[4], v[5], v[6], v[7]);
            set(p, "P3", v[8], v[9], v[10], (System.nanoTime() - START) / 1e9f % 1000f);
            set(p, "Sun", sun[0], sun[1], sun[2], sun[3]);
            set(p, "G1", g[0], g[1], g[2], g[3]);
            set(p, "G2", g[4], g[5], g[6], g[7]);
            set(p, "G3", g[8], g[9], g[10], g[11]);
            set(p, "G4", e[0], e[1], e[2], e[3]);
            set(p, "G5", e[4], e[5], e[6], e[7]);
            set(p, "S1", e[8], e[9], e[10], e[11]);
            set(p, "S2", e[12], e[13], e[14], e[15]);
            BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
            b.vertex(-1, -1, 0).texture(0, 0);
            b.vertex(1, -1, 0).texture(1, 0);
            b.vertex(1, 1, 0).texture(1, 1);
            b.vertex(-1, 1, 0).texture(0, 1);
            BufferRenderer.drawWithGlobalProgram(b.end());
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Шейдеры выключены: " + t);
        } finally {
            RenderSystem.setShaderTexture(0, 0);
            RenderSystem.setShaderTexture(1, 0);
            RenderSystem.setShaderTexture(2, 0);
            main.beginWrite(true);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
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
