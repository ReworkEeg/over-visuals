package dev.overvisuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.overvisuals.visual.FpsBoost;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FPS Boost: облака не рисуются, а сама настройка игры остаётся прежней. */
@Mixin(GameOptions.class)
public class CloudModeMixin {
    @ModifyReturnValue(method = "getCloudRenderModeValue", at = @At("RETURN"))
    private CloudRenderMode overvisuals$clouds(CloudRenderMode mode) {
        return FpsBoost.noClouds() ? CloudRenderMode.OFF : mode;
    }
}
