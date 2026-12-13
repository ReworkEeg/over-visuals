package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;

/** NoRender: огонь, вода и блок перед глазами. */
@Mixin(InGameOverlayRenderer.class)
public class NoRenderOverlayMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
    private static void overvisuals$fire(CallbackInfo ci) { if (Modules.noRender("fire")) ci.cancel(); }

    @Inject(method = "renderUnderwaterOverlay", at = @At("HEAD"), cancellable = true)
    private static void overvisuals$water(CallbackInfo ci) { if (Modules.noRender("water")) ci.cancel(); }

    @Inject(method = "renderInWallOverlay", at = @At("HEAD"), cancellable = true)
    private static void overvisuals$wall(CallbackInfo ci) { if (Modules.noRender("water")) ci.cancel(); }
}
