package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Эмоции своего персонажа: колесо выбора на B (только когда модуль включён).
 * Анимация только визуальная: сервер и другие игроки её не видят.
 */
public final class Emotes {
    private Emotes() { }

    /** По 8 эмоций на вкладку. */
    public static final String[] NAMES = {"67", "На голове", "Отжимания", "Вертолёт", "Флосс", "Дэб", "Шаффл", "Лузер",
            "Робот", "Волна", "Прыжки", "Поклон", "Хлопки", "Приседания", "Салют", "Медитация", "Раскачка", "Перешаги", "Подскоки"};
    public static final String[] HINTS = {"Ладони вверх-вниз: шесть - семь", "Вращение на голове", "Отжимания от пола",
            "Руки вверх, раскрутка и взлёт", "Руки маятником туда-сюда, бёдра навстречу", "Резкий дэб то вправо, то влево",
            "Быстрые шаги шаффла с пружинкой", "Буква L у лба и прыжки с ноги на ногу", "Механические движения робота",
            "Волна руками через всё тело", "Прыжки звёздочкой", "Вежливый поклон", "Хлопки над головой",
            "Приседания с руками вперёд", "Воинское приветствие", "Парит в позе лотоса", "Руки за голову, мах вниз и назад с приседом",
            "Шаг в сторону, рука к груди - то влево, то вправо", "Прыжки с махом ногой, ладонь у лица"};
    /** Длительность эмоции в секундах (0 - пока не прервёте). */
    private static final double[] LENGTH = {0, 0, 0, 6, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4, 0, 0, 0, 0};

    public static boolean playing;
    public static KeyBinding key;
    private static int emote;
    private static long start;
    private static double limit;
    private static boolean fromKill;
    private static Perspective before;
    private static boolean camera;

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
    }

    /** Для тестов: перемотать эмоцию вперёд. */
    public static void skip(double seconds) { start -= (long) (seconds * 1e9); }

    public static void stop(MinecraftClient mc) {
        if (!playing) return;
        playing = false;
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
        camera = false;
        preview = -1;
    }

    public static float cameraDistance(float vanilla) {
        if (!playing || !camera) return vanilla;
        float d = vanilla * Modules.EMOTES.f("dist") / 4f;
        if (emote == 3) d *= 1 + (float) Math.min(1, time() / 3) * 0.6f; // вертолёт: камера отъезжает, чтобы было видно взлёт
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
            case 2 -> 90 * w; // отжимания видно сбоку
            case 4 -> (float) (Math.sin(t * Math.PI * 2.4) * 8) * w;
            case 5 -> (float) (Math.sin(t * Math.PI / 1.2) * 10) * w;
            case 6 -> (float) (Math.sin(t * Math.PI * 2) * 12) * w;
            case 8 -> (float) (Math.round(Math.sin(t * Math.PI / 1.5) * 2) * 15) * w;
            default -> 0;
        };
    }

    /** Перемещения всего тела (на голове, отжимания, взлёт) - в осях сущности, ноги в нуле. */
    public static void transform(MatrixStack ms, boolean gui) {
        double t = time();
        float w = weight();
        switch (cur()) {
            case 0 -> bounce(ms, 0.06 * Math.abs(Math.sin(t * Math.PI * 2.5)) * w);
            case 1 -> {
                // на голове: тело переворачивается вокруг середины роста и крутится
                double k = smooth(t / 0.4);
                double spin = t < 0.4 ? 0 : (t - 0.4) * 540;
                ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) spin));
                ms.translate(0, 0.95 * k + 0.02, 0);
                ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (180 * k)));
                ms.translate(0, -0.95 * k, 0);
            }
            case 2 -> {
                // отжимания: тело лежит лицом вниз и ходит вверх-вниз на руках
                double k = smooth(t / 0.4);
                double bob = 0.5 + 0.5 * Math.cos(t * Math.PI * 2 / 0.9);
                ms.translate(0, (0.2 + 0.25 * bob) * k, 0);
                ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (-(90 - 8 * bob) * k)));
            }
            case 3 -> {
                // вертолёт: раскрутка и взлёт
                double spin = 120 * t * t + 200 * t;
                double lift = Math.max(0, t - 0.6);
                lift = lift * lift * 0.9;
                if (gui) lift = Math.min(lift, 0.25);
                ms.translate(0, lift, 0);
                ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) spin));
            }
            case 6 -> bounce(ms, 0.08 * Math.abs(Math.sin(t * Math.PI * 2)) * w);
            case 7 -> bounce(ms, 0.12 * Math.abs(Math.sin(t * Math.PI * 2.4)) * w);
            case 10 -> bounce(ms, 0.45 * Math.abs(Math.sin(t * Math.PI * 1.4)) * w);
            case 11 -> ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) (-38 * bowK(t) * w)));
            case 13 -> bounce(ms, -0.45 * (0.5 - 0.5 * Math.cos(t * Math.PI * 2 / 1.4)) * w);
            case 16 -> bounce(ms, -0.075 * back(t) * w);
            case 17 -> {
                bounce(ms, -0.03 * step(t) * w);
                ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-3 * side(t) * step(t) * w)));
            }
            case 18 -> {
                bounce(ms, 0.16 * Math.sin(t / HOP % 1 * Math.PI) * w);
                ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-7 * lean(t) * w)));
            }
            case 15 -> bounce(ms, (-0.32 + 0.1 * Math.sin(t * Math.PI)) * w);
            default -> { }
        }
    }

    private static double bowK(double t) {
        double b = t % 2.4;
        return b < 0.5 ? smooth(b / 0.5) : b < 1.4 ? 1 : 1 - smooth((b - 1.4) / 0.5);
    }

    private static void bounce(MatrixStack ms, double dy) { ms.translate(0, dy, 0); }

    public static void pose(ModelPart head, ModelPart body, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        double t = time();
        float w = weight();
        switch (cur()) {
            case 0 -> sixSeven(t, w, head, body, ra, la, rl, ll);
            case 1 -> headspin(head, ra, la, rl, ll);
            case 2 -> pushups(t, head, ra, la, rl, ll);
            case 3 -> heli(t, head, ra, la, rl, ll);
            case 4 -> floss(t, w, head, body, ra, la, rl, ll);
            case 5 -> dab(t, w, head, body, ra, la, rl, ll);
            case 6 -> shuffle(t, w, head, body, ra, la, rl, ll);
            case 7 -> loser(t, w, head, body, ra, la, rl, ll);
            case 8 -> robot(t, w, head, body, ra, la, rl, ll);
            case 9 -> wave(t, w, head, body, ra, la, rl, ll);
            case 10 -> jacks(t, w, head, body, ra, la, rl, ll);
            case 11 -> bow(t, w, head, body, ra, la, rl, ll);
            case 12 -> clap(t, w, head, ra, la);
            case 13 -> squat(t, w, head, ra, la, rl, ll);
            case 14 -> salute(t, w, head, ra, la);
            case 16 -> swing(t, w, head, body, ra, la, rl, ll);
            case 17 -> steps(t, w, head, body, ra, la, rl, ll);
            case 18 -> hops(t, w, head, body, ra, la, rl, ll);
            default -> lotus(t, w, head, ra, la, rl, ll);
        }
    }

    private static void sixSeven(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                                 ModelPart rl, ModelPart ll) {
        // ладони вперёд и по очереди вверх-вниз, как весы: «шесть - семь»
        double s = Math.sin(t * Math.PI * 2.5);
        set(ra, -1.25 + 0.45 * s, -0.15, 0.08, w);
        set(la, -1.25 - 0.45 * s, 0.15, -0.08, w);
        set(head, 0.1, 0.25 * s, 0.08 * s, w);
        set(rl, 0, 0, 0.06, w);
        set(ll, 0, 0, -0.06, w);
    }

    private static void headspin(ModelPart head, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        // руки упираются в пол, ноги раскрыты буквой V
        float w = weight();
        set(ra, -2.9, 0, 0.45, w);
        set(la, -2.9, 0, -0.45, w);
        set(rl, 0, 0, 0.55, w);
        set(ll, 0, 0, -0.55, w);
        set(head, 0, 0, 0, w);
    }

    private static void pushups(double t, ModelPart head, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        float w = weight();
        double bob = 0.5 + 0.5 * Math.cos(t * Math.PI * 2 / 0.9);
        set(ra, -1.57 + 0.3 * (1 - bob), 0, 0.15, w);
        set(la, -1.57 + 0.3 * (1 - bob), 0, -0.15, w);
        set(head, -0.7, 0, 0, w);
        set(rl, 0, 0, 0.04, w);
        set(ll, 0, 0, -0.04, w);
    }

    private static void heli(double t, ModelPart head, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        // руки вверх лопастями, ноги свисают
        float k = (float) smooth(t / 0.4);
        set(ra, -3.0, 0, 0.35, k);
        set(la, -3.0, 0, -0.35, k);
        set(head, -0.3, 0, 0, k);
        double dangle = Math.sin(t * 9) * 0.15;
        set(rl, dangle, 0, 0.1, k);
        set(ll, -dangle, 0, -0.1, k);
    }

    private static void floss(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        // руки прямые, маятником вбок: то перед телом, то за спиной; бёдра навстречу
        double s = Math.sin(t * Math.PI * 2.4);
        boolean front = Math.cos(t * Math.PI * 2.4 / 2) > 0;
        double pitch = front ? -0.35 : 0.35;
        set(ra, pitch, 0, 0.5 * s, w);
        set(la, -pitch, 0, 0.5 * s, w);
        set(body, 0, 0, -0.08 * s, w);
        set(rl, 0, 0, -0.12 * s, w);
        set(ll, 0, 0, -0.12 * s, w);
        set(head, 0, 0, 0.1 * s, w);
    }

    private static void clap(double t, float w, ModelPart head, ModelPart ra, ModelPart la) {
        double k = 0.5 + 0.5 * Math.sin(t * Math.PI * 4);
        set(ra, -2.8, 0, -0.35 + 0.5 * k, w);
        set(la, -2.8, 0, 0.35 - 0.5 * k, w);
        set(head, -0.25, 0, 0, w);
    }

    private static void squat(double t, float w, ModelPart head, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        double k = 0.5 - 0.5 * Math.cos(t * Math.PI * 2 / 1.4);
        set(ra, -1.57, 0, 0.05, w);
        set(la, -1.57, 0, -0.05, w);
        set(rl, -1.2 * k, 0, 0.12 * k, w);
        set(ll, -1.2 * k, 0, -0.12 * k, w);
        set(head, 0, 0, 0, w);
    }

    private static void salute(double t, float w, ModelPart head, ModelPart ra, ModelPart la) {
        set(ra, -2.3, -0.9, 0.2, w);
        set(la, 0, 0, -0.05, w);
        set(head, -0.05, 0, 0, w);
    }

    private static void lotus(double t, float w, ModelPart head, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        set(rl, -1.45, 0.6, 0.15, w);
        set(ll, -1.45, -0.6, -0.15, w);
        set(ra, -0.5, 0, 0.55, w);
        set(la, -0.5, 0, -0.55, w);
        set(head, 0.05 * Math.sin(t), 0, 0, w);
    }

    /** Раскачка: 0 - руки за головой, 1 - руки отведены назад, тело в наклоне. */
    private static double back(double t) { return 0.5 - 0.5 * Math.cos(t * Math.PI * 2 / 0.9); }

    private static void swing(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        double k = back(t), pitch = mix(-2.35, 2.1, k), elbow = mix(-2.2, -0.1, smooth(k * 1.15));
        double lean = 0.5 * k;
        // верх тела наклоняется от пояса: голова, плечи и корпус уходят вперёд вместе
        float dz = (float) (-12 * Math.sin(lean) * w), dy = (float) (12 * (1 - Math.cos(lean)) * w);
        for (ModelPart p : new ModelPart[]{head, body, ra, la}) dev.overvisuals.Compat.move(p, 0, dy, dz);
        set(body, lean, 0, 0, w);
        set(head, 0.12 * (1 - k) + 0.05 * k, 0, 0, w);
        limb(ra, pitch, 0.12 * (1 - k), 0.22 - 0.1 * k, elbow, w);
        limb(la, pitch, -0.12 * (1 - k), -0.22 + 0.1 * k, elbow, w);
        limb(rl, -0.42 * k, 0, 0.03, 0.84 * k, w);
        limb(ll, -0.42 * k, 0, -0.03, 0.84 * k, w);
    }

    /** Перешаги: насколько выполнен текущий шаг и в какую сторону он (1 - левая, -1 - правая). */
    private static double step(double t) { return smooth(1.25 * Math.sin(t % 1 * Math.PI)); }

    private static double side(double t) { return (int) Math.floor(t) % 2 == 0 ? 1 : -1; }

    private static void steps(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                              ModelPart rl, ModelPart ll) {
        double k = step(t), s = side(t), up = smooth(k * 1.4), in = smooth(k * 1.6 - 0.6); // сначала рука в сторону, потом предплечье к груди
        ModelPart arm = s > 0 ? la : ra, rest = s > 0 ? ra : la, leg = s > 0 ? ll : rl, stand = s > 0 ? rl : ll;
        aim(arm, s, 0.05 + 0.85 * up - 0.5 * in, 1 - 0.7 * up, 0.5 * up + 0.3 * in, 0.05 + 0.75 * up - 1.75 * in, 1 - 0.6 * up - 0.4 * in, 0.06 + 0.5 * up, w);
        limb(rest, 0.05 * k, 0, s * (0.05 + 0.17 * k), -0.1 * k, w);
        limb(leg, -0.5 * k, -s * 0.25 * k, -s * 0.16 * k, 0.6 * k, w);
        limb(stand, -0.12 * k, 0, 0, 0.24 * k, w);
        set(head, 0.04 * k, -s * 0.12 * k, s * 0.05 * k, w);
        set(body, 0, 0, 0, w);
    }

    private static final double HOP = 0.46;

    /** Подскоки: сторона плавно меняется каждые два прыжка, от -1 до 1. */
    private static double lean(double t) { return Math.max(-1, Math.min(1, 3.2 * Math.sin((t / HOP / 2 + 0.12) * Math.PI))); }

    private static void hops(double t, float w, ModelPart head, ModelPart body, ModelPart ra, ModelPart la,
                             ModelPart rl, ModelPart ll) {
        double b = t / HOP % 1, kick = Math.sin(b * Math.PI), s = lean(t), r = Math.max(0, s), l = Math.max(0, -s);
        // r: правая ладонь у лица и мах правой ногой, левая рука в стороне; l - зеркально
        hand(ra, -1, r, l, kick, w);
        hand(la, 1, l, r, kick, w);
        limb(rl, -(0.5 + 0.8 * kick) * r - 0.12 * l, 0, -0.22 * r, (0.9 - 0.6 * kick) * r + 0.25 * (1 - kick) * l, w);
        limb(ll, -(0.5 + 0.8 * kick) * l - 0.12 * r, 0, 0.22 * l, (0.9 - 0.6 * kick) * l + 0.25 * (1 - kick) * r, w);
        set(head, 0.18, 0.2 * s, 0.14 * s, w);
        set(body, 0, 0, 0, w);
    }

    /** face - ладонь у лица, out - рука в стороне. */
    private static void hand(ModelPart p, double s, double face, double out, double kick, float w) {
        double rest = Math.max(0, 1 - face - out);
        aim(p, s, 0.75 * face + (0.6 + 0.2 * kick) * out + 0.2 * rest, 0.1 * face + 0.7 * out + rest, 0.65 * face + 0.1 * out,
                -0.75 * face + 0.6 * out + 0.1 * rest, -0.5 * face + (0.6 - 0.3 * kick) * out + rest, 0.4 * face + 0.45 * out + 0.3 * rest, w);
    }

    /** Рука по двум направлениям: плечо (u) и предплечье (f), оси - наружу, вниз, вперёд. s: 1 левая, -1 правая. */
    private static void aim(ModelPart p, double s, double ux, double uy, double uz, double fx, double fy, double fz, float w) {
        org.joml.Vector3d d = new org.joml.Vector3d(ux * s, uy, -uz).normalize(), e = new org.joml.Vector3d(fx * s, fy, -fz).normalize();
        double c = Math.max(-1, Math.min(1, d.dot(e)));
        org.joml.Vector3d z = new org.joml.Vector3d(d).mul(c).sub(e); // куда смотрит тыл руки
        if (z.lengthSquared() < 1e-6) { set(p, 0, 0, -s * Math.atan2(ux, uy), w); return; }
        z.normalize();
        org.joml.Vector3d x = new org.joml.Vector3d(d).cross(z);
        limb(p, Math.atan2(d.z, z.z), Math.asin(Math.max(-1, Math.min(1, -x.z))), Math.atan2(x.y, x.x), -Math.acos(c), w);
    }

    /** Рука или нога со сгибом в локте (минус) или колене (плюс). */
    private static void limb(ModelPart p, double pitch, double yaw, double roll, double bend, float w) {
        set(p, pitch, yaw, roll, w);
        Bend.set(p, (float) bend * w);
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
        double k = bowK(t);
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
