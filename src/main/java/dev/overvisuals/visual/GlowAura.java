package dev.overvisuals.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.overvisuals.core.Module;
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
import org.lwjgl.opengl.GL11;

/**
 * Свечение-«аура» вокруг силуэта: руки и предметы (GlowAura) или цель (Target ESP, режим «Аура»).
 *
 * Как устроено (один цельный ореол, без копий контура):
 * 1. Силуэт рисуется в маску полного разрешения (руки и предметы вместе - общий контур без шва).
 * 2. Маска расширяется (dilation) и уменьшается вдвое.
 * 3. Раздельное гауссово размытие в двух масштабах: узкое (яркая зона у края, 1/2 разрешения)
 *    и широкое (мягкий ореол, 1/4 разрешения).
 * 4. Один проход сборки на экран: свечение только снаружи маски, плавный экспоненциальный спад.
 */
public final class GlowAura {
    private GlowAura() { }

    private static ShaderProgramKey key(String name) {
        return new ShaderProgramKey(Identifier.of("overvisuals", "core/" + name), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    }

    private static final ShaderProgramKey COMPOSITE = key("ov_glow");
    private static final ShaderProgramKey DILATE = key("ov_glow_dilate");
    private static final ShaderProgramKey BLUR = key("ov_glow_blur");

    /** mask - силуэт; dil - расширенная маска (1/2); nearA/nearB - узкое размытие (1/2); wideA/wideB - широкое (1/4). */
    private static SimpleFramebuffer mask, dil, nearA, nearB, wideA, wideB;
    /** Сейчас идёт отрисовка силуэта. */
    public static boolean capturing;
    /** В этом кадре силуэт рук и предметов уже снят. */
    public static boolean handReady;
    private static boolean broken, writing;
    private static float smokeSpeed = 1f;

    private static boolean chamsHand() { return Modules.CHAMS.enabled && Modules.CHAMS.on("hand"); }

    public static boolean handOn() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return (Modules.GLOW_AURA.enabled || Modules.HAND_SHADER.enabled || chamsHand()) && !broken && mc.player != null && mc.options.getPerspective().isFirstPerson();
    }

    /** Буфер, в который сейчас должны рисовать слои игры (null - обычный экран). */
    public static Framebuffer target() {
        return writing ? mask : null;
    }

    private static SimpleFramebuffer make(SimpleFramebuffer fb, int w, int h, boolean depth) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        if (fb == null) {
            fb = new SimpleFramebuffer(w, h, depth);
            fb.setClearColor(0, 0, 0, 0);
            fb.setTexFilter(depth ? GL11.GL_NEAREST : GL11.GL_LINEAR); // маска резкая, размытия - плавные
        } else if (fb.textureWidth != w || fb.textureHeight != h) {
            fb.resize(w, h);
            fb.setTexFilter(depth ? GL11.GL_NEAREST : GL11.GL_LINEAR);
        }
        return fb;
    }

    private static void ensure() {
        var win = MinecraftClient.getInstance().getWindow();
        int fw = win.getFramebufferWidth(), fh = win.getFramebufferHeight();
        mask = make(mask, fw, fh, true);
        dil = make(dil, fw / 2, fh / 2, false);
        nearA = make(nearA, fw / 2, fh / 2, false);
        nearB = make(nearB, fw / 2, fh / 2, false);
        wideA = make(wideA, fw / 4, fh / 4, false);
        wideB = make(wideB, fw / 4, fh / 4, false);
    }

    /** Начать рисовать силуэт в маску. */
    public static void begin() {
        ensure();
        mask.setClearColor(0, 0, 0, 0);
        mask.clear();
        mask.beginWrite(true);
        writing = true;
    }

    /** Вернуться к обычному экрану игры. */
    public static void end() {
        writing = false;
        MinecraftClient.getInstance().getFramebuffer().beginWrite(true);
    }

    /** Наложить ауру снятого силуэта на экран. radius - ширина ореола в пикселях при высоте окна 1080. */
    public static void composite(int color, float radius, float strength) {
        composite(color, radius, strength, 0f);
    }

    /** smoke 0..1 - сила эффекта дыма (ореол клубится и поднимается вверх, цвет тот же). */
    public static void composite(int color, float radius, float strength, float smoke) {
        if (mask == null || broken) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            float scale = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 1080f);
            float r = Math.max(4f, radius * scale); // ширина ореола в пикселях экрана
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();

            // 1) расширение маски и уменьшение вдвое
            pass(dil, DILATE, p -> {
                set(p, "TexelSize", 1f / mask.textureWidth, 1f / mask.textureHeight);
                set(p, "Radius", Math.max(1f, r * 0.08f));
            }, mask.getColorAttachment());
            // 2) узкое размытие: яркая полоса у края (sigma в пикселях буфера 1/2)
            float nearSigma = Math.max(1f, r * 0.16f / 2f);
            blur(dil, nearA, nearSigma, 1, 0);
            blur(nearA, nearB, nearSigma, 0, 1);
            // 3) широкое размытие: мягкий ореол (по X из 1/2 в 1/4, по Y внутри 1/4)
            float wide = r * 0.8f;
            blur(dil, wideA, Math.max(1f, wide / 2f), 1, 0);
            blur(wideA, wideB, Math.max(1f, wide / 4f), 0, 1);

            // 4) сборка на экран одним проходом
            mc.getFramebuffer().beginWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            ShaderProgram p = RenderSystem.setShader(COMPOSITE);
            if (p == null) throw new IllegalStateException("нет шейдера ov_glow");
            RenderSystem.setShaderTexture(0, mask.getColorAttachment());
            RenderSystem.setShaderTexture(1, nearB.getColorAttachment());
            RenderSystem.setShaderTexture(2, wideB.getColorAttachment());
            set(p, "GlowColor", ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, 1f);
            set(p, "Strength", strength);
            set(p, "Smoke", smoke);
            set(p, "Time", (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f * Math.max(0.05f, smokeSpeed));
            set(p, "Aspect", mc.getWindow().getFramebufferWidth() / (float) Math.max(1, mc.getWindow().getFramebufferHeight()));
            quad();
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] GlowAura выключена: " + t);
        } finally {
            for (int i = 0; i < 3; i++) RenderSystem.setShaderTexture(i, 0);
            mc.getFramebuffer().beginWrite(true);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void blur(SimpleFramebuffer src, SimpleFramebuffer dst, float sigma, float dx, float dy) {
        pass(dst, BLUR, p -> {
            set(p, "TexelSize", 1f / src.textureWidth, 1f / src.textureHeight);
            set(p, "Direction", dx, dy);
            set(p, "Sigma", sigma);
        }, src.getColorAttachment());
    }

    /** Полноэкранный проход без смешивания: целиком перезаписывает буфер dst. */
    private static void pass(SimpleFramebuffer dst, ShaderProgramKey key, java.util.function.Consumer<ShaderProgram> uniforms, int texture) {
        dst.beginWrite(true);
        RenderSystem.disableBlend();
        ShaderProgram p = RenderSystem.setShader(key);
        if (p == null) throw new IllegalStateException("нет шейдера " + key);
        RenderSystem.setShaderTexture(0, texture);
        uniforms.accept(p);
        quad();
    }

    private static void quad() {
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        b.vertex(-1, -1, 0).texture(0, 0);
        b.vertex(1, -1, 0).texture(1, 0);
        b.vertex(1, 1, 0).texture(1, 1);
        b.vertex(-1, 1, 0).texture(0, 1);
        BufferRenderer.drawWithGlobalProgram(b.end());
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

    private static final ShaderProgramKey HAND = key("ov_hand");
    private static final long START = System.nanoTime();

    /** Hand Shader: эффект поверх силуэта рук. */
    private static void handShader() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Module m = Modules.HAND_SHADER;
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            mc.getFramebuffer().beginWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            ShaderProgram p = RenderSystem.setShader(HAND);
            if (p == null) throw new IllegalStateException("нет шейдера ov_hand");
            RenderSystem.setShaderTexture(0, mask.getColorAttachment());
            int c = m.color();
            set(p, "Tint", ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, m.i("mode"));
            float h = Math.max(1, mc.getWindow().getFramebufferHeight());
            set(p, "Params", m.f("power") / 100f, (System.nanoTime() - START) / 1e9f % 3600f * m.f("speed") / 100f,
                    mc.getWindow().getFramebufferWidth() / h, h);
            quad();
        } catch (Throwable t) {
            System.err.println("[Over Visuals] Hand Shader: " + t);
            Modules.HAND_SHADER.enabled = false;
        } finally {
            RenderSystem.setShaderTexture(0, 0);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static final ShaderProgramKey CHAMS = key("ov_chams");

    /** Chams: силуэт из маски закрашивается; world - сравнивать с глубиной мира (тело за блоком не видно). */
    private static void chams(boolean world) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            Module m = Modules.CHAMS;
            int a = m.color(), b = m.color("second");
            dev.overvisuals.ui.Proj.begin(mc);
            float[] v = {(a >> 16 & 255) / 255f, (a >> 8 & 255) / 255f, (a & 255) / 255f, dev.overvisuals.ui.Proj.m00(),
                    (b >> 16 & 255) / 255f, (b >> 8 & 255) / 255f, (b & 255) / 255f, dev.overvisuals.ui.Proj.m11(),
                    m.i("view") == 0 ? 5 : m.i("view") - 1, m.f("power") / 100f, m.f("rim") / 100f, (System.nanoTime() - START) / 1e9f % 3600f * m.f("speed") / 100f,
                    mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight(), PostParams.far(mc), world ? 1 : 0};
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            mc.getFramebuffer().beginWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            ShaderProgram p = RenderSystem.setShader(CHAMS);
            if (p == null) throw new IllegalStateException("нет шейдера ov_chams");
            RenderSystem.setShaderTexture(0, mask.getColorAttachment());
            RenderSystem.setShaderTexture(1, mask.getDepthAttachment());
            RenderSystem.setShaderTexture(2, world ? mc.getFramebuffer().getDepthAttachment() : mask.getDepthAttachment());
            String[] names = {"First", "Second", "Params", "Screen"};
            for (int i = 0; i < 4; i++) set(p, names[i], v[i * 4], v[i * 4 + 1], v[i * 4 + 2], v[i * 4 + 3]);
            quad();
        } catch (Throwable t) {
            System.err.println("[Over Visuals] Chams: " + t);
            Modules.CHAMS.enabled = false;
        } finally {
            for (int i = 0; i < 3; i++) RenderSystem.setShaderTexture(i, 0);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    /** Chams: своё тело от третьего лица. */
    public static void body(float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Modules.CHAMS.enabled || !Modules.CHAMS.on("body") || broken || capturing || mc.player == null || mc.player.isSpectator()
                || mc.options.getPerspective().isFirstPerson() || dev.overvisuals.car.Cars.hidePlayer()) return;
        if (capture(java.util.List.of(mc.player), delta)) chams(true);
    }

    /** После того как руки нарисованы - накладываем ауру. */
    public static void afterHand() {
        if (!handReady) return;
        handReady = false;
        if (Modules.HAND_SHADER.enabled && mask != null) handShader();
        if (chamsHand() && mask != null) chams(false);
        if (!Modules.GLOW_AURA.enabled) return;
        Module m = Modules.GLOW_AURA;
        smokeSpeed = m.f("smokespeed") / 100f;
        composite(m.color(), m.f("radius"), m.f("power") / 100f,
                m.on("smoke") ? m.f("smokeamt") / 100f : 0f);
    }

    /** Target ESP «Аура»: свечение вокруг всей модели цели. */
    public static void target(net.minecraft.entity.LivingEntity t, float delta, int color, float size) {
        if (!capture(ServerModels.withParts(t), delta)) return;
        Module g = Modules.GLOW_AURA; // дым настраивается в GlowAura и работает и здесь
        smokeSpeed = g.f("smokespeed") / 100f;
        composite(color, 26f * size, 1f, g.on("smoke") ? g.f("smokeamt") / 100f : 0f);
    }

    /** «Аура» вокруг фигуры в интерфейсе: draw рисует её силуэт. */
    static void preview(Runnable draw, int color, float size) {
        if (broken || capturing) return;
        try {
            capturing = true;
            begin();
            draw.run();
        } catch (Throwable e) {
            broken = true;
            System.err.println("[Over Visuals] Аура выключена: " + e);
        } finally {
            capturing = false;
            end();
        }
        Module g = Modules.GLOW_AURA;
        smokeSpeed = g.f("smokespeed") / 100f;
        composite(color, 26f * size, 1f, g.on("smoke") ? g.f("smokeamt") / 100f : 0f);
    }

    /** Рисует существ в маску: цвет и глубина. */
    private static boolean capture(java.util.Collection<? extends net.minecraft.entity.Entity> who, float delta) {
        if (broken || capturing) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        var imm = mc.getBufferBuilders().getEntityVertexConsumers();
        try {
            imm.draw();
            capturing = true;
            begin();
            var cam = mc.gameRenderer.getCamera().getPos();
            var disp = mc.getEntityRenderDispatcher();
            disp.setRenderShadows(false); // тень под ногами не должна попадать в силуэт ауры
            for (var e : who) {
                var pos = e.getLerpedPos(delta);
                disp.render(e, pos.x - cam.x, pos.y - cam.y, pos.z - cam.z, delta,
                        new net.minecraft.client.util.math.MatrixStack(), imm, disp.getLight(e, delta));
            }
            imm.draw();
        } catch (Throwable e) {
            broken = true;
            System.err.println("[Over Visuals] Аура цели выключена: " + e);
        } finally {
            mc.getEntityRenderDispatcher().setRenderShadows(mc.options.getEntityShadows().getValue());
            capturing = false;
            end();
        }
        return !broken;
    }
}
