package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import dev.overvisuals.cos.Cos;
import dev.overvisuals.model.BBRender;
import dev.overvisuals.model.MiniJson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.*;

/**
 * Ножи из CS (модели, анимации доставания, осмотра и ударов, звуки) вместо мечей, а также оружие и луки
 * из каталога косметики. Видно только вам.
 */
public final class Weapons {
    private Weapons() {}

    // ================= каталог ножей =================
    private record Knife(String id, String name, String model, String tex) { }

    private static final List<Knife> KNIVES = new ArrayList<>();
    private static final Map<String, String> PRETTY = Map.ofEntries(
            Map.entry("bayoauto", "Штык-нож | Автотроника"), Map.entry("bayonet", "Штык-нож"),
            Map.entry("buemerald", "Нож-бабочка | Изумруд"), Map.entry("busnowfall", "Нож-бабочка | Снегопад"),
            Map.entry("butterfly", "Нож-бабочка"), Map.entry("css", "Классический нож"), Map.entry("karambit", "Керамбит"),
            Map.entry("karobsidian", "Керамбит | Обсидиан"), Map.entry("m9", "Штык-нож M9"),
            Map.entry("m9amethyst", "M9 | Аметист"), Map.entry("m9auto", "M9 | Автотроника"), Map.entry("m9emerald", "M9 | Изумруд"),
            Map.entry("m9sapphire", "M9 | Сапфир"), Map.entry("push", "Тычковые ножи"), Map.entry("skeleton", "Нож «Скелет»"),
            Map.entry("stiletto", "Стилет"), Map.entry("stilettosapphire", "Стилет | Сапфир"), Map.entry("stilettott", "Стилет | Узор"),
            Map.entry("tactical", "Охотничий нож"), Map.entry("talon", "Коготь"));
    public static final String[] NAMES;

    static {
        List<String> names = new ArrayList<>();
        names.add("Нет");
        try {
            for (Object o : MiniJson.arr(MiniJson.parse(read("knives/index.json")))) {
                Map<String, Object> m = MiniJson.obj(o);
                String id = MiniJson.str(m.get("id"), "");
                Knife k = new Knife(id, PRETTY.getOrDefault(id, id), MiniJson.str(m.get("model"), ""), MiniJson.str(m.get("tex"), id));
                KNIVES.add(k);
                names.add(k.name());
            }
        } catch (Exception e) {
            System.err.println("[Over Visuals] Ножи не загружены: " + e);
        }
        NAMES = names.toArray(new String[0]);
    }

    private static String read(String rel) throws Exception {
        try (var in = Weapons.class.getResourceAsStream("/assets/overvisuals/" + rel)) {
            if (in == null) throw new java.io.FileNotFoundException(rel);
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static final Map<String, KnifeModel> MODELS = new HashMap<>();

    /** Модель ножа из исходных файлов набора (геометрия + анимации); одна на все раскраски. */
    public static void preload() {
        Knife k = skin() > 0 ? knife() : null;
        if (k != null) knifeModel(k);
    }

    private static KnifeModel knifeModel(Knife k) {
        return MODELS.computeIfAbsent(k.model(), model -> {
            try {
                String base = model.endsWith("_geo") ? model.substring(0, model.length() - 4) : model;
                return new KnifeModel(read("knives/src/" + model + ".json"), read("knives/src/" + base + ".animation.json"));
            } catch (Exception e) {
                System.err.println("[Over Visuals] Нож " + model + ": " + e);
                return null;
            }
        });
    }

    private static Identifier texture(Knife k) { return Identifier.of("overvisuals", "knives/" + k.tex() + ".png"); }

    /** Выбранный нож (0 - нет). */
    public static int skin() { return Modules.COSMETICS.enabled ? Modules.COSMETICS.i("weapon") : 0; }

    private static Knife knife() {
        int s = skin();
        return s > 0 && s <= KNIVES.size() ? KNIVES.get(s - 1) : null;
    }

    public static Identifier icon(int skin) {
        return skin > 0 && skin <= KNIVES.size() ? Identifier.of("overvisuals", "knives/" + KNIVES.get(skin - 1).id() + "_icon.png") : null;
    }

    /** Предмет в руке заменяется (нож или оружие из каталога). */
    public static boolean replaces(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.isIn(ItemTags.SWORDS) && knife() != null) return true;
        return Cos.skin(stack) != null;
    }

    /** Меч заменён ножом. */
    public static boolean knife(ItemStack s) { return s.isIn(ItemTags.SWORDS) && knife() != null; }

    /** Парный (тычковый) нож: у него удары двумя руками из своего набора анимаций. */
    public static boolean twin(ItemStack s) {
        if (!knife(s)) return false;
        KnifeModel z = knifeModel(knife());
        return z != null && z.byName.containsKey("knife_and_left");
    }

    // ================= анимации ножа =================
    private static String clip = "";
    private static long clipStart;
    /** Затухающие слои прошлых клипов: имя, начало, вес на момент переключения. */
    private record Layer(String clip, long start, float w0) {}
    private static final List<Layer> fading = new ArrayList<>();
    private static long fadeStart;
    private static double fadeDur = 0.1;
    private static int soundIndex;
    private static int lastSlot = -1;
    private static boolean wasSword;
    private static int attackCount;
    private static boolean swinging;

    private static double now() { return System.nanoTime() / 1e9; }

    private static float smooth(double x) {
        x = Math.max(0, Math.min(1, x));
        return (float) (x * x * (3 - 2 * x));
    }

    /** Вес текущего клипа в переходе. */
    private static float curWeight() {
        return fadeDur <= 0 ? 1 : smooth((System.nanoTime() - fadeStart) / 1e9 / fadeDur);
    }

    private static void play(String name) { play(name, 0.1); }

    /** Плавное переключение: текущая поза уходит из того веса, что есть сейчас (без рывков при частых ударах). */
    private static void play(String name, double blend) {
        Knife kn = knife();
        KnifeModel z = kn == null ? null : knifeModel(kn);
        if (z != null && !z.has(name)) {
            if (name.startsWith("melee") && z.has("melee_1")) name = "melee_1";
            else return; // у этого ножа нет такого клипа - не дёргаем модель
        }
        float k = curWeight();
        List<Layer> next = new ArrayList<>();
        for (Layer l : fading) {
            float w = l.w0() * (1 - k);
            if (w > 0.02f) next.add(new Layer(l.clip(), l.start(), w));
        }
        if (!clip.isEmpty() && k > 0.02f) next.add(new Layer(clip, clipStart, k));
        while (next.size() > 4) next.remove(0);
        float sum = 0;
        for (Layer l : next) sum += l.w0();
        fading.clear();
        if (sum > 0) for (Layer l : next) fading.add(new Layer(l.clip(), l.start(), l.w0() / sum));
        clip = name;
        clipStart = fadeStart = System.nanoTime();
        fadeDur = fading.isEmpty() ? 0 : blend;
        soundIndex = 0;
    }

    public static void inspect() {
        if (knife() != null && holdingSword()) play("inspect");
    }

    private static boolean holdingSword() {
        var p = MinecraftClient.getInstance().player;
        return p != null && p.getMainHandStack().isIn(ItemTags.SWORDS);
    }

    /** Каждый тик: доставание при смене слота, удар при взмахе. */
    public static void tick(MinecraftClient mc) {
        Knife k = knife();
        if (k == null || mc.player == null) return;
        boolean sword = holdingSword();
        int slot = mc.player.getInventory().getSelectedSlot();
        if (sword && (!wasSword || slot != lastSlot)) play("draw");
        wasSword = sword;
        lastSlot = slot;
        boolean sw = mc.player.handSwinging;
        if (sword && sw && !swinging && mc.player.handSwingTicks <= 1) {
            attackCount++;
            String hit = attackCount % 3 == 0 ? "melee_1" : attackCount % 2 == 0 ? "melee_3" : "melee_2";
            if (LiveHands.strike(mc.player.getMainHandStack())) { // свой плавный удар: из набора берём только звук
                if (!"static_idle".equals(clip)) play("static_idle", 0.14);
                swish(hit);
            } else play(hit);
        }
        swinging = sw;
    }

    /** Звук удара из клипа без самого клипа. */
    private static void swish(String name) {
        KnifeModel z = knifeModel(knife());
        KnifeModel.Clip c = z == null ? null : z.clip(z.has(name) ? name : "melee_1");
        if (c == null || c.sounds.isEmpty()) return;
        MinecraftClient.getInstance().getSoundManager().play(
                PositionedSoundInstance.ui(SoundEvent.of(Identifier.of("overvisuals", "knife." + c.sounds.get(0)[1])), 1f, 0.7f));
    }

    /** Нужно ли сейчас проигрывать звук клипа (по времени) - проигрывает. */
    private static void sounds(KnifeModel z, double t) {
        KnifeModel.Clip c = z.clip(clip);
        if (c == null) return;
        while (soundIndex < c.sounds.size() && (double) c.sounds.get(soundIndex)[0] <= t) {
            String s = (String) c.sounds.get(soundIndex)[1];
            soundIndex++;
            MinecraftClient.getInstance().getSoundManager().play(
                    PositionedSoundInstance.ui(SoundEvent.of(Identifier.of("overvisuals", "knife." + s)), 1f, 0.7f));
        }
    }

    private static List<KnifeModel.Play> knifePlays(KnifeModel z) {
        KnifeModel.Clip c = z.clip(clip);
        double t = (System.nanoTime() - clipStart) / 1e9;
        if (c == null || (!c.loop && t > c.length)) {
            if (!"static_idle".equals(clip)) {
                if (c == null) { fading.clear(); clip = ""; }
                play("static_idle", 0.28);
                t = 0;
                c = z.clip(clip);
            }
        }
        sounds(z, t);
        float k = curWeight();
        if (k >= 1) fading.clear();
        List<KnifeModel.Play> out = new ArrayList<>(fading.size() + 1);
        out.add(new KnifeModel.Play(clip, t, k));
        long now = System.nanoTime();
        for (Layer l : fading) {
            KnifeModel.Clip pc = z.clip(l.clip());
            if (pc == null) continue;
            double pt = (now - l.start()) / 1e9;
            if (!pc.loop) pt = Math.min(pt, pc.length);
            out.add(new KnifeModel.Play(l.clip(), pt, l.w0() * (1 - k)));
        }
        return out;
    }

    /** Полностью ли нож в покое (левую руку можно прятать). */
    private static boolean settled() { return "static_idle".equals(clip) && fading.isEmpty(); }

    /** Совместимость со старым осмотром (руку теперь двигает анимация ножа). */
    public static void inspectTransform(MatrixStack m, float side) { }

    // ================= от первого лица =================
    /** Матрица вида до всех сдвигов руки (запоминается в начале отрисовки предмета в руке). */
    public static Matrix4f view;
    public static org.joml.Matrix3f viewNormal = new org.joml.Matrix3f();

    /** Настройки ViewModel (сдвиг, поворот, размер) - так же, как для обычных предметов в руке. */
    private static void viewModel(MatrixStack m) {
        if (!Modules.VIEW_MODEL.enabled) return;
        var v = Modules.VIEW_MODEL;
        m.translate(v.f("x"), v.f("y"), v.f("z"));
        m.translate(0.56f, -0.52f, -0.72f);
        m.multiply(new Quaternionf().rotationX((float) Math.toRadians(v.f("rx"))));
        m.multiply(new Quaternionf().rotationY((float) Math.toRadians(v.f("ry"))));
        m.multiply(new Quaternionf().rotationZ((float) Math.toRadians(v.f("rz"))));
        float k = v.f("scale") / 100f;
        m.scale(k, k, k);
        m.translate(-0.56f, 0.52f, 0.72f);
    }

    /**
     * От первого лица. ms стоит в точке предмета (для оружия из каталога), а нож рисуется в пространстве вида
     * вместе с руками - как в CS.
     */
    public static boolean firstPerson(MatrixStack ms, VertexConsumerProvider vcp, int light, boolean left, ItemStack stack) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Knife k = knife();
        if (k != null && stack.isIn(ItemTags.SWORDS) && view != null) {
            KnifeModel z = knifeModel(k);
            if (z == null) return false;
            boolean main = mc.player == null || stack == mc.player.getMainHandStack();
            boolean twin = z.byName.containsKey("knife_and_left");
            // тычковые ножи: оба клинка уже рисуются с основной рукой, во второй руке ничего не добавляем
            if (twin && !main && mc.player != null && mc.player.getMainHandStack().isIn(ItemTags.SWORDS)) return true;
            // во второй руке что-то есть (тотем, щит...) - вторая рука ножа не рисуется, иначе рук становится три
            offBusy = main && mc.player != null && !mc.player.getOffHandStack().isEmpty();
            MatrixStack m = new MatrixStack();
            m.peek().getPositionMatrix().set(view);
            m.peek().getNormalMatrix().set(viewNormal);
            float side = left ? -1 : 1;
            // нож в левой руке - зеркальная копия правого
            if (left) m.scale(-1, 1, 1);
            // базовая поза: нож чуть выше и ближе к центру экрана, чем в исходном наборе
            m.translate(-0.05f, 0.09f, 0.02f);
            if (mc.player != null) LiveHands.knife(m, mc.player, dev.overvisuals.Compat.tickDelta(), main);
            viewModel(m);
            // камера стоит в точке idle_view модели (оси модели совпадают с осями вида: Y вверх, -Z вперёд)
            KnifeModel.Bone eye = z.byName.getOrDefault("idle_view", z.byName.get("camera"));
            if (eye != null) m.translate(-eye.pivot[0] / 16f, -eye.pivot[1] / 16f, -eye.pivot[2] / 16f);
            Map<String, Matrix4f> spots = new HashMap<>();
            List<KnifeModel.Play> plays = main ? knifePlays(z)
                    : List.of(new KnifeModel.Play("static_idle", (System.nanoTime() % 100_000_000_000L) / 1e9, 1f));
            z.render(m, vcp.getBuffer(net.minecraft.client.render.RenderLayers.entityCutoutNoCull(texture(k))), light, plays, (bone, mat) -> {
                if (bone.equals("righthand_pos") || bone.equals("righthand") || (main && (bone.equals("lefthand_pos") || bone.equals("lefthand"))))
                    spots.put(bone, mat);
            }, (main && !offBusy) || !twin ? null : Set.of("knife_and_left"));
            dual = twin && main && !offBusy;
            arms(mc, vcp, light, spots, main && !settled() ? "anim" : "static_idle", side);
            return true;
        }
        Cos.Entry e = Cos.skin(stack);
        if (e == null) return false;
        Cos.Kind fk = Cos.kindOf(stack);
        if (fk == Cos.Kind.BOW) bowDisplay(ms, left, true);
        else display(ms, left, true, fk != null && fk.flat());
        drawItem(ms, vcp, light, e, stack);
        return true;
    }

    /** Скины луков от 3-го лица: модели стоят иначе, чем плоский лук Minecraft - разворачиваем, чтобы лук стоял в руке, а не лежал поперёк. */
    private static final float BOW_Z = -45, BOW_Y = -90;
    public static float TP_RX = Float.parseFloat(System.getProperty("ov.tprx", "-90"));
    public static int ARM = Integer.getInteger("ov.arm", 4);
    /** У ножа два клинка - по одному в каждой руке (тычковые ножи). */
    private static boolean dual;
    /** Во второй руке есть предмет. */
    private static boolean offBusy;

    /** Руки игрока в точках-локаторах ножа. */
    private static void arms(MinecraftClient mc, VertexConsumerProvider vcp, int light, Map<String, Matrix4f> spots, String clip, float mirror) {
        AbstractClientPlayerEntity p = mc.player;
        if (p == null || !(mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerEntityRenderer r)) return;
        PlayerEntityModel model = (PlayerEntityModel) r.getModel();
        Identifier skin = dev.overvisuals.Compat.skin(p);
        for (int i = 0; i < 2; i++) {
            boolean fist = ARM >= 4;
            Matrix4f at = spots.get(i == 0 ? (fist ? "righthand" : "righthand_pos") : (fist ? "lefthand" : "lefthand_pos"));
            if (at == null) continue;
            if (i == 1 && (offBusy || !dual)) continue; // вторая рука только у парных ножей: при осмотре и ударах - одна рука
            ModelPart arm = i == 0 ? model.rightArm : model.leftArm;
            arm.resetTransform();
            arm.setOrigin(0, 0, 0);
            arm.pitch = arm.yaw = arm.roll = 0;
            arm.visible = true;
            MatrixStack m = new MatrixStack();
            m.peek().getPositionMatrix().set(at);
            // модель руки Minecraft: Y вниз от плеча; в осях ножа Y вверх
            switch (ARM) {
                case 1 -> m.multiply(new Quaternionf().rotationX((float) Math.PI));
                case 2 -> {
                    m.multiply(new Quaternionf().rotationZ((float) Math.PI));
                    m.translate(0, -10 / 16f, 0);
                }
                case 3 -> m.multiply(new Quaternionf().rotationX((float) Math.PI).rotateY((float) Math.PI));
                // кулак - в точке кости righthand (у рукояти), предплечье уходит к righthand_pos
                case 4 -> m.translate(0, -10 / 16f, 0);
                case 5 -> {
                    m.multiply(new Quaternionf().rotationY((float) Math.PI));
                    m.translate(0, -10 / 16f, 0);
                }
                default -> m.multiply(new Quaternionf().rotationZ((float) Math.PI));
            }
            if (mirror < 0) m.peek().getNormalMatrix().scale(-1, 1, 1);
            arm.render(m, vcp.getBuffer(net.minecraft.client.render.RenderLayers.entityTranslucent(skin)), light, OverlayTexture.DEFAULT_UV);
            arm.resetTransform();
        }
    }

    // ================= от третьего лица =================
    /** Положение ножа относительно руки игрока - как в руке от первого лица (кэш по модели). */
    private static final Map<KnifeModel, Matrix4f> GRIP = new HashMap<>();

    public static int GRIP_ROT = Integer.getInteger("ov.griprot", 0);

    public static void gripRot(int r) {
        GRIP_ROT = r;
        GRIP.clear();
        GRIP_L.clear();
    }

    private static final Map<KnifeModel, Matrix4f> GRIP_L = new HashMap<>();

    private static Matrix4f grip(KnifeModel z, boolean leftBone) {
        return (leftBone ? GRIP_L : GRIP).computeIfAbsent(z, k -> {
            String name = leftBone ? "lefthand" : "righthand";
            Map<String, Matrix4f> spots = new HashMap<>();
            k.render(new MatrixStack(), null, 0, List.of(new KnifeModel.Play("static_idle", 0, 1f)), (bone, mat) -> {
                if (bone.equals(name)) spots.put(bone, mat);
            }, null);
            Matrix4f at = spots.get(name);
            if (at == null) return null;
            // кость righthand - кулак у рукояти, предплечье уходит по её -Y (к righthand_pos).
            // Кулак модели игрока - на 10 пикселей ниже плеча по оси руки.
            Matrix4f arm = new Matrix4f(at).normalize3x3().rotateY((float) Math.toRadians(GRIP_ROT)).translate(0, -10 / 16f, 0);
            return arm.invert();
        });
    }

    private static void knifeAt(MatrixStack m, KnifeModel z, Knife k, Matrix4f g, int light, VertexConsumerProvider vcp, Set<String> skip) {
        // чуть меньше, чем от первого лица (вокруг кулака)
        m.translate(0, 10 / 16f, 0);
        m.scale(0.85f, 0.85f, 0.85f);
        m.translate(0, -10 / 16f, 0);
        m.peek().getPositionMatrix().mul(g);
        m.peek().getNormalMatrix().mul(new org.joml.Matrix3f(g).normal());
        z.render(m, vcp.getBuffer(net.minecraft.client.render.RenderLayers.entityCutoutNoCull(texture(k))), light,
                List.of(new KnifeModel.Play("static_idle", 0, 1f)), null, skip);
    }

    /**
     * От третьего лица. armFrame - система координат руки (после setArmAngle), ms - точка предмета (для скинов).
     * Нож держится в кулаке так же, как в руке от первого лица.
     */
    public static boolean thirdPerson(MatrixStack ms, MatrixStack armFrame, MatrixStack otherArm, VertexConsumerProvider vcp, int light,
                                      boolean left, ItemStack stack) {
        Knife k = knife();
        if (k != null && stack.isIn(ItemTags.SWORDS)) {
            KnifeModel z = knifeModel(k);
            if (z == null) return false;
            Set<String> base = Set.of("righthand", "lefthand", "view", "camera", "positioning", "constraint");
            var p = MinecraftClient.getInstance().player;
            boolean main = p == null || stack == p.getMainHandStack();
            if (z.byName.containsKey("knife_and_left")) {
                // тычковые ножи: правый клинок в правой руке, левый - в левой
                if (!main && p != null && p.getMainHandStack().isIn(ItemTags.SWORDS)) return true;
                boolean rightArm = !left;
                Matrix4f gr = grip(z, false), gl = grip(z, true);
                if (gr == null || gl == null) return false;
                MatrixStack ra = rightArm ? armFrame : otherArm, la = rightArm ? otherArm : armFrame;
                Set<String> sr = new HashSet<>(base), sl = new HashSet<>(base);
                sr.add("knife_and_left");
                sl.add("knife_and_right");
                if (ra != null) knifeAt(ra, z, k, gr, light, vcp, sr);
                if (la != null) knifeAt(la, z, k, gl, light, vcp, sl);
                return true;
            }
            Matrix4f g = grip(z, false);
            if (g == null) return false;
            MatrixStack m = armFrame;
            if (left) {
                m.scale(-1, 1, 1);
                m.peek().getNormalMatrix().scale(-1, 1, 1);
            }
            knifeAt(m, z, k, g, light, vcp, base);
            return true;
        }
        Cos.Entry e = Cos.skin(stack);
        if (e == null) return false;
        Cos.Kind kind = Cos.kindOf(stack);
        ms.push();
        if (kind == Cos.Kind.BOW) bowDisplay(ms, left, false);
        else display(ms, left, false, kind != null && kind.flat());
        drawItem(ms, vcp, light, e, stack);
        ms.pop();
        return true;
    }

    /** Положение лука в руке - как у обычного лука Minecraft (у него свои углы, не как у меча). */
    private static boolean bowFirst;

    private static void bowDisplay(MatrixStack ms, boolean left, boolean first) {
        bowFirst = first;
        float s = left ? -1 : 1;
        if (first) {
            ms.translate(s * 1.13f / 16f, 3.2f / 16f, 1.13f / 16f);
            ms.multiply(new Quaternionf().rotationXYZ(0, (float) Math.toRadians(-90 * s), (float) Math.toRadians(25 * s)));
            ms.scale(0.68f, 0.68f, 0.68f);
        } else {
            ms.translate(s * -1f / 16f, -2f / 16f, 2.5f / 16f);
            ms.multiply(new Quaternionf().rotationXYZ((float) Math.toRadians(-80), (float) Math.toRadians(260 * s), (float) Math.toRadians(-40 * s)));
            ms.scale(0.9f, 0.9f, 0.9f);
        }
        ms.translate(-0.5f, -0.5f, -0.5f);
    }

    /** Стандартные положения меча в руке (как у ванильных "handheld" предметов). */
    private static void display(MatrixStack ms, boolean left, boolean first, boolean flat) {
        float s = left ? -1 : 1;
        if (!first && flat) { // как обычный предмет (item/generated)
            ms.translate(0, 3 / 16f, 1 / 16f);
            ms.scale(0.55f, 0.55f, 0.55f);
        } else if (first) {
            ms.translate(s * 1.13f / 16f, 3.2f / 16f, 1.13f / 16f);
            ms.multiply(new Quaternionf().rotationXYZ(0, (float) Math.toRadians(-90 * s), (float) Math.toRadians(25 * s)));
            ms.scale(0.68f, 0.68f, 0.68f);
            if (flat) { // объёмная модель вместо плоского спрайта - чуть меньше, чтобы не закрывать экран
                ms.translate(0, 0.05f, 0);
                ms.scale(0.62f, 0.62f, 0.62f);
            }
        } else {
            ms.translate(0, 4 / 16f, 0.5f / 16f);
            ms.multiply(new Quaternionf().rotationXYZ(0, (float) Math.toRadians(-90 * s), (float) Math.toRadians(55 * s)));
            ms.scale(0.85f, 0.85f, 0.85f);
        }
        ms.translate(-0.5f, -0.5f, -0.5f); // пространство предмета 0..1 (16 пикселей)
    }

    private static void drawItem(MatrixStack ms, VertexConsumerProvider vcp, int light, Cos.Entry e, ItemStack stack) {
        Cos.Item it = Cos.item(e);
        if (it == null) return;
        if (it.z != null) {
            Map<String, Object> w = it.z.weapon;
            double[] grip = MiniJson.vec(w.get("grip"), 8);
            // лук держат за середину, как обычный лук Minecraft (у меча рукоять в углу картинки)
            if (Cos.kindOf(stack) == Cos.Kind.BOW) grip = new double[]{8, 8, 8};
            float angle = (float) MiniJson.num(w.get("angle"), 0), scale = (float) MiniJson.num(w.get("scale"), 1);
            ms.push();
            ms.translate(grip[0] / 16f, (grip.length > 1 ? grip[1] : 8) / 16f, (grip.length > 2 ? grip[2] : 8) / 16f);
            ms.multiply(new Quaternionf().rotationZ((float) Math.toRadians(angle)));
            if (Cos.kindOf(stack) == Cos.Kind.BOW && !bowFirst) ms.multiply(new Quaternionf().rotationZ((float) Math.toRadians(BOW_Z)).rotateY((float) Math.toRadians(BOW_Y)));
            ms.scale(scale, scale, scale);
            ms.scale(-1, -1, 1);
            // лезвие (топора, мотыги...) - в ту же сторону, что у обычного предмета
            if (it.head == null) it.head = new double[]{it.z.headX(), 0};
            if (it.head[0] < -0.5) ms.multiply(new Quaternionf().rotationY((float) Math.PI));
            String c = "idle";
            var p = MinecraftClient.getInstance().player;
            if (p != null && p.isUsingItem() && it.z.has("pull")) c = "pull";
            it.z.render(ms, vcp, light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, Cos.plays(it, c), null, null, null);
            ms.pop();
            return;
        }
        // модели Community: рукоять внизу (y = 0), клинок вверх; ставим как спрайт меча - по диагонали
        double[] hd = Cos.head(it);
        double h = Math.max(4, it.maxY - it.minY);
        float k = (float) Math.min(1.0, 20.0 / h);
        Matrix4f m = new Matrix4f(ms.peek().getPositionMatrix())
                .translate(0.5f, 0.5f, 0.5f)
                .rotateZ((float) Math.toRadians(-45))
                .scale(k / 16f)
                .translate(0, (float) -(it.minY + h * 0.18), 0);
        // лезвие топора (клюв, крюк) смотрит туда же, куда у обычного предмета - в -X модели
        if (Math.hypot(hd[0], hd[1]) > 0.3) m.rotateY((float) (Math.atan2(hd[1], hd[0]) - Math.PI));
        for (BBRender.Loaded l : it.bb) BBRender.emit(l, new Matrix4f(m), null, vcp, light, 0xFFFFFFFF, null);
    }
}
