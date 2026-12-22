package dev.overvisuals.ui;

import dev.overvisuals.mixin.ConnectScreenAccessor;
import dev.overvisuals.mixin.LevelLoadingAccessor;
import dev.overvisuals.mixin.ProgressScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;

/** Что сейчас грузит игра: какой экран открыт, его текст и сколько готово. */
final class LoadInfo {
    private LoadInfo() { }

    /** out: {название, подпись}. Возвращает 0..1, -1 (неизвестно) или NaN - это не экран загрузки. */
    static float read(Screen s, String[] out) {
        if (s instanceof LevelLoadingScreen) {
            out[1] = "Загрузка мира";
            return Math.max(0, Math.min(1, ((LevelLoadingAccessor) s).overvisuals$tracker().getProgressPercentage() / 100f));
        }
        if (s instanceof DownloadingTerrainScreen) {
            boolean portal = ((dev.overvisuals.mixin.DownloadingTerrainAccessor) s).overvisuals$reason() != DownloadingTerrainScreen.WorldEntryReason.OTHER;
            out[1] = portal ? "Проходим через портал" : "Загрузка местности";
            return -1;
        }
        if (s instanceof ConnectScreen) {
            var info = MinecraftClient.getInstance().getCurrentServerEntry();
            out[0] = info == null || info.name == null || info.name.isBlank() ? "Подключение" : info.name;
            var st = ((ConnectScreenAccessor) s).overvisuals$status();
            out[1] = st == null ? "Подключение" : st.getString();
            return -1;
        }
        if (s instanceof ProgressScreen) {
            ProgressScreenAccessor a = (ProgressScreenAccessor) s;
            var text = a.overvisuals$task() != null ? a.overvisuals$task() : a.overvisuals$title();
            out[1] = text == null ? "Загрузка мира" : text.getString();
            return a.overvisuals$progress() > 0 ? Math.min(1, a.overvisuals$progress() / 100f) : -1;
        }
        if (s instanceof MessageScreen || s instanceof ReconfiguringScreen) {
            out[0] = "Over Visuals";
            out[1] = s.getTitle().getString();
            return -1;
        }
        return Float.NaN;
    }
}
