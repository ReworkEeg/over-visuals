package dev.overvisuals.visual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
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

/** «Шейдеры»: один полноэкранный проход по готовому кадру мира (до рук и интерфейса). Версия для 1.21.11. */
public final class Shaders {
    private Shaders() { }

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of("overvisuals", "pipeline/post"))
            .withVertexShader(Identifier.of("overvisuals", "core/ov_screen"))
            .withFragmentShader(Identifier.of("overvisuals", "core/ov_post"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withUniform("OvPost", UniformType.UNIFORM_BUFFER)
            .withoutBlend()
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();
    private static GpuTexture color, depth;
    private static GpuTextureView colorView, depthView;
    private static GpuBuffer ubo;
    private static boolean broken;
    private static final long START = System.nanoTime();

    private static void free() {
        if (colorView != null) colorView.close();
        if (color != null) color.close();
        if (depthView != null) depthView.close();
        if (depth != null) depth.close();
        color = depth = null;
        colorView = depthView = null;
    }

    public static void apply() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!PostParams.active() || broken || mc.world == null) {
            free();
            Mirror.free();
            return;
        }
        try {
            Mirror.render(mc, dev.overvisuals.Compat.tickDelta());
            Framebuffer main = mc.getFramebuffer();
            int w = main.textureWidth, h = main.textureHeight;
            var dev = RenderSystem.getDevice();
            var enc = dev.createCommandEncoder();
            if (color == null || color.getWidth(0) != w || color.getHeight(0) != h) {
                free();
                color = dev.createTexture(() -> "Over Visuals post color", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, w, h, 1, 1);
                colorView = dev.createTextureView(color);
                depth = dev.createTexture(() -> "Over Visuals post depth", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.DEPTH32, w, h, 1, 1);
                depthView = dev.createTextureView(depth);
            }
            enc.copyTextureToTexture(main.getColorAttachment(), color, 0, 0, 0, 0, 0, w, h);
            enc.copyTextureToTexture(main.getDepthAttachment(), depth, 0, 0, 0, 0, 0, w, h);
            if (ubo == null) ubo = dev.createBuffer(() -> "Over Visuals post", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 192);
            float time = (System.nanoTime() - START) / 1e9f % 1000f;
            float[] v = PostParams.effects(), sun = PostParams.sun(mc), g = PostParams.ground(mc, time), e = PostParams.extra(mc);
            try (MemoryStack st = MemoryStack.stackPush()) {
                ByteBuffer bb = st.malloc(192);
                Std140Builder.intoBuffer(bb)
                        .putVec4(w, h, 0.05f, PostParams.far(mc))
                        .putVec4(v[0], v[1], v[2], v[3])
                        .putVec4(v[4], v[5], v[6], v[7])
                        .putVec4(v[8], v[9], v[10], (System.nanoTime() - START) / 1e9f % 1000f)
                        .putVec4(sun[0], sun[1], sun[2], sun[3])
                        .putVec4(g[0], g[1], g[2], g[3])
                        .putVec4(g[4], g[5], g[6], g[7])
                        .putVec4(g[8], g[9], g[10], g[11])
                        .putVec4(e[0], e[1], e[2], e[3])
                        .putVec4(e[4], e[5], e[6], e[7])
                        .putVec4(e[8], e[9], e[10], e[11])
                        .putVec4(e[12], e[13], e[14], e[15]);
                bb.rewind();
                enc.writeToBuffer(ubo.slice(), bb);
            }
            try (RenderPass pass = enc.createRenderPass(() -> "Over Visuals post", main.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(PIPELINE);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("OvPost", ubo);
                pass.bindTexture("Sampler0", colorView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                pass.bindTexture("Sampler1", depthView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.bindTexture("Sampler2", Mirror.ready ? Mirror.view() : colorView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                pass.draw(0, 3);
            }
        } catch (Throwable t) {
            broken = true;
            free();
            System.err.println("[Over Visuals] Шейдеры выключены: " + t);
        }
    }
}
