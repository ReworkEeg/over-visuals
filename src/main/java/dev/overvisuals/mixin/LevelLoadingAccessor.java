package dev.overvisuals.mixin;

import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.server.WorldGenerationProgressTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelLoadingScreen.class)
public interface LevelLoadingAccessor {
    @Accessor("progressProvider") WorldGenerationProgressTracker overvisuals$tracker();
}
