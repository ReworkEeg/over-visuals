package dev.overvisuals.core;

import dev.overvisuals.ui.Draw;
import dev.overvisuals.ui.Fonts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LoadState;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.Bit32Lib;
import org.luaj.vm2.lib.DebugLib;
import org.luaj.vm2.lib.OneArgFunction;
import org.luaj.vm2.lib.PackageLib;
import org.luaj.vm2.lib.StringLib;
import org.luaj.vm2.lib.TableLib;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.ZeroArgFunction;
import org.luaj.vm2.lib.jse.JseBaseLib;
import org.luaj.vm2.lib.jse.JseMathLib;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Вкладка «Скрипты»: свои функции игрока на языке Lua.
 * Каждый файл .lua из папки config/overvisuals/scripts - отдельная функция в меню.
 * В скрипте доступны таблицы player, world, client, hud и события onEnable/onDisable/onTick/onRender.
 * Нет доступа к файлам, системе и Java: только безопасные библиотеки (string, table, math, bit32).
 */
public final class Scripts {
    public static final String DESC = "Данная функция является добавленной игроком";
    private static final long BUDGET_NS = 20_000_000L; // 20 мс на один вызов, иначе скрипт останавливается

    public static final class Script {
        public final Module module;
        final Path file;
        Globals g;
        public String error;
        boolean wasOn;

        Script(Path file, String name) {
            this.file = file;
            this.module = new Module("script_" + file.getFileName().toString().toLowerCase(Locale.ROOT), name, false);
        }
    }

    private static final List<Script> LIST = new ArrayList<>();
    private static boolean loaded;
    private static long deadline;
    // для hud.* во время onRender
    private static DrawContext ctx;
    private static float scale = 1;

    private Scripts() { }

    public static Path folder() { return FabricLoader.getInstance().getConfigDir().resolve("overvisuals").resolve("scripts"); }

    private static Path enabledFile() { return folder().resolve(".enabled"); }

    public static List<Script> all() {
        if (!loaded) reload();
        return LIST;
    }

    public static Script of(Module m) {
        for (Script s : all()) if (s.module == m) return s;
        return null;
    }

    public static boolean is(Module m) { return m != null && m.id.startsWith("script_"); }

    // ================= файлы =================
    public static void reload() {
        loaded = true;
        for (Script s : LIST) if (s.module.enabled) call(s, "onDisable");
        LIST.clear();
        try {
            Path dir = folder();
            boolean fresh = !Files.isDirectory(dir);
            Files.createDirectories(dir);
            if (fresh) Files.writeString(dir.resolve("clock.lua"), EXAMPLE, StandardCharsets.UTF_8);
            Set<String> on = new HashSet<>();
            if (Files.exists(enabledFile())) on.addAll(Files.readAllLines(enabledFile(), StandardCharsets.UTF_8));
            List<Path> files;
            try (Stream<Path> st = Files.list(dir)) {
                files = st.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".lua")).sorted().toList();
            }
            for (Path p : files) {
                String src = Files.readString(p, StandardCharsets.UTF_8);
                String name = p.getFileName().toString().replaceAll("(?i)\\.lua$", "");
                for (String line : src.split("\n", 6)) {
                    line = line.trim();
                    if (line.toLowerCase(Locale.ROOT).startsWith("-- name:")) name = line.substring(8).trim();
                }
                Script s = new Script(p, name.isEmpty() ? p.getFileName().toString() : name);
                compile(s, src);
                if (on.contains(s.module.id) && s.error == null) {
                    s.module.enabled = true;
                    s.wasOn = true;
                    call(s, "onEnable");
                }
                LIST.add(s);
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Скрипты не загрузились: " + e);
        }
    }

    public static void saveEnabled() {
        try {
            Files.createDirectories(folder());
            List<String> ids = new ArrayList<>();
            for (Script s : LIST) if (s.module.enabled) ids.add(s.module.id);
            Files.write(enabledFile(), ids, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    /** Новый скрипт из строки ввода во вкладке: создаёт файл с шаблоном и открывает папку. */
    public static String create(String name) {
        if (name.isBlank()) return null;
        // имя файла только латиницей: на некоторых системах кириллица в путях ломается; само название - в строке "-- name:"
        String clean = name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_").replaceAll("^_+|_+$", "");
        if (clean.isEmpty()) clean = "script";
        try {
            Files.createDirectories(folder());
            Path p = folder().resolve(clean + ".lua");
            int n = 2;
            while (Files.exists(p)) p = folder().resolve(clean + "_" + n++ + ".lua");
            Files.writeString(p, TEMPLATE.replace("%NAME%", name.trim()), StandardCharsets.UTF_8);
            reload();
            openFolder();
            return p.getFileName().toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static void openFolder() {
        try {
            Files.createDirectories(folder());
            net.minecraft.util.Util.getOperatingSystem().open(folder().toFile());
        } catch (Exception ignored) {
        }
    }

    // ================= Lua =================
    private static void compile(Script s, String src) {
        try {
            Globals g = new Globals();
            g.load(new JseBaseLib());
            g.load(new PackageLib());
            g.load(new Bit32Lib());
            g.load(new TableLib());
            g.load(new StringLib());
            g.load(new JseMathLib());
            g.load(new DebugLib());
            LoadState.install(g);
            LuaC.install(g);
            // защита от зависаний: хук на каждые 1000 инструкций проверяет время
            LuaValue sethook = g.get("debug").get("sethook");
            sethook.call(new ZeroArgFunction() {
                @Override
                public LuaValue call() {
                    if (System.nanoTime() > deadline) throw new LuaError("скрипт работает слишком долго (бесконечный цикл?)");
                    return NIL;
                }
            }, LuaValue.valueOf(""), LuaValue.valueOf(1000));
            // никаких файлов, модулей и отладки из скрипта
            for (String k : new String[]{"debug", "dofile", "loadfile", "require", "package", "collectgarbage"}) g.set(k, LuaValue.NIL);
            api(g, s);
            s.g = g;
            deadline = System.nanoTime() + BUDGET_NS * 5;
            g.load(src, "@" + s.file.getFileName()).call();
            s.error = null;
        } catch (Throwable t) {
            s.error = message(t);
        }
    }

    private static String message(Throwable t) {
        String m = t instanceof LuaError le ? le.getMessage() : t.toString();
        if (m == null) m = t.getClass().getSimpleName();
        return m.replace('\n', ' ');
    }

    private static void call(Script s, String fn) {
        if (s.g == null || s.error != null) return;
        LuaValue f = s.g.get(fn);
        if (!f.isfunction()) return;
        try {
            deadline = System.nanoTime() + BUDGET_NS;
            f.call();
        } catch (Throwable t) {
            s.error = message(t);
            s.module.enabled = false;
            s.wasOn = false;
            saveEnabled();
        }
    }

    // ================= события =================
    public static void tick() {
        if (!loaded) return;
        for (Script s : LIST) {
            if (s.module.enabled != s.wasOn) {
                s.wasOn = s.module.enabled;
                if (s.module.enabled && s.error != null) {
                    // после ошибки - перечитываем файл, вдруг игрок уже исправил
                    try {
                        compile(s, Files.readString(s.file, StandardCharsets.UTF_8));
                    } catch (Exception ignored) {
                    }
                    if (s.error != null) {
                        s.module.enabled = s.wasOn = false;
                        continue;
                    }
                }
                call(s, s.module.enabled ? "onEnable" : "onDisable");
                saveEnabled();
            }
            if (s.module.enabled && MinecraftClient.getInstance().player != null) call(s, "onTick");
        }
    }

    public static void render(DrawContext c) {
        if (!loaded) return;
        boolean any = false;
        for (Script s : LIST) any |= s.module.enabled;
        if (!any) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        ctx = c;
        scale = (float) mc.getWindow().getScaleFactor();
        Draw.begin(c);
        try {
            for (Script s : LIST) if (s.module.enabled) call(s, "onRender");
        } finally {
            Draw.end(c);
            ctx = null;
        }
    }

    // ================= API для скрипта =================
    private interface F0 { LuaValue get(); }

    private static LuaFunction fn(F0 f) {
        return new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                try {
                    return f.get();
                } catch (LuaError e) {
                    throw e;
                } catch (Throwable t) {
                    return NIL;
                }
            }
        };
    }

    private static ClientPlayerEntity pl() { return MinecraftClient.getInstance().player; }

    private static void api(Globals g, Script s) {
        MinecraftClient mc = MinecraftClient.getInstance();
        LuaTable player = new LuaTable();
        player.set("name", fn(() -> LuaValue.valueOf(mc.getSession().getUsername())));
        player.set("x", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getX())));
        player.set("y", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getY())));
        player.set("z", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getZ())));
        player.set("yaw", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getYaw())));
        player.set("pitch", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getPitch())));
        player.set("health", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getHealth())));
        player.set("maxHealth", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getMaxHealth())));
        player.set("food", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getHungerManager().getFoodLevel())));
        player.set("armor", fn(() -> pl() == null ? LuaValue.NIL : LuaValue.valueOf(pl().getArmor())));
        player.set("onGround", fn(() -> LuaValue.valueOf(pl() != null && pl().isOnGround())));
        player.set("sprinting", fn(() -> LuaValue.valueOf(pl() != null && pl().isSprinting())));
        player.set("sneaking", fn(() -> LuaValue.valueOf(pl() != null && pl().isSneaking())));
        player.set("speed", fn(() -> {
            if (pl() == null) return LuaValue.NIL;
            var v = pl().getVelocity();
            return LuaValue.valueOf(Math.sqrt(v.x * v.x + v.z * v.z) * 20);
        }));
        g.set("player", player);

        LuaTable world = new LuaTable();
        world.set("time", fn(() -> mc.world == null ? LuaValue.NIL : LuaValue.valueOf(mc.world.getTimeOfDay() % 24000L)));
        world.set("day", fn(() -> mc.world == null ? LuaValue.NIL : LuaValue.valueOf(mc.world.getTimeOfDay() / 24000L)));
        world.set("raining", fn(() -> LuaValue.valueOf(mc.world != null && mc.world.isRaining())));
        world.set("dimension", fn(() -> mc.world == null ? LuaValue.NIL : LuaValue.valueOf(mc.world.getRegistryKey().getValue().getPath())));
        world.set("players", fn(() -> mc.world == null ? LuaValue.NIL : LuaValue.valueOf(mc.world.getPlayers().size())));
        g.set("world", world);

        LuaTable client = new LuaTable();
        client.set("fps", fn(() -> LuaValue.valueOf(mc.getCurrentFps())));
        client.set("millis", fn(() -> LuaValue.valueOf((double) System.currentTimeMillis())));
        client.set("clock", fn(() -> LuaValue.valueOf(java.time.LocalTime.now().withNano(0).toString())));
        client.set("width", fn(() -> LuaValue.valueOf(mc.getWindow().getScaledWidth())));
        client.set("height", fn(() -> LuaValue.valueOf(mc.getWindow().getScaledHeight())));
        client.set("key", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue code) { return LuaValue.valueOf(dev.overvisuals.Compat.keyDown(code.checkint())); }
        });
        client.set("chat", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue msg) {
                if (mc.inGameHud != null) mc.inGameHud.getChatHud().addMessage(Text.literal("[" + s.module.name + "] " + msg.tojstring()));
                return NIL;
            }
        });
        g.set("client", client);

        // hud.* - рисование в onRender; координаты в единицах интерфейса, цвет 0xAARRGGBB
        LuaTable hud = new LuaTable();
        hud.set("text", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs a) {
                if (ctx == null) return NONE;
                float size = (float) a.optdouble(5, 9);
                Draw.text(ctx, Fonts.get(Math.round(size * scale)), a.checkjstring(1), (float) a.checkdouble(2) * scale, (float) a.checkdouble(3) * scale, color(a.arg(4)));
                return NONE;
            }
        });
        hud.set("rect", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs a) {
                if (ctx == null) return NONE;
                float w = (float) a.checkdouble(3) * scale, h = (float) a.checkdouble(4) * scale;
                float r = Math.min((float) a.optdouble(6, 0) * scale, Math.min(w, h) / 2f);
                Draw.round(ctx, (float) a.checkdouble(1) * scale, (float) a.checkdouble(2) * scale, w, h, r, color(a.arg(5)));
                return NONE;
            }
        });
        hud.set("width", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs a) {
                float size = (float) a.optdouble(2, 9);
                float sc = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
                return LuaValue.valueOf(Fonts.get(Math.round(size * sc)).width(a.checkjstring(1)) / sc);
            }
        });
        g.set("hud", hud);
    }

    private static int color(LuaValue v) {
        if (v.isnil()) return 0xFFFFFFFF;
        long c = (long) v.checkdouble();
        int i = (int) c;
        return (i >>> 24) == 0 ? i | 0xFF000000 : i;
    }

    // ================= шаблоны =================
    private static final String TEMPLATE = """
            -- name: %NAME%
            -- Язык: Lua. Файл лежит в config/overvisuals/scripts - после правки нажмите «Обновить» во вкладке «Скрипты».
            --
            -- События (все необязательные):
            --   onEnable()  - функцию включили        onDisable() - выключили
            --   onTick()    - 20 раз в секунду         onRender()  - каждый кадр, тут можно рисовать
            --
            -- player: name() x() y() z() yaw() pitch() health() maxHealth() food() armor()
            --         onGround() sprinting() sneaking() speed()   (скорость в блоках/сек)
            -- world:  time() day() raining() dimension() players()
            -- client: fps() millis() clock() width() height() key(код) chat("текст")
            -- hud:    text("текст", x, y, цвет, размер)   rect(x, y, ш, в, цвет, скругление)   width("текст", размер)
            -- Цвет пишется как 0xAARRGGBB, например 0xFFFFFFFF - белый, 0x80000000 - полупрозрачный чёрный.

            function onEnable()
              client.chat("включено")
            end

            function onRender()
              local t = "Скорость: " .. string.format("%.1f", player.speed() or 0)
              local w = hud.width(t, 9) + 12
              hud.rect(6, 40, w, 16, 0xC0101014, 8)
              hud.text(t, 12, 43, 0xFFFFFFFF, 9)
            end
            """;

    private static final String EXAMPLE = """
            -- name: Часы
            -- Пример скрипта на Lua: часы в правом нижнем углу.
            function onRender()
              local t = client.clock()
              local w = hud.width(t, 10) + 16
              local x, y = client.width() - w - 6, client.height() - 22
              hud.rect(x, y, w, 16, 0xC0101014, 8)
              hud.text(t, x + 8, y + 3, 0xFFFFFFFF, 10)
            end
            """;
}
