package dev.overvisuals.model;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Ваш персонаж выглядит как выбранная модель Blockbench (видите только вы).
 * Анимации из модели: idle - стоите, walk - идёте, attack - бьёте.
 */
public final class ModelSkin {
    /** Анимационное состояние одного носителя модели (игрок или питомец). */
    public static final class Animator {
        double walkTime, idleTime, walkWeight, attackTime = -1;
        long last = System.nanoTime();

        /** speed - горизонтальная скорость в блоках за тик, swing - начался удар. */
        public List<BBModel.Play> update(BBModel m, double speed, boolean swing, boolean paused) {
            long now = System.nanoTime();
            double dt = paused ? 0 : Math.min(0.1, (now - last) / 1e9);
            last = now;
            idleTime += dt;
            double moving = Math.min(1, speed / 0.12);
            walkWeight += (moving - walkWeight) * Math.min(1, dt * 8);
            walkTime += dt * Math.max(0.6, Math.min(2.0, speed / 0.13));
            BBModel.Anim attack = m.anims.get("attack");
            if (swing && attack != null && (attackTime < 0 || attackTime > 0.35)) attackTime = 0;
            if (attackTime >= 0) {
                attackTime += dt;
                if (attack == null || attackTime > attack.length) attackTime = -1;
            }
            double atk = attackTime >= 0 ? 1 : 0;
            List<BBModel.Play> plays = new ArrayList<>();
            double base = 1 - atk * 0.85;
            if (m.anims.containsKey("idle")) plays.add(new BBModel.Play("idle", idleTime, (1 - walkWeight) * base));
            if (m.anims.containsKey("walk")) plays.add(new BBModel.Play("walk", walkTime, walkWeight * base));
            if (atk > 0) plays.add(new BBModel.Play("attack", attackTime, 1));
            return plays;
        }
    }

    private static final Animator SELF = new Animator();
    private static float lastSwing;

    public static BBRender.Loaded selected() {
        if (!Modules.MODEL.enabled) return null;
        return BBRender.get(BBRender.file(Modules.MODEL.i("file")));
    }

    /** Прятать обычную модель игрока, когда вместо неё рисуется своя. */
    public static boolean penguin() {
        return Modules.MODEL.enabled && BBRender.isPenguin(Modules.MODEL.i("file"));
    }

    public static boolean hides(Entity e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return e == mc.player && (selected() != null || penguin());
    }

    private static double walkPhase, walkAmount, flapTime = -1;
    private static long lastNanos = System.nanoTime();

    /** Встроенный пингвин вместо персонажа: переваливается при ходьбе, бьёт ластом, моргает. */
    private static void renderPenguin(MinecraftClient mc, ClientPlayerEntity pl, float delta) {
        long now = System.nanoTime();
        double dt = mc.isPaused() ? 0 : Math.min(0.1, (now - lastNanos) / 1e9);
        lastNanos = now;
        Vec3d pos = pl.getLerpedPos(delta);
        float yaw = MathHelper.lerpAngleDegrees(delta, pl.lastBodyYaw, pl.bodyYaw) + dev.overvisuals.visual.Spin.angle();
        double speed = pl.getVelocity().horizontalLength();
        walkAmount += (Math.min(1, speed / 0.12) - walkAmount) * Math.min(1, dt * 8);
        walkPhase += dt * (4 + speed * 40);
        float swing = pl.getHandSwingProgress(delta);
        if (swing > 0 && (swing < lastSwing || lastSwing == 0)) flapTime = 0;
        lastSwing = swing;
        double flap = 0;
        if (flapTime >= 0) {
            flapTime += dt;
            flap = Math.sin(Math.min(1, flapTime / 0.35) * Math.PI);
            if (flapTime > 0.35) flapTime = -1;
        }
        double time = (now % 1_000_000_000_000L) / 1e9, cycle = time % 3.9;
        double blink = cycle < 0.14 ? Math.sin(cycle / 0.14 * Math.PI) : 0;
        double r = Math.toRadians(yaw);
        int lm = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(pos.x, pos.y + 1, pos.z));
        dev.overvisuals.visual.Mesh.brightness = 0.3f + 0.7f * Math.max(lm >> 20 & 15, lm >> 4 & 15) / 15f;
        try {
            dev.overvisuals.visual.Penguin.draw(pos.add(0, pl.isInSneakingPose() ? -0.1 : 0, 0),
                    new Vec3d(-Math.sin(r), 0, Math.cos(r)), 1.8 * Modules.MODEL.f("scale") / 100.0,
                    walkPhase, walkAmount, flap, time, blink);
        } finally {
            dev.overvisuals.visual.Mesh.brightness = 1f;
            dev.overvisuals.visual.Mesh.gloss = 0f;
        }
    }

    public static void render(MinecraftClient mc, float delta) {
        ClientPlayerEntity pl = mc.player;
        if (pl == null || mc.world == null) return;
        if (mc.options.getPerspective().isFirstPerson() || pl.isSpectator()) return;
        if (penguin()) {
            renderPenguin(mc, pl, delta);
            return;
        }
        BBRender.Loaded l = selected();
        if (l == null) return;
        Vec3d pos = pl.getLerpedPos(delta);
        float yaw = MathHelper.lerpAngleDegrees(delta, pl.lastBodyYaw, pl.bodyYaw) + dev.overvisuals.visual.Spin.angle();
        double speed = pl.getVelocity().horizontalLength();
        float swing = pl.getHandSwingProgress(delta);
        boolean started = swing > 0 && swing < lastSwing || swing > 0 && lastSwing == 0;
        lastSwing = swing;
        List<BBModel.Play> plays = SELF.update(l.model(), speed, started, mc.isPaused());
        int light = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(pos.x, pos.y + 1, pos.z));
        double scale = Modules.MODEL.f("scale") / 100.0;
        BBRender.draw(l, pos.add(0, pl.isInSneakingPose() ? -0.1 : 0, 0), yaw, scale, plays, light);
    }
}
