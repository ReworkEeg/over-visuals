package dev.overvisuals.mixin;

import dev.overvisuals.ui.CustomInventory;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Inventory: свой хотбар вместо обычного. */
@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
    private void overvisuals$hotbar(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
        if (CustomInventory.hotbar(ctx, tick.getTickProgress(true))) ci.cancel();
    }
}
