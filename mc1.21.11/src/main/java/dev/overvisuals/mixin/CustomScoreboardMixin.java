package dev.overvisuals.mixin;

import dev.overvisuals.ui.CustomTab;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Scoreboard: ванильный скорборд справа не рисуем, наш рисуется в HUD. */
@Mixin(InGameHud.class)
public class CustomScoreboardMixin {
    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
            at = @At("HEAD"), cancellable = true)
    private void overvisuals$sidebar(DrawContext ctx, ScoreboardObjective obj, CallbackInfo ci) {
        if (CustomTab.scoreboardOn() || dev.overvisuals.core.Modules.noRender("scoreboard")) ci.cancel();
    }
}
