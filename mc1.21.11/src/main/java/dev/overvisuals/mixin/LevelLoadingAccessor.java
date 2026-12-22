package dev.overvisuals.mixin;

import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelLoadingScreen.class)
public interface LevelLoadingAccessor {
    @Accessor("loadProgress") float overvisuals$progress();
    @Accessor("reason") LevelLoadingScreen.WorldEntryReason overvisuals$reason();
}
