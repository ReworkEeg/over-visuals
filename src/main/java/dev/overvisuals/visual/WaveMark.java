package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.VineBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;

/**
 * «Шейдеры»: при сборке чанков помечает вершины листвы, травы и воды через альфу цвета,
 * а шейдер террейна по этим меткам качает листву ветром и пускает волны по воде.
 */
public final class WaveMark {
    private WaveMark() { }

    /** Для BufferBuilder чанка: слой (1 - cutout, 2 - translucent). */
    public interface Tag {
        void ov$layer(int layer);
    }

    public static volatile boolean wind, waves;
    private static int last = -1;

    private static final int NONE = 0, LEAVES = 1, PLANT = 2, TALL_LOW = 3, TALL_HIGH = 4;
    /** {тип блока, вода, локальная высота блока}. */
    private static final ThreadLocal<int[]> CUR = ThreadLocal.withInitial(() -> new int[3]);

    public static boolean active() { return wind || waves; }

    public static void begin(BlockState s, BlockPos pos) {
        int[] c = CUR.get();
        c[0] = NONE;
        c[1] = 0;
        c[2] = pos.getY() & 15;
        if (wind) {
            if (s.isIn(BlockTags.LEAVES) || s.getBlock() instanceof LeavesBlock || s.getBlock() instanceof VineBlock) c[0] = LEAVES;
            else if (s.getBlock() instanceof TallPlantBlock && s.contains(TallPlantBlock.HALF))
                c[0] = s.get(TallPlantBlock.HALF) == DoubleBlockHalf.LOWER ? TALL_LOW : TALL_HIGH;
            else if (s.getBlock() instanceof PlantBlock) c[0] = PLANT;
        }
        if (waves && s.getFluidState().isIn(FluidTags.WATER)) c[1] = 1;
    }

    /** Альфа (0..255) с меткой для вершины на высоте y (в координатах секции). */
    public static int alpha(int a, float y, int layer) {
        int[] c = CUR.get();
        float ly = y - c[2];
        if (layer == 2) {
            return c[1] == 1 && ly > 0.05f ? 253 : a;
        }
        switch (c[0]) {
            case LEAVES: return 254;
            case PLANT: return 250 - Math.round(clamp(ly) * 20);
            case TALL_LOW: return 250 - Math.round(clamp(ly) * 10);
            case TALL_HIGH: return 240 - Math.round(clamp(ly) * 10);
            default: return a;
        }
    }

    public static int color(int argb, float y, int layer) {
        int a = alpha(argb >>> 24, y, layer);
        return (argb & 0x00FFFFFF) | (a << 24);
    }

    private static boolean hooked;

    /** 1.21.4: позиция камеры по модулю 256 для шейдера террейна (бесшовный узор ветра и волн). */
    private static void frame(net.minecraft.client.render.Camera cam) {
        if (!active() || cam == null) return;
        net.minecraft.util.math.Vec3d p = cam.getPos();
        float x = (float) (p.x - 256.0 * Math.floor(p.x / 256.0));
        float y = (float) (p.y - 256.0 * Math.floor(p.y / 256.0));
        float z = (float) (p.z - 256.0 * Math.floor(p.z / 256.0));
        var loader = MinecraftClient.getInstance().getShaderLoader();
        for (var key : new net.minecraft.client.gl.ShaderProgramKey[]{net.minecraft.client.gl.ShaderProgramKeys.RENDERTYPE_CUTOUT_MIPPED,
                net.minecraft.client.gl.ShaderProgramKeys.RENDERTYPE_CUTOUT, net.minecraft.client.gl.ShaderProgramKeys.RENDERTYPE_TRANSLUCENT}) {
            try {
                var prog = loader.getOrCreateProgram(key);
                if (prog == null) continue;
                var u = prog.getUniform("OvCam");
                if (u != null) u.set(x, y, z);
            } catch (Exception ignored) { }
        }
    }

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    /** Каждый тик: при смене настроек пересобирает чанки. */
    public static void tick(MinecraftClient mc) {
        if (!hooked) {
            hooked = true;
            net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.START.register(ctx -> frame(ctx.camera()));
        }
        boolean on = Modules.SHADERS.enabled;
        wind = on && Modules.SHADERS.on("wind");
        waves = on && Modules.SHADERS.on("waves");
        int key = (wind ? 1 : 0) | (waves ? 2 : 0);
        if (key != last) {
            if (last != -1 && mc.worldRenderer != null && mc.world != null) mc.worldRenderer.reload();
            last = key;
        }
    }
}
