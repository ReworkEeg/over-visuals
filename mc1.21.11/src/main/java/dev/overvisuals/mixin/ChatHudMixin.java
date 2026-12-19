package dev.overvisuals.mixin;

import dev.overvisuals.visual.PlayerPlus;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.overvisuals.core.Modules;

import java.util.List;

/** Chat+: время у сообщений, сворачивание повторов (x2), длинная история, компактный чат. */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Shadow @Final private List<ChatHudLine> messages;
    @Shadow @Final private List<ChatHudLine.Visible> visibleMessages;

    @Shadow
    protected abstract void refresh();

    @ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Text overvisuals$chatPlus(Text message) {
        PlayerPlus.ChatResult r = PlayerPlus.chat(message);
        if (r.removeLast() && !messages.isEmpty()) {
            messages.remove(0);
            refresh();
        }
        return r.text();
    }

    @ModifyConstant(method = {"addMessage(Lnet/minecraft/client/gui/hud/ChatHudLine;)V", "addVisibleMessage"}, constant = @Constant(intValue = 100), require = 0)
    private int overvisuals$history(int max) {
        return PlayerPlus.chatHistory() ? 1000 : max;
    }

    // ---- компактный чат: размер, ширина и число строк ----
    @Inject(method = "getChatScale()D", at = @At("RETURN"), cancellable = true)
    private void overvisuals$scale(CallbackInfoReturnable<Double> cir) {
        if (PlayerPlus.chatCompact()) cir.setReturnValue(cir.getReturnValue() * Modules.CHAT_PLUS.f("cscale") / 100.0);
    }

    @Inject(method = "getWidth()I", at = @At("RETURN"), cancellable = true)
    private void overvisuals$width(CallbackInfoReturnable<Integer> cir) {
        if (PlayerPlus.chatCompact()) cir.setReturnValue(Math.max(80, (int) (cir.getReturnValue() * Modules.CHAT_PLUS.f("cwidth") / 100f)));
    }

    @Inject(method = "getHeight()I", at = @At("RETURN"), cancellable = true)
    private void overvisuals$height(CallbackInfoReturnable<Integer> cir) {
        if (PlayerPlus.chatCompact()) cir.setReturnValue(Math.min(cir.getReturnValue(), Math.round(Modules.CHAT_PLUS.f("lines")) * 9));
    }
}
