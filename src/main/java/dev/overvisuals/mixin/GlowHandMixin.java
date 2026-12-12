package dev.overvisuals.mixin;

import dev.overvisuals.visual.GlowAura;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GlowAura: перед обычной отрисовкой предметов в руке снимаем их силуэт (без рук) в отдельный буфер. */
@Mixin(HeldItemRenderer.class)
public abstract class GlowHandMixin {
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"))
    private void overvisuals$glowCapture(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate consumers,
                                         ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (GlowAura.capturing || !GlowAura.handOn()) return;
        consumers.draw();
        GlowAura.capturing = true;
        try {
            GlowAura.begin();
            matrices.push();
            ((HeldItemRenderer) (Object) this).renderItem(tickDelta, matrices, consumers, player, light);
            matrices.pop();
            consumers.draw();
            GlowAura.handReady = true;
        } catch (Throwable t) {
            GlowAura.handReady = false;
        } finally {
            GlowAura.capturing = false;
            GlowAura.end();
        }
    }

    @Inject(method = "renderArmHoldingItem", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noArmInGlow(CallbackInfo ci) {
        if (GlowAura.capturing) ci.cancel();
    }

    @Inject(method = "renderArm", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noArmInGlow2(CallbackInfo ci) {
        if (GlowAura.capturing) ci.cancel();
    }
}
