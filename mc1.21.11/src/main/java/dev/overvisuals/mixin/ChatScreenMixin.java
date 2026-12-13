package dev.overvisuals.mixin;

import dev.overvisuals.ui.HudDrag;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
    protected ChatScreenMixin(Text title) {
        super(title);
    }

    /** Кнопки музыки в водяном знаке "Остров" нажимаются при открытом чате; элементы HUD можно тянуть мышью. */
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void overvisuals$island(net.minecraft.client.gui.Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() == 0 && dev.overvisuals.core.Modules.WATERMARK.enabled && dev.overvisuals.ui.Island.click(click.x(), click.y())) cir.setReturnValue(true);
        else if (HudDrag.press(click.x(), click.y(), click.button())) cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void overvisuals$size(double mx, double my, double h, double v, CallbackInfoReturnable<Boolean> cir) {
        if (HudDrag.scroll(mx, my, v)) cir.setReturnValue(true);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double deltaX, double deltaY) {
        if (HudDrag.drag(click.x(), click.y())) return true;
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        if (HudDrag.release()) return true;
        return super.mouseReleased(click);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void overvisuals$closed(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        HudDrag.release();
    }
}
