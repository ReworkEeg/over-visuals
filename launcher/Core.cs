// Over Visuals Launcher - ядро: настройки, JSON, загрузки, установка Minecraft 1.21.4 + Fabric + Java + мода и запуск игры.
// Пишется на C# 5, чтобы собираться компилятором, встроенным в Windows (.NET Framework 4).
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Net;
using System.Security.Cryptography;
using System.Text;
using System.Threading;

namespace OverVisuals
{
    /** Минимальный разбор JSON: объекты -> Dictionary, массивы -> List, числа -> double. */
    static class Json
    {
        public static object Parse(string s)
        {
            int i = 0;
            object v = Value(s, ref i);
            return v;
        }

        static void Ws(string s, ref int i) { while (i < s.Length && char.IsWhiteSpace(s[i])) i++; }

        static object Value(string s, ref int i)
        {
            Ws(s, ref i);
            if (i >= s.Length) throw new FormatException("пустой JSON");
            char c = s[i];
            if (c == '{')
            {
                var d = new Dictionary<string, object>();
                i++;
                Ws(s, ref i);
                if (s[i] == '}') { i++; return d; }
                while (true)
                {
                    Ws(s, ref i);
                    string k = Str(s, ref i);
                    Ws(s, ref i);
                    i++; // :
                    d[k] = Value(s, ref i);
                    Ws(s, ref i);
                    if (s[i] == ',') { i++; continue; }
                    i++; // }
                    return d;
                }
            }
            if (c == '[')
            {
                var l = new List<object>();
                i++;
                Ws(s, ref i);
                if (s[i] == ']') { i++; return l; }
                while (true)
                {
                    l.Add(Value(s, ref i));
                    Ws(s, ref i);
                    if (s[i] == ',') { i++; continue; }
                    i++;
                    return l;
                }
            }
            if (c == '"') return Str(s, ref i);
            if (s.Substring(i).StartsWith("true")) { i += 4; return true; }
            if (s.Substring(i, Math.Min(5, s.Length - i)) == "false") { i += 5; return false; }
            if (s.Substring(i, Math.Min(4, s.Length - i)) == "null") { i += 4; return null; }
            int st = i;
            while (i < s.Length && "+-0123456789.eE".IndexOf(s[i]) >= 0) i++;
            return double.Parse(s.Substring(st, i - st), CultureInfo.InvariantCulture);
        }

        static string Str(string s, ref int i)
        {
            var sb = new StringBuilder();
            i++; // "
            while (s[i] != '"')
            {
                char c = s[i++];
                if (c != '\\') { sb.Append(c); continue; }
                char e = s[i++];
                switch (e)
                {
                    case 'n': sb.Append('\n'); break;
                    case 't': sb.Append('\t'); break;
                    case 'r': sb.Append('\r'); break;
                    case 'b': sb.Append('\b'); break;
                    case 'f': sb.Append('\f'); break;
                    case 'u': sb.Append((char)Convert.ToInt32(s.Substring(i, 4), 16)); i += 4; break;
                    default: sb.Append(e); break;
                }
            }
            i++;
            return sb.ToString();
        }

        public static Dictionary<string, object> O(object o, string key)
        {
            var d = o as Dictionary<string, object>;
            object v;
            return d != null && d.TryGetValue(key, out v) ? v as Dictionary<string, object> : null;
        }

        public static List<object> A(object o, string key)
        {
            var d = o as Dictionary<string, object>;
            object v;
            return d != null && d.TryGetValue(key, out v) && v is List<object> ? (List<object>)v : new List<object>();
        }

        public static string S(object o, string key)
        {
            var d = o as Dictionary<string, object>;
            object v;
            if (d == null || !d.TryGetValue(key, out v) || v == null) return "";
            if (v is double) return ((double)v).ToString(CultureInfo.InvariantCulture);
            return v.ToString();
        }

        public static long L(object o, string key)
        {
            var d = o as Dictionary<string, object>;
            object v;
            return d != null && d.TryGetValue(key, out v) && v is double ? (long)(double)v : -1;
        }

        public static bool B(object o, string key)
        {
            var d = o as Dictionary<string, object>;
            object v;
            return d != null && d.TryGetValue(key, out v) && v is bool && (bool)v;
        }
    }

    /** Настройки лаунчера: launcher.ini в папке данных. */
    static class Settings
    {
        static readonly Dictionary<string, string> values = new Dictionary<string, string>();
        public static readonly Dictionary<string, string> Defaults = new Dictionary<string, string>
        {
            { "nick", "Player" }, { "ram", "4096" }, { "width", "1280" }, { "height", "720" }, { "fullscreen", "0" },
            { "customjava", "0" }, { "java", "" }, { "jvm", "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200" },
            { "hide", "1" }, { "update", "1" }, { "console", "0" }, { "gamedir", "" }, { "modurl", "" },
            { "loader", "" }, { "fabricapi", "" }, { "accent", "0" }, { "version", "1.21.4" },
        };

        public static string Data
        {
            get
            {
                string env = Environment.GetEnvironmentVariable("OV_HOME");
                if (!string.IsNullOrEmpty(env)) return env;
                return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".overvisuals");
            }
        }

        static string File_ { get { return Path.Combine(Data, "launcher.ini"); } }

        public static void Load()
        {
            values.Clear();
            try
            {
                if (!File.Exists(File_)) return;
                foreach (string l in File.ReadAllLines(File_, Encoding.UTF8))
                {
                    int i = l.IndexOf('=');
                    if (i > 0) values[l.Substring(0, i).Trim()] = l.Substring(i + 1);
                }
            }
            catch { }
        }

        public static void Save()
        {
            try
            {
                Directory.CreateDirectory(Data);
                var sb = new StringBuilder();
                foreach (var kv in values) sb.Append(kv.Key).Append('=').Append(kv.Value.Replace("\n", " ")).Append("\r\n");
                File.WriteAllText(File_, sb.ToString(), new UTF8Encoding(false));
            }
            catch { }
        }

        public static string Get(string key)
        {
            string v;
            if (values.TryGetValue(key, out v)) return v;
            return Defaults.TryGetValue(key, out v) ? v : "";
        }

        public static void Set(string key, string value)
        {
            if (value == null) values.Remove(key);
            else values[key] = value;
            Save();
        }

        public static int Int(string key)
        {
            int v;
            if (int.TryParse(Get(key), out v)) return v;
            int.TryParse(Defaults.ContainsKey(key) ? Defaults[key] : "0", out v);
            return v;
        }

        public static bool Bool(string key) { return Get(key) == "1"; }

        public static void Reset()
        {
            var keep = new[] { "auth", "modtag-1.21.4", "modtag-1.21.11", "version" };
            var saved = new Dictionary<string, string>();
            foreach (string k in keep) if (values.ContainsKey(k)) saved[k] = values[k];
            values.Clear();
            foreach (var kv in saved) values[kv.Key] = kv.Value;
            Save();
        }

        public static string GameDir
        {
            get
            {
                string g = Get("gamedir").Trim();
                return Path.Combine(g.Length > 0 ? g : Path.Combine(Data, "game"), Installer.Mc);
            }
        }
    }

    /** Что умеет текущая система: имя ОС для правил Mojang и ключ рантайма Java. */
    static class Os
    {
        public static readonly bool Windows = Environment.OSVersion.Platform == PlatformID.Win32NT;
        public static readonly bool Mac = !Windows && Directory.Exists("/System/Library/CoreServices");

        public static string Name { get { return Windows ? "windows" : Mac ? "osx" : "linux"; } }

        static bool Arm
        {
            get
            {
                string a = (Environment.GetEnvironmentVariable("PROCESSOR_ARCHITECTURE") ?? "") + " " +
                           (Environment.GetEnvironmentVariable("PROCESSOR_ARCHITEW6432") ?? "");
                return a.ToUpperInvariant().Contains("ARM64");
            }
        }

        public static string RuntimeKey
        {
            get
            {
                if (Windows) return Arm ? "windows-arm64" : Environment.Is64BitOperatingSystem ? "windows-x64" : "windows-x86";
                if (Mac) return "mac-os";
                return "linux";
            }
        }

        public static string Sep { get { return Windows ? ";" : ":"; } }
    }

    /** Загрузки: повторы, проверка SHA-1, несколько потоков. */
    static class Net
    {
        public const string Agent = "OverVisualsLauncher/2.0";

        static Net()
        {
            try { ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072 | SecurityProtocolType.Tls; } catch { }
            ServicePointManager.DefaultConnectionLimit = 32;
            ServicePointManager.Expect100Continue = false;
        }

        public static HttpWebRequest Request(string url, string method)
        {
            var req = (HttpWebRequest)WebRequest.Create(url);
            req.Method = method;
            req.UserAgent = Agent;
            req.Timeout = 30000;
            req.ReadWriteTimeout = 60000;
            req.AllowAutoRedirect = true;
            req.AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate;
            return req;
        }

        public static string Text(string url)
        {
            Exception last = null;
            for (int t = 0; t < 3; t++)
            {
                try
                {
                    using (var r = Request(url, "GET").GetResponse())
                    using (var rd = new StreamReader(r.GetResponseStream(), Encoding.UTF8)) return rd.ReadToEnd();
                }
                catch (Exception e) { last = e; Thread.Sleep(500 * (t + 1)); }
            }
            throw new Exception("не удалось загрузить " + Short(url) + ": " + last.Message);
        }

        public static string Short(string url)
        {
            try { return new Uri(url).Host; } catch { return url; }
        }

        public static string Sha1(string file)
        {
            using (var s = File.OpenRead(file))
            using (var h = SHA1.Create())
            {
                var sb = new StringBuilder();
                foreach (byte b in h.ComputeHash(s)) sb.Append(b.ToString("x2"));
                return sb.ToString();
            }
        }

        /** Скачивает файл через временный; onBytes получает число новых байт. */
        public static void File_(string url, string file, string sha1, Action<long> onBytes, Func<bool> cancelled)
        {
            Exception last = null;
            for (int t = 0; t < 4; t++)
            {
                if (cancelled != null && cancelled()) throw new OperationCanceledException();
                string tmp = file + ".part";
                long got = 0;
                try
                {
                    Directory.CreateDirectory(Path.GetDirectoryName(file));
                    using (var r = Request(url, "GET").GetResponse())
                    using (var src = r.GetResponseStream())
                    using (var dst = File.Create(tmp))
                    {
                        var buf = new byte[65536];
                        int n;
                        while ((n = src.Read(buf, 0, buf.Length)) > 0)
                        {
                            if (cancelled != null && cancelled()) throw new OperationCanceledException();
                            dst.Write(buf, 0, n);
                            got += n;
                            if (onBytes != null) onBytes(n);
                        }
                    }
                    if (!string.IsNullOrEmpty(sha1) && !Sha1(tmp).Equals(sha1, StringComparison.OrdinalIgnoreCase))
                        throw new IOException("контрольная сумма не совпала");
                    if (File.Exists(file)) File.Delete(file);
                    File.Move(tmp, file);
                    return;
                }
                catch (OperationCanceledException) { try { File.Delete(tmp); } catch { } throw; }
                catch (Exception e)
                {
                    last = e;
                    if (onBytes != null && got > 0) onBytes(-got);
                    try { File.Delete(tmp); } catch { }
                    Thread.Sleep(700 * (t + 1));
                }
            }
            throw new Exception("не удалось скачать " + Path.GetFileName(file) + " (" + Short(url) + "): " + last.Message);
        }
    }

    /** Один файл, который должен лежать на диске. */
    class Item
    {
        public string Url, Path, Sha1;
        public long Size;
        public bool Exec;
    }

    /** Готовая команда запуска. */
    class LaunchSpec
    {
        public string Java, WorkDir;
        public List<string> Args = new List<string>();
    }

    /** Отчёт о ходе установки для окна. */
    interface IReport
    {
        void Status(string text);
        void Progress(long done, long total);
        void Log(string line);
        bool Cancelled { get; }
    }

    /**
     * Ставит всё нужное для игры в папку данных и собирает команду запуска:
     * Minecraft 1.21.4 (клиент, библиотеки, ресурсы), Fabric Loader, Java от Mojang, Fabric API и сам мод.
     * Ничего, кроме интернета при первом запуске, не нужно: ни Gradle, ни исходников, ни своей Java.
     */
    class Installer
    {
        /** Версии игры, под которые собран мод: версия -> (Fabric Loader, Fabric API). */
        public static readonly string[][] Versions =
        {
            new[] { "1.21.4", "0.16.10", "0.119.4+1.21.4" },
            new[] { "1.21.11", "0.18.4", "0.141.7+1.21.11" },
        };

        public static string Mc
        {
            get
            {
                string v = Settings.Get("version");
                foreach (var x in Versions) if (x[0] == v) return v;
                return Versions[0][0];
            }
        }

        static string[] Row { get { foreach (var x in Versions) if (x[0] == Mc) return x; return Versions[0]; } }
        const string Manifest = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
        const string Runtimes = "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";
        const string Assets = "https://resources.download.minecraft.net/";

        readonly IReport rep;
        readonly bool verify;
        string root, game;

        public Installer(IReport rep, bool verify)
        {
            this.rep = rep;
            this.verify = verify;
        }

        string Dir(params string[] p)
        {
            string r = root;
            foreach (string s in p) r = Path.Combine(r, s);
            return r;
        }

        /** JSON с запасной копией на диске: без интернета игра всё равно запустится, если уже ставилась. */
        object CachedJson(string url, string file, string sha1)
        {
            if (File.Exists(file) && !string.IsNullOrEmpty(sha1))
            {
                try { if (Net.Sha1(file).Equals(sha1, StringComparison.OrdinalIgnoreCase)) return Json.Parse(File.ReadAllText(file, Encoding.UTF8)); }
                catch { }
            }
            try
            {
                string text = Net.Text(url);
                object o = Json.Parse(text);
                Directory.CreateDirectory(Path.GetDirectoryName(file));
                File.WriteAllText(file, text, new UTF8Encoding(false));
                return o;
            }
            catch (Exception)
            {
                if (File.Exists(file))
                {
                    rep.Log("[сеть] нет связи, беру сохранённый " + Path.GetFileName(file));
                    return Json.Parse(File.ReadAllText(file, Encoding.UTF8));
                }
                throw;
            }
        }

        static string MavenPath(string name)
        {
            string[] p = name.Split(':');
            string ext = "jar";
            if (p[p.Length - 1].Contains("@")) { string[] q = p[p.Length - 1].Split('@'); p[p.Length - 1] = q[0]; ext = q[1]; }
            string file = p[1] + "-" + p[2] + (p.Length > 3 ? "-" + p[3] : "") + "." + ext;
            return p[0].Replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + file;
        }

        static string LibKey(string name)
        {
            string[] p = name.Split(':');
            return p[0] + ":" + p[1] + (p.Length > 3 ? ":" + p[3] : "");
        }

        public static bool Allowed(object rules, bool customRes)
        {
            var list = rules as List<object>;
            if (list == null) return true;
            bool allow = false;
            foreach (object r in list)
            {
                bool match = true;
                var os = Json.O(r, "os");
                if (os != null)
                {
                    string n = Json.S(os, "name");
                    if (n.Length > 0 && n != Os.Name) match = false;
                    string a = Json.S(os, "arch");
                    if (a == "x86" && Environment.Is64BitProcess) match = false;
                }
                var f = Json.O(r, "features");
                if (f != null)
                    foreach (var kv in f)
                    {
                        bool have = kv.Key == "has_custom_resolution" && customRes;
                        if (!(kv.Value is bool) || (bool)kv.Value != have) match = false;
                    }
                if (match) allow = Json.S(r, "action") == "allow";
            }
            return allow;
        }

        /** Скачивает недостающее (несколько потоков, общий прогресс по байтам). */
        void Fetch(List<Item> items, string what)
        {
            var need = new List<Item>();
            rep.Status("Проверка файлов: " + what);
            foreach (var it in items)
            {
                if (rep.Cancelled) throw new OperationCanceledException();
                var fi = new FileInfo(it.Path);
                bool ok = fi.Exists && (it.Size < 0 || fi.Length == it.Size);
                if (ok && verify && !string.IsNullOrEmpty(it.Sha1))
                    try { ok = Net.Sha1(it.Path).Equals(it.Sha1, StringComparison.OrdinalIgnoreCase); } catch { ok = false; }
                if (!ok) need.Add(it);
            }
            if (need.Count == 0) return;
            long total = 0, done = 0;
            foreach (var it in need) total += Math.Max(0, it.Size);
            rep.Log("[загрузка] " + what + ": " + need.Count + " файлов, " + (total / 1048576.0).ToString("0.0", CultureInfo.InvariantCulture) + " МБ");
            rep.Status("Загрузка: " + what);
            int next = -1, left = need.Count;
            Exception error = null;
            object lk = new object();
            int threads = Math.Min(12, need.Count);
            var done1 = new ManualResetEvent(false);
            for (int t = 0; t < threads; t++)
            {
                var th = new Thread(delegate ()
                {
                    while (true)
                    {
                        int i = Interlocked.Increment(ref next);
                        if (i >= need.Count) break;
                        var it = need[i];
                        try
                        {
                            if (error == null)
                                Net.File_(it.Url, it.Path, it.Sha1, delegate (long n)
                                {
                                    long d = Interlocked.Add(ref done, n);
                                    rep.Progress(d, total);
                                }, delegate { return rep.Cancelled || error != null; });
                        }
                        catch (Exception e) { lock (lk) if (error == null) error = e; }
                        if (Interlocked.Decrement(ref left) == 0) done1.Set();
                    }
                });
                th.IsBackground = true;
                th.Start();
            }
            done1.WaitOne();
            if (rep.Cancelled) throw new OperationCanceledException();
            if (error != null) throw error;
            if (!Os.Windows)
            {
                var ex = new List<string>();
                foreach (var it in need) if (it.Exec) ex.Add(it.Path);
                Chmod(ex);
            }
        }

        static void Chmod(List<string> files)
        {
            for (int i = 0; i < files.Count; i += 100)
            {
                var sb = new StringBuilder("+x");
                for (int k = i; k < Math.Min(files.Count, i + 100); k++) sb.Append(" \"").Append(files[k]).Append('"');
                try
                {
                    var p = Process.Start(new ProcessStartInfo("chmod", sb.ToString()) { UseShellExecute = false, CreateNoWindow = true });
                    p.WaitForExit();
                }
                catch { }
            }
        }

        /** Java от Mojang (та же, что ставит официальный лаунчер). Возвращает путь к java(w). */
        string Java(string component)
        {
            string home = Dir("runtime", component);
            string bin = Os.Mac ? Path.Combine(home, "jre.bundle/Contents/Home/bin/java") :
                Path.Combine(home, Os.Windows ? "bin\\javaw.exe" : "bin/java");
            if (Settings.Bool("customjava") && Settings.Get("java").Trim().Length > 0)
            {
                string j = Settings.Get("java").Trim().Trim('"');
                if (Directory.Exists(j)) j = Path.Combine(j, Os.Windows ? "bin\\javaw.exe" : "bin/java");
                if (!File.Exists(j)) throw new Exception("не найдена своя Java: " + j);
                rep.Log("[java] своя: " + j);
                return j;
            }
            rep.Status("Java " + component);
            object all = CachedJson(Runtimes, Dir("runtime", "all.json"), null);
            var arr = Json.A(Json.O(all, Os.RuntimeKey), component);
            if (arr.Count == 0)
            {
                if (File.Exists(bin)) return bin;
                throw new Exception("Mojang не выпускает Java " + component + " для " + Os.RuntimeKey);
            }
            var man = Json.O(arr[0], "manifest");
            object files = CachedJson(Json.S(man, "url"), Dir("runtime", component + ".json"), Json.S(man, "sha1"));
            var items = new List<Item>();
            var links = new List<string[]>();
            foreach (var kv in Json.O(files, "files"))
            {
                string type = Json.S(kv.Value, "type"), path = Path.Combine(home, kv.Key.Replace('/', Path.DirectorySeparatorChar));
                if (type == "directory") Directory.CreateDirectory(path);
                else if (type == "link") links.Add(new[] { path, Json.S(kv.Value, "target") });
                else if (type == "file")
                {
                    var raw = Json.O(Json.O(kv.Value, "downloads"), "raw");
                    items.Add(new Item { Url = Json.S(raw, "url"), Path = path, Sha1 = Json.S(raw, "sha1"), Size = Json.L(raw, "size"), Exec = Json.B(kv.Value, "executable") });
                }
            }
            Fetch(items, "Java " + Json.S(Json.O(arr[0], "version"), "name"));
            if (!Os.Windows)
                foreach (var l in links)
                    if (!File.Exists(l[0]))
                        try { Process.Start(new ProcessStartInfo("ln", "-s \"" + l[1] + "\" \"" + l[0] + "\"") { UseShellExecute = false }).WaitForExit(); } catch { }
            if (!File.Exists(bin)) throw new Exception("Java скачалась, но не найден " + bin);
            return bin;
        }

        /** Мод: файл рядом с лаунчером или последний релиз с GitHub. */
        void Mod(string mods)
        {
            string target = Path.Combine(mods, "over-visuals.jar");
            // 1) рядом с лаунчером лежит over-visuals*.jar - берём его (так можно поставить джарку, скачанную с сайта)
            FileInfo local = null;
            foreach (string dir in new[] { AppDomain.CurrentDomain.BaseDirectory, Environment.CurrentDirectory })
                try
                {
                    foreach (string f in Directory.GetFiles(dir, "over-visuals*.jar"))
                    {
                        var fi = new FileInfo(f);
                        if (fi.Name.Contains("sources") || ModVersion(fi.Name) != Mc) continue;
                        if (local == null || fi.LastWriteTimeUtc > local.LastWriteTimeUtc) local = fi;
                    }
                }
                catch { }
            if (local != null)
            {
                var cur = new FileInfo(target);
                if (!cur.Exists || cur.Length != local.Length || cur.LastWriteTimeUtc < local.LastWriteTimeUtc)
                {
                    Directory.CreateDirectory(mods);
                    File.Copy(local.FullName, target, true);
                    File.SetLastWriteTimeUtc(target, local.LastWriteTimeUtc);
                    rep.Log("[мод] взят " + local.Name + " рядом с лаунчером");
                }
                return;
            }
            string url = Settings.Get("modurl").Trim();
            if (url.Length == 0 || Mc != Installer.Versions[0][0]) url = Auth.ModUrl;
            bool have = File.Exists(target);
            if (have && !Settings.Bool("update")) return;
            if (url.Length == 0)
            {
                if (have) return;
                throw new Exception("нет файла мода: положите over-visuals.jar рядом с лаунчером или укажите ссылку в Настройках");
            }
            rep.Status("Проверка обновления мода");
            string tag = "";
            long size = -1;
            try
            {
                using (var r = (HttpWebResponse)Net.Request(url, "HEAD").GetResponse())
                {
                    size = r.ContentLength;
                    tag = (r.Headers["ETag"] ?? "") + "|" + (r.Headers["Last-Modified"] ?? "") + "|" + size;
                }
            }
            catch (Exception e)
            {
                if (have) { rep.Log("[мод] не удалось проверить обновление (" + e.Message + "), играю на текущей версии"); return; }
                throw new Exception("не удалось скачать мод с " + Net.Short(url) + ": " + e.Message +
                                    ". Скачайте over-visuals.jar с сайта и положите рядом с лаунчером");
            }
            string tk = "modtag-" + Mc;
            if (have && tag == Settings.Get(tk)) return;
            if (have && size > 0 && new FileInfo(target).Length == size && Settings.Get(tk).Length == 0) { Settings.Set(tk, tag); return; }
            Fetch(new List<Item> { new Item { Url = url, Path = target, Size = size } }, have ? "обновление мода" : "мод Over Visuals");
            Settings.Set(tk, tag);
            rep.Log("[мод] установлена новая версия (" + (new FileInfo(target).Length / 1048576.0).ToString("0.0", CultureInfo.InvariantCulture) + " МБ)");
        }

        /** Под какую версию игры джарка: по имени файла (over-visuals-1.21.11.jar), без версии - 1.21.4. */
        public static string ModVersion(string name)
        {
            foreach (var x in Versions) if (name.Contains(x[0] + ".jar") || name.Contains(x[0] + "-") || name.Contains("mc" + x[0])) return x[0];
            return Versions[0][0];
        }

        public LaunchSpec Prepare(string nick, string uuid)
        {
            root = Settings.Data;
            game = Settings.GameDir;
            Directory.CreateDirectory(root);
            Directory.CreateDirectory(game);
            string mods = Path.Combine(game, "mods");
            Directory.CreateDirectory(mods);
            // первый запуск: русский язык и без окна «Добро пожаловать» про экранного диктора
            string opts = Path.Combine(game, "options.txt");
            if (!File.Exists(opts)) File.WriteAllText(opts, "onboardAccessibility:false\nlang:ru_ru\nnarrator:0\n", new UTF8Encoding(false));

            // --- Minecraft ---
            rep.Status("Minecraft " + Mc);
            object manifest = CachedJson(Manifest, Dir("versions", "version_manifest_v2.json"), null);
            string vurl = null, vsha = null;
            foreach (object v in Json.A(manifest, "versions"))
                if (Json.S(v, "id") == Mc) { vurl = Json.S(v, "url"); vsha = Json.S(v, "sha1"); }
            if (vurl == null) throw new Exception("в списке Mojang нет версии " + Mc);
            object ver = CachedJson(vurl, Dir("versions", Mc, Mc + ".json"), vsha);

            // --- Fabric ---
            string loader = Settings.Get("loader").Trim();
            if (loader.Length == 0) loader = Row[1];
            string fid = "fabric-loader-" + loader + "-" + Mc;
            object fab = CachedJson("https://meta.fabricmc.net/v2/versions/loader/" + Mc + "/" + Uri.EscapeDataString(loader) + "/profile/json",
                Dir("versions", fid, fid + ".json"), null);

            bool customRes = !Settings.Bool("fullscreen");
            var items = new List<Item>();
            var cp = new List<string>();
            var seen = new HashSet<string>();
            foreach (object lib in Json.A(fab, "libraries"))
            {
                string name = Json.S(lib, "name");
                if (!seen.Add(LibKey(name))) continue;
                string path = MavenPath(name), baseUrl = Json.S(lib, "url");
                if (baseUrl.Length == 0) baseUrl = "https://maven.fabricmc.net/";
                string file = Dir("libraries", path.Replace('/', Path.DirectorySeparatorChar));
                items.Add(new Item { Url = baseUrl.TrimEnd('/') + "/" + path, Path = file, Sha1 = Json.S(lib, "sha1"), Size = Json.L(lib, "size") });
                cp.Add(file);
            }
            foreach (object lib in Json.A(ver, "libraries"))
            {
                if (!Allowed(Json.A(lib, "rules").Count > 0 ? (object)Json.A(lib, "rules") : null, customRes)) continue;
                var art = Json.O(Json.O(lib, "downloads"), "artifact");
                if (art == null) continue;
                string name = Json.S(lib, "name");
                if (!seen.Add(LibKey(name))) continue;
                string file = Dir("libraries", Json.S(art, "path").Replace('/', Path.DirectorySeparatorChar));
                items.Add(new Item { Url = Json.S(art, "url"), Path = file, Sha1 = Json.S(art, "sha1"), Size = Json.L(art, "size") });
                cp.Add(file);
            }
            var client = Json.O(Json.O(ver, "downloads"), "client");
            string clientJar = Dir("versions", Mc, Mc + ".jar");
            items.Add(new Item { Url = Json.S(client, "url"), Path = clientJar, Sha1 = Json.S(client, "sha1"), Size = Json.L(client, "size") });
            cp.Add(clientJar);

            // Fabric API - нужна моду
            string fapi = Settings.Get("fabricapi").Trim();
            if (fapi.Length == 0) fapi = Row[2];
            string fapiFile = Path.Combine(mods, "fabric-api-" + fapi + ".jar");
            foreach (string old in Directory.GetFiles(mods, "fabric-api-*.jar"))
                if (!old.Equals(fapiFile, StringComparison.OrdinalIgnoreCase)) try { File.Delete(old); } catch { }
            items.Add(new Item { Url = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/" + fapi + "/fabric-api-" + fapi + ".jar", Path = fapiFile, Size = -1 });
            Fetch(items, "Minecraft и Fabric");

            // --- ресурсы (звуки, языки) ---
            var ai = Json.O(ver, "assetIndex");
            string aid = Json.S(ai, "id");
            object index = CachedJson(Json.S(ai, "url"), Dir("assets", "indexes", aid + ".json"), Json.S(ai, "sha1"));
            var assets = new List<Item>();
            var hashes = new HashSet<string>();
            foreach (var kv in Json.O(index, "objects"))
            {
                string h = Json.S(kv.Value, "hash");
                if (!hashes.Add(h)) continue;
                string sub = h.Substring(0, 2);
                assets.Add(new Item { Url = Assets + sub + "/" + h, Path = Dir("assets", "objects", sub, h), Sha1 = h, Size = Json.L(kv.Value, "size") });
            }
            Fetch(assets, "ресурсы игры");

            // --- Java и мод ---
            string java = Java(Json.S(Json.O(ver, "javaVersion"), "component"));
            Mod(mods);

            // --- команда запуска ---
            string natives = Dir("versions", Mc, "natives");
            Directory.CreateDirectory(natives);
            var vars = new Dictionary<string, string>
            {
                { "auth_player_name", nick }, { "version_name", fid }, { "game_directory", game }, { "assets_root", Dir("assets") },
                { "assets_index_name", aid }, { "auth_uuid", uuid }, { "auth_access_token", "0" }, { "clientid", "0" }, { "auth_xuid", "0" },
                { "user_type", "legacy" }, { "version_type", "Over Visuals" }, { "natives_directory", natives },
                { "launcher_name", "over-visuals" }, { "launcher_version", "2.0" }, { "classpath", string.Join(Os.Sep, cp.ToArray()) },
                { "classpath_separator", Os.Sep }, { "library_directory", Dir("libraries") },
                { "resolution_width", Math.Max(320, Settings.Int("width")).ToString() }, { "resolution_height", Math.Max(240, Settings.Int("height")).ToString() },
            };
            var spec = new LaunchSpec { Java = java, WorkDir = game };
            int ram = Math.Max(1024, Settings.Int("ram"));
            spec.Args.Add("-Xmx" + ram + "M");
            spec.Args.Add("-Xms" + Math.Min(ram, 1024) + "M");
            spec.Args.AddRange(SplitArgs(Settings.Get("jvm")));
            Args(Json.O(ver, "arguments"), "jvm", vars, spec.Args, customRes);
            Args(Json.O(fab, "arguments"), "jvm", vars, spec.Args, customRes);
            spec.Args.Add(Json.S(fab, "mainClass"));
            Args(Json.O(ver, "arguments"), "game", vars, spec.Args, customRes);
            Args(Json.O(fab, "arguments"), "game", vars, spec.Args, customRes);
            if (Settings.Bool("fullscreen")) spec.Args.Add("--fullscreen");
            rep.Status("Готово");
            return spec;
        }

        static void Args(object args, string kind, Dictionary<string, string> vars, List<string> outList, bool customRes)
        {
            foreach (object a in Json.A(args, kind))
            {
                if (a is string) { outList.Add(Sub((string)a, vars)); continue; }
                if (!Allowed(Json.A(a, "rules"), customRes)) continue;
                object v = ((Dictionary<string, object>)a)["value"];
                if (v is string) outList.Add(Sub((string)v, vars));
                else foreach (object s in (List<object>)v) outList.Add(Sub((string)s, vars));
            }
        }

        static string Sub(string s, Dictionary<string, string> vars)
        {
            foreach (var kv in vars) s = s.Replace("${" + kv.Key + "}", kv.Value);
            return s;
        }

        public static List<string> SplitArgs(string s)
        {
            var list = new List<string>();
            var sb = new StringBuilder();
            bool q = false;
            foreach (char c in s ?? "")
            {
                if (c == '"') { q = !q; continue; }
                if (char.IsWhiteSpace(c) && !q) { if (sb.Length > 0) { list.Add(sb.ToString()); sb.Length = 0; } continue; }
                sb.Append(c);
            }
            if (sb.Length > 0) list.Add(sb.ToString());
            return list;
        }

        /** Строка аргументов для Process (правила кавычек Windows). */
        public static string Quote(List<string> args)
        {
            var sb = new StringBuilder();
            foreach (string a in args)
            {
                if (sb.Length > 0) sb.Append(' ');
                if (a.Length > 0 && a.IndexOfAny(new[] { ' ', '\t', '"' }) < 0) { sb.Append(a); continue; }
                sb.Append('"');
                int bs = 0;
                foreach (char c in a)
                {
                    if (c == '\\') { bs++; continue; }
                    if (c == '"') { sb.Append('\\', bs * 2 + 1); sb.Append('"'); bs = 0; continue; }
                    sb.Append('\\', bs);
                    bs = 0;
                    sb.Append(c);
                }
                sb.Append('\\', bs * 2);
                sb.Append('"');
            }
            return sb.ToString();
        }

        /** UUID офлайн-игрока, как у самого Minecraft: MD5("OfflinePlayer:" + ник), версия 3. */
        public static string OfflineUuid(string nick)
        {
            byte[] h;
            using (var md5 = MD5.Create()) h = md5.ComputeHash(Encoding.UTF8.GetBytes("OfflinePlayer:" + nick));
            h[6] = (byte)((h[6] & 0x0f) | 0x30);
            h[8] = (byte)((h[8] & 0x3f) | 0x80);
            var sb = new StringBuilder();
            for (int i = 0; i < 16; i++)
            {
                if (i == 4 || i == 6 || i == 8 || i == 10) sb.Append('-');
                sb.Append(h[i].ToString("x2"));
            }
            return sb.ToString();
        }
    }

    /** Аккаунты сайта (docs/accounts.json в репозитории): логин или UID + пароль, PBKDF2-SHA256. */
    static class Auth
    {
        /** Подставляется при сборке на GitHub (workflow release). */
        public const string BuiltRepo = "__OV_REPO__";
        const string DefaultRepo = "ReworkEeg/over-visuals";
        public static string Login = "", Uid = "", Hash = "";

        public static bool Signed { get { return Login.Length > 0; } }

        public static string Repo
        {
            get
            {
                string r = Settings.Get("repo").Trim('/').Replace("https://github.com/", "").Replace(".git", "");
                if (r.Contains("/")) return r;
                return BuiltRepo.StartsWith("__") ? DefaultRepo : BuiltRepo;
            }
        }

        public static string Site
        {
            get
            {
                string[] p = Repo.Split('/');
                return "https://" + p[0].ToLowerInvariant() + ".github.io/" + p[1] + "/";
            }
        }

        public static string ModUrl { get { return "https://github.com/" + Repo + "/releases/latest/download/over-visuals-" + Installer.Mc + ".jar"; } }

        public static string Pbkdf2(string password, string saltHex, int iter)
        {
            byte[] salt = new byte[saltHex.Length / 2];
            for (int i = 0; i < salt.Length; i++) salt[i] = Convert.ToByte(saltHex.Substring(i * 2, 2), 16);
            using (var hmac = new HMACSHA256(Encoding.UTF8.GetBytes(password)))
            {
                byte[] block = new byte[salt.Length + 4];
                Buffer.BlockCopy(salt, 0, block, 0, salt.Length);
                block[block.Length - 1] = 1;
                byte[] u = hmac.ComputeHash(block), t = (byte[])u.Clone();
                for (int n = 1; n < iter; n++)
                {
                    u = hmac.ComputeHash(u);
                    for (int k = 0; k < t.Length; k++) t[k] ^= u[k];
                }
                var sb = new StringBuilder();
                foreach (byte b in t) sb.Append(b.ToString("x2"));
                return sb.ToString();
            }
        }

        /** Вход: логин или UID и пароль. Возвращает текст ошибки или null. */
        public static string SignIn(string who, string password, bool hashed)
        {
            object list;
            try { list = Json.Parse(Net.Text("https://raw.githubusercontent.com/" + Repo + "/main/docs/accounts.json?t=" + DateTime.UtcNow.Ticks)); }
            catch (Exception) { return "нет связи с сайтом аккаунтов"; }
            foreach (object a in Json.A(list, "users"))
            {
                string login = Json.S(a, "login"), uid = Json.S(a, "uid");
                if (!login.Equals(who, StringComparison.OrdinalIgnoreCase) && uid != who) continue;
                long iter = Json.L(a, "iter");
                string h = hashed ? password : Pbkdf2(password, Json.S(a, "salt"), iter > 0 ? (int)iter : 120000);
                if (h != Json.S(a, "hash")) return "неверный пароль";
                Login = login;
                Uid = uid;
                Hash = h;
                return null;
            }
            return "аккаунт не найден (после регистрации подождите пару минут)";
        }

        public static void Remember()
        {
            try
            {
                byte[] data = ProtectedData.Protect(Encoding.UTF8.GetBytes(Login + "\n" + Hash), null, DataProtectionScope.CurrentUser);
                Settings.Set("auth", Convert.ToBase64String(data));
            }
            catch { }
        }

        public static void SignOut()
        {
            Login = Uid = Hash = "";
            Settings.Set("auth", null);
        }

        /** Сохранённый вход: проверяется по актуальному списку аккаунтов. */
        public static void Restore()
        {
            try
            {
                string v = Settings.Get("auth");
                if (v.Length == 0) return;
                string[] p = Encoding.UTF8.GetString(ProtectedData.Unprotect(Convert.FromBase64String(v), null, DataProtectionScope.CurrentUser)).Split('\n');
                if (p.Length == 2 && SignIn(p[0], p[1], true) != null) Login = Uid = Hash = "";
            }
            catch { }
        }
    }
}
