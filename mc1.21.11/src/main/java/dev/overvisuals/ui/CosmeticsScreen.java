package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import dev.overvisuals.core.Setting;
import dev.overvisuals.cos.Cos;
import dev.overvisuals.visual.BodyParts;
import dev.overvisuals.visual.Weapons;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;

import java.util.*;

/**
 * Гардероб: слоты слева, поиск сверху, плитки с 3D-видом предметов, страницы.
 * Нажатие на плитку надевает предмет, повторное - снимает. Отдельная вкладка - ножи CS вместо мечей.
 */
public class CosmeticsScreen extends Screen {
    private static final String KNIVES = "Ножи CS", PARTS = "Части тела";
    private static int tab = 0; // 0..Slot.length-1 - слоты, Slot.length - ножи, Slot.length + 1 - части тела
    private static String query = "";
    private static int page = 0;
    /** Вкладка «Оружие»: для какого предмета показывать скины (null - все). */
    private static Cos.Kind kindFilter = null;
    private boolean dragSize;

    private final Map<String, Float> anim = new HashMap<>();
    private final long opened = System.nanoTime();
    private float s, mx, my, dt;
    private long last = System.nanoTime();
    private int loadsThisFrame;

    public CosmeticsScreen() {
        super(Text.literal("Гардероб"));
    }

    /** Открыть сразу на слоте (null - вкладка ножей). */
    public CosmeticsScreen(Cos.Slot start) {
        this();
        int t = start == null ? Cos.Slot.values().length : start.ordinal();
        if (t != tab) page = 0;
        tab = t;
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (net.minecraft.client.MinecraftClient.getInstance().world == null) MainMenu.sky(context, width, height);
        context.fill(0, 0, width, height, 0x88000000);
    }

    private static Cos.Slot slot() { return tab < Cos.Slot.values().length ? Cos.Slot.values()[tab] : null; }

    private List<Cos.Entry> items() {
        Cos.Slot sl = slot();
        if (sl == null) return List.of();
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<Cos.Entry> out = new ArrayList<>();
        for (Cos.Entry e : Cos.BY_SLOT.get(sl)) {
            if (!q.isEmpty() && !e.name().toLowerCase(Locale.ROOT).contains(q)) continue;
            if (sl == Cos.Slot.WEAPON && kindFilter != null && Cos.kind(e) != kindFilter) continue;
            out.add(e);
        }
        return out;
    }

    // ---------- части тела ----------
    private static boolean parts() { return tab == Cos.Slot.values().length + 1; }

    private float[] partRow(int i) { return new float[]{gridX(), top() + (100 + i * 50 + (i == 6 ? 14 : 0)) * s, 300 * s, 42 * s}; }

    private float dollX() { return gridX() + 495 * s; }

    private float dollY() { return top() + (WIN_H - 78) * s; }

    private float dollH() { return 380 * s; }

    private float dollYaw() { return Math.max(-0.45f, Math.min(0.45f, (mx - dollX()) / (420 * s))); }

    private boolean flip(int part) {
        BodyParts.toggle(part);
        Config.save();
        return true;
    }

    private void partsView(DrawContext ctx, Fonts.Atlas f, Fonts.Atlas small) {
        Draw.text(ctx, f, "Нажмите на часть тела, чтобы убрать или вернуть её", gridX(), top() + 72 * s, 0xFF9A9AA2);
        int over = MenuDoll.partAt((mx - dollX()) / dollH(), (dollY() - my) / dollH(), false);
        for (int i = 0; i < 7; i++) {
            float[] r = partRow(i);
            float h = animate("bp" + i, inside(r) || i == over);
            Draw.round(ctx, r[0], r[1], r[2], r[3], 10 * s, Draw.lerpColor(Theme.card(), Theme.hover(), h));
            boolean off = i < 6 && BodyParts.hidden(i);
            String state = i == 6 ? (Modules.BODY_PARTS.i("who") == 1 ? "У всех игроков" : "Только у меня") : off ? "Убрана" : "На месте";
            Draw.text(ctx, f, i == 6 ? "У кого" : BodyParts.NAMES[i], r[0] + 16 * s, r[1] + (r[3] - f.lineHeight) / 2f, off ? 0xFF77777E : 0xFFF5F5F5);
            Draw.text(ctx, small, state, r[0] + r[2] - 16 * s - small.width(state), r[1] + (r[3] - small.lineHeight) / 2f, off ? 0xFFFF6B5E : 0xFF9A9AA2);
        }
    }

    // ---------- раскладка ----------
    private float pw() { return MinecraftClient.getInstance().getWindow().getFramebufferWidth(); }

    private float ph() { return MinecraftClient.getInstance().getWindow().getFramebufferHeight(); }

    private static final float WIN_W = 900, WIN_H = 580, SIDE = 190, COLS = 5, ROWS = 3, GAP = 10;

    private float left() { return (pw() - WIN_W * s) / 2; }

    private float top() { return (ph() - WIN_H * s) / 2; }

    private float[] tabRect(int i) {
        // все вкладки помещаются в окно: шаг сжимается, если вкладок много
        float step = Math.min(40, (WIN_H - 74) / (Cos.Slot.values().length + 2f));
        return new float[]{left() + 14 * s, top() + 64 * s + i * step * s, (SIDE - 28) * s, (step - 5) * s};
    }

    private float gridX() { return left() + SIDE * s; }

    private float gridY() { return top() + 108 * s; }

    private float tileW() { return ((WIN_W - SIDE - 20) - GAP * (COLS - 1)) / COLS * s; }

    private float tileH() { return 128 * s; }

    private float[] tile(int i) {
        int c = i % (int) COLS, r = i / (int) COLS;
        return new float[]{gridX() + c * (tileW() + GAP * s), gridY() + r * (tileH() + GAP * s), tileW(), tileH()};
    }

    /** Есть ли справа от поиска отдельный элемент (выбор предмета или размер питомца). */
    private static boolean extra() { return slot() == Cos.Slot.WEAPON || slot() == Cos.Slot.PET || slot() == Cos.Slot.WRIST; }

    private float[] search() {
        float w = (WIN_W - SIDE - 20) * s;
        return new float[]{gridX(), top() + 62 * s, extra() ? w - 270 * s : w, 34 * s};
    }

    private float[] extraRect() { return new float[]{gridX() + (WIN_W - SIDE - 20 - 260) * s, top() + 62 * s, 260 * s, 34 * s}; }

    /** Виды предметов, для которых есть скины (по порядку). */
    private static List<Cos.Kind> kinds() {
        List<Cos.Kind> out = new ArrayList<>();
        Set<Cos.Kind> have = EnumSet.noneOf(Cos.Kind.class);
        for (Cos.Entry e : Cos.BY_SLOT.get(Cos.Slot.WEAPON)) have.add(Cos.kind(e));
        for (Cos.Kind k : Cos.Kind.values()) if (have.contains(k)) out.add(k);
        return out;
    }

    /** Для проверки: выбрать вид предмета по имени ("" - все). */
    public static void debugKind(String k) {
        kindFilter = k.isEmpty() ? null : Cos.Kind.valueOf(k);
        page = 0;
    }

    private static void stepKind(int d) {
        List<Cos.Kind> ks = kinds();
        int i = kindFilter == null ? -1 : ks.indexOf(kindFilter);
        i += d;
        if (i < -1) i = ks.size() - 1;
        if (i >= ks.size()) i = -1;
        kindFilter = i < 0 ? null : ks.get(i);
        page = 0;
    }

    private static int countKind(Cos.Kind k) {
        int n = 0;
        for (Cos.Entry e : Cos.BY_SLOT.get(Cos.Slot.WEAPON)) if (k == null || Cos.kind(e) == k) n++;
        return n;
    }

    private float[] pager(int i) { // 0 - назад, 1 - вперёд
        float y = top() + WIN_H * s - 44 * s;
        return new float[]{gridX() + (i == 0 ? 0 : 150 * s), y, 34 * s, 30 * s};
    }

    private float[] bottom(int i) { // 0 - снять, 1 - назад, 2 - редактор
        float y = top() + WIN_H * s - 44 * s, w = 110 * s;
        int pos = i == 2 ? 0 : i + 1;
        return new float[]{left() + WIN_W * s - 20 * s - (3 - pos) * (w + 10 * s) + 10 * s, y, w, 30 * s};
    }

    private boolean inside(float[] r) { return mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]; }

    private float animate(String key, boolean on) {
        float v = anim.getOrDefault(key, 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 14f);
        anim.put(key, v);
        return v;
    }

    private int perPage() { return (int) (COLS * ROWS); }

    private int pages(int n) { return Math.max(1, (n + perPage() - 1) / perPage()); }

    private static String fit(Fonts.Atlas f, String s, float w) {
        if (f.width(s) <= w) return s;
        while (s.length() > 1 && f.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    // ---------- отрисовка ----------
    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        double gs = mc.getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        s = Math.min(pw() / (WIN_W + 20), ph() / (WIN_H + 20)) * Math.max(0.5f, Modules.MENU.f("menuScale") / 100f);
        s = Math.min(s, Math.min(pw() / (WIN_W + 20), ph() / (WIN_H + 20)));
        float show = Math.min(1f, (now - opened) / 2.2e8f);
        Fonts.Atlas title = Fonts.get(Math.round(20 * s)), f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(11 * s));
        int accent = Theme.accent();

        Draw.begin(ctx);
        Draw.fade = show;
        Theme.window(ctx, left(), top(), WIN_W * s, WIN_H * s, 16 * s, s);
        Draw.round(ctx, left(), top(), SIDE * s - 6 * s, WIN_H * s, 16 * s, Draw.alpha(0xFF000000, 0.25f));
        Draw.text(ctx, title, "Гардероб", left() + 22 * s, top() + 20 * s, 0xFFF5F5F5);
        // слоты
        Cos.Slot[] slots = Cos.Slot.values();
        for (int i = 0; i <= slots.length + 1; i++) {
            float[] r = tabRect(i);
            boolean active = tab == i;
            float h = animate("tab" + i, inside(r));
            if (active) Draw.round(ctx, r[0], r[1], r[2], r[3], 10 * s, 0xFFF5F5F5);
            else Draw.round(ctx, r[0], r[1], r[2], r[3], 9 * s, Draw.alpha(Theme.hover(), h));
            String name = i < slots.length ? slots[i].title : i == slots.length ? KNIVES : PARTS;
            Draw.text(ctx, f, name, r[0] + 14 * s, r[1] + (r[3] - f.lineHeight) / 2f, active ? 0xFF0B0B0C : 0xFFB8B8BE);
            boolean worn = i < slots.length ? (slots[i] == Cos.Slot.WEAPON ? Cos.anySkin() : Cos.selected(slots[i]) != null)
                    : i > slots.length ? BodyParts.any() : Weapons.skin() > 0 || Modules.COSMETICS.i("weapon") > 0;
            if (worn) Draw.circle(ctx, r[0] + r[2] - 14 * s, r[1] + r[3] / 2, 3.5f * s, active ? 0xFF0B0B0C : 0xFFF5F5F5);
        }
        if (tab < slots.length) {
            // поиск
            float[] sr = search();
            Draw.round(ctx, sr[0], sr[1], sr[2], sr[3], 10 * s, Theme.card());
            String shown = query.isEmpty() ? "Поиск по названию..." : query + ((now / 500_000_000L) % 2 == 0 ? "|" : "");
            Draw.text(ctx, f, fit(f, shown, sr[2] - 24 * s), sr[0] + 12 * s, sr[1] + (sr[3] - f.lineHeight) / 2f,
                    query.isEmpty() ? 0xFF77777E : 0xFFF5F5F5);
            if (extra()) {
                float[] er = extraRect();
                Draw.round(ctx, er[0], er[1], er[2], er[3], 10 * s, Theme.card());
                if (slot() == Cos.Slot.WEAPON) {
                    // < Кирки 64 >
                    float hl = animate("kl", inside(new float[]{er[0], er[1], 34 * s, er[3]})),
                            hr = animate("kr", inside(new float[]{er[0] + er[2] - 34 * s, er[1], 34 * s, er[3]}));
                    Draw.round(ctx, er[0] + 3 * s, er[1] + 3 * s, 28 * s, er[3] - 6 * s, 8 * s, Draw.alpha(Theme.hover(), 0.4f + 0.6f * hl));
                    Draw.round(ctx, er[0] + er[2] - 31 * s, er[1] + 3 * s, 28 * s, er[3] - 6 * s, 8 * s, Draw.alpha(Theme.hover(), 0.4f + 0.6f * hr));
                    Draw.text(ctx, f, "<", er[0] + 17 * s - f.width("<") / 2, er[1] + (er[3] - f.lineHeight) / 2f, 0xFFF5F5F5);
                    Draw.text(ctx, f, ">", er[0] + er[2] - 17 * s - f.width(">") / 2, er[1] + (er[3] - f.lineHeight) / 2f, 0xFFF5F5F5);
                    String lbl = (kindFilter == null ? "Все предметы" : kindFilter.title) + "  " + countKind(kindFilter);
                    lbl = fit(f, lbl, er[2] - 80 * s);
                    Draw.text(ctx, f, lbl, er[0] + (er[2] - f.width(lbl)) / 2, er[1] + (er[3] - f.lineHeight) / 2f, 0xFFF5F5F5);
                } else if (slot() == Cos.Slot.WRIST) {
                    // вторая рука с часами, когда в основной предмет
                    boolean on = Modules.COSMETICS.on("watchhand");
                    Draw.text(ctx, small, "Рука с часами", er[0] + 12 * s, er[1] + (er[3] - small.lineHeight) / 2f, 0xFFB8B8BE);
                    String st = on ? "Видна с предметом" : "Только пустая";
                    Draw.text(ctx, small, st, er[0] + er[2] - 12 * s - small.width(st), er[1] + (er[3] - small.lineHeight) / 2f, on ? 0xFFF5F5F5 : 0xFF77777E);
                } else {
                    // размер питомца
                    Setting sz = Modules.PET.get("size");
                    float t = (float) ((sz.value - sz.min) / (sz.max - sz.min));
                    String lbl = "Размер " + Math.round(sz.value) + "%";
                    Draw.text(ctx, small, lbl, er[0] + 12 * s, er[1] + (er[3] - small.lineHeight) / 2f, 0xFFB8B8BE);
                    float tx = er[0] + 98 * s, tw = er[2] - 112 * s, ty = er[1] + er[3] / 2;
                    if (dragSize) {
                        double v = sz.min + Math.max(0, Math.min(1, (mx - tx) / tw)) * (sz.max - sz.min);
                        sz.value = Math.round(v / sz.step) * sz.step;
                    }
                    Draw.round(ctx, tx, ty - 2 * s, tw, 4 * s, 2 * s, 0xFF2A2A30);
                    Draw.round(ctx, tx, ty - 2 * s, tw * t, 4 * s, 2 * s, 0xFFF5F5F5);
                    Draw.circle(ctx, tx + tw * t, ty, 6.5f * s, 0xFFF5F5F5);
                }
            }
            if (slot() == Cos.Slot.ELYTRA || slot() == Cos.Slot.WEAPON) {
                String hint = slot() == Cos.Slot.ELYTRA ? "Видно, когда надеты элитры"
                        : "Свой скин для каждого предмета";
                hint = fit(small, hint, bottom(2)[0] - pager(1)[0] - 56 * s);
                Draw.text(ctx, small, hint, pager(1)[0] + 46 * s, pager(0)[1] + (30 * s - small.lineHeight) / 2, 0xFF77777E);
            }
        } else if (parts()) partsView(ctx, f, small);
        else {
            Draw.text(ctx, f, "Нож заменяет любой меч в руке: доставание, осмотр (R), удары как в CS", gridX(),
                    top() + 72 * s, 0xFF9A9AA2);
        }
        // плитки
        List<Cos.Entry> list = items();
        int count = parts() ? 0 : tab < slots.length ? list.size() : Weapons.NAMES.length - 1;
        page = Math.max(0, Math.min(page, pages(count) - 1));
        int from = page * perPage();
        Cos.Entry worn = slot() == null ? null : Cos.selected(slot());
        boolean skins = slot() == Cos.Slot.WEAPON;
        for (int i = 0; i < perPage() && from + i < count; i++) {
            float[] r = tile(i);
            float h = animate("t" + tab + ":" + (from + i), inside(r));
            float lift = h * 3 * s;
            boolean on;
            String name;
            if (tab < slots.length) {
                Cos.Entry e = list.get(from + i);
                on = skins ? Cos.wornSkin(e) : Cos.isWorn(slot(), e);
                name = e.name();
            } else {
                on = Modules.COSMETICS.i("weapon") == from + i + 1;
                name = Weapons.NAMES[from + i + 1];
            }
            Draw.round(ctx, r[0], r[1] - lift, r[2], r[3], 12 * s, Draw.lerpColor(Theme.card(), Theme.hover(), h));
            if (on) Draw.outline(ctx, r[0], r[1] - lift, r[2], r[3], 12 * s, 2 * s, accent, Draw.alpha(accent, 0.6f));
            String nm = fit(f, name, r[2] - 16 * s);
            Draw.text(ctx, f, nm, r[0] + (r[2] - f.width(nm)) / 2, r[1] - lift + r[3] - f.lineHeight - 10 * s,
                    on ? 0xFFFFFFFF : 0xFFB8B8BE);
            if (tab == slots.length) {
                Identifier icon = Weapons.icon(from + i + 1);
                float iw = r[2] - 30 * s, ih = iw / 2;
                if (icon != null) Draw.image(ctx, icon, r[0] + 15 * s, r[1] - lift + (r[3] - ih) / 2 - 8 * s, iw, ih, 0,
                        (px, py) -> new float[]{(px - (r[0] + 15 * s)) / iw, (py - (r[1] - lift + (r[3] - ih) / 2 - 8 * s)) / ih}, 0xFFFFFFFF);
            }
        }
        // страницы
        if (!parts()) for (int i = 0; i < 2; i++) {
            float[] r = pager(i);
            float h = animate("pg" + i, inside(r));
            Draw.round(ctx, r[0], r[1], r[2], r[3], 9 * s, Draw.lerpColor(Theme.card(), Theme.hover(), h));
            String a = i == 0 ? "<" : ">";
            Draw.text(ctx, title, a, r[0] + (r[2] - title.width(a)) / 2, r[1] + (r[3] - title.lineHeight) / 2f, 0xFFF5F5F5);
        }
        String pg = (page + 1) + " / " + pages(count) + "   (" + count + ")";
        if (!parts()) Draw.text(ctx, small, pg, pager(0)[0] + 44 * s, pager(0)[1] + (30 * s - small.lineHeight) / 2, 0xFFB8B8BE);
        String[] labels = {parts() ? "Вернуть всё" : "Снять", "Назад", "Редактор"};
        for (int i = 0; i < 3; i++) {
            if (i == 2 && mc.player == null) continue; // редактору нужен игрок в мире
            float[] r = bottom(i);
            float h = animate("b" + i, inside(r));
            Draw.round(ctx, r[0], r[1], r[2], r[3], 9 * s, Draw.lerpColor(Theme.card(), Theme.hover(), h));
            Draw.text(ctx, f, labels[i], r[0] + (r[2] - f.width(labels[i])) / 2, r[1] + (r[3] - f.lineHeight) / 2f, 0xFFF5F5F5);
        }
        Draw.fade = 1f;
        Draw.end(ctx);
        if (parts()) MenuDoll.show(ctx, MenuDoll.figure(dollX(), dollY(), dollH() / 2, dollYaw()));

        // 3D-превью поверх плиток
        if (tab < slots.length && show > 0.3f) {
            loadsThisFrame = 0;
            previews.clear();
            double time = Cos.time();
            for (int i = 0; i < perPage() && from + i < count; i++) {
                float[] r = tile(i);
                float h = anim.getOrDefault("t" + tab + ":" + (from + i), 0f);
                icon(ctx, list.get(from + i), r[0] + r[2] / 2, r[1] - h * 3 * s + (r[3] - 26 * s) / 2 + 2 * s,
                        (r[2] - 22 * s) * (1 + 0.06f * h), (r[3] - 42 * s) * (1 + 0.06f * h), time * 0.8 + i * 0.7);
            }
            if (!previews.isEmpty())
                ctx.state.addSpecialElement(new dev.overvisuals.compat.CosPreview.State(
                        new java.util.ArrayList<>(previews), ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight()));
        }
    }

    private final java.util.List<dev.overvisuals.compat.CosPreview.Item> previews = new java.util.ArrayList<>();

    private void icon(DrawContext ctx, Cos.Entry e, float cx, float cy, float w, float h, double time) {
        if (!Cos.cached(e)) {
            if (loadsThisFrame >= 2) return; // загружаем не больше двух моделей за кадр, чтобы не было рывков
            loadsThisFrame++;
        }
        if (Cos.item(e) == null) return;
        previews.add(new dev.overvisuals.compat.CosPreview.Item(e, cx, cy, w, h, time));
    }

    // ---------- ввод ----------
    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click$, boolean doubled$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        if (button != 0) return true;
        Cos.Slot[] slots = Cos.Slot.values();
        for (int i = 0; i <= slots.length + 1; i++) {
            if (inside(tabRect(i))) {
                if (tab != i) page = 0;
                tab = i;
                return true;
            }
        }
        if (tab < slots.length && extra() && inside(extraRect())) {
            float[] er = extraRect();
            if (slot() == Cos.Slot.WEAPON) stepKind(mx < er[0] + er[2] / 2 ? -1 : 1);
            else if (slot() == Cos.Slot.WRIST) {
                Setting w = Modules.COSMETICS.get("watchhand");
                w.value = w.on() ? 0 : 1;
                Config.save();
            } else dragSize = true;
            return true;
        }
        if (parts()) {
            for (int i = 0; i < 6; i++) if (inside(partRow(i))) return flip(i);
            if (inside(partRow(6))) {
                Setting who = Modules.BODY_PARTS.get("who");
                who.value = 1 - who.i();
                Config.save();
                return true;
            }
            int hit = MenuDoll.partAt((mx - dollX()) / dollH(), (dollY() - my) / dollH(), false);
            if (hit >= 0) return flip(hit);
        }
        List<Cos.Entry> list = items();
        int count = parts() ? 0 : tab < slots.length ? list.size() : Weapons.NAMES.length - 1;
        int from = page * perPage();
        for (int i = 0; i < perPage() && from + i < count; i++) {
            if (!inside(tile(i))) continue;
            if (tab < slots.length) {
                Cos.Slot sl = slots[tab];
                Cos.Entry e = list.get(from + i);
                if (sl == Cos.Slot.WEAPON) Cos.wearSkin(e, !Cos.wornSkin(e));
                else Cos.toggle(sl, e);
                if (sl == Cos.Slot.PET) Modules.PET.enabled = true;
                else Modules.COSMETICS.enabled = true;
            } else {
                Setting w = Modules.COSMETICS.get("weapon");
                w.value = w.i() == from + i + 1 ? 0 : from + i + 1;
                Modules.COSMETICS.enabled = true;
            }
            Config.save();
            return true;
        }
        if (inside(pager(0))) page = Math.max(0, page - 1);
        else if (inside(pager(1))) page = Math.min(pages(count) - 1, page + 1);
        else if (inside(bottom(0))) {
            if (tab < slots.length && slots[tab] == Cos.Slot.WEAPON) Cos.clearSkins(kindFilter);
            else if (tab < slots.length) Cos.equip(slots[tab], null);
            else if (parts()) BodyParts.showAll();
            else Modules.COSMETICS.get("weapon").value = 0;
            Config.save();
        } else if (inside(bottom(1))) close();
        else if (inside(bottom(2)) && MinecraftClient.getInstance().player != null) MinecraftClient.getInstance().setScreen(new ModelEditorScreen(this));
        return true;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        if (dragSize) Config.save();
        dragSize = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        int count = parts() ? 0 : tab < Cos.Slot.values().length ? items().size() : Weapons.NAMES.length - 1;
        page = Math.max(0, Math.min(pages(count) - 1, page + (v < 0 ? 1 : -1)));
        return true;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input$) {
        char chr = (char) input$.codepoint();
        int modifiers = input$.modifiers();
        if (tab < Cos.Slot.values().length && chr >= ' ' && query.length() < 40) {
            query += chr;
            page = 0;
        }
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input$) {
        int keyCode = input$.key(), scanCode = input$.scancode(), modifiers = input$.modifiers();
        if (keyCode == 259 && !query.isEmpty()) { // Backspace
            query = query.substring(0, query.length() - 1);
            page = 0;
            return true;
        }
        if (keyCode == 262) page++; // стрелки листают страницы
        if (keyCode == 263) page = Math.max(0, page - 1);
        return super.keyPressed(input$);
    }

    @Override
    public void close() {
        Config.save();
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.setScreen(mc.world == null ? new MainMenu() : ClickGui.menu()); // из главного меню - обратно в него
    }
}
