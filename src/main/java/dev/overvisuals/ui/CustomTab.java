package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.BlankNumberFormat;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.scoreboard.number.StyledNumberFormat;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.text.TextVisitFactory;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** Custom Tab и Custom Scoreboard: свои панели и свой шрифт вместо ванильных, цвета сервера сохраняются. */
public final class CustomTab {
    private static final int WHITE = Hud.WHITE, GREY = Hud.GREY;
    private static final Comparator<ScoreboardEntry> ORDER = Comparator.comparingInt(ScoreboardEntry::value).reversed()
            .thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private CustomTab() {}

    // ---------------- цветной текст ----------------
    /** Кусок текста одного цвета. */
    public record Run(String text, int color) {}

    /** Разбивает Text (и §-коды внутри) на куски одного цвета. Каждая строка - отдельный список. */
    public static List<List<Run>> lines(StringVisitable text, int base) {
        List<List<Run>> out = new ArrayList<>();
        List<Run> line = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        int[] cur = {base};
        List<Run>[] ref = new List[]{line};
        TextVisitFactory.visitFormatted(text, Style.EMPTY, (idx, style, cp) -> {
            TextColor tc = style.getColor();
            int c = tc != null ? 0xFF000000 | tc.getRgb() : base;
            if (cp == '\n') {
                if (sb.length() > 0) ref[0].add(new Run(sb.toString(), cur[0]));
                sb.setLength(0);
                out.add(ref[0]);
                ref[0] = new ArrayList<>();
                return true;
            }
            if (c != cur[0] && sb.length() > 0) {
                ref[0].add(new Run(sb.toString(), cur[0]));
                sb.setLength(0);
            }
            cur[0] = c;
            sb.appendCodePoint(cp);
            return true;
        });
        if (sb.length() > 0) ref[0].add(new Run(sb.toString(), cur[0]));
        out.add(ref[0]);
        return out;
    }

    public static List<Run> line(StringVisitable text, int base) {
        List<List<Run>> l = lines(text, base);
        if (l.size() == 1) return l.get(0);
        List<Run> r = new ArrayList<>();
        for (List<Run> x : l) r.addAll(x);
        return r;
    }

    static float width(Fonts.Atlas f, List<Run> runs) {
        float w = 0;
        for (Run r : runs) w += f.width(dev.overvisuals.visual.PlayerUtils.protect(r.text));
        return w;
    }

    /** Слишком тёмные цвета сервера (чёрный, тёмно-синий) на тёмной панели не видно - чуть осветляем. */
    private static int readable(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        float l = (0.3f * r + 0.59f * g + 0.11f * b) / 255f;
        if (l >= 0.28f) return c;
        return Draw.lerpColor(c, 0xFF8B8B90, 0.55f);
    }

    static void draw(DrawContext ctx, Fonts.Atlas f, List<Run> runs, float x, float y, float alpha) {
        float cx = x;
        for (Run r : runs) {
            String t = dev.overvisuals.visual.PlayerUtils.protect(r.text);
            Draw.text(ctx, f, t, cx, y, Draw.alpha(readable(r.color), alpha));
            cx += f.width(t);
        }
    }

    private static boolean blank(List<Run> runs) {
        for (Run r : runs) if (!r.text.isBlank()) return false;
        return true;
    }

    // ---------------- Custom Tab ----------------
    /** Рисует список игроков. Возвращает false, если модуль выключен (тогда рисует ваниль). */
    public static boolean tab(DrawContext ctx, int guiWidth, List<PlayerListEntry> entries, Text header, Text footer,
                              Function<PlayerListEntry, Text> nameOf) {
        Module m = Modules.CUSTOM_TAB;
        if (!m.enabled) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        float s = Hud.scale(mc, m), pad = 10 * s, a = m.f("alpha") / 100f;
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(11 * s));
        boolean heads = m.on("heads"), pingOn = m.on("ping"), hf = m.on("headerfooter");
        int accent = Theme.accent();

        List<List<Run>> head = hf && header != null ? trim(lines(header, WHITE)) : List.of();
        List<List<Run>> foot = hf && footer != null ? trim(lines(footer, GREY)) : List.of();

        int n = entries.size();
        int rowsMax = Math.max(5, (int) m.f("rows"));
        int cols = Math.max(1, (n + rowsMax - 1) / rowsMax);
        int rows = n == 0 ? 0 : (n + cols - 1) / cols;

        List<List<Run>> names = new ArrayList<>(n);
        float nameW = 0;
        for (PlayerListEntry e : entries) {
            List<Run> r = line(nameOf.apply(e), WHITE);
            names.add(r);
            nameW = Math.max(nameW, width(f, r));
        }
        float rowH = Math.max(f.lineHeight, heads ? 16 * s : 0) + 5 * s;
        float headW = heads ? 16 * s + 6 * s : 0;
        float pingW = pingOn ? small.width("999ms") + 10 * s : 0;
        float cellW = headW + nameW + pingW + 12 * s, gap = 6 * s;
        float gridW = cols * cellW + (cols - 1) * gap;

        float hfW = 0;
        for (List<Run> l : head) hfW = Math.max(hfW, width(f, l));
        for (List<Run> l : foot) hfW = Math.max(hfW, width(small, l));
        String count = n + (n % 10 == 1 && n % 100 != 11 ? " игрок" : n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14) ? " игрока" : " игроков");
        float titleW = f.width("Игроки") + small.width(count) + 16 * s;
        float w = Math.max(Math.max(gridW, hfW), titleW) + pad * 2;

        float h = pad;
        h += head.size() * (f.lineHeight + 2 * s) + (head.isEmpty() ? 0 : 6 * s);
        h += f.lineHeight + 8 * s;                // строка "Игроки · N"
        h += rows * rowH;
        h += foot.isEmpty() ? 0 : 6 * s + foot.size() * (small.lineHeight + 2 * s);
        h += pad;

        float fbW = mc.getWindow().getFramebufferWidth();
        float x = Math.round((fbW - w) / 2f), y = Math.round(mc.getWindow().getFramebufferHeight() * m.f("y") / 100f);

        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 12 * s, s, a);
        float ty = y + pad;
        for (List<Run> l : head) {
            draw(ctx, f, l, x + (w - width(f, l)) / 2f, ty, 1f);
            ty += f.lineHeight + 2 * s;
        }
        if (!head.isEmpty()) ty += 6 * s;

        // заголовок со счётчиком и акцентной полоской
        Draw.round(ctx, x + pad, ty + f.lineHeight / 2f - 1.5f * s, 3 * s, 3 * s, 1.5f * s, accent);
        Draw.text(ctx, f, "Игроки", x + pad + 8 * s, ty, WHITE);
        Draw.text(ctx, small, count, x + w - pad - small.width(count), ty + (f.lineHeight - small.lineHeight) / 2f, GREY);
        ty += f.lineHeight + 4 * s;
        Draw.round(ctx, x + pad, ty, w - pad * 2, Math.max(1, s), s / 2, Draw.alpha(accent, 0.55f));
        ty += 4 * s;

        float gx = x + (w - gridW) / 2f;
        for (int i = 0; i < n; i++) {
            int col = i / rows, row = i % rows;
            float cx = gx + col * (cellW + gap), cy = ty + row * rowH;
            PlayerListEntry e = entries.get(i);
            boolean me = mc.player != null && e.getProfile() != null && mc.player.getUuid().equals(dev.overvisuals.Compat.id(e));
            if (row % 2 == 0 || me)
                Draw.round(ctx, cx, cy + s, cellW, rowH - 2 * s, 5 * s, me ? Draw.alpha(accent, 0.22f) : 0x14FFFFFF);
            float ix = cx + 6 * s;
            float alpha = e.getGameMode() == GameMode.SPECTATOR ? 0.55f : 1f;
            if (heads) {
                Draw.face(ctx, dev.overvisuals.Compat.skin(e), ix + 8 * s, cy + rowH / 2f, 8 * s);
                ix += headW;
            }
            draw(ctx, f, names.get(i), ix, cy + (rowH - f.lineHeight) / 2f, alpha);
            if (pingOn) {
                int ms = e.getLatency();
                String p = ms <= 0 ? "?" : ms + "ms";
                int pc = ms <= 0 ? GREY : ms < 80 ? 0xFF5BE37D : ms < 160 ? 0xFFE8D25A : ms < 300 ? 0xFFF0954A : 0xFFF05A5A;
                Draw.text(ctx, small, p, cx + cellW - 6 * s - small.width(p), cy + (rowH - small.lineHeight) / 2f, pc);
            }
        }
        ty += rows * rowH;
        if (!foot.isEmpty()) {
            ty += 6 * s;
            for (List<Run> l : foot) {
                draw(ctx, small, l, x + (w - width(small, l)) / 2f, ty, 1f);
                ty += small.lineHeight + 2 * s;
            }
        }
        Draw.end(ctx);
        return true;
    }

    /** Убираем пустые строки в начале и конце хедера/футера. */
    private static List<List<Run>> trim(List<List<Run>> l) {
        int a = 0, b = l.size();
        while (a < b && blank(l.get(a))) a++;
        while (b > a && blank(l.get(b - 1))) b--;
        return l.subList(a, b);
    }

    // ---------------- Custom Scoreboard ----------------
    public static boolean scoreboardOn() {
        return Modules.CUSTOM_SCOREBOARD.enabled;
    }

    static ScoreboardObjective sidebar(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) return null;
        Scoreboard sb = mc.world.getScoreboard();
        ScoreboardObjective obj = null;
        Team team = sb.getScoreHolderTeam(mc.player.getNameForScoreboard());
        if (team != null) {
            ScoreboardDisplaySlot slot = ScoreboardDisplaySlot.fromFormatting(team.getColor());
            if (slot != null) obj = sb.getObjectiveForSlot(slot);
        }
        return obj != null ? obj : sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
    }

    /** Рисуется из HUD (Hud.render), поэтому двигается в редакторе HUD. */
    static void scoreboard(DrawContext ctx, MinecraftClient mc) {
        if (Modules.noRender("scoreboard")) return;
        Module m = Modules.CUSTOM_SCOREBOARD;
        ScoreboardObjective obj = sidebar(mc);
        List<List<Run>> rowsL = new ArrayList<>(), scores = new ArrayList<>();
        List<Run> title;
        boolean nums = m.on("scores");
        if (obj != null) {
            Scoreboard sb = obj.getScoreboard();
            NumberFormat nf = obj.getNumberFormatOr(StyledNumberFormat.RED);
            title = line(obj.getDisplayName(), WHITE);
            List<ScoreboardEntry> list = new ArrayList<>();
            for (ScoreboardEntry e : sb.getScoreboardEntries(obj)) if (!e.hidden()) list.add(e);
            list.sort(ORDER);
            if (list.size() > 15) list = list.subList(0, 15);
            for (ScoreboardEntry e : list) {
                rowsL.add(line(Team.decorateName(sb.getScoreHolderTeam(e.owner()), e.name()), WHITE));
                if (nums && !(nf instanceof BlankNumberFormat && e.numberFormatOverride() == null)) {
                    List<Run> sc = line(e.formatted(nf), 0xFFF05A5A);
                    scores.add(blank(sc) ? null : sc);
                } else scores.add(null);
            }
        } else if (Hud.editing()) {
            title = List.of(new Run("Scoreboard", WHITE));
            String[] demo = {"Over Visuals", "Убийства: 7", "Монеты: 1250", "play.server.net"};
            for (int i = 0; i < demo.length; i++) {
                rowsL.add(List.of(new Run(demo[i], i == 3 ? 0xFFE8D25A : WHITE)));
                scores.add(nums ? List.of(new Run(String.valueOf(demo.length - i), 0xFFF05A5A)) : null);
            }
        } else return;

        float s = Hud.scale(mc, m), pad = 10 * s, a = m.f("alpha") / 100f;
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), tf = Fonts.get(Math.round(14 * s));
        float rowH = f.lineHeight + 3 * s;
        float w = width(tf, title);
        for (int i = 0; i < rowsL.size(); i++) {
            float rw = width(f, rowsL.get(i));
            if (scores.get(i) != null) rw += 14 * s + width(f, scores.get(i));
            w = Math.max(w, rw);
        }
        w = Math.max(w + pad * 2, 110 * s);
        float h = pad + tf.lineHeight + 9 * s + rowsL.size() * rowH + pad - 3 * s;
        float x = Hud.pos(m.f("x"), mc.getWindow().getFramebufferWidth(), w);
        float y = Hud.pos(m.f("y"), mc.getWindow().getFramebufferHeight(), h);
        float[] at = Hud.claim(m, x, y, w, h); // не налезать на ArrayList и другие панели
        x = at[0];
        y = at[1];
        int accent = Theme.accent();

        Draw.begin(ctx);
        Hud.panel(ctx, x, y, w, h, 12 * s, s, a);
        float ty = y + pad;
        draw(ctx, tf, title, x + (w - width(tf, title)) / 2f, ty, 1f);
        ty += tf.lineHeight + 4 * s;
        Draw.round(ctx, x + w / 2f - 14 * s, ty, 28 * s, 2.5f * s, 1.25f * s, accent);
        ty += 5 * s;
        for (int i = 0; i < rowsL.size(); i++) {
            draw(ctx, f, rowsL.get(i), x + pad, ty, 1f);
            List<Run> sc = scores.get(i);
            if (sc != null) draw(ctx, f, sc, x + w - pad - width(f, sc), ty, 1f);
            ty += rowH;
        }
        Draw.end(ctx);
    }
}
