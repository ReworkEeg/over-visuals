package dev.overvisuals.mixin;

import dev.overvisuals.visual.ItemPhysics;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public class ItemEntityStateMixin implements ItemPhysics.State {
    @Unique private boolean ovOn, ovBlock;
    @Unique private float ovAngle, ovRest, ovYaw;

    @Override public void ov$set(boolean on, float angle, float rest, boolean block, float yaw) {
        ovOn = on; ovAngle = angle; ovRest = rest; ovBlock = block; ovYaw = yaw;
    }
    @Override public boolean ov$on() { return ovOn; }
    @Override public float ov$angle() { return ovAngle; }
    @Override public float ov$rest() { return ovRest; }
    @Override public boolean ov$block() { return ovBlock; }
    @Override public float ov$yaw() { return ovYaw; }
}
