package dev.overvisuals.mixin;

import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Actionbar и титры: Dynamic Island ищет в них таймеры PvP и телепортации. */
@Mixin(InGameHud.class)
public class IslandTextMixin {
    @Inject(method = "setOverlayMessage", at = @At("HEAD"), require = 0)
    private void overvisuals$overlay(Text message, boolean tinted, CallbackInfo ci) {
        if (message != null) dev.overvisuals.ui.IslandInfo.message(message.getString());
    }

    @Inject(method = "setTitle", at = @At("HEAD"), require = 0)
    private void overvisuals$title(Text title, CallbackInfo ci) {
        if (title != null) dev.overvisuals.ui.IslandInfo.message(title.getString());
    }

    @Inject(method = "setSubtitle", at = @At("HEAD"), require = 0)
    private void overvisuals$subtitle(Text title, CallbackInfo ci) {
        if (title != null) dev.overvisuals.ui.IslandInfo.message(title.getString());
    }
}
