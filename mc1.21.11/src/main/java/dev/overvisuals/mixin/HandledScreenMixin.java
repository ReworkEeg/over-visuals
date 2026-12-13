package dev.overvisuals.mixin;

import dev.overvisuals.ui.CustomInventory;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Inventory: свой фон, подсветка ячеек, светлые подписи и анимация открытия. */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin extends Screen {
    protected HandledScreenMixin(Text title) { super(title); }

    @Shadow protected int x;
    @Shadow protected int y;
    @Shadow protected int backgroundWidth;
    @Shadow protected int backgroundHeight;
    @Shadow @Final protected ScreenHandler handler;
    @Shadow protected Slot focusedSlot;

    @Shadow protected abstract void drawBackground(DrawContext context, float delta, int mouseX, int mouseY);

    @Unique private boolean overvisuals$pushed;

    @Redirect(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V"))
    private void overvisuals$background(HandledScreen<?> self, DrawContext ctx, float delta, int mouseX, int mouseY) {
        if (CustomInventory.active(this)) CustomInventory.background(this, ctx, x, y, backgroundWidth, backgroundHeight, handler, mouseX, mouseY);
        else if (dev.overvisuals.ui.InvAnim.enabled(this)) {
            dev.overvisuals.ui.InvAnim.push(this, ctx, x, y, backgroundWidth, backgroundHeight);
            drawBackground(ctx, delta, mouseX, mouseY);
            ctx.getMatrices().popMatrix();
        } else drawBackground(ctx, delta, mouseX, mouseY);
    }

    /** Ячейки и предметы двигаются вместе с окном во время анимации открытия. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;pushMatrix()Lorg/joml/Matrix3x2fStack;", ordinal = 0, remap = false))
    private void overvisuals$animStart(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        overvisuals$pushed = CustomInventory.active(this);
        if (overvisuals$pushed) CustomInventory.pushAnim(this, ctx, x, y, backgroundWidth, backgroundHeight);
        else if (dev.overvisuals.ui.InvAnim.enabled(this)) {
            overvisuals$pushed = true;
            dev.overvisuals.ui.InvAnim.push(this, ctx, x, y, backgroundWidth, backgroundHeight);
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void overvisuals$animEnd(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (overvisuals$pushed) ctx.getMatrices().popMatrix();
        overvisuals$pushed = false;
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void overvisuals$animInit(CallbackInfo ci) {
        dev.overvisuals.ui.InvAnim.reset(this);
    }

    @Unique private boolean overvisuals$slotPushed;

    @Inject(method = "drawSlot", at = @At("HEAD"))
    private void overvisuals$slotStart(DrawContext ctx, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        overvisuals$slotPushed = dev.overvisuals.ui.InvAnim.slots(this);
        if (overvisuals$slotPushed) dev.overvisuals.ui.InvAnim.pushSlot(this, ctx, slot, slot == focusedSlot);
    }

    @Inject(method = "drawSlot", at = @At("RETURN"))
    private void overvisuals$slotEnd(DrawContext ctx, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (overvisuals$slotPushed) ctx.getMatrices().popMatrix();
        overvisuals$slotPushed = false;
    }

    @Inject(method = "drawSlotHighlightBack", at = @At("HEAD"), cancellable = true)
    private void overvisuals$highlightBack(DrawContext ctx, CallbackInfo ci) {
        if (!CustomInventory.active(this)) return;
        if (focusedSlot != null && focusedSlot.canBeHighlighted()) CustomInventory.highlightBack(ctx, focusedSlot);
        ci.cancel();
    }

    @Inject(method = "drawSlotHighlightFront", at = @At("HEAD"), cancellable = true)
    private void overvisuals$highlightFront(DrawContext ctx, CallbackInfo ci) {
        if (!CustomInventory.active(this)) return;
        if (focusedSlot != null && focusedSlot.canBeHighlighted()) CustomInventory.highlightFront(ctx, focusedSlot);
        ci.cancel();
    }

    @ModifyArg(method = "drawForeground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"),
            index = 4)
    private int overvisuals$labelColor(int color) {
        return CustomInventory.label(this, color);
    }
}
