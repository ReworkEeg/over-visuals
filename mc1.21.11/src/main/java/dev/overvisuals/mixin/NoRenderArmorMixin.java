package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;

/** NoRender: надетая броня не рисуется. */
@Mixin(ArmorFeatureRenderer.class)
public class NoRenderArmorMixin {
    @Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
    private void overvisuals$armor(CallbackInfo ci) { if (Modules.noRender("armor")) ci.cancel(); }
}
