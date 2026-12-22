package dev.overvisuals.mixin;

import dev.overvisuals.visual.Bend;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Предмет в руке следует за согнутым локтем. */
@Mixin(PlayerEntityModel.class)
public class PlayerEntityModelArmMixin {
    @Inject(method = "setArmAngle(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;Lnet/minecraft/util/Arm;Lnet/minecraft/client/util/math/MatrixStack;)V", at = @At("TAIL"))
    private void overvisuals$elbow(net.minecraft.client.render.entity.state.PlayerEntityRenderState state, Arm arm, MatrixStack ms, CallbackInfo ci) {
        BipedEntityModel<?> m = (BipedEntityModel<?>) (Object) this;
        Bend.follow(arm == Arm.LEFT ? m.leftArm : m.rightArm, ms);
    }
}
