package dev.overvisuals.net;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Игроки с Over Visuals на текущем сервере. */
public final class OvUsers {
    private static final Set<UUID> SET = new HashSet<>();

    public static synchronized void set(List<UUID> list) {
        SET.clear();
        SET.addAll(list);
    }

    public static synchronized void clear() { SET.clear(); }

    public static synchronized boolean has(UUID id) { return SET.contains(id); }

    /** Свободный бит в настройках частей скина: по нему игроки с модом узнают друг друга на любом сервере. */
    public static final int MARK = 0x80;

    /** Есть ли у игрока Over Visuals: метка в настройках скина или список от сервера с модом. */
    public static boolean has(net.minecraft.entity.player.PlayerEntity player) {
        try {
            byte parts = player.getDataTracker().get(dev.overvisuals.mixin.PlayerEntityAccessor.overvisuals$modelParts());
            if ((parts & MARK) != 0) return true;
        } catch (Exception ignored) {
        }
        return has(player.getUuid());
    }
}
