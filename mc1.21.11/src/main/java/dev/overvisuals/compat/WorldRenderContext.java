package dev.overvisuals.compat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;

/** Обёртка над контекстом отрисовки мира Fabric 1.21.11 с прежним набором методов. */
public final class WorldRenderContext {
    private final MatrixStack matrices;
    private final VertexConsumerProvider consumers;

    public WorldRenderContext(MatrixStack matrices, VertexConsumerProvider consumers) {
        this.matrices = matrices;
        this.consumers = consumers;
    }

    public static WorldRenderContext of(net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext c) {
        return new WorldRenderContext(c.matrices(), c.consumers());
    }

    public MatrixStack matrixStack() { return matrices; }
    public VertexConsumerProvider consumers() { return consumers; }
    public Camera camera() { return MinecraftClient.getInstance().gameRenderer.getCamera(); }
    public RenderTickCounter tickCounter() { return MinecraftClient.getInstance().getRenderTickCounter(); }
    public ClientWorld world() { return MinecraftClient.getInstance().world; }

    public record BlockOutlineContext(BlockPos blockPos, BlockState blockState) {}
}
