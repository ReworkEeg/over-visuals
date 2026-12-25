package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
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

    /** Оранжевое зарево рассвета/заката ломало бы выбранный цвет горизонта. */
    @Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noSunrise(MatrixStack matrices, VertexConsumerProvider.Immediate consumers,
                                       float angle, int color, CallbackInfo ci) {
        if (Modules.SKYBOX.enabled) ci.cancel();
    }

    /** Без солнца, луны и звёзд - только цвет неба и туман. */
    @Inject(method = "renderCelestialBodies", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noSun(MatrixStack matrices, VertexConsumerProvider.Immediate consumers, float rot, int phase,
                                   float alpha, float starBrightness, net.minecraft.client.render.Fog fog, CallbackInfo ci) {
        if (dev.overvisuals.visual.SkyShader.active()) {
            dev.overvisuals.visual.SkyShader.render();
            ci.cancel(); // купол заменяет солнце, луну и звёзды
            return;
        }
        if (dev.overvisuals.visual.Aurora.active()) {
            dev.overvisuals.visual.Aurora.render(matrices);
            ci.cancel(); // в сиянии нет ни солнца, ни луны
            return;
        }
        if (Modules.SKYBOX.enabled && Modules.SKYBOX.on("nosun")) ci.cancel(); // сияние и мировые элементы рисуются в самом мире
    }
}
