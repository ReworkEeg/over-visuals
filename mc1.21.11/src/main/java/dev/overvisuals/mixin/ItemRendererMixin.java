package dev.overvisuals.mixin;

import dev.overvisuals.visual.Items3D;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.ItemRenderer;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Items: плоская модель предмета заменяется объёмной (поворот и масштаб для руки к этому моменту уже применены). */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
    @Inject(method = "renderItem(Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;"
            + "Lnet/minecraft/client/render/VertexConsumerProvider;II[ILjava/util/List;"
            + "Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/item/ItemRenderState$Glint;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void overvisuals$items3d(ItemDisplayContext mode, MatrixStack matrices, VertexConsumerProvider consumers,
                                            int light, int overlay, int[] tints, java.util.List<net.minecraft.client.render.model.BakedQuad> model, RenderLayer layer,
                                            ItemRenderState.Glint glint, CallbackInfo ci) {
        try {
            if (Items3D.render(mode, matrices, consumers, light, overlay, tints, model, layer, glint)) ci.cancel();
        } catch (RuntimeException e) {
            // что-то необычное в модели - рисуем как обычно
        }
    }
}
