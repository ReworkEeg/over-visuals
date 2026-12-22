package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.ChunkPos;

/** Chunk Animator: новый столбец чанков плавно приезжает на своё место, когда впервые попадает в кадр. */
public final class ChunkAnim {
    private ChunkAnim() { }

    /** Когда столбец показан впервые; выгруженный забывается и в следующий раз приедет снова. */
    private static final Long2LongOpenHashMap BORN = new Long2LongOpenHashMap();
    private static Object world;
    /** Сдвиг последнего запрошенного чанка: x, y, z. */
    public static final float[] OUT = new float[3];

    public static void forget(int cx, int cz) { BORN.remove(ChunkPos.toLong(cx, cz)); }

    /** Считает сдвиг чанка с началом (x, y, z); false - чанк уже на месте. */
    public static boolean offset(int x, int y, int z) {
        Module m = Modules.CHUNK_ANIMATOR;
        if (!m.enabled) {
            if (!BORN.isEmpty()) BORN.clear();
            return false;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != world) {
            world = mc.world;
            BORN.clear();
        }
        long key = ChunkPos.toLong(x >> 4, z >> 4), now = System.currentTimeMillis(), born = BORN.getOrDefault(key, 0L);
        if (born == 0) BORN.put(key, born = now);
        float t = (now - born) / (m.f("time") * 1000);
        if (t >= 1) return false;
        float left = 1 - ease(t, m.i("ease")), dist = m.f("dist") * left;
        OUT[0] = OUT[1] = OUT[2] = 0;
        switch (m.i("mode")) {
            case 0 -> OUT[1] = -dist;
            case 1 -> OUT[1] = dist;
            default -> { // издалека к игроку
                double dx = mc.player == null ? 1 : x + 8 - mc.player.getX(), dz = mc.player == null ? 0 : z + 8 - mc.player.getZ();
                double len = Math.max(1, Math.sqrt(dx * dx + dz * dz));
                OUT[0] = (float) (dx / len * dist);
                OUT[2] = (float) (dz / len * dist);
            }
        }
        return true;
    }

    private static float ease(float t, int kind) {
        float u = 1 - t;
        return switch (kind) {
            case 1 -> 1 - 2.7f * u * u * u + 1.7f * u * u; // с лёгким перелётом
            case 2 -> { // отскок
                float n = 7.5625f, d = 2.75f;
                if (t < 1 / d) yield n * t * t;
                if (t < 2 / d) yield n * (t -= 1.5f / d) * t + 0.75f;
                if (t < 2.5f / d) yield n * (t -= 2.25f / d) * t + 0.9375f;
                yield n * (t -= 2.625f / d) * t + 0.984375f;
            }
            default -> 1 - u * u * u * u;
        };
    }
}
