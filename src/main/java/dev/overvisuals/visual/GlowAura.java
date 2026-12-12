package dev.overvisuals.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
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
import org.lwjgl.opengl.GL11;

/**
 * Свечение-«аура» вокруг силуэта: предмет в руке (GlowAura) или цель (Target ESP, режим «Аура»).
 * Силуэт рисуется в отдельный буфер, потом шейдер размывает его края и накладывает цветной ореол с белой каймой.
 */
public final class GlowAura {
    private GlowAura() { }

    private static final ShaderProgramKey KEY = new ShaderProgramKey(Identifier.of("overvisuals", "core/ov_glow"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    private static SimpleFramebuffer fb;
    /** Сейчас идёт отрисовка силуэта (руки не рисуем, только предметы). */
    public static boolean capturing;
    /** В этом кадре силуэт предметов в руке уже снят. */
    public static boolean handReady;
    private static boolean broken;

    public static boolean handOn() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return Modules.GLOW_AURA.enabled && !broken && mc.player != null && mc.options.getPerspective().isFirstPerson();
    }

    private static void ensure() {
        var w = MinecraftClient.getInstance().getWindow();
        int fw = Math.max(1, w.getFramebufferWidth()), fh = Math.max(1, w.getFramebufferHeight());
        if (fb == null) {
            fb = new SimpleFramebuffer(fw, fh, true);
            fb.setClearColor(0, 0, 0, 0);
        } else if (fb.textureWidth != fw || fb.textureHeight != fh) fb.resize(fw, fh);
    }

    private static boolean writing;

    /** Буфер, в который сейчас должны рисовать слои игры (null - обычный экран). */
    public static net.minecraft.client.gl.Framebuffer target() {
        return writing ? fb : null;
    }

    /** Начать рисовать силуэт в свой буфер. */
    public static void begin() {
        ensure();
        fb.setClearColor(0, 0, 0, 0);
        fb.clear();
        fb.beginWrite(true);
        writing = true;
    }

    /** Вернуться к обычному экрану игры. */
    public static void end() {
        writing = false;
        MinecraftClient.getInstance().getFramebuffer().beginWrite(true);
    }

    /** Наложить свечение снятого силуэта на экран. radius - в пикселях при высоте окна 1080. */
    public static void composite(int color, float radius, float strength) {
        if (fb == null || broken) return;
        try {
            var win = MinecraftClient.getInstance().getWindow();
            float scale = Math.max(0.8f, win.getFramebufferHeight() / 1080f);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            ShaderProgram p = RenderSystem.setShader(KEY);
            if (p == null) {
                broken = true;
                return;
            }
            RenderSystem.setShaderTexture(0, fb.getColorAttachment());
            set(p, "GlowColor", ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, 1f);
            set(p, "TexelSize", 1f / fb.textureWidth, 1f / fb.textureHeight);
            set(p, "Radius", Math.max(1f, radius * scale));
            set(p, "Strength", strength);
            BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
            b.vertex(-1, -1, 0).texture(0, 0);
            b.vertex(1, -1, 0).texture(1, 0);
            b.vertex(1, 1, 0).texture(1, 1);
            b.vertex(-1, 1, 0).texture(0, 1);
            BufferRenderer.drawWithGlobalProgram(b.end());
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] GlowAura выключена: " + t);
        } finally {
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
            default -> u.set(v[0], v[1], v[2], v[3]);
        }
    }

    /** После того как рука нарисована - накладываем свечение предмета. */
    public static void afterHand() {
        if (!handReady) return;
        handReady = false;
        Module m = Modules.GLOW_AURA;
        composite(m.color(), m.f("radius"), m.f("power") / 100f);
    }

    /** Target ESP «Аура»: свечение вокруг всей модели цели. */
    public static void target(net.minecraft.entity.LivingEntity t, float delta, int color, float size) {
        if (broken || capturing) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        var imm = mc.getBufferBuilders().getEntityVertexConsumers();
        try {
            imm.draw();
            capturing = true;
            begin();
            var cam = mc.gameRenderer.getCamera().getPos();
            var pos = t.getLerpedPos(delta);
            var disp = mc.getEntityRenderDispatcher();
            disp.render(t, pos.x - cam.x, pos.y - cam.y, pos.z - cam.z, delta,
                    new net.minecraft.client.util.math.MatrixStack(), imm, disp.getLight(t, delta));
            imm.draw();
        } catch (Throwable e) {
            broken = true;
            System.err.println("[Over Visuals] Аура цели выключена: " + e);
        } finally {
            capturing = false;
            end();
        }
        composite(color, 18f * size, 1f);
    }
}
