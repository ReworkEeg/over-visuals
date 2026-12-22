package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/**
 * Эмоции своего персонажа: колесо выбора на B (только когда модуль включён).
 * Анимация только визуальная: сервер и другие игроки её не видят.
 */
public final class Emotes {
    private Emotes() { }

    public static final String[] NAMES = {"67", "Дэб", "Шаффл", "Лузер", "Робот", "Волна", "Прыжки", "Поклон"};
    public static final String[] HINTS = {"Жест 6-7, вращение на голове, отжимания и взлёт вертолётом",
            "Резкий дэб то вправо, то влево", "Быстрые шаги шаффла с пружинкой", "Буква L у лба и прыжки с ноги на ногу",
            "Механические движения робота", "Волна руками через всё тело", "Прыжки звёздочкой", "Вежливый поклон"};
    /** Длительность эмоции в секундах (0 - пока не прервёте). */
    private static final double[] LENGTH = {12, 0, 0, 0, 0, 0, 0, 0};
    private static final String[] TRACK = {"beat_a", "beat_b", "beat_c", "beat_a", "beat_c", "beat_b", "beat_a", "beat_b"};

    public static boolean playing;
    public static KeyBinding key;
    private static int emote;
    private static long start;
    private static double limit;
    private static boolean fromKill;
    private static Perspective before;
    private static boolean camera;
    private static PositionedSoundInstance music;

    /** Предпросмотр в колесе выбора: какая эмоция и с какого момента. */
    public static int preview = -1;
    private static long previewStart;

    public static int last() { return Math.max(0, Math.min(NAMES.length - 1, Modules.EMOTES.i("last"))); }

    private static double time() { return (System.nanoTime() - (preview >= 0 && !playing ? previewStart : start)) / 1e9; }

    private static int cur() { return preview >= 0 && !playing ? preview : emote; }

    public static void setPreview(int i) {
        if (i == preview) return;
        preview = i;
        previewStart = System.nanoTime();
    }

    public static void start(MinecraftClient mc, int which, boolean kill) {
        if (mc.player == null || !Modules.EMOTES.enabled) return;
        if (playing) stop(mc);
        preview = -1;
        emote = Math.max(0, Math.min(NAMES.length - 1, which));
        Modules.EMOTES.get("last").value = emote;
        playing = true;
        fromKill = kill;
        start = System.nanoTime();
        limit = kill ? Math.max(Modules.EMOTES.f("time"), LENGTH[emote]) : LENGTH[emote];
        camera = Modules.EMOTES.on("camera");
        if (camera) {
            before = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        }
        float volume = Modules.EMOTES.f("volume") / 100f;
        if (volume > 0) {
            music = new PositionedSoundInstance(Identifier.of("overvisuals", TRACK[emote]), SoundCategory.MASTER,
                    volume, 1f, SoundInstance.createRandom(), true, 0, SoundInstance.AttenuationType.NONE,
                    0, 0, 0, true);
            mc.getSoundManager().play(music);
        }
    }

    /** Для тестов: перемотать эмоцию вперёд. */
    public static void skip(double seconds) { start -= (long) (seconds * 1e9); }

    public static void stop(MinecraftClient mc) {
        if (!playing) return;
        playing = false;
        if (music != null) mc.getSoundManager().stop(music);
        music = null;
        if (camera && before != null) mc.options.setPerspective(before);
        camera = false;
    }

    /** B: при включённом модуле открывает колесо (или останавливает эмоцию), при выключенном - ничего. */
    public static void tick(MinecraftClient mc, KeyBinding key) {
        Emotes.key = key;
        while (key.wasPressed()) {
            if (!Modules.EMOTES.enabled) continue;
            if (playing) stop(mc);
            else if (mc.currentScreen == null) mc.setScreen(new dev.overvisuals.ui.EmoteWheel());
        }
        if (!playing) return;
        if (!Modules.EMOTES.enabled || mc.player == null || !mc.player.isAlive()) {
            stop(mc);
            return;
        }
        if (limit > 0 && time() > limit) stop(mc);
        GameOptions o = mc.options;
        boolean moving = o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed()
                || o.rightKey.isPressed() || o.jumpKey.isPressed() || o.sneakKey.isPressed();
        if (!fromKill && moving && time() > 0.4) stop(mc);
    }

    public static void onKill(MinecraftClient mc) {
        if (Modules.EMOTES.enabled && Modules.EMOTES.on("kill")) start(mc, last(), true);
    }

    public static void reset() {
        playing = false;
        music = null;
        camera = false;
        preview = -1;
    }

    public static float cameraDistance(float vanilla) {
        if (!playing || !camera) return vanilla;
        float d = vanilla * Modules.EMOTES.f("dist") / 4f;
        if (emote == 0 && time() > 9) d *= 1.4f; // вертолёт: камера отъезжает, чтобы было видно взлёт
        return d;
    }

    public static boolean isSelf(EntityRenderState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return (playing || preview >= 0) && mc.player != null && state instanceof PlayerEntityRenderState p && p.id == mc.player.getId();
    }

    private static float weight() { return (float) smooth(time() / 0.3); }

    /** Поворот всего тела в градусах. */
    public static float bodyYaw() {
        double t = time();
        float w = weight();
        return switch (cur()) {
            case 1 -> (float) (Math.sin(t * Math.PI / 1.2) * 10) * w;
            case 2 -> (float) (Math.sin(t * Math.PI * 2) * 12) * w;
            case 4 -> (float) (Math.round(Math.sin(t * Math.PI / 1.5) * 2) * 15) * w;
            default -> 0;
        };
    }

    // ================= «67» =================
    private static final double P1 = 3, P2 = 6, P3 = 9; // жест -> на голове -> отжимания -> вертолёт

    /** Перемещения всего тела (крутиться на голове, отжиматься, взлетать) - в осях сущности, ноги в нуле. */
    public static void transform(MatrixStack ms, boolean gui) {
        double t = time();
        float w = weight();
        switch (cur()) {
            case 0 -> {
                if (t < P1) bounce(ms, 0.06 * Math.abs(Math.sin(t * Math.PI * 2.5)) * w);
                else if (t < P2) {
                    // вращение на голове: тело переворачивается вокруг середины роста и крутится
                    double k = smooth((t - P1) / 0.35) * (1 - smooth((t - P2 + 0.3) / 0.3));
                    double spin = (t - P1) * (360 + 360 * Math.min(1, (t - P1) / 1.5));
                    ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) (spin * k)));
                    ms.translate(0, 0.95 * k + 0.02, 0);
                    ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (180 * k)));
                    ms.translate(0, -0.95 * k, 0);
                } else if (t < P3) {
                    // отжимания: лицом вниз, тело ходит вверх-вниз
                    double k = smooth((t - P2) / 0.35) * (1 - smooth((t - P3 + 0.3) / 0.3));
                    double bob = 0.5 + 0.5 * Math.cos((t - P2) * Math.PI * 2 / 0.75);
                    ms.translate(0, (0.18 + 0.22 * bob) * k, 0.9 * k);
                    ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (-90 * k)));
                } else {
                    // вертолёт: руки вверх, раскрутка и взлёт
                    double s = t - P3;
                    double spin = 120 * s * s + 200 * s;
                    double lift = Math.max(0, s - 0.6);
                    lift = lift * lift * 0.9;
                    if (gui) lift = Math.min(lift, 0.25);
                    ms.translate(0, lift, 0);
                    ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) spin));
                }
            }
            case 2 -> bounce(ms, 0.08 * Math.abs(Math.sin(time() * Math.PI * 2)) * w);
            case 3 -> bounce(ms, 0.12 * Math.abs(Math.sin(time() * Math.PI * 2.4)) * w);
            case 6 -> bounce(ms, 0.45 * Math.abs(Math.sin(time() * Math.PI * 1.4)) * w);
            case 7 -> {
                double b = t % 2.4;
                double k = b < 0.5 ? smooth(b / 0.5) : b < 1.4 ? 1 : 1 - smooth((b - 1.4) / 0.5);
                ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (-38 * k * w)));
            }
            default -> { }
        }
    }

    private static void bounce(MatrixStack ms, double dy) { ms.translate(0, dy, 0); }

    public static void pose(ModelPart head, ModelPart body, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        double t = time();
        float w = weight();
        switch (cur()) {
            case 0 -> sixSeven(t, w, head, body, ra, la, rl, ll);
            case 1 -> dab(t, w, head, body, ra, la, rl, ll);
            case 2 -> shuffle(t, w, head, body, ra, la, rl, ll);
            case 3 -> loser(t, w, head, body, ra, la, rl, ll);
            case 4 -> robot(t, w, head, body, ra, la, rl, ll);
            case 5 -> wave(t, w, head, body, ra, la, rl, ll);
            case 6 -> jacks(t, w, head, body, ra, la, rl, ll);
            default -> bow(t, w, head, body, ra, la, rl, ll);
        }
    }

    private static void sixSeven(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                                 ModelPart rl, ModelPart ll) {
        if (t < P1) {
            // ладони вперёд и по очереди вверх-вниз, как весы: «шесть - семь»
            double s = Math.sin(t * Math.PI * 2.5);
            set(ra, -1.25 + 0.45 * s, -0.15, 0.08, w);
            set(la, -1.25 - 0.45 * s, 0.15, -0.08, w);
            set(head, 0.1, 0.25 * s, 0.08 * s, w);
            set(rl, 0, 0, 0.06, w);
            set(ll, 0, 0, -0.06, w);
        } else if (t < P2) {
            // на голове: руки упираются в пол, ноги раскрыты буквой V
            set(ra, -2.9, 0, 0.45, 1);
            set(la, -2.9, 0, -0.45, 1);
            set(rl, 0, 0, 0.55, 1);
            set(ll, 0, 0, -0.55, 1);
            set(head, 0, 0, 0, 1);
        } else if (t < P3) {
            // отжимания: руки упираются в землю, голова смотрит вперёд
            double bob = 0.5 + 0.5 * Math.cos((t - P2) * Math.PI * 2 / 0.75);
            set(ra, -1.57 + 0.25 * (1 - bob), 0, 0.12, 1);
            set(la, -1.57 + 0.25 * (1 - bob), 0, -0.12, 1);
            set(head, -0.6, 0, 0, 1);
            set(rl, 0, 0, 0.04, 1);
            set(ll, 0, 0, -0.04, 1);
        } else {
            // вертолёт: руки вверх лопастями, ноги свисают
            double k = smooth((t - P3) / 0.4);
            set(ra, -3.0, 0, 0.35, (float) k);
            set(la, -3.0, 0, -0.35, (float) k);
            set(head, -0.3, 0, 0, 1);
            double dangle = Math.sin((t - P3) * 9) * 0.15;
            set(rl, dangle, 0, 0.1, 1);
            set(ll, -dangle, 0, -0.1, 1);
        }
    }

    private static void dab(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                            ModelPart rl, ModelPart ll) {
        double s = Math.sin(t * Math.PI / 1.2);
        double k = Math.max(-1, Math.min(1, s * 3)); // резкий переход между сторонами
        double r = Math.max(0, k), l = Math.max(0, -k);
        // дэб влево: правая рука согнута у лица, левая вытянута вверх-в сторону
        set(ra, -1.75 * r - 2.3 * l, -0.9 * r, 0.25 * r + 2.0 * l, w);
        set(la, -2.3 * r - 1.75 * l, 0.9 * l, -2.0 * r - 0.25 * l, w);
        set(head, 0.55 * Math.abs(k), 0.45 * k, 0, w);
        set(body, 0.12 * Math.abs(k), 0, 0, w);
        set(rl, 0, 0, 0.08, w);
        set(ll, 0, 0, -0.08, w);
    }

    private static void shuffle(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                                ModelPart rl, ModelPart ll) {
        double b = t * 4;
        double f = b - Math.floor(b);
        boolean right = ((int) Math.floor(b)) % 2 == 0;
        double kick = Math.sin(f * Math.PI);
        set(rl, right ? -0.5 * kick : 0.15 * kick, 0, right ? 0.35 * kick : 0.02, w);
        set(ll, right ? 0.15 * kick : -0.5 * kick, 0, right ? -0.02 : -0.35 * kick, w);
        double pump = Math.sin(t * Math.PI * 4);
        set(ra, -0.9 + 0.5 * pump, 0, 0.2, w);
        set(la, -0.9 - 0.5 * pump, 0, -0.2, w);
        set(head, 0.08 * Math.abs(pump), 0, 0.06 * pump, w);
    }

    private static void loser(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        double b = t * 2.4;
        double f = b - Math.floor(b);
        boolean right = ((int) Math.floor(b)) % 2 == 0;
        double kick = Math.sin(f * Math.PI);
        // правая ладонь буквой L у лба, левая рука болтается
        set(ra, -2.75, -0.4, -0.15, w);
        set(la, -0.4 * kick, 0, -0.5 - 0.3 * kick, w);
        set(rl, right ? -0.2 : 0.1, 0, right ? 0.7 * kick : 0.05, w);
        set(ll, right ? 0.1 : -0.2, 0, right ? -0.05 : -0.7 * kick, w);
        set(head, 0, 0.15 * Math.sin(b * Math.PI), 0.12 * Math.sin(b * Math.PI), w);
    }

    private static void robot(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        // позы сменяются рывками четыре раза в секунду
        int step = (int) Math.floor(t * 4) % 8;
        double[][] pose = {
                {-1.57, 0, -0.2, 0}, {-1.57, -1.57, -0.2, 0.4}, {0, -1.57, 0.2, 0.4}, {-1.57, -1.57, 0.2, -0.4},
                {-3.0, 0, 0, 0}, {-1.57, 0, 0, -0.4}, {-1.57, -3.0, 0, 0}, {0, 0, 0, 0}};
        double[] p = pose[step];
        set(ra, p[0], 0, 0.1, w);
        set(la, p[1], 0, -0.1, w);
        set(head, 0, p[3], 0, w);
        set(body, 0, p[2], 0, w);
        set(rl, 0, 0, 0, w);
        set(ll, 0, 0, 0, w);
    }

    private static void wave(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                             ModelPart rl, ModelPart ll) {
        double ph = t * Math.PI * 2;
        set(la, 0, 0, -1.57 + 0.45 * Math.sin(ph), w);
        set(head, 0, 0, 0.18 * Math.sin(ph + 1.2), w);
        set(body, 0, 0, 0.08 * Math.sin(ph + 1.8), w);
        set(ra, 0, 0, 1.57 + 0.45 * Math.sin(ph + 2.4), w);
        set(rl, 0, 0, 0.05 + 0.08 * Math.sin(ph + 2.6), w);
        set(ll, 0, 0, -0.05 + 0.08 * Math.sin(ph + 2.6), w);
    }

    private static void jacks(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        double k = Math.abs(Math.sin(t * Math.PI * 1.4));
        set(ra, 0, 0, 2.9 * k + 0.1, w);
        set(la, 0, 0, -2.9 * k - 0.1, w);
        set(rl, 0, 0, 0.4 * k, w);
        set(ll, 0, 0, -0.4 * k, w);
        set(head, -0.1 * k, 0, 0, w);
    }

    private static void bow(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                            ModelPart rl, ModelPart ll) {
        double b = t % 2.4;
        double k = b < 0.5 ? smooth(b / 0.5) : b < 1.4 ? 1 : 1 - smooth((b - 1.4) / 0.5);
        set(ra, -0.9 * k, -0.6 * k, -0.3 * k, w);
        set(la, 0.5 * k, 0, -0.15 * k, w);
        set(head, 0.3 * k, 0, 0, w);
        set(rl, 0.66 * k, 0, 0.03, w);
        set(ll, 0.66 * k, 0, -0.03, w);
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
