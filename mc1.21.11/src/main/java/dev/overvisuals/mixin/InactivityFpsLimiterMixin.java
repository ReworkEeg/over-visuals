package dev.overvisuals.mixin;

import dev.overvisuals.visual.FpsBoost;
import net.minecraft.client.option.InactivityFpsLimiter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FPS Boost: в неактивном окне игра рисует меньше кадров. */
@Mixin(InactivityFpsLimiter.class)
public class InactivityFpsLimiterMixin {
    @Inject(method = "update", at = @At("RETURN"), cancellable = true, require = 0)
    private void overvisuals$limit(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FpsBoost.limit(cir.getReturnValue()));
    }
}
