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
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Синхронизированный текст песни для "Modern Island". Берётся с открытого сервиса lrclib.net
 * (формат LRC: "[мм:сс.хх] строка") в фоновом потоке и кэшируется по треку.
 * Название и исполнитель чистятся от "(feat. ...)", "(Official Video)", "- Remastered" и т.п.,
 * из результатов поиска берётся тот, где совпадают исполнитель и длительность.
 */
public final class Lyrics {
    private Lyrics() {}

    public record Line(double time, String text) {}

    private record Entry(List<Line> lines, long retryAt) {}

    private static final Map<String, Entry> CACHE = Collections.synchronizedMap(new HashMap<>());
    private static final java.util.Set<String> LOADING = Collections.synchronizedSet(new java.util.HashSet<>());
    private static final Pattern TAG = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)]");
    private static HttpClient http;

    /** Метаданные трека меняются по одному полю - ждём, пока они устоятся. */
    private static String pendingKey = "";
    private static long pendingSince;

    /** Для предпросмотра без сети. */
    public static void put(String artist, String title, List<Line> lines) {
        CACHE.put(key(artist, title), new Entry(lines, Long.MAX_VALUE));
    }

    private static String key(String artist, String title) {
        return artist.trim().toLowerCase(Locale.ROOT) + "|" + title.trim().toLowerCase(Locale.ROOT);
    }

    /** Строки трека; пока текст грузится или его нет - пустой список. */
    public static List<Line> get(String artist, String title, double duration) {
        if (title.isBlank()) return List.of();
        String k = key(artist, title);
        Entry e = CACHE.get(k);
        long now = System.currentTimeMillis();
        if (e != null && (e.retryAt() > now || !e.lines().isEmpty())) return e.lines();
        if (!k.equals(pendingKey)) {
            pendingKey = k;
            pendingSince = now;
        }
        if (now - pendingSince < 900) return e == null ? List.of() : e.lines();
        if (LOADING.add(k)) {
            Thread t = new Thread(() -> {
                Entry res;
                try {
                    res = new Entry(fetch(artist, title, duration), Long.MAX_VALUE); // не нашли - больше не спрашиваем
                } catch (Throwable ex) {
                    res = new Entry(List.of(), System.currentTimeMillis() + 30_000); // нет сети - повторим позже
                }
                CACHE.put(k, res);
                LOADING.remove(k);
            }, "OverVisuals lyrics");
            t.setDaemon(true);
            t.start();
        }
        return e == null ? List.of() : e.lines();
    }

    /** Индекс строки, которая звучит сейчас (-1 - ещё до первой строки). */
    public static int index(List<Line> lines, double now) {
        int lo = 0, hi = lines.size() - 1, idx = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).time() <= now + 0.2) {
                idx = mid;
                lo = mid + 1;
            } else hi = mid - 1;
        }
        return idx;
    }

    // ---------------------------------------------------------------- очистка названий

    private static final Pattern BRACKETS = Pattern.compile(
            "\\s*[(\\[][^)\\]]*(feat|ft\\.|prod|official|video|audio|lyric|visualizer|remaster|live|explicit|clean|version|edit|mv|hd|4k)[^)\\]]*[)\\]]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DASH_TAIL = Pattern.compile(
            "\\s+-\\s+(\\d{4}\\s+)?(remaster(ed)?|live|radio edit|single version|mono|stereo|explicit|official).*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern FEAT = Pattern.compile("\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$", Pattern.CASE_INSENSITIVE);

    static String cleanTitle(String t) {
        t = BRACKETS.matcher(t).replaceAll("");
        t = DASH_TAIL.matcher(t).replaceAll("");
        t = FEAT.matcher(t).replaceAll("");
        int bar = t.indexOf(" | ");
        if (bar > 0) t = t.substring(0, bar);
        return t.replaceAll("\\s+", " ").trim();
    }

    static String mainArtist(String a) {
        a = a.replaceAll("(?i)\\s*-\\s*topic$", "").replaceAll("(?i)vevo$", "");
        a = FEAT.matcher(a).replaceAll("");
        for (String sep : new String[]{", ", " & ", " x ", " X ", "; ", " и ", " and "}) {
            int i = a.indexOf(sep);
            if (i > 0) a = a.substring(0, i);
        }
        return a.trim();
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    // ---------------------------------------------------------------- сеть

    private static List<Line> fetch(String artist, String title, double duration) throws Exception {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        String t = cleanTitle(title), a = mainArtist(artist);
        // видео с YouTube: "Исполнитель - Название" в заголовке, а исполнитель - это канал
        int dash = t.indexOf(" - ");
        String a2 = null, t2 = null;
        if (dash > 0) {
            a2 = t.substring(0, dash).trim();
            t2 = cleanTitle(t.substring(dash + 3));
        }
        List<Line> res = List.of();
        if (!a.isEmpty()) res = exact(a, t, duration);
        if (res.isEmpty() && a2 != null) res = exact(mainArtist(a2), t2, duration);
        if (res.isEmpty()) res = search(a, t, duration);
        if (res.isEmpty() && a2 != null) res = search(mainArtist(a2), t2, duration);
        return res;
    }

    private static List<Line> exact(String artist, String title, double duration) throws Exception {
        String q = "artist_name=" + enc(artist) + "&track_name=" + enc(title)
                + (duration > 1 ? "&duration=" + Math.round(duration) : "");
        String body = request("https://lrclib.net/api/get?" + q);
        if (body == null) return List.of();
        Map<String, String> o = object(body);
        String lrc = o.get("syncedLyrics");
        return lrc == null ? List.of() : parse(lrc);
    }

    private static List<Line> search(String artist, String title, double duration) throws Exception {
        String body = request("https://lrclib.net/api/search?track_name=" + enc(title)
                + (artist.isBlank() ? "" : "&artist_name=" + enc(artist)));
        if (body == null) return List.of();
        String na = norm(artist), nt = norm(title);
        String best = null;
        double bestScore = -1;
        for (Map<String, String> o : objects(body)) {
            String lrc = o.get("syncedLyrics");
            if (lrc == null || lrc.isBlank()) continue;
            double score = 0;
            String oa = norm(o.getOrDefault("artistName", "")), ot = norm(o.getOrDefault("trackName", ""));
            if (!na.isEmpty()) {
                if (oa.equals(na)) score += 4;
                else if (oa.contains(na) || na.contains(oa)) score += 2;
                else continue; // чужой исполнитель - это другая песня
            }
            if (ot.equals(nt)) score += 3;
            else if (ot.contains(nt) || nt.contains(ot)) score += 1;
            else continue;
            if (duration > 1) {
                double d;
                try {
                    d = Double.parseDouble(o.getOrDefault("duration", "0"));
                } catch (NumberFormatException ex) {
                    d = 0;
                }
                double diff = Math.abs(d - duration);
                if (d > 0 && diff > 12) continue; // другая версия трека - строки не совпадут по времени
                score += Math.max(0, 3 - diff / 2);
            }
            if (score > bestScore) {
                bestScore = score;
                best = lrc;
            }
        }
        return best == null ? List.of() : parse(best);
    }

    private static String request(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent", "OverVisuals (Minecraft mod)").GET().build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() == 404) return null;
        if (r.statusCode() != 200) throw new java.io.IOException("HTTP " + r.statusCode());
        return r.body();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------- маленький разбор JSON

    /** Плоские объекты из JSON-массива (или один объект): имя поля -> значение строкой. */
    static List<Map<String, String>> objects(String json) {
        List<Map<String, String>> out = new ArrayList<>();
        int depth = 0, start = -1;
        boolean str = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (str) {
                if (c == '\\') i++;
                else if (c == '"') str = false;
                continue;
            }
            if (c == '"') str = true;
            else if (c == '{') {
                if (depth++ == 0) start = i;
            } else if (c == '}') {
                if (--depth == 0 && start >= 0) out.add(object(json.substring(start, i + 1)));
            }
        }
        return out;
    }

    static Map<String, String> object(String json) {
        Map<String, String> m = new HashMap<>();
        int i = json.indexOf('{') + 1;
        while (i > 0 && i < json.length()) {
            int ks = json.indexOf('"', i);
            if (ks < 0) break;
            StringBuilder key = new StringBuilder();
            int k = readString(json, ks, key);
            int colon = json.indexOf(':', k);
            if (colon < 0) break;
            int v = colon + 1;
            while (v < json.length() && Character.isWhitespace(json.charAt(v))) v++;
            if (v >= json.length()) break;
            if (json.charAt(v) == '"') {
                StringBuilder val = new StringBuilder();
                i = readString(json, v, val);
                m.put(key.toString(), val.toString());
            } else {
                int e = v;
                while (e < json.length() && ",}".indexOf(json.charAt(e)) < 0) e++;
                String raw = json.substring(v, e).trim();
                if (!raw.equals("null")) m.put(key.toString(), raw);
                i = e;
            }
            while (i < json.length() && json.charAt(i) != ',' && json.charAt(i) != '}') i++;
            if (i >= json.length() || json.charAt(i) == '}') break;
            i++;
        }
        return m;
    }

    /** Читает строку с позиции открывающей кавычки; возвращает позицию после закрывающей. */
    private static int readString(String json, int q, StringBuilder sb) {
        for (int k = q + 1; k < json.length(); k++) {
            char c = json.charAt(k);
            if (c == '"') return k + 1;
            if (c == '\\' && k + 1 < json.length()) {
                char e = json.charAt(++k);
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r', 'b', 'f' -> { }
                    case 'u' -> {
                        if (k + 4 < json.length()) sb.append((char) Integer.parseInt(json.substring(k + 1, k + 5), 16));
                        k += 4;
                    }
                    default -> sb.append(e);
                }
            } else sb.append(c);
        }
        return json.length();
    }

    static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\n")) {
            Matcher m = TAG.matcher(raw);
            List<Double> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                String sec = m.group(2).replace(':', '.');
                times.add(Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(sec));
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = raw.substring(end).replaceAll("<\\d+:\\d+(\\.\\d+)?>", "").trim(); // слова с метками (enhanced LRC)
            for (double t : times) out.add(new Line(t, text));
        }
        out.sort((a, b) -> Double.compare(a.time(), b.time()));
        return out;
    }
}
