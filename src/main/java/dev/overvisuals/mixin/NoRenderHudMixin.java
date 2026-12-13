package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.util.Identifier;

/** NoRender: тыква, пудровый снег, виньетка, портал, тошнота. */
@Mixin(InGameHud.class)
public class NoRenderHudMixin {
    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true)
    private void overvisuals$overlay(DrawContext ctx, Identifier tex, float opacity, CallbackInfo ci) {
        String p = tex.getPath();
        if ((p.contains("pumpkin") || p.contains("powder_snow")) && Modules.noRender("pumpkin")) ci.cancel();
    }

    @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
    private void overvisuals$vignette(CallbackInfo ci) { if (Modules.noRender("vignette")) ci.cancel(); }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void overvisuals$portal(CallbackInfo ci) { if (Modules.noRender("portal")) ci.cancel(); }

    @Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
    private void overvisuals$nausea(CallbackInfo ci) { if (Modules.noRender("portal")) ci.cancel(); }
}
