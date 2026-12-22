package dev.overvisuals.mixin;

import dev.overvisuals.visual.Emotes;
import dev.overvisuals.visual.KillPose;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    /** У мёртвых игра обнуляет шаг ног, поэтому задаём его сами. */
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void overvisuals$limbs(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo ci) {
        if (!KillPose.active) {
            if (entity == MinecraftClient.getInstance().player) state.bodyYaw += dev.overvisuals.visual.Spin.angle();
            if ((Emotes.playing || Emotes.preview >= 0) && entity == MinecraftClient.getInstance().player) {
                state.bodyYaw += Emotes.bodyYaw();
                state.limbSwingAmplitude = 0; // ноги двигает танец, а не ходьба
            }
            return;
        }
        state.limbSwingAnimationProgress = KillPose.walkPos;
        state.limbSwingAmplitude = KillPose.walkAmount;
    }
}
