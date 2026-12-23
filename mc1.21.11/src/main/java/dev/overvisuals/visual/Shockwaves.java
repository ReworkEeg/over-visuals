package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Shockwaves: ударная волна в виде Block Overlay. Мод считывает все открытые поверхности вокруг точки удара (землю, ступени,
 * стены), и по ним кругом расходятся волны: заливка и обводка по форме каждого блока. По желанию блоки ещё и поднимаются.
 */
public final class Shockwaves {
    /** Блок с открытыми гранями: форма, какие грани видны, расстояние от удара. */
    private static final class Cell {
        BlockPos pos;
        BlockState state, snow;
        double[] box; // границы формы в мире
        int faces;    // биты по Direction.ordinal()
        double dist, dx, dz;
        int light;
        boolean dust, canLift;
        float lift, tilt, glow; // подъём, наклон и яркость в этом кадре
    }

    private static final class Wave {
        Vec3d at;
        double radius, power, way;
        int count;
        float age, life;
        List<Cell> cells;
    }

    /** Расстояние между соседними волнами, блоков. */
    private static final double GAP = 2.8;
    private static final int MAX = 4;
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final Random RND = Random.create();
    private static ClientWorld world;
    private static long lastHit, last = System.nanoTime();
    private static double peak = Double.NaN, before;
    private static boolean grounded;

    public static void reset() {
        WAVES.clear();
        world = null;
        peak = Double.NaN;
    }

    /** Удар игрока: крит сильнее обычного. Частые удары не накладывают волну на волну. */
    static void onAttack(Entity target) {
        Module m = Modules.SHOCKWAVES;
        var p = MinecraftClient.getInstance().player;
        if (!m.enabled || p == null) return;
        boolean crit = p.fallDistance > 0 && !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater() && p.getAttackCooldownProgress(0.5f) > 0.9f;
        if (!(crit && m.on("crit")) && !m.on("hit")) return;
        long now = System.currentTimeMillis();
        if (now - lastHit < 220) return;
        lastHit = now;
        start(new Vec3d(target.getX(), target.getY(), target.getZ()), crit && m.on("crit") ? 1.05 : 0.75);
    }

    static void onKill(Entity target) {
        if (Modules.SHOCKWAVES.enabled && Modules.SHOCKWAVES.on("kill")) start(new Vec3d(target.getX(), target.getY(), target.getZ()), 1.35);
    }

    /** Прыжок: волна от места толчка. Приземление: чем выше падение, тем сильнее волна. */
    public static void tick(MinecraftClient mc) {
        Module m = Modules.SHOCKWAVES;
        if (!m.enabled || mc.player == null) {
            peak = Double.NaN;
            grounded = false;
            return;
        }
        // высоту считаем сами от верхней точки полёта: счётчик игры обнуляется раньше, чем мы его видим
        var p = mc.player;
        double y = p.getY();
        boolean jumped = before - y > 8; // телепорт вниз - не падение
        double from = before; // высота земли, с которой оттолкнулись
        boolean stood = grounded;
        before = y;
        grounded = p.isOnGround();
        if (jumped || p.isTouchingWater() || p.isClimbing() || p.getAbilities().flying || p.hasVehicle() || p.isGliding()) {
            peak = Double.NaN;
            return;
        }
        if (!grounded) {
            // подброс от удара - не прыжок, если пробел не нажат
            if (stood && p.getVelocity().y > 0 && y - from < 2 && (p.hurtTime == 0 || mc.options.jumpKey.isPressed()) && m.on("jump"))
                start(new Vec3d(p.getX(), from, p.getZ()), 0.75);
            peak = Double.isNaN(peak) ? y : Math.max(peak, y);
            return;
        }
        double fall = Double.isNaN(peak) ? 0 : peak - y;
        peak = Double.NaN;
        if (m.on("land") && fall >= m.f("height")) start(new Vec3d(p.getX(), y, p.getZ()), Math.min(1.6, 0.85 + fall * 0.045));
    }

    private static void start(Vec3d at, double power) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        if (world != mc.world) reset();
        world = mc.world;
        if (WAVES.size() >= MAX) WAVES.remove(0);
        Module m = Modules.SHOCKWAVES;
        Wave w = new Wave();
        w.at = at;
        w.power = power;
        w.radius = Math.max(1.5, m.f("radius") * (0.55 + 0.45 * Math.min(1.4, power)));
        w.count = m.i("count");
        w.way = w.radius + 2 + (w.count - 1) * GAP;
        w.life = (float) (w.way / (8.5 * m.f("speed")));
        w.cells = scan(at, w.radius);
        if (!w.cells.isEmpty()) WAVES.add(w);
    }

    /** Обходит воздух от точки удара и собирает все грани блоков, которых он касается: пещеры под землёй не попадают. */
    private static List<Cell> scan(Vec3d at, double radius) {
        List<Cell> out = new ArrayList<>();
        int n = (int) Math.ceil(radius) + 1, side = n * 2 + 1;
        int cx = MathHelper.floor(at.x), cy = MathHelper.floor(at.y + 0.02), cz = MathHelper.floor(at.z);
        byte[] seen = new byte[side * side * side]; // 1 - воздух уже пройден, 2 - блок уже собран
        Cell[] found = new Cell[seen.length];
        BlockPos.Mutable p = new BlockPos.Mutable();
        int up = 0;
        while (up < 2 && !open(p.set(cx, cy + up, cz))) up++; // стоим на плите или в полублоке
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(new int[]{0, up, 0});
        seen[((n) * side + up + n) * side + n] = 1;
        double limit = radius + 0.8;
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (Direction dir : Direction.values()) {
                int x = c[0] + dir.getOffsetX(), y = c[1] + dir.getOffsetY(), z = c[2] + dir.getOffsetZ();
                if (Math.abs(x) > n || Math.abs(y) > n || Math.abs(z) > n) continue;
                int at1 = ((x + n) * side + y + n) * side + z + n;
                if (seen[at1] == 1) continue;
                double dx = cx + x + 0.5 - at.x, dy = cy + y + 1 - at.y, dz = cz + z + 0.5 - at.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d > limit) continue;
                if (seen[at1] == 0 && open(p.set(cx + x, cy + y, cz + z))) {
                    seen[at1] = 1;
                    queue.add(new int[]{x, y, z});
                    continue;
                }
                Cell cell = found[at1];
                if (cell == null) {
                    seen[at1] = 2;
                    found[at1] = cell = cell(new BlockPos(cx + x, cy + y, cz + z));
                    if (cell == null) {
                        found[at1] = cell = new Cell(); // вода и подобное: волну не показываем
                        continue;
                    }
                    cell.dist = d;
                    double flat = Math.sqrt(dx * dx + dz * dz);
                    cell.dx = flat < 0.01 ? 0 : dx / flat;
                    cell.dz = flat < 0.01 ? 0 : dz / flat;
                    cell.dust = RND.nextFloat() < 0.14f;
                    out.add(cell);
                }
                if (cell.box != null) cell.faces |= 1 << dir.getOpposite().ordinal();
            }
        }
        for (Cell c : out) c.canLift = liftable(c);
        return out;
    }

    /** Через этот блок волна проходит: воздух, трава, цветы. Вода и лава её останавливают. */
    private static boolean open(BlockPos p) {
        BlockState s = world.getBlockState(p);
        return s.isAir() || s.getFluidState().isEmpty() && s.getCollisionShape(world, p).isEmpty();
    }

    private static Cell cell(BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        VoxelShape shape = s.getOutlineShape(world, pos);
        if (shape.isEmpty() || s.getCollisionShape(world, pos).isEmpty()) return null;
        var b = shape.getBoundingBox();
        Cell c = new Cell();
        c.pos = pos;
        c.state = s;
        double e = 0.004;
        c.box = new double[]{pos.getX() + b.minX - e, pos.getY() + b.minY - e, pos.getZ() + b.minZ - e,
                pos.getX() + b.maxX + e, pos.getY() + b.maxY + e, pos.getZ() + b.maxZ + e};
        // неполные блоки (плиты, ступени, заборы) видны со всех сторон
        if (!s.isFullCube(world, pos)) for (Direction d : Direction.values()) {
            BlockPos q = pos.offset(d);
            if (!world.getBlockState(q).isOpaqueFullCube()) c.faces |= 1 << d.ordinal();
        }
        return c;
    }

    /** Поднимать можно верхний блок с открытым верхом, без сундуков и подобного. */
    private static boolean liftable(Cell c) {
        if ((c.faces & 1 << Direction.UP.ordinal()) == 0 || c.state.getRenderType() != BlockRenderType.MODEL || c.state.hasBlockEntity()
                || c.box[4] - c.pos.getY() > 1.01) return false;
        BlockPos up = c.pos.up();
        BlockState above = world.getBlockState(up);
        c.light = WorldRenderer.getLightmapCoordinates(world, up);
        if (above.getBlock() instanceof net.minecraft.block.SnowBlock) c.snow = above; // цветы и трава остаются на месте
        return true;
    }

    /** Шаг волн: яркость, подъём и наклон каждого блока. Один раз за кадр, до рисования. */
    private static void step() {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (WAVES.isEmpty()) return;
        Module m = Modules.SHOCKWAVES;
        if (!m.enabled || mc.world != world) {
            WAVES.clear();
            return;
        }
        boolean raise = m.on("blocks"), dust = m.on("dust");
        for (int i = WAVES.size() - 1; i >= 0; i--) {
            Wave w = WAVES.get(i);
            w.age += dt;
            if (w.age >= w.life) {
                WAVES.remove(i);
                continue;
            }
            double front = -0.2 + w.way * (1 - Math.pow(1 - w.age / w.life, 1.3));
            double ahead = 0.9, behind = 1.9;
            for (Cell c : w.cells) {
                c.lift = c.tilt = c.glow = 0;
                if (c.dist > front + ahead) continue;
                if (dust && c.dust && c.canLift && c.dist < front) {
                    c.dust = false;
                    for (int k = 0; k < 3; k++) crumbs(mc, c.pos);
                }
                double best = 0, bx = 0, weak = 1;
                for (int k = 0; k < w.count; k++, weak *= 0.78) { // первая волна самая яркая, за ней остальные
                    double x = c.dist - (front - k * GAP);
                    x /= x > 0 ? ahead : behind;
                    if (x <= -1 || x >= 1) continue;
                    double b = Math.cos(x * Math.PI / 2);
                    b *= b * weak;
                    if (b > best) {
                        best = b;
                        bx = x;
                    }
                }
                if (best <= 0) continue;
                double fade = Math.pow(Math.max(0, 1 - c.dist / (w.radius + 0.9)), 0.5);
                c.glow = (float) (best * Math.min(1, fade * 1.25) * Math.min(1, 0.6 + w.power * 0.4));
                if (!raise || !c.canLift) continue;
                // соседние блоки поднимаются чуть вразнобой, иначе волна выглядит слишком ровной
                c.lift = (float) (m.f("lift") * w.power * best * fade * (0.82 + 0.36 * Fx.hash(c.pos.getX() * 3.7 + c.pos.getZ() * 9.1)));
                c.tilt = (float) (Math.sin(bx * Math.PI) * 0.42 * c.lift);
            }
        }
    }

    /** Блоки рисуются вместе с сущностями: у них обычный свет мира, их закрывают стены и другие блоки. */
    public static void blocks(MatrixStack matrices, VertexConsumerProvider consumers) {
        step();
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d cam = Mesh.camera();
        for (Wave w : WAVES) for (Cell c : w.cells) {
            if (c.lift < 0.012f) continue;
            matrices.push();
            matrices.translate(c.pos.getX() + 0.5 - cam.x, c.pos.getY() + 0.5 + c.lift - cam.y, c.pos.getZ() + 0.5 - cam.z);
            matrices.multiply(new Quaternionf().rotationAxis(c.tilt, (float) c.dz, 0, (float) -c.dx));
            matrices.scale(1.002f, 1.002f, 1.002f);
            matrices.translate(-0.5, -0.5, -0.5);
            model(mc, c.state, c.pos, c.light, matrices, consumers);
            if (c.snow != null) {
                matrices.translate(0, 1, 0);
                model(mc, c.snow, c.pos.up(), c.light, matrices, consumers);
            }
            matrices.pop();
        }
    }

    private static double front(Wave w) {
        double k = w.age / w.life;
        return -0.2 + (w.radius + 1.8) * (1 - Math.pow(1 - k, 1.5));
    }

    /** Рёбра куба: пара вершин и две грани, на стыке которых ребро. Вершина: бит 1 - x, 2 - y, 4 - z. */
    private static final int[][] EDGES = {
            {0, 1, 0, 2}, {4, 5, 0, 3}, {2, 3, 1, 2}, {6, 7, 1, 3}, // вдоль x: низ-север, низ-юг, верх-север, верх-юг
            {0, 2, 2, 4}, {1, 3, 2, 5}, {4, 6, 3, 4}, {5, 7, 3, 5}, // вдоль y
            {0, 4, 0, 4}, {1, 5, 0, 5}, {2, 6, 1, 4}, {3, 7, 1, 5}}; // вдоль z
    /** Вершины граней по порядку Direction: низ, верх, север, юг, запад, восток. */
    private static final int[][] SIDES = {{0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 5, 7, 3}};

    /** Заливка и обводка открытых граней, как в Block Overlay: ярче всего на гребне волны, позади плавно гаснет. */
    public static void overlay() {
        Module m = Modules.SHOCKWAVES;
        if (WAVES.isEmpty() || !m.enabled) return;
        int color = m.color(), edge = Fx.white(color, 0.2f);
        float fill = m.f("fill") / 100f;
        double width = m.f("line") * 0.008;
        if (fill <= 0 && width <= 0) return;
        Vec3d[] v = new Vec3d[8];
        for (Wave w : WAVES) for (Cell c : w.cells) {
            if (c.glow < 0.02f) continue;
            int faces = c.faces;
            double[] b = c.box;
            for (int i = 0; i < 8; i++) v[i] = new Vec3d((i & 1) == 0 ? b[0] : b[3], (i & 2) == 0 ? b[1] : b[4], (i & 4) == 0 ? b[2] : b[5]);
            if (c.lift > 0.012f) { // поднятый блок: верх едет вместе с ним, бока видны до земли
                Quaternionf q = new Quaternionf().rotationAxis(c.tilt, (float) c.dz, 0, (float) -c.dx);
                double x = c.pos.getX() + 0.5, y = c.pos.getY() + 0.5, z = c.pos.getZ() + 0.5;
                boolean buried = (faces & 0b111100) == 0; // бока под землёй: рисуем только вышедшую часть
                for (int i = 0; i < 8; i++) if ((i & 2) != 0) {
                    org.joml.Vector3f r = q.transform(new org.joml.Vector3f((float) (v[i].x - x), (float) (v[i].y - y), (float) (v[i].z - z)));
                    v[i] = new Vec3d(x + r.x * 1.004, y + r.y + c.lift, z + r.z * 1.004);
                    v[i & 5] = new Vec3d(v[i].x, buried ? Math.min(b[4], v[i].y) : b[1], v[i].z);
                }
                faces |= 0b111100;
            }
            if (fill > 0) {
                int f = Mesh.alpha(color, fill * c.glow);
                for (int i = 0; i < 6; i++) if ((faces >> i & 1) != 0) {
                    int[] s = SIDES[i];
                    Mesh.solid(v[s[0]], v[s[1]], v[s[2]], v[s[3]], f);
                }
            }
            if (width > 0) {
                int l = Mesh.alpha(edge, Math.min(1, c.glow * 1.25f));
                for (int[] e : EDGES) if ((faces >> e[2] & 1) != 0 || (faces >> e[3] & 1) != 0) Mesh.line(v[e[0]], v[e[1]], width, l, false);
            }
        }
    }

    /** Все грани блока получают свет от воздуха над ним: боковые стороны под землёй иначе были бы чёрными. */
    private static final class Lit implements VertexConsumer {
        VertexConsumer to;
        int u, v;

        @Override public VertexConsumer vertex(float x, float y, float z) { to.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { to.color(r, g, b, a); return this; }
        @Override public VertexConsumer texture(float a, float b) { to.texture(a, b); return this; }
        @Override public VertexConsumer overlay(int a, int b) { to.overlay(a, b); return this; }
        @Override public VertexConsumer light(int a, int b) { to.light(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { to.normal(x, y, z); return this; }
        @Override public VertexConsumer color(int argb) { to.color(argb); return this; }
        @Override public VertexConsumer lineWidth(float w) { to.lineWidth(w); return this; }
    }

    private static final Lit LIT = new Lit();

    private static void model(MinecraftClient mc, BlockState s, BlockPos pos, int light, MatrixStack matrices, VertexConsumerProvider consumers) {
        LIT.to = consumers.getBuffer(net.minecraft.client.render.BlockRenderLayers
                .getMovingBlockLayer(s));
        LIT.u = light & 0xFFFF;
        LIT.v = light >> 16 & 0xFFFF;
        var blocks = mc.getBlockRenderManager();
        RND.setSeed(s.getRenderingSeed(pos));
        blocks.getModelRenderer().renderFlat(world, blocks.getModel(s).getParts(RND), s, pos, matrices, LIT, false,
                net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
        LIT.to = null;
    }

    private static void crumbs(MinecraftClient mc, BlockPos pos) {
        mc.world.spawnBlockBreakingParticle(pos, Direction.UP);
    }
}
