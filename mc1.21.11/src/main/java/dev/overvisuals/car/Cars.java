package dev.overvisuals.car;

import dev.overvisuals.core.Modules;
import dev.overvisuals.compat.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Quaternionf;

/**
 * Машина под игроком (видна только вам): вы сидите на месте водителя, машина едет туда, куда вы идёте.
 * Колёса крутятся и поворачиваются, каждое колесо стоит на своём блоке, а кузов качается на подвеске:
 * приседает при разгоне, клюёт носом при торможении, кренится в поворотах и пружинит после прыжка.
 */
public final class Cars {
    /** Модель выбранной машины - заранее, на экране загрузки. */
    public static void preload() {
        model();
    }

    private static String loadedId;
    private static CarModel model;

    // состояние
    private static boolean active;
    private static Vec3d pos;            // точка на земле под машиной
    private static double yaw;           // направление кузова, градусы Minecraft
    private static double speed, lastSpeed, steer, wheelSpin, lastYaw;
    private static double vy, lastY;
    // прыжок: был ли на земле, самая большая скорость падения в полёте, время пружинистого отскока после приземления
    private static boolean wasGround = true;
    private static double fallVy, bounceT;
    // пружины кузова: тангаж, крен, вертикаль (и их скорости)
    private static double pitch, pitchV, roll, rollV, heave, heaveV;
    private static final double[] wheelLift = new double[4];
    private static long last = System.nanoTime();

    public static CarModel.Info info() {
        if (CarModel.ALL.isEmpty()) return null;
        int i = Math.floorMod(Modules.CAR.i("car"), CarModel.ALL.size());
        return CarModel.ALL.get(i);
    }

    private static CarModel model() {
        CarModel.Info in = info();
        if (in == null) return null;
        if (!in.id().equals(loadedId)) {
            loadedId = in.id();
            model = CarModel.get(in.id());
        }
        return model;
    }

    private static float scale() { return Modules.CAR.f("scale") / 100f; }

    // режимы: 0 за рулём, 1 сам машина, 2 садиться и выходить, 3 просто модель
    public static final int DRIVE = 0, SELF = 1, ENTER = 2, PROP = 3;

    public static int mode() { return Modules.CAR.i("mode"); }

    /** Сидите ли вы в припаркованной машине (режим "Садиться и выходить"). */
    private static boolean seated;
    /** Стоящая машина: точка сиденья на земле и направление. */
    private static Vec3d parkPos;
    private static double parkYaw;
    private static Object parkWorld;
    private static boolean keyWas, wasOn;
    private static int lastMode = -1;

    /** Едете ли вы сейчас на машине мода. */
    public static boolean riding() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (!Modules.CAR.enabled || p == null || model() == null) return false;
        int md = mode();
        if (md == PROP || (md == ENTER && !seated)) return false;
        return !p.isGliding() && !p.isSwimming() && !p.hasVehicle() && !p.isSleeping() && !p.isSpectator()
                && !p.getAbilities().flying;
    }

    /** Сидит ли игрок в кресле (поза сидя, камера ниже). */
    public static boolean seatedPose() { return riding() && mode() != SELF; }

    /** Режим "Сам машина": вас не видно, вместо вас - машина. */
    public static boolean hidePlayer() { return riding() && mode() == SELF; }

    /** Поставить машину перед игроком (для режимов со стоящей машиной). */
    public static void placeHere() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null) return;
        seated = false;
        if (model() == null) return;
        lastMode = mode();
        wasOn = Modules.CAR.enabled;
        // машина встаёт вплотную справа от вас, носом туда же, куда вы смотрите
        double y = p.getYaw();
        double yr = Math.toRadians(y);
        Vec3d right = new Vec3d(-Math.cos(yr), 0, -Math.sin(yr));
        double half = Math.max(0.6, model.width / 2 * scale());
        Vec3d center = p.getEntityPos().add(right.multiply(half + 0.9));
        Quaternionf body = new Quaternionf().rotationY((float) (Math.PI - yr));
        org.joml.Vector3f seat = new org.joml.Vector3f(model.seat[0] * scale(), 0, model.seat[2] * scale());
        body.transform(seat);
        parkPos = center.add(seat.x, 0, seat.z);
        parkYaw = y;
        parkWorld = MinecraftClient.getInstance().world;
        wheelSpin = 0;
    }

    /** Сесть в стоящую рядом машину или выйти из неё. */
    public static void toggleSeat() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || model() == null || mode() != ENTER) return;
        if (seated) { // выйти: машина остаётся, вы делаете шаг в сторону от двери
            seated = false;
            parkPos = pos != null ? pos : p.getEntityPos();
            parkYaw = yaw;
            parkWorld = mc.world;
            double yr = Math.toRadians(yaw);
            Quaternionf body = new Quaternionf().rotationY((float) (Math.PI - yr));
            org.joml.Vector3f side = new org.joml.Vector3f(Math.signum(model.seat[0]) == 0 ? -1 : Math.signum(model.seat[0]), 0, 0);
            body.transform(side);
            p.setVelocity(side.x * 0.55, 0.32, side.z * 0.55);
            return;
        }
        if (parkPos == null || parkWorld != mc.world) placeHere();
        Vec3d center = carCenter(parkPos, parkYaw);
        if (center.distanceTo(p.getEntityPos()) > 48) { // машина осталась далеко - подгоняем её к вам
            placeHere();
            p.sendMessage(net.minecraft.text.Text.literal("Машина подъехала к вам"), true);
            return;
        }
        if (center.distanceTo(p.getEntityPos()) > 3.5 + 2 * scale()) {
            p.sendMessage(net.minecraft.text.Text.literal("Подойдите к машине ближе"), true);
            return;
        }
        // садимся: переносим игрока на место водителя (если там свободно), машина не двигается
        Vec3d to = new Vec3d(parkPos.x, Math.max(parkPos.y, p.getY()), parkPos.z);
        if (mc.world.isSpaceEmpty(p, p.getBoundingBox().offset(to.subtract(p.getEntityPos())))) {
            p.setPosition(to);
        }
        p.setYaw((float) parkYaw);
        p.setHeadYaw((float) parkYaw);
        p.lastYaw = (float) parkYaw;
        active = true;
        pos = p.getEntityPos();
        yaw = parkYaw;
        lastYaw = yaw;
        lastY = pos.y;
        speed = lastSpeed = steer = 0;
        seated = true;
    }

    private static Vec3d carCenter(Vec3d seatPos, double y) {
        Quaternionf body = new Quaternionf().rotationY((float) (Math.PI - Math.toRadians(y)));
        org.joml.Vector3f seat = new org.joml.Vector3f(model.seat[0] * scale(), 0, model.seat[2] * scale());
        body.transform(seat);
        return seatPos.subtract(seat.x, 0, seat.z);
    }

    /** Каждый тик: клавиша "сесть / выйти", сброс стоящей машины при смене мира. */
    public static void tick(MinecraftClient mc) {
        if (!Modules.CAR.enabled || mc.player == null) {
            seated = false;
            keyWas = false;
            wasOn = false;
            return;
        }
        if (parkWorld != null && parkWorld != mc.world) {
            parkPos = null;
            seated = false;
        }
        int md = mode();
        if (md != ENTER) seated = false;
        // включили машину или сменили режим - ставим её рядом с вами
        if (md != lastMode || !wasOn) parkPos = null;
        lastMode = md;
        wasOn = true;
        boolean key = mc.currentScreen == null && Modules.CAR.get("enter").down();
        if (key && !keyWas && md == ENTER) toggleSeat();
        keyWas = key;
        if ((md == ENTER || md == PROP) && parkPos == null && model() != null) placeHere();
        if (seated && (mc.player.isGliding() || mc.player.isSwimming() || mc.player.hasVehicle() || mc.player.getAbilities().flying)) {
            seated = false;
            parkPos = pos;
            parkYaw = yaw;
        }
    }

    /** Насколько опустить модель игрока и камеру, чтобы вы сидели в кресле. */
    public static double seatDrop() {
        if (!seatedPose() || model == null) return 0;
        double hip = 0.7;
        double seat = (model.seat[1] - 0.05) * scale() + Modules.CAR.f("height") / 100.0 + heave;
        return Math.max(0, hip - seat);
    }

    // ---------------- физика ----------------
    private static void step(MinecraftClient mc, float delta, float dt) {
        ClientPlayerEntity p = mc.player;
        Vec3d at = p.getLerpedPos(delta);
        double playerYaw = MathHelper.lerp(delta, p.lastYaw, p.getYaw());
        if (!active || pos == null || pos.distanceTo(at) > 8) {
            active = true;
            pos = at;
            yaw = playerYaw;
            lastYaw = yaw;
            lastY = at.y;
            speed = lastSpeed = steer = 0;
            pitch = pitchV = roll = rollV = heave = heaveV = 0;
        }
        if (dt <= 0) return;
        Vec3d move = at.subtract(pos);
        pos = at;
        double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
        double along = (move.x * fx + move.z * fz) / dt; // м/с вперёд (минус - задом)
        double flat = Math.hypot(move.x, move.z) / dt;
        // кузов разворачивается к направлению взгляда (быстрее на ходу), как будто вы рулите
        double turn = MathHelper.wrapDegrees(playerYaw - yaw);
        double rate = flat > 0.3 ? 4.5 : 1.2;
        yaw += turn * Math.min(1, rate * dt);
        double yawRate = MathHelper.wrapDegrees(yaw - lastYaw) / dt; // град/с
        lastYaw = yaw;
        speed += (along - speed) * Math.min(1, dt * 8);
        double accel = (speed - lastSpeed) / dt;
        lastSpeed = speed;
        double r = Math.max(0.1, model.wheelRadius * scale() * Modules.CAR.f("wheel") / 100f);
        wheelSpin += speed * dt / r;
        double wantSteer = MathHelper.clamp(turn * 0.9, -32, 32);
        steer += (wantSteer - steer) * Math.min(1, dt * 6);

        // вертикаль: прыжки и падения пружинят кузов
        vy = (at.y - lastY) / dt;
        lastY = at.y;

        double stiff = Modules.CAR.f("stiff") / 100.0;
        double k = 40 + 260 * stiff * stiff, c = 2 * (0.25 + 0.35 * stiff) * Math.sqrt(k);
        double travel = Modules.CAR.f("travel") / 100.0;
        double soft = 1.15 - stiff;
        double pitchTarget = MathHelper.clamp(accel * 0.012 * soft, -0.09, 0.09);
        double latAcc = Math.toRadians(yawRate) * speed;
        double rollTarget = MathHelper.clamp(-latAcc * 0.018 * soft, -0.12, 0.12);
        pitchV += (k * (pitchTarget - pitch) - c * pitchV) * dt;
        pitch += pitchV * dt;
        rollV += (k * (rollTarget - roll) - c * rollV) * dt;
        roll += rollV * dt;
        boolean ground = p.isOnGround();
        double bouncy = Modules.CAR.on("jump") ? Modules.CAR.f("bounce") / 100.0 : 0;
        if (!ground) fallVy = Math.min(fallVy, vy);
        if (wasGround && !ground && vy > 1) {
            // отрыв: кузов подбрасывает, колёса свисают на весь ход подвески, нос чуть задирается
            heaveV += travel * (4 + 6 * bouncy);
            pitchV -= 0.35 * (0.5 + bouncy);
        }
        if (!wasGround && ground) {
            // приземление: кузов проседает тем сильнее, чем выше прыжок, и несколько раз пружинит
            double impact = Math.min(0, fallVy);
            heaveV += impact * (0.10 + 0.12 * bouncy) * soft;
            pitchV += impact * 0.04 * soft;
            bounceT = 0.35 + 0.9 * bouncy;
            fallVy = 0;
        }
        wasGround = ground;
        bounceT = Math.max(0, bounceT - dt);
        // в полёте кузов чуть "отстаёт" от колёс; после приземления затухание слабее - машина подскакивает
        double heaveTarget = ground ? 0 : MathHelper.clamp(vy * 0.012, -travel, travel);
        double cHeave = bounceT > 0 ? c * (1 - 0.75 * bouncy) : c;
        heaveV += (k * (heaveTarget - heave) - cHeave * heaveV) * dt;
        heave += heaveV * dt;
        heave = MathHelper.clamp(heave, -travel, travel);
        pitch = MathHelper.clamp(pitch, -0.2, 0.2);
        roll = MathHelper.clamp(roll, -0.25, 0.25);
    }

    /** Стоящая машина: колёса не крутятся, кузов успокаивается на пружинах. */
    private static void settle(Vec3d at, double y, float dt) {
        pos = at;
        yaw = y;
        speed = lastSpeed = 0;
        steer += (0 - steer) * Math.min(1, dt * 4);
        if (dt <= 0) return;
        double stiff = Modules.CAR.f("stiff") / 100.0;
        double k = 40 + 260 * stiff * stiff, c = 2 * (0.25 + 0.35 * stiff) * Math.sqrt(k);
        pitchV += (-k * pitch - c * pitchV) * dt;
        pitch += pitchV * dt;
        rollV += (-k * roll - c * rollV) * dt;
        roll += rollV * dt;
        heaveV += (-k * heave - c * heaveV) * dt;
        heave += heaveV * dt;
    }

    /** Высота земли под точкой (относительно y), в пределах хода подвески. */
    private static double ground(MinecraftClient mc, double x, double y, double z, double range) {
        BlockPos.Mutable bp = new BlockPos.Mutable();
        for (int dy = 1; dy >= -2; dy--) {
            bp.set(x, y + dy, z);
            BlockState s = mc.world.getBlockState(bp);
            VoxelShape shape = s.getCollisionShape(mc.world, bp);
            if (shape.isEmpty()) continue;
            double top = bp.getY() + shape.getMax(Direction.Axis.Y);
            if (top <= y + range + 0.01) return MathHelper.clamp(top - y, -range, range);
        }
        return -range;
    }

    // ---------------- отрисовка ----------------
    public static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        boolean drive = riding();
        boolean parked = !drive && Modules.CAR.enabled && mc.player != null && (mode() == ENTER || mode() == PROP)
                && parkPos != null && model() != null;
        if (!drive) active = false;
        if (!drive && !parked) return;
        MatrixStack ms = context.matrixStack();
        VertexConsumerProvider vcp = context.consumers();
        if (ms == null || vcp == null) return;
        float delta = context.tickCounter().getTickProgress(false);
        if (drive) step(mc, delta, dt);
        else settle(parkPos, parkYaw, dt);
        CarModel m = model;
        float sc = scale();
        double rideH = Modules.CAR.f("height") / 100.0;
        double travel = Modules.CAR.f("travel") / 100.0;
        float wheelK = Modules.CAR.f("wheel") / 100f;
        double track = Modules.CAR.f("track") / 100.0;
        double camber = Math.toRadians(Modules.CAR.f("camber"));

        // где окажется центр машины: сиденье водителя - там, где стоит игрок
        double yr = Math.toRadians(yaw);
        Quaternionf body = new Quaternionf().rotationY((float) (Math.PI - yr));
        // в режиме "Сам машина" вы - центр машины, иначе - место водителя
        org.joml.Vector3f seat = drive && mode() == SELF ? new org.joml.Vector3f() : new org.joml.Vector3f(m.seat[0] * sc, 0, m.seat[2] * sc);
        body.transform(seat);
        Vec3d origin = pos.subtract(seat.x, 0, seat.z);

        // каждое колесо на своём блоке
        double[] lift = new double[4];
        double sumF = 0, sumR = 0, sumL = 0, sumRt = 0;
        for (int i = 0; i < 4; i++) {
            float[] w = m.wheels[i];
            org.joml.Vector3f wp = new org.joml.Vector3f((float) ((w[0] + Math.signum(w[0]) * track) * sc), 0, w[2] * sc);
            body.transform(wp);
            double target = m.separateWheels ? ground(mc, origin.x + wp.x, origin.y, origin.z + wp.z, travel) : 0;
            wheelLift[i] += (target - wheelLift[i]) * Math.min(1, dt * 12);
            lift[i] = wheelLift[i];
            if (w[2] < 0) sumF += lift[i];
            else sumR += lift[i];
            if (w[0] < 0) sumL += lift[i];
            else sumRt += lift[i];
        }
        double base = (lift[0] + lift[1] + lift[2] + lift[3]) / 4;
        double wb = Math.max(0.5, Math.abs(m.wheels[0][2] - m.wheels[2][2]) * sc), tw = Math.max(0.5, Math.abs(m.wheels[0][0] - m.wheels[1][0]) * sc);
        double terrainPitch = m.separateWheels ? Math.atan2((sumF - sumR) / 2, wb) : 0;
        double terrainRoll = m.separateWheels ? -Math.atan2((sumL - sumRt) / 2, tw) : 0;

        Vec3d cam = context.camera().getCameraPos();
        int light = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(pos.x, pos.y + 1, pos.z));
        ms.push();
        ms.translate(origin.x - cam.x, origin.y - cam.y + base + heave + rideH, origin.z - cam.z);
        ms.multiply(body);
        // нос машины смотрит в -Z: наклон вперёд - поворот вокруг X
        ms.multiply(new Quaternionf().rotationX((float) (terrainPitch + pitch)).rotateZ((float) (terrainRoll + roll)));
        ms.scale(sc, sc, sc);
        int paint = Modules.CAR.on("factory") && info() != null ? info().color() : Modules.CAR.color();
        boolean braking = speed > 0.5 && lastSpeed < speed - 0.01;

        for (CarModel.Group g : m.groups) {
            if (g.part == CarModel.BODY) draw(ms, vcp, g, light, paint, braking);
        }
        // руль
        if (Modules.CAR.on("steering")) {
            ms.push();
            ms.translate(m.steering[0], m.steering[1], m.steering[2]);
            ms.multiply(new Quaternionf().rotationX(-m.steeringTilt).rotateZ((float) Math.toRadians(-steer * 2.5)));
            for (CarModel.Group g : m.groups) if (g.part == CarModel.STEERING) draw(ms, vcp, g, light, paint, braking);
            ms.pop();
        }
        // колёса: стоят на земле, вращаются, передние поворачиваются
        for (int i = 0; i < 4; i++) {
            float[] w = m.wheels[i];
            boolean left = w[0] < 0, front = w[2] < 0;
            ms.push();
            double bodyAt = base + heave + rideH - (terrainPitch + pitch) * w[2] * sc + (terrainRoll + roll) * w[0] * sc;
            double drop = (lift[i] - bodyAt) / sc; // колесо остаётся на своём блоке, кузов ходит на пружинах
            drop = MathHelper.clamp(drop, -travel / sc - rideH / sc, travel / sc + 0.3);
            ms.translate(w[0] + Math.signum(w[0]) * track / sc, w[1] * wheelK + drop, w[2]);
            if (front && m.separateWheels) ms.multiply(new Quaternionf().rotationY((float) Math.toRadians(-steer)));
            ms.multiply(new Quaternionf().rotationZ((float) (left ? camber : -camber)));
            ms.multiply(new Quaternionf().rotationX((float) -wheelSpin));
            ms.scale(wheelK, wheelK, wheelK);
            for (CarModel.Group g : m.groups) if (g.part == i + 1) draw(ms, vcp, g, light, paint, braking);
            ms.pop();
        }
        ms.pop();
    }

    private static void draw(MatrixStack ms, VertexConsumerProvider vcp, CarModel.Group g, int light, int paint, boolean braking) {
        int color = switch (g.kind) {
            case CarModel.PAINT, CarModel.LIVERY -> mul(paint, g.color);
            case CarModel.CHROME -> brighten(g.color);
            default -> g.color;
        };
        RenderLayer layer;
        int lt = light;
        if (g.kind == CarModel.GLASS) layer = net.minecraft.client.render.RenderLayers.entityTranslucent(g.texture);
        else if (g.kind == CarModel.LIGHT) {
            layer = net.minecraft.client.render.RenderLayers.entityTranslucentEmissive(g.texture);
            lt = 0xF000F0;
        } else if (g.alpha) layer = net.minecraft.client.render.RenderLayers.entityTranslucent(g.texture);
        else layer = net.minecraft.client.render.RenderLayers.entityCutoutNoCull(g.texture);
        VertexConsumer vc = vcp.getBuffer(layer);
        MatrixStack.Entry e = ms.peek();
        float[] v = g.verts;
        int[] t = g.tris;
        for (int i = 0; i + 2 < t.length; i += 3) {
            put(vc, e, v, t[i], color, lt);
            put(vc, e, v, t[i + 1], color, lt);
            put(vc, e, v, t[i + 2], color, lt);
            put(vc, e, v, t[i + 2], color, lt);
        }
    }

    private static void put(VertexConsumer vc, MatrixStack.Entry e, float[] v, int idx, int color, int light) {
        int o = idx * 8;
        if (o + 7 >= v.length) return;
        vc.vertex(e, v[o], v[o + 1], v[o + 2]).color(color).texture(v[o + 6], v[o + 7]).overlay(OverlayTexture.DEFAULT_UV)
                .light(light).normal(e, v[o + 3], v[o + 4], v[o + 5]);
    }

    private static int mul(int a, int b) {
        int r = ((a >> 16) & 255) * ((b >> 16) & 255) / 255, g = ((a >> 8) & 255) * ((b >> 8) & 255) / 255,
                bl = (a & 255) * (b & 255) / 255;
        return (b & 0xFF000000) | r << 16 | g << 8 | bl;
    }

    private static int brighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 20), g = Math.min(255, ((c >> 8) & 255) + 20), b = Math.min(255, (c & 255) + 20);
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }
}
