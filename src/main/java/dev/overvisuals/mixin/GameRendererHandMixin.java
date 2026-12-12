package dev.overvisuals.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererHandMixin {
    /** Руки и предмет в руке не увеличиваются зумом. */
    @Inject(method = "renderHand", at = @At("HEAD"))
    private void overvisuals$handStart(Camera camera, float tickDelta, Matrix4f matrix, CallbackInfo ci) {
        dev.overvisuals.visual.Utilities.inHand = true;
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void overvisuals$handEnd(Camera camera, float tickDelta, Matrix4f matrix, CallbackInfo ci) {
        dev.overvisuals.visual.Utilities.inHand = false;
        dev.overvisuals.visual.GlowAura.afterHand();
    }
}
