package dev.overvisuals.mixin;

import dev.overvisuals.visual.TextureMin;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Texture Minimalizer: перекрашиваем спрайт сразу после загрузки, до мипмапов. */
@Mixin(SpriteContents.class)
public abstract class TextureMinMixin {
    @Shadow @Final private NativeImage image;
    @Shadow @Final private Identifier id;
    @Unique private boolean ovMinDone;

    @Inject(method = "<init>*", at = @At("TAIL"))
    private void overvisuals$minimal(CallbackInfo ci) {
        if (ovMinDone) return; // один конструктор может вызывать другой
        ovMinDone = true;
        try {
            TextureMin.process(id, image);
        } catch (Throwable ignored) {
        }
    }
}
