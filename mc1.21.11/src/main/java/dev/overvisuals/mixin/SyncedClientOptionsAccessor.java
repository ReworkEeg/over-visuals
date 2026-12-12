package dev.overvisuals.mixin;

import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SyncedClientOptions.class)
public interface SyncedClientOptionsAccessor {
    @Mutable
    @Accessor("playerModelParts")
    void overvisuals$setParts(int parts);
}
