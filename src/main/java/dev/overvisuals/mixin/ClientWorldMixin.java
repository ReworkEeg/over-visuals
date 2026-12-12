package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.Sky;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.class)
public class ClientWorldMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void overvisuals$sky(Vec3d cameraPos, float tickDelta, CallbackInfoReturnable<Integer> cir) {
        if (Modules.SKYBOX.enabled) cir.setReturnValue(Sky.color(0, 1f));
    }

    /** Полярное сияние: мир освещён как ночью (солнца нет). */
    @Inject(method = "getSkyBrightness", at = @At("RETURN"), cancellable = true)
    private void overvisuals$night(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (dev.overvisuals.visual.SkyShader.dark() && Modules.SKYBOX.on("anight")) cir.setReturnValue(Math.min(cir.getReturnValue(), 0.2f));
    }

    @Inject(method = "getCloudsColor", at = @At("RETURN"), cancellable = true)
    private void overvisuals$clouds(float tickDelta, CallbackInfoReturnable<Integer> cir) {
        if (Modules.SKYBOX.enabled) cir.setReturnValue(Sky.horizon(1.2f));
    }
}
