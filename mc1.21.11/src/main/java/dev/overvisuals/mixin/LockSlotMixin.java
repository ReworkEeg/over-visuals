package dev.overvisuals.mixin;

import dev.overvisuals.visual.PlayerUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** LockSlot: Q не выбрасывает предмет из заблокированного слота. */
@Mixin(ClientPlayerEntity.class)
public class LockSlotMixin {
    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void overvisuals$lock(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        ClientPlayerEntity p = (ClientPlayerEntity) (Object) this;
        if (PlayerUtils.locked(p.getInventory().getSelectedSlot())) cir.setReturnValue(false);
    }
}
