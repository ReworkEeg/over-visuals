package dev.overvisuals.mixin;

import dev.overvisuals.ui.Buttons;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Ванильные кнопки (настройки, выбор мира и т.д.) рисуются в стиле Over Visuals. */
@Mixin(PressableWidget.class)
public abstract class ButtonSkinMixin {
    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Ljava/util/function/Function;Lnet/minecraft/util/Identifier;IIIII)V"), require = 0)
    private void overvisuals$skin(DrawContext ctx, java.util.function.Function<net.minecraft.util.Identifier, net.minecraft.client.render.RenderLayer> layer, Identifier tex, int x, int y, int w, int h, int color) {
        Buttons.button(ctx, (ClickableWidget) (Object) this, x, y, w, h, color);
    }
}
