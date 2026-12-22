package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.RotationAxis;

/** Живые руки от первого лица: инерция при повороте, шаг, дыхание, прыжок, приземление и удар с замахом. */
public final class LiveHands {
    private LiveHands() { }

    private static long at;
    private static float yaw, pitch, lagX, lagY, fall, dip, walk, run;
    private static double lastY;
    private static boolean ground = true;

    /** Свой удар вместо обычного взмаха (если не выбрана анимация в Swing Animation). */
    public static boolean strike(ItemStack item) {
        return LiveAnim.on("fpattack") && !Weapons.twin(item) && !(Modules.SWING.enabled && Modules.SWING.i("mode") > 0)
                && !net.minecraft.registry.Registries.ITEM.getId(item.getItem()).getPath().endsWith("spear");
    }

    private static void update(AbstractClientPlayerEntity p, float delta) {
        long now = System.nanoTime();
        float dt = (now - at) / 1e9f;
        if (dt < 0.002f) return;
        at = now;
        float y = p.getYaw(delta), t = p.getPitch(delta);
        double py = p.getLerpedPos(delta).y;
        if (dt > 0.3f) {
            yaw = y;
            pitch = t;
            lastY = py;
            lagX = lagY = fall = dip = 0;
            return;
        }
        float s = 1 - (float) Math.exp(-dt * 12);
        // рука догоняет взгляд: отклонение копится от поворота и затухает
        lagX += Math.max(-9, Math.min(9, (y - yaw) * 0.35f));
        lagY += Math.max(-9, Math.min(9, (t - pitch) * 0.35f));
        lagX = Math.max(-11, Math.min(11, lagX * (float) Math.exp(-dt * 11)));
        lagY = Math.max(-11, Math.min(11, lagY * (float) Math.exp(-dt * 11)));
        yaw = y;
        pitch = t;
        float vy = (float) ((py - lastY) / dt);
        lastY = py;
        boolean g = p.isOnGround();
        if (g && !ground && fall < -3) dip = Math.min(1, (-fall - 3) / 12);
        ground = g;
        fall += ((g ? 0 : Math.max(-16, Math.min(9, vy))) - fall) * s;
        dip *= (float) Math.exp(-dt * 7);
        double v = p.getVelocity().horizontalLength();
        walk += ((g ? (float) Math.min(1, v / 0.12) : 0) - walk) * s;
        run += ((p.isSprinting() && g ? 1 : 0) - run) * s;
    }

    public static void sway(MatrixStack ms, AbstractClientPlayerEntity p, float delta, float side) {
        if (!LiveAnim.on("fp")) return;
        update(p, delta);
        float k = p.isUsingItem() ? 0.25f : 1;
        double t = System.nanoTime() / 1e9 % 10000;
        float step = (float) (t * (7.5 + 3 * run)), breath = (float) Math.sin(t * 1.5) * 0.006f;
        ms.translate(k * (-lagX * 0.006f + Math.sin(step) * 0.012 * walk * (1 + run)),
                k * (lagY * 0.005f + breath - Math.abs(Math.cos(step)) * 0.016 * walk * (1 + run) - fall * 0.007f - dip * 0.16f), k * 0.05 * run);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(k * -lagX * 0.55f));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(k * (-lagY * 0.5f - fall * 0.8f - dip * 9 - run * 4)));
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(k * (lagX * 0.45f + (float) Math.sin(step) * 1.4f * walk + side * run * 3)));
    }

    /** Вид предмета: у каждого свой взмах. */
    private static final int FIST = 0, SWORD = 1, PICK = 2, AXE = 3, SHOVEL = 4, HOE = 5, OTHER = 6, HEAVY = 7, KNIFE = 8;

    private static int kind(ItemStack s) {
        if (s.isEmpty()) return FIST;
        if (Weapons.knife(s)) return KNIFE;
        if (s.isIn(ItemTags.SWORDS)) return SWORD;
        if (s.isIn(ItemTags.PICKAXES)) return PICK;
        if (s.isIn(ItemTags.AXES)) return AXE;
        if (s.isIn(ItemTags.SHOVELS)) return SHOVEL;
        if (s.isIn(ItemTags.HOES)) return HOE;
        if (s.isOf(Items.MACE) || s.isOf(Items.TRIDENT)) return HEAVY;
        return weapon(s) ? SWORD : OTHER; // мечи серверов на основе других предметов
    }

    /** Предмет с уроном (свой меч сервера, сделанный из палки, бумаги и т.п.). */
    private static boolean weapon(ItemStack s) {
        var a = s.get(net.minecraft.component.DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (a == null) return false;
        for (var e : a.modifiers()) if (e.attribute().equals(net.minecraft.entity.attribute.EntityAttributes.ATTACK_DAMAGE)) return true;
        return false;
    }

    /** Длительность удара в секундах. */
    private static final float[] TIME = {0.3f, 0.38f, 0.4f, 0.5f, 0.44f, 0.46f, 0.27f, 0.55f, 0.46f};
    /** Моменты: начало, замах, удар, пронос, возврат. */
    private static final float[][] WHEN = {{0, 0.18f, 0.42f, 0.6f, 1}, {0, 0.2f, 0.44f, 0.64f, 1}, {0, 0.34f, 0.56f, 0.68f, 1}, {0, 0.36f, 0.58f, 0.74f, 1},
            {0, 0.22f, 0.48f, 0.74f, 1}, {0, 0.26f, 0.48f, 0.76f, 1}, {0, 0.12f, 0.42f, 0.6f, 1}, {0, 0.4f, 0.6f, 0.74f, 1}, {0, 0.2f, 0.42f, 0.62f, 1}};
    /** Позы замах / удар / пронос: сдвиг x, y, z и поворот x, y, z. */
    private static final float[][][] POSE = {
            {{0.07f, -0.04f, 0.16f, 8, -8, 0}, {-0.22f, 0.15f, -0.44f, -14, 20, 0}, {-0.16f, 0.07f, -0.26f, -8, 12, 0}}, // кулак
            null, // меч: серия из трёх ударов ниже
            {{-0.05f, 0.24f, 0.1f, 38, -4, -6}, {-0.2f, 0.02f, -0.3f, -60, 6, 6}, {-0.18f, 0.07f, -0.24f, -44, 5, 5}}, // кирка: сверху вниз, отдача от камня
            {{0.12f, 0.22f, 0.1f, 34, -18, -20}, {-0.28f, 0, -0.3f, -62, 18, 28}, {-0.4f, -0.17f, -0.2f, -76, 26, 38}}, // топор: тяжёлая диагональ
            {{0.02f, 0.05f, 0.16f, 14, -4, 0}, {-0.16f, -0.08f, -0.42f, -46, 8, 0}, {-0.12f, 0.12f, -0.26f, -6, 10, 24}}, // лопата: вонзить и поднять
            {{-0.04f, 0.2f, -0.12f, 24, 0, 0}, {-0.14f, 0, -0.42f, -58, 6, 0}, {-0.1f, -0.1f, -0.02f, -42, 4, 0}}, // мотыга: зацепить и потянуть к себе
            {{0.02f, 0.03f, 0.06f, 6, -2, 0}, {-0.12f, 0.07f, -0.24f, -20, 10, 4}, {-0.08f, 0.02f, -0.12f, -10, 6, 2}}, // блок, еда: короткий тычок рукой
            {{-0.06f, 0.32f, 0.16f, 52, -6, -8}, {-0.24f, -0.02f, -0.34f, -72, 8, 10}, {-0.26f, -0.26f, -0.26f, -92, 10, 12}}, // булава, трезубец
            null}; // нож: своя серия, рука движется вместе с ним
    private static final float[][][] COMBO = {
            {{0.1f, 0.15f, 0.05f, 18, -20, -24}, {-0.28f, 0.06f, -0.28f, -52, 24, 34}, {-0.5f, -0.18f, -0.16f, -76, 44, 50}}, // справа налево
            {{-0.4f, 0.1f, -0.04f, -6, 38, 58}, {-0.12f, 0.08f, -0.3f, -56, 4, -14}, {0.14f, -0.12f, -0.18f, -72, -34, -46}}, // обратным хватом слева направо
            {{-0.1f, 0.28f, 0.1f, 36, 0, -4}, {-0.22f, 0.08f, -0.32f, -58, 6, 8}, {-0.24f, -0.24f, -0.22f, -92, 8, 12}}}; // сверху

    /** Нож: рука целиком проходит через экран, поворот вокруг локтя. Рез справа налево, обратный рез, выпад. */
    private static final float[][][] KNIFE_COMBO = {
            {{0.1f, 0.07f, 0.07f, 5, -20, -12}, {-0.2f, 0.09f, -0.16f, -3, 24, 26}, {-0.4f, -0.05f, -0.08f, -9, 44, 42}},
            {{-0.36f, 0.06f, 0.02f, 3, 40, 34}, {-0.1f, 0.12f, -0.18f, 2, 2, -10}, {0.12f, -0.02f, -0.06f, -6, -30, -34}},
            {{0.03f, 0.03f, 0.17f, 9, -8, -6}, {-0.15f, 0.1f, -0.4f, 1, 13, 8}, {-0.12f, 0.06f, -0.27f, -2, 9, 5}}};
    /** Локоть в пространстве вида. */
    private static final float EX = 0.34f, EY = -0.62f, EZ = -0.18f;

    private static final class Strike {
        long at, frame;
        float seen;
        int combo, kind = OTHER;
        boolean queued;
        final float[] now = new float[6];
        int item = -1;
        long drawn;
    }

    private static final Strike MAIN = new Strike(), OFF = new Strike();
    /** Для снимков: номер удара мечом в серии. */
    public static int DEBUG_COMBO = -1;

    /**
     * Удар от первого лица. Идёт по своим часам: при копании игра обрывает взмах на середине и начинает заново,
     * а здесь удар доигрывается и плавно переходит в следующий.
     */
    public static void hit(MatrixStack ms, AbstractClientPlayerEntity p, boolean main, boolean active, float delta, float side, ItemStack item) {
        Strike s = main ? MAIN : OFF;
        long time = System.nanoTime();
        float dt = Math.min(0.1f, (time - s.frame) / 1e9f);
        s.frame = time;
        int k = kind(item), id = net.minecraft.registry.Registries.ITEM.getRawId(item.getItem());
        if (id != s.item) { // достали другой предмет
            s.item = id;
            s.drawn = time;
            s.at = 0;
            s.queued = false;
        }
        float sw = active ? p.getHandSwingProgress(delta) : 0, age = (time - s.at) / 1e9f, t = s.at == 0 ? 1 : age / TIME[s.kind];
        if (sw > 0 && (s.seen <= 0 || sw < s.seen - 0.05f)) s.queued = true;
        s.seen = sw;
        if (s.queued && t > 0.72f) {
            s.combo = age < 1.1f && s.at != 0 ? (s.combo + 1) % 3 : 0;
            s.kind = k;
            s.at = time;
            s.queued = false;
            t = 0;
        }
        if (LiveAnim.DEBUG_SWING >= 0) {
            t = LiveAnim.DEBUG_SWING;
            s.kind = k;
        }
        float[] w = WHEN[s.kind];
        int c = DEBUG_COMBO >= 0 ? DEBUG_COMBO : s.combo;
        float[][] pose = s.kind == SWORD ? COMBO[c] : s.kind == KNIFE ? KNIFE_COMBO[c] : POSE[s.kind];
        float follow = LiveAnim.DEBUG_SWING >= 0 ? 1 : 1 - (float) Math.exp(-dt * 42), power = Modules.LIVE_ANIM.f("power") / 100f;
        for (int i = 0; i < 6; i++) {
            float goal = t >= 1 ? 0 : LiveAnim.curve(t, w, 0, pose[0][i], pose[1][i], pose[2][i], 0) * power;
            s.now[i] += (goal - s.now[i]) * follow;
        }
        if (k == KNIFE) return; // нож рисуется в пространстве вида - поза применяется в knife()
        // предмет достают с доворотом кисти
        float d = Math.min(1, (time - s.drawn) / 0.38e9f), draw = item.isEmpty() ? 0 : (1 - d) * (1 - d);
        float[] n = s.now;
        ms.translate(side * (n[0] + 0.06f * draw), n[1] - 0.05f * draw, n[2] + 0.05f * draw);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (n[4] - 14 * draw)));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(n[3] + 26 * draw));
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (n[5] - 22 * draw)));
    }

    /** Поза удара и живая инерция для ножа: ms - пространство вида (уже отражённое для левой руки). */
    public static void knife(MatrixStack ms, AbstractClientPlayerEntity p, float delta, boolean main) {
        ms.translate(0.56f, -0.52f, -0.72f);
        sway(ms, p, delta, 1);
        ms.translate(-0.56f, 0.52f, 0.72f);
        if (!LiveAnim.on("fpattack")) return;
        float[] n = (main ? MAIN : OFF).now;
        ms.translate(EX + n[0], EY + n[1], EZ + n[2]);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(n[4]));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(n[3]));
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(n[5]));
        ms.translate(-EX, -EY, -EZ);
    }
}
