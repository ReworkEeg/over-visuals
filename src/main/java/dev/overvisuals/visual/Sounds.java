package dev.overvisuals.visual;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Звуки мода (assets/overvisuals/sounds) и, по желанию, стандартные звуки Minecraft. */
public final class Sounds {
    public static void play(String name, float volume) {
        play(name, 1f, volume);
    }

    public static void play(String name, float pitch, float volume) {
        if (volume <= 0) return;
        SoundEvent event = SoundEvent.of(Identifier.of("overvisuals", name));
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(event, pitch, volume));
    }

    /** Стандартный звук игры по его имени, например "entity.experience_orb.pickup". */
    public static void vanilla(String id, float pitch, float volume) {
        if (volume <= 0) return;
        SoundEvent event = SoundEvent.of(Identifier.ofVanilla(id));
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(event, pitch, volume));
    }
}
