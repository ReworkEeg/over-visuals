package dev.overvisuals.mixin;

import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    /** Кнопки музыки в водяном знаке "Остров" нажимаются при открытом чате. */
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void overvisuals$island(net.minecraft.client.gui.Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (click.button() == 0 && dev.overvisuals.core.Modules.WATERMARK.enabled && dev.overvisuals.ui.Island.click(click.x(), click.y())) cir.setReturnValue(true);
    }
}
