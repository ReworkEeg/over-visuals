package dev.overvisuals.visual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

/**
 * Свечение-«аура» вокруг силуэта: руки и предметы (GlowAura) или цель (Target ESP, режим «Аура»). Версия для 1.21.11.
 * 1. Силуэт рисуется в свою текстуру-маску (подмена цели вывода игры).
 * 2. Маска расширяется и уменьшается вдвое, 3. размывается в двух масштабах,
 * 4. один проход сборки на экран: свечение только снаружи силуэта.
 */
public final class GlowAura {
    private GlowAura() { }

    private static RenderPipeline pipe(String name, int samplers, boolean blend) {
        RenderPipeline.Builder b = RenderPipeline.builder()
                .withLocation(Identifier.of("overvisuals", "pipeline/" + name))
                .withVertexShader(Identifier.of("overvisuals", "core/ov_screen"))
                .withFragmentShader(Identifier.of("overvisuals", "core/" + name))
                .withUniform("OvGlow", UniformType.UNIFORM_BUFFER)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false)
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES);
        for (int i = 0; i < samplers; i++) b.withSampler("Sampler" + i);
        if (blend) b.withBlend(BlendFunction.TRANSLUCENT);
        else b.withoutBlend();
        return b.build();
    }

    private static final RenderPipeline COMPOSITE = pipe("ov_glow", 3, true);
    private static final RenderPipeline DILATE = pipe("ov_glow_dilate", 1, false);
    private static final RenderPipeline BLUR = pipe("ov_glow_blur", 1, false);

    /** Буфер-текстура: цвет (+ глубина у маски). */
    private static final class Target {
        GpuTexture color, depth;
        GpuTextureView colorView, depthView;
        int w, h;

        void ensure(String name, int w, int h, boolean withDepth) {
            w = Math.max(1, w);
            h = Math.max(1, h);
            if (color != null && this.w == w && this.h == h) return;
            close();
            this.w = w;
            this.h = h;
            var dev = RenderSystem.getDevice();
            color = dev.createTexture(() -> "Over Visuals " + name, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST,
                    TextureFormat.RGBA8, w, h, 1, 1);
            colorView = dev.createTextureView(color);
            if (withDepth) {
                depth = dev.createTexture(() -> "Over Visuals " + name + " depth", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST,
                        TextureFormat.DEPTH32, w, h, 1, 1);
                depthView = dev.createTextureView(depth);
            }
        }

        void close() {
            if (colorView != null) colorView.close();
            if (color != null) color.close();
            if (depthView != null) depthView.close();
            if (depth != null) depth.close();
            color = depth = null;
            colorView = depthView = null;
        }
    }

    private static final Target mask = new Target(), dil = new Target(), nearA = new Target(), nearB = new Target(), wideA = new Target(), wideB = new Target();
    private static final GpuBuffer[] ubos = new GpuBuffer[6];
    /** Сейчас идёт отрисовка силуэта. */
    public static boolean capturing;
    /** В этом кадре силуэт рук и предметов уже снят. */
    public static boolean handReady;
    private static boolean broken;
    private static float smokeSpeed = 1f;

    private static boolean chamsHand() { return Modules.CHAMS.enabled && Modules.CHAMS.on("hand"); }

    public static boolean handOn() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return (Modules.GLOW_AURA.enabled || Modules.HAND_SHADER.enabled || chamsHand()) && !broken && mc.player != null && mc.options.getPerspective().isFirstPerson();
    }

    private static void ensure() {
        var win = MinecraftClient.getInstance().getWindow();
        int fw = win.getFramebufferWidth(), fh = win.getFramebufferHeight();
        mask.ensure("glow mask", fw, fh, true);
        dil.ensure("glow dilate", fw / 2, fh / 2, false);
        nearA.ensure("glow near A", fw / 2, fh / 2, false);
        nearB.ensure("glow near B", fw / 2, fh / 2, false);
        wideA.ensure("glow wide A", fw / 4, fh / 4, false);
        wideB.ensure("glow wide B", fw / 4, fh / 4, false);
        for (int i = 0; i < ubos.length; i++) {
            final int k = i;
            if (ubos[i] == null) ubos[i] = RenderSystem.getDevice().createBuffer(() -> "Over Visuals glow " + k,
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32);
        }
    }

    /** Начать рисовать силуэт в маску: всё, что рисует игра, уходит в неё. */
    public static void begin() {
        ensure();
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(mask.color, 0, mask.depth, 1.0);
        RenderSystem.outputColorTextureOverride = mask.colorView;
        RenderSystem.outputDepthTextureOverride = mask.depthView;
    }

    /** Вернуться к обычному экрану игры. */
    public static void end() {
        RenderSystem.outputColorTextureOverride = null;
        RenderSystem.outputDepthTextureOverride = null;
    }

    private static GpuBuffer ubo(int i, float a0, float a1, float a2, float a3, float b0, float b1, float b2, float b3) {
        try (MemoryStack st = MemoryStack.stackPush()) {
            ByteBuffer bb = st.malloc(32);
            Std140Builder.intoBuffer(bb).putVec4(a0, a1, a2, a3).putVec4(b0, b1, b2, b3);
            bb.rewind();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(ubos[i].slice(), bb);
        }
        return ubos[i];
    }

    private static void pass(RenderPipeline p, GpuTextureView dst, GpuBuffer u, GpuTextureView... src) {
        CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = enc.createRenderPass(() -> "Over Visuals glow", dst, OptionalInt.of(0))) {
            pass.setPipeline(p);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("OvGlow", u);
            for (int i = 0; i < src.length; i++)
                pass.bindTexture("Sampler" + i, src[i], RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            pass.draw(0, 3);
        }
    }

    private static void blur(int slot, Target src, Target dst, float sigma, float dx, float dy) {
        pass(BLUR, dst.colorView, ubo(slot, 1f / src.w, 1f / src.h, dx, dy, sigma, 0, 0, 0), src.colorView);
    }

    /** smoke 0..1 - сила эффекта дыма (ореол клубится и поднимается вверх, цвет тот же). */
    public static void composite(int color, float radius, float strength, float smoke) {
        if (mask.color == null || broken) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            float scale = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 1080f);
            float r = Math.max(4f, radius * scale);
            pass(DILATE, dil.colorView, ubo(0, 1f / mask.w, 1f / mask.h, Math.max(1f, r * 0.08f), 0, 0, 0, 0, 0), mask.colorView);
            float nearSigma = Math.max(1f, r * 0.16f / 2f);
            blur(1, dil, nearA, nearSigma, 1, 0);
            blur(2, nearA, nearB, nearSigma, 0, 1);
            float wide = r * 0.8f;
            blur(3, dil, wideA, Math.max(1f, wide / 2f), 1, 0);
            blur(4, wideA, wideB, Math.max(1f, wide / 4f), 0, 1);
            float time = (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000f * Math.max(0.05f, smokeSpeed);
            float aspect = mc.getWindow().getFramebufferWidth() / (float) Math.max(1, mc.getWindow().getFramebufferHeight());
            GpuBuffer u = ubo(5, ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, 1f, strength, smoke, time, aspect);
            CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass pass = enc.createRenderPass(() -> "Over Visuals glow composite", out != null ? out : mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(COMPOSITE);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("OvGlow", u);
                var sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
                pass.bindTexture("Sampler0", mask.colorView, sampler);
                pass.bindTexture("Sampler1", nearB.colorView, sampler);
                pass.bindTexture("Sampler2", wideB.colorView, sampler);
                pass.draw(0, 3);
            }
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] GlowAura выключена: " + t);
        }
    }

    private static final RenderPipeline HAND = RenderPipeline.builder()
            .withLocation(Identifier.of("overvisuals", "pipeline/ov_hand"))
            .withVertexShader(Identifier.of("overvisuals", "core/ov_screen"))
            .withFragmentShader(Identifier.of("overvisuals", "core/ov_hand"))
            .withUniform("OvHand", UniformType.UNIFORM_BUFFER)
            .withSampler("Sampler0")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();
    private static GpuBuffer handUbo;
    private static final long START = System.nanoTime();

    /** Hand Shader: эффект поверх силуэта рук. */
    private static void handShader() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Module m = Modules.HAND_SHADER;
        try {
            var gpu = RenderSystem.getDevice();
            if (handUbo == null) handUbo = gpu.createBuffer(() -> "Over Visuals hand", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32);
            int c = m.color();
            float h = Math.max(1, mc.getWindow().getFramebufferHeight());
            CommandEncoder enc = gpu.createCommandEncoder();
            try (MemoryStack st = MemoryStack.stackPush()) {
                ByteBuffer bb = st.malloc(32);
                Std140Builder.intoBuffer(bb).putVec4(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, m.i("mode"))
                        .putVec4(m.f("power") / 100f, (System.nanoTime() - START) / 1e9f % 3600f * m.f("speed") / 100f,
                                mc.getWindow().getFramebufferWidth() / h, h);
                bb.rewind();
                enc.writeToBuffer(handUbo.slice(), bb);
            }
            try (RenderPass pass = enc.createRenderPass(() -> "Over Visuals hand shader", mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(HAND);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("OvHand", handUbo);
                pass.bindTexture("Sampler0", mask.colorView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                pass.draw(0, 3);
            }
        } catch (Throwable t) {
            System.err.println("[Over Visuals] Hand Shader: " + t);
            Modules.HAND_SHADER.enabled = false;
        }
    }

    private static final RenderPipeline CHAMS = RenderPipeline.builder()
            .withLocation(Identifier.of("overvisuals", "pipeline/ov_chams"))
            .withVertexShader(Identifier.of("overvisuals", "core/ov_screen"))
            .withFragmentShader(Identifier.of("overvisuals", "core/ov_chams"))
            .withUniform("OvChams", UniformType.UNIFORM_BUFFER)
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();
    private static GpuBuffer chamsUbo;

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
            var gpu = RenderSystem.getDevice();
            if (chamsUbo == null) chamsUbo = gpu.createBuffer(() -> "Over Visuals chams", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 64);
            CommandEncoder enc = gpu.createCommandEncoder();
            try (MemoryStack st = MemoryStack.stackPush()) {
                ByteBuffer bb = st.malloc(64);
                Std140Builder o = Std140Builder.intoBuffer(bb);
                for (int i = 0; i < 16; i += 4) o.putVec4(v[i], v[i + 1], v[i + 2], v[i + 3]);
                bb.rewind();
                enc.writeToBuffer(chamsUbo.slice(), bb);
            }
            try (RenderPass pass = enc.createRenderPass(() -> "Over Visuals chams", mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(CHAMS);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("OvChams", chamsUbo);
                var near = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
                pass.bindTexture("Sampler0", mask.colorView, near);
                pass.bindTexture("Sampler1", mask.depthView, near);
                pass.bindTexture("Sampler2", world ? mc.getFramebuffer().getDepthAttachmentView() : mask.depthView, near);
                pass.draw(0, 3);
            }
        } catch (Throwable t) {
            System.err.println("[Over Visuals] Chams: " + t);
            Modules.CHAMS.enabled = false;
        }
    }

    /** Chams: своё тело от третьего лица. */
    public static void body(float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Modules.CHAMS.enabled || !Modules.CHAMS.on("body") || broken || capturing || mc.player == null || mc.player.isSpectator()
                || mc.options.getPerspective().isFirstPerson() || dev.overvisuals.car.Cars.hidePlayer()) return;
        if (capture(java.util.List.of(mc.player), delta)) chams(true);
    }

    /** После того как силуэт рук снят - накладываем ауру. */
    public static void afterHand() {
        if (!handReady) return;
        handReady = false;
        if (Modules.HAND_SHADER.enabled && mask.color != null) handShader();
        if (chamsHand() && mask.color != null) chams(false);
        if (!Modules.GLOW_AURA.enabled) return;
        Module m = Modules.GLOW_AURA;
        smokeSpeed = m.f("smokespeed") / 100f;
        composite(m.color(), m.f("radius"), m.f("power") / 100f, m.on("smoke") ? m.f("smokeamt") / 100f : 0f);
    }

    /** Target ESP «Аура»: свечение вокруг всей модели цели. */
    public static void target(net.minecraft.entity.LivingEntity t, float delta, int color, float size) {
        if (!capture(ServerModels.withParts(t), delta)) return;
        Module g = Modules.GLOW_AURA; // дым настраивается в GlowAura и работает и здесь
        smokeSpeed = g.f("smokespeed") / 100f;
        composite(color, 26f * size, 1f, g.on("smoke") ? g.f("smokeamt") / 100f : 0f);
    }

    /** «Аура» вокруг фигуры в интерфейсе: draw рисует её силуэт; итог ложится туда, куда сейчас рисует интерфейс. */
    static void preview(Runnable draw, int color, float size) {
        if (broken || capturing) return;
        GpuTextureView outColor = RenderSystem.outputColorTextureOverride, outDepth = RenderSystem.outputDepthTextureOverride;
        try {
            capturing = true;
            begin();
            draw.run();
        } catch (Throwable e) {
            broken = true;
            System.err.println("[Over Visuals] Аура выключена: " + e);
        } finally {
            capturing = false;
            RenderSystem.outputColorTextureOverride = outColor;
            RenderSystem.outputDepthTextureOverride = outDepth;
        }
        Module g = Modules.GLOW_AURA;
        smokeSpeed = g.f("smokespeed") / 100f;
        out = outColor;
        try {
            composite(color, 26f * size, 1f, g.on("smoke") ? g.f("smokeamt") / 100f : 0f);
        } finally {
            out = null;
        }
    }

    /** Куда накладывать ауру; null - обычный экран. */
    private static GpuTextureView out;

    /** Рисует существ в маску: цвет и глубина. */
    private static boolean capture(java.util.Collection<? extends net.minecraft.entity.Entity> who, float delta) {
        if (broken || capturing) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        var imm = mc.getBufferBuilders().getEntityVertexConsumers();
        var dispatcher = mc.gameRenderer.getEntityRenderDispatcher();
        try {
            imm.draw();
            capturing = true;
            begin();
            var camera = mc.gameRenderer.getCamera();
            var cam = camera.getCameraPos();
            var camState = new net.minecraft.client.render.state.CameraRenderState();
            camState.initialized = true;
            camState.pos = cam;
            camState.orientation = new org.joml.Quaternionf(camera.getRotation());
            var mgr = mc.getEntityRenderDispatcher();
            for (var e : who) {
                var pos = e.getLerpedPos(delta);
                var state = mgr.getAndUpdateRenderState(e, delta);
                state.shadowPieces.clear(); // тень под ногами не должна попадать в силуэт ауры
                state.displayName = null;
                mgr.render(state, camState, pos.x - cam.x, pos.y - cam.y, pos.z - cam.z, new net.minecraft.client.util.math.MatrixStack(), mc.gameRenderer.getEntityRenderCommandQueue());
            }
            dispatcher.render();
            imm.draw();
        } catch (Throwable e) {
            broken = true;
            System.err.println("[Over Visuals] Аура цели выключена: " + e);
        } finally {
            capturing = false;
            end();
        }
        return !broken;
    }
}
