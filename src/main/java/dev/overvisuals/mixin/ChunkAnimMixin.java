package dev.overvisuals.mixin;

import dev.overvisuals.visual.ChunkAnim;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Chunk Animator: сдвиг чанка добавляется к его положению. */
@Mixin(WorldRenderer.class)
public class ChunkAnimMixin {
    @Unique private static BlockPos overvisuals$at;

    @Redirect(method = "renderLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/chunk/ChunkBuilder$BuiltChunk;getOrigin()Lnet/minecraft/util/math/BlockPos;"))
    private BlockPos overvisuals$origin(ChunkBuilder.BuiltChunk c) { return overvisuals$at = c.getOrigin(); }

    @Redirect(method = "renderLayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/GlUniform;set(FFF)V", ordinal = 0))
    private void overvisuals$offset(GlUniform u, float x, float y, float z) {
        BlockPos p = overvisuals$at;
        if (p != null && ChunkAnim.offset(p.getX(), p.getY(), p.getZ())) u.set(x + ChunkAnim.OUT[0], y + ChunkAnim.OUT[1], z + ChunkAnim.OUT[2]);
        else u.set(x, y, z);
    }
}
