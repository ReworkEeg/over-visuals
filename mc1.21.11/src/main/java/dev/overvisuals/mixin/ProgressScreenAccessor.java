package dev.overvisuals.mixin;

import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ProgressScreen.class)
public interface ProgressScreenAccessor {
    @Accessor("title") Text overvisuals$title();
    @Accessor("task") Text overvisuals$task();
    @Accessor("progress") int overvisuals$progress();
}
