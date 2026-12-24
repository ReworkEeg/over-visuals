package dev.overvisuals.mixin;

import dev.overvisuals.cos.Cos;
import dev.overvisuals.visual.Weapons;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.ModelWithArms;
import net.minecraft.client.render.entity.state.ArmedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemFeatureRenderer.class)
public class HeldItemFeatureRendererMixin {
    /** Нож или оружие из косметики в руке от третьего лица (только у вас). */
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void overvisuals$weapon(ArmedEntityRenderState state, ItemRenderState item, ItemStack heldStack, Arm arm, MatrixStack ms,
                                    net.minecraft.client.render.command.OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        if (!(state instanceof PlayerEntityRenderState ps)) return;
        if (dev.overvisuals.visual.BodyParts.applies(ps) && dev.overvisuals.visual.BodyParts.hidden(arm == Arm.RIGHT ? 2 : 3)) {
            ci.cancel(); // руки нет - и предмету держаться не на чем
            return;
        }
        if (!Cos.local(ps)) return;
        var p = MinecraftClient.getInstance().player;
        ItemStack stack = arm == p.getMainArm() ? p.getMainHandStack() : p.getOffHandStack();
        if (!Weapons.replaces(stack)) return;
        Object model = ((FeatureRenderer<?, ?>) (Object) this).getContextModel();
        if (!(model instanceof ModelWithArms arms)) return;
        ms.push();
        MatrixStack otherArm = Cos.copy(ms);
        arms.setArmAngle(state, arm.getOpposite(), otherArm);
        arms.setArmAngle(state, arm, ms);
        MatrixStack armFrame = Cos.copy(ms);
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90f));
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f));
        boolean left = arm == Arm.LEFT;
        ms.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);
        boolean done;
        try {
            dev.overvisuals.compat.Deferred vcp = new dev.overvisuals.compat.Deferred();
            done = Weapons.thirdPerson(Cos.copy(ms), armFrame, otherArm, vcp, light, left, stack);
            vcp.submit(queue);
        } catch (Throwable t) {
            Cos.warn(t);
            done = false;
        }
        ms.pop();
        if (done) ci.cancel();
    }
}
