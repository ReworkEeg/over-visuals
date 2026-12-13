package dev.overvisuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.overvisuals.core.Modules;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightmapTextureManager.class)
public class LightmapMixin {
    /** Тёмные небеса (сияние и др.): мир освещён как ночью - солнца нет. */
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/attribute/EnvironmentAttributeInterpolator;get(Lnet/minecraft/world/attribute/EnvironmentAttribute;F)Ljava/lang/Object;",
            ordinal = 1))
    private Object overvisuals$night(Object original) {
        if (dev.overvisuals.visual.SkyShader.dark() && Modules.SKYBOX.on("anight") && original instanceof Float f) return Math.min(f, 0.2f);
        return original;
    }
}
