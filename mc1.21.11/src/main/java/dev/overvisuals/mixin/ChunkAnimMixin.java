package dev.overvisuals.mixin;

import dev.overvisuals.visual.ChunkAnim;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Chunk Animator: сдвиг чанка добавляется в его матрицу вида. */
@Mixin(WorldRenderer.class)
public class ChunkAnimMixin {
    @Redirect(method = "renderBlockLayers", at = @At(value = "NEW", target = "(Lorg/joml/Matrix4fc;IIIFII)Lnet/minecraft/client/gl/DynamicUniforms$ChunkSectionsValue;"))
    private net.minecraft.client.gl.DynamicUniforms.ChunkSectionsValue overvisuals$chunk(Matrix4fc view, int x, int y, int z, float visibility, int w, int h) {
        if (ChunkAnim.offset(x, y, z)) view = new Matrix4f(view).translate(ChunkAnim.OUT[0], ChunkAnim.OUT[1], ChunkAnim.OUT[2]);
        return new net.minecraft.client.gl.DynamicUniforms.ChunkSectionsValue(view, x, y, z, visibility, w, h);
    }
}
