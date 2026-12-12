package dev.overvisuals.mixin;

import dev.overvisuals.visual.KillEffects;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderManager.class)
public class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void overvisuals$hideKilled(Entity entity, Frustum frustum, double x, double y, double z,
                                        CallbackInfoReturnable<Boolean> cir) {
        if (KillEffects.isHidden(entity)
                || (entity == net.minecraft.client.MinecraftClient.getInstance().player && dev.overvisuals.car.Cars.hidePlayer()) || dev.overvisuals.model.ModelSkin.hides(entity)
                || dev.overvisuals.visual.FpsBoost.cullEntity(entity, x, y, z)) cir.setReturnValue(false);
    }
}
