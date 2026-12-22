package dev.overvisuals.mixin;

import dev.overvisuals.visual.Emotes;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Эмоции двигают всё тело: вращение на голове, отжимания, взлёт. */
@Mixin(LivingEntityRenderer.class)
public class EmoteTransformMixin {
    @Inject(method = "setupTransforms", at = @At("TAIL"))
    private void overvisuals$emote(LivingEntityRenderState state, MatrixStack matrices, float bodyYaw, float baseHeight, CallbackInfo ci) {
        if (Emotes.isSelf(state)) Emotes.transform(matrices, !Emotes.playing);
    }
}
