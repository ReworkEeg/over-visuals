package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;

/** Освещённость места, чтобы косметика темнела ночью и в пещерах вместе с персонажем. */
final class CosLight {
    static float at(MinecraftClient mc, Vec3d p) {
        if (mc.world == null || Modules.FULLBRIGHT.enabled) return 1f;
        BlockPos b = BlockPos.ofFloored(p.x, p.y + 1, p.z);
        int block = mc.world.getLightLevel(LightType.BLOCK, b);
        int sky = mc.world.getLightLevel(LightType.SKY, b) - mc.world.getAmbientDarkness();
        return 0.28f + 0.72f * Math.max(block, Math.max(0, sky)) / 15f;
    }
}
