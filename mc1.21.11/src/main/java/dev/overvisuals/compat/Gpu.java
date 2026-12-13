package dev.overvisuals.compat;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BuiltBuffer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Consumer;

/** Рисование своими конвейерами на 1.21.11 (вместо старого RenderSystem.setShader + BufferRenderer). */
public final class Gpu {
    private Gpu() { }

    /** Готовый буфер вершин в основной кадр. extra - свои uniform-блоки и текстуры. */
    public static void draw(RenderPipeline pipeline, BuiltBuffer built, Matrix4f modelView, Vector4f color, Consumer<RenderPass> extra) {
        if (built == null) return;
        try (built) {
            GpuBufferSlice dyn = RenderSystem.getDynamicUniforms().write(modelView, color, new Vector3f(), new Matrix4f());
            GpuBuffer vb = pipeline.getVertexFormat().uploadImmediateVertexBuffer(built.getBuffer());
            RenderSystem.ShapeIndexBuffer seq = RenderSystem.getSequentialBuffer(built.getDrawParameters().mode());
            int count = built.getDrawParameters().indexCount();
            GpuBuffer ib = seq.getIndexBuffer(count);
            Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
            GpuTextureView depth = fb.useDepthAttachment ? fb.getDepthAttachmentView() : null;
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                    .createRenderPass(() -> "Over Visuals", fb.getColorAttachmentView(), OptionalInt.empty(), depth, OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", dyn);
                if (extra != null) extra.accept(pass);
                pass.setVertexBuffer(0, vb);
                pass.setIndexBuffer(ib, seq.getIndexType());
                pass.drawIndexed(0, 0, count, 1);
            }
        }
    }

    /** Полноэкранный треугольник (вершины строит сам шейдер из gl_VertexID). */
    public static void fullscreen(RenderPipeline pipeline, Consumer<RenderPass> extra) {
        Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "Over Visuals fullscreen", fb.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            if (extra != null) extra.accept(pass);
            pass.draw(0, 3);
        }
    }
}
