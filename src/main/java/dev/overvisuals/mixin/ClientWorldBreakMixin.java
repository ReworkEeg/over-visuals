package dev.overvisuals.mixin;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Block Break: блок сломан игроком - рассыпаем его на кусочки. */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientWorldBreakMixin {
    @org.spongepowered.asm.mixin.Unique
    private net.minecraft.block.BlockState overvisuals$state;

    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void overvisuals$before(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        overvisuals$state = mc.world == null ? null : mc.world.getBlockState(pos);
    }

    @Inject(method = "breakBlock", at = @At("RETURN"))
    private void overvisuals$after(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) dev.overvisuals.visual.WorldPlus.onBroken(pos, overvisuals$state);
    }
}
