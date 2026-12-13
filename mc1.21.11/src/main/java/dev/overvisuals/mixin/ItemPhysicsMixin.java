package dev.overvisuals.mixin;

import dev.overvisuals.visual.ItemPhysics;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Physics: кувырок в полёте и предметы, лежащие на земле. */
@Mixin(ItemEntityRenderer.class)
public class ItemPhysicsMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V";

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V", at = @At("TAIL"))
    private void overvisuals$update(ItemEntity entity, ItemEntityRenderState state, float tickDelta, CallbackInfo ci) {
        ItemPhysics.update(entity, (ItemPhysics.State) state);
    }

    @Inject(method = RENDER, at = @At("HEAD"))
    private void overvisuals$begin(ItemEntityRenderState state, MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue queue, net.minecraft.client.render.state.CameraRenderState cam, CallbackInfo ci) {
        ItemPhysics.current = (ItemPhysics.State) state;
        overvisuals$age = state.age;
        overvisuals$offset = state.uniqueOffset;
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void overvisuals$end(CallbackInfo ci) {
        ItemPhysics.current = null;
    }

    private static float overvisuals$age, overvisuals$offset;

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V"), index = 1)
    private float overvisuals$y(float y) {
        return ItemPhysics.y(y, overvisuals$age, overvisuals$offset);
    }

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/RotationAxis;rotation(F)Lorg/joml/Quaternionf;"))
    private float overvisuals$yaw(float yaw) {
        return ItemPhysics.yaw(yaw);
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;multiply(Lorg/joml/Quaternionfc;)V", shift = At.Shift.AFTER))
    private void overvisuals$tumble(ItemEntityRenderState state, MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue queue, net.minecraft.client.render.state.CameraRenderState cam, CallbackInfo ci) {
        org.joml.Quaternionf q = ItemPhysics.tumble();
        if (q != null) matrices.multiply(q);
    }
}
