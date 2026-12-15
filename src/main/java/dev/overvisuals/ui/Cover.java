package dev.overvisuals.ui;

import java.io.File;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Поиск обложки по названию, когда плеер (браузер, видео, сериал) не отдал картинку:
 * открытый поиск iTunes - песни, сезоны сериалов и фильмы. Картинка сохраняется во временный файл.
 */
final class Cover {
    private Cover() { }

    private static HttpClient http;
    private static final Map<String, String> CACHE = new HashMap<>();
    private static final Pattern ART = Pattern.compile("\"artworkUrl100\"\\s*:\\s*\"([^\"]+)\"");

    /** Путь к скачанной картинке или null. */
    static String find(String title, String artist, int slot) throws Exception {
        String t = clean(title), a = cleanArtist(artist);
        if (t.isEmpty()) return null;
        String key = a + "|" + t;
        synchronized (CACHE) {
            if (CACHE.containsKey(key)) return CACHE.get(key);
        }
        // "Исполнитель - Песня" прямо в названии (YouTube и т.п.)
        if (a.isEmpty() && t.contains(" - ")) {
            int i = t.indexOf(" - ");
            a = t.substring(0, i).trim();
            t = t.substring(i + 3).trim();
        }
        List<String[]> tries = new ArrayList<>();
        String term = (a.isEmpty() ? "" : a + " ") + t;
        if (!a.isEmpty()) tries.add(new String[]{term, "music", "song"});
        tries.add(new String[]{t, "tvShow", "tvSeason"});
        tries.add(new String[]{t, "movie", "movie"});
        if (a.isEmpty()) tries.add(new String[]{t, "music", "song"});
        String url = null;
        for (String[] q : tries) {
            url = art("https://itunes.apple.com/search?limit=1&media=" + q[1] + "&entity=" + q[2] + "&term=" + URLEncoder.encode(q[0], StandardCharsets.UTF_8));
            if (url != null) break;
        }
        String path = null;
        if (url != null) {
            File f = new File(System.getProperty("java.io.tmpdir"), "ov_cover_net_" + slot + ".jpg");
            HttpResponse<java.nio.file.Path> r = client().send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(),
                    HttpResponse.BodyHandlers.ofFile(f.toPath()));
            if (r.statusCode() == 200 && f.length() > 0) path = f.getAbsolutePath();
        }
        synchronized (CACHE) {
            CACHE.put(key, path);
        }
        return path;
    }

    private static final Pattern VIDEO = Pattern.compile("\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\"");

    /**
     * Обложка видео YouTube: первое видео в поиске YouTube по названию и каналу, его превью (16:9, остров обрежет до квадрата).
     * Путь к картинке или null.
     */
    static String youtube(String title, String channel, int slot) throws Exception {
        String t = title == null ? "" : title.replaceAll("\\s*[-|–—]\\s*YouTube( Music)?\\s*$", "").trim();
        if (t.isEmpty()) return null;
        String key = "yt|" + channel + "|" + t;
        synchronized (CACHE) {
            if (CACHE.containsKey(key)) return CACHE.get(key);
        }
        String q = t + (channel == null || channel.isBlank() ? "" : " " + channel);
        HttpResponse<String> r = client().send(HttpRequest.newBuilder(URI.create("https://www.youtube.com/results?search_query=" + URLEncoder.encode(q, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(8)).header("User-Agent", "Mozilla/5.0").header("Accept-Language", "ru,en;q=0.8")
                .header("Cookie", "CONSENT=YES+1").build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        String path = null;
        if (r.statusCode() == 200) {
            Matcher m = VIDEO.matcher(r.body());
            if (m.find()) {
                String id = m.group(1);
                File f = new File(System.getProperty("java.io.tmpdir"), "ov_cover_yt_" + slot + ".jpg");
                // hq720 - без чёрных полос; у старых видео его нет - тогда mqdefault
                for (String name : new String[]{"hq720.jpg", "mqdefault.jpg"}) {
                    HttpResponse<java.nio.file.Path> img = client().send(HttpRequest.newBuilder(URI.create("https://i.ytimg.com/vi/" + id + "/" + name))
                            .timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofFile(f.toPath()));
                    if (img.statusCode() == 200 && f.length() > 0) {
                        path = f.getAbsolutePath();
                        break;
                    }
                }
            }
        }
        synchronized (CACHE) {
            CACHE.put(key, path);
        }
        return path;
    }

    /** Источник - браузер (YouTube и другие сайты с видео). */
    static boolean browser(String source) {
        String s = source == null ? "" : source.toLowerCase(java.util.Locale.ROOT);
        for (String b : new String[]{"chrome", "msedge", "firefox", "opera", "yandex", "brave", "vivaldi", "browser"})
            if (s.contains(b)) return true;
        return false;
    }

    private static String art(String url) throws Exception {
        HttpResponse<String> r = client().send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent", "OverVisuals").build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() != 200) return null;
        Matcher m = ART.matcher(r.body());
        if (!m.find()) return null;
        return m.group(1).replace("\\/", "/").replace("100x100bb", "600x600bb");
    }

    private static HttpClient client() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        return http;
    }

    /** Убирает мусор из названий: "(Official Video)", "[4K]", " - YouTube", "| Netflix", "Серия 3" и т.п. */
    static String clean(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s*[-|–—]\\s*(YouTube|YouTube Music|Netflix|Кинопоиск|Okko|ivi|Иви|Twitch|VK Видео|Rutube|SoundCloud)\\s*$", "");
        s = s.replaceAll("\\([^)]*\\)|\\[[^]]*\\]|【[^】]*】", " ");
        s = s.replaceAll("(?i)\\bofficial(\\s+music)?(\\s+(video|audio|clip))?\\b|\\blyrics?(\\s+video)?\\b", " ");
        s = s.replaceAll("(?iU)[,.:]?\\s*(сезон|серия|season|episode|s\\d+\\s*e\\d+)\\b.*$", "");
        s = s.replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^[-|–—\\s]+|[-|–—\\s]+$", "");
        return s;
    }

    static String cleanArtist(String s) {
        if (s == null) return "";
        return s.replaceAll("(?i)\\s*-\\s*Topic$|VEVO$|\\s+Official$", "").trim();
    }
}
