package dev.overvisuals.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.jetbrains.annotations.Nullable;

/**
 * Одна фигура интерфейса для 1.21.11: набор четырёхугольников (позиция, цвет, при текстуре - UV),
 * которые игра рисует позже вместе с остальным интерфейсом (отложенная отрисовка GUI).
 */
public final class Shape implements SimpleGuiElementRenderState {
    private final RenderPipeline pipeline;
    private final TextureSetup texture;
    private final Matrix3x2f pose;
    private final ScreenRect scissor;
    private float[] data = new float[64];
    private int size;
    private final boolean textured;
    private float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

    private Shape(DrawContext ctx, RenderPipeline pipeline, TextureSetup texture, boolean textured) {
        this.pipeline = pipeline;
        this.texture = texture;
        this.textured = textured;
        this.pose = new Matrix3x2f(ctx.getMatrices());
        this.scissor = ctx.scissorStack.peekLast();
    }

    public static Shape color(DrawContext ctx) {
        return new Shape(ctx, RenderPipelines.GUI, TextureSetup.empty(), false);
    }

    public static Shape textured(DrawContext ctx, Identifier tex) {
        AbstractTexture t = MinecraftClient.getInstance().getTextureManager().getTexture(tex);
        return new Shape(ctx, RenderPipelines.GUI_TEXTURED, TextureSetup.of(t.getGlTextureView(), t.getSampler()), true);
    }

    /** Вершина: x, y, u, v, цвет. Четыре вершины подряд - один четырёхугольник. */
    public Shape v(float x, float y, float u, float vv, int color) {
        if (size + 5 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
        data[size++] = x;
        data[size++] = y;
        data[size++] = u;
        data[size++] = vv;
        data[size++] = Float.intBitsToFloat(color);
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
        return this;
    }

    public Shape v(float x, float y, int color) { return v(x, y, 0, 0, color); }

    public void submit(DrawContext ctx) {
        if (size == 0) return;
        ctx.state.addSimpleElement(this);
    }

    @Override
    public void setupVertices(VertexConsumer vc) {
        for (int i = 0; i < size; i += 5) {
            VertexConsumer c = vc.vertex(pose, data[i], data[i + 1]);
            if (textured) c.texture(data[i + 2], data[i + 3]);
            c.color(Float.floatToRawIntBits(data[i + 4]));
        }
    }

    @Override
    public RenderPipeline pipeline() { return pipeline; }

    @Override
    public TextureSetup textureSetup() { return texture; }

    @Override
    public @Nullable ScreenRect scissorArea() { return scissor; }

    @Override
    public @Nullable ScreenRect bounds() {
        if (size == 0) return null;
        int x0 = (int) Math.floor(minX), y0 = (int) Math.floor(minY);
        ScreenRect r = new ScreenRect(x0, y0, Math.max(1, (int) Math.ceil(maxX) - x0), Math.max(1, (int) Math.ceil(maxY) - y0)).transformEachVertex(pose);
        return scissor != null ? scissor.intersection(r) : r;
    }
}
