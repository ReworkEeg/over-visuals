package dev.overvisuals.mixin;

import dev.overvisuals.ui.CustomTab;
import dev.overvisuals.ui.GuiMat;
import dev.overvisuals.ui.InvAnim;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Better Animations: список игроков (Tab) выезжает сверху с пружинкой. Custom Tab: своя панель. */
@Mixin(PlayerListHud.class)
public class BetterAnimTabMixin {
    @Inject(method = "setVisible", at = @At("HEAD"))
    private void overvisuals$visible(boolean visible, CallbackInfo ci) {
        InvAnim.tabVisible(visible);
    }

    @Shadow private Text header;
    @Shadow private Text footer;
    @Shadow private List<PlayerListEntry> collectPlayerEntries() { return null; }
    @Shadow public Text getPlayerName(PlayerListEntry entry) { return null; }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void overvisuals$push(DrawContext ctx, int width, Scoreboard sb, ScoreboardObjective obj, CallbackInfo ci) {
        InvAnim.pushTab(ctx, width);
        // Custom Tab: рисуем свою панель своим шрифтом и не пускаем ванильную
        if (CustomTab.tab(ctx, width, collectPlayerEntries(), header, footer, this::getPlayerName)) {
            GuiMat.pop(ctx);
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void overvisuals$pop(DrawContext ctx, int width, Scoreboard sb, ScoreboardObjective obj, CallbackInfo ci) {
        GuiMat.pop(ctx);
    }
}
