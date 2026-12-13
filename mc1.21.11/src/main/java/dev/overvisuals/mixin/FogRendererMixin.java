package dev.overvisuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.Sky;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    private static boolean overvisuals$air() {
        Camera c = MinecraftClient.getInstance().gameRenderer.getCamera();
        return c.getSubmersionType() == CameraSubmersionType.NONE;
    }

    /** Цвет тумана = цвет горизонта. Под водой и в лаве не трогаем. */
    @ModifyReturnValue(method = "getFogColor", at = @At("RETURN"))
    private Vector4f overvisuals$horizon(Vector4f original, Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness) {
        if (!Modules.SKYBOX.enabled || camera.getSubmersionType() != CameraSubmersionType.NONE) return original;
        int c = Sky.horizon(1f);
        return new Vector4f(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, 1f);
    }

    /** Туман: ближе к игроку и в небе (горизонт растворяется в цвете тумана). */
    @ModifyArgs(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
    private void overvisuals$fog(Args args) {
        if (!Modules.SKYBOX.enabled || !Modules.SKYBOX.on("fog") || !overvisuals$air()) return;
        float view = args.get(6); // дальность прорисовки в блоках
        float end = Math.max(8, view * Modules.SKYBOX.f("fogdist") / 100f);
        args.set(3, end * 0.15f);
        args.set(4, end);
        args.set(7, Math.max(1, view * Modules.SKYBOX.f("fogsky") / 100f));
    }
}
