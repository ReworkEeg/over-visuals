package dev.overvisuals.mixin;

import dev.overvisuals.visual.GlowAura;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GlowAura: пока снимается силуэт, слои рендера пишут в буфер свечения, а не в главный экран. */
@Mixin(MinecraftClient.class)
public abstract class GlowFramebufferMixin {
    @Inject(method = "getFramebuffer", at = @At("HEAD"), cancellable = true)
    private void overvisuals$glowTarget(CallbackInfoReturnable<Framebuffer> cir) {
        Framebuffer fb = GlowAura.target();
        if (fb == null) fb = dev.overvisuals.visual.Mirror.target();
        if (fb != null) cir.setReturnValue(fb);
    }
}
