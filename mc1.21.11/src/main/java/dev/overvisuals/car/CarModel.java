package dev.overvisuals.car;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Модель машины из файла .carmesh (gzip): габариты, колёса, руль, место водителя, текстуры и группы треугольников.
 * Части: 0 - кузов, 1..4 - колёса (вершины вокруг центра колеса), 5 - руль.
 * Виды групп: 0 - цвет, 1 - краска кузова, 2 - текстура, 3 - текстура под краску, 4 - стекло, 5 - хром, 6 - фонари (светятся).
 */
public final class CarModel {
    public static final int BODY = 0, STEERING = 5;
    public static final int COLOR = 0, PAINT = 1, TEXTURE = 2, LIVERY = 3, GLASS = 4, CHROME = 5, LIGHT = 6;

    public static final class Group {
        public int part, kind, color;
        public Identifier texture;
        public boolean alpha;
        /** Вершины: x, y, z, nx, ny, nz, u, v. */
        public float[] verts;
        public int[] tris;
    }

    public float length, width, height, wheelbase, wheelRadius;
    public final float[][] wheels = new float[4][3];
    public boolean separateWheels;
    public final float[] steering = new float[3], seat = new float[3];
    public float steeringTilt;
    public boolean centerSeat;
    public final List<Group> groups = new ArrayList<>();

    private static final Map<String, CarModel> CACHE = new HashMap<>();
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    public static final Identifier WHITE = Identifier.of("overvisuals", "vehicles/white");

    public static CarModel get(String id) {
        if (CACHE.containsKey(id)) return CACHE.get(id);
        CarModel m = null;
        try {
            m = load(id);
        } catch (Exception e) {
            System.err.println("[Over Visuals] Машина " + id + " не загрузилась: " + e);
        }
        CACHE.put(id, m);
        return m;
    }

    private static CarModel load(String id) throws Exception {
        byte[] raw;
        try (InputStream in = CarModel.class.getResourceAsStream("/assets/overvisuals/vehicles/" + id + ".carmesh")) {
            if (in == null) throw new java.io.FileNotFoundException(id);
            raw = new GZIPInputStream(in).readAllBytes();
        }
        ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt() != 0x43415231) throw new IllegalStateException("не carmesh");
        CarModel m = new CarModel();
        m.length = b.getFloat();
        m.width = b.getFloat();
        m.height = b.getFloat();
        m.wheelbase = b.getFloat();
        m.wheelRadius = b.getFloat();
        b.getFloat();
        float any = 0;
        for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) {
            m.wheels[i][k] = b.getFloat();
            any += Math.abs(m.wheels[i][k]);
        }
        m.separateWheels = any > 0.01f;
        m.centerSeat = b.get() != 0;
        for (int k = 0; k < 3; k++) m.steering[k] = b.getFloat();
        m.steeringTilt = b.getFloat();
        for (int k = 0; k < 3; k++) m.seat[k] = b.getFloat();
        int nt = b.get() & 0xFF;
        Identifier[] tex = new Identifier[nt];
        boolean[] alpha = new boolean[nt];
        for (int i = 0; i < nt; i++) {
            byte[] s = new byte[b.getShort() & 0xFFFF];
            b.get(s);
            String path = new String(s, java.nio.charset.StandardCharsets.UTF_8);
            String name = path.substring(path.lastIndexOf('/') + 1).replace(".png", "");
            tex[i] = texture(name);
            alpha[i] = name.endsWith("#a") || ALPHA.getOrDefault(name, false);
        }
        int ng = b.getShort() & 0xFFFF;
        for (int g = 0; g < ng; g++) {
            Group gr = new Group();
            gr.part = b.get() & 0xFF;
            gr.kind = b.get() & 0xFF;
            int t = b.getShort();
            int r = b.get() & 0xFF, gg = b.get() & 0xFF, bb = b.get() & 0xFF, a = b.get() & 0xFF;
            gr.color = a << 24 | r << 16 | gg << 8 | bb;
            int nv = b.getInt(), ntri = b.getInt();
            gr.verts = new float[nv * 8];
            for (int i = 0; i < gr.verts.length; i++) gr.verts[i] = b.getFloat();
            gr.tris = new int[ntri * 3];
            for (int i = 0; i < gr.tris.length; i++) gr.tris[i] = b.getInt();
            gr.texture = t >= 0 && t < nt ? tex[t] : WHITE;
            gr.alpha = t >= 0 && t < nt && alpha[t];
            if (t < 0 || t >= nt) texture(null);
            m.groups.add(gr);
        }
        return m;
    }

    private static final Map<String, Boolean> ALPHA = new HashMap<>();

    /** Текстура машины: из vehicles/tex (JPG без прозрачности или PNG с ней). null - белая. */
    private static Identifier texture(String name) {
        String key = name == null ? "" : name;
        Identifier known = TEXTURES.get(key);
        if (known != null) return known;
        Identifier id = name == null ? WHITE : Identifier.of("overvisuals", "vehicles/" + name);
        try {
            NativeImage img;
            if (name == null) {
                img = new NativeImage(4, 4, false);
                for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) img.setColorArgb(x, y, 0xFFFFFFFF);
            } else {
                byte[] png = read("/assets/overvisuals/vehicles/tex/" + name + ".png");
                if (png != null) {
                    img = NativeImage.read(new ByteArrayInputStream(png));
                    ALPHA.put(name, true);
                } else {
                    byte[] jpg = read("/assets/overvisuals/vehicles/tex/" + name + ".jpg");
                    if (jpg == null) return WHITE;
                    BufferedImage bi = ImageIO.read(new ByteArrayInputStream(jpg));
                    img = new NativeImage(bi.getWidth(), bi.getHeight(), false);
                    for (int y = 0; y < bi.getHeight(); y++)
                        for (int x = 0; x < bi.getWidth(); x++) img.setColorArgb(x, y, 0xFF000000 | bi.getRGB(x, y));
                }
            }
            NativeImageBackedTexture t = dev.overvisuals.Compat.texture(img);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, t);
        } catch (Exception e) {
            System.err.println("[Over Visuals] Текстура машины " + name + ": " + e);
            id = WHITE;
        }
        TEXTURES.put(key, id);
        return id;
    }

    private static byte[] read(String path) throws java.io.IOException {
        try (InputStream in = CarModel.class.getResourceAsStream(path)) {
            return in == null ? null : in.readAllBytes();
        }
    }

    /** Список машин (vehicles/index.json): id, название, цвет с завода. */
    public record Info(String id, String name, String rarity, int color, String desc) {}

    public static final List<Info> ALL = new ArrayList<>();

    static {
        try (InputStream in = CarModel.class.getResourceAsStream("/assets/overvisuals/vehicles/index.json")) {
            Object root = dev.overvisuals.model.MiniJson.parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            for (Object o : dev.overvisuals.model.MiniJson.arr(root)) {
                Map<String, Object> m = dev.overvisuals.model.MiniJson.obj(o);
                String hex = dev.overvisuals.model.MiniJson.str(m.get("color"), "#CCCCCC").replace("#", "");
                int color;
                try {
                    color = 0xFF000000 | Integer.parseInt(hex, 16);
                } catch (NumberFormatException e) {
                    color = 0xFFCCCCCC;
                }
                ALL.add(new Info(dev.overvisuals.model.MiniJson.str(m.get("id"), ""), dev.overvisuals.model.MiniJson.str(m.get("name"), "?"),
                        dev.overvisuals.model.MiniJson.str(m.get("rarity"), ""), color, dev.overvisuals.model.MiniJson.str(m.get("desc"), "")));
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Список машин не загружен: " + e);
        }
    }

    public static String[] names() {
        String[] out = new String[Math.max(1, ALL.size())];
        if (ALL.isEmpty()) out[0] = "Нет машин";
        for (int i = 0; i < ALL.size(); i++) out[i] = ALL.get(i).name();
        return out;
    }
}
