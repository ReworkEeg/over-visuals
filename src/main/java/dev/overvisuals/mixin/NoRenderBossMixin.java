package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.hud.BossBarHud;

/** NoRender: полоска босса. */
@Mixin(BossBarHud.class)
public class NoRenderBossMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void overvisuals$boss(CallbackInfo ci) { if (Modules.noRender("bossbar")) ci.cancel(); }
}
