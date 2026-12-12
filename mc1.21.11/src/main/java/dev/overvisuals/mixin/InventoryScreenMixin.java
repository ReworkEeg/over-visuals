package dev.overvisuals.mixin;

import dev.overvisuals.ui.CustomInventory;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Custom Inventory: светлая подпись "Создание" в инвентаре. */
@Mixin(InventoryScreen.class)
public class InventoryScreenMixin {
    @ModifyArg(method = "drawForeground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"),
            index = 4, require = 0)
    private int overvisuals$labelColor(int color) {
        return CustomInventory.label((InventoryScreen) (Object) this, color);
    }
}
