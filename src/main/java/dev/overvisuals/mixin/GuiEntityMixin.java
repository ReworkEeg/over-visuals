package dev.overvisuals.mixin;

import dev.overvisuals.visual.GuiEntity;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Отмечаем отрисовку модели в интерфейсе, чтобы свой ник не вылезал поверх инвентаря и HUD. */
@Mixin(InventoryScreen.class)
public abstract class GuiEntityMixin {
    @Inject(method = "drawEntity", at = @At("HEAD"))
    private static void overvisuals$enter(CallbackInfo ci) { GuiEntity.depth++; }

    @Inject(method = "drawEntity", at = @At("RETURN"))
    private static void overvisuals$leave(CallbackInfo ci) { GuiEntity.depth = Math.max(0, GuiEntity.depth - 1); }
}
