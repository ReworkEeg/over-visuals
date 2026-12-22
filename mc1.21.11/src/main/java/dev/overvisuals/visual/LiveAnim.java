package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.ArmorStandEntityRenderState;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.EndermanEntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Живые движения: шаг от бедра с коленями, бег с согнутыми локтями, прыжок, приземление, лестница, удар с замахом.
 * Ступня опорной ноги всегда на земле: таз опускается ровно настолько, насколько ноги разошлись.
 */
public final class LiveAnim {
    private LiveAnim() { }

    /** Для автоматических скриншотов: застывшая фаза удара и шага, -1 - выключено. */
    public static float DEBUG_SWING = -1, DEBUG_WALK = -1, DEBUG_RUN = 0;

    private static final float HALF = 0.6662f, PI = (float) Math.PI;

    /** Плавные величины игрока, которых нет в состоянии отрисовки. */
    private static final class Track {
        long at;
        double x, y, z, vx, vy, vz, minVy;
        float dir = 1, run, air, airTime, land, climb, swim;
        boolean ground = true;
    }

    private static final Map<Entity, Track> TRACKS = new WeakHashMap<>();

    public static boolean on(String part) { return Modules.LIVE_ANIM.enabled && Modules.LIVE_ANIM.on(part); }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    private static float clamp(double v) { return (float) Math.max(0, Math.min(1, v)); }

    private static float ease(float t) { return t * t * (3 - 2 * t); }

    /** Плавная кривая по точкам: times и values одной длины. */
    static float curve(float t, float[] times, float... values) {
        for (int i = 1; i < times.length; i++)
            if (t <= times[i]) return mix(values[i - 1], values[i], ease((t - times[i - 1]) / (times[i] - times[i - 1])));
        return values[values.length - 1];
    }

    private static Track track(PlayerEntityRenderState st) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity e = mc.world == null ? null : mc.world.getEntityById(st.id);
        if (!(e instanceof PlayerEntity p)) return null;
        Track k = TRACKS.computeIfAbsent(e, q -> new Track());
        long now = System.nanoTime();
        float dt = (now - k.at) / 1e9f;
        if (dt < 0.004f || dt < 0.06f && st.x == k.x && st.y == k.y && st.z == k.z) return k;
        if (dt < 0.5f) {
            float s = 1 - (float) Math.exp(-dt * 14);
            k.vx += ((st.x - k.x) / dt - k.vx) * s;
            k.vy += ((st.y - k.y) / dt - k.vy) * s;
            k.vz += ((st.z - k.z) / dt - k.vz) * s;
        } else {
            k.vx = k.vy = k.vz = 0;
            dt = 0.5f;
        }
        k.at = now;
        k.x = st.x;
        k.y = st.y;
        k.z = st.z;
        double yaw = Math.toRadians(st.bodyYaw), speed = Math.hypot(k.vx, k.vz), fwd = -Math.sin(yaw) * k.vx + Math.cos(yaw) * k.vz;
        float s = 1 - (float) Math.exp(-dt * 10);
        k.dir += ((speed > 0.4 && fwd < -0.25 * speed ? -1 : 1) - k.dir) * s;
        k.run += (clamp((speed - 4.7) / 0.7) - k.run) * s;
        boolean ground = p.isOnGround(), climb = p.isClimbing() && !ground, water = p.isTouchingWater() && !ground;
        boolean fly = p.getAbilities().flying;
        k.airTime = ground || climb || water ? 0 : k.airTime + dt;
        k.air += ((k.airTime > 0.09f ? fly ? 0.35f : 1 : 0) - k.air) * s;
        k.climb += ((climb ? 1 : 0) - k.climb) * s;
        k.swim += ((water ? 1 : 0) - k.swim) * s;
        k.land *= (float) Math.exp(-dt * 6);
        if (!ground) k.minVy = Math.min(k.minVy, k.vy);
        else {
            if (!k.ground && !fly) k.land = Math.max(k.land, clamp((-k.minVy - 3) / 13));
            k.minVy = 0;
        }
        k.ground = ground;
        return k;
    }

    private static float bump(float s) { return s <= 0 ? 0 : (float) Math.pow(s, 1.2); }

    /** Сгиб колена: нога, которая идёт вперёд, подтягивается. p - фаза шага этой ноги. */
    private static float knee(float p, float dir) {
        float f = bump((float) Math.sin(p + 0.35f)), b = bump((float) Math.sin(-p + 0.35f));
        return mix(b, f, (dir + 1) / 2);
    }

    /** Насколько ступня ниже бедра (в пикселях) при таком бедре и колене. */
    private static float reach(float hip, float knee) { return 6 * (float) (Math.cos(hip) + Math.cos(hip + knee)); }

    private static boolean free(BipedEntityModel.ArmPose p) { return p == BipedEntityModel.ArmPose.EMPTY || p == BipedEntityModel.ArmPose.ITEM; }

    public static void biped(BipedEntityRenderState st, ModelPart head, ModelPart body, ModelPart ra, ModelPart la, ModelPart rl, ModelPart ll) {
        Bend.set(ra, 0);
        Bend.set(la, 0);
        Bend.set(rl, 0);
        Bend.set(ll, 0);
        boolean player = st instanceof PlayerEntityRenderState;
        if (!Modules.LIVE_ANIM.enabled || !player && !on("mobs") || st.baby || st instanceof ArmorStandEntityRenderState
                || st instanceof EndermanEntityRenderState || st.pose == EntityPose.SLEEPING || st.pose == EntityPose.DYING
                || st.leaningPitch > 0 || st.isSwimming || st.isGliding || st.usingRiptide) return;
        // персонаж из гардероба собран из цельных рук и ног: походка та же, но без сгибов
        boolean joints = !(player && st.invisible);
        if (st.hasVehicle) {
            if (joints) {
                Bend.set(rl, 1.2f);
                Bend.set(ll, 1.2f);
            }
            return;
        }
        Module m = Modules.LIVE_ANIM;
        float power = m.f("power") / 100f;
        Track k = player ? track((PlayerEntityRenderState) st) : null;
        float air = k == null ? 0 : k.air, land = k == null ? 0 : k.land, climb = k == null ? 0 : k.climb, swim = k == null ? 0 : k.swim;
        float run = k == null ? 0 : k.run, dir = k == null ? 1 : k.dir;
        float p = st.limbSwingAnimationProgress * HALF, a = Math.min(1, st.limbSwingAmplitude);
        if (DEBUG_WALK >= 0) {
            p = DEBUG_WALK;
            a = 1;
            run = DEBUG_RUN;
            air = land = 0;
        }
        float by = 0, lean = 0, twist = 0;
        if (m.on("walk")) {
            float c = (float) Math.cos(p), s = (float) Math.sin(p), w = a * (1 - air) * (1 - climb) * (1 - swim), idle = 1 - a;
            float hip = (0.6f + 0.22f * run) * power, kn = (0.85f + 0.65f * run) * power;
            float k1 = knee(p, dir) * kn * w + 0.05f, k2 = knee(p + PI, dir) * kn * w + 0.05f;
            float h1 = c * hip * w - k1 * 0.38f - run * w * 0.1f, h2 = -c * hip * w - k2 * 0.38f - run * w * 0.1f;
            if (air > 0.01f) { // прыжок: одно колено подтянуто, вторая нога тянется к земле
                float kick = (float) Math.sin(st.age * 0.45f) * 0.08f;
                h1 = mix(h1, -0.8f + kick, air);
                k1 = mix(k1, 1.2f, air);
                h2 = mix(h2, 0.12f - kick, air);
                k2 = mix(k2, 0.5f, air);
            }
            if (climb > 0.01f) {
                float q = (float) Math.sin(st.y * 3.4);
                h1 = mix(h1, -0.75f - 0.4f * q, climb);
                k1 = mix(k1, 1.0f + 0.5f * q, climb);
                h2 = mix(h2, -0.75f + 0.4f * q, climb);
                k2 = mix(k2, 1.0f - 0.5f * q, climb);
            }
            if (swim > 0.01f) { // держится на воде: ноги работают ножницами
                float q = (float) Math.sin(st.age * 0.22f);
                h1 = mix(h1, 0.35f * q - 0.15f, swim);
                h2 = mix(h2, -0.35f * q - 0.15f, swim);
                k1 = mix(k1, 0.45f - 0.3f * q, swim);
                k2 = mix(k2, 0.45f + 0.3f * q, swim);
            }
            float squat = 0.8f * land;
            h1 -= squat;
            h2 -= squat;
            k1 += 2 * squat;
            k2 += 2 * squat;
            float ground = (1 - air) * (1 - climb) * (1 - swim);
            by = (12 - Math.max(reach(h1, k1), reach(h2, k2))) * ground - run * w * 1.1f * s * s;
            if (!joints) { // прямая нога: подъём бедра без колена выглядел бы как маршировка
                h1 += k1 * 0.38f;
                h2 += k2 * 0.38f;
                by = 12 * (1 - (float) Math.cos(c * hip * w)) * ground;
            }
            rl.pitch = h1;
            ll.pitch = h2;
            rl.roll += 0.035f * idle;
            ll.roll -= 0.035f * idle;
            rl.yaw += 0.07f * idle;
            ll.yaw -= 0.07f * idle;
            if (joints) {
                Bend.set(rl, k1);
                Bend.set(ll, k2);
            }
            float sway = 0.45f * w * s;
            head.originX += sway;
            body.originX += sway;
            ra.originX += sway;
            la.originX += sway;
            lean = st.isInSneakingPose ? 0 : ((0.04f + 0.17f * run) * w * dir + 0.3f * land) * power;
            twist = -(0.09f + 0.09f * run) * w * c * power;

            if (player) {
                float br = (float) Math.sin(st.age * 0.067f) * 0.045f, sw = (0.5f + 0.38f * run) * w * power;
                boolean fr = free(st.rightArmPose) && !st.isUsingItem, fl = free(st.leftArmPose) && !st.isUsingItem;
                if (fr) arm(ra, -c * sw, Math.max(0, c), st.rightArmPose, 1, w, run, air, climb, swim, br, st, joints);
                if (fl) arm(la, c * sw, Math.max(0, -c), st.leftArmPose, -1, w, run, air, climb, swim, -br, st, joints);
            }
        }
        float swing = DEBUG_SWING >= 0 ? DEBUG_SWING : st.handSwingProgress;
        boolean rightHand = st.preferredArm != net.minecraft.util.Arm.LEFT;
        if (player && swing > 0 && m.on("attack") && !st.isUsingItem && st.swingAnimationType == net.minecraft.util.SwingAnimationType.WHACK && free(rightHand ? st.rightArmPose : st.leftArmPose)) {
            float g = rightHand ? 1 : -1;
            ModelPart hit = rightHand ? ra : la, other = rightHand ? la : ra;
            float[] t = {0, 0.2f, 0.48f, 0.7f, 1};
            float p0 = hit.pitch, e0 = ((Bend.Part) (Object) hit).overvisuals$bend();
            if (!m.on("walk")) p0 = 0;
            float turn = curve(swing, t, twist, 0.38f * g, -0.3f * g, -0.5f * g, twist);
            float mid = (float) Math.sin(swing * PI);
            // обычный взмах уже повернул корпус и плечи - ставим их заново от своего поворота
            body.yaw = 0;
            ra.originZ = 0;
            la.originZ = 0;
            twist = turn;
            lean += curve(swing, t, 0, -0.07f, 0.17f, 0.2f, 0) * power;
            hit.pitch = curve(swing, t, p0, -2.5f, -1.25f, -0.45f, p0);
            hit.yaw = curve(swing, t, 0, 0.3f, -0.35f, -0.7f, 0) * g;
            hit.roll = curve(swing, t, hit.roll * g, 0.25f, 0.05f, -0.1f, hit.roll * g) * g;
            other.pitch += turn * 0.8f * g * mid;
            other.yaw = 0;
            if (joints) {
                Bend.set(hit, curve(swing, t, e0, -1.35f, -0.2f, -0.3f, e0));
                Bend.set(other, Math.min(((Bend.Part) (Object) other).overvisuals$bend(), -0.7f * mid));
                if (st.limbSwingAmplitude < 0.3f && air < 0.1f) { // стоя - короткий шаг вперёд
                    ModelPart front = rightHand ? ll : rl, back = rightHand ? rl : ll;
                    front.pitch -= 0.32f * mid;
                    back.pitch += 0.16f * mid;
                    Bend.set(front, ((Bend.Part) (Object) front).overvisuals$bend() + 0.34f * mid);
                    by += 0.25f * mid;
                }
            }
        }
        if (twist != 0) {
            body.yaw += twist;
            ra.originZ += (float) Math.sin(twist) * 5;
            la.originZ -= (float) Math.sin(twist) * 5;
            ra.yaw += twist * 0.5f;
            la.yaw += twist * 0.5f;
        }
        if (lean != 0) { // наклон от таза: шея и плечи уходят вперёд, бёдра на месте
            float sn = (float) Math.sin(lean), cs = 1 - (float) Math.cos(lean);
            body.pitch += lean;
            body.originZ -= 12 * sn;
            body.originY += 12 * cs;
            head.originZ -= 12 * sn;
            head.originY += 12 * cs;
            ra.originZ -= 10 * sn;
            la.originZ -= 10 * sn;
            ra.originY += 10 * cs;
            la.originY += 10 * cs;
        }
        if (by != 0) {
            head.originY += by;
            body.originY += by;
            ra.originY += by;
            la.originY += by;
            rl.originY += by;
            ll.originY += by;
        }
    }

    private static void arm(ModelPart arm, float swing, float fwd, BipedEntityModel.ArmPose pose, int side, float w, float run, float air,
                            float climb, float swim, float br, BipedEntityRenderState st, boolean joints) {
        float pitch = swing + br + 0.12f * run * w, elbow = -0.13f - w * (0.12f + 0.3f * fwd) - run * w * 1.05f;
        float roll = 0.04f + 0.05f * run * w;
        if (pose == BipedEntityModel.ArmPose.ITEM) {
            pitch = pitch * 0.6f - 0.16f;
            elbow -= 0.28f * (1 - run * w);
        }
        if (air > 0) {
            pitch = mix(pitch, -0.45f + side * 0.2f, air);
            elbow = mix(elbow, -0.65f, air);
            roll += 0.45f * air;
        }
        if (climb > 0) {
            float q = (float) Math.sin(st.y * 3.4) * side;
            pitch = mix(pitch, -2.2f + 0.45f * q, climb);
            elbow = mix(elbow, -0.7f - 0.45f * q, climb);
        }
        if (swim > 0) {
            float q = (float) Math.sin(st.age * 0.16f);
            pitch = mix(pitch, -0.5f + 0.2f * q, swim);
            elbow = mix(elbow, -0.6f, swim);
            roll += (0.55f + 0.25f * q) * swim;
        }
        arm.pitch = pitch + (st.isInSneakingPose ? 0.35f : 0);
        arm.roll += roll * side;
        if (joints) Bend.set(arm, elbow);
    }

    // ================= животные =================
    public static void quadruped(LivingEntityRenderState st, ModelPart head, ModelPart body, ModelPart rh, ModelPart lh, ModelPart rf, ModelPart lf) {
        ModelPart[] legs = {rh, lh, rf, lf};
        for (ModelPart l : legs) Bend.set(l, 0);
        if (!on("mobs") || !on("walk")) return;
        float p = st.limbSwingAnimationProgress * HALF, a = Math.min(1, st.limbSwingAmplitude), power = Modules.LIVE_ANIM.f("power") / 100f;
        // у взрослых ног хватает длины на колено; у черепах и малышей - нет
        boolean knees = ((Bend.Part) (Object) rh).overvisuals$mid() >= 2.5f;
        // шаг по диагонали с небольшим запаздыванием передних ног
        float[] ph = {0, PI, PI + 0.35f, 0.35f};
        for (int i = 0; i < 4; i++) {
            float q = p + ph[i], b = knee(q, 1) * 0.95f * a * power;
            legs[i].pitch = (float) Math.cos(q) * 0.75f * a * power - (knees ? b * 0.35f : 0);
            if (knees) Bend.set(legs[i], b);
        }
        float bob = (float) Math.sin(p * 2) * 0.3f * a * power;
        body.originY += bob;
        head.originY += bob * 1.4f;
        body.roll += (float) Math.sin(p) * 0.035f * a;
        head.pitch += (float) Math.sin(p * 2 + 0.6f) * 0.05f * a + (float) Math.sin(st.age * 0.05f) * 0.025f * (1 - a);
        float breath = 1 + (float) Math.sin(st.age * 0.09f) * 0.012f;
        body.xScale *= breath;
    }
}
