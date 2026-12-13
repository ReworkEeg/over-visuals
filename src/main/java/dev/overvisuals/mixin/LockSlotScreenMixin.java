package dev.overvisuals.mixin;

import dev.overvisuals.visual.PlayerUtils;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** LockSlot: в инвентаре заблокированные слоты хотбара нельзя выбросить (Q / Ctrl+Q). */
@Mixin(HandledScreen.class)
public class LockSlotScreenMixin {
    @Inject(method = "onMouseClick(Lnet/minecraft/screen/slot/Slot;IILnet/minecraft/screen/slot/SlotActionType;)V", at = @At("HEAD"), cancellable = true)
    private void overvisuals$lock(Slot slot, int slotId, int button, SlotActionType action, CallbackInfo ci) {
        if (action == SlotActionType.THROW && slot != null && slot.inventory instanceof PlayerInventory && PlayerUtils.locked(slot.getIndex())) ci.cancel();
    }
}
