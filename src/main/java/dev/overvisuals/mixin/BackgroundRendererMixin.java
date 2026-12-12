package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.Sky;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BackgroundRenderer.class)
public class BackgroundRendererMixin {
    /** Цвет тумана = цвет горизонта. Под водой и в лаве не трогаем. */
    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private static void overvisuals$horizon(Camera camera, float tickDelta, ClientWorld world, int viewDistance,
                                            float skyDarkness, CallbackInfoReturnable<Vector4f> cir) {
        if (!Modules.SKYBOX.enabled || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        int c = Sky.horizon(1f);
        cir.setReturnValue(new Vector4f(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, 1f));
    }

    /** Туман: ближе к игроку и в небе (горизонт растворяется в цвете тумана). */
    @Inject(method = "applyFog", at = @At("RETURN"), cancellable = true)
    private static void overvisuals$fog(Camera camera, BackgroundRenderer.FogType type, Vector4f color, float viewDistance,
                                        boolean thick, float tickDelta, CallbackInfoReturnable<net.minecraft.client.render.Fog> cir) {
        if (!Modules.SKYBOX.enabled || !Modules.SKYBOX.on("fog") || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        net.minecraft.client.render.Fog f = cir.getReturnValue();
        if (type == BackgroundRenderer.FogType.FOG_SKY) {
            float end = Math.max(1, viewDistance * Modules.SKYBOX.f("fogsky") / 100f);
            cir.setReturnValue(new net.minecraft.client.render.Fog(0, end, f.shape(), f.red(), f.green(), f.blue(), f.alpha()));
        } else {
            float end = Math.max(8, viewDistance * Modules.SKYBOX.f("fogdist") / 100f);
            cir.setReturnValue(new net.minecraft.client.render.Fog(end * 0.15f, end, net.minecraft.client.render.FogShape.SPHERE,
                    f.red(), f.green(), f.blue(), f.alpha()));
        }
    }
}
