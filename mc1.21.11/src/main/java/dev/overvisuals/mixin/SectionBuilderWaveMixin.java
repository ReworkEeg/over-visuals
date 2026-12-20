package dev.overvisuals.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.overvisuals.visual.WaveMark;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.chunk.BlockBufferAllocatorStorage;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.client.render.chunk.SectionBuilder;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** Запоминает текущий блок при сборке секции и помечает буферы листвы/воды (см. WaveMark). */
@Mixin(SectionBuilder.class)
public abstract class SectionBuilderWaveMixin {
    @WrapOperation(method = "build", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/chunk/ChunkRendererRegion;getBlockState(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockState;"))
    private BlockState ov$state(ChunkRendererRegion region, BlockPos pos, Operation<BlockState> op) {
        BlockState s = op.call(region, pos);
        if (WaveMark.active()) WaveMark.begin(s, pos);
        return s;
    }

    @Inject(method = "beginBufferBuilding", at = @At("RETURN"))
    private void ov$layer(Map<BlockRenderLayer, BufferBuilder> map, BlockBufferAllocatorStorage storage, BlockRenderLayer layer,
                          CallbackInfoReturnable<BufferBuilder> cir) {
        int l = !WaveMark.active() ? 0 : layer == BlockRenderLayer.CUTOUT ? 1 : layer == BlockRenderLayer.TRANSLUCENT ? 2 : 0;
        ((WaveMark.Tag) cir.getReturnValue()).ov$layer(l);
    }
}
