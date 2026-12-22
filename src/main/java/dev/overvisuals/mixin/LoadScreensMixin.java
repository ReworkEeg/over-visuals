package dev.overvisuals.mixin;

import dev.overvisuals.ui.LoadScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Вход в мир и на сервер, смена измерения: свои экраны загрузки. */
@Mixin(Screen.class)
public abstract class LoadScreensMixin {
    @Inject(method = "renderWithTooltip", at = @At("HEAD"), cancellable = true)
    private void overvisuals$load(DrawContext ctx, int mx, int my, float delta, CallbackInfo ci) {
        if (LoadScreen.screen(ctx, (Screen) (Object) this, mx, my, delta)) ci.cancel();
    }
}
