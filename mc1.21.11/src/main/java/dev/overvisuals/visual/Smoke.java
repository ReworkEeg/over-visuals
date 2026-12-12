package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Собственный дым мода: мягкие клубы, которые растут, поднимаются и тают. */
public final class Smoke {
    private static final class Puff {
        Vec3d pos, vel;
        double radius;
        float age, life, alpha;
        int color;
    }

    private static final List<Puff> PUFFS = new ArrayList<>();
    private static long last = System.nanoTime();

    public static void add(Vec3d pos, Vec3d vel, double radius, float life, int color, float alpha) {
        if (PUFFS.size() >= 600) return;
        Puff p = new Puff();
        p.pos = pos;
        p.vel = vel;
        p.radius = radius;
        p.life = life;
        p.color = color;
        p.alpha = alpha;
        PUFFS.add(p);
    }

    public static void clear() { PUFFS.clear(); }

    public static void render(boolean paused) {
        long now = System.nanoTime();
        float dt = paused ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        PUFFS.removeIf(p -> (p.age += dt) >= p.life);
        for (Puff p : PUFFS) {
            p.pos = p.pos.add(p.vel.multiply(dt));
            p.vel = p.vel.multiply(Math.exp(-1.6 * dt)).add(0, 0.5 * dt, 0);
            float k = p.age / p.life;
            // дым из кубиков: растёт, потом уменьшается и исчезает
            Voxel.smoke(p.pos, p.radius * (1 + k * 1.2), p.color, (1 - k) * Math.min(1f, p.age * 12), p.radius * 977 + p.age * 1.5);
        }
    }
}
