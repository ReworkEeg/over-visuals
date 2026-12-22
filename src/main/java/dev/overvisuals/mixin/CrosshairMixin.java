package dev.overvisuals.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Прицел не рисуется поверх открытых меню; Custom Crosshair заменяет обычный. */
@Mixin(InGameHud.class)
public class CrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void overvisuals$crosshair(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        if (net.minecraft.client.MinecraftClient.getInstance().currentScreen != null || dev.overvisuals.ui.Crosshair.render(ctx)) ci.cancel();
    }
}
