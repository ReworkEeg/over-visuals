package dev.overvisuals.mixin;

import dev.overvisuals.visual.PlayerPlus;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: движение мыши крутит камеру, а не игрока. */
@Mixin(Entity.class)
public abstract class FreelookEntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void overvisuals$look(double dx, double dy, CallbackInfo ci) {
        if ((Object) this == net.minecraft.client.MinecraftClient.getInstance().player && PlayerPlus.freelook()) {
            PlayerPlus.look(dx, dy);
            ci.cancel();
        }
    }
}
