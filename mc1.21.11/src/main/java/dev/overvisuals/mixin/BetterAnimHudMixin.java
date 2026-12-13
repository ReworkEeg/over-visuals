package dev.overvisuals.mixin;

import dev.overvisuals.ui.InvAnim;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Better Animations: рамка выбора в обычном хотбаре плавно переезжает, выбранный предмет приподнимается. */
@Mixin(InGameHud.class)
public class BetterAnimHudMixin {
    private static int overvisuals$sel() {
        var p = MinecraftClient.getInstance().player;
        return p == null ? 0 : p.getInventory().getSelectedSlot();
    }

    @Inject(method = "renderHotbar", at = @At("HEAD"))
    private void overvisuals$hotbarFrame(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
        InvAnim.hotbarFrame(overvisuals$sel());
    }

    @ModifyArg(method = "renderHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V", ordinal = 1), index = 2)
    private int overvisuals$selection(int x) {
        return x + InvAnim.selectionShift(overvisuals$sel());
    }

    @ModifyArgs(method = "renderHotbar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/InGameHud;renderHotbarItem(Lnet/minecraft/client/gui/DrawContext;IILnet/minecraft/client/render/RenderTickCounter;Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/item/ItemStack;I)V"))
    private void overvisuals$itemLift(Args args) {
        int seed = args.get(6), y = args.get(2);
        if (seed >= 1 && seed <= 9) args.set(2, y - InvAnim.lift(seed - 1));
    }
}
