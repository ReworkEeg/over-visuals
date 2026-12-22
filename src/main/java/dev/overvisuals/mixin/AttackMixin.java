package dev.overvisuals.mixin;

import dev.overvisuals.visual.HitSound;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Удар ловится в самом начале: даже если другой мод потом перехватит его, звук уже сыграл. */
@Mixin(value = ClientPlayerInteractionManager.class, priority = 500)
public class AttackMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void overvisuals$attack(PlayerEntity player, Entity target, CallbackInfo ci) { HitSound.attack(player, target); }
}
