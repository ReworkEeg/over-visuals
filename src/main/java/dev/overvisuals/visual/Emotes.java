package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;

/** Танцы своего персонажа. Анимация только визуальная: сервер и другие игроки её не видят. */
public final class Emotes {
    public static boolean playing;
    private static long start;
    private static double limit;          // секунды, 0 - пока не остановят
    private static boolean fromKill;
    private static Perspective before;
    private static boolean camera;
    private static PositionedSoundInstance music;

    private static double time() { return (System.nanoTime() - start) / 1e9; }

    public static void start(MinecraftClient mc, boolean kill) {
        if (mc.player == null || !Modules.EMOTES.enabled) return;
        if (playing) stop(mc);
        playing = true;
        fromKill = kill;
        start = System.nanoTime();
        limit = kill ? Modules.EMOTES.f("time") : 0;
        camera = Modules.EMOTES.on("camera");
        if (camera) {
            before = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        }
        float volume = Modules.EMOTES.f("volume") / 100f;
        if (volume > 0) {
            String[] tracks = {"beat_griddy", "beat_egypt", "beat_floss"};
            music = new PositionedSoundInstance(Identifier.of("overvisuals", tracks[mode()]), SoundCategory.MASTER,
                    volume, 1f, SoundInstance.createRandom(), true, 0, SoundInstance.AttenuationType.NONE,
                    0, 0, 0, true);
            mc.getSoundManager().play(music);
        }
    }

    public static void stop(MinecraftClient mc) {
        if (!playing) return;
        playing = false;
        if (music != null) mc.getSoundManager().stop(music);
        music = null;
        if (camera && before != null) mc.options.setPerspective(before);
        camera = false;
    }

    public static void tick(MinecraftClient mc, KeyBinding key) {
        while (key.wasPressed()) {
            if (playing) stop(mc);
            else start(mc, false);
        }
        if (!playing) return;
        if (!Modules.EMOTES.enabled || mc.player == null || !mc.player.isAlive()) {
            stop(mc);
            return;
        }
        if (limit > 0 && time() > limit) stop(mc);
        // своё движение отменяет танец (после убийства танец доигрывает до конца)
        GameOptions o = mc.options;
        boolean moving = o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed()
                || o.rightKey.isPressed() || o.jumpKey.isPressed() || o.sneakKey.isPressed();
        if (!fromKill && moving && time() > 0.4) stop(mc);
    }

    public static void onKill(MinecraftClient mc) {
        if (Modules.EMOTES.enabled && Modules.EMOTES.on("kill")) start(mc, true);
    }

    public static void reset() {
        playing = false;
        music = null;
        camera = false;
    }

    /** Отдаление камеры на время танца. */
    public static float cameraDistance(float vanilla) {
        if (!playing || !camera) return vanilla;
        return vanilla * Modules.EMOTES.f("dist") / 4f;
    }

    public static boolean isSelf(EntityRenderState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return playing && mc.player != null && state instanceof PlayerEntityRenderState p && p.id == mc.player.getId();
    }

    private static int mode() { return Modules.EMOTES.i("mode"); }

    private static double beat() { return time() * 2.0; } // 120 ударов в минуту

    /** Насколько танец "проявился": плавное начало. */
    private static float weight() { return (float) smooth(time() / 0.3); }

    /** Поворот всего тела в градусах. */
    public static float bodyYaw() {
        double b = beat();
        return switch (mode()) {
            case 0 -> (float) (Math.sin(b * Math.PI) * 6);
            case 1 -> (float) (Math.sin(b * Math.PI / 4) * 28);
            default -> (float) (Math.sin(b * Math.PI) * 8);
        } * weight();
    }

    public static void pose(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm,
                            ModelPart rightLeg, ModelPart leftLeg) {
        double b = beat();
        float w = weight();
        switch (mode()) {
            case 0 -> griddy(b, w, head, body, rightArm, leftArm, rightLeg, leftLeg);
            case 1 -> egypt(b, w, head, body, rightArm, leftArm, rightLeg, leftLeg);
            default -> floss(b, w, head, body, rightArm, leftArm, rightLeg, leftLeg);
        }
    }

    /**
     * Get Griddy: на каждый счёт прямая нога выбрасывается вперёд на пятку (ноги по очереди),
     * а ладони "очками" подходят к глазам и уходят от них.
     */
    private static void griddy(double b, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                               ModelPart rl, ModelPart ll) {
        double f = b - Math.floor(b);
        boolean right = ((int) Math.floor(b)) % 2 == 0;
        // быстрый выброс ноги и плавный возврат
        double kick = f < 0.3 ? smooth(f / 0.3) : 1 - smooth((f - 0.3) / 0.7);
        double heel = -0.95 * kick, stand = 0.12 * kick;
        set(rl, right ? heel : stand, 0, 0.05, w);
        set(ll, right ? stand : heel, 0, -0.05, w);
        // руки: у глаз в начале счёта, от глаз - на ударе пяткой
        double eyes = 0.5 + 0.5 * Math.cos(f * Math.PI * 2);
        double pitch = mix(-1.25, -2.62, eyes);
        set(ra, pitch, mix(0.0, 0.32, eyes), mix(0.42, -0.5, eyes), w);
        set(la, pitch, mix(0.0, -0.32, eyes), mix(-0.42, 0.5, eyes), w);
        set(body, 0, (right ? 1 : -1) * 0.1 * kick, 0, w);
        set(head, -0.05 - 0.12 * kick, 0, (right ? 1 : -1) * 0.06 * kick, w);
        // подскок в такт
        lift(-1.4 * Math.sin(f * Math.PI) * w, head, body, ra, la, rl, ll);
    }

    /** "Египетский" танец: рука вперёд ладонью вверх, другая назад, голова скользит в стороны. */
    private static void egypt(double b, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        double k = Math.cos(b * Math.PI / 2);
        double kr = smooth(k * 2), kl = smooth(-k * 2);
        set(ra, -1.55 * kr + 0.55 * kl, -0.25 * kr, 0.12 + 0.25 * kl, w);
        set(la, -1.55 * kl + 0.55 * kr, 0.25 * kl, -0.12 - 0.25 * kr, w);
        double step = Math.sin(b * Math.PI);
        set(rl, 0.32 * step, 0, 0.03, w);
        set(ll, -0.32 * step, 0, -0.03, w);
        set(head, 0.05, 0, 0, w);
        head.pivotX = def(head).pivotX() + (float) (1.7 * Math.sin(b * Math.PI) * w);
        set(body, 0, 0.12 * step, 0, w);
        lift(-0.7 * Math.abs(step) * w, head, body, ra, la, rl, ll);
    }

    /** Флосс: прямые руки вместе от бока к боку, одна спереди, другая сзади, бёдра в противоход. */
    private static void floss(double b, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        double s = Math.sin(b * Math.PI);
        double swing = -0.8 * s;
        set(ra, -0.45 * s, 0, swing, w);
        set(la, 0.45 * s, 0, swing, w);
        double hips = -1.6 * s * w;
        for (ModelPart p : new ModelPart[]{head, body, ra, la, rl, ll}) p.pivotX = def(p).pivotX() + (float) hips;
        // ноги наклоняются так, чтобы ступни остались на месте
        set(rl, 0, 0, hips / 12, 1);
        set(ll, 0, 0, hips / 12, 1);
        set(body, 0, 0, 0, w);
        set(head, 0, 0, 0.12 * s, w);
    }

    private static ModelTransform def(ModelPart p) { return p.getDefaultTransform(); }

    private static void lift(double dy, ModelPart... parts) {
        for (ModelPart p : parts) p.pivotY = def(p).pivotY() + (float) dy;
    }

    private static void set(ModelPart p, double pitch, double yaw, double roll, float w) {
        p.pitch = (float) mix(p.pitch, pitch, w);
        p.yaw = (float) mix(p.yaw, yaw, w);
        p.roll = (float) mix(p.roll, roll, w);
    }

    private static double mix(double a, double b, double k) { return a + (b - a) * k; }

    private static double smooth(double v) {
        v = Math.max(0, Math.min(1, v));
        return v * v * (3 - 2 * v);
    }
}
