package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.KillFx;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"), cancellable = true)
    private void overvisuals$aspect(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        Matrix4f m = cir.getReturnValue();
        boolean changed = false;
        if (Modules.ASPECT.enabled) {
            float k = Modules.ASPECT.f("ratio") / 100f;
            // растягиваем картинку по горизонтали; HUD не затрагивается
            m = new Matrix4f().scaling(k, 1f, 1f).mul(m);
            changed = true;
        }
        // Zoom: картинка увеличивается без изменения настроек FOV
        float zoom = dev.overvisuals.visual.Utilities.inHand ? 1f : dev.overvisuals.visual.Utilities.zoom();
        if (zoom > 1.001f) {
            m = new Matrix4f().scaling(zoom, zoom, 1f).mul(m);
            changed = true;
        }
        // тряска от ударов килл-эффектов: сдвиг и лёгкий наклон картинки, только у вас на экране
        float sx = KillFx.shakeX(), sy = KillFx.shakeY(), roll = KillFx.shakeRoll();
        if (sx != 0f || sy != 0f || roll != 0f) {
            m = new Matrix4f().translation(sx, sy, 0f).rotateZ(roll).mul(m);
            changed = true;
        }
        if (changed) cir.setReturnValue(m);
    }

    /** Motion Blur - сразу после мира, до интерфейса. */
    @Inject(method = "render", at = @At("HEAD"))
    private void overvisuals$guiFrame(net.minecraft.client.render.RenderTickCounter counter, boolean tick, CallbackInfo ci) {
        dev.overvisuals.ui.GuiFx.newFrame();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;renderWorld(Lnet/minecraft/client/render/RenderTickCounter;)V",
            shift = At.Shift.AFTER))
    private void overvisuals$motionBlur(net.minecraft.client.render.RenderTickCounter counter, boolean tick,
                                        org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        dev.overvisuals.visual.MotionBlur.apply();
    }

    /** Liquid Glass: снимок мира перед отрисовкой интерфейса. */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void overvisuals$glass(net.minecraft.client.render.RenderTickCounter counter, boolean tick,
                                   org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        dev.overvisuals.ui.LiquidGlass.captureIfNeeded();
    }
}
