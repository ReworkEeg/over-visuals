package dev.overvisuals.ui;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Синхронизированный текст песни для "Modern Island". Берётся с открытого сервиса lrclib.net
 * (формат LRC: "[мм:сс.хх] строка") в фоновом потоке и кэшируется по треку.
 */
public final class Lyrics {
    private Lyrics() {}

    public record Line(double time, String text) {}

    private static final Map<String, List<Line>> CACHE = Collections.synchronizedMap(new HashMap<>());
    private static final java.util.Set<String> LOADING = Collections.synchronizedSet(new java.util.HashSet<>());
    private static final Pattern TAG = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)]");
    private static HttpClient http;

    /** Для предпросмотра без сети. */
    public static void put(String artist, String title, List<Line> lines) {
        CACHE.put(key(artist, title), lines);
    }

    private static String key(String artist, String title) {
        return artist.trim().toLowerCase() + "|" + title.trim().toLowerCase();
    }

    /** Строки трека; пока текст грузится или его нет - пустой список. */
    public static List<Line> get(String artist, String title, double duration) {
        if (title.isBlank()) return List.of();
        String k = key(artist, title);
        List<Line> l = CACHE.get(k);
        if (l != null) return l;
        if (LOADING.add(k)) {
            Thread t = new Thread(() -> {
                List<Line> res = List.of();
                try {
                    res = fetch(artist, title, duration);
                } catch (Throwable ignored) {
                    // нет сети или трека в базе - просто без текста
                }
                CACHE.put(k, res);
                LOADING.remove(k);
            }, "OverVisuals lyrics");
            t.setDaemon(true);
            t.start();
        }
        return List.of();
    }

    /** Индекс строки, которая звучит сейчас (-1 - ещё до первой строки). */
    public static int index(List<Line> lines, double now) {
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).time() <= now + 0.15) idx = i;
            else break;
        }
        return idx;
    }

    private static List<Line> fetch(String artist, String title, double duration) throws Exception {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        String q = "artist_name=" + enc(artist) + "&track_name=" + enc(title)
                + (duration > 1 ? "&duration=" + Math.round(duration) : "");
        String body = request("https://lrclib.net/api/get?" + q);
        String lrc = body == null ? null : field(body, "syncedLyrics");
        if (lrc == null || lrc.isBlank()) { // точного совпадения нет - ищем
            String found = request("https://lrclib.net/api/search?" + "track_name=" + enc(title)
                    + (artist.isBlank() ? "" : "&artist_name=" + enc(artist)));
            lrc = found == null ? null : field(found, "syncedLyrics");
        }
        return lrc == null ? List.of() : parse(lrc);
    }

    private static String request(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent", "OverVisuals (Minecraft mod)").GET().build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return r.statusCode() == 200 ? r.body() : null;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Первое непустое строковое поле name из JSON (без библиотек). */
    static String field(String json, String name) {
        String needle = "\"" + name + "\"";
        int from = 0;
        while (true) {
            int i = json.indexOf(needle, from);
            if (i < 0) return null;
            int j = i + needle.length();
            while (j < json.length() && (json.charAt(j) == ' ' || json.charAt(j) == ':')) j++;
            from = j;
            if (j >= json.length() || json.charAt(j) != '"') continue; // null - смотрим следующий результат
            StringBuilder sb = new StringBuilder();
            for (int k = j + 1; k < json.length(); k++) {
                char c = json.charAt(k);
                if (c == '"') return sb.toString();
                if (c == '\\' && k + 1 < json.length()) {
                    char e = json.charAt(++k);
                    switch (e) {
                        case 'n' -> sb.append('\n');
                        case 't' -> sb.append('\t');
                        case 'r' -> { }
                        case 'u' -> {
                            if (k + 4 < json.length()) sb.append((char) Integer.parseInt(json.substring(k + 1, k + 5), 16));
                            k += 4;
                        }
                        default -> sb.append(e);
                    }
                } else sb.append(c);
            }
            return null;
        }
    }

    static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\n")) {
            Matcher m = TAG.matcher(raw);
            List<Double> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                times.add(Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2)));
                end = m.end();
            }
            String text = raw.substring(end).trim();
            for (double t : times) out.add(new Line(t, text));
        }
        out.sort((a, b) -> Double.compare(a.time(), b.time()));
        return out;
    }
}
