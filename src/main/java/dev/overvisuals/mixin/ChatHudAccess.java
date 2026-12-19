package dev.overvisuals.mixin;

import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Доступ к строкам и размерам чата: HUD обходит область чата. */
@Mixin(ChatHud.class)
public interface ChatHudAccess {
    @Accessor("visibleMessages")
    List<ChatHudLine.Visible> overvisuals$visible();

    @Invoker("getWidth")
    int overvisuals$width();

    @Invoker("getChatScale")
    double overvisuals$scale();
}
