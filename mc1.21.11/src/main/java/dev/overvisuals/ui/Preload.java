package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;
import dev.overvisuals.cos.Cos;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Прогрев при запуске: всё, что раньше догружалось посреди игры и давало рывки (классы, шейдеры, шрифты,
 * надетая косметика, ножи, машина), загружается на экране загрузки. За кадр - один шаг, экран не замирает.
 */
public final class Preload {
    private Preload() { }

    private record Step(String name, Runnable run) { }

    private static List<Step> steps;
    private static int next;
    private static long started;
    /** Экран держится не меньше этого времени после ресурсов игры. */
    private static final long MIN_NANOS = 2_600_000_000L;
    private static boolean done;

    public static boolean done() { return done; }

    public static String label() { return steps == null || next >= steps.size() ? "Готово" : steps.get(next).name; }

    public static float progress() {
        if (done) return 1;
        if (steps == null) return 0;
        return Math.min(next / (float) Math.max(1, steps.size()), (System.nanoTime() - started) / (float) MIN_NANOS);
    }

    /** Один шаг за кадр; true - всё готово. */
    public static boolean advance() {
        if (done) return true;
        if (steps == null) {
            started = System.nanoTime();
            steps = plan();
        }
        long until = System.nanoTime() + 20_000_000L;
        do {
            if (next >= steps.size()) break;
            try {
                steps.get(next).run.run();
            } catch (Throwable t) {
                System.err.println("[Over Visuals] Прогрев «" + steps.get(next).name + "»: " + t);
            }
            next++;
        } while (System.nanoTime() < until);
        if (next >= steps.size() && System.nanoTime() - started >= MIN_NANOS) {
            done = true;
            System.out.println("[Over Visuals] Прогрев: " + steps.size() + " шагов");
        }
        return done;
    }

    private static List<Step> plan() {
        List<Step> out = new ArrayList<>();
        for (int px = 9; px <= 26; px++) {
            int size = px;
            out.add(new Step("Шрифты", () -> Fonts.get(size)));
        }
        for (String c : classes()) out.add(new Step("Модули", () -> warm(c)));
        if (Modules.COSMETICS.enabled) for (Cos.Slot s : Cos.Slot.values())
            out.add(new Step("Косметика", () -> { for (Cos.Entry e : Cos.wornOn(s)) Cos.item(e); }));
        out.add(new Step("Оружие", dev.overvisuals.visual.Weapons::preload));
        if (Modules.KILL_EFFECT.enabled) out.add(new Step("Эффекты", dev.overvisuals.visual.TungModel::preload));
        if (Modules.CAR.enabled) out.add(new Step("Машина", () -> dev.overvisuals.car.Cars.preload()));
        return out;
    }

    /** Классы мода из самого jar: список не нужно поддерживать руками. */
    private static List<String> classes() {
        List<String> out = new ArrayList<>();
        net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("overvisuals").ifPresent(mod -> {
            for (java.nio.file.Path root : mod.getRootPaths()) {
                java.nio.file.Path base = root.resolve("dev/overvisuals");
                if (!java.nio.file.Files.isDirectory(base)) continue;
                try (var files = java.nio.file.Files.walk(base)) {
                    files.map(f -> root.relativize(f).toString().replace('\\', '/')).filter(f -> f.endsWith(".class") && !f.contains("/mixin/")
                                    && !f.contains("/net/") && !f.contains("Browser") && !f.contains("Test11"))
                            .map(f -> f.substring(0, f.length() - 6).replace('/', '.')).sorted().forEach(out::add);
                } catch (java.io.IOException e) {
                    System.err.println("[Over Visuals] Прогрев: " + e);
                }
            }
        });
        return out;
    }

    /** Загружает класс и заранее собирает его шейдеры. */
    private static void warm(String name) {
        try {
            Class<?> c = Class.forName(name, true, Preload.class.getClassLoader());
            for (var f : c.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != com.mojang.blaze3d.pipeline.RenderPipeline.class) continue;
                f.setAccessible(true);
                if (f.get(null) instanceof com.mojang.blaze3d.pipeline.RenderPipeline s) com.mojang.blaze3d.systems.RenderSystem.getDevice().precompilePipeline(s);
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            System.err.println("[Over Visuals] Прогрев " + name + ": " + e);
        }
    }
}
