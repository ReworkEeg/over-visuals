package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.render.fog.StatusEffectFogModifier;

/** NoRender: туман от слепоты и тьмы. */
@Mixin(StatusEffectFogModifier.class)
public class NoRenderFogMixin {
    @Inject(method = "shouldApply", at = @At("HEAD"), cancellable = true)
    private void overvisuals$blind(CallbackInfoReturnable<Boolean> cir) { if (Modules.noRender("blind")) cir.setReturnValue(false); }
}
