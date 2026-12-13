package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import net.minecraft.client.render.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public class CloudRendererMixin {
    /** Полярное сияние: тёмные облака не закрывают свечение (если облака выключены в настройке). */
    /** Облака в цвет горизонта. */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int overvisuals$color(int color) {
        if (!Modules.SKYBOX.enabled) return color;
        return (color & 0xFF000000) | (dev.overvisuals.visual.Sky.horizon(1.2f) & 0xFFFFFF);
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noClouds(CallbackInfo ci) {
        if ((dev.overvisuals.visual.Aurora.active() || dev.overvisuals.visual.SkyShader.active()) && !Modules.SKYBOX.on("aclouds")) ci.cancel();
    }
}
