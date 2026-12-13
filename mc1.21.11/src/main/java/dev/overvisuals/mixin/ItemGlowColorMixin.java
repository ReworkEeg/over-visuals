package dev.overvisuals.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.overvisuals.visual.Utilities;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Цвет ауры предметов (Item Highlight). */
@Mixin(Entity.class)
public class ItemGlowColorMixin {
    @ModifyReturnValue(method = "getTeamColorValue", at = @At("RETURN"))
    private int overvisuals$color(int vanilla) {
        return Utilities.itemGlowColor((Entity) (Object) this, vanilla);
    }
}
