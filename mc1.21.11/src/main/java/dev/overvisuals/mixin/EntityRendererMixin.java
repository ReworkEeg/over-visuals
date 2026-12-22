package dev.overvisuals.mixin;

import dev.overvisuals.core.Modules;
import dev.overvisuals.net.OvUsers;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAttachmentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
    private static final Text LOGO = Text.literal("").setStyle(Style.EMPTY.withFont(new net.minecraft.text.StyleSpriteSource.Font(Identifier.of("overvisuals", "logo"))));

    /** Свой ник над головой от 3-го лица и значок OV у игроков с модом. */
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void overvisuals$nametag(Entity entity, EntityRenderState state, float tickDelta, CallbackInfo ci) {
        if (!(entity instanceof PlayerEntity player)) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean self = player == mc.player;
        if (dev.overvisuals.visual.GuiEntity.active()) { // модель в инвентаре / Target HUD - без ника поверх интерфейса
            state.displayName = null;
            return;
        }
        if (self && Modules.SELF_NAMETAG.enabled && state.displayName == null && !mc.options.hudHidden
                && !mc.options.getPerspective().isFirstPerson() && !player.isInvisible()) {
            state.displayName = player.getDisplayName();
            state.nameLabelPos = player.getAttachments().getPointNullable(EntityAttachmentType.NAME_TAG, 0,
                    player.getLerpedYaw(tickDelta));
        }
        if (Modules.NAMETAGS.enabled) { // свои ники рисует Nametags
            state.displayName = null;
            return;
        }
        if (state.displayName == null || !Modules.SELF_NAMETAG.on("logo")) return;
        if (self || OvUsers.has(player)) {
            state.displayName = Text.empty().append(LOGO.copy().withColor(dev.overvisuals.ui.Theme.logo() & 0xFFFFFF)).append(" ").append(state.displayName);
        }
    }
}
