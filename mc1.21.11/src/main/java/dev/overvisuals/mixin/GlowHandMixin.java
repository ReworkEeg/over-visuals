package dev.overvisuals.mixin;

import dev.overvisuals.visual.GlowAura;
import net.minecraft.client.render.BufferBuilderStorage;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.command.RenderDispatcher;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GlowAura: перед обычной отрисовкой рук и предметов снимаем их общий силуэт в маску свечения. */
@Mixin(GameRenderer.class)
public abstract class GlowHandMixin {
    @Shadow @Final private RenderDispatcher entityRenderDispatcher;
    @Shadow @Final private BufferBuilderStorage buffers;

    @Shadow protected abstract void renderHand(float tickProgress, boolean sleeping, Matrix4f positionMatrix);

    @Inject(method = "renderHand", at = @At("HEAD"))
    private void overvisuals$glowCapture(float tickProgress, boolean sleeping, Matrix4f positionMatrix, CallbackInfo ci) {
        if (GlowAura.capturing || !GlowAura.handOn()) return;
        entityRenderDispatcher.render();
        buffers.getEntityVertexConsumers().draw();
        GlowAura.capturing = true;
        try {
            GlowAura.begin();
            renderHand(tickProgress, sleeping, new Matrix4f(positionMatrix));
            entityRenderDispatcher.render();
            buffers.getEntityVertexConsumers().draw();
            GlowAura.handReady = true;
        } catch (Throwable t) {
            GlowAura.handReady = false;
        } finally {
            GlowAura.end();
            GlowAura.capturing = false;
        }
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void overvisuals$glowDraw(float tickProgress, boolean sleeping, Matrix4f positionMatrix, CallbackInfo ci) {
        if (!GlowAura.capturing) GlowAura.afterHand();
    }
}
