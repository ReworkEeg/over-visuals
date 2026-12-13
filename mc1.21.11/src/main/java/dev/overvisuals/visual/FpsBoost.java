package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * FPS Boost: меньше работы для видеокарты и процессора без изменения мира.
 * - дальние сущности (мобы, стойки, рамки) и предметы на земле не рисуются;
 * - блоки с моделями (сундуки, таблички, баннеры, головы) не рисуются дальше заданного;
 * - лишние частицы отбрасываются (часть и все дальние);
 * - в свёрнутом/неактивном окне FPS ограничивается, чтобы не грузить компьютер;
 * - лимит FPS и VSync снимаются на время работы (сами настройки игры не меняются и не сохраняются);
 * - облака не рисуются (тоже без изменения настройки).
 */
public final class FpsBoost {
    private FpsBoost() {}

    private static final java.util.Random RANDOM = new java.util.Random();

    private static boolean on() { return Modules.FPS_BOOST.enabled; }

    /** Значение настройки с учётом силы: "Сильная" и "Максимальная" урезают дальности и частицы ещё больше. */
    private static float eff(String key) {
        float v = Modules.FPS_BOOST.f(key);
        int p = Modules.FPS_BOOST.i("power");
        if (p == 0) return v;
        float[] cap = switch (key) { // {сильная, максимальная}
            case "entities" -> new float[]{40, 24};
            case "items" -> new float[]{20, 12};
            case "blocks" -> new float[]{28, 16};
            case "particles" -> new float[]{35, 10};
            case "pdist" -> new float[]{18, 10};
            default -> new float[]{v, v};
        };
        return Math.min(v, cap[p - 1]);
    }

    /** Не обновлять анимированные текстуры (вода, лава, огонь, порталы стоят на месте). */
    public static boolean noTextureAnim() {
        return on() && (!Modules.FPS_BOOST.on("texanim") || Modules.FPS_BOOST.i("power") == 2);
    }

    /** Не рисовать сущность (слишком далеко). Игроки и то, на чём сидишь, рисуются всегда. */
    public static boolean cullEntity(Entity e, double camX, double camY, double camZ) {
        if (!on()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (e == mc.player || e == mc.getCameraEntity() || (mc.player != null && e == mc.player.getVehicle())) return false;
        if (e instanceof PlayerEntity && Modules.FPS_BOOST.on("players")) return false;
        // "Максимальная": вообще не рисуем декоративное - стойки для брони, рамки, картины, опыт
        if (Modules.FPS_BOOST.i("power") == 2 && (e instanceof net.minecraft.entity.decoration.ArmorStandEntity
                || e instanceof net.minecraft.entity.decoration.AbstractDecorationEntity || e instanceof net.minecraft.entity.ExperienceOrbEntity))
            return e.squaredDistanceTo(camX, camY, camZ) > 64;
        double d = e instanceof ItemEntity ? eff("items") : eff("entities");
        if (e.squaredDistanceTo(camX, camY, camZ) > d * d) return true;
        // за стеной: не видно - не рисуем (светящиеся и цель не трогаем, чтобы не пропала обводка)
        if (Modules.FPS_BOOST.on("occlusion") && !(e instanceof PlayerEntity) && !e.isGlowing() && !mc.hasOutline(e))
            return Occlusion.hidden(e.getId(), e.getBoundingBox());
        return false;
    }

    /** Не рисовать блок с моделью (сундук, табличка...) дальше заданного. */
    public static boolean cullBlockEntity(net.minecraft.block.entity.BlockEntity be) {
        if (!on()) return false;
        BlockPos pos = be.getPos();
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        double d = eff("blocks");
        if (pos.getSquaredDistanceFromCenter(cam.x, cam.y, cam.z) > d * d) return true;
        // луч маяка и портал энда видно поверх стен - их не прячем
        if (be instanceof net.minecraft.block.entity.BeaconBlockEntity || be instanceof net.minecraft.block.entity.EndGatewayBlockEntity) return false;
        return Modules.FPS_BOOST.on("occlusion") && Occlusion.hidden(pos.asLong() ^ 0x5DEECE66DL, new net.minecraft.util.math.Box(pos));
    }

    /** Отбросить частицу: дальнюю или случайную часть по настройке. */
    public static boolean cullParticle(double x, double y, double z) {
        if (!on()) return false;
        int keep = Math.round(eff("particles"));
        if (keep <= 0) return true;
        if (keep < 100 && RANDOM.nextInt(100) >= keep) return true;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        double d = eff("pdist");
        return cam.squaredDistanceTo(x, y, z) > d * d;
    }

    /** Предел FPS, когда окно игры не активно (свёрнуто или переключились на другое окно). */
    public static int limit(int vanilla) {
        if (!on()) return vanilla;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.isWindowFocused()) return Modules.FPS_BOOST.on("unlock") ? 260 : vanilla; // 260 = без ограничения
        if (!Modules.FPS_BOOST.on("background")) return vanilla;
        return Math.min(vanilla, Modules.FPS_BOOST.i("bgfps"));
    }

    private static Boolean vsyncOff;

    /** Снять лимит: VSync выключается только на время работы модуля, настройки игры не трогаются и не сохраняются. */
    public static void tick(MinecraftClient mc) {
        boolean want = on() && Modules.FPS_BOOST.on("unlock");
        boolean vanilla = mc.options.getEnableVsync().getValue();
        boolean off = want && vanilla;
        if (vsyncOff == null || vsyncOff != off) {
            if (vsyncOff != null || off) mc.getWindow().setVsync(!off && vanilla);
            vsyncOff = off;
        }
    }

    /** Без облаков - не меняя настройку игры. */
    public static boolean noClouds() {
        return on() && Modules.FPS_BOOST.on("clouds");
    }
}
