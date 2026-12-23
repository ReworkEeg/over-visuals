package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Random;

/** Hit Sound: свой звук при ударе и при убийстве. */
public final class HitSound {
    private static final String[] OWN = {"hit_soft_bell", "hit_soft_hit", "hit_bell", "hit_neverlose", "hit_soft", "hit_bell_2"};
    private static final String[] VANILLA = {"block.note_block.bell", "entity.experience_orb.pickup", "entity.arrow.hit_player"};
    private static final Random RND = new Random();
    private static long lastHit, struckAt;
    private static Entity struck;

    private HitSound() {}

    private static float pitch(Module m) {
        float p = m.f("pitch") / 100f;
        if (m.on("random")) p *= 0.92f + RND.nextFloat() * 0.16f;
        return p;
    }

    private static void sound(int i, float pitch, float volume) {
        if (i < OWN.length) Sounds.play(OWN[i], pitch, volume);
        else Sounds.vanilla(VANILLA[Math.min(VANILLA.length - 1, i - OWN.length)], pitch, volume);
    }

    /** Удар по сущности: игрок, моб или невидимая зона удара (Interaction), за которой сервер прячет игрока. */
    public static void attack(PlayerEntity me, Entity target) {
        if (!Modules.HIT_SOUND.enabled) return;
        if (!(target instanceof LivingEntity) || target instanceof ArmorStandEntity) {
            if (me.getEntityWorld().getEntitiesByClass(PlayerEntity.class, target.getBoundingBox().expand(0.6), p -> p != me && p.isAlive()).isEmpty()) return;
        }
        struck = target;
        struckAt = System.currentTimeMillis();
        onHit();
    }

    /**
     * Обычный звук нашего удара, который заменён своим: взмах и крит у нас, вскрик у цели.
     * Удары других игроков и урон по нам слышно как раньше.
     */
    public static boolean replaces(double x, double y, double z, String sound) {
        Module m = Modules.HIT_SOUND;
        if (!m.enabled || !m.on("replace") || struck == null || System.currentTimeMillis() - struckAt > 900) return false;
        PlayerEntity me = net.minecraft.client.MinecraftClient.getInstance().player;
        if (me == null) return false;
        double mine = me.squaredDistanceTo(x, y, z), his = struck.squaredDistanceTo(x, y, z);
        if (sound.startsWith("entity.player.attack.")) return mine < 9 && mine <= his;
        return sound.startsWith("entity.") && sound.endsWith(".hurt") && his < 9 && his < mine;
    }

    private static void onHit() {
        Module m = Modules.HIT_SOUND;
        if (!m.enabled) return;
        long now = System.currentTimeMillis();
        if (now - lastHit < 40) return; // двойное срабатывание одного удара
        lastHit = now;
        sound(m.i("sound"), pitch(m), m.f("volume") / 100f);
    }

    public static void onKill() {
        Module m = Modules.HIT_SOUND;
        if (!m.enabled) return;
        float v = m.f("volume") / 100f;
        switch (m.i("kill")) {
            case 1 -> Sounds.play("kill_chime", 1f, v);
            case 2 -> Sounds.play("kill_gong", 1f, v);
            case 3 -> sound(m.i("sound"), pitch(m) * 1.5f, v);
            default -> {
            }
        }
    }
}
