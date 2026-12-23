package dev.overvisuals.mixin;

import dev.overvisuals.visual.HitSound;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hit Sound звучит вместо обычных звуков удара, а не поверх них. */
@Mixin(ClientWorld.class)
public class HitSoundMixin {
    @Inject(method = "playSound(DDDLnet/minecraft/sound/SoundEvent;Lnet/minecraft/sound/SoundCategory;FFZJ)V", at = @At("HEAD"), cancellable = true)
    private void overvisuals$replaceHit(double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch,
                                        boolean useDistance, long seed, CallbackInfo ci) {
        if (HitSound.replaces(x, y, z, sound.id().getPath())) ci.cancel();
    }
}
