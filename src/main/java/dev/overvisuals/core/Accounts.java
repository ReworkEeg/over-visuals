package dev.overvisuals.core;

import dev.overvisuals.mixin.SessionAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;
import net.minecraft.util.Uuids;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Офлайн-ники (одиночная игра и серверы без проверки лицензии). Пароли и токены не хранятся. */
public final class Accounts {
    private static final List<String> NAMES = new ArrayList<>();
    private static Session original;
    private static boolean loaded;

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("overvisuals_accounts.txt"); }

    public static List<String> names() {
        if (!loaded) {
            loaded = true;
            try {
                if (Files.exists(path())) {
                    for (String n : Files.readAllLines(path(), StandardCharsets.UTF_8)) if (valid(n)) NAMES.add(n);
                }
            } catch (Exception e) {
                System.err.println("[Over Visuals] Не удалось прочитать аккаунты: " + e);
            }
        }
        return NAMES;
    }

    public static boolean valid(String name) {
        return name.matches("[A-Za-z0-9_]{3,16}");
    }

    public static void add(String name) {
        if (!valid(name) || names().contains(name) || names().size() >= 8) return;
        names().add(name);
        save();
    }

    public static void remove(String name) {
        names().remove(name);
        save();
    }

    private static void save() {
        try {
            Files.write(path(), NAMES, StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось сохранить аккаунты: " + e);
        }
    }

    public static void use(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (original == null) original = mc.getSession();
        ((SessionAccessor) mc).overvisuals$setSession(new Session(name, Uuids.getOfflinePlayerUuid(name), "0",
                Optional.empty(), Optional.empty(), Session.AccountType.byName("legacy")));
    }

    private static boolean launcherChecked;

    /** Ник из лаунчера Over Visuals (config/overvisuals_launcher.txt), применяется один раз при запуске. */
    public static void fromLauncher() {
        if (launcherChecked) return;
        launcherChecked = true;
        try {
            Path file = FabricLoader.getInstance().getConfigDir().resolve("overvisuals_launcher.txt");
            if (!Files.exists(file)) return;
            // первая строка - ник, дальше "uid=..." от входа в лаунчер
            String[] lines = Files.readString(file, StandardCharsets.UTF_8).split("\\R");
            String name = lines[0].trim();
            for (String l : lines) if (l.startsWith("uid=") && l.substring(4).trim().matches("\\d{1,9}"))
                System.setProperty("ov.uid", l.substring(4).trim());
            if (valid(name)) {
                use(name);
                if (!names().contains(name)) add(name);
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось прочитать ник из лаунчера: " + e);
        }
    }

    public static void restore() {
        if (original != null) ((SessionAccessor) MinecraftClient.getInstance()).overvisuals$setSession(original);
    }
}
