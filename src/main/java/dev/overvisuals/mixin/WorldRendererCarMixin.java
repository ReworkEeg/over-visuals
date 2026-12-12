package dev.overvisuals.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public class WorldRendererCarMixin {
    /** Режим "Сам машина": в мире вместо вас рисуется только машина. */
    @Inject(method = "renderEntity", at = @At("HEAD"), cancellable = true)
    private void overvisuals$hideAsCar(Entity entity, double cx, double cy, double cz, float delta, MatrixStack ms,
                                       VertexConsumerProvider vcp, CallbackInfo ci) {
        if (entity == MinecraftClient.getInstance().player && dev.overvisuals.car.Cars.hidePlayer()) ci.cancel();
    }
}
