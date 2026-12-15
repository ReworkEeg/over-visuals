package dev.overvisuals.ui;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Что сейчас играет в Windows (Spotify, Яндекс Музыка, YouTube в браузере...): системные медиа-сессии
 * через один фоновый процесс PowerShell. Видны все сессии, источник можно выбрать.
 * На других системах просто ничего не показывает.
 */
public final class Media {
    private Media() {}

    public static volatile String title = "", artist = "", source = "";
    public static volatile boolean playing;
    /** Позиция и длина трека в секундах (0 - неизвестно) и когда позиция была получена. */
    public static volatile double position, duration;
    public static volatile long positionAt;
    /** Путь к обложке текущего трека (файл во временной папке), "" - нет. */
    public static volatile String cover = "";
    /** Растёт при каждой смене обложки - по нему остров перечитывает картинку. */
    public static volatile int coverVer;
    /** Все медиа-сессии системы (идентификаторы приложений). */
    public static volatile List<String> sessions = List.of();
    /** Выбранный источник ("" - тот, что Windows считает текущим). */
    public static volatile String selected = "";

    private static volatile boolean started, failed;
    private static final LinkedBlockingQueue<String> COMMANDS = new LinkedBlockingQueue<>();

    private static final String SCRIPT = String.join("\n",
            "[Console]::OutputEncoding = [Text.Encoding]::UTF8",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | ? { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
            "Function Await($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result }",
            "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime] | Out-Null",
            "try { [Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime] | Out-Null } catch { }",
            "$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])",
            "$sel = ''; $lastCover = ''; $n = 0",
            "while ($true) {",
            "  $cmd = [Console]::In.ReadLine(); if ($cmd -eq $null) { break }",
            "  try {",
            "    if ($cmd.StartsWith('sel:')) { $sel = $cmd.Substring(4) }",
            "    $all = @($mgr.GetSessions())",
            "    foreach ($x in $all) { Write-Output ('S:' + $x.SourceAppUserModelId) }",
            "    $s = $null",
            "    if ($sel) { $s = $all | ? { $_.SourceAppUserModelId -eq $sel } | Select-Object -First 1 }",
            "    if (-not $s) { $s = $mgr.GetCurrentSession() }",
            "    if ($s) {",
            "      if ($cmd -eq 'toggle') { Await ($s.TryTogglePlayPauseAsync()) ([bool]) | Out-Null }",
            "      elseif ($cmd -eq 'next') { Await ($s.TrySkipNextAsync()) ([bool]) | Out-Null }",
            "      elseif ($cmd -eq 'prev') { Await ($s.TrySkipPreviousAsync()) ([bool]) | Out-Null }",
            "      $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])",
            "      Write-Output ('I:' + $s.SourceAppUserModelId)",
            "      Write-Output ('T:' + $p.Title); Write-Output ('A:' + $p.Artist); Write-Output ('P:' + $s.GetPlaybackInfo().PlaybackStatus)",
            "      try { $tl = $s.GetTimelineProperties(); Write-Output ('L:' + [int]$tl.Position.TotalSeconds + '/' + [int]($tl.EndTime - $tl.StartTime).TotalSeconds) } catch { }",
            "      $key = $s.SourceAppUserModelId + '|' + $p.Title + '|' + $p.Artist",
            "      if ($key -ne $lastCover) { $lastCover = $key; $got = $false; $tries = 0 }",
            "      if (-not $got -and $tries -lt 15) {",
            "        $tries++; $n++",
            "        try {",
            "          if ($p.Thumbnail) {",
            "            $st = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])",
            "            $ns = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($st)",
            "            $path = Join-Path $env:TEMP ('ov_cover_' + ($n % 8) + '.img')",
            "            $fs = [IO.File]::Create($path); $ns.CopyTo($fs); $fs.Close(); $ns.Close()",
            "            if ((Get-Item $path).Length -gt 0) { $got = $true; Write-Output ('C:' + $path) } elseif ($tries -eq 1) { Write-Output 'C:' }",
            "          } elseif ($tries -eq 1) { Write-Output 'C:' }",
            "        } catch { if ($tries -eq 1) { Write-Output 'C:' } }",
            "      }",
            "    }",
            "  } catch { }",
            "  Write-Output 'END'",
            "}");

    /** Запускает фоновый опрос (один раз, только в Windows). */
    public static void poll() {
        if (started || failed) return;
        started = true;
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            failed = true;
            return;
        }
        Thread t = new Thread(Media::loop, "Over Visuals media");
        t.setDaemon(true);
        t.start();
    }

    /** prev, toggle, next */
    public static void control(String cmd) {
        COMMANDS.offer(cmd);
        if (cmd.equals("toggle")) { // сразу отражаем нажатие, не дожидаясь опроса
            position = now();
            positionAt = System.currentTimeMillis();
            playing = !playing;
        }
    }

    /** Выбрать источник музыки ("" - автоматически). */
    public static void select(String id) {
        selected = id == null ? "" : id;
        COMMANDS.offer("sel:" + selected);
    }

    /** Текущая позиция трека с учётом времени, прошедшего с последнего опроса. */
    public static double now() {
        double p = position;
        if (playing) p += (System.currentTimeMillis() - positionAt) / 1000.0;
        return duration > 0 ? Math.min(duration, p) : p;
    }

    /** Понятное имя приложения по его идентификатору. */
    public static String appName(String id) {
        if (id == null || id.isEmpty()) return "";
        String l = id.toLowerCase();
        String[][] known = {{"spotify", "Spotify"}, {"yandex", "Яндекс Музыка"}, {"msedge", "Edge"}, {"chrome", "Chrome"},
                {"firefox", "Firefox"}, {"308046b0af4a39cb", "Firefox"}, {"opera", "Opera"}, {"brave", "Brave"},
                {"vivaldi", "Vivaldi"}, {"zunemusic", "Медиаплеер"}, {"windowsmediaplayer", "Медиаплеер"},
                {"applemusic", "Apple Music"}, {"itunes", "iTunes"}, {"vlc", "VLC"}, {"telegram", "Telegram"},
                {"discord", "Discord"}, {"soundcloud", "SoundCloud"}, {"deezer", "Deezer"}, {"aimp", "AIMP"},
                {"foobar", "foobar2000"}, {"tidal", "TIDAL"}, {"vk", "VK Музыка"}};
        for (String[] k : known) if (l.contains(k[0])) return k[1];
        String s = id;
        int bang = s.indexOf('!');
        if (bang >= 0) s = s.substring(bang + 1);
        s = s.replaceAll("(?i)\\.exe$", "");
        int cut = Math.max(s.lastIndexOf('\\'), s.lastIndexOf('.'));
        if (cut >= 0 && cut < s.length() - 1) s = s.substring(cut + 1);
        return s.isEmpty() ? id : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Пример трека для предпросмотра (скриншоты, не Windows). */
    public static void demo() {
        failed = true;
        started = true;
        sessions = List.of("Spotify.exe", "chrome", "Yandex.Music");
        source = "Spotify.exe";
        title = "Midnight City";
        artist = "M83";
        playing = true;
        duration = 243;
        position = 81;
        positionAt = System.currentTimeMillis();
    }

    // ---------- обложка из интернета, если плеер её не отдал ----------
    private static volatile long trackAt;
    private static volatile String looked = "";
    private static int netN;

    static void setCover(String path) {
        if (path.equals(cover) && !path.isEmpty()) return;
        cover = path;
        coverVer++;
    }

    /** Нет обложки от плеера 0.4 с - ищем картинку по названию (песня, сериал, фильм). */
    private static void lookup() {
        if (title.isEmpty() || !cover.isEmpty()) return;
        String key = artist + "|" + title;
        if (key.equals(looked) || System.currentTimeMillis() - trackAt < 400) return;
        looked = key;
        String t = title, a = artist, src = source;
        Thread th = new Thread(() -> {
            try {
                int slot = ++netN % 2;
                String path = null;
                // видео в браузере (YouTube): превью самого видео, иначе - поиск обложки по названию
                if (Cover.browser(src) || t.toLowerCase(java.util.Locale.ROOT).contains("youtube")) {
                    try { path = Cover.youtube(t, a, slot); } catch (Throwable ignored) { }
                }
                if (path == null) path = Cover.find(t, a, slot);
                if (path != null && cover.isEmpty() && (artist + "|" + title).equals(key)) setCover(path);
            } catch (Throwable ignored) { }
        }, "Over Visuals cover");
        th.setDaemon(true);
        th.start();
    }

    private static void loop() {
        try {
            String encoded = java.util.Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-EncodedCommand", encoded).redirectErrorStream(true).start();
            Writer in = new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8);
            BufferedReader out = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
            if (!selected.isEmpty()) COMMANDS.offer("sel:" + selected);
            while (p.isAlive()) {
                String cmd = COMMANDS.poll(300, java.util.concurrent.TimeUnit.MILLISECONDS);
                in.write((cmd == null ? "poll" : cmd) + "\n");
                in.flush();
                String t = "", a = "", src = "";
                boolean play = false, any = false, timeline = false;
                double pos = 0, dur = 0;
                List<String> all = new ArrayList<>();
                String line;
                while ((line = out.readLine()) != null && !line.equals("END")) {
                    if (line.startsWith("T:")) { t = line.substring(2).trim(); any = true; }
                    else if (line.startsWith("A:")) a = line.substring(2).trim();
                    else if (line.startsWith("P:")) play = line.contains("Playing");
                    else if (line.startsWith("I:")) src = line.substring(2).trim();
                    else if (line.startsWith("S:")) all.add(line.substring(2).trim());
                    else if (line.startsWith("C:")) setCover(line.substring(2).trim());
                    else if (line.startsWith("L:")) {
                        String[] v = line.substring(2).split("/");
                        try {
                            pos = Double.parseDouble(v[0]);
                            dur = Double.parseDouble(v[1]);
                            timeline = true;
                        } catch (Exception ignored) {}
                    }
                }
                if (line == null) break;
                sessions = List.copyOf(all);
                boolean changed = !t.equals(title);
                if (timeline && dur > 0) {
                    // плееры обновляют позицию редко: принимаем её только если она заметно разошлась с нашей
                    if (changed || play != playing || Math.abs(now() - pos) > 2.5 || dur != duration) {
                        position = pos;
                        positionAt = System.currentTimeMillis();
                    }
                    duration = dur;
                } else {
                    duration = 0;
                    position = 0;
                }
                title = any ? t : "";
                artist = a;
                source = src;
                playing = play;
                if (changed) trackAt = System.currentTimeMillis();
                lookup();
            }
        } catch (Exception e) {
            failed = true;
        }
        title = "";
    }
}
