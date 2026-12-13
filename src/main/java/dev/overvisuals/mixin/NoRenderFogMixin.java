package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.render.BackgroundRenderer;

/** NoRender: туман от слепоты и тьмы. */
@Mixin(BackgroundRenderer.class)
public class NoRenderFogMixin {
    @Inject(method = "getFogModifier", at = @At("HEAD"), cancellable = true)
    private static void overvisuals$blind(CallbackInfoReturnable<Object> cir) { if (Modules.noRender("blind")) cir.setReturnValue(null); }
}
