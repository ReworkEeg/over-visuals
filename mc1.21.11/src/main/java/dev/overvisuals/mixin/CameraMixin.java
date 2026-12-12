package dev.overvisuals.mixin;

import dev.overvisuals.visual.Emotes;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @org.spongepowered.asm.mixin.Shadow
    protected abstract void setPos(net.minecraft.util.math.Vec3d pos);

    @org.spongepowered.asm.mixin.Shadow
    public abstract net.minecraft.util.math.Vec3d getCameraPos();

    /** В машине глаза ниже: вы сидите в кресле. */
    @org.spongepowered.asm.mixin.injection.Inject(method = "update", at = @At("TAIL"))
    private void overvisuals$carEyes(net.minecraft.world.World area, net.minecraft.entity.Entity focused, boolean thirdPerson,
                                     boolean inverse, float delta, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (focused != net.minecraft.client.MinecraftClient.getInstance().player) return;
        double drop = dev.overvisuals.car.Cars.seatDrop();
        if (drop > 0) setPos(getCameraPos().add(0, -drop, 0));
    }

    /** Во время танца камера от третьего лица отъезжает дальше. */
    @ModifyArg(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"), require = 0)
    private float overvisuals$distance(float distance) {
        return Emotes.cameraDistance(distance);
    }
}
