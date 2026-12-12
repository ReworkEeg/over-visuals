package dev.overvisuals.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleAccessor {
    @Accessor("x") double overvisuals$x();

    @Accessor("y") double overvisuals$y();

    @Accessor("z") double overvisuals$z();
}
