package dev.overvisuals.model;

import dev.overvisuals.visual.Mesh;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Свои модели из Blockbench (.bbmodel) из папки игры overvisuals/models.
 * Файлы не входят в мод: вы кладёте их сами, мод их только показывает у вас.
 */
public final class BBRender {
    public static final List<Path> FILES = new ArrayList<>();
    private static final Map<Path, Loaded> CACHE = new HashMap<>();
    private static final List<Quad> QUEUE = new ArrayList<>();

    /** alpha[i] - прозрачность пикселей текстуры i (null, если текстура непрозрачная или не прочиталась). */
    /** rgb[i] - все пиксели текстуры i в ARGB (для цвета искр New Anims), pixSize[i] - её ширина и высота. */
    public record Loaded(BBModel model, Identifier[] textures, int[][] alpha, int[][] size, int[][] rgb, int[][] pixSize) {
        public Loaded(BBModel model, Identifier[] textures) {
            this(model, textures, new int[textures.length][], new int[textures.length][], new int[textures.length][], new int[textures.length][]);
        }

        /** Цвет текстуры в точке (u, v от 0 до 1), ARGB; 0 - если неизвестен. */
        public int pixel(int t, float u, float v) {
            int i = Math.min(t, textures.length - 1);
            if (i < 0 || rgb == null || i >= rgb.length || rgb[i] == null) return 0;
            int w = pixSize[i][0], h = pixSize[i][1];
            int x = Math.max(0, Math.min(w - 1, (int) (u * w))), y = Math.max(0, Math.min(h - 1, (int) (v * h)));
            return rgb[i][y * w + x];
        }
    }

    /** Получает кусочки модели в текущем кадре: центр грани в мире и цвет её текстуры (ARGB). */
    public interface Emitter {
        void piece(double x, double y, double z, int argb);
    }

    private record Quad(float[] xyz, float[] uv, float nx, float ny, float nz, Identifier texture, int light, boolean translucent, int color) {
        /** Вершины идут против нормали: 1.21.11 по обходу решает, какая сторона грани освещена. */
        boolean back() {
            float ax = xyz[3] - xyz[0], ay = xyz[4] - xyz[1], az = xyz[5] - xyz[2], bx = xyz[6] - xyz[3], by = xyz[7] - xyz[4], bz = xyz[8] - xyz[5];
            return (ay * bz - az * by) * nx + (az * bx - ax * bz) * ny + (ax * by - ay * bx) * nz < 0;
        }
    }

    /** Встроенная модель мода: пингвин (идёт последним в списке). */
    public static final String PENGUIN = "Пингвин";

    /** Модели, которые вы попросили убрать: не подключаются и удаляются из папки моделей. */
    private static boolean removed(String name) {
        String n = name.toLowerCase();
        return n.contains("eagle") || n.contains("brad");
    }

    /** Понятное имя в меню. */
    private static String pretty(String n) {
        if (n.toLowerCase().contains("tung")) return "Tung Sahur";
        return n.replace('_', ' ');
    }

    public static boolean isPenguin(int index) { return index == FILES.size(); }

    public static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("overvisuals").resolve("models");
    }

    /**
     * Сам подхватывает модели, которые вы скачали: .bbmodel и zip-архивы аватаров Figura
     * из папок "Загрузки" и "Рабочий стол". Файлы копируются только к вам в папку моделей игры.
     */
    private static void autoImport() {
        Path home = Path.of(System.getProperty("user.home"));
        for (Path dir : List.of(home.resolve("Downloads"), home.resolve("Desktop"), home.resolve("OneDrive").resolve("Desktop"))) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> s = Files.list(dir)) {
                for (Path f : (Iterable<Path>) s::iterator) {
                    String n = f.getFileName().toString();
                    String low = n.toLowerCase();
                    if (!Files.isRegularFile(f) || Files.size(f) > 30_000_000 || removed(n)) continue;
                    if (low.endsWith(".bbmodel")) {
                        Path to = folder().resolve(n);
                        if (!Files.exists(to)) Files.copy(f, to);
                    } else if (low.endsWith(".zip")) {
                        importZip(f, n.substring(0, n.length() - 4));
                    }
                }
            } catch (Exception e) {
                System.err.println("[Over Visuals] Не удалось проверить " + dir + ": " + e);
            }
        }
    }

    /** Из архива аватара Figura (есть avatar.json и .bbmodel) достаёт модели в свою папку. */
    private static void importZip(Path zip, String name) {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(zip.toFile())) {
            boolean avatar = false;
            List<java.util.zip.ZipEntry> models = new ArrayList<>();
            for (var en = z.entries(); en.hasMoreElements(); ) {
                java.util.zip.ZipEntry e = en.nextElement();
                String low = e.getName().toLowerCase();
                if (low.endsWith("avatar.json")) avatar = true;
                if (low.endsWith(".bbmodel") && !e.isDirectory()) models.add(e);
            }
            if (!avatar || models.isEmpty()) return;
            Path target = folder().resolve(name.replaceAll("[^A-Za-z0-9_\\-а-яА-ЯёЁ ]", "_"));
            for (java.util.zip.ZipEntry e : models) {
                String file = Path.of(e.getName()).getFileName().toString();
                Path to = target.resolve(file);
                if (Files.exists(to)) continue;
                Files.createDirectories(target);
                try (var in = z.getInputStream(e)) { Files.copy(in, to); }
                System.out.println("[Over Visuals] Добавлена модель " + to);
            }
        } catch (Exception e) {
            // не архив аватара или файл занят - пропускаем
        }
    }

    /** Список моделей для меню: все .bbmodel (в том числе внутри папок аватаров). */
    public static String[] names() {
        List<String> out = new ArrayList<>();
        FILES.clear();
        try {
            Files.createDirectories(folder());
            autoImport();
            // убранные модели (орёл) удаляются из папки моделей
            try (Stream<Path> s = Files.walk(folder(), 3)) {
                for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    if (!p.equals(folder()) && removed(folder().relativize(p).toString())) Files.deleteIfExists(p);
                }
            }
            try (Stream<Path> s = Files.walk(folder(), 3)) {
                s.filter(p -> p.toString().toLowerCase().endsWith(".bbmodel")).sorted().forEach(p -> {
                    FILES.add(p);
                    String n = p.getFileName().toString();
                    n = n.substring(0, n.length() - ".bbmodel".length());
                    if (n.equalsIgnoreCase("model") && p.getParent() != null && !p.getParent().equals(folder())) {
                        n = p.getParent().getFileName().toString();
                    }
                    out.add(pretty(n));
                });
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось прочитать папку моделей: " + e);
        }
        out.add(PENGUIN);
        return out.toArray(new String[0]);
    }

    public static Path file(int index) {
        return index >= 0 && index < FILES.size() ? FILES.get(index) : null;
    }

    /** Загружает модель один раз и регистрирует её текстуры. */
    public static Loaded get(Path path) {
        if (path == null) return null;
        if (CACHE.containsKey(path)) return CACHE.get(path);
        Loaded loaded = null;
        try {
            loaded = load(Integer.toHexString(path.toString().hashCode()), path.getFileName().toString(),
                    Files.readString(path, StandardCharsets.UTF_8));
        } catch (Exception e) {
            System.err.println("[Over Visuals] Не удалось загрузить модель " + path + ": " + e);
        }
        CACHE.put(path, loaded);
        return loaded;
    }

    /** Освобождает текстуры модели (для каталога косметики, где модели меняются часто). */
    public static void release(Loaded l) {
        if (l == null) return;
        for (Identifier id : l.textures())
            if (id != null && id.getPath().startsWith("bbmodel/")) MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
    }

    /** Разбирает модель из текста и регистрирует текстуры под ключом key. */
    public static Loaded load(String key, String name, String json) throws Exception {
        Loaded loaded;
        {
            BBModel m = new BBModel(name, json);
            Identifier[] ids = new Identifier[Math.max(1, m.textures.size())];
            for (int i = 0; i < m.textures.size(); i++) {
                ids[i] = Identifier.of("overvisuals", "bbmodel/" + key + "/" + i);
                NativeImage img = NativeImage.read(m.textures.get(i));
                MinecraftClient.getInstance().getTextureManager().registerTexture(ids[i], dev.overvisuals.Compat.texture(img));
            }
            if (m.textures.isEmpty()) ids[0] = Identifier.of("overvisuals", "textures/missing.png");
            int[][] alpha = new int[ids.length][], size = new int[ids.length][], rgb = new int[ids.length][], pixSize = new int[ids.length][];
            for (int i = 0; i < m.textures.size(); i++) {
                try { // полупрозрачные пиксели (стекло, призраки, свечение) рисуются отдельным слоем
                    java.awt.image.BufferedImage bi = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(m.textures.get(i)));
                    if (bi == null) continue;
                    int w = bi.getWidth(), h = bi.getHeight();
                    rgb[i] = bi.getRGB(0, 0, w, h, null, 0, w);
                    pixSize[i] = new int[]{w, h};
                    if (!bi.getColorModel().hasAlpha()) continue;
                    int[] a = new int[w * h];
                    boolean any = false;
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                        a[y * w + x] = rgb[i][y * w + x] >>> 24;
                        if (a[y * w + x] > 8 && a[y * w + x] < 245) any = true;
                    }
                    if (any) {
                        alpha[i] = a;
                        size[i] = new int[]{w, h};
                    }
                } catch (Throwable ignored) {
                    // нет AWT - просто рисуем непрозрачным
                }
            }
            loaded = new Loaded(m, ids, alpha, size, rgb, pixSize);
        }
        return loaded;
    }

    /**
     * Рисует модель сразу (без очереди) матрицей world (пиксели Blockbench -> координаты буфера).
     * Сначала непрозрачные грани, потом полупрозрачные.
     */
    public static void emit(Loaded l, Matrix4f world, List<BBModel.Play> plays, VertexConsumerProvider vcp, int light, int color,
                            BBModel.Anchor anchor) {
        if (l == null) return;
        boolean faded = (color >>> 24) < 250;
        List<Quad> solid = new ArrayList<>(), clear = new ArrayList<>();
        l.model().build(world, plays == null ? List.of() : plays, (xyz, uv, nx, ny, nz, t) -> {
            boolean tr = faded || translucent(l, t, uv);
            (tr ? clear : solid).add(new Quad(xyz, uv, nx, ny, nz, l.textures()[Math.min(t, l.textures().length - 1)], light, tr, color));
        }, anchor);
        for (List<Quad> list : List.of(solid, clear)) {
            Identifier last = null;
            VertexConsumer vc = null;
            for (Quad q : list) {
                if (q.texture() != last || vc == null) {
                    last = q.texture();
                    vc = vcp.getBuffer(q.translucent() ? net.minecraft.client.render.RenderLayers.entityTranslucent(last) : net.minecraft.client.render.RenderLayers.entityCutoutNoCull(last));
                }
                boolean back = q.back();
                for (int c = 0; c < 4; c++) {
                    int v = back ? 3 - c : c;
                    vc.vertex(q.xyz()[v * 3], q.xyz()[v * 3 + 1], q.xyz()[v * 3 + 2]).color(q.color())
                            .texture(q.uv()[v * 2], q.uv()[v * 2 + 1]).overlay(OverlayTexture.DEFAULT_UV).light(q.light())
                            .normal(q.nx(), q.ny(), q.nz());
                }
            }
        }
    }

    /**
     * Ставит модель в мир: ступни в pos, лицом по yaw (градусы, как у игрока), scale - 1 = как в Blockbench
     * (16 пикселей = 1 блок).
     */
    public static void draw(Loaded l, Vec3d pos, float yawDegrees, double scale, List<BBModel.Play> plays, int light) {
        draw(l, pos, yawDegrees, scale, plays, light, 0xFFFFFFFF, null);
    }

    /**
     * То же с оттенком color (ARGB: альфа меньше 255 - модель полупрозрачная, для плавного появления и исчезновения)
     * и необязательным emitter, которому передаются видимые кусочки модели (для искр и пылинок).
     */
    public static void draw(Loaded l, Vec3d pos, float yawDegrees, double scale, List<BBModel.Play> plays, int light,
                            int color, Emitter emitter) {
        if (l == null || (color >>> 24) < 3) return;
        boolean faded = (color >>> 24) < 250;
        Matrix4f world = new Matrix4f()
                .translate((float) pos.x, (float) pos.y, (float) pos.z)
                .rotateY((float) Math.toRadians(-yawDegrees))
                .rotateY((float) Math.PI) // модели Blockbench смотрят в -Z
                .scale((float) (scale / 16.0));
        l.model().build(world, plays, (xyz, uv, nx, ny, nz, t) -> {
            if (emitter != null && area(xyz) > 1e-5) {
                float u = (uv[0] + uv[2] + uv[4] + uv[6]) / 4, v = (uv[1] + uv[3] + uv[5] + uv[7]) / 4;
                int px = l.pixel(t, u, v);
                if ((px >>> 24) > 40) emitter.piece((xyz[0] + xyz[3] + xyz[6] + xyz[9]) / 4, (xyz[1] + xyz[4] + xyz[7] + xyz[10]) / 4,
                        (xyz[2] + xyz[5] + xyz[8] + xyz[11]) / 4, px);
            }
            QUEUE.add(new Quad(xyz, uv, nx, ny, nz, l.textures()[Math.min(t, l.textures().length - 1)], light,
                    faded || translucent(l, t, uv), color));
        });
    }

    /** Площадь грани (квадрат длины диагоналей) - сжатые в точку кусочки не дают искр. */
    private static float area(float[] q) {
        float dx = q[6] - q[0], dy = q[7] - q[1], dz = q[8] - q[2];
        float ex = q[9] - q[3], ey = q[10] - q[4], ez = q[11] - q[5];
        return Math.min(dx * dx + dy * dy + dz * dz, ex * ex + ey * ey + ez * ez);
    }

    /** Грань полупрозрачная, если пиксель в середине её куска текстуры не до конца непрозрачный. */
    private static boolean translucent(Loaded l, int t, float[] uv) {
        int i = Math.min(t, l.textures().length - 1);
        if (i < 0 || l.alpha() == null || i >= l.alpha().length || l.alpha()[i] == null) return false;
        int w = l.size()[i][0], h = l.size()[i][1];
        float u = (uv[0] + uv[2] + uv[4] + uv[6]) / 4, v = (uv[1] + uv[3] + uv[5] + uv[7]) / 4;
        int x = Math.max(0, Math.min(w - 1, (int) (u * w))), y = Math.max(0, Math.min(h - 1, (int) (v * h)));
        return l.alpha()[i][y * w + x] < 245;
    }

    public static void flush(MatrixStack matrices, VertexConsumerProvider consumers) {
        if (QUEUE.isEmpty()) return;
        Matrix4f m = matrices.peek().getPositionMatrix();
        Vec3d cam = Mesh.camera();
        // сначала непрозрачное, потом полупрозрачное (стекло, призраки, свечение) - чтобы слои не перемешивались
        for (int pass = 0; pass < 2; pass++) for (Quad q : QUEUE) {
            if (q.translucent() != (pass == 1)) continue;
            VertexConsumer vc = consumers.getBuffer(q.translucent() ? net.minecraft.client.render.RenderLayers.entityTranslucent(q.texture())
                    : net.minecraft.client.render.RenderLayers.entityCutoutNoCull(q.texture()));
            boolean back = q.back();
            for (int c = 0; c < 4; c++) {
                int v = back ? 3 - c : c;
                vc.vertex(m, (float) (q.xyz()[v * 3] - cam.x), (float) (q.xyz()[v * 3 + 1] - cam.y), (float) (q.xyz()[v * 3 + 2] - cam.z))
                        .color(q.color()).texture(q.uv()[v * 2], q.uv()[v * 2 + 1])
                        .overlay(OverlayTexture.DEFAULT_UV).light(q.light()).normal(q.nx(), q.ny(), q.nz());
            }
        }
        QUEUE.clear();
    }

    public static void clear() { QUEUE.clear(); }
}
