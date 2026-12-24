package dev.overvisuals.cos;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import dev.overvisuals.core.Setting;
import dev.overvisuals.model.BBModel;
import dev.overvisuals.model.BBRender;
import dev.overvisuals.model.MiniJson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Косметика из наборов Zenith, Community и Figura: каталог (cos/index.json), выбор по слотам,
 * загрузка моделей и отрисовка на игроке. Видна только вам.
 */
public final class Cos {
    public enum Slot {
        HEAD("Голова", "head"), BODY("Одежда", "body"), CAPE("Плащи", "cape"), BACK("Спина и крылья", "back"), ELYTRA("Элитры", "elytra"),
        NECK("Ожерелья", "neck"), WRIST("Часы", "wrist"), CHARACTER("Персонажи", "character"), PET("Питомцы", "pet"),
        WEAPON("Оружие", "weapon_cos"), BOW("Луки", "bow"), PULSE("Косметика Пульса", "pulsecos");
        public final String title, key;

        Slot(String title, String key) {
            this.title = title;
            this.key = key;
        }
    }

    /** Слоты, которые носятся на теле. */
    public static final Slot[] WEARABLE = {Slot.CHARACTER, Slot.HEAD, Slot.BODY, Slot.CAPE, Slot.BACK, Slot.NECK, Slot.WRIST, Slot.PULSE};

    public record Entry(String id, String name, String src, String grp, Slot slot, List<String> files) {
        public String source() {
            return switch (src) {
                case "zenith" -> "Zenith";
                case "figura" -> "Figura";
                default -> "Community";
            };
        }
    }

    /** Служебные слова из имён файлов наборов: авторы, названия паков, коды вариантов. */
    private static final java.util.Set<String> JUNK = java.util.Set.of("frenchkrab", "mc", "blockbench", "models", "skins", "prider",
            "avatars", "nobleskye", "gakuto1112", "hatsplus", "geckolib", "squared", "default", "normal", "bp", "horsses",
            "community", "figura", "zenith", "plushable", "plushables", "model", "variant", "edit", "fixed", "ver");

    /** Понятное название предмета без пометок источника и служебных кодов. */
    static String pretty(String name, String grp) {
        List<String> out = new ArrayList<>();
        String g = grp.toLowerCase(Locale.ROOT);
        for (String t : name.split("[\\s_\\-.]+")) {
            String l = t.toLowerCase(Locale.ROOT);
            if (l.isEmpty() || JUNK.contains(l) || l.equals(g) || l.matches("\\d+|[a-z]{1,2}\\d+[a-z]*|v\\d+")) continue;
            if (!out.isEmpty() && out.get(out.size() - 1).equalsIgnoreCase(l)) continue;
            out.add(l);
        }
        if (name.toLowerCase(Locale.ROOT).startsWith("plushable") && !out.contains("plush")) out.add("plush");
        if (out.isEmpty()) return name;
        String s = String.join(" ", out);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static final List<Entry> ALL = new ArrayList<>();
    public static final Map<String, Entry> BY_ID = new HashMap<>();
    public static final Map<Slot, List<Entry>> BY_SLOT = new EnumMap<>(Slot.class);

    static {
        for (Slot s : Slot.values()) BY_SLOT.put(s, new ArrayList<>());
        try {
            for (Object o : MiniJson.arr(MiniJson.parse(read("index.json")))) {
                Map<String, Object> m = MiniJson.obj(o);
                Slot slot;
                try {
                    slot = Slot.valueOf(MiniJson.str(m.get("slot"), "PET"));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                List<String> files = new ArrayList<>();
                for (Object f : MiniJson.arr(m.get("f"))) files.add((String) f);
                String grp = MiniJson.str(m.get("grp"), "");
                if (slot == Slot.BACK && grp.equals("ep")) slot = Slot.ELYTRA; // модели элитр - отдельная вкладка
                Entry e = new Entry(MiniJson.str(m.get("id"), ""), pretty(MiniJson.str(m.get("n"), "?"), grp), MiniJson.str(m.get("src"), ""),
                        grp, slot, files);
                ALL.add(e);
                BY_ID.put(e.id(), e);
                BY_SLOT.get(slot).add(e);
            }
            // сначала Zenith (свои анимации), потом остальное по алфавиту
            for (Map.Entry<Slot, List<Entry>> en : BY_SLOT.entrySet()) {
                List<Entry> l = en.getValue();
                l.sort(Comparator.comparing((Entry e) -> !e.src().equals("zenith")).thenComparing(e -> e.name().toLowerCase(Locale.ROOT)));
                // одинаковые названия в одном слоте различаем номером
                Map<String, Integer> seen = new HashMap<>();
                for (int i = 0; i < l.size(); i++) {
                    Entry e = l.get(i);
                    int n = seen.merge(e.name().toLowerCase(Locale.ROOT), 1, Integer::sum);
                    if (n > 1) {
                        Entry r = new Entry(e.id(), e.name() + " " + n, e.src(), e.grp(), e.slot(), e.files());
                        l.set(i, r);
                        BY_ID.put(r.id(), r);
                        ALL.set(ALL.indexOf(e), r);
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Каталог косметики не загружен: " + e);
        }
    }

    public static String read(String rel) throws Exception {
        try (InputStream in = Cos.class.getResourceAsStream("/assets/overvisuals/cos/" + rel)) {
            if (in == null) throw new java.io.FileNotFoundException(rel);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // ---------------- выбор ----------------
    public static Setting setting(Slot s) { return Modules.COSMETICS.get(s.key); }

    /** Слоты, где можно надеть сразу несколько предметов (шляпа + очки, куртка + шарф...). */
    public static final java.util.Set<Slot> MULTI = java.util.EnumSet.of(Slot.HEAD, Slot.BODY, Slot.BACK, Slot.NECK, Slot.WRIST, Slot.CAPE, Slot.PULSE);
    public static final int MAX_WORN = 8;

    /** Все надетые предметы слота по порядку. */
    public static List<Entry> worn(Slot s) {
        Setting st = setting(s);
        if (st == null || st.text == null || st.text.isEmpty()) return List.of();
        List<Entry> out = new ArrayList<>();
        for (String id : st.text.split(",")) {
            Entry e = BY_ID.get(id.trim());
            if (e != null && !out.contains(e)) out.add(e);
        }
        return out;
    }

    /** Надетые предметы, если косметика включена. */
    public static List<Entry> wornOn(Slot s) {
        return Modules.COSMETICS.enabled ? worn(s) : List.of();
    }

    public static boolean isWorn(Slot s, Entry e) { return e != null && worn(s).contains(e); }

    /** Первый надетый предмет слота. */
    public static Entry selected(Slot s) {
        List<Entry> l = worn(s);
        return l.isEmpty() ? null : l.get(0);
    }

    public static Entry equipped(Slot s) {
        return Modules.COSMETICS.enabled ? selected(s) : null;
    }

    /** Надеть только этот предмет (null - снять всё в слоте). */
    public static void equip(Slot s, Entry e) {
        Setting st = setting(s);
        if (st == null) return;
        st.text = e == null ? "" : e.id();
        Config.save();
    }

    /** Нажатие на плитку: в слотах с несколькими предметами добавляет/снимает, в остальных - заменяет. */
    public static void toggle(Slot s, Entry e) {
        if (!MULTI.contains(s)) {
            equip(s, isWorn(s, e) ? null : e);
            return;
        }
        List<Entry> l = new ArrayList<>(worn(s));
        if (!l.remove(e)) {
            if (l.size() >= MAX_WORN) l.remove(0);
            l.add(e);
        }
        Setting st = setting(s);
        if (st == null) return;
        List<String> ids = new ArrayList<>();
        for (Entry x : l) ids.add(x.id());
        st.text = String.join(",", ids);
        Config.save();
    }

    // ---------------- правки моделей (редактор) ----------------
    /** Сдвиг X,Y,Z (пиксели), поворот X,Y,Z (градусы), размер (%). */
    public static final float[] NO_EDIT = {0, 0, 0, 0, 0, 0, 100};
    private static final Map<String, float[]> EDITS = new HashMap<>();
    private static String editsText;

    private static Map<String, float[]> edits() {
        Setting st = Modules.COSMETICS.get("edits");
        String text = st == null || st.text == null ? "" : st.text;
        if (!text.equals(editsText)) {
            editsText = text;
            EDITS.clear();
            for (String part : text.split(";")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                String[] v = part.substring(eq + 1).split(",");
                if (v.length != 7) continue;
                float[] f = new float[7];
                try {
                    for (int i = 0; i < 7; i++) f[i] = Float.parseFloat(v[i]);
                } catch (NumberFormatException ex) {
                    continue;
                }
                EDITS.put(part.substring(0, eq), f);
            }
        }
        return EDITS;
    }

    public static float[] edit(String id) {
        float[] f = edits().get(id);
        return f == null ? NO_EDIT.clone() : f.clone();
    }

    public static boolean edited(String id) { return edits().containsKey(id); }

    public static void setEdit(String id, float[] f) {
        Map<String, float[]> m = new java.util.LinkedHashMap<>(edits());
        if (f == null || java.util.Arrays.equals(f, NO_EDIT)) m.remove(id);
        else m.put(id, f.clone());
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, float[]> en : m.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(en.getKey()).append('=');
            float[] v = en.getValue();
            for (int i = 0; i < 7; i++) sb.append(i > 0 ? "," : "").append(Math.round(v[i] * 100) / 100f);
        }
        Setting st = Modules.COSMETICS.get("edits");
        if (st != null) st.text = sb.toString();
    }

    private static final Map<String, float[]> PIVOTS = new HashMap<>();

    /** Центр предмета (пиксели модели, Y вниз) в осях части тела: вокруг него крутится и меняется размер. */
    private static float[] pivot(String id) {
        float[] p = PIVOTS.get(id);
        if (p != null) return p;
        Entry e = BY_ID.get(id);
        if (e == null || !cached(e)) return new float[]{0, 0};
        float[] b = bounds(e);
        p = new float[]{(b[0] + b[2]) / 2, (b[1] + b[3]) / 2};
        if (e.slot() == Slot.WRIST) {
            p[0] += 5;
            p[1] -= 2;
        }
        PIVOTS.put(id, p);
        return p;
    }

    /** Применяет правку предмета к матрице (в пространстве части тела, к которой он крепится). */
    public static void applyEdit(MatrixStack ms, String id) {
        float[] f = edits().get(id);
        if (f == null) return;
        ms.multiplyPositionMatrix(applyEdit(new Matrix4f(), id));
    }

    public static Matrix4f applyEdit(Matrix4f m, String id) {
        float[] f = edits().get(id);
        if (f == null) return m;
        float[] c = pivot(id);
        float k = Math.max(0.05f, f[6] / 100f);
        return m.translate(c[0] / 16f, c[1] / 16f, 0).translate(f[0] / 16f, -f[1] / 16f, f[2] / 16f)
                .rotateXYZ((float) Math.toRadians(f[3]), (float) Math.toRadians(f[4]), (float) Math.toRadians(f[5])).scale(k)
                .translate(-c[0] / 16f, -c[1] / 16f, 0);
    }

    // ---------------- скины предметов в руке ----------------
    /** Для какого предмета скин из вкладки «Оружие» (определяется по названию модели). */
    public enum Kind {
        SWORD("Мечи", "weapon_cos"), AXE("Топоры", null), PICKAXE("Кирки", null), SHOVEL("Лопаты", null), HOE("Мотыги", null),
        MACE("Булавы", null), TRIDENT("Трезубцы", null), SHIELD("Щиты", null), TOTEM("Тотемы", null), GAPPLE("Золотые яблоки", null),
        EGAPPLE("Чарованные яблоки", null), CRYSTAL("Кристаллы края", null), ANCHOR("Якоря возрождения", null),
        ROD("Удочки", null), BRUSH("Кисти", null), SHEARS("Ножницы", null), FIREWORK("Фейерверки", null),
        BOW("Луки", null), CROSSBOW("Арбалеты", null);
        public final String title, key;

        Kind(String title, String key) {
            this.title = title;
            this.key = key != null ? key : "skin_" + name().toLowerCase(Locale.ROOT);
        }

        /** Плоские предметы (тотем, яблоко...) держатся как обычный предмет, а не как меч. */
        public boolean flat() { return this == TOTEM || this == GAPPLE || this == EGAPPLE || this == CRYSTAL || this == ANCHOR || this == FIREWORK; }
    }

    private static final Map<String, Kind> KIND_CACHE = new HashMap<>();

    public static Kind kind(Entry e) {
        return KIND_CACHE.computeIfAbsent(e.id(), id -> {
            String n = (e.id() + " " + e.name()).toLowerCase(Locale.ROOT).replace('_', ' ').replace('/', ' ');
            if (e.grp().equals("items")) {
                String b = e.name().toLowerCase(Locale.ROOT);
                if (b.startsWith("egapple")) return Kind.EGAPPLE;
                if (b.startsWith("gapple")) return Kind.GAPPLE;
                if (b.startsWith("totem")) return Kind.TOTEM;
                if (b.startsWith("crystal")) return Kind.CRYSTAL;
                if (b.startsWith("anchor")) return Kind.ANCHOR;
            }
            if (n.contains("crossbow") || n.contains("xbow")) return Kind.CROSSBOW;
            if (n.matches(".*\\bbow\\b.*")) return Kind.BOW;
            if (n.contains("pickaxe") || n.contains("greatpick") || n.matches(".*(\\bpick\\b|talonpick).*")) return Kind.PICKAXE;
            if (n.contains("shovel")) return Kind.SHOVEL;
            if (n.matches(".*\\bhoe(3d)?\\b.*")) return Kind.HOE;
            if (n.contains("axe")) return Kind.AXE;
            if (n.contains("trident")) return Kind.TRIDENT;
            if (n.matches(".*\\bmace(3d)?\\b.*")) return Kind.MACE;
            if (n.contains("shield")) return Kind.SHIELD;
            if (n.contains("fishing rod") || n.contains("a stick")) return Kind.ROD;
            if (n.contains("brush")) return Kind.BRUSH;
            if (n.contains("shears")) return Kind.SHEARS;
            if (n.contains("firework")) return Kind.FIREWORK;
            return Kind.SWORD;
        });
    }

    /** Вид предмета в руке (null - скины для него не бывают). */
    public static Kind kindOf(ItemStack st) {
        if (st == null || st.isEmpty()) return null;
        var it = st.getItem();
        if (st.isIn(net.minecraft.registry.tag.ItemTags.SWORDS)) return Kind.SWORD;
        if (st.isIn(net.minecraft.registry.tag.ItemTags.PICKAXES)) return Kind.PICKAXE;
        if (st.isIn(net.minecraft.registry.tag.ItemTags.AXES)) return Kind.AXE;
        if (st.isIn(net.minecraft.registry.tag.ItemTags.SHOVELS)) return Kind.SHOVEL;
        if (st.isIn(net.minecraft.registry.tag.ItemTags.HOES)) return Kind.HOE;
        if (it == net.minecraft.item.Items.MACE) return Kind.MACE;
        if (it == net.minecraft.item.Items.TRIDENT) return Kind.TRIDENT;
        if (it == net.minecraft.item.Items.SHIELD) return Kind.SHIELD;
        if (it == net.minecraft.item.Items.TOTEM_OF_UNDYING) return Kind.TOTEM;
        if (it == net.minecraft.item.Items.GOLDEN_APPLE) return Kind.GAPPLE;
        if (it == net.minecraft.item.Items.ENCHANTED_GOLDEN_APPLE) return Kind.EGAPPLE;
        if (it == net.minecraft.item.Items.END_CRYSTAL) return Kind.CRYSTAL;
        if (it == net.minecraft.item.Items.RESPAWN_ANCHOR) return Kind.ANCHOR;
        if (it == net.minecraft.item.Items.FISHING_ROD || it == net.minecraft.item.Items.CARROT_ON_A_STICK
                || it == net.minecraft.item.Items.WARPED_FUNGUS_ON_A_STICK) return Kind.ROD;
        if (it == net.minecraft.item.Items.BRUSH) return Kind.BRUSH;
        if (it == net.minecraft.item.Items.SHEARS) return Kind.SHEARS;
        if (it == net.minecraft.item.Items.FIREWORK_ROCKET) return Kind.FIREWORK;
        if (it instanceof net.minecraft.item.CrossbowItem) return Kind.CROSSBOW;
        if (it instanceof net.minecraft.item.BowItem) return Kind.BOW;
        return null;
    }

    public static Entry skin(Kind k) {
        if (k == null || !Modules.COSMETICS.enabled) return null;
        Setting st = Modules.COSMETICS.get(k.key);
        Entry e = st == null ? null : BY_ID.get(st.text);
        if (e == null && (k == Kind.BOW || k == Kind.CROSSBOW)) e = equipped(Slot.BOW);
        return e;
    }

    /** Скин для предмета в руке (из вкладок «Оружие» и «Луки»). */
    public static Entry skin(ItemStack st) { return skin(kindOf(st)); }

    public static boolean wornSkin(Entry e) {
        if (e.slot() == Slot.BOW) return e.equals(selected(Slot.BOW));
        Setting st = Modules.COSMETICS.get(kind(e).key);
        return st != null && e.id().equals(st.text);
    }

    public static void wearSkin(Entry e, boolean on) {
        if (e.slot() == Slot.BOW) {
            equip(Slot.BOW, on ? e : null);
            return;
        }
        Setting st = Modules.COSMETICS.get(kind(e).key);
        if (st == null) return;
        st.text = on ? e.id() : "";
        Config.save();
    }

    public static void clearSkins(Kind only) {
        for (Kind k : Kind.values()) if (only == null || only == k) {
            Setting st = Modules.COSMETICS.get(k.key);
            if (st != null) st.text = "";
        }
        Config.save();
    }

    public static boolean anySkin() {
        for (Kind k : Kind.values()) {
            Setting st = Modules.COSMETICS.get(k.key);
            if (st != null && !st.text.isEmpty()) return true;
        }
        return false;
    }

    // ---------------- загрузка ----------------
    public static final class Item {
        public final Entry entry;
        public ZModel z;
        public final List<BBRender.Loaded> bb = new ArrayList<>();
        /** Габариты модели в пикселях Blockbench (для превью и питомцев). */
        public double minY = 0, maxY = 16;
        boolean broken;
        /** Смещение "головы" предмета (верхней части) от рукояти по X и Z, в пикселях модели; null - ещё не считали. */
        public double[] head;
        // плавная смена клипов
        String clip = "", prevClip = "";
        double clipStart, prevStart, switchAt;

        Item(Entry e) { entry = e; }
    }

    private static final int MAX = 48;
    private static final LinkedHashMap<String, Item> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Item> eldest) {
            if (size() <= MAX) return false;
            for (BBRender.Loaded l : eldest.getValue().bb) BBRender.release(l);
            return true;
        }
    };

    /** Куда смотрит верхняя часть предмета (лезвие топора, клюв кирки) относительно рукояти: {dx, dz}. */
    public static double[] head(Item it) {
        if (it.head != null) return it.head;
        List<float[]> pts = new ArrayList<>();
        for (BBRender.Loaded l : it.bb)
            l.model().build(new Matrix4f(), List.of(), (xyz, uv, nx, ny, nz, t) -> {
                for (int v = 0; v < 4; v++) pts.add(new float[]{xyz[v * 3], xyz[v * 3 + 1], xyz[v * 3 + 2]});
            }, null);
        double y0 = 1e9, y1 = -1e9;
        for (float[] p : pts) {
            y0 = Math.min(y0, p[1]);
            y1 = Math.max(y1, p[1]);
        }
        double h = y1 - y0, tx = 0, tz = 0, bx = 0, bz = 0;
        int tn = 0, bn = 0;
        for (float[] p : pts) {
            if (p[1] > y0 + h * 0.72) { tx += p[0]; tz += p[2]; tn++; }
            else if (p[1] < y0 + h * 0.45) { bx += p[0]; bz += p[2]; bn++; }
        }
        it.head = tn == 0 || bn == 0 ? new double[]{0, 0} : new double[]{tx / tn - bx / bn, tz / tn - bz / bn};
        if (Boolean.getBoolean("ov.dbg")) System.out.println("[HEAD] " + it.entry.id() + " " + it.head[0] + " " + it.head[1]);
        return it.head;
    }

    public static boolean cached(Entry e) { return e != null && CACHE.containsKey(e.id()); }

    public static Item item(Entry e) {
        if (e == null) return null;
        Item it = CACHE.get(e.id());
        if (it != null) return it.broken ? null : it;
        it = new Item(e);
        try {
            if (e.src().equals("zenith") || e.src().equals("pulse")) {
                String json = e.files().get(0);
                it.z = new ZModel(e.id(), read(json), Identifier.of("overvisuals", "cos/" + json.replace(".json", ".png")));
                it.minY = 0;
                it.maxY = 16;
            } else {
                double mn = 1e9, mx = -1e9;
                for (int i = 0; i < e.files().size(); i++) {
                    String key = Integer.toHexString(e.id().hashCode()) + "_" + i;
                    BBRender.Loaded l = BBRender.load(key, e.id(), read(e.files().get(i)));
                    if (l == null) continue;
                    // у моделей Figura есть служебные группы (камера, интерфейс) - их не рисуем
                    l.model().hide(n -> {
                        String k = n.toLowerCase(Locale.ROOT);
                        return k.startsWith("camera") || k.startsWith("hud") || k.startsWith("gui") || k.startsWith("skull")
                                || k.startsWith("portrait") || k.equals("world") || k.startsWith("firstperson") || k.startsWith("fp_");
                    });
                    it.bb.add(l);
                    mn = Math.min(mn, l.model().minY);
                    mx = Math.max(mx, l.model().maxY);
                }
                if (it.bb.isEmpty()) throw new IllegalStateException("пустая модель");
                it.minY = mn;
                it.maxY = mx;
            }
        } catch (Throwable t) {
            System.err.println("[Over Visuals] Косметика " + e.id() + " не загрузилась: " + t);
            it.broken = true;
        }
        CACHE.put(e.id(), it);
        return it.broken ? null : it;
    }

    /** Копия стека матриц: ошибка в отрисовке косметики не сломает стек игры. */
    public static MatrixStack copy(MatrixStack ms) {
        MatrixStack c = new MatrixStack();
        c.peek().getPositionMatrix().set(ms.peek().getPositionMatrix());
        c.peek().getNormalMatrix().set(ms.peek().getNormalMatrix());
        return c;
    }

    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    public static void warn(Throwable t) {
        String k = String.valueOf(t);
        if (WARNED.add(k)) {
            System.err.println("[Over Visuals] Ошибка косметики: " + t);
            t.printStackTrace();
        }
    }

    public static double time() {
        return (System.nanoTime() % 1_000_000_000_000L) / 1e9;
    }

    /** Клип с плавным переходом от предыдущего (0.25 с). */
    public static List<ZModel.Play> plays(Item it, String want, String... fallback) {
        ZModel z = it.z;
        String clip = z.has(want) ? want : null;
        if (clip == null) for (String f : fallback) if (z.has(f)) {
            clip = f;
            break;
        }
        if (clip == null) clip = z.has("idle") ? "idle" : "";
        double now = time();
        if (!clip.equals(it.clip)) {
            it.prevClip = it.clip;
            it.prevStart = it.clipStart;
            it.clip = clip;
            it.clipStart = now;
            it.switchAt = now;
        }
        float k = (float) Math.min(1, (now - it.switchAt) / 0.25);
        List<ZModel.Play> out = new ArrayList<>(2);
        if (!it.clip.isEmpty()) out.add(new ZModel.Play(it.clip, now - it.clipStart, k));
        if (k < 1 && !it.prevClip.isEmpty()) out.add(new ZModel.Play(it.prevClip, now - it.prevStart, 1 - k));
        return out;
    }

    // ---------------- на игроке ----------------
    public static ModelPart part(PlayerEntityModel model, String anchor) {
        String a = anchor.toLowerCase(Locale.ROOT).replace("_", "");
        return switch (a) {
            case "head" -> model.head;
            case "rightarm", "armright" -> model.rightArm;
            case "leftarm", "armleft" -> model.leftArm;
            case "rightleg", "legright" -> model.rightLeg;
            case "leftleg", "legleft" -> model.leftLeg;
            case "body", "torso" -> model.body;
            default -> null;
        };
    }

    /** Матрица части тела в координатах модели (с поворотом части, но в пространстве корня). */
    private static Matrix4f partMatrix(MatrixStack ms, ModelPart p) { return partMatrix(ms, p, null); }

    /** Матрица части тела; правка предмета применяется вокруг точки крепления части. */
    private static Matrix4f partMatrix(MatrixStack ms, ModelPart p, String edit) {
        ms.push();
        p.applyTransform(ms);
        if (edit != null) applyEdit(ms, edit);
        ModelTransform d = p.getDefaultTransform();
        ms.translate(-d.x() / 16f, -d.y() / 16f, -d.z() / 16f);
        Matrix4f m = new Matrix4f(ms.peek().getPositionMatrix());
        ms.pop();
        return m;
    }

    /** Пиксели Blockbench (Y вверх от ступней) -> координаты модели игрока. */
    private static Matrix4f bbBase(Matrix4f m) {
        return m.scale(1 / 16f).translate(0, 24, 0).scale(-1, -1, 1);
    }

    public static boolean local(PlayerEntityRenderState st) {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && st.id == mc.player.getId();
    }

    /** Скрывает слои скина, плащ, броню и само тело (для персонажей). Вызывается после заполнения состояния. */
    public static void hideParts(PlayerEntityRenderState st) {
        if (!Modules.COSMETICS.enabled || !local(st)) return;
        boolean hideArmor = false;
        if (equipped(Slot.CAPE) != null || equipped(Slot.BACK) != null) st.capeVisible = false;
        if (equipped(Slot.ELYTRA) != null && gliderOn(st.equippedChestStack)) {
            st.equippedChestStack = ItemStack.EMPTY; // вместо обычных элитр рисуем свою модель
            st.capeVisible = false;
        }
        for (Slot s : WEARABLE) for (Entry e : wornOn(s)) {
            Item it = item(e);
            if (it == null) continue;
            if (s == Slot.CHARACTER) {
                st.invisible = true;
                st.invisibleToPlayer = true;
                st.capeVisible = false;
                hideArmor = true;
            }
            if (it.z != null) {
                for (String h : it.z.hides) switch (h) {
                    case "cape" -> st.capeVisible = false;
                    case "jacket" -> st.jacketVisible = false;
                    case "hat" -> st.hatVisible = false;
                    case "sleeves" -> st.leftSleeveVisible = st.rightSleeveVisible = false;
                    case "pants" -> st.leftPantsLegVisible = st.rightPantsLegVisible = false;
                    default -> { }
                }
                if (Boolean.TRUE.equals(it.z.skin.get("hideArmor"))) hideArmor = true;
            }
        }
        if (hideArmor) {
            st.equippedHeadStack = ItemStack.EMPTY;
            st.equippedChestStack = ItemStack.EMPTY;
            st.equippedLegsStack = ItemStack.EMPTY;
            st.equippedFeetStack = ItemStack.EMPTY;
        }
    }

    /** Высота макушки над шеей в пикселях: у персонажей - с учётом их шлемов и причёсок. */
    public static double headTop() {
        double top = 8;
        if (!Modules.COSMETICS.enabled) return top;
        for (Entry e : wornOn(Slot.CHARACTER)) if (item(e) != null) top = Math.max(top, Math.min(13, -bounds(e)[1]));
        return top;
    }

    private static final ZModel.Drive DRIVE = new ZModel.Drive();
    private static double lastYaw;

    /** Рисует надетую косметику на вашем игроке (из FeatureRenderer, матрица - пространство модели). */
    public static void renderPlayer(MatrixStack ms, VertexConsumerProvider vcp, int light, PlayerEntityRenderState st, PlayerEntityModel model) {
        if (!Modules.COSMETICS.enabled || !local(st)) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        double speed = mc.player == null ? 0 : mc.player.getVelocity().horizontalLength();
        DRIVE.time = time();
        DRIVE.limbPos = st.limbSwingAnimationProgress;
        DRIVE.limbAmount = st.limbSwingAmplitude;
        DRIVE.speed = speed;
        DRIVE.capeLift += (Math.min(1, speed * 3.5 + (st.sneaking ? 0.2 : 0) + (mc.player != null && !mc.player.isOnGround() ? 0.25 : 0))
                - DRIVE.capeLift) * 0.15;
        double turn = ((st.bodyYaw - lastYaw) % 360 + 540) % 360 - 180;
        lastYaw = st.bodyYaw;
        DRIVE.capeSway += (Math.max(-1, Math.min(1, turn / 12)) - DRIVE.capeSway) * 0.1;
        String state = st.isGliding ? "glide" : st.sneaking ? "sneak" : speed > 0.2 ? "run" : st.limbSwingAmplitude > 0.15 ? "walk" : "idle";
        worn(ms, vcp, light, model, state);
        elytra(ms, vcp, light, st, model);
    }

    /** Косметика на персонаже главного меню: мира и игрока ещё нет, поэтому состояние - спокойное. */
    public static void doll(MatrixStack ms, VertexConsumerProvider vcp, int light, PlayerEntityModel model) {
        if (!Modules.COSMETICS.enabled) return;
        DRIVE.time = time();
        DRIVE.limbPos = DRIVE.limbAmount = 0;
        DRIVE.speed = 0;
        DRIVE.capeLift += (0.06 - DRIVE.capeLift) * 0.1;
        DRIVE.capeSway *= 0.9;
        worn(ms, vcp, light, model, "idle");
    }

    /** То же, что {@link #hideParts}, но для персонажа меню: прячет части самой модели. */
    public static void dollHide(PlayerEntityModel m) {
        m.hat.visible = m.jacket.visible = m.leftSleeve.visible = m.rightSleeve.visible = m.leftPants.visible = m.rightPants.visible = true;
        if (!Modules.COSMETICS.enabled) return;
        for (Slot s : WEARABLE) for (Entry e : wornOn(s)) {
            Item it = item(e);
            if (it == null) continue;
            if (s == Slot.CHARACTER) for (ModelPart p : dev.overvisuals.visual.BodyParts.parts(m)) p.visible = false;
            if (it.z != null) for (String h : it.z.hides) switch (h) {
                case "jacket" -> m.jacket.visible = false;
                case "hat" -> m.hat.visible = false;
                case "sleeves" -> m.leftSleeve.visible = m.rightSleeve.visible = false;
                case "pants" -> m.leftPants.visible = m.rightPants.visible = false;
                default -> { }
            }
        }
    }

    private static void worn(MatrixStack ms, VertexConsumerProvider vcp, int light, PlayerEntityModel model, String state) {
        for (Slot s : WEARABLE) for (Entry e : wornOn(s)) {
            Item it = item(e);
            if (it == null) continue;
            String id = e.id();
            if (it.z != null) {
                boolean anchored = it.z.anchored();
                ms.push();
                if (!anchored) applyEdit(ms, id);
                it.z.render(ms, vcp, light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, plays(it, state, "walk", "fly", "idle"), DRIVE,
                        (a, m) -> {
                            ModelPart p = s == Slot.WRIST ? wristArm(model) : part(model, a);
                            if (p != null) {
                                p.applyTransform(m);
                                if (s == Slot.WRIST) {
                                    dev.overvisuals.visual.Bend.follow(p, m);
                                    if (wristLeft()) m.multiply(new org.joml.Quaternionf().rotationY((float) Math.PI));
                                }
                            }
                            applyEdit(m, id);
                        }, null);
                ms.pop();
                continue;
            }
            Matrix4f root = new Matrix4f(ms.peek().getPositionMatrix());
            for (BBRender.Loaded l : it.bb) {
                switch (s) {
                    case CHARACTER -> BBRender.emit(l, bbBase(applyEdit(new Matrix4f(root), id)), null, vcp, light, 0xFFFFFFFF, (name, parent) -> {
                        ModelPart p = part(model, name);
                        return p == null ? null : bbBase(partMatrix(ms, p, id));
                    });
                    case HEAD -> BBRender.emit(l, bbBase(partMatrix(ms, model.head, id)), null, vcp, light, 0xFFFFFFFF, null);
                    case WRIST -> {
                        ms.push();
                        ModelPart p = wristArm(model);
                        p.applyTransform(ms);
                        dev.overvisuals.visual.Bend.follow(p, ms);
                        wristItem(ms, vcp, light, e, it, wristLeft());
                        ms.pop();
                    }
                    default -> BBRender.emit(l, bbBase(partMatrix(ms, model.body, id)), null, vcp, light, 0xFFFFFFFF, null);
                }
            }
        }
    }

    /** Часы всегда на основной руке (у левшей - на левой). */
    public static boolean wristLeft() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return (mc.player != null ? mc.player.getMainArm() : mc.options.getMainArm().getValue()) == net.minecraft.util.Arm.LEFT;
    }

    private static ModelPart wristArm(PlayerEntityModel m) { return wristLeft() ? m.leftArm : m.rightArm; }

    /** Показывать ли часы от первого лица. */
    public static boolean wrist() { return Modules.COSMETICS.enabled && !wornOn(Slot.WRIST).isEmpty(); }

    /**
     * Часы на руке от первого лица. ms - там же, где рисуется рука.
     */
    public static void wrist(MatrixStack ms, VertexConsumerProvider vcp, int light, ModelPart arm, boolean left) {
        if (left == wristLeft()) wrist(ms, vcp, light, arm, left, false);
    }

    /** То же для ножей: у левшей там отражённая правая рука, поэтому часы отражаем обратно - иначе цифры задом наперёд. */
    public static void wrist(MatrixStack ms, VertexConsumerProvider vcp, int light, ModelPart arm, boolean left, boolean mirrored) {
        if (!wrist()) return;
        DRIVE.time = time();
        try {
            for (Entry e : wornOn(Slot.WRIST)) {
                Item it = item(e);
                if (it == null) continue;
                ms.push();
                arm.applyTransform(ms);
                if (mirrored) ms.scale(1, 1, -1);
                wristItem(ms, vcp, light, e, it, left);
                ms.pop();
            }
        } catch (Throwable t) {
            warn(t);
        }
    }

    /** Модель часов в осях руки. Модели сделаны под правую; на левой повёрнуты вокруг руки, чтобы циферблат был снаружи. */
    private static void wristItem(MatrixStack ms, VertexConsumerProvider vcp, int light, Entry e, Item it, boolean left) {
        if (left) ms.multiply(new org.joml.Quaternionf().rotationY((float) Math.PI));
        applyEdit(ms, e.id());
        if (it.z != null) it.z.render(ms, vcp, light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, plays(it, "idle"), DRIVE, null, null);
        else for (BBRender.Loaded l : it.bb)
            BBRender.emit(l, bbBase(new Matrix4f(ms.peek().getPositionMatrix()).translate(5 / 16f, -2 / 16f, 0)), null, vcp, light, 0xFFFFFFFF, null);
    }

    private static boolean gliderOn(ItemStack st) {
        return st != null && !st.isEmpty() && st.contains(net.minecraft.component.DataComponentTypes.GLIDER);
    }

    /** Скин элитр: только когда элитры надеты; крылья двигаются как настоящие (покой, присед, полёт). */
    private static void elytra(MatrixStack ms, VertexConsumerProvider vcp, int light, PlayerEntityRenderState st, PlayerEntityModel model) {
        Entry e = equipped(Slot.ELYTRA);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (e == null || mc.player == null || !gliderOn(mc.player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST))) return;
        Item it = item(e);
        if (it == null) return;
        // отклонение от позы покоя (15° наклон, -15° крен) в осях Blockbench (X и Y зеркальны осям модели игрока)
        float dp = (float) Math.toDegrees(st.leftWingPitch) - 15f, dy = (float) Math.toDegrees(st.leftWingYaw),
                dr = (float) Math.toDegrees(st.leftWingRoll) + 15f;
        Matrix4f body = bbBase(partMatrix(ms, model.body));
        if (it.z != null) {
            it.z.render(ms, vcp, light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, plays(it, st.isGliding ? "glide" : "idle", "fly", "idle"), DRIVE,
                    (a, m) -> {
                        ModelPart p = part(model, a);
                        if (p != null) p.applyTransform(m);
                    }, null);
            return;
        }
        for (BBRender.Loaded l : it.bb) {
            BBRender.emit(l, new Matrix4f(body), null, vcp, light, 0xFFFFFFFF, (name, parent) -> {
                String n = name.toLowerCase(Locale.ROOT);
                if (!n.contains("wing")) return null;
                boolean left = n.endsWith("_l") || n.endsWith("left") || n.startsWith("left") || n.contains("_l_");
                boolean right = n.endsWith("_r") || n.endsWith("right") || n.startsWith("right") || n.contains("_r_");
                if (!left && !right) return null;
                if (right) left = false;
                double[] o = l.model().origin(name);
                if (o == null) return null;
                float s = left ? 1 : -1;
                return new Matrix4f(parent).translate((float) o[0], (float) o[1], (float) o[2])
                        .rotateZ((float) Math.toRadians(dr * s)).rotateY((float) Math.toRadians(-dy * s)).rotateX((float) Math.toRadians(-dp))
                        .translate((float) -o[0], (float) -o[1], (float) -o[2]);
            });
        }
    }

    // ---------------- превью (гардероб) ----------------
    /**
     * Рисует предмет в превью: ms уже стоит в центре ячейки, масштаб - пиксели модели в единицы экрана.
     * Модели на теле рисуются вокруг воображаемого игрока ростом 32 пикселя.
     */
    public static void preview(MatrixStack ms, VertexConsumerProvider vcp, Entry e, int light) {
        Item it = item(e);
        if (it == null) return;
        if (it.z != null) {
            String clip = e.slot() == Slot.PET ? "idle" : e.slot() == Slot.WEAPON || e.slot() == Slot.BOW ? "idle" : "idle";
            it.z.render(ms, vcp, light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, plays(it, clip), DRIVE, (a, m) -> {
                switch (a) { // примерная поза игрока без самой модели
                    case "HEAD" -> m.translate(0, 0, 0);
                    case "RIGHT_ARM" -> m.translate(-5 / 16f, 2 / 16f, 0);
                    case "LEFT_ARM" -> m.translate(5 / 16f, 2 / 16f, 0);
                    case "RIGHT_LEG" -> m.translate(-1.9f / 16f, 12 / 16f, 0);
                    case "LEFT_LEG" -> m.translate(1.9f / 16f, 12 / 16f, 0);
                    default -> { }
                }
            }, null);
            return;
        }
        for (BBRender.Loaded l : it.bb)
            BBRender.emit(l, bbBase(new Matrix4f(ms.peek().getPositionMatrix())), null, vcp, light, 0xFFFFFFFF, null);
    }

    private static final Map<String, float[]> BOXES = new HashMap<>();

    /** Настоящие габариты вещи в превью (блоки): только непрозрачные места, с учётом поворотов. minX minY minZ maxX maxY maxZ. */
    private static float[] box(Entry e) {
        float[] ready = BOXES.get(e.id());
        if (ready != null) return ready;
        Item it = item(e);
        float[] b = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        if (it != null) try {
            if (it.z != null) try (net.minecraft.client.texture.NativeImage img = image(it.z.texture)) {
                for (float[][] q : dev.overvisuals.visual.ModelCapture.shape(vcp -> preview(new MatrixStack(), vcp, e, 0xF000F0)))
                    cells(q[0], q[1], b, (u, v) -> img == null || (img.getColorArgb(at(u, img.getWidth()), at(v, img.getHeight())) >>> 24) > 40);
            } else for (BBRender.Loaded l : it.bb)
                l.model().build(bbBase(new Matrix4f()), List.of(), (xyz, uv, nx, ny, nz, t) -> {
                    int i = Math.min(t, l.textures().length - 1);
                    boolean known = i >= 0 && l.rgb() != null && i < l.rgb().length && l.rgb()[i] != null;
                    cells(xyz, uv, b, (u, v) -> !known || (l.pixel(i, u, v) >>> 24) > 40);
                }, null);
        } catch (Throwable t) {
            warn(t);
        }
        if (b[0] > b[3]) {
            float[] r = bounds(e);
            for (int i = 0; i < 2; i++) {
                b[i] = r[i] / 16f;
                b[i + 3] = r[i + 2] / 16f;
            }
            b[2] = b[5] = 0;
        }
        BOXES.put(e.id(), b);
        return b;
    }

    private static int at(float u, int size) { return Math.max(0, Math.min(size - 1, (int) (u * size))); }

    private static net.minecraft.client.texture.NativeImage image(Identifier id) {
        try (var in = MinecraftClient.getInstance().getResourceManager().open(id)) {
            return net.minecraft.client.texture.NativeImage.read(in);
        } catch (Exception ex) {
            return null;
        }
    }

    private interface Opaque { boolean at(float u, float v); }

    /** Делит грань на клетки и добавляет к габаритам только те, где на текстуре что-то нарисовано. */
    private static void cells(float[] p, float[] uv, float[] b, Opaque opaque) {
        int n = 8;
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            if (!opaque.at(quad(uv, 2, 0, (i + 0.5f) / n, (j + 0.5f) / n), quad(uv, 2, 1, (i + 0.5f) / n, (j + 0.5f) / n))) continue;
            for (int c = 0; c < 4; c++) for (int k = 0; k < 3; k++) {
                float v = quad(p, 3, k, (i + (c & 1)) / (float) n, (j + (c >> 1)) / (float) n);
                b[k] = Math.min(b[k], v);
                b[k + 3] = Math.max(b[k + 3], v);
            }
        }
    }

    /** Значение внутри четырёхугольника по долям a (0-1-2-3 по кругу) и c. */
    private static float quad(float[] v, int size, int k, float a, float c) {
        float top = v[k] + (v[size + k] - v[k]) * a, low = v[size * 3 + k] + (v[size * 2 + k] - v[size * 3 + k]) * a;
        return top + (low - top) * c;
    }

    /** Ставит вещь по центру и увеличивает так, чтобы она при покачивании заполняла w x h (матрица - центр ячейки, Y вниз). */
    public static void fit(MatrixStack ms, Entry e, float w, float h, double time) {
        float[] b = box(e);
        float ex = b[3] - b[0], ey = b[4] - b[1], ez = b[5] - b[2], wide = (float) Math.hypot(ex, ez);
        float k = Math.min(w / Math.max(0.02f, wide), h / Math.max(0.02f, ey * 0.97f + wide * 0.25f));
        ms.scale(k, k, -k);
        ms.multiply(new org.joml.Quaternionf().rotationX(0.25f).rotateY((float) (view(e) + Math.sin(time) * 0.55)));
        ms.translate(-(b[0] + b[3]) / 2, -(b[1] + b[4]) / 2, -(b[2] + b[5]) / 2);
    }

    /** Какой стороной вещь повёрнута в превью: то, что носят на спине, - наружной, часы - циферблатом, остальное - лицом. */
    private static double view(Entry e) {
        String n = e.name().toLowerCase(Locale.ROOT);
        return switch (e.slot()) {
            case CAPE, BACK, ELYTRA -> Math.PI + 0.35;
            case WRIST -> Math.PI * 1.5 - 0.35;
            case PULSE -> n.contains("backpack") || n.contains("cape") ? Math.PI + 0.35 : 0.35;
            default -> 0.35;
        };
    }

    /** Габариты предмета в пикселях модели игрока (Y вниз, 0 - шея, 24 - ступни): minX minY maxX maxY. */
    public static float[] bounds(Entry e) {
        Item it = item(e);
        if (it == null) return new float[]{-8, -8, 8, 24};
        if (it.z != null) {
            float[] b = it.z.bounds();
            return new float[]{b[0], b[1], b[3], b[4]};
        }
        return new float[]{-8, (float) (24 - it.maxY), 8, (float) (24 - it.minY)};
    }
}
