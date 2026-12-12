package dev.overvisuals.mixin;

import dev.overvisuals.visual.FpsBoost;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: лишние и дальние частицы не создаются. */
@Mixin(ParticleManager.class)
public class ParticleManagerMixin {
    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void overvisuals$cull(Particle p, CallbackInfo ci) {
        ParticleAccessor a = (ParticleAccessor) p;
        if (FpsBoost.cullParticle(a.overvisuals$x(), a.overvisuals$y(), a.overvisuals$z())) ci.cancel();
    }
}
