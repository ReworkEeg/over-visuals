package dev.overvisuals.mixin;

import dev.overvisuals.visual.PlayerUtils;
import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** CommandFix: команда в русской раскладке отправляется как обычная. */
@Mixin(ChatScreen.class)
public class ChatCommandMixin {
    @ModifyVariable(method = "sendMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private String overvisuals$fix(String text) {
        return PlayerUtils.fixCommand(text);
    }
}
