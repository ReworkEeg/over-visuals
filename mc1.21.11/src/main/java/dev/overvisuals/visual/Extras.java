package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Fullbright, Jump Circles и China Hat. */
public final class Extras {
    private record Circle(Vec3d pos, long time) {}

    private static final List<Circle> CIRCLES = new ArrayList<>();
    private static boolean wasOnGround, addedVision;

    public static void tick(MinecraftClient mc) {
        // ночное зрение только на клиенте; своё настоящее зелье не снимаем
        if (Modules.FULLBRIGHT.enabled) {
            if (addedVision || !mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                mc.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1000, 0, false, false, false));
                addedVision = true;
            }
        } else if (addedVision) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            addedVision = false;
        }
        boolean onGround = mc.player.isOnGround();
        if (Modules.JUMP_CIRCLES.enabled && wasOnGround && !onGround && mc.player.getVelocity().y > 0) {
            CIRCLES.add(new Circle(new Vec3d(mc.player.getX(), mc.player.getY() + 0.03, mc.player.getZ()),
                    System.currentTimeMillis()));
        }
        wasOnGround = onGround;
    }

    public static void reset() {
        CIRCLES.clear();
        addedVision = false;
    }

    public static void render(MinecraftClient mc, float delta) {
        Module j = Modules.JUMP_CIRCLES;
        long life = (long) (j.f("life") * 1000), now = System.currentTimeMillis();
        CIRCLES.removeIf(c -> now - c.time > life);
        for (Circle c : CIRCLES) {
            float k = (now - c.time) / (float) life;
            double radius = j.f("radius") * (1 - (1 - k) * (1 - k));
            float fade = (float) Math.pow(1 - k, 1.3);
            Mesh.glowRing(c.pos, radius, j.f("width") * (1 - 0.35 * k), j.color(), fade);
        }
        if (Modules.CHINA_HAT.enabled && !mc.options.getPerspective().isFirstPerson() && !mc.player.isInvisible()) {
            hat(mc.player.getLerpedPos(delta), mc.player.getHeight() + 0.06);
        }
    }

    /** Конус держится за голову: наклоняется и переворачивается вместе с ней (эмоции, присед, персонажи). */
    private static void hat(Vec3d feet, double height) {
        Module m = Modules.CHINA_HAT;
        int color = m.color(), n = 48;
        double radius = 0.6 * m.f("size") / 100.0;
        float a = m.f("alpha") / 100f;
        org.joml.Matrix4f head = HatSpot.get();
        java.util.function.Function<Vec3d, Vec3d> place = head == null ? v -> feet.add(v.x, height + v.y, v.z) : v -> {
            org.joml.Vector3f r = head.transformPosition(new org.joml.Vector3f((float) v.x, (float) v.y, (float) v.z));
            return feet.add(r.x, r.y, r.z);
        };
        Vec3d top = place.apply(new Vec3d(0, 0.3 * m.f("size") / 100.0, 0));
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n, u = Math.PI * 2 * (i + 1) / n;
            Vec3d p = place.apply(new Vec3d(Math.cos(t) * radius, -0.05, Math.sin(t) * radius));
            Vec3d q = place.apply(new Vec3d(Math.cos(u) * radius, -0.05, Math.sin(u) * radius));
            int c = Mesh.alpha(color, a * (0.8f + 0.2f * (float) Math.sin(t)));
            Mesh.solid(top, p, q, top, c);
            Mesh.line(p, q, 0.018, Mesh.alpha(color, 1), true);
        }
    }
}
