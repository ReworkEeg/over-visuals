package dev.overvisuals.mixin;

import net.minecraft.client.texture.SpriteAtlasTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteAtlasTexture.class)
public class SpriteAtlasAnimMixin {
    /** FPS Boost: анимированные текстуры (вода, лава, огонь) не обновляются - меньше работы каждый тик. */
    @Inject(method = "tickAnimatedSprites", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noAnim(CallbackInfo ci) {
        if (dev.overvisuals.visual.FpsBoost.noTextureAnim()) ci.cancel();
    }
}
