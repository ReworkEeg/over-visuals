package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.compat.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Target ESP, частицы, трейлы и подсветка блока. */
public final class WorldVisuals {
    private static final class Particle {
        Vec3d pos, vel;
        float age, life, spin;
        String text;
        int kind; // 0 - искра, 1 - число урона, 2 - вспышка удара
        float amount;
        int color, shape;
    }

    private record Step(Vec3d pos, float height, float yaw, float swing, long time, boolean left) {}

    private record Snapshot(Vec3d pos, Echo.Shape shape, long time) {}

    private static WorldRenderContext current;

    private static final Deque<Snapshot> MODELS = new ArrayDeque<>();
    private static final List<Particle> AMBIENT = new ArrayList<>();
    private static final List<Particle> HITS = new ArrayList<>();
    private static final Deque<Step> RIBBON = new ArrayDeque<>();
    /** Символы у трейла: снежинка, звезда, молния, сердце. */
    private record Symbol(Vec3d pos, Vec3d vel, long born, int kind, double spin) {}
    private static final Deque<Symbol> SYMBOLS = new ArrayDeque<>();
    private static final Deque<Step> PRINTS = new ArrayDeque<>();
    private static final Random RND = new Random();
    private static long last = System.nanoTime();
    private static float clock;
    private static boolean leftFoot;

    public static void reset() {
        AMBIENT.clear();
        MODELS.clear();
        HITS.clear();
        RIBBON.clear();
        PRINTS.clear();
        DROPS.clear();
        Motes.reset();
        Blood.reset();
    }

    public static void burst(LivingEntity target) {
        Module m = Modules.HIT_PARTICLES;
        Vec3d at = new Vec3d(target.getX(), target.getY() + target.getHeight() * 0.65, target.getZ());
        Particle flash = new Particle();
        flash.pos = at;
        flash.vel = Vec3d.ZERO;
        flash.life = 0.22f;
        flash.kind = 2;
        flash.color = palette(m, 0);
        HITS.add(flash);
        for (int i = 0; i < m.i("count") && HITS.size() < 600; i++) {
            Particle p = new Particle();
            p.pos = at;
            double speed = 1.5 + RND.nextDouble() * 3.5;
            Vec3d dir = new Vec3d(RND.nextGaussian(), RND.nextDouble() * 1.4 + 0.2, RND.nextGaussian()).normalize();
            p.vel = dir.multiply(speed);
            p.life = 0.45f + RND.nextFloat() * 0.7f;
            p.spin = RND.nextFloat() * 6.28f;
            p.color = palette(m, (float) i / Math.max(1, m.i("count")));
            p.shape = m.i("shape");
            if (p.shape > 0) { // фигурки летят медленнее и живут дольше, чтобы их было видно
                p.vel = p.vel.multiply(0.8);
                p.life = 0.8f + RND.nextFloat() * 0.8f;
                p.amount = 0.7f + RND.nextFloat() * 0.6f;
            }
            HITS.add(p);
        }
    }

    /** Цвет частицы удара: один цвет, переход от выбранного оттенка (+70°) или радуга. */
    static int palette(Module m, float t) {
        int palette = m.i("palette");
        if (palette == 0) return m.color();
        float sat = palette == 2 ? 0.75f : m.f("sat") / 100f;
        float hue = palette == 2 ? (RND.nextFloat() + clock * 0.1f) % 1f : (m.f("hue") + 70f * t) / 360f;
        return java.awt.Color.HSBtoRGB(hue, sat, palette == 2 ? 1f : m.bright()) | 0xFF000000;
    }

    public static void damage(LivingEntity target, float amount) {
        if (HITS.size() >= 600) return;
        Particle p = new Particle();
        p.pos = new Vec3d(target.getX() + RND.nextGaussian() * 0.3, target.getY() + target.getHeight() * 0.85,
                target.getZ() + RND.nextGaussian() * 0.3);
        p.vel = new Vec3d(RND.nextGaussian() * 0.4, 2.2, RND.nextGaussian() * 0.4);
        p.life = 1.3f;
        p.kind = 1;
        p.amount = amount;
        p.text = "-" + String.format(java.util.Locale.ROOT, "%.1f", amount);
        HITS.add(p);
    }

    public static void tick(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        Motes.tick(mc);
        if (Modules.PARTICLES.enabled) spawnAmbient(mc);
        else AMBIENT.clear();

        if (!Modules.TRAILS.enabled) {
            RIBBON.clear();
            VAPOUR.clear();
            PRINTS.clear();
            MODELS.clear();
            return;
        }
        var player = mc.player;
        Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
        float yaw = player.bodyYaw;
        float swing = (float) Math.sin(player.limbAnimator.getAnimationProgress() * 0.6662)
                * Math.min(1f, player.limbAnimator.getSpeed());
        Step step = new Step(pos, player.getHeight(), yaw, swing, now, leftFoot);
        int mode = Modules.TRAILS.i("mode");
        if (mode == 0 || mode == 1 || mode == 3 || mode == 4 || mode == 5) {
            RIBBON.addLast(step);
            if (mode == 4) spawnDrop(now);
            if (mode == 5) spawnVapour(player, now);
        } else if (mode == 2 && player.isOnGround()) {
            Step prev = PRINTS.peekLast();
            if (prev == null || prev.pos.distanceTo(pos) > 0.65) {
                PRINTS.addLast(step);
                leftFoot = !leftFoot;
            }
        }
        long life = (long) (Modules.TRAILS.f("life") * 1000);
        prune(RIBBON, now - life);
        while (!MODELS.isEmpty() && MODELS.peekFirst().time < now - life) MODELS.removeFirst();
        prune(PRINTS, now - life * 3);
    }

    private static void prune(Deque<Step> q, long before) {
        while (!q.isEmpty() && q.peekFirst().time < before) q.removeFirst();
    }

    private static void spawnAmbient(MinecraftClient mc) {
        Module m = Modules.PARTICLES;
        int count = m.i("count");
        if (m.i("mode") == 2) count = Math.max(10, count / 4);
        double r = m.f("radius");
        int add = Math.min(count - AMBIENT.size(), Math.max(1, count / 40));
        for (int i = 0; i < add; i++) {
            Particle p = new Particle();
            p.pos = new Vec3d(mc.player.getX() + (RND.nextDouble() * 2 - 1) * r,
                    mc.player.getY() + 3 + RND.nextDouble() * 9,
                    mc.player.getZ() + (RND.nextDouble() * 2 - 1) * r);
            p.vel = m.i("mode") == 3 ? new Vec3d(0.35 + RND.nextGaussian() * 0.1, -(0.45 + RND.nextDouble() * 0.35), RND.nextGaussian() * 0.12)
                    : new Vec3d(RND.nextGaussian() * 0.15, -(0.7 + RND.nextDouble() * 0.6), RND.nextGaussian() * 0.15);
            p.life = 6 + RND.nextFloat() * 6;
            p.spin = RND.nextFloat() * 6.28f;
            if (m.i("mode") == 4) { // каркасные фигурки висят вокруг и медленно плывут
                double a = RND.nextDouble() * 6.28, d = 2.5 + Math.sqrt(RND.nextDouble()) * Math.max(1, r - 2.5);
                p.pos = new Vec3d(mc.player.getX() + Math.cos(a) * d, mc.player.getY() - 1 + RND.nextDouble() * 9, mc.player.getZ() + Math.sin(a) * d);
                p.vel = new Vec3d(RND.nextGaussian() * 0.22, RND.nextGaussian() * 0.12 + 0.04, RND.nextGaussian() * 0.22);
                p.amount = 0.5f + RND.nextFloat() * RND.nextFloat() * 1.5f;
            }
            AMBIENT.add(p);
        }
    }

    public static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        current = context;
        Camera camera = context.camera();
        Mesh.camera(camera.getCameraPos(), camera.getYaw(), camera.getPitch());
        long now = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        clock += dt;
        float delta = context.tickCounter().getTickProgress(false);

        if (Modules.TARGET_ESP.enabled) espSmooth(mc, delta, dt);
        else espTarget = null;
        TargetPlate.tick(mc, delta, dt);
        if (Modules.SKYBOX.enabled) SkyWorld.render(mc, dt);
        overlay(mc, dt);
        ambient(dt);
        hits(dt);
        Blood.render(mc, dt);
        // от первого лица свой след не виден, он только мешает смотреть
        if (Modules.TRAILS.enabled && !mc.options.getPerspective().isFirstPerson()) trails(mc, delta);
        Motes.render(mc, dt);
        Extras.render(mc, delta);
        Utilities.render(mc, delta);
        WorldPlus.render(mc, delta);
        dev.overvisuals.model.ModelSkin.render(mc, delta);
    }

    public static void flush(WorldRenderContext context) {
        if (context.matrixStack() == null || context.consumers() == null) return;
        dev.overvisuals.model.BBRender.flush(context.matrixStack(), context.consumers());
        try {
            Shockwaves.blocks(dev.overvisuals.cos.Cos.copy(context.matrixStack()), context.consumers());
            Shockwaves.overlay();
        } catch (Throwable t) {
            Shockwaves.reset();
            dev.overvisuals.cos.Cos.warn(t);
        }
        try {
            Pet.draw(MinecraftClient.getInstance(), dev.overvisuals.cos.Cos.copy(context.matrixStack()), context.consumers(),
                    context.tickCounter().getTickProgress(false));
        } catch (Throwable t) {
            dev.overvisuals.cos.Cos.warn(t);
        }
    }

    /**
     * Эффекты рисуются в самом конце кадра, после воды, льда, стекла и других прозрачных блоков:
     * иначе прозрачные блоки рисовались поверх и "просвечивали" сквозь круги, ESP и частицы.
     */
    public static void flushLate(WorldRenderContext context) {
        VertexConsumerProvider.Immediate imm = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        MatrixStack matrices = new MatrixStack();
        GlowAura.body(dev.overvisuals.Compat.tickDelta()); // тело под эффектами, а не поверх них
        Mesh.flush(matrices, imm);
        TargetPlate.pictures(matrices, imm);
        WorldText.flush(matrices, imm);
        imm.draw();
        Mesh.drawGlow();
    }

    // плавная смена цели Target ESP: эффект перелетает к новой цели, появляется и исчезает, а не прыгает
    private static LivingEntity espTarget;
    private static Vec3d espPos, espFrom;
    private static double espH = 1.8, espW = 0.6, espFromH, espFromW;
    private static float espMove = 1, espShow, espScale = 1;

    private static void espSmooth(MinecraftClient mc, float delta, float dt) {
        LivingEntity t = Combat.target(mc);
        if (t != null && (KillEffects.isHidden(t) || t.isRemoved())) t = null;
        if (t != null && t != espTarget) {
            if (espTarget != null && espShow > 0.05f && espPos != null) {
                espFrom = espPos;
                espFromH = espH;
                espFromW = espW;
                espMove = 0;
            } else {
                espMove = 1;
                espShow = 0;
            }
            espTarget = t;
        }
        espShow = Math.max(0, Math.min(1, espShow + (t != null ? dt * 5f : -dt * 4f)));
        if (espTarget == null || espShow <= 0.01f) {
            if (t == null) espTarget = null;
            return;
        }
        boolean gone = espTarget.isRemoved() || espPos != null && t == null && espTarget.isDead();
        Vec3d goal = gone && espPos != null ? espPos : espTarget.getLerpedPos(delta);
        espMove = Math.min(1, espMove + dt / 0.32f);
        float e = 1 - (1 - espMove) * (1 - espMove) * (1 - espMove);
        double gh = espTarget.getHeight(), gw = espTarget.getWidth();
        if (espMove < 1 && espFrom != null) {
            espPos = espFrom.lerp(goal, e);
            espH = espFromH + (gh - espFromH) * e;
            espW = espFromW + (gw - espFromW) * e;
        } else {
            espPos = goal;
            espH = gh;
            espW = gw;
        }
        espScale = 1 - (1 - espShow) * (1 - espShow);
        LivingEntity who = espTarget;
        if (Modules.TARGET_ESP.i("mode") == 9) GlowAura.target(who, delta, Modules.TARGET_ESP.color(), Modules.TARGET_ESP.f("size") * espScale);
        else targetEsp(() -> ModelCapture.capture(who, delta), espPos, espH, espW, espScale, clock, who.isOnGround());
    }

    /** Все режимы Target ESP, кроме «Ауры» (она рисуется шейдером): base - ступни цели, body - её модель, если режиму она нужна. */
    static void targetEsp(java.util.function.Supplier<List<ModelCapture.Part>> body, Vec3d base, double h, double w, float scale, float clock, boolean ground) {
        Module m = Modules.TARGET_ESP;
        int color = m.color();
        float time = clock * m.f("speed"), size = m.f("size") * scale;
        double r = Math.max(0.45, w) * 1.15 * m.f("dist") / 100f;
        switch (m.i("mode")) {
            case 0 -> { // вертикальные кристаллы
                for (int i = 0; i < 8; i++) {
                    double a = time * 0.9 + i * Math.PI * 2 / 8;
                    double y = h * (0.2 + 0.65 * ((i * 0.618) % 1.0)) + Math.sin(time * 2 + i) * 0.06;
                    Vec3d c = base.add(Math.cos(a) * r, y, Math.sin(a) * r);
                    crystal(c, time * 1.5 + i, 0.2 * size, 0.065 * size, color);
                }
            }
            case 1 -> EspModes.ghosts(base, h, w, r, time, size, color); // призраки: потоки светящихся частиц
            case 2 -> scan(base, body.get(), time, size, color); // по самой модели
            case 4 -> EspModes.glow(base, body.get(), time, size, color);
            case 5 -> EspModes.cards(base, h, r, time, size, color);
            case 6 -> EspModes.atom(base, h, r, time, size, color);
            case 7 -> EspModes.hearts(base, h, r, time, size, color);
            case 8 -> EspModes.square(base, h, w, time, size, color);
            case 10 -> EspModes.lightning(base, h, r, time, size, color);
            case 11 -> { // Кристаллы 2.0: светятся сами и освещают цель, ауры на теле нет
                Mesh.soft = true;
                EspModes.crystals2(base, h, r, time, size, color, body.get(), ground);
                Mesh.soft = false;
            }
            case 12 -> Dove.flock(base, h, r, time, size, color); // птицы
            case 13 -> EspModes.frame(base, h, w, clock * m.f("speed"), size, color); // рамка на груди
            case 14 -> EspModes.crosses(base, h, r, time, size, color, m.i("cross"));
            default -> { // круг вверх-вниз со следом (режим 3)
                double wave = (Math.sin(time * 2.4) + 1) / 2;
                double y = h * wave;
                double trail = -Math.cos(time * 2.4) * 0.45;
                Mesh.ring(base.add(0, y, 0), r * 0.75 * size, 0.018, trail, color, 0.95f);
            }
        }
    }

    /** Цельный кристалл одного ровного цвета, без граней и оттенков; за ним мягкий ореол и светлая полоса вдоль оси. */
    static void crystal(Vec3d c, double spin, double len, double wid, int color) {
        Vec3d[] mid = new Vec3d[4];
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            mid[i] = c.add(Math.cos(a) * wid, 0, Math.sin(a) * wid);
        }
        Vec3d top = c.add(0, len, 0), bottom = c.add(0, -len, 0);
        Vec3d g = c.subtract(Mesh.camera().subtract(c).normalize().multiply(wid * 1.6));
        float breath = 0.88f + 0.12f * (float) Math.sin(spin * 1.6);
        int pale = Fx.white(color, 0.45f), fill = Fx.white(color, 0.35f) | 0xFF000000;
        Mesh.soft = true;
        Mesh.halo(g, len * 2.7, color, 0.5f * breath);
        Mesh.softLine(g.add(0, -len * 1.45, 0), g, 0, wid * 4.6, Mesh.alpha(pale, 0), Mesh.alpha(pale, 0.5f * breath));
        Mesh.softLine(g, g.add(0, len * 1.45, 0), wid * 4.6, 0, Mesh.alpha(pale, 0.5f * breath), Mesh.alpha(pale, 0));
        Mesh.soft = false;
        for (int i = 0; i < 4; i++) {
            Vec3d a = mid[i], b = mid[(i + 1) % 4];
            // невидимый слой глубины прячет ореол за кристаллом
            Mesh.solid(top, a, b, top, fill);
            Mesh.solid(bottom, b, a, bottom, fill);
            Mesh.depth(top, a, b, top);
            Mesh.depth(bottom, b, a, bottom);
        }
    }

    /** Смешивает цвет с белым. */
    private static int mix(int c, float k) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        return 0xFF000000 | ((int) (r + (255 - r) * k) << 16) | ((int) (g + (255 - g) * k) << 8)
                | (int) (b + (255 - b) * k);
    }

    /** Сканер: светящаяся полоса по граням модели (предметы в руках не учитываются). */
    private static void scan(Vec3d base, List<ModelCapture.Part> parts, float time, float size, int color) {
        List<Vec3d[]> quads = new ArrayList<>();
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (ModelCapture.Part part : parts) {
            if (part.layer().toString().contains("item")) continue;
            for (ModelCapture.Vertex[] q : part.quads()) {
                Vec3d[] p = {q[0].pos(), q[1].pos(), q[2].pos(), q[3].pos()};
                for (Vec3d v : p) {
                    min = Math.min(min, v.y);
                    max = Math.max(max, v.y);
                }
                quads.add(p);
            }
        }
        if (quads.isEmpty()) return;
        float phase = (time * 0.7f) % 2f;
        boolean down = phase <= 1f; // туда и обратно
        double y = max - (max - min) * (down ? phase : 2f - phase);
        double trail = 0.45 * size;
        Vec3d camera = Mesh.camera();
        for (Vec3d[] q : quads) {
            List<Vec3d> poly = clip(clip(List.of(q), down ? y : y - trail, true), down ? y + trail : y, false);
            if (poly.size() >= 3) {
                Vec3d[] p = new Vec3d[poly.size()];
                int[] col = new int[p.length];
                for (int i = 0; i < p.length; i++) {
                    Vec3d v = poly.get(i);
                    col[i] = Mesh.alpha(color, (float) (0.65 * (1 - Math.abs(v.y - y) / trail)));
                    p[i] = lift(base.add(v), camera);
                }
                for (int i = 1; i + 1 < p.length; i++) {
                    Mesh.glow(p[0], p[i], p[i + 1], p[0], col[0], col[i], col[i + 1], col[0]);
                }
            }
            Vec3d first = null;
            for (int i = 0; i < 4; i++) {
                Vec3d a = q[i], b = q[(i + 1) % 4];
                if ((a.y - y) * (b.y - y) >= 0) continue;
                Vec3d hit = a.add(b.subtract(a).multiply((y - a.y) / (b.y - a.y)));
                if (first == null) first = hit;
                else {
                    Mesh.line(lift(base.add(first), camera), lift(base.add(hit), camera), 0.022 * size,
                            Mesh.alpha(color, 1), true);
                    break;
                }
            }
        }
    }

    private static Vec3d lift(Vec3d p, Vec3d camera) {
        Vec3d d = camera.subtract(p);
        return d.lengthSquared() < 1e-6 ? p : p.add(d.normalize().multiply(0.01));
    }

    private static List<Vec3d> clip(List<Vec3d> poly, double y, boolean keepAbove) {
        List<Vec3d> out = new ArrayList<>();
        for (int i = 0; i < poly.size(); i++) {
            Vec3d a = poly.get(i), b = poly.get((i + 1) % poly.size());
            boolean inA = keepAbove ? a.y >= y : a.y <= y;
            boolean inB = keepAbove ? b.y >= y : b.y <= y;
            if (inA) out.add(a);
            if (inA != inB) out.add(a.add(b.subtract(a).multiply((y - a.y) / (b.y - a.y))));
        }
        return out;
    }

    /** 3D-копии: одна поза раз в заданное число миллисекунд. */
    private static void modelTrail(MinecraftClient mc, float delta, Vec3d me, int color, float alpha,
                                   float life, boolean firstPerson) {
        if (current.matrixStack() == null || current.consumers() == null) return;
        long now = System.currentTimeMillis();
        Snapshot last = MODELS.peekLast();
        boolean due = last == null || now - last.time >= Modules.TRAILS.i("interval")
                && last.pos.distanceTo(me) > 0.45;
        if (due) {
            MODELS.addLast(new Snapshot(me, Echo.build(ModelCapture.capture(mc.player, delta)), now));
            if (MODELS.size() > 60) MODELS.removeFirst();
        }
        if (!Modules.TRAILS.on("gtint")) color = 0xFFFF3D85; // розовый, как стекло на свету
        double near = firstPerson ? 1.4 : 0.6;
        for (Snapshot s : MODELS) {
            if (s.pos.distanceTo(me) < near) continue;
            float f = 1 - (now - s.time) / life;
            if (f <= 0.02f) continue;
            f = alpha * 1.6f * Math.min(1, f * 1.7f);
            Echo.draw(s.shape, s.pos, color, Math.min(1, f));
            if (f > 0.1f && !s.shape.items().isEmpty())
                ModelCapture.draw(current.matrixStack(), current.consumers(), s.shape.items(), s.pos,
                        Mesh.alpha(0xFFFFFF, Math.min(1, f)), ModelCapture.whiteOverlay());
        }
        // ленты по следу ног
        Step prev = null;
        for (Step s : RIBBON) {
            if (prev != null && prev.pos.squaredDistanceTo(s.pos) > 1e-5 && prev.pos.squaredDistanceTo(s.pos) < 16 && s.pos.distanceTo(me) > near) {
                float ka = alpha * 1.6f * Math.max(0, 1 - (now - prev.time) / life), kb = alpha * 1.6f * Math.max(0, 1 - (now - s.time) / life);
                for (int side = -1; side <= 1; side += 2) Echo.band(leg(prev, side), leg(s, side), color, Math.min(1, ka), Math.min(1, kb));
            }
            prev = s;
        }
    }

    /** Точка ноги на следе: качается вместе с шагом. */
    private static Vec3d leg(Step s, int side) {
        double yaw = Math.toRadians(s.yaw), k = s.swing * side;
        return s.pos.add(Math.cos(yaw) * 0.13 * side - Math.sin(yaw) * 0.3 * k, s.height * 0.27 + 0.17 * k, Math.sin(yaw) * 0.13 * side + Math.cos(yaw) * 0.3 * k);
    }

    private static void ambient(float dt) {
        Module m = Modules.PARTICLES;
        int mode = m.i("mode"), color = m.color();
        float size = m.f("size"), speed = m.f("speed");
        Iterator<Particle> it = AMBIENT.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.age += dt;
            if (p.age > p.life) {
                it.remove();
                continue;
            }
            p.pos = p.pos.add(p.vel.multiply(dt * speed));
            float fade = Math.min(1, p.age) * Math.min(1, p.life - p.age);
            if (mode == 0) {
                Mesh.orb(p.pos, 0.11 * size, color, fade);
            } else if (mode == 1) {
                snowflake(p.pos, 0.1 * size, p.spin + p.age, Mesh.alpha(color, fade));
            } else if (mode == 3) {
                sakura(p, size, fade);
            } else if (mode == 4) {
                float k = p.amount == 0 ? 1 : p.amount, tw = (float) (0.75 + 0.25 * Math.sin(p.age * 1.6 + p.spin * 5));
                int tone = Fx.white(color, p.spin % 1f * 0.55f); // часть фигурок почти белая
                Motes.shape(Motes.WIRE, p.pos, 0.15 * size * k, p.spin, p.age, tone, fade * tw, p.spin % 0.7f > 0.3f ? 1f : 0.45f);
            } else {
                String text = m.get("text").text;
                WorldText.billboard(text, p.pos, 0.28 * size, Mesh.alpha(color, Math.max(0.1f, fade)));
            }
        }
    }

    /** Лепесток сакуры: розовый, кружится и покачивается на ветру, с чуть более светлой серединкой. */
    private static void sakura(Particle p, float size, float fade) {
        double t = p.age, spin = p.spin + t * (1.4 + (p.spin % 1.0));
        // покачивание из стороны в сторону поверх падения
        Vec3d pos = p.pos.add(Math.sin(t * 1.7 + p.spin) * 0.35, 0, Math.cos(t * 1.3 + p.spin * 2) * 0.25);
        double r = 0.12 * size, flip = 0.35 + 0.65 * Math.abs(Math.cos(t * 2.3 + p.spin));
        Vec3d rt = Mesh.right(), up = Mesh.up();
        double c = Math.cos(spin), s = Math.sin(spin);
        Vec3d ax = rt.multiply(c * r).add(up.multiply(s * r));
        Vec3d ay = up.multiply(c * r * 0.62 * flip).subtract(rt.multiply(s * r * 0.62 * flip));
        int edge = Mesh.alpha(p.spin > 3.14f ? 0xFFFFB3CF : 0xFFFFC7DA, fade * 0.95f), mid = Mesh.alpha(0xFFFFE8F0, fade);
        // форма лепестка: широкий у основания, с выемкой на кончике
        Vec3d tipL = pos.add(ax).add(ay.multiply(0.35)), tipR = pos.add(ax).subtract(ay.multiply(0.35)), notch = pos.add(ax.multiply(0.8));
        Vec3d base = pos.subtract(ax.multiply(0.9));
        Mesh.solid(base, pos.add(ay), tipL, notch, edge, edge, edge, mid);
        Mesh.solid(notch, tipR, pos.subtract(ay), base, mid, edge, edge, edge);
        Mesh.solid(notch, tipL, pos.add(ay), base, mid, edge, edge, edge);
        Mesh.solid(base, pos.subtract(ay), tipR, notch, edge, edge, edge, mid);
    }

    private static void snowflake(Vec3d c, double r, double spin, int color) {
        for (int i = 0; i < 6; i++) {
            double a = spin + i * Math.PI / 3;
            Vec3d dir = Mesh.right().multiply(Math.cos(a)).add(Mesh.up().multiply(Math.sin(a)));
            Vec3d tip = c.add(dir.multiply(r));
            Mesh.line(c, tip, r * 0.12, color, true);
            Vec3d joint = c.add(dir.multiply(r * 0.55));
            for (int s = -1; s <= 1; s += 2) {
                Vec3d branch = Mesh.right().multiply(Math.cos(a + s * 0.8)).add(Mesh.up().multiply(Math.sin(a + s * 0.8)));
                Mesh.line(joint, joint.add(branch.multiply(r * 0.32)), r * 0.09, color, true);
            }
        }
    }

    private static void hits(float dt) {
        Module m = Modules.HIT_PARTICLES;
        float size = m.f("size");
        Iterator<Particle> it = HITS.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.age += dt;
            if (p.age > p.life) {
                it.remove();
                continue;
            }
            int color = p.color != 0 ? p.color : m.color();
            float fade = Math.min(1, (p.life - p.age) * 2.5f);
            if (p.kind == 2) { // вспышка в точке удара - в цвете частиц
                float k = p.age / p.life, a = (1 - k) * (1 - k);
                Mesh.puff(p.pos, 0.35 * size * (0.6 + k), color, a * 0.6f);
                Mesh.orb(p.pos, 0.45 * size * (0.6 + k * 1.2), color, a);
                continue;
            }
            if (p.kind == 1) {
                damageText(p, color, size, fade, dt);
                continue;
            }
            if (p.shape > 0) { // звёзды, сердечки и другие фигурки: выпрыгивают, зависают и мягко опускаются
                p.vel = p.vel.multiply(Math.exp(-2.6 * dt)).add(0, -2.4 * dt, 0);
                p.pos = p.pos.add(p.vel.multiply(dt));
                float in = Math.min(1, p.age / 0.12f);
                double pop = in < 1 ? in * 1.15 : 1 + 0.15 * Math.exp(-(p.age - 0.12) * 8);
                Motes.shape(p.shape, p.pos, 0.115 * size * p.amount * pop * (0.5 + 0.5 * fade), p.spin, p.age, color, fade, 0.85f);
                continue;
            }
            // искра: тормозит в воздухе, падает, оставляет росчерк своего цвета
            p.vel = p.vel.multiply(Math.exp(-2.2 * dt)).add(0, -6.5 * dt, 0);
            p.pos = p.pos.add(p.vel.multiply(dt));
            Vec3d tail = p.pos.subtract(p.vel.multiply(0.045));
            Mesh.softLine(tail, p.pos, 0.01 * size, 0.05 * size, Mesh.alpha(color, 0), Mesh.alpha(color, fade));
            // плотное цветное ядро (видно и днём) + мягкое свечение того же цвета
            Mesh.puff(p.pos, 0.055 * size, color, fade * 0.95f);
            Mesh.orb(p.pos, 0.08 * size, color, fade * 0.7f);
            float tw = (float) Math.max(0, Math.sin(p.age * 18 + p.spin));
            if (tw > 0.85f) Mesh.spark(p.pos, 0.11 * size, color, (tw - 0.85f) * 6 * fade, p.spin);
        }
    }

    /** Число урона: выпрыгивает с отскоком, без обводки и подложки; сильный удар - жёлтый, очень сильный - красный. */
    private static void damageText(Particle p, int color, float size, float fade, float dt) {
        p.vel = p.vel.add(0, -3 * dt, 0);
        p.pos = p.pos.add(p.vel.multiply(dt));
        float k = Math.min(1, p.age / 0.12f);
        double pop = k < 1 ? k * 1.4 : 1 + 0.4 * Math.exp(-(p.age - 0.12) * 9) * Math.cos((p.age - 0.12) * 20);
        double h = 0.3 * size * pop;
        int c = p.amount >= 8 ? color : Fx.white(color, p.amount >= 4 ? 0.15f : 0.35f); // выбранный цвет, сильный удар насыщеннее
        Vec3d toCam = Mesh.camera().subtract(p.pos).normalize();
        WorldText.billboard(p.text, p.pos.add(toCam.multiply(0.004)), h, Mesh.alpha(c, Math.max(0.1f, fade)));
    }

    private static void trails(MinecraftClient mc, float delta) {
        Module m = Modules.TRAILS;
        int color = m.color();
        float alpha = m.f("alpha") / 100f;
        long now = System.currentTimeMillis();
        float life = m.f("life") * 1000;
        mcPlayerHeight = mc.player.getHeight();
        boolean firstPerson = mc.options.getPerspective().isFirstPerson();
        Vec3d me = mc.player.getLerpedPos(delta);

        if (m.i("mode") == 0) {
            Mesh.soft = true;
            silkTrail(mc, color, alpha, life, now, firstPerson, me);
            Mesh.soft = false;
        } else if (m.i("mode") == 3) {
            glowTrail(mc, color, alpha, life, now, firstPerson, me);
        } else if (m.i("mode") == 4) {
            liquidTrail(color, alpha, life, now, firstPerson, me);
        } else if (m.i("mode") == 5) {
            vapourTrail(color, alpha, life, now, firstPerson, me);
        } else if (m.i("mode") == 1) {
            modelTrail(mc, delta, me, color, alpha, life, firstPerson);
        } else {
            for (Step s : PRINTS) {
                float f = alpha * Math.max(0, 1 - (now - s.time) / (life * 3));
                float yaw = (float) Math.toRadians(s.yaw);
                double side = s.left ? 0.14 : -0.14;
                Vec3d fw = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)), rt = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
                float show = Math.min(1, (now - s.time) / 140f); // проявляется, когда нога уже ушла
                sole(s.pos.add(0, 0.015, 0).add(rt.multiply(side)), fw, rt, s.left, color, Math.min(1, f * 1.5f) * show);
            }
        }
    }

    /** Светлая лента: изогнутая полоса света за игроком, у него широкая и белая, к хвосту - тонкая цветная нить. */
    private static void glowTrail(MinecraftClient mc, int color, float alpha, float life, long now, boolean firstPerson, Vec3d me) {
        for (Path q : paths(mc, life, now, me)) {
            java.util.List<Vec3d> pts = new java.util.ArrayList<>();
            java.util.List<Float> fades = new java.util.ArrayList<>(), k = new java.util.ArrayList<>();
            for (int i = 0; i < q.size(); i++) {
                double h = q.h.get(i) * (0.5 + 0.05 * Math.sin(q.age.get(i) * 4.0) * (1 - q.k.get(i)));
                Vec3d p = q.p.get(i);
                float f = q.k.get(i), in = (float) smoothstep(firstPerson ? 1.0 : 0.05, firstPerson ? 2.6 : 0.5, p.distanceTo(me));
                pts.add(p.add(0, h, 0));
                fades.add(alpha * f * f * (3 - 2 * f) * in);
                k.add(f);
            }
            Mesh.soft = true;
            glowRibbon(pts, fades, k, color);
            Mesh.soft = false;
        }
    }

    /**
     * "Вода": за игроком тянется прозрачная светящаяся струя жидкости. У игрока она плотная и почти белая,
     * дальше - прозрачная, с более плотными краями (как у настоящей капли), бликом сверху, бегущими
     * световыми переливами внутри, пузырьками и редкими каплями, которые срываются и падают.
     * Форма привязана к самой жидкости (к возрасту точки), поэтому течёт плавно, а не скачет.
     */
    private static void liquidTrail(int color, float alpha, float life, long now, boolean firstPerson, Vec3d me) {
        java.util.List<Vec3d> pts = new java.util.ArrayList<>();
        java.util.List<Float> fades = new java.util.ArrayList<>();
        java.util.List<Double> ages = new java.util.ArrayList<>();
        Vec3d last = null;
        for (Step s : RIBBON) {
            if (last != null && s.pos.distanceTo(last) >= 6) {
                pts.clear();
                fades.clear();
                ages.clear();
            }
            last = s.pos;
            pts.add(s.pos.add(0, s.height * 0.5, 0));
            float k = Math.max(0, 1 - (now - s.time) / life);
            fades.add(alpha * (float) (k * k * (3 - 2 * k))); // мягкое затухание к хвосту
            ages.add((now - s.time) / 1000.0);
        }
        // голова - текущая (сглаженная по кадрам) позиция игрока
        if (!pts.isEmpty() && mcPlayerHeight > 0) {
            Vec3d head = me.add(0, mcPlayerHeight * 0.5, 0);
            if (head.squaredDistanceTo(pts.get(pts.size() - 1)) > 1e-4) {
                pts.add(head);
                fades.add(alpha);
                ages.add(0.0);
            }
        }
        java.util.Collections.reverse(pts); // от игрока к хвосту
        java.util.Collections.reverse(fades);
        java.util.Collections.reverse(ages);
        liquid(pts, fades, ages, color, now, firstPerson, me);
        drops(color, alpha, now);
    }

    private static float mcPlayerHeight = 1.8f;

    // ---------- Жидкое стекло ----------

    /** Клуб стеклянного пара или стеклянная чешуйка, сорвавшаяся с него. */
    private static final class Vapour {
        Vec3d pos, vel;
        long born;
        float life, size, spin, spinV;
        boolean shard;
    }

    private static final Deque<Vapour> VAPOUR = new ArrayDeque<>();

    /** Пар отрывается от тела игрока; чем быстрее движение, тем гуще шлейф. */
    private static void spawnVapour(net.minecraft.entity.player.PlayerEntity player, long now) {
        Step prev = RIBBON.size() > 1 ? ((ArrayDeque<Step>) RIBBON).toArray(new Step[0])[RIBBON.size() - 2] : null;
        double speed = prev == null ? 0 : prev.pos.distanceTo(new Vec3d(player.getX(), player.getY(), player.getZ()));
        int n = speed > 0.05 ? (RND.nextFloat() < 0.6f ? 1 : 2) : RND.nextFloat() < 0.15f ? 1 : 0;
        float lifeK = Modules.TRAILS.f("life") / 1.5f;
        n += RND.nextFloat() < 0.45f ? 1 : 0;
        Step[] rs = RIBBON.toArray(new Step[0]);
        for (int i = 0; i < n && VAPOUR.size() < 160; i++) {
            Vapour v = new Vapour();
            double a = RND.nextDouble() * Math.PI * 2, r = 0.12 + RND.nextDouble() * 0.12;
            v.pos = new Vec3d(player.getX() + Math.cos(a) * r, player.getY() + player.getHeight() * (0.35 + RND.nextDouble() * 0.3),
                    player.getZ() + Math.sin(a) * r);
            v.vel = new Vec3d(Math.cos(a) * 0.25 + RND.nextGaussian() * 0.06, 0.12 + RND.nextDouble() * 0.18, Math.sin(a) * 0.25 + RND.nextGaussian() * 0.06);
            if (rs.length > 4 && RND.nextFloat() < 0.7f) { // пузырь отрывается от потока позади игрока
                Step s = rs[RND.nextInt(rs.length - 2)];
                v.pos = s.pos.add(RND.nextGaussian() * 0.1, s.height * 0.5 + RND.nextGaussian() * 0.1, RND.nextGaussian() * 0.1);
                v.vel = new Vec3d(RND.nextGaussian() * 0.12, 0.15 + RND.nextDouble() * 0.2, RND.nextGaussian() * 0.12);
            }
            v.born = now;
            v.life = (1100 + RND.nextInt(900)) * lifeK;
            v.size = 0.08f + RND.nextFloat() * 0.1f;
            v.spin = RND.nextFloat() * 6.28f;
            v.spinV = (RND.nextFloat() - 0.5f) * 5;
            v.shard = false;
            VAPOUR.addLast(v);
        }
        while (!VAPOUR.isEmpty() && VAPOUR.peekFirst().born + (long) VAPOUR.peekFirst().life < now) VAPOUR.removeFirst();
    }

    /**
     * «Жидкая вода»: за игроком тянутся три переплетающихся потока воды без обводки,
     * от них отрываются прозрачные пузыри с бликом. Цвет - по настройке «Свой цвет».
     */
    private static void vapourTrail(int color, float alpha, float life, long now, boolean firstPerson, Vec3d me) {
        // вода: по умолчанию прозрачно-голубая, с «Цветным стеклом» - выбранного цвета
        int tintC = Modules.TRAILS.on("gtint") ? color : 0xFF3FA2F0;
        int deep = Fx.white(tintC, 0.1f), light = Fx.white(tintC, 0.75f);
        Vec3d cam = Mesh.camera();
        // три переплетающихся потока воды: мягкие края, яркая середина, без обводки
        Step[] st = RIBBON.toArray(new Step[0]);
        for (int k = 0; k < 3; k++) {
            double ph = k * 2.094;
            for (int i = 1; i < st.length; i++) {
                Step p0 = st[i - 1], p1 = st[i];
                if (p1.pos.distanceTo(p0.pos) > 6 || firstPerson && p1.pos.distanceTo(me) < 1.2) continue;
                float ka = Math.max(0, 1 - (now - p0.time) / life), kb = Math.max(0, 1 - (now - p1.time) / life);
                ka = ka * ka * (3 - 2 * ka);
                kb = kb * kb * (3 - 2 * kb);
                Vec3d a = waterPoint(p0, ph, ka, now), b = waterPoint(p1, ph, kb, now);
                double wa = 0.05 + 0.24 * ka, wb = 0.05 + 0.24 * kb;
                waterStrip(a, b, wa, wb, deep, Math.min(1, alpha * 1.1f * ka), Math.min(1, alpha * 1.1f * kb), cam);
                // блик на воде: тонкая светлая струйка внутри потока
                Vec3d up = Mesh.up().multiply(0.08);
                Mesh.softLine(a.add(up.multiply(wa)), b.add(up.multiply(wb)), wa * 0.3, wb * 0.3,
                        Mesh.alpha(light, Math.min(1, alpha * 0.22f * ka)), Mesh.alpha(light, Math.min(1, alpha * 0.22f * kb)));
            }
        }
        // пузыри, оторвавшиеся от потоков: прозрачная вода с бликом, без обводки
        for (Vapour v : VAPOUR) {
            float t = (now - v.born) / v.life;
            if (t >= 1 || t < 0) continue;
            double sec = (now - v.born) / 1000.0;
            Vec3d p = v.pos.add(v.vel.multiply(1.1 * (1 - Math.exp(-sec / 1.2)))).add(0, 0.05 * Math.sin(sec * 3 + v.spin), 0);
            if (firstPerson && p.squaredDistanceTo(cam) < 0.9) continue;
            float in = Math.min(1, t * 6), out = 1 - t;
            float a = alpha * in * out;
            if (a < 0.01f) continue;
            double r = v.size * (0.8 + t * 0.8) * (1 + 0.08 * Math.sin(sec * 8 + v.spin));
            Mesh.puff(p, r, deep, Math.min(1, a * 0.9f));
            Mesh.puff(p.add(Mesh.up().multiply(r * 0.12)), r * 0.65, light, Math.min(1, a * 0.5f));
            Mesh.orb(p.add(Mesh.right().multiply(-r * 0.35)).add(Mesh.up().multiply(r * 0.38)), r * 0.32, 0xFFFFFF, Math.min(1, a * 0.85f));
        }
    }

    /** Полоса воды, повёрнутая к камере: плотная середина, прозрачные края (обычное смешивание, без свечения). */
    private static void waterStrip(Vec3d a, Vec3d b, double wa, double wb, int color, float aa, float ab, Vec3d cam) {
        Vec3d side = b.subtract(a).crossProduct(cam.subtract(a));
        if (side.lengthSquared() < 1e-12) return;
        side = side.normalize();
        Vec3d sa = side.multiply(wa / 2), sb = side.multiply(wb / 2);
        int ca = Mesh.alpha(color, aa), cb = Mesh.alpha(color, ab), ea = Mesh.alpha(color, 0), eb = Mesh.alpha(color, 0);
        Mesh.solid(a.add(sa), b.add(sb), b, a, ea, eb, cb, ca);
        Mesh.solid(a, b, b.subtract(sb), a.subtract(sa), ca, cb, eb, ea);
    }

    /** Точка потока воды: потоки вьются друг вокруг друга и слегка колышутся. */
    private static Vec3d waterPoint(Step s, double phase, float k, long now) {
        double w = s.time / 170.0 + phase, amp = 0.1 + 0.07 * (1 - k);
        return s.pos.add(Math.cos(w) * amp, s.height * 0.5 + Math.sin(w) * amp + 0.04 * Math.sin(now / 300.0 + phase), Math.sin(w * 0.8) * amp);
    }

    /** Капли, срывающиеся с хвоста жидкости. */
    private record Drop(Vec3d pos, Vec3d vel, long born, double size) {}
    private static final Deque<Drop> DROPS = new ArrayDeque<>();

    private static void spawnDrop(long now) {
        if (RIBBON.size() < 6 || DROPS.size() > 24 || RND.nextFloat() > 0.22f) return;
        int i = 2 + RND.nextInt(RIBBON.size() - 3), k = 0;
        for (Step s : RIBBON) if (k++ == i) {
            DROPS.addLast(new Drop(s.pos.add(RND.nextGaussian() * 0.12, s.height * (0.38 + RND.nextDouble() * 0.15), RND.nextGaussian() * 0.12),
                    new Vec3d(RND.nextGaussian() * 0.15, -0.2 - RND.nextDouble() * 0.3, RND.nextGaussian() * 0.15), now, 0.03 + RND.nextDouble() * 0.03));
            break;
        }
    }

    private static void drops(int color, float alpha, long now) {
        while (!DROPS.isEmpty() && DROPS.peekFirst().born < now - 1400) DROPS.removeFirst();
        for (Drop d : DROPS) {
            double t = (now - d.born) / 1000.0;
            Vec3d p = d.pos.add(d.vel.multiply(t)).add(0, -4.9 * t * t, 0);
            float a = (float) (alpha * Math.min(1, t * 8) * Math.max(0, 1 - t / 1.4));
            if (a < 0.02f || p.squaredDistanceTo(Mesh.camera()) < 1.0) continue;
            double stretch = 1 + Math.min(1.5, t * 2.2); // падая, капля вытягивается
            Vec3d up = new Vec3d(0, d.size * stretch, 0);
            Vec3d rt = Mesh.right().multiply(d.size);
            int body = Mesh.alpha(Fx.white(color, 0.55f), a * 0.55f), edge = Mesh.alpha(Fx.white(color, 0.8f), a * 0.85f);
            for (int i = 0; i < 10; i++) {
                double u0 = Math.PI * 2 * i / 10, u1 = Math.PI * 2 * (i + 1) / 10;
                Vec3d e0 = p.add(rt.multiply(Math.cos(u0))).add(up.multiply(Math.sin(u0))), e1 = p.add(rt.multiply(Math.cos(u1))).add(up.multiply(Math.sin(u1)));
                Mesh.solid(p, p, e1, e0, body, body, edge, edge);
                Mesh.solid(e0, e1, p, p, edge, edge, body, body);
            }
            Mesh.glowRingFacing(p, d.size * 1.05, d.size * 0.35, Fx.white(color, 0.85f), a * 0.7f);
            Mesh.orb(p.add(rt.multiply(-0.3)).add(up.multiply(0.35)), d.size * 0.5, 0xFFFFFF, a * 0.8f);
        }
    }

    private static double smoothstep(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static void liquid(java.util.List<Vec3d> pts, java.util.List<Float> fades, java.util.List<Double> ages, int color, long now,
                               boolean firstPerson, Vec3d me) {
        int n = pts.size();
        if (n < 2) return;
        // сглаженная кривая (Catmull-Rom, по 6 отрезков на шаг)
        java.util.List<Vec3d> q = new java.util.ArrayList<>();
        java.util.List<Float> f = new java.util.ArrayList<>();
        java.util.List<Double> ag = new java.util.ArrayList<>();
        for (int i = 0; i + 1 < n; i++) {
            Vec3d p0 = pts.get(Math.max(0, i - 1)), p1 = pts.get(i), p2 = pts.get(i + 1), p3 = pts.get(Math.min(n - 1, i + 2));
            for (int k = i == 0 ? 0 : 1; k <= 6; k++) {
                double t = k / 6.0, t2 = t * t, t3 = t2 * t;
                Vec3d v = p0.multiply(-0.5 * t3 + t2 - 0.5 * t).add(p1.multiply(1.5 * t3 - 2.5 * t2 + 1))
                        .add(p2.multiply(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(p3.multiply(0.5 * t3 - 0.5 * t2));
                if (!q.isEmpty() && q.get(q.size() - 1).squaredDistanceTo(v) < 2.5e-4) continue;
                q.add(v);
                f.add((float) (fades.get(i) + (fades.get(i + 1) - fades.get(i)) * t));
                ag.add(ages.get(i) + (ages.get(i + 1) - ages.get(i)) * t);
            }
        }
        int m = q.size();
        if (m < 3) return;
        double[] u = new double[m];
        for (int k = 1; k < m; k++) u[k] = u[k - 1] + q.get(k).distanceTo(q.get(k - 1));
        double total = u[m - 1];
        if (total < 0.15) return;
        double time = now / 1000.0;
        Vec3d cam = Mesh.camera();
        // поперечное направление к камере, сглаженное вдоль ленты (без рывков на поворотах)
        Vec3d[] side = new Vec3d[m];
        Vec3d prevSide = new Vec3d(0, 1, 0);
        for (int k = 0; k < m; k++) {
            Vec3d tan = q.get(Math.min(m - 1, k + 1)).subtract(q.get(Math.max(0, k - 1)));
            Vec3d sd = tan.crossProduct(cam.subtract(q.get(k)));
            Vec3d s0 = sd.lengthSquared() < 1e-9 ? prevSide : sd.normalize();
            if (k > 0 && s0.dotProduct(prevSide) < 0) s0 = s0.multiply(-1);
            side[k] = k == 0 ? s0 : prevSide.multiply(0.35).add(s0.multiply(0.65)).normalize();
            prevSide = side[k];
        }
        // контур: толщина медленно "дышит" вместе с жидкостью (фаза по возрасту точки), с мягкими перетяжками
        double front = Math.min(0.3, total * 0.22), cap = Math.min(0.8, total * 0.32);
        Vec3d[] c = new Vec3d[m], top = new Vec3d[m], bot = new Vec3d[m];
        double[] w = new double[m];
        for (int k = 0; k < m; k++) {
            double x = u[k], age = ag.get(k);
            double grow = 0.45 + 0.55 * smoothstep(0, 1.2, x);
            double blob = 1 + 0.24 * Math.sin(age * 3.2 - time * 1.1 + 0.6) + 0.1 * Math.sin(age * 7.1 - time * 1.9)
                    + 0.05 * Math.sin(age * 13.0 + time * 2.3);
            double r = 0.34 * grow * Math.max(0.45, blob) * (0.75 + 0.25 * f.get(k) / Math.max(0.05f, f.get(0)));
            if (x < front) r *= Math.sqrt(Math.max(0, 1 - Math.pow((front - x) / front, 2))) * 0.8 + 0.2;
            if (x > total - cap) r *= Math.sqrt(Math.max(0, 1 - Math.pow((x - (total - cap)) / cap, 2)));
            w[k] = r;
            double settle = smoothstep(0, 1.0, x);
            double sway = 0.05 * Math.sin(age * 2.4 - time * 0.8) * settle;
            double sag = -0.06 * smoothstep(0.3, 2.5, age) + 0.03 * Math.sin(age * 1.9 - time * 0.7) * settle; // хвост чуть оседает
            c[k] = q.get(k).add(side[k].multiply(sway)).add(0, sag, 0);
            top[k] = c[k].add(side[k].multiply(r));
            bot[k] = c[k].subtract(side[k].multiply(r));
        }
        int deep = Fx.white(color, 0.25f), body = Fx.white(color, 0.5f), rim = Fx.white(color, 0.78f);
        Vec3d mid = me.add(0, mcPlayerHeight * 0.5, 0);
        // поперечный профиль: доля радиуса -> непрозрачность (тонкая середина, плотные края - как у капли воды)
        double[] prof = {0, 0.45, 0.78, 0.93, 1.0};
        float[] dens = {0.16f, 0.2f, 0.32f, 0.5f, 0.62f};
        for (int k = 0; k + 1 < m; k++) {
            if (firstPerson && c[k].distanceTo(mid) < 0.9) continue;
            float fa = f.get(k), fb = f.get(k + 1);
            if (fa <= 0.01f && fb <= 0.01f) continue;
            float hotA = (float) Math.pow(Math.max(0, 1 - u[k] / 1.3), 2), hotB = (float) Math.pow(Math.max(0, 1 - u[k + 1] / 1.3), 2);
            int colA = Fx.white(body, hotA * 0.8f), colB = Fx.white(body, hotB * 0.8f);
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                Vec3d da = side[k].multiply(sgn * w[k]), db = side[k + 1].multiply(sgn * w[k + 1]);
                // 1) тело жидкости (обычное смешивание - видно и днём)
                for (int j = 0; j + 1 < prof.length; j++) {
                    Vec3d a0 = c[k].add(da.multiply(prof[j])), b0 = c[k + 1].add(db.multiply(prof[j]));
                    Vec3d a1 = c[k].add(da.multiply(prof[j + 1])), b1 = c[k + 1].add(db.multiply(prof[j + 1]));
                    int ca0 = Mesh.alpha(colA, fa * (dens[j] + 0.6f * hotA)), cb0 = Mesh.alpha(colB, fb * (dens[j] + 0.6f * hotB));
                    int ca1 = Mesh.alpha(colA, fa * (dens[j + 1] + 0.55f * hotA)), cb1 = Mesh.alpha(colB, fb * (dens[j + 1] + 0.55f * hotB));
                    Mesh.solid(a0, b0, b1, a1, ca0, cb0, cb1, ca1);
                    Mesh.solid(a1, b1, b0, a0, ca1, cb1, cb0, ca0);
                }
                // 2) свечение толщи: сильнее к краям
                Vec3d ma = c[k].add(da.multiply(0.6)), mb = c[k + 1].add(db.multiply(0.6));
                Mesh.glow(c[k], c[k + 1], mb, ma, Mesh.alpha(deep, fa * (0.05f + 0.6f * hotA)), Mesh.alpha(deep, fb * (0.05f + 0.6f * hotB)),
                        Mesh.alpha(deep, fb * (0.1f + 0.5f * hotB)), Mesh.alpha(deep, fa * (0.1f + 0.5f * hotA)));
                Mesh.glow(ma, mb, top(c[k + 1], db), top(c[k], da), Mesh.alpha(deep, fa * (0.1f + 0.5f * hotA)),
                        Mesh.alpha(deep, fb * (0.1f + 0.5f * hotB)), Mesh.alpha(rim, fb * (0.35f + 0.45f * hotB)), Mesh.alpha(rim, fa * (0.35f + 0.45f * hotA)));
                // 3) кромка: тонкая яркая линия поверхностного натяжения и мягкий ореол наружу
                Vec3d ea = c[k].add(da), eb = c[k + 1].add(db);
                Vec3d ia = c[k].add(da.multiply(0.9)), ib = c[k + 1].add(db.multiply(0.9));
                Vec3d oa = ea.add(side[k].multiply(sgn * 0.09)), ob = eb.add(side[k + 1].multiply(sgn * 0.09));
                Mesh.glow(ia, ib, eb, ea, Mesh.alpha(rim, fa * 0.12f), Mesh.alpha(rim, fb * 0.12f),
                        Mesh.alpha(0xFFFFFF, fb * 0.8f), Mesh.alpha(0xFFFFFF, fa * 0.8f));
                Mesh.glow(ea, eb, ob, oa, Mesh.alpha(rim, fa * 0.5f), Mesh.alpha(rim, fb * 0.5f), Mesh.alpha(color, 0), Mesh.alpha(color, 0));
            }
            // 4) блик: светлая полоса у верхнего края, рвётся и течёт вместе с жидкостью
            double ga = ag.get(k), gb = ag.get(k + 1);
            float sa = (float) Math.max(0, Math.sin(ga * 5.0 - time * 0.6) * 0.6 + 0.4), sb = (float) Math.max(0, Math.sin(gb * 5.0 - time * 0.6) * 0.6 + 0.4);
            Vec3d ha0 = c[k].add(side[k].multiply(w[k] * 0.48)), hb0 = c[k + 1].add(side[k + 1].multiply(w[k + 1] * 0.48));
            Vec3d ha1 = c[k].add(side[k].multiply(w[k] * 0.7)), hb1 = c[k + 1].add(side[k + 1].multiply(w[k + 1] * 0.7));
            Vec3d hm0 = ha0.add(ha1).multiply(0.5), hm1 = hb0.add(hb1).multiply(0.5);
            int hl = 0xFFFFFF;
            Mesh.glow(ha0, hb0, hm1, hm0, Mesh.alpha(hl, 0), Mesh.alpha(hl, 0), Mesh.alpha(hl, fb * 0.55f * sb), Mesh.alpha(hl, fa * 0.55f * sa));
            Mesh.glow(hm0, hm1, hb1, ha1, Mesh.alpha(hl, fa * 0.55f * sa), Mesh.alpha(hl, fb * 0.55f * sb), Mesh.alpha(hl, 0), Mesh.alpha(hl, 0));
            // 5) переливы внутри: мягкие световые волны бегут от игрока к хвосту
            float ca = (float) Math.pow(Math.max(0, Math.sin(ga * 6.0 - time * 3.0)), 6), cb = (float) Math.pow(Math.max(0, Math.sin(gb * 6.0 - time * 3.0)), 6);
            if (ca + cb > 0.02f) {
                Vec3d la = c[k].add(side[k].multiply(-w[k] * 0.55)), lb = c[k + 1].add(side[k + 1].multiply(-w[k + 1] * 0.55));
                Vec3d ra = c[k].add(side[k].multiply(w[k] * 0.4)), rb = c[k + 1].add(side[k + 1].multiply(w[k + 1] * 0.4));
                Mesh.glow(la, lb, rb, ra, Mesh.alpha(rim, fa * 0.22f * ca), Mesh.alpha(rim, fb * 0.22f * cb),
                        Mesh.alpha(rim, fb * 0.22f * cb), Mesh.alpha(rim, fa * 0.22f * ca));
            }
        }
        // пузырьки: медленно всплывают и уплывают с жидкостью
        java.util.Random r = new java.util.Random(91);
        int bubbles = (int) Math.min(14, total * 3);
        for (int i = 0; i < bubbles; i++) {
            double base = r.nextDouble(), speed = 0.08 + r.nextDouble() * 0.12, side0 = r.nextDouble() * 1.6 - 0.8, rad = 0.016 + r.nextDouble() * 0.018;
            double x = (base * total + time * speed) % total;
            int k = 0;
            while (k + 1 < m && u[k + 1] < x) k++;
            if (firstPerson && c[k].distanceTo(mid) < 1.2) continue;
            double rise = ((time * 0.25 + base) % 1.0);
            Vec3d p = c[k].add(side[k].multiply(w[k] * Math.max(-0.75, Math.min(0.75, side0 + rise * 0.6 - 0.3))));
            float a = f.get(k) * 0.5f * (float) Math.sin(Math.PI * rise);
            if (a > 0.02f) {
                Mesh.glowRingFacing(p, rad, rad * 0.45, Fx.white(color, 0.85f), a);
                Mesh.orb(p.add(Mesh.right().multiply(-rad * 0.35)).add(Mesh.up().multiply(rad * 0.35)), rad * 0.5, 0xFFFFFF, a * 0.9f);
            }
        }
    }

    private static Vec3d top(Vec3d c, Vec3d d) { return c.add(d); }

    /** Всплывающие символы у трейла (снежинка, звезда, молния, сердце). */
    private static void symbols(int color, float alpha, long now) {
        int white = Fx.white(color, 0.75f);
        for (Symbol sy : SYMBOLS) {
            double t = (now - sy.born) / 1000.0;
            float a = (float) (alpha * 1.6 * Math.min(1, t * 6) * Math.max(0, 1 - t / 1.8));
            if (a <= 0.01) continue;
            Vec3d c = sy.pos.add(sy.vel.multiply(t));
            if (c.squaredDistanceTo(Mesh.camera()) < 2.25) continue;
            double r = 0.11, spin = sy.spin + t * 1.5;
            switch (sy.kind) {
                case 0 -> Fx.snowflake(c, r, spin, white, a);
                case 1 -> star(c, r, spin, white, a);
                case 2 -> bolt(c, r, white, a);
                default -> heart(c, r, Fx.white(color, 0.4f), a);
            }
        }
    }

    /** Полоса света по готовой кривой, повёрнутая к камере: ореол, цветная полоса и белая середина, всё сужается к хвосту. */
    private static void glowRibbon(java.util.List<Vec3d> q, java.util.List<Float> f, java.util.List<Float> life, int color) {
        int m = q.size();
        if (m < 2) return;
        int tail = shifted(color, 0.09f);
        Vec3d cam = Mesh.camera();
        Vec3d[] side = new Vec3d[m];
        Vec3d last = new Vec3d(0, 1, 0);
        for (int k = 0; k < m; k++) {
            Vec3d tan = q.get(Math.min(m - 1, k + 1)).subtract(q.get(Math.max(0, k - 1)));
            Vec3d sd = tan.crossProduct(cam.subtract(q.get(k)));
            side[k] = sd.lengthSquared() < 1e-9 ? last : sd.normalize();
            if (side[k].dotProduct(last) < 0 && k > 0) side[k] = side[k].multiply(-1); // без перекручивания
            last = side[k];
        }
        double[] widths = {0.36, 0.13, 0.045};
        float[] mul = {0.3f, 0.9f, 1f};
        for (int l = 0; l < 3; l++) {
            for (int k = 0; k + 1 < m; k++) {
                if (f.get(k) < 0.004f && f.get(k + 1) < 0.004f) continue;
                Vec3d a = q.get(k), b = q.get(k + 1);
                int c0 = OverColor.mix(tail, color, life.get(k)), c1 = OverColor.mix(tail, color, life.get(k + 1));
                if (l > 0) {
                    c0 = Fx.white(c0, l == 1 ? 0.45f * life.get(k) : 0.5f + 0.5f * life.get(k));
                    c1 = Fx.white(c1, l == 1 ? 0.45f * life.get(k + 1) : 0.5f + 0.5f * life.get(k + 1));
                }
                double wa = widths[l] * (0.15 + 0.85 * life.get(k)), wb = widths[l] * (0.15 + 0.85 * life.get(k + 1));
                int ca = Mesh.alpha(c0, f.get(k) * mul[l]), cb = Mesh.alpha(c1, f.get(k + 1) * mul[l]);
                int ea = Mesh.alpha(c0, 0), eb = Mesh.alpha(c1, 0);
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    Vec3d oa = a.add(side[k].multiply(sgn * wa)), ob = b.add(side[k + 1].multiply(sgn * wb));
                    Mesh.glow(a, b, ob, oa, ca, cb, eb, ea);
                    if (l == 1) { // плотная основа - чтобы ленту было видно и днём
                        int da = Mesh.alpha(c0, f.get(k) * 0.45f), db = Mesh.alpha(c1, f.get(k + 1) * 0.45f);
                        Vec3d ba = back(a), bb = back(b), boa = back(oa), bob = back(ob);
                        Mesh.solid(ba, bb, bob, boa, da, db, eb, ea);
                        Mesh.solid(boa, bob, bb, ba, ea, eb, db, da);
                    }
                }
            }
        }
    }

    private static Vec3d onScreen(Vec3d c, double x, double y) {
        return c.add(Mesh.right().multiply(x)).add(Mesh.up().multiply(y));
    }

    private static void star(Vec3d c, double r, double spin, int color, float a) {
        Mesh.orb(c, r * 0.7, color, a * 0.4f);
        Vec3d[] p = new Vec3d[10];
        for (int i = 0; i < 10; i++) {
            double ang = spin + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45;
            p[i] = onScreen(c, Math.cos(ang) * rr, Math.sin(ang) * rr);
        }
        for (int i = 0; i < 10; i++) Mesh.softLine(p[i], p[(i + 1) % 10], r * 0.16, r * 0.16, Mesh.alpha(color, a), Mesh.alpha(color, a));
    }

    private static void bolt(Vec3d c, double r, int color, float a) {
        double[][] z = {{0.25, 1}, {-0.25, 0.05}, {0.2, 0.05}, {-0.3, -1}};
        Mesh.orb(c, r * 0.7, color, a * 0.35f);
        for (int i = 0; i + 1 < z.length; i++)
            Mesh.softLine(onScreen(c, z[i][0] * r, z[i][1] * r), onScreen(c, z[i + 1][0] * r, z[i + 1][1] * r), r * 0.2, r * 0.2,
                    Mesh.alpha(color, a), Mesh.alpha(color, a));
    }

    private static void heart(Vec3d c, double r, int color, float a) {
        Mesh.orb(c, r * 0.7, color, a * 0.35f);
        Vec3d last = null;
        for (int i = 0; i <= 24; i++) {
            double t = i / 24.0 * Math.PI * 2;
            double x = 16 * Math.pow(Math.sin(t), 3) / 17.0, y = (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 17.0;
            Vec3d p = onScreen(c, x * r, y * r);
            if (last != null) Mesh.softLine(last, p, r * 0.18, r * 0.18, Mesh.alpha(color, a), Mesh.alpha(color, a));
            last = p;
        }
    }

    // ---------- плавная кривая для трейлов ----------
    /** Точки кривой, свежесть каждой (1 - у игрока, 0 - хвост) и её возраст в секундах. */
    private record Path(java.util.List<Vec3d> p, java.util.List<Float> k, java.util.List<Double> age, java.util.List<Float> h) {
        int size() { return p.size(); }
    }

    /** След игрока как гладкие кривые (Catmull-Rom); телепорт начинает новую. Голова - текущая позиция, без рывков по тикам. */
    private static java.util.List<Path> paths(MinecraftClient mc, float life, long now, Vec3d me) {
        java.util.List<Path> out = new java.util.ArrayList<>();
        java.util.List<Step> run = new java.util.ArrayList<>();
        for (Step s : RIBBON) {
            if (!run.isEmpty() && s.pos.distanceTo(run.get(run.size() - 1).pos) >= 6) {
                spline(run, life, now, out);
                run.clear();
            }
            if (now - s.time > 45) run.add(s);
        }
        if (!run.isEmpty() && run.get(run.size() - 1).pos.distanceTo(me) < 6) run.add(new Step(me, mc.player.getHeight(), 0, 0, now, false));
        spline(run, life, now, out);
        return out;
    }

    private static void spline(java.util.List<Step> run, float life, long now, java.util.List<Path> out) {
        // стоячие точки убираем: иначе кривая мнётся в одном месте
        java.util.List<Step> s = new java.util.ArrayList<>();
        for (int i = 0; i < run.size(); i++)
            if (s.isEmpty() || run.get(i).pos.squaredDistanceTo(s.get(s.size() - 1).pos) > 0.0016) s.add(run.get(i));
        int n = s.size();
        if (n < 2) return;
        Path q = new Path(new java.util.ArrayList<>(), new java.util.ArrayList<>(), new java.util.ArrayList<>(), new java.util.ArrayList<>());
        for (int i = 0; i + 1 < n; i++) {
            Step a = s.get(i), b = s.get(i + 1);
            Vec3d p0 = s.get(Math.max(0, i - 1)).pos, p1 = a.pos, p2 = b.pos, p3 = s.get(Math.min(n - 1, i + 2)).pos;
            for (int j = i == 0 ? 0 : 1; j <= 3; j++) {
                double t = j / 3.0, t2 = t * t, t3 = t2 * t;
                q.p.add(p0.multiply(-0.5 * t3 + t2 - 0.5 * t).add(p1.multiply(1.5 * t3 - 2.5 * t2 + 1))
                        .add(p2.multiply(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(p3.multiply(0.5 * t3 - 0.5 * t2)));
                double age = (now - (a.time + (b.time - a.time) * t)) / 1000.0;
                q.k.add((float) Math.max(0, 1 - age * 1000 / life));
                q.age.add(age);
                q.h.add((float) (a.height + (b.height - a.height) * t));
            }
        }
        out.add(q);
    }

    /** Соседний тон: хвост ленты плавно уходит в него. */
    private static int shifted(int color, float turn) {
        float[] c = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        return java.awt.Color.HSBtoRGB(c[0] + turn, Math.min(1, c[1] * 1.1f), c[2]) | 0xFF000000;
    }

    private static final double[] ROW = {-1, -0.8, -0.4, 0, 0.4, 0.8, 1};
    private static final float[] ROW_A = {0.62f, 0.3f, 0.15f, 0.1f, 0.15f, 0.3f, 0.62f};

    /**
     * «Простой»: полупрозрачное полотно с ровными светлыми кромками. У игрока оно в рост, к хвосту мягко сходится в нить,
     * по нему бежит еле заметная волна, а цвет плавно уходит в соседний тон.
     */
    private static void silkTrail(MinecraftClient mc, int color, float alpha, float life, long now, boolean firstPerson, Vec3d me) {
        int tail = shifted(color, 0.09f);
        for (Path q : paths(mc, life, now, me)) {
            int m = q.size(), rows = ROW.length;
            Vec3d[][] v = new Vec3d[m][rows];
            float[] a = new float[m];
            int[] col = new int[m];
            for (int i = 0; i < m; i++) {
                float k = q.k.get(i), h = q.h.get(i), soft = k * k * (3 - 2 * k);
                double half = h * 0.4 * Math.pow(k, 0.8), mid = h * (0.5 + 0.03 * Math.sin(q.age.get(i) * 5.0) * (1 - k));
                Vec3d p = q.p.get(i);
                double near = p.distanceTo(me);
                // у самого игрока полотно проявляется постепенно, а не обрывается ступенькой
                float in = (float) smoothstep(firstPerson ? 1.0 : 0.12, firstPerson ? 2.6 : 0.7, near);
                a[i] = alpha * soft * in;
                col[i] = OverColor.mix(tail, color, soft);
                for (int r = 0; r < rows; r++) v[i][r] = p.add(0, mid + half * ROW[r], 0);
            }
            for (int i = 0; i + 1 < m; i++) {
                if (a[i] < 0.004f && a[i + 1] < 0.004f) continue;
                for (int r = 0; r + 1 < rows; r++) {
                    int c0 = Mesh.alpha(col[i], a[i] * ROW_A[r]), c1 = Mesh.alpha(col[i + 1], a[i + 1] * ROW_A[r]);
                    int c2 = Mesh.alpha(col[i + 1], a[i + 1] * ROW_A[r + 1]), c3 = Mesh.alpha(col[i], a[i] * ROW_A[r + 1]);
                    Vec3d s0 = back(v[i][r]), s1 = back(v[i + 1][r]), s2 = back(v[i + 1][r + 1]), s3 = back(v[i][r + 1]);
                    Mesh.solid(s0, s1, s2, s3, c0, c1, c2, c3); // видно и днём
                    Mesh.solid(s3, s2, s1, s0, c3, c2, c1, c0); // и с обратной стороны
                    Mesh.glow(v[i][r], v[i + 1][r], v[i + 1][r + 1], v[i][r + 1], dim(c0), dim(c1), dim(c2), dim(c3));
                }
                // кромки: тонкая светлая линия и мягкий свет вокруг неё
                for (int r = 0; r < rows; r += rows - 1) {
                    float ka = q.k.get(i), kb = q.k.get(i + 1);
                    Mesh.softLine(v[i][r], v[i + 1][r], 0.05 + 0.13 * ka, 0.05 + 0.13 * kb, Mesh.alpha(col[i], a[i] * 0.55f), Mesh.alpha(col[i + 1], a[i + 1] * 0.55f));
                    Mesh.softLine(v[i][r], v[i + 1][r], 0.012 + 0.024 * ka, 0.012 + 0.024 * kb, Mesh.alpha(Fx.white(col[i], 0.65f), Math.min(1, a[i] * 1.8f)),
                            Mesh.alpha(Fx.white(col[i + 1], 0.65f), Math.min(1, a[i + 1] * 1.8f)));
                }
            }
        }
    }

    /** Точка чуть дальше от камеры. */
    private static Vec3d back(Vec3d p) {
        Vec3d d = p.subtract(Mesh.camera());
        double l = d.length();
        return l < 1e-4 ? p : p.add(d.multiply((0.012 + l * 0.003) / l));
    }

    private static int dim(int c) { return (c >>> 24) / 2 << 24 | c & 0xFFFFFF; }

    private static final class OverColor {
        static int mix(int a, int b, float t) {
            int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t), g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
            return 0xFF000000 | r << 16 | g << 8 | (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        }
    }

    /** След подошвы: носок, перемычка и каблук одним мягким контуром, внутри - рисунок протектора. */
    private static void sole(Vec3d o, Vec3d fw, Vec3d rt, boolean left, int color, float a) {
        double[] z = {-0.155, -0.14, -0.1, -0.055, -0.03, 0.0, 0.05, 0.1, 0.14, 0.165};
        double[] w = {0.018, 0.042, 0.05, 0.044, 0.034, 0.036, 0.053, 0.058, 0.044, 0.014};
        double bend = left ? -1 : 1;
        for (int i = 0; i + 1 < z.length; i++) {
            Vec3d c0 = o.add(fw.multiply(z[i])).add(rt.multiply(bend * 0.012 * Math.sin((z[i] + 0.16) * 9))), c1 = o.add(fw.multiply(z[i + 1])).add(rt.multiply(bend * 0.012 * Math.sin((z[i + 1] + 0.16) * 9)));
            float in = a * (i == 3 || i == 4 ? 0.28f : 0.62f);
            for (int s = -1; s <= 1; s += 2) {
                Vec3d e0 = c0.add(rt.multiply(s * w[i])), e1 = c1.add(rt.multiply(s * w[i + 1]));
                Vec3d g0 = c0.add(rt.multiply(s * (w[i] + 0.022))), g1 = c1.add(rt.multiply(s * (w[i + 1] + 0.022)));
                int f = Mesh.alpha(color, in), f2 = Mesh.alpha(Fx.white(color, 0.35f), Math.min(1, in * 1.5f)), none = Mesh.alpha(color, 0);
                Mesh.glow(c0, c1, e1, e0, f, f, f2, f2);
                Mesh.glow(e0, e1, g1, g0, f2, f2, none, none);
                Mesh.solid(c0, c1, e1, e0, f, f, f, f);
                Mesh.solid(e0, e1, c1, c0, f, f, f, f);
            }
            if (i == 1 || i == 2 || i == 6 || i == 7) { // протектор: поперечные полоски
                Vec3d m = c0.add(c1).multiply(0.5).add(0, 0.002, 0);
                int c = Mesh.alpha(0xFF000000, a * 0.3f);
                Vec3d x = rt.multiply(w[i] * 0.8), y = fw.multiply(0.006);
                Mesh.solid(m.subtract(x).subtract(y), m.add(x).subtract(y), m.add(x).add(y), m.subtract(x).add(y), c);
                Mesh.solid(m.subtract(x).add(y), m.add(x).add(y), m.add(x).subtract(y), m.subtract(x).subtract(y), c);
            }
        }
    }

    private static void flat(Step s, float yaw, double side, double z1, double z2, double half, int color) {
        Vec3d f = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)), r = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3d o = s.pos.add(0, 0.015, 0).add(r.multiply(side));
        Mesh.glow(o.add(f.multiply(z1)).add(r.multiply(-half)), o.add(f.multiply(z1)).add(r.multiply(half)),
                o.add(f.multiply(z2)).add(r.multiply(half)), o.add(f.multiply(z2)).add(r.multiply(-half)),
                color, color, color, color);
    }

    /** Ванильная обводка выключена, рамку рисует overlay() каждый кадр. */
    public static void blockOverlay(WorldRenderContext context, WorldRenderContext.BlockOutlineContext outline) { }

    private static double[] ovCur, ovTo;
    private static float ovAlpha;

    /**
     * Block Overlay: одна рамка на весь хитбокс блока (ступени, плиты, заборы - общий габарит),
     * плавно перетекает между блоками и плавно появляется/исчезает.
     */
    private static void overlay(MinecraftClient mc, float dt) {
        Module m = Modules.BLOCK_OVERLAY;
        double[] target = null;
        if (m.enabled && mc.world != null && mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit
                && hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            VoxelShape shape = mc.world.getBlockState(pos).getOutlineShape(mc.world, pos);
            if (!shape.isEmpty()) {
                Box b = shape.getBoundingBox();
                double e = 0.004;
                target = new double[]{pos.getX() + b.minX - e, pos.getY() + b.minY - e, pos.getZ() + b.minZ - e,
                        pos.getX() + b.maxX + e, pos.getY() + b.maxY + e, pos.getZ() + b.maxZ + e};
            }
        }
        if (target != null) {
            if (ovCur == null || ovAlpha < 0.02f) ovCur = target.clone();
            ovTo = target;
        }
        ovAlpha += ((target != null ? 1f : 0f) - ovAlpha) * Math.min(1f, dt * (target != null ? 12f : 7f));
        if (ovCur == null || ovTo == null || ovAlpha < 0.01f) return;
        float k = 1f - (float) Math.exp(-dt * 16f);
        for (int i = 0; i < 6; i++) ovCur[i] += (ovTo[i] - ovCur[i]) * k;
        int color = m.color();
        float a = ovAlpha;
        int fill = Mesh.alpha(color, m.f("fill") / 100f * a);
        double width = m.f("line") * 0.008;
        Vec3d[] v = new Vec3d[8];
        for (int i = 0; i < 8; i++) v[i] = new Vec3d((i & 1) == 0 ? ovCur[0] : ovCur[3], (i & 2) == 0 ? ovCur[1] : ovCur[4], (i & 4) == 0 ? ovCur[2] : ovCur[5]);
        if ((fill >>> 24) > 0) {
            int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 5, 7, 3}, {0, 1, 5, 4}, {2, 3, 7, 6}};
            for (int[] q : faces) Mesh.solid(v[q[0]], v[q[1]], v[q[2]], v[q[3]], fill);
        }
        if (width <= 0) return;
        int line = Mesh.alpha(color, a);
        for (int i = 0; i < 8; i++)
            for (int bit = 1; bit <= 4; bit <<= 1)
                if ((i & bit) == 0) Mesh.line(v[i], v[i | bit], width, line, false);
    }
}
