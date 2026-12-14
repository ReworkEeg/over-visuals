package dev.overvisuals.core;

import java.util.List;

/** Пресеты одним кликом: PvP, красивый, максимум FPS. */
public final class Presets {
    private Presets() { }

    public static void apply(int which) {
        List<Module> on, off;
        switch (which) {
            case 0 -> { // PvP: всё для боя, ничего лишнего
                on = List.of(Modules.TARGET_HUD, Modules.TARGET_ESP, Modules.HIT_SOUND, Modules.HITMARKER, Modules.COMBO,
                        Modules.COOLDOWNS, Modules.TOTEMS, Modules.DURABILITY, Modules.NAMETAGS, Modules.ARMOR, Modules.POTIONS,
                        Modules.TOGGLE_SPRINT, Modules.CROSSHAIR, Modules.TRAJECTORIES, Modules.DAMAGE_NUMBERS, Modules.FULLBRIGHT, Modules.NO_RENDER);
                off = List.of(Modules.SHADERS, Modules.MOTION_BLUR, Modules.PARTICLES, Modules.WEATHER, Modules.SKYBOX, Modules.BREADCRUMBS);
            }
            case 1 -> { // Красивый
                on = List.of(Modules.SHADERS, Modules.SKYBOX, Modules.TRAILS, Modules.JUMP_CIRCLES, Modules.KILL_EFFECT, Modules.HIT_PARTICLES,
                        Modules.PARTICLES, Modules.HAND_SHADER, Modules.ITEM_PHYSICS, Modules.BLOCK_BREAK, Modules.DAMAGE_NUMBERS,
                        Modules.NAMETAGS, Modules.MUSIC, Modules.NOTIFICATIONS, Modules.CUSTOM_INV, Modules.BETTER_ANIM);
                off = List.of(Modules.FPS_BOOST);
            }
            default -> { // Максимум FPS
                on = List.of(Modules.FPS_BOOST);
                off = List.of(Modules.SHADERS, Modules.MOTION_BLUR, Modules.GLOW_AURA, Modules.HAND_SHADER, Modules.SKYBOX, Modules.PARTICLES,
                        Modules.TRAILS, Modules.WEATHER, Modules.KILL_EFFECT, Modules.ITEMS_3D, Modules.BREADCRUMBS, Modules.BLOCK_BREAK);
            }
        }
        for (Module m : on) m.enabled = true;
        for (Module m : off) m.enabled = false;
        Config.save();
    }
}
