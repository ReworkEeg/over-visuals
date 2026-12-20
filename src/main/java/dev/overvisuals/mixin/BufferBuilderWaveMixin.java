package dev.overvisuals.mixin;

import dev.overvisuals.visual.WaveMark;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Метки ветра/волн в альфе вершин чанков (см. WaveMark). */
@Mixin(BufferBuilder.class)
public abstract class BufferBuilderWaveMixin implements WaveMark.Tag {
    @Unique private int ovLayer;
    @Unique private float ovY;
    @Unique private boolean ovBusy;

    @Override
    public void ov$layer(int layer) { ovLayer = layer; }

    @Inject(method = "vertex(FFF)Lnet/minecraft/client/render/VertexConsumer;", at = @At("HEAD"))
    private void ov$pos(float x, float y, float z, CallbackInfoReturnable<VertexConsumer> cir) {
        if (ovLayer != 0) ovY = y;
    }

    @ModifyVariable(method = "color(IIII)Lnet/minecraft/client/render/VertexConsumer;", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private int ov$alpha(int a) {
        return ovLayer != 0 ? WaveMark.alpha(a, ovY, ovLayer) : a;
    }

    @ModifyVariable(method = "color(I)Lnet/minecraft/client/render/VertexConsumer;", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int ov$argb(int argb) {
        return ovLayer != 0 ? WaveMark.color(argb, ovY, ovLayer) : argb;
    }

    @Inject(method = "vertex(FFFIFFIIFFF)V", at = @At("HEAD"), cancellable = true)
    private void ov$bulk(float x, float y, float z, int color, float u, float v, int overlay, int light,
                         float nx, float ny, float nz, CallbackInfo ci) {
        if (ovLayer == 0 || ovBusy) return;
        int c = WaveMark.color(color, y, ovLayer);
        if (c == color) return;
        ovBusy = true;
        try {
            ((BufferBuilder) (Object) this).vertex(x, y, z, c, u, v, overlay, light, nx, ny, nz);
        } finally {
            ovBusy = false;
        }
        ci.cancel();
    }
}
