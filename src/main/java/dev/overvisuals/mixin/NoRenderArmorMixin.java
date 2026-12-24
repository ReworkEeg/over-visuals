package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;

/** NoRender: надетая броня не рисуется. */
@Mixin(ArmorFeatureRenderer.class)
public class NoRenderArmorMixin {
    @org.spongepowered.asm.mixin.Unique
    private net.minecraft.client.render.entity.state.BipedEntityRenderState overvisuals$state;

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V", at = @At("HEAD"))
    private void overvisuals$who(net.minecraft.client.util.math.MatrixStack ms, net.minecraft.client.render.VertexConsumerProvider vcp, int light,
                                 net.minecraft.client.render.entity.state.BipedEntityRenderState state, float a, float b, CallbackInfo ci) { overvisuals$state = state; }

    /** BodyParts: броня на скрытой части тела тоже не рисуется. */
    @Inject(method = "setVisible", at = @At("TAIL"))
    private void overvisuals$parts(net.minecraft.client.render.entity.model.BipedEntityModel<?> model, net.minecraft.entity.EquipmentSlot slot, CallbackInfo ci) {
        if (overvisuals$state instanceof net.minecraft.client.render.entity.state.PlayerEntityRenderState ps && dev.overvisuals.visual.BodyParts.applies(ps))
            dev.overvisuals.visual.BodyParts.hide(model);
    }

    @Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
    private void overvisuals$armor(CallbackInfo ci) { if (Modules.noRender("armor")) ci.cancel(); }
}
