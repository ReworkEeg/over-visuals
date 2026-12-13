package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** NoRender: тряска камеры при уроне и всплывающий тотем. */
@Mixin(GameRenderer.class)
public class NoRenderGameMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void overvisuals$hurt(CallbackInfo ci) { if (Modules.noRender("hurtcam")) ci.cancel(); }

    @Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true)
    private void overvisuals$totem(ItemStack stack, CallbackInfo ci) {
        if (stack.isOf(Items.TOTEM_OF_UNDYING) && Modules.noRender("totem")) ci.cancel();
    }
}
