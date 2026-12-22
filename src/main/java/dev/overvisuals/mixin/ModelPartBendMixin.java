package dev.overvisuals.mixin;

import dev.overvisuals.visual.Bend;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Сгиб рук и ног (Bend). Часть без сгиба рисуется как обычно. */
@Mixin(value = ModelPart.class, priority = 500)
public class ModelPartBendMixin implements Bend.Part {
    @Shadow @Final private List<ModelPart.Cuboid> cuboids;
    @Unique private float overvisuals$angle;

    @Override public float overvisuals$bend() { return overvisuals$angle; }

    @Override public void overvisuals$bend(float angle) { overvisuals$angle = angle; }

    @Override
    public float overvisuals$mid() {
        return cuboids.isEmpty() ? 0 : (cuboids.get(0).minY + cuboids.get(0).maxY) / 2;
    }

    @Inject(method = "renderCuboids", at = @At("HEAD"), cancellable = true)
    private void overvisuals$bent(MatrixStack.Entry entry, VertexConsumer vc, int light, int overlay, int color, CallbackInfo ci) {
        if (overvisuals$angle == 0) return;
        for (ModelPart.Cuboid c : cuboids) Bend.draw(c, overvisuals$angle, entry, vc, light, overlay, color);
        ci.cancel();
    }

    @Inject(method = "resetTransform", at = @At("HEAD"))
    private void overvisuals$reset(CallbackInfo ci) {
        if (overvisuals$angle != 0) Bend.set((ModelPart) (Object) this, 0);
    }

    /** Броня повторяет позу тела вместе со сгибом. */
    @Inject(method = "copyTransform", at = @At("TAIL"))
    private void overvisuals$copy(ModelPart from, CallbackInfo ci) {
        Bend.set((ModelPart) (Object) this, ((Bend.Part) (Object) from).overvisuals$bend());
    }
}
