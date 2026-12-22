package dev.overvisuals.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ClientBossBar;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Данные для Dynamic Island: боссбары сервера, таймеры (PvP-режим, телепортация) и текущий режим игры.
 * Таймеры находятся по тексту боссбаров, actionbar, титров и системных сообщений.
 */
public final class IslandInfo {
    private IslandInfo() {}

    /** Боссбар: название, заполнение 0..1, цвет. */
    public record Bar(String name, float percent, int color) { }

    /** Таймер: ключ (pvp, tp), подпись, когда закончится, полная длительность и цвет. */
    public static final class Timer {
        final String key;
        String label;
        long end, total;
        int color;
        /** Событие без отсчёта (например "Телепортирован") - просто показывается пару секунд. */
        boolean event;

        Timer(String key) { this.key = key; }

        public float left() { return Math.max(0, (end - System.currentTimeMillis()) / 1000f); }
        public float progress() { return total <= 0 ? 0 : Math.max(0, Math.min(1, (end - System.currentTimeMillis()) / (float) total)); }
    }

    public static final int PVP = 0xFFFF4B55, TP = 0xFF5AA9FF, DONE = 0xFF5BE37D;

    private static final List<Timer> TIMERS = new ArrayList<>();
    /** Боссбары берутся из полосок игры (сами полоски не рисуются - они в панели острова). */
    private static Map<UUID, ClientBossBar> bars = Map.of();

    private static final Pattern PVP_WORDS = Pattern.compile(".*(pvp|пвп|режим боя|в бою|combat|битв).*");
    private static final Pattern PVP_END = Pattern.compile(".*(вышли из|больше не в|окончен|закончил|no longer in combat|combat ended|вы вне боя).*");
    private static final Pattern TP_WORDS = Pattern.compile(".*(телепорт|teleport|\\bтп\\b|перемещ).*");
    private static final Pattern TP_DONE = Pattern.compile(".*(телепортирован|телепортировались|teleported|перемещены).*");
    private static final Pattern TP_CANCEL = Pattern.compile(".*(отмен|cancel|прерван).*");
    private static final Pattern MMSS = Pattern.compile("(\\d{1,2}):(\\d{2})");
    private static final Pattern SEC = Pattern.compile("(\\d{1,4})(?:[.,]\\d)?\\s*(?:с\\b|сек|секунд|s\\b|sec|seconds)");
    private static final Pattern NUM = Pattern.compile("\\b(\\d{1,3})\\b");

    public static void setBars(Map<UUID, ClientBossBar> map) { bars = map; }

    public static List<Bar> bars() {
        List<Bar> out = new ArrayList<>();
        try {
            for (ClientBossBar b : bars.values()) out.add(new Bar(b.getName().getString(), b.getPercent(), color(b.getColor().ordinal())));
        } catch (RuntimeException ignored) { } // карта меняется в другом месте - покажем в следующем кадре
        return out;
    }

    /** Цвета полосок боссбара: розовый, синий, красный, зелёный, жёлтый, фиолетовый, белый. */
    private static int color(int ordinal) {
        int[] c = {0xFFFF6BC8, 0xFF4FA8FF, 0xFFFF4B55, 0xFF5BE37D, 0xFFFFD23F, 0xFFB46BFF, 0xFFEDEDF0};
        return ordinal >= 0 && ordinal < c.length ? c[ordinal] : 0xFFEDEDF0;
    }

    /** Сколько секунд указано в тексте (12с, 12 сек, 0:12, "через 5"), -1 если нет. */
    static int seconds(String low) {
        Matcher m = MMSS.matcher(low);
        if (m.find()) return Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
        m = SEC.matcher(low);
        if (m.find()) return Integer.parseInt(m.group(1));
        m = NUM.matcher(low);
        if (m.find()) {
            int v = Integer.parseInt(m.group(1));
            return v <= 120 ? v : -1;
        }
        return -1;
    }

    private static Timer timer(String key) {
        for (Timer t : TIMERS) if (t.key.equals(key)) return t;
        Timer t = new Timer(key);
        TIMERS.add(t);
        return t;
    }

    private static void remove(String key) { TIMERS.removeIf(t -> t.key.equals(key)); }

    private static void countdown(String key, String label, int sec, int color) {
        Timer t = timer(key);
        long now = System.currentTimeMillis(), end = now + sec * 1000L;
        // новый отсчёт или заметно другое значение - запоминаем полную длительность заново
        if (t.event || t.end < now || Math.abs(t.end - end) > 1500 || t.total <= 0) {
            boolean restart = t.event || t.end < now || end > t.end + 1500;
            t.end = end;
            if (restart || t.total < sec * 1000L) t.total = Math.max(1000, sec * 1000L);
        }
        t.label = label;
        t.color = color;
        t.event = false;
    }

    private static void event(String key, String label, int color, long ms) {
        Timer t = timer(key);
        t.label = label;
        t.color = color;
        t.event = true;
        t.end = System.currentTimeMillis() + ms;
        t.total = ms;
    }

    /** Текст с сервера: системное сообщение, actionbar или титр. */
    public static void message(String text) {
        if (text == null || text.isBlank()) return;
        String low = text.toLowerCase(Locale.ROOT);
        if (TP_WORDS.matcher(low).matches() || TP_DONE.matcher(low).matches()) {
            if (TP_CANCEL.matcher(low).matches()) event("tp", "Телепорт отменён", PVP, 2500);
            else if (TP_DONE.matcher(low).matches() && (seconds(low) < 0 || low.matches(".*\\d\\.\\d{3,}.*"))) event("tp", "Телепортирован", DONE, 2500);
            else {
                int s = seconds(low);
                if (s > 0) countdown("tp", "Телепорт", s, TP);
            }
            return;
        }
        if (PVP_WORDS.matcher(low).matches()) {
            if (PVP_END.matcher(low).matches()) {
                remove("pvp");
                event("pvp_end", "Бой окончен", DONE, 2000);
            } else {
                int s = seconds(low);
                if (s > 0) countdown("pvp", "PvP", s, PVP);
                else if (s < 0 && low.contains("pvp")) countdown("pvp", "PvP", 15, PVP);
            }
        }
    }

    /** Каждый кадр: таймеры из боссбаров и удаление закончившихся. */
    public static void tick() {
        for (Bar b : bars()) {
            String low = b.name.toLowerCase(Locale.ROOT);
            if (PVP_WORDS.matcher(low).matches() && !PVP_END.matcher(low).matches()) {
                int s = seconds(low);
                countdown("pvp", "PvP", s > 0 ? s : Math.max(1, Math.round(b.percent * 30)), PVP);
            } else if (TP_WORDS.matcher(low).matches() && !TP_CANCEL.matcher(low).matches()) {
                int s = seconds(low);
                if (s > 0) countdown("tp", "Телепорт", s, TP);
            }
        }
        long now = System.currentTimeMillis();
        boolean teleported = false;
        for (Iterator<Timer> it = TIMERS.iterator(); it.hasNext(); ) {
            Timer t = it.next();
            if (t.end < now) {
                it.remove();
                if (t.key.equals("tp") && !t.event) teleported = true;
            }
        }
        // событие добавляем после обхода, иначе список меняется во время итерации
        if (teleported) event("tp", "Телепортирован", DONE, 2000);
    }

    public static List<Timer> timers() { return TIMERS; }

    public static Timer get(String key) {
        for (Timer t : TIMERS) if (t.key.equals(key)) return t;
        return null;
    }

    /** Текущий режим: PvP во время боя, иначе режим игры. */
    public static String mode(MinecraftClient mc) {
        if (get("pvp") != null) return "PvP";
        if (mc.interactionManager == null) return "";
        return switch (mc.interactionManager.getCurrentGameMode()) {
            case CREATIVE -> "Креатив";
            case ADVENTURE -> "Приключение";
            case SPECTATOR -> "Наблюдатель";
            default -> "Выживание";
        };
    }

    /** Для проверки: поставить таймеры как на сервере. */
    public static void demo() {
        countdown("pvp", "PvP", 14, PVP);
        countdown("tp", "Телепорт", 4, TP);
    }

    static String fmt(float sec) {
        int s = (int) Math.ceil(sec);
        return s >= 60 ? s / 60 + ":" + String.format("%02d", s % 60) : s + "с";
    }
}
