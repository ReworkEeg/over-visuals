package dev.overvisuals.mixin;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseZoomMixin {
    @Shadow private double cursorDeltaX;
    @Shadow private double cursorDeltaY;

    /** Во время зума камера поворачивается медленнее - прицеливаться удобно. */
    @Inject(method = "updateMouse", at = @At("HEAD"))
    private void overvisuals$zoomSens(double timeDelta, CallbackInfo ci) {
        float z = dev.overvisuals.visual.Utilities.zoomNow();
        if (z > 1.001f) {
            cursorDeltaX /= z;
            cursorDeltaY /= z;
        }
    }
}
