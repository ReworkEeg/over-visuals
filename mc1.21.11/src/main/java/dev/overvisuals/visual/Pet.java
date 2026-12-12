package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;


/** Питомцы (лисичка-дух, феникс, медуза, кит, фея, зайчик или своя модель). Видны только вам, на сервер ничего не отправляется. */
public final class Pet {
    private static Vec3d pos, prev;
    private static float yaw, prevYaw, phase, prevPhase, speed;
    /** Сколько тиков питомец стоит на месте. */
    private static int idle;
    private static Object world;

    public static void tick(MinecraftClient mc) {
        if (!Modules.PET.enabled) {
            pos = null;
            return;
        }
        Vec3d player = new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ());
        if (pos == null || world != mc.world || pos.distanceTo(player) > 14 + Modules.PET.f("size") / 50.0) {
            pos = prev = player.add(1, 0, 1);
            world = mc.world;
        }
        prev = pos;
        prevYaw = yaw;
        prevPhase = phase;
        double dx = player.x - pos.x, dz = player.z - pos.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double big = Math.max(1, Modules.PET.f("size") / 100.0);
        // большой питомец держится дальше и шагает шире, чтобы не стоять внутри игрока
        double keep = Modules.PET.f("distance") + (big - 1) * 0.95;
        double move = flat > keep ? Math.min(0.32 * Math.sqrt(big), (flat - keep) * 0.18) : 0;
        speed += ((float) move - speed) * 0.4f;
        double x = pos.x, z = pos.z;
        if (flat > 0.01) {
            x += dx / flat * move;
            z += dz / flat * move;
            float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float turn = ((target - yaw) % 360 + 540) % 360 - 180;
            // на ходу поворачивается быстро, стоя - плавно разворачивается к вам
            if (move > 0.01 || Math.abs(turn) > 70) yaw += turn * 0.25f;
            else if (Math.abs(turn) > 25) yaw += turn * 0.06f;
        }
        double ground = ground(mc, x, player.y + 1.2, z, player.y);
        // мягкий подъём на ступеньки и спуск
        double y = pos.y + Math.max(-0.35, Math.min(0.35, (ground - pos.y) * 0.6));
        if (Math.abs(ground - y) < 0.02) y = ground;
        idle = move > 0.01 ? 0 : idle + 1;
        pos = new Vec3d(x, y, z);
        phase += (float) (speed * 9);
    }

    /** Высота пола под точкой: первый блок с коллизией сверху вниз. */
    private static double ground(MinecraftClient mc, double x, double from, double z, double fallback) {
        for (int i = 0; i < 8; i++) {
            BlockPos block = BlockPos.ofFloored(x, from - i, z);
            var shape = mc.world.getBlockState(block).getCollisionShape(mc.world, block);
            if (shape.isEmpty()) continue;
            double top = block.getY() + shape.getBoundingBox().maxY;
            if (top <= from) return top;
        }
        return fallback;
    }

    private static long last = System.nanoTime();
    private static final java.util.Random RND = new java.util.Random();
    private static double idleSince = -1, nextIdle;
    private static String idleClip = "idle";

    /** Выбранный питомец (по умолчанию - первый из каталога). */
    /** Питомец, выбранный в гардеробе (нет выбора - нет питомца). */
    public static dev.overvisuals.cos.Cos.Entry entry() {
        return dev.overvisuals.cos.Cos.selected(dev.overvisuals.cos.Cos.Slot.PET);
    }

    /** Чем занят питомец, пока вы стоите: сидит, играет, потом ложится и засыпает. */
    private static String clipFor(dev.overvisuals.cos.ZModel z, String kind, double now) {
        boolean flying = kind.equals("flyer") || kind.equals("floater");
        if (speed > 0.012) {
            idleSince = -1;
            if (flying) return z.has("fly") ? "fly" : "walk";
            if (kind.equals("hopper") && z.has("jump")) return "jump";
            return speed > 0.2 && z.has("run") ? "run" : "walk";
        }
        if (idleSince < 0) {
            idleSince = now;
            nextIdle = now + 4 + RND.nextDouble() * 4;
            idleClip = "idle";
        }
        double idleFor = now - idleSince;
        if (idleFor > 40 && z.has("sleep")) return "sleep";
        if (idleFor > 25 && z.has("lie")) return "lie";
        if (now > nextIdle) {
            String[] opts = {"idle2", "sit", "play", "happy", "quirk", "idle"};
            String o = opts[RND.nextInt(opts.length)];
            idleClip = z.has(o) ? o : "idle";
            var c = z.clip(idleClip);
            nextIdle = now + Math.max(3, c == null ? 4 : c.length * (c.loop ? 2 : 1));
        }
        var c = z.clip(idleClip);
        if (c != null && !c.loop && now - nextIdle > -0.01) idleClip = "idle";
        return idleClip;
    }

    /** Рисует питомца (из конца отрисовки мира: матрица - относительно камеры). */
    public static void draw(MinecraftClient mc, net.minecraft.client.util.math.MatrixStack ms,
                            net.minecraft.client.render.VertexConsumerProvider vcp, float delta) {
        if (!Modules.PET.enabled || pos == null || mc.world == null) return;
        long nowNs = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.1f, (nowNs - last) / 1e9f);
        last = nowNs;
        var e = entry();
        var it = dev.overvisuals.cos.Cos.item(e);
        if (it == null) return;
        Vec3d base = prev.add(pos.subtract(prev).multiply(delta));
        float heading = prevYaw + (yaw - prevYaw) * delta;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        double size = Modules.PET.f("size") / 100.0;
        double now = dev.overvisuals.cos.Cos.time();
        if (it.z != null) {
            var z = it.z;
            String kind = dev.overvisuals.model.MiniJson.str(z.pet.get("kind"), "walker");
            double hover = dev.overvisuals.model.MiniJson.num(z.pet.get("hover"), 0);
            double scale = dev.overvisuals.model.MiniJson.num(z.pet.get("scale"), 1) * size;
            double y = base.y + hover * 0.6 + (kind.equals("floater") || kind.equals("flyer") ? Math.sin(now * 2.2) * 0.08 : 0);
            int light = net.minecraft.client.render.WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(base.x, y + 0.4, base.z));
            ms.push();
            ms.translate(base.x - cam.x, y - cam.y, base.z - cam.z);
            ms.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(180 - heading));
            ms.scale((float) -scale, (float) -scale, (float) scale);
            ms.translate(0, -1.501f, 0);
            String clip = clipFor(z, kind, now);
            var plays = dev.overvisuals.cos.Cos.plays(it, clip, "idle");
            var drive = new dev.overvisuals.cos.ZModel.Drive();
            drive.time = now;
            drive.limbPos = phase;
            drive.limbAmount = Math.min(1, speed * 7);
            drive.speed = speed;
            java.util.Map<String, org.joml.Matrix4f> spots = new java.util.HashMap<>();
            z.render(ms, vcp, light, net.minecraft.client.render.OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, plays, drive, null,
                    z.effects.isEmpty() ? null : (b, m) -> spots.put(b, m));
            ms.pop();
            effects(mc, z, spots, cam, dt);
            return;
        }
        // плюшевые игрушки из Community: подпрыгивают на ходу и покачиваются
        int light = net.minecraft.client.render.WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(base.x, base.y + 0.4, base.z));
        double height = Math.max(6, it.maxY - it.minY);
        double scale = Math.min(1.0, 11.0 / height) * size;
        double hop = speed > 0.012 ? Math.abs(Math.sin(phase * 0.9)) * 0.18 : 0;
        double sway = speed > 0.012 ? Math.sin(phase * 0.9) * 8 : Math.sin(now * 1.6) * 2.5;
        org.joml.Matrix4f world = new org.joml.Matrix4f(ms.peek().getPositionMatrix())
                .translate((float) (base.x - cam.x), (float) (base.y - cam.y + hop), (float) (base.z - cam.z))
                .rotateY((float) Math.toRadians(-heading))
                .rotateY((float) Math.PI)
                .rotateZ((float) Math.toRadians(sway))
                .scale((float) (scale / 16.0))
                .translate(0, (float) -it.minY, 0);
        for (var l : it.bb) dev.overvisuals.model.BBRender.emit(l, new org.joml.Matrix4f(world), null, vcp, light, 0xFFFFFFFF, null);
    }

    /** Частицы питомца из описания модели (пламя у феникса, облачка у корги...). */
    private static void effects(MinecraftClient mc, dev.overvisuals.cos.ZModel z, java.util.Map<String, org.joml.Matrix4f> spots,
                                Vec3d cam, float dt) {
        if (dt <= 0) return;
        boolean moving = speed > 0.012;
        for (var ef : z.effects) {
            String when = dev.overvisuals.model.MiniJson.str(ef.get("when"), "always");
            if (when.equals("moving") && !moving || when.equals("idle") && moving) continue;
            double rate = dev.overvisuals.model.MiniJson.num(ef.get("rate"), 1);
            if (RND.nextDouble() > rate * dt * 4) continue;
            var m = spots.get(dev.overvisuals.model.MiniJson.str(ef.get("bone"), ""));
            if (m == null) continue;
            double[] off = dev.overvisuals.model.MiniJson.vec(ef.get("offset"), 0);
            org.joml.Vector4f p = m.transform(new org.joml.Vector4f((float) (off.length > 0 ? off[0] : 0) / 16f,
                    (float) (off.length > 1 ? off[1] : 0) / 16f, (float) (off.length > 2 ? off[2] : 0) / 16f, 1));
            var type = net.minecraft.registry.Registries.PARTICLE_TYPE.get(
                    net.minecraft.util.Identifier.of(dev.overvisuals.model.MiniJson.str(ef.get("particle"), "cloud")));
            if (!(type instanceof net.minecraft.particle.SimpleParticleType simple)) continue;
            double spread = dev.overvisuals.model.MiniJson.num(ef.get("spread"), 0.1);
            double[] v = dev.overvisuals.model.MiniJson.vec(ef.get("velocity"), 0);
            mc.world.addParticleClient(simple, cam.x + p.x + RND.nextGaussian() * spread, cam.y + p.y + RND.nextGaussian() * spread,
                    cam.z + p.z + RND.nextGaussian() * spread, v.length > 0 ? v[0] : 0, v.length > 1 ? v[1] : 0, v.length > 2 ? v[2] : 0);
        }
    }

    /** Старая точка входа: теперь питомец рисуется в draw(). */
    public static void render(MinecraftClient mc, float delta) { }
}
