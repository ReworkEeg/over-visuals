package dev.overvisuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.overvisuals.visual.Utilities;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Item Highlight: предметы на земле светятся аурой, видной сквозь блоки. */
@Mixin(MinecraftClient.class)
public class ItemGlowMixin {
    @ModifyReturnValue(method = "hasOutline", at = @At("RETURN"))
    private boolean overvisuals$items(boolean vanilla, Entity entity) {
        return vanilla || Utilities.itemGlow(entity);
    }
}
