package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.Aurora;
import dev.overvisuals.visual.Sky;
import dev.overvisuals.visual.SkyShader;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRendering.class)
public class SkyRenderingMixin {
    /** В Энде вместо его обычного неба - шейдерный купол. */
    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void overvisuals$end(CallbackInfo ci) {
        if (!dev.overvisuals.visual.SkyShader.active()) return;
        dev.overvisuals.visual.SkyShader.render();
        ci.cancel();
    }

    /** Свой цвет неба (вместо цвета биома и времени суток). */
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void overvisuals$color(ClientWorld world, float tickProgress, Camera camera, SkyRenderState state, CallbackInfo ci) {
        if (!Modules.SKYBOX.enabled) return;
        state.skyColor = 0xFF000000 | Sky.color(0, 1f);
        state.sunriseAndSunsetColor = 0;
    }

    /** Оранжевое зарево рассвета/заката ломало бы выбранный цвет горизонта. */
    @Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noSunrise(MatrixStack matrices, float angle, int color, CallbackInfo ci) {
        if (Modules.SKYBOX.enabled) ci.cancel();
    }

    /** Сияние (ленты в мире) или просто без солнца, луны и звёзд. */
    @Inject(method = "renderCelestialBodies", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noSun(MatrixStack matrices, float sunAngle, float moonAngle, float starAngle, MoonPhase phase,
                                   float alpha, float starBrightness, CallbackInfo ci) {
        if (dev.overvisuals.visual.SkyShader.active()) {
            dev.overvisuals.visual.SkyShader.render();
            ci.cancel(); // купол заменяет солнце, луну и звёзды
            return;
        }
        if (Aurora.active()) {
            Aurora.render(matrices);
            ci.cancel();
            return;
        }
        if (Modules.SKYBOX.enabled && Modules.SKYBOX.on("nosun")) ci.cancel(); // сияние и мировые элементы рисуются в самом мире
    }
}
