package dev.overvisuals.mixin;

import dev.overvisuals.cos.Cos;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin {
    /** Косметика скрывает плащ, слои скина, броню или всё тело (персонажи). */
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/PlayerLikeEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V",
            at = @At("TAIL"))
    private void overvisuals$cosHide(net.minecraft.entity.PlayerLikeEntity player, PlayerEntityRenderState state, float delta, CallbackInfo ci) {
        Cos.hideParts(state);
        if (Cos.local(state) && dev.overvisuals.car.Cars.seatedPose()) state.hasVehicle = true; // сидит в машине
    }

    /** В машине модель игрока опускается в кресло. */
    @Inject(method = "getPositionOffset(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)Lnet/minecraft/util/math/Vec3d;",
            at = @At("RETURN"), cancellable = true)
    private void overvisuals$carSeat(PlayerEntityRenderState state, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.util.math.Vec3d> cir) {
        if (!Cos.local(state)) return;
        double drop = dev.overvisuals.car.Cars.seatDrop();
        if (drop > 0) cir.setReturnValue(cir.getReturnValue().add(0, -drop, 0));
    }

    /** Часы на руке от первого лица. */
    @Inject(method = "renderArm", at = @At("TAIL"))
    private void overvisuals$wrist(net.minecraft.client.util.math.MatrixStack matrices, net.minecraft.client.render.command.OrderedRenderCommandQueue consumers, int light,
                                   net.minecraft.util.Identifier skin, net.minecraft.client.model.ModelPart arm, boolean sleeve, CallbackInfo ci) {
        if (!Cos.wrist()) return;
        var left = ((PlayerEntityRenderer<?>) (Object) this).getModel().leftArm;
        dev.overvisuals.compat.Deferred d = new dev.overvisuals.compat.Deferred();
        Cos.wrist(matrices, d, light, arm, arm == left);
        d.submit(consumers);
    }
}
