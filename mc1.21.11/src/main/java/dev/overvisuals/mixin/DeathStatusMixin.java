package dev.overvisuals.mixin;

import dev.overvisuals.visual.Combat;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Сервер сообщил о смерти: так убийство видно, даже когда он прячет здоровье игроков. */
@Mixin(LivingEntity.class)
public class DeathStatusMixin {
    @Inject(method = "handleStatus", at = @At("HEAD"))
    private void overvisuals$death(byte status, CallbackInfo ci) {
        if (status == 3) Combat.died((LivingEntity) (Object) this);
    }
}
