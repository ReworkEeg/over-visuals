package dev.overvisuals.mixin;

import dev.overvisuals.visual.Emotes;
import dev.overvisuals.visual.KillPose;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BipedEntityModel.class)
public class BipedEntityModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("TAIL"))
    private void overvisuals$pose(BipedEntityRenderState state, CallbackInfo ci) {
        if (state instanceof net.minecraft.client.render.entity.state.PlayerEntityRenderState ps)
            dev.overvisuals.visual.BodyParts.model((BipedEntityModel<?>) (Object) this, ps);
        // масштаб головы всегда задаём явно, чтобы он не остался у других мобов
        float scale = KillPose.active ? KillPose.headScale : 1f;
        head.xScale = scale;
        head.yScale = scale;
        head.zScale = scale;
        if (!KillPose.active) {
            if (Emotes.isSelf(state)) {
                for (ModelPart p : new ModelPart[]{rightArm, leftArm, rightLeg, leftLeg}) dev.overvisuals.visual.Bend.set(p, 0);
                Emotes.pose(head, body, rightArm, leftArm, rightLeg, leftLeg);
            } else dev.overvisuals.visual.LiveAnim.biped(state, head, body, rightArm, leftArm, rightLeg, leftLeg);
            return;
        }
        apply(head, KillPose.HEAD);
        apply(rightArm, KillPose.RIGHT_ARM);
        apply(leftArm, KillPose.LEFT_ARM);
        apply(rightLeg, KillPose.RIGHT_LEG);
        apply(leftLeg, KillPose.LEFT_LEG);
    }

    private static void apply(ModelPart part, float[] a) {
        part.pitch = a[0];
        part.yaw = a[1];
        part.roll = a[2];
    }
}
