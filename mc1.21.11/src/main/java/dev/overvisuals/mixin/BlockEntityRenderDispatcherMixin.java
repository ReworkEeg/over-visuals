package dev.overvisuals.mixin;

import dev.overvisuals.visual.FpsBoost;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FPS Boost: дальние сундуки, таблички, баннеры и головы не рисуются. */
@Mixin(BlockEntityRenderManager.class)
public class BlockEntityRenderDispatcherMixin {
    @Inject(method = "getRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void overvisuals$cull(BlockEntity be, float delta,
                                  net.minecraft.client.render.command.ModelCommandRenderer.CrumblingOverlayCommand crumbling,
                                  CallbackInfoReturnable<Object> cir) {
        if (FpsBoost.cullBlockEntity(be)) cir.setReturnValue(null);
    }
}
