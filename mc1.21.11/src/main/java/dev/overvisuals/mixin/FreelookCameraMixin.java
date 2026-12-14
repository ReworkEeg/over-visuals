package dev.overvisuals.mixin;

import dev.overvisuals.visual.PlayerPlus;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Freelook: камера смотрит туда, куда крутит мышь, а персонаж - прямо. */
@Mixin(Camera.class)
public abstract class FreelookCameraMixin {
    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"), index = 0, require = 0)
    private float overvisuals$yaw(float yaw) {
        return PlayerPlus.freelook() ? PlayerPlus.lookYaw : yaw;
    }

    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"), index = 1, require = 0)
    private float overvisuals$pitch(float pitch) {
        return PlayerPlus.freelook() ? PlayerPlus.lookPitch : pitch;
    }
}
