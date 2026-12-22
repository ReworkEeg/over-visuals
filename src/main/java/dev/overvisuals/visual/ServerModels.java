package dev.overvisuals.visual;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Серверные кастомные модели: сам моб невидимый, а на нём "едут" предметы и блоки (display-сущности),
 * из которых собрана модель. Для эффектов такой моб - обычная видимая цель вместе со своими частями.
 * Невидимых игроков это не раскрывает.
 */
public final class ServerModels {
    private ServerModels() { }

    /** Сущность и все части её модели. */
    public static List<Entity> withParts(Entity e) {
        List<Entity> out = new ArrayList<>();
        out.add(e);
        if (!(e instanceof PlayerEntity)) add(e, out);
        return out;
    }

    private static void add(Entity e, List<Entity> out) {
        for (Entity p : e.getPassengerList()) {
            if (!isPart(p)) continue;
            out.add(p);
            add(p, out);
        }
    }

    private static boolean isPart(Entity e) {
        return e instanceof DisplayEntity.ItemDisplayEntity || e instanceof DisplayEntity.BlockDisplayEntity;
    }

    public static boolean custom(Entity e) {
        if (e instanceof PlayerEntity) return false;
        for (Entity p : e.getPassengerList()) if (isPart(p)) return true;
        return false;
    }

    /** По-настоящему невидимая сущность (её не показываем). */
    public static boolean unseen(LivingEntity e) { return e.isInvisible() && !custom(e); }

    /** Сущность, частью модели которой является e (или null). */
    public static Entity owner(Entity e) {
        if (!isPart(e)) return null;
        Entity v = e.getVehicle();
        while (v != null && isPart(v)) v = v.getVehicle();
        return v;
    }
}
