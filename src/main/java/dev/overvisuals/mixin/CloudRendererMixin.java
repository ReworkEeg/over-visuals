package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import net.minecraft.client.render.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public class CloudRendererMixin {
    /** Обычные облака не мешают объёмным элементам Skybox (если не включены в настройке). */
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noClouds(CallbackInfo ci) {
        if (Modules.SKYBOX.enabled && Modules.SKYBOX.i("style") >= 1 && !Modules.SKYBOX.on("aclouds")) ci.cancel();
    }
}
