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
        Shockwaves.tick(mc);
        boolean onGround = mc.player.isOnGround();
        if (Modules.JUMP_CIRCLES.enabled && wasOnGround && !onGround && mc.player.getVelocity().y > 0) {
            CIRCLES.add(new Circle(new Vec3d(mc.player.getX(), mc.player.getY() + 0.03, mc.player.getZ()),
                    System.currentTimeMillis()));
        }
        wasOnGround = onGround;
    }

    public static void reset() {
        CIRCLES.clear();
        Shockwaves.reset();
        addedVision = false;
    }

    public static void render(MinecraftClient mc, float delta) {
        Module j = Modules.JUMP_CIRCLES;
        long life = (long) (j.f("life") * 1000), now = System.currentTimeMillis();
        CIRCLES.removeIf(c -> now - c.time > life);
        for (Circle c : CIRCLES) {
            float k = (now - c.time) / (float) life;
            double radius = j.f("radius") * (1 - (1 - k) * (1 - k));
            if (j.i("mode") == 1) {
                word(c.pos, j.f("radius"), k, (now - c.time) / 1000.0, j.color());
                continue;
            }
            if (j.i("mode") == 2) {
                swirl(c.pos, j.f("radius"), k, (now - c.time) / 1000.0, j.color());
                continue;
            }
            float fade = (float) Math.pow(1 - k, 1.3);
            Mesh.glowRing(c.pos, radius, j.f("width") * (1 - 0.35 * k), j.color(), fade);
        }
        if (Modules.CHINA_HAT.enabled && !mc.options.getPerspective().isFirstPerson() && !mc.player.isInvisible()) {
            hat(mc.player.getLerpedPos(delta), mc.player.getHeight() + 0.06);
        }
    }

    private static final net.minecraft.util.Identifier WORD = Motes.tex("word"), WORD_SMALL = Motes.tex("word_s"), WORD_GLOW = Motes.tex("word_g"),
            SWIRL_A = Motes.tex("swirl_0"), SWIRL_B = Motes.tex("swirl_1");

    /** Картинка на земле, повёрнутая на угол a. */
    private static void floor(net.minecraft.util.Identifier tex, Vec3d c, double half, double a, int color, boolean mirror) {
        double x = Math.cos(a) * half, z = Math.sin(a) * half;
        Mesh.sprite(tex, c, new Vec3d(x, 0, z), mirror ? new Vec3d(-z, 0, x) : new Vec3d(z, 0, -x), color);
    }

    /** Появление с лёгким разгоном и плавное исчезание в конце, k от 0 до 1. */
    private static float show(float k) {
        float in = Math.min(1, k / 0.12f), out = Math.min(1, (1 - k) / 0.4f);
        return in * out * out * (3 - 2 * out);
    }

    /** Кольцо с надписью Over Visuals по кругу: раскрывается от ног и медленно поворачивается. */
    private static void word(Vec3d c, double radius, float k, double t, int color) {
        float e = Math.min(1, k / 0.35f), a = show(k);
        e = 1 - (1 - e) * (1 - e) * (1 - e);
        double half = radius * (0.35 + 0.65 * e) / 0.91, turn = t * 0.55 - (1 - e) * 1.2;
        floor(WORD_GLOW, c, half, turn, Mesh.alpha(color, a * 0.8f), false);
        boolean far = Mesh.camera().distanceTo(c) > radius * 3.2;
        floor(far ? WORD_SMALL : WORD, c.add(0, 0.006, 0), half, turn, Mesh.alpha(Fx.white(color, 0.45f), a), false);
    }

    /** Вихрь из тонких нитей света: два слоя крутятся навстречу, вокруг разлетаются мерцающие пылинки. */
    private static void swirl(Vec3d c, double radius, float k, double t, int color) {
        float e = 1 - (1 - k) * (1 - k) * (1 - k), a = show(k);
        double half = radius * (0.45 + 0.55 * e) / 0.74, seed = c.x * 3.1 + c.z * 1.7;
        Motes.light(c, new Vec3d(half * 1.1, 0, 0), new Vec3d(0, 0, half * 1.1), color, a * 0.05f);
        floor(SWIRL_A, c, half, seed + t * 1.9, Mesh.alpha(color, a), false);
        floor(SWIRL_B, c.add(0, 0.006, 0), half * 1.02, seed - t * 1.3, Mesh.alpha(color, a * 0.9f), true);
        floor(SWIRL_A, c.add(0, 0.012, 0), half, seed + t * 1.9, Mesh.alpha(0xFFFFFFFF, a * 0.5f), false); // светлая сердцевина нитей
        for (int i = 0; i < 44; i++) {
            double h1 = Fx.hash(seed + i * 1.7), h2 = Fx.hash(seed + i * 4.3), h3 = Fx.hash(seed + i * 9.1);
            double ang = h1 * Math.PI * 2 + t * (0.5 + h2 * 0.8), d = half * (0.66 + (h3 - 0.35) * 0.5 * (0.4 + e));
            float tw = (float) (0.35 + 0.65 * Math.abs(Math.sin(t * (2 + h2 * 4) + i)));
            Motes.shape(Motes.BALL, c.add(Math.cos(ang) * d, 0.03 + h2 * 0.22 * e, Math.sin(ang) * d), 0.009 + 0.012 * h3 * h3, 0, 0,
                    Fx.white(color, 0.55f), a * tw, 1f);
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
