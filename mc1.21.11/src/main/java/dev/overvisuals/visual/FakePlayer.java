package dev.overvisuals.visual;

import com.mojang.authlib.GameProfile;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/** Манекен только на клиенте для проверки визуалов. Сервер о нём не знает. */
public final class FakePlayer {
    private static OtherClientPlayerEntity fake;
    private static Vec3d spot;
    private static long deadAt;

    public static void tick(MinecraftClient mc) {
        if (!Modules.FAKE_PLAYER.enabled) {
            remove();
            spot = null;
            return;
        }
        if (fake != null && fake.getEntityWorld() != mc.world) reset();
        if (fake == null || fake.isRemoved()) {
            spawn(mc);
        } else if (fake.getHealth() <= 0) {
            if (deadAt == 0) deadAt = System.currentTimeMillis();
            else if (System.currentTimeMillis() - deadAt > Modules.FAKE_PLAYER.f("respawn") * 1000) {
                remove();
                spawn(mc);
            }
        }
    }

    private static void spawn(MinecraftClient mc) {
        if (spot == null) {
            double yaw = Math.toRadians(mc.player.getYaw());
            spot = new Vec3d(mc.player.getX() - Math.sin(yaw) * 2.5, mc.player.getY(),
                    mc.player.getZ() + Math.cos(yaw) * 2.5);
        }
        fake = new OtherClientPlayerEntity(mc.world, new GameProfile(UUID.randomUUID(), "FakePlayer"));
        fake.setId(-1337);
        float face = mc.player.getYaw() + 180;
        fake.refreshPositionAndAngles(spot.x, spot.y, spot.z, face, 0);
        fake.setBodyYaw(face);
        fake.setHeadYaw(face);
        if (Modules.FAKE_PLAYER.on("armor")) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
                fake.equipStack(slot, mc.player.getEquippedStack(slot).copy());
            }
        }
        fake.setHealth(Modules.FAKE_PLAYER.f("hp"));
        mc.world.addEntity(fake);
        deadAt = 0;
    }

    /** true, если ударили манекен: тогда удар не отправляется на сервер. */
    public static boolean hit(Entity entity) {
        if (fake == null || entity != fake) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (fake.getHealth() <= 0) return true;
        Combat.onAttack(fake);
        float damage = 1 + 6 * mc.player.getAttackCooldownProgress(0.5f);
        mc.player.resetTicksSince();
        fake.setHealth(Math.max(0, fake.getHealth() - damage));
        fake.maxHurtTime = 10;
        fake.hurtTime = 10;
        Sounds.play("hurt", 0.8f);
        return true;
    }

    private static void remove() {
        if (fake != null && MinecraftClient.getInstance().world == fake.getEntityWorld()) {
            MinecraftClient.getInstance().world.removeEntity(fake.getId(), Entity.RemovalReason.DISCARDED);
        }
        fake = null;
    }

    public static void reset() {
        fake = null;
        spot = null;
        deadAt = 0;
    }
}
