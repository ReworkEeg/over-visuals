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
    private void overvisuals$island(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button == 0 && dev.overvisuals.core.Modules.WATERMARK.enabled && dev.overvisuals.ui.Island.click(mx, my)) cir.setReturnValue(true);
        else if (HudDrag.press(mx, my, button)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void overvisuals$size(double mx, double my, double h, double v, CallbackInfoReturnable<Boolean> cir) {
        if (HudDrag.scroll(mx, my, v)) cir.setReturnValue(true);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (HudDrag.drag(mouseX, mouseY)) return true;
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (HudDrag.release()) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void overvisuals$closed(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        HudDrag.release();
    }
}
