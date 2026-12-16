package dev.overvisuals.mixin;

import dev.overvisuals.ui.Buttons;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Ванильные слайдеры: скруглённая дорожка с заливкой и тонкий ползунок. */
@Mixin(SliderWidget.class)
public abstract class SliderSkinMixin {
    @Shadow protected double value;

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Ljava/util/function/Function;Lnet/minecraft/util/Identifier;IIIII)V"), require = 0)
    private void overvisuals$track(DrawContext ctx, java.util.function.Function<net.minecraft.util.Identifier, net.minecraft.client.render.RenderLayer> layer, Identifier tex, int x, int y, int w, int h, int color) {
        Buttons.track(ctx, (ClickableWidget) (Object) this, value, x, y, w, h, color);
    }

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Ljava/util/function/Function;Lnet/minecraft/util/Identifier;IIIII)V"), require = 0)
    private void overvisuals$handle(DrawContext ctx, java.util.function.Function<net.minecraft.util.Identifier, net.minecraft.client.render.RenderLayer> layer, Identifier tex, int x, int y, int w, int h, int color) {
        Buttons.handle(ctx, (ClickableWidget) (Object) this, x, y, w, h, color);
    }
}
