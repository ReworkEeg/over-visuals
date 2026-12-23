package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Следит за теми, кого вы били: урон, цель для HUD/ESP, момент убийства. */
public final class Combat {
    private static final class Hit {
        float health;
        long time;
        boolean died;
    }

    private static final Map<LivingEntity, Hit> HITS = new HashMap<>();
    private static LivingEntity lastTarget;
    private static long lastTargetTime;

    public static void onAttack(Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStandEntity || living.getHealth() <= 0) return;
        Hit hit = HITS.computeIfAbsent(living, k -> new Hit());
        hit.health = living.getHealth() + living.getAbsorptionAmount();
        hit.time = System.currentTimeMillis();
        lastTarget = living;
        KillEffects.remember(living);
        lastTargetTime = hit.time;
        dev.overvisuals.ui.HudElements.hit(false);
        if (Modules.HIT_PARTICLES.enabled && Modules.HIT_PARTICLES.i("mode") == 0) {
            WorldVisuals.burst(living);
        }
        if (Modules.HIT_PARTICLES.enabled && Modules.HIT_PARTICLES.i("mode") == 2) Blood.burst(living);
        Shockwaves.onAttack(living);
    }

    /** Сервер прислал смерть того, кого мы били. */
    public static void died(LivingEntity e) {
        Hit hit = HITS.get(e);
        if (hit != null) hit.died = true;
    }

    public static void tick(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<LivingEntity, Hit>> it = HITS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Hit> e = it.next();
            LivingEntity living = e.getKey();
            Hit hit = e.getValue();
            float health = Math.max(0, living.getHealth()) + living.getAbsorptionAmount();
            if (health < hit.health - 0.01f && Modules.HIT_PARTICLES.enabled && Modules.HIT_PARTICLES.i("mode") == 1) {
                WorldVisuals.damage(living, hit.health - health);
            }
            hit.health = health;
            if (hit.died || living.isDead() || living.getHealth() <= 0) {
                dev.overvisuals.ui.HudElements.hit(true);
                HitSound.onKill();
                Shockwaves.onKill(living);
                boolean allowed = living instanceof PlayerEntity || Modules.KILL_EFFECT.on("mobs");
                if (Modules.KILL_EFFECT.enabled && allowed) KillEffects.start(mc, living);
                if (living instanceof PlayerEntity || Modules.KILL_EFFECT.on("mobs")) Emotes.onKill(mc);
                it.remove();
            } else if (living.isRemoved() || now - hit.time > 6000) {
                it.remove();
            }
        }
    }

    /** Цель: тот, на кого смотрим, иначе тот, кого недавно били. */
    public static LivingEntity target(MinecraftClient mc) {
        if (mc.targetedEntity instanceof LivingEntity l && !(l instanceof ArmorStandEntity)
                && !ServerModels.unseen(l) && !l.isDead()) {
            lastTarget = l;
            lastTargetTime = System.currentTimeMillis();
        }
        if (lastTarget == null) return null;
        if (lastTarget.isRemoved() || lastTarget.isDead() || lastTarget.getEntityWorld() != mc.world
                || System.currentTimeMillis() - lastTargetTime > 3000) return null;
        return lastTarget;
    }

    public static void reset() {
        HITS.clear();
        lastTarget = null;
        KillEffects.reset();
    }
}
