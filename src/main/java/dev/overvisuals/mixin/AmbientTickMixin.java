package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** FPS Boost: игра 667 раз за тик наугад выбирает блоки ради частиц факелов и воды - хватает трети. */
@Mixin(ClientWorld.class)
public class AmbientTickMixin {
    @ModifyConstant(method = "doRandomBlockDisplayTicks", constant = @Constant(intValue = 667), require = 0)
    private int overvisuals$lessAmbient(int n) { return Modules.FPS_BOOST.enabled ? n / 3 : n; }
}
