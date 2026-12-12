package dev.overvisuals.mixin;

import dev.overvisuals.net.OvUsers;
import net.minecraft.client.option.GameOptions;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Метка Over Visuals, которую видят другие игроки на любом сервере (даже без мода на сервере):
 * в настройках скина есть 7 частей (бит 0-6), свободный 8-й бит сервер просто пересылает всем.
 * На вид скина он не влияет.
 */
@Mixin(GameOptions.class)
public class GameOptionsMixin {
    @Inject(method = "getSyncedOptions", at = @At("RETURN"))
    private void overvisuals$mark(CallbackInfoReturnable<SyncedClientOptions> cir) {
        SyncedClientOptions o = cir.getReturnValue();
        ((SyncedClientOptionsAccessor) (Object) o).overvisuals$setParts(o.playerModelParts() | OvUsers.MARK);
    }
}
