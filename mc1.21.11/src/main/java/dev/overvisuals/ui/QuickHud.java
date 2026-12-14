package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Стиль HUD "Quick": компактные тёмные панели с мягким свечением цвета акцента,
 * списки "заголовок + строки" (белый текст слева, серый справа) и плашка-ватермарка с разделителями "»".
 * Все размеры - в единицах u (1u = 2 * масштаб элемента пикселей экрана), как у GUI-пикселя на 720p.
 */
public final class QuickHud {
    private QuickHud() {}

    static final float TEXT = 7, ICON = 8, HEADER = 16, ROW = 11, PAD = 6, RADIUS = 4.5f;
    static final int LEFT = 0xFFECECF0, RIGHT = 0xFF96969E, LEVEL = 0xFFEB3C46;

    /** Включён ли стиль Quick (настройка "Стиль HUD" в настройках меню). */
    public static boolean on() { return Modules.MENU.i("hud") == 0; }

    static float dt = 0.016f;

    static Fonts.Atlas font(float u) { return Fonts.get(Math.max(6, Math.round(TEXT * u))); }

    static float unit(MinecraftClient mc, Module m) { return Hud.scale(mc, m) * 2f; }

    /** Второй цвет темы: акцент, сдвинутый к холодному оттенку (для переливов). */
    static int accent2() {
        int a = Theme.accent();
        float[] hsb = java.awt.Color.RGBtoHSB(a >> 16 & 255, a >> 8 & 255, a & 255, null);
        if (hsb[1] < 0.08f) return Draw.lerpColor(a, 0xFF8A8A96, 0.5f);
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hsb[0] + 0.09f, hsb[1], Math.max(0.55f, hsb[2] * 0.85f));
    }

    /** Фон панели: тёмная подложка 40% поверх затемнения, мягкое двухцветное свечение и тонкая кромка. */
    static void panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, float a) {
        int c1 = Theme.accent(), c2 = accent2();
        float g = 8 * s * Math.max(0.6f, Math.min(1f, h / (30 * s)));
        // "орбитальное" свечение: слой первого цвета смещён влево-вверх, второго - вправо-вниз
        for (int i = 4; i >= 1; i--) {
            float e = g * i / 4f, k = a * 0.3f * 0.16f * (5 - i) / 4f;
            Draw.round(ctx, x - e - s, y - e - s * 0.5f, w + e * 2, h + e * 2, r + e, Draw.alpha(c1, k));
            Draw.round(ctx, x - e + s, y - e + s * 0.5f, w + e * 2, h + e * 2, r + e, Draw.alpha(c2, k));
        }
        Draw.round(ctx, x, y, w, h, r, Draw.alpha(0xFF0B0B0F, a * 0.78f));
        // лёгкий отсвет цвета акцента сверху, как от размытого фона
        Draw.gradient(ctx, x, y, w, h, r, Draw.alpha(c1, a * 0.09f), Draw.alpha(c2, a * 0.03f));
        Draw.outline(ctx, x, y, w, h, r, Math.max(1f, s * 0.5f), Draw.alpha(0xFFFFFFFF, a * 0.10f), Draw.alpha(0xFFFFFFFF, a * 0.04f));
    }

    // ===================== строки списков =====================
    /** Строка списка: слева текст (+ уровень красным), справа значение; lead - голова, эффект или предмет. */
    record Row(String left, String level, String right, int rightColor, Object lead, float k) {
        static Row of(String left, String right, float k) { return new Row(left, null, right, 0, null, k); }
    }

    private static final Map<Module, Float> WIDTH = new HashMap<>(), SHOW = new HashMap<>();

    private static float[] place(MinecraftClient mc, Module m, float w, float h) {
        float x = Hud.pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = Hud.pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        Hud.RECTS.put(m, new float[]{x, y, w, h});
        return new float[]{x, y};
    }

    private static float approach(Map<Module, Float> map, Module m, float target, float speed) {
        Float cur = map.get(m);
        float v = cur == null ? target : cur + (target - cur) * Math.min(1f, dt * speed);
        if (Math.abs(v - target) < 0.002f) v = target;
        map.put(m, v);
        return v;
    }

    /** Показывать пустой список, пока открыт чат или редактор HUD (чтобы его было видно и можно было двигать). */
    static boolean preview(MinecraftClient mc) { return mc.currentScreen instanceof ChatScreen || Hud.editing(); }

    /** Список с заголовком: значок + название, разделитель, строки. */
    static void list(DrawContext ctx, MinecraftClient mc, Module m, String icon, String title, List<Row> rows) {
        float show = approach(SHOW, m, rows.isEmpty() && !preview(mc) ? 0 : 1, 12);
        float u = unit(mc, m);
        Fonts.Atlas f = font(u);
        float tw = ICON * u + 4 * u + f.width(title);
        float rowsH = 0;
        for (Row r : rows) {
            float lw = (r.lead != null ? 12 * u : 0) + f.width(r.left) + (r.level != null ? 3 * u + f.width(r.level) : 0);
            float rw = r.right == null ? 0 : f.width(r.right) + 10 * u;
            tw = Math.max(tw, lw + rw);
            rowsH += ROW * u * r.k;
        }
        float target = Math.max(80 * u, tw + PAD * u * 2);
        float w = approach(WIDTH, m, target, 14);
        float h = HEADER * u + rowsH + (rows.isEmpty() ? 0 : 3 * u);
        float[] p = place(mc, m, w, h);
        if (show <= 0.02f) return;
        float x = p[0], y = p[1], a = m.f("alpha") / 100f * show;
        Draw.begin(ctx);
        float base = Draw.fade;
        Draw.fade = base * show;
        panel(ctx, x, y, w, h, RADIUS * u, u / 2, a);
        // заголовок
        int ac = Theme.accent();
        icon(ctx, icon, x + PAD * u + ICON * u / 2, y + HEADER * u / 2, ICON * u / 2, ac);
        Draw.text(ctx, f, title, x + PAD * u + ICON * u + 4 * u, y + (HEADER * u - f.lineHeight) / 2f, 0xFFFFFFFF);
        if (!rows.isEmpty())
            Draw.round(ctx, x + PAD * u, y + HEADER * u - u * 0.5f, w - PAD * u * 2, Math.max(1, u * 0.5f), 0, Draw.alpha(0xFFFFFFFF, 0.08f));
        // строки
        ctx.enableScissor((int) x, (int) y, (int) Math.ceil(x + w), (int) Math.ceil(y + h));
        float ry = y + HEADER * u + 1.5f * u;
        for (Row r : rows) {
            float rh = ROW * u * r.k, cy = ry + rh / 2;
            Draw.fade = base * show * r.k;
            float tx = x + PAD * u;
            if (r.lead instanceof Identifier skin) {
                Draw.round(ctx, tx, cy - 4 * u, 8 * u, 8 * u, 1.5f * u, 0xFF2A2A30);
                Draw.face(ctx, skin, tx + 4 * u, cy, 4 * u);
                tx += 12 * u;
            } else if (r.lead instanceof StatusEffectInstance e) {
                HudElements.effectIcon(ctx, e, tx - 0.5f * u, cy - 4.5f * u, 9 * u);
                tx += 12 * u;
            } else if (r.lead instanceof ItemStack st) {
                HudElements.item(ctx, st.copyWithCount(1), tx - 0.5f * u, cy - 4.5f * u, 9 * u / 16f, f);
                tx += 12 * u;
            }
            float ty = cy - f.lineHeight / 2f;
            Draw.text(ctx, f, r.left, tx, ty, LEFT);
            tx += f.width(r.left);
            if (r.level != null) Draw.text(ctx, f, r.level, tx + 3 * u, ty, LEVEL);
            if (r.right != null)
                Draw.text(ctx, f, r.right, x + w - PAD * u - f.width(r.right), ty, r.rightColor != 0 ? r.rightColor : RIGHT);
            ry += rh;
        }
        ctx.disableScissor();
        Draw.fade = base;
        Draw.end(ctx);
    }

    /** Простые значки заголовков, нарисованные примитивами. */
    static void icon(DrawContext ctx, String kind, float cx, float cy, float r, int c) {
        float lw = Math.max(1f, r * 0.28f);
        switch (kind) {
            case "potion" -> {
                Draw.circle(ctx, cx, cy + r * 0.25f, r * 0.68f, c);
                Draw.round(ctx, cx - r * 0.24f, cy - r * 0.95f, r * 0.48f, r * 0.8f, r * 0.1f, c);
                Draw.round(ctx, cx - r * 0.38f, cy - r * 1.02f, r * 0.76f, r * 0.24f, r * 0.1f, c);
                Draw.circle(ctx, cx - r * 0.2f, cy + r * 0.1f, r * 0.16f, 0x90000000);
            }
            case "keys" -> {
                Draw.round(ctx, cx - r, cy - r * 0.62f, r * 2, r * 1.24f, r * 0.3f, c);
                int hole = 0xC0000000;
                for (int i = 0; i < 3; i++) Draw.round(ctx, cx - r * 0.7f + i * r * 0.52f, cy - r * 0.32f, r * 0.34f, r * 0.24f, r * 0.06f, hole);
                Draw.round(ctx, cx - r * 0.5f, cy + r * 0.12f, r, r * 0.22f, r * 0.06f, hole);
            }
            case "clock" -> {
                Draw.circle(ctx, cx, cy, r * 0.95f, c);
                Draw.circle(ctx, cx, cy, r * 0.95f - lw * 1.4f, 0xE0101014);
                Draw.line(ctx, cx, cy, cx, cy - r * 0.55f, lw, c);
                Draw.line(ctx, cx, cy, cx + r * 0.4f, cy + r * 0.12f, lw, c);
            }
            case "staff" -> {
                // щит
                Draw.poly(ctx, new float[]{cx - r * 0.85f, cx, cx + r * 0.85f, cx + r * 0.75f, cx, cx - r * 0.75f},
                        new float[]{cy - r * 0.6f, cy - r, cy - r * 0.6f, cy + r * 0.25f, cy + r, cy + r * 0.25f}, c);
                Draw.circle(ctx, cx, cy - r * 0.1f, r * 0.28f, 0xC0000000);
            }
            case "server" -> {
                Draw.round(ctx, cx - r, cy - r * 0.9f, r * 2, r * 0.8f, r * 0.2f, c);
                Draw.round(ctx, cx - r, cy + r * 0.1f, r * 2, r * 0.8f, r * 0.2f, c);
                Draw.circle(ctx, cx + r * 0.55f, cy - r * 0.5f, r * 0.14f, 0xC0000000);
                Draw.circle(ctx, cx + r * 0.55f, cy + r * 0.5f, r * 0.14f, 0xC0000000);
            }
            default -> Hud.logo(ctx, cx, cy, r * 0.9f, r / 5f, c);
        }
    }

    // ===================== Watermark =====================
    /** Плашка высотой 16u: значок, название клиента цветом акцента и части через "»". */
    static void watermark(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.WATERMARK;
        float u = unit(mc, m);
        Fonts.Atlas f = font(u);
        String title = m.get("title").text.isBlank() ? "Over Visuals" : m.get("title").text;
        List<String[]> parts = new ArrayList<>(); // {значение, подпись}
        if (m.on("nick")) parts.add(new String[]{mc.player.getName().getString(), null});
        if (m.on("fps")) parts.add(new String[]{"Fps", String.valueOf(mc.getCurrentFps())});
        if (m.on("ping") && !mc.isInSingleplayer() && mc.getNetworkHandler() != null) {
            PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (e != null) parts.add(new String[]{"Ping", String.valueOf(e.getLatency())});
        }
        if (m.on("server")) parts.add(new String[]{mc.isInSingleplayer() || mc.getCurrentServerEntry() == null
                ? "Одиночная игра" : mc.getCurrentServerEntry().address, null});
        parts.add(new String[]{java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), null});
        if (!m.on("time")) parts.remove(parts.size() - 1);
        String sep = "»";
        float gap = 4 * u;
        float w = PAD * u + ICON * u + 4 * u + f.width(title);
        for (String[] p : parts) w += gap * 2 + f.width(sep) + f.width(p[0]) + (p[1] != null ? 2.5f * u + f.width(p[1]) : 0);
        w += PAD * u;
        float h = HEADER * u;
        float[] pp = place(mc, m, w, h);
        float x = pp[0], y = pp[1], a = m.f("alpha") / 100f;
        int ac = Theme.accent();
        Draw.begin(ctx);
        panel(ctx, x, y, w, h, RADIUS * u, u / 2, a);
        float cy = y + h / 2, ty = cy - f.lineHeight / 2f, tx = x + PAD * u;
        Hud.logo(ctx, tx + ICON * u / 2, cy, ICON * u / 2 * 0.9f, u * 0.45f, ac);
        tx += ICON * u + 4 * u;
        Draw.text(ctx, f, title, tx, ty, ac);
        tx += f.width(title);
        for (String[] p : parts) {
            tx += gap;
            Draw.text(ctx, f, sep, tx, ty, 0xFF6E6E78);
            tx += f.width(sep) + gap;
            if (p[1] != null) {
                Draw.text(ctx, f, p[0], tx, ty, LEFT);
                tx += f.width(p[0]) + 2.5f * u;
                Draw.text(ctx, f, p[1], tx, ty, RIGHT);
                tx += f.width(p[1]);
            } else {
                Draw.text(ctx, f, p[0], tx, ty, LEFT);
                tx += f.width(p[0]);
            }
        }
        Draw.end(ctx);
        Island.plate(ctx, mc, m, Hud.scale(mc, m), x + w / 2, y + h, w);
    }

    // ===================== ArrayList =====================
    private static final Map<Module, Float> SLIDE = new HashMap<>();

    /** Список модулей: отдельные строки по 11u, цвет текста - перелив темы, смешанный с белым. */
    static void arrayList(DrawContext ctx, MinecraftClient mc) {
        Module m = Modules.ARRAY_LIST;
        float u = unit(mc, m);
        Fonts.Atlas f = font(u);
        List<Module> list = new ArrayList<>();
        for (Module mod : Modules.ALL) {
            if (mod == Modules.MENU || mod == m || mod.hidden) continue;
            float v = SLIDE.getOrDefault(mod, 0f);
            v += ((mod.enabled ? 1f : 0f) - v) * Math.min(1f, dt * 12f);
            SLIDE.put(mod, v);
            if (v > 0.02f) list.add(mod);
        }
        list.sort((a, b) -> Float.compare(f.width(b.name), f.width(a.name)));
        float pad = 4 * u, row = ROW * u;
        float maxW = f.width("ArrayList") + pad * 2;
        for (Module mod : list) maxW = Math.max(maxW, f.width(mod.name) + pad * 2);
        float h = 0;
        for (Module mod : list) h += row * ease(SLIDE.get(mod));
        float[] p = place(mc, m, maxW, Math.max(row, h));
        float x = p[0], y = p[1], a = m.f("alpha") / 100f;
        boolean right = x + maxW / 2 > mc.getWindow().getFramebufferWidth() / 2f;
        int c1 = Theme.accent(), c2 = m.color();
        long t = System.currentTimeMillis();
        Draw.begin(ctx);
        float base = Draw.fade, ry = y;
        for (int i = 0; i < list.size(); i++) {
            Module mod = list.get(i);
            float e = ease(SLIDE.get(mod));
            float tw = f.width(mod.name) + pad * 2;
            float rx = right ? x + maxW - tw + (1 - e) * tw * 0.6f : x - (1 - e) * tw * 0.6f;
            Draw.fade = base * e;
            Draw.round(ctx, rx, ry, tw, row * e, 2 * u, Draw.alpha(0xFF0B0B0F, a * 0.62f));
            Draw.round(ctx, right ? rx + tw - u : rx, ry + 2 * u, u, Math.max(0, row * e - 4 * u), u / 2, Draw.alpha(c2, a * 0.9f));
            // перелив двух цветов темы по строкам, сдвигается со временем
            float k = (float) (0.5 + 0.5 * Math.sin(i * 0.45 - t / 600.0));
            int col = Draw.lerpColor(Draw.lerpColor(c1, c2, k), 0xFFFFFFFF, 0.35f);
            Draw.text(ctx, f, mod.name, rx + pad, ry + (row * e - f.lineHeight) / 2f, col);
            ry += row * e;
        }
        Draw.fade = base;
        Draw.end(ctx);
    }

    private static float ease(float v) { return 1 - (1 - v) * (1 - v); }

    // ===================== Potions =====================
    static void potions(DrawContext ctx, MinecraftClient mc) {
        List<StatusEffectInstance> effects = new ArrayList<>(mc.player.getStatusEffects());
        effects.sort((a, b) -> Integer.compare(b.getDuration(), a.getDuration()));
        List<Row> rows = new ArrayList<>();
        for (StatusEffectInstance e : effects) {
            String name = e.getEffectType().value().getName().getString();
            String level = e.getAmplifier() > 0 ? String.valueOf(e.getAmplifier() + 1) : null;
            String time;
            if (e.isInfinite()) time = "**:**";
            else {
                int sec = Math.max(0, e.getDuration() / 20);
                time = String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
            }
            boolean ending = !e.isInfinite() && e.getDuration() < 200;
            rows.add(new Row(name, level, time, ending ? LEVEL : 0, e, 1));
        }
        list(ctx, mc, Modules.POTIONS, "potion", "Potions", rows);
    }

    // ===================== Cooldowns =====================
    private static final Map<String, float[]> RATE = new HashMap<>(); // {прошлый прогресс, скорость в секунду}

    /** p - насколько откат прошёл (0..1). Оставшееся время оцениваем по скорости изменения. */
    static void cooldowns(DrawContext ctx, MinecraftClient mc, List<Object[]> items) {
        List<Row> rows = new ArrayList<>();
        java.util.Set<String> alive = new java.util.HashSet<>();
        for (Object[] it : items) {
            String name = (String) it[1];
            float p = (float) it[2];
            Float known = it.length > 3 ? (Float) it[3] : null;
            alive.add(name);
            float[] st = RATE.computeIfAbsent(name, k -> new float[]{p, 0});
            if (p > st[0] && dt > 0) st[1] = st[1] == 0 ? (p - st[0]) / dt : st[1] + ((p - st[0]) / dt - st[1]) * 0.1f;
            st[0] = p;
            float left = known != null ? known : st[1] > 0.0001f ? (1 - p) / st[1] : -1;
            String nm = name.length() > 20 ? name.substring(0, 18) + "..." : name;
            rows.add(new Row(nm, null, left < 0 ? "..." : String.format(Locale.ROOT, "%.1fs", left), 0, it[0], 1));
        }
        RATE.keySet().retainAll(alive);
        list(ctx, mc, Modules.COOLDOWNS, "clock", "Cooldowns", rows);
    }

    // ===================== Hotkeys =====================
    private static final Map<Module, Float> KEY_ANIM = new HashMap<>();

    static void hotkeys(DrawContext ctx, MinecraftClient mc) {
        List<Row> rows = new ArrayList<>();
        for (Module mod : Modules.ALL) {
            boolean show = mod.key != -1 && mod.enabled && mod != Modules.MENU;
            float v = KEY_ANIM.getOrDefault(mod, 0f);
            v += ((show ? 1f : 0f) - v) * Math.min(1f, dt * 12f);
            if (v < 0.01f) v = 0;
            KEY_ANIM.put(mod, v);
            if (v > 0.01f && mod.key != -1) rows.add(Row.of(mod.name, "[" + keyName(mod.key) + "]", ease(v)));
        }
        list(ctx, mc, Modules.HOTKEYS, "keys", "Hotkeys", rows);
    }

    static String keyName(int k) {
        if (k <= -100) return switch (-100 - k) { case 0 -> "ЛКМ"; case 1 -> "ПКМ"; case 2 -> "СКМ"; default -> "M" + (-99 - k); };
        return net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(k).getLocalizedText().getString();
    }

    // ===================== Staff List =====================
    /** Модераторы и прочий персонал сервера - по префиксу в табе. */
    private static final Pattern STAFF = Pattern.compile(".*(\\bmod|\\badm|\\bhelp|модер|хелп|помощ|админ|владел|owner|куратор|curat"
            + "|\\bdev\\b|разраб|\\bsupp|саппорт|стажер|стажёр|сотрудник|staff|\\bgm\\b).*");
    private static final Map<String, Long> SEEN = new HashMap<>();

    static void staff(DrawContext ctx, MinecraftClient mc) {
        List<Row> rows = new ArrayList<>();
        long now = System.currentTimeMillis();
        java.util.Set<String> online = new java.util.HashSet<>();
        if (mc.getNetworkHandler() != null) {
            for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
                if (e.getDisplayName() == null) continue;
                String name = dev.overvisuals.Compat.name(e);
                if (name == null || name.equals(mc.player.getName().getString())) continue;
                String shown = e.getDisplayName().getString().toLowerCase(Locale.ROOT);
                if (!STAFF.matcher(shown.replace(name.toLowerCase(Locale.ROOT), "")).matches()) continue;
                online.add(name);
                long first = SEEN.computeIfAbsent(name, k -> now);
                long sec = (now - first) / 1000;
                String time = sec >= 3600 ? sec / 3600 + "ч " + sec / 60 % 60 + "м" : sec >= 60 ? sec / 60 + "м " + sec % 60 + "с" : sec + "с";
                rows.add(new Row(name, null, time, 0, dev.overvisuals.Compat.skin(e), 1));
                if (rows.size() >= Modules.STAFF.i("max")) break;
            }
        }
        SEEN.keySet().retainAll(online);
        if (rows.isEmpty() && Hud.editing())
            rows.add(new Row("Модератор", null, "1м 20с", 0, dev.overvisuals.Compat.skin(mc.player), 1));
        list(ctx, mc, Modules.STAFF, "staff", "Staff", rows);
    }

    // ===================== Server Info =====================
    static void server(DrawContext ctx, MinecraftClient mc, List<String[]> lines) {
        List<Row> rows = new ArrayList<>();
        for (String[] l : lines) {
            int vc = 0;
            if (l[0].equals("TPS")) {
                double v = Island.Tps.get();
                vc = v >= 18 ? 0xFF5BE37D : v >= 13 ? 0xFFFFC93A : 0xFFFF5A5A;
            }
            rows.add(new Row(l[0], null, l[1], vc, null, 1));
        }
        list(ctx, mc, Modules.SERVER_INFO, "server", "Server", rows);
    }

    // ===================== Info: островки "значение + подпись" =====================
    /** chips: {значение, подпись}; раскладка в два ряда, как у обычного Info. */
    static void info(DrawContext ctx, MinecraftClient mc, Module m, List<String[]> chips, float[] anchor) {
        float u = unit(mc, m);
        Fonts.Atlas f = font(u);
        float ch = 14 * u, gap = 3 * u, padX = 5 * u;
        int firstRow = (chips.size() + 1) / 2;
        float[] widths = new float[chips.size()];
        float row1 = 0, row2 = 0;
        for (int i = 0; i < chips.size(); i++) {
            String[] c = chips.get(i);
            widths[i] = padX * 2 + f.width(c[0]) + (c[1].isEmpty() ? 0 : 3 * u + f.width(c[1]));
            if (i < firstRow) row1 += widths[i] + (i > 0 ? gap : 0);
            else row2 += widths[i] + (i > firstRow ? gap : 0);
        }
        float w = Math.max(row1, row2), h = chips.size() > 1 ? ch * 2 + gap : ch;
        float x, y;
        if (anchor != null) {
            x = anchor[0];
            y = anchor[1] + anchor[3] + gap + h > mc.getWindow().getFramebufferHeight() ? anchor[1] - gap - h : anchor[1] + anchor[3] + gap;
            Hud.RECTS.put(m, new float[]{x, y, w, h});
        } else {
            float[] p = place(mc, m, w, h);
            x = p[0];
            y = p[1];
        }
        float a = m.f("alpha") / 100f;
        int ac = Theme.accent();
        Draw.begin(ctx);
        float cx = x, cy = y;
        for (int i = 0; i < chips.size(); i++) {
            if (i == firstRow) {
                cx = x;
                cy = y + ch + gap;
            }
            String[] c = chips.get(i);
            panel(ctx, cx, cy, widths[i], ch, RADIUS * u, u / 2, a);
            float ty = cy + (ch - f.lineHeight) / 2f;
            Draw.text(ctx, f, c[0], cx + padX, ty, 0xFFFFFFFF);
            if (!c[1].isEmpty()) Draw.text(ctx, f, c[1], cx + padX + f.width(c[0]) + 3 * u, ty, ac);
            cx += widths[i] + gap;
        }
        Draw.end(ctx);
    }
}
