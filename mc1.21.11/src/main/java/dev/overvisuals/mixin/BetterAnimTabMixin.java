package dev.overvisuals.mixin;

import dev.overvisuals.ui.GuiMat;
import dev.overvisuals.ui.InvAnim;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Better Animations: список игроков (Tab) выезжает сверху с пружинкой. */
@Mixin(PlayerListHud.class)
public class BetterAnimTabMixin {
    @Inject(method = "setVisible", at = @At("HEAD"))
    private void overvisuals$visible(boolean visible, CallbackInfo ci) {
        InvAnim.tabVisible(visible);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void overvisuals$push(DrawContext ctx, int width, Scoreboard sb, ScoreboardObjective obj, CallbackInfo ci) {
        InvAnim.pushTab(ctx, width);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void overvisuals$pop(DrawContext ctx, int width, Scoreboard sb, ScoreboardObjective obj, CallbackInfo ci) {
        GuiMat.pop(ctx);
    }
}
