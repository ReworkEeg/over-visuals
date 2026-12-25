package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.gui.hud.ClientBossBar;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.UUID;

/** Боссбары: передаются в Dynamic Island (и рисуются там), NoRender - прячет совсем. */
@Mixin(BossBarHud.class)
public class NoRenderBossMixin {
    @Shadow @Final Map<UUID, ClientBossBar> bossBars;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void overvisuals$boss(CallbackInfo ci) {
        dev.overvisuals.ui.IslandInfo.setBars(bossBars);
        if (Modules.noRender("bossbar") || (Modules.WATERMARK.enabled && Modules.WATERMARK.on("bossbars"))) ci.cancel();
    }

    /** Рядом с драконом игра сгущает туман и совсем не рисует небо - со своим Skybox оно остаётся видно. */
    @Inject(method = {"shouldThickenFog", "shouldDarkenSky"}, at = @At("HEAD"), cancellable = true)
    private void overvisuals$sky(CallbackInfoReturnable<Boolean> cir) {
        if (dev.overvisuals.visual.SkyShader.active()) cir.setReturnValue(false);
    }
}
