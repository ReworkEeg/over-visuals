package dev.overvisuals.mixin;

import dev.overvisuals.visual.GlowAura;
import net.minecraft.client.render.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ник над головой не должен попадать в силуэт для Chams и ауры. */
@Mixin(EntityRenderer.class)
public class LabelCaptureMixin {
    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
    private void ov$noLabel(CallbackInfo ci) {
        if (GlowAura.capturing) ci.cancel();
    }
}
