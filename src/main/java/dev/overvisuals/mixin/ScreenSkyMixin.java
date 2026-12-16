package dev.overvisuals.mixin;

import dev.overvisuals.ui.MainMenu;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Вне мира у всех экранов (настройки, выбор мира, сервера) фон - небо главного меню вместо панорамы с размытием. */
@Mixin(Screen.class)
public abstract class ScreenSkyMixin {
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void overvisuals$sky(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (MinecraftClient.getInstance().world != null) return;
        Screen s = (Screen) (Object) this;
        MainMenu.sky(context, s.width, s.height);
        ci.cancel();
    }
}
