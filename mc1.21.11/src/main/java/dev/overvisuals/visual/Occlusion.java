package dev.overvisuals.visual;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;

import java.util.HashMap;
import java.util.Map;

/**
 * Проверка "за стеной ли": лучи от камеры к центру и углам рамки объекта через непрозрачные полные блоки.
 * Если все лучи упёрлись в стену, объект не рисуется - на картинке это ничего не меняет.
 * Результат хранится 120 мс, а рядом с камерой (до 6 блоков) проверка не делается совсем.
 */
public final class Occlusion {
    private Occlusion() {}

    private static final Map<Long, long[]> CACHE = new HashMap<>(); // ключ -> {время, 1 = скрыт}
    private static long lastClean;

    public static boolean hidden(long key, Box box) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return false;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        if (box.expand(6).contains(cam)) return false;
        long now = System.currentTimeMillis();
        if (now - lastClean > 5000) {
            CACHE.values().removeIf(v -> now - v[0] > 2000);
            lastClean = now;
        }
        long[] c = CACHE.get(key);
        // небольшой разброс времени, чтобы проверки не шли все в одном кадре
        if (c != null && now - c[0] < 120 + (key & 31)) return c[1] == 1;
        boolean hide = !visible(mc, cam, box);
        CACHE.put(key, new long[]{now, hide ? 1 : 0});
        return hide;
    }

    private static boolean visible(MinecraftClient mc, Vec3d cam, Box b) {
        Vec3d[] pts = {b.getCenter(), new Vec3d(b.minX, b.maxY, b.minZ), new Vec3d(b.maxX, b.maxY, b.maxZ),
                new Vec3d(b.minX, b.minY, b.maxZ), new Vec3d(b.maxX, b.minY, b.minZ),
                new Vec3d(b.getCenter().x, b.maxY + 0.3, b.getCenter().z)}; // чуть выше - для ника над головой
        for (Vec3d p : pts) if (clear(mc, cam, p)) return true;
        return false;
    }

    /** true, если между точками нет непрозрачного полного блока. */
    private static boolean clear(MinecraftClient mc, Vec3d from, Vec3d to) {
        BlockPos end = BlockPos.ofFloored(to);
        Boolean hit = BlockView.raycast(from, to, mc.world, (world, pos) -> {
            if (pos.equals(end)) return null;
            BlockState st = world.getBlockState(pos);
            return st.isOpaqueFullCube() ? Boolean.TRUE : null;
        }, world -> Boolean.FALSE);
        return !hit;
    }
}
