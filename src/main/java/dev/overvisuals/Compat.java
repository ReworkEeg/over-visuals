package dev.overvisuals;

import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;

/** Мелкие отличия API 1.21.4 от 1.21.11 (то, что общий код вызывает одинаково). */
public final class Compat {
    private Compat() { }

    public static Identifier skin(PlayerListEntry e) {
        return e.getSkinTextures().texture();
    }

    public static java.util.UUID id(PlayerListEntry e) {
        return e.getProfile().getId();
    }

    public static float tickDelta() {
        return net.minecraft.client.MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
    }

    public static boolean invertY() {
        return net.minecraft.client.MinecraftClient.getInstance().options.getInvertYMouse().getValue();
    }

    public static boolean keyDown(int code) {
        return net.minecraft.client.util.InputUtil.isKeyPressed(net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle(), code);
    }
}
