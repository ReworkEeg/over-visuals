package dev.overvisuals.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class Config {
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("overvisuals.json"); }

    /** Настройки по умолчанию: снимок до загрузки, чтобы конфиг грузился "с чистого листа". */
    private static JsonObject defaults;

    public static void load() {
        if (defaults == null) defaults = toJson();
        try {
            if (!Files.exists(path())) return;
            apply(JsonParser.parseString(Files.readString(path(), StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось прочитать конфиг: " + e);
        }
    }

    private static void apply(JsonObject root) {
            for (Module m : Modules.ALL) {
                if (!root.has(m.id)) continue;
                JsonObject o = root.getAsJsonObject(m.id);
                if (o.has("enabled")) m.enabled = o.get("enabled").getAsBoolean();
                m.key = o.has("#key") ? o.get("#key").getAsInt() : -1;
                for (Setting s : m.settings) {
                    if (!o.has(s.id) || s.type == Setting.Type.BUTTON) continue;
                    // старую насыщенность Target ESP не переносим: значение по умолчанию изменилось
                    if (!root.has("version") && m == Modules.TARGET_ESP && s.id.equals("sat")) continue;
                    // v3: чёрно-белая тема по умолчанию - старый цвет акцента сбрасываем
                    int ver = root.has("version") ? root.get("version").getAsInt() : 0;
                    if (ver < 3 && m == Modules.MENU && (s.id.equals("sat") || s.id.equals("hue"))) continue;
                    // v4: HUD непрозрачный по умолчанию - старую прозрачность элементов сбрасываем
                    if (ver < 4 && m.hud && s.id.equals("alpha")) continue;
                    if (s.type == Setting.Type.TEXT) s.text = o.get(s.id).getAsString();
                    else if (m == Modules.TARGET_HUD && s.id.equals("style") && o.get(s.id).getAsDouble() >= 2) s.set(0); // вид «Голограмма» убран - возвращаем компактный
                    else s.set(o.get(s.id).getAsDouble());
                    if (s.type == Setting.Type.HUE) s.rgb = o.has(s.id + "#rgb") ? o.get(s.id + "#rgb").getAsInt() : s.rgbDef;
                }
            }
    }

    public static void save() {
        try {
            // сначала во временный файл: если игра упадёт во время записи, старые настройки уцелеют
            Path tmp = path().resolveSibling("overvisuals.json.tmp");
            Files.writeString(tmp, toJson().toString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.io.IOException busy) { // файл занят (например, антивирусом) - пишем прямо в него
                Files.copy(tmp, path(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось сохранить конфиг: " + e);
        }
    }

    // ================= свои конфиги (профили) =================
    public static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("overvisuals").resolve("configs");
    }

    /** Название без символов, которые нельзя использовать в имени файла. */
    public static String clean(String name) {
        String n = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|]", "").trim();
        return n.length() > 32 ? n.substring(0, 32) : n;
    }

    /** Список своих конфигов: {название, дата изменения}, новые сверху. */
    public static List<String[]> profiles() {
        List<String[]> out = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        try (var stream = Files.list(folder())) {
            stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(files::add);
        } catch (Exception ignored) {
            return out;
        }
        files.sort((a, b) -> {
            try {
                return Files.getLastModifiedTime(b).compareTo(Files.getLastModifiedTime(a));
            } catch (Exception e) {
                return 0;
            }
        });
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm");
        for (Path p : files) {
            String name = p.getFileName().toString();
            String date = "";
            try {
                date = java.time.LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), java.time.ZoneId.systemDefault()).format(fmt);
            } catch (Exception ignored) {
            }
            out.add(new String[]{name.substring(0, name.length() - 5), date});
        }
        return out;
    }

    /** Сохраняет текущие настройки как конфиг name (перезаписывает, если такой есть). */
    public static boolean saveProfile(String name) {
        String n = clean(name);
        if (n.isEmpty()) return false;
        try {
            Files.createDirectories(folder());
            Files.writeString(folder().resolve(n + ".json"), toJson().toString(), StandardCharsets.UTF_8);
            return true;
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось сохранить конфиг " + n + ": " + e);
            return false;
        }
    }

    /** Загружает конфиг: сначала всё по умолчанию, потом настройки из файла. */
    public static boolean loadProfile(String name) {
        try {
            JsonObject root = JsonParser.parseString(Files.readString(folder().resolve(clean(name) + ".json"), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (defaults != null) apply(defaults);
            apply(root);
            save();
            return true;
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось загрузить конфиг " + name + ": " + e);
            return false;
        }
    }

    public static boolean deleteProfile(String name) {
        try {
            return Files.deleteIfExists(folder().resolve(clean(name) + ".json"));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("version", 4);
        for (Module m : Modules.ALL) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.enabled);
            if (m.key != -1) o.addProperty("#key", m.key); // кнопки мыши хранятся отрицательными числами
            for (Setting s : m.settings) {
                if (s.type == Setting.Type.BUTTON) continue;
                if (s.type == Setting.Type.TEXT) o.addProperty(s.id, s.text);
                else o.addProperty(s.id, s.value);
                if (s.type == Setting.Type.HUE && s.rgb >= 0) o.addProperty(s.id + "#rgb", s.rgb);
            }
            root.add(m.id, o);
        }
        return root;
    }
}
