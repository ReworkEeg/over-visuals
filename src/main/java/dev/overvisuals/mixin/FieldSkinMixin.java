package dev.overvisuals.mixin;

import dev.overvisuals.ui.Buttons;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Ванильные поля ввода (поиск мира, имя мира и т.д.) в стиле кнопок Over Visuals. */
@Mixin(TextFieldWidget.class)
public abstract class FieldSkinMixin {
    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Ljava/util/function/Function;Lnet/minecraft/util/Identifier;IIII)V"), require = 0)
    private void overvisuals$field(DrawContext ctx, java.util.function.Function<net.minecraft.util.Identifier, net.minecraft.client.render.RenderLayer> layer, Identifier tex, int x, int y, int w, int h) {
        Buttons.field(ctx, (ClickableWidget) (Object) this, x, y, w, h, 0xFFFFFFFF);
    }
}
