package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Weather -> "Убрать дождь, снег и грозу": у вас в мире всегда ясно (только визуально, на сервере погода та же). */
@Mixin(World.class)
public class WorldWeatherMixin {
    private boolean overvisuals$clear() {
        return (Object) this instanceof ClientWorld && (Modules.WEATHER.enabled && Modules.WEATHER.on("clear") || Modules.noRender("weather"));
    }

    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noRain(float delta, CallbackInfoReturnable<Float> cir) {
        if (overvisuals$clear()) cir.setReturnValue(0f);
    }

    @Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true)
    private void overvisuals$noThunder(float delta, CallbackInfoReturnable<Float> cir) {
        if (overvisuals$clear()) cir.setReturnValue(0f);
    }
}
