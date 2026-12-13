package dev.overvisuals.visual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

/**
 * Размытие в движении: к новому кадру подмешивается накопленная картинка прошлых кадров.
 * Работает после отрисовки мира, интерфейс не размывается.
 */
public final class MotionBlur {
    private MotionBlur() { }

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of("overvisuals", "pipeline/motion_blur"))
            .withVertexShader(Identifier.of("overvisuals", "core/ov_screen"))
            .withFragmentShader(Identifier.of("overvisuals", "core/ov_blend"))
            .withSampler("Sampler0")
            .withUniform("OvBlend", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();
    private static GpuTexture acc;
    private static GpuTextureView accView;
    private static GpuBuffer ubo;
    private static boolean broken;

    private static void free() {
        if (accView != null) accView.close();
        if (acc != null) acc.close();
        acc = null;
        accView = null;
    }

    public static void apply() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Modules.MOTION_BLUR.enabled || mc.world == null || broken) {
            free();
            return;
        }
        try {
            Framebuffer main = mc.getFramebuffer();
            int w = main.textureWidth, h = main.textureHeight;
            var dev = RenderSystem.getDevice();
            var enc = dev.createCommandEncoder();
            if (acc == null || acc.getWidth(0) != w || acc.getHeight(0) != h) {
                free();
                acc = dev.createTexture(() -> "Over Visuals motion blur", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, w, h, 1, 1);
                accView = dev.createTextureView(acc);
                enc.copyTextureToTexture(main.getColorAttachment(), acc, 0, 0, 0, 0, 0, w, h);
                return;
            }
            if (ubo == null) ubo = dev.createBuffer(() -> "Over Visuals motion blur", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
            float a = Math.min(0.92f, Modules.MOTION_BLUR.f("strength") / 100f);
            try (MemoryStack st = MemoryStack.stackPush()) {
                ByteBuffer bb = st.malloc(16);
                Std140Builder.intoBuffer(bb).putVec4(a, 0, 0, 0);
                bb.rewind();
                enc.writeToBuffer(ubo.slice(), bb);
            }
            try (RenderPass pass = enc.createRenderPass(() -> "Over Visuals motion blur", main.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(PIPELINE);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("OvBlend", ubo);
                pass.bindTexture("Sampler0", accView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.draw(0, 3);
            }
            enc.copyTextureToTexture(main.getColorAttachment(), acc, 0, 0, 0, 0, 0, w, h);
        } catch (Throwable t) {
            broken = true;
            free();
            System.err.println("[Over Visuals] Motion Blur выключен: " + t);
        }
    }
}
