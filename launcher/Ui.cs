// Over Visuals Launcher - окно: главная (запуск, выбор версии), настройки, консоль, вход в аккаунт сайта.
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Drawing.Text;
using System.Globalization;
using System.IO;
using System.Text;
using System.Threading;
using System.Windows.Forms;

[assembly: System.Reflection.AssemblyTitle("Over Visuals Launcher")]
[assembly: System.Reflection.AssemblyProduct("Over Visuals")]
[assembly: System.Reflection.AssemblyVersion("2.0.0.0")]

namespace OverVisuals
{
    static class G
    {
        public static readonly Color Bg = Color.FromArgb(12, 12, 15);
        public static readonly Color Side = Color.FromArgb(16, 16, 20);
        public static readonly Color Card = Color.FromArgb(22, 22, 27);
        public static readonly Color Card2 = Color.FromArgb(29, 29, 35);
        public static readonly Color Line = Color.FromArgb(40, 40, 48);
        public static readonly Color Fg = Color.FromArgb(244, 244, 247);
        public static readonly Color Sub = Color.FromArgb(140, 140, 152);
        public static readonly Color Red = Color.FromArgb(240, 84, 84);
        public static readonly Color Green = Color.FromArgb(88, 214, 141);
        public static readonly Color[] Accents =
        {
            Color.FromArgb(139, 92, 246), Color.FromArgb(59, 130, 246), Color.FromArgb(236, 72, 153),
            Color.FromArgb(16, 185, 129), Color.FromArgb(245, 158, 11), Color.FromArgb(230, 230, 235),
        };

        public static Color Accent { get { int i = Settings.Int("accent"); return Accents[Math.Max(0, Math.Min(Accents.Length - 1, i))]; } }

        static readonly Dictionary<string, Font> fonts = new Dictionary<string, Font>();
        static string family;

        public static Font F(float px, bool bold)
        {
            if (family == null)
            {
                family = "Arial";
                using (var fc = new InstalledFontCollection())
                    foreach (var f in fc.Families)
                        if (f.Name == "Segoe UI") { family = "Segoe UI"; break; }
            }
            string key = px + (bold ? "b" : "r");
            Font font;
            if (!fonts.TryGetValue(key, out font)) fonts[key] = font = new Font(family, px, bold ? FontStyle.Bold : FontStyle.Regular, GraphicsUnit.Pixel);
            return font;
        }

        public static GraphicsPath Round(RectangleF r, float rad)
        {
            var p = new GraphicsPath();
            float d = Math.Min(rad * 2, Math.Min(r.Width, r.Height));
            if (d <= 0.5f) { p.AddRectangle(r); return p; }
            p.AddArc(r.X, r.Y, d, d, 180, 90);
            p.AddArc(r.Right - d, r.Y, d, d, 270, 90);
            p.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
            p.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            p.CloseFigure();
            return p;
        }

        public static void Fill(Graphics g, RectangleF r, float rad, Color c)
        {
            using (var p = Round(r, rad)) using (var b = new SolidBrush(c)) g.FillPath(b, p);
        }

        public static void Stroke(Graphics g, RectangleF r, float rad, Color c)
        {
            using (var p = Round(r, rad)) using (var pen = new Pen(c, 1)) g.DrawPath(pen, p);
        }

        public static Color A(Color c, float a) { return Color.FromArgb(Math.Max(0, Math.Min(255, (int)(a * 255))), c); }

        public static Color Mix(Color a, Color b, float k)
        {
            k = Math.Max(0, Math.Min(1, k));
            return Color.FromArgb((int)(a.A + (b.A - a.A) * k), (int)(a.R + (b.R - a.R) * k), (int)(a.G + (b.G - a.G) * k), (int)(a.B + (b.B - a.B) * k));
        }

        public static void Text(Graphics g, string s, Font f, Color c, float x, float y)
        {
            using (var b = new SolidBrush(c)) g.DrawString(s, f, b, x, y, StringFormat.GenericTypographic);
        }

        public static void Center(Graphics g, string s, Font f, Color c, RectangleF r)
        {
            using (var b = new SolidBrush(c))
            using (var sf = new StringFormat(StringFormat.GenericTypographic) { Alignment = StringAlignment.Center, LineAlignment = StringAlignment.Center })
                g.DrawString(s, f, b, r, sf);
        }

        public static float W(Graphics g, string s, Font f) { return g.MeasureString(s, f, 10000, StringFormat.GenericTypographic).Width; }

        /** Логотип: шестиугольник с кольцом. */
        public static void Logo(Graphics g, float cx, float cy, float r, Color c)
        {
            var pts = new PointF[6];
            for (int i = 0; i < 6; i++)
            {
                double a = Math.PI / 3 * i - Math.PI / 2;
                pts[i] = new PointF(cx + (float)Math.Cos(a) * r, cy + (float)Math.Sin(a) * r);
            }
            using (var b = new LinearGradientBrush(new RectangleF(cx - r, cy - r, 2 * r, 2 * r), Mix(c, Color.White, 0.35f), c, 60f)) g.FillPolygon(b, pts);
            using (var pen = new Pen(Color.FromArgb(20, 20, 24), r * 0.16f)) g.DrawEllipse(pen, cx - r * 0.38f, cy - r * 0.38f, r * 0.76f, r * 0.76f);
        }
    }

    /** Кликабельная область текущего кадра. */
    class Hot
    {
        public string Id;
        public RectangleF R;
        public Action Click;
        public Action<float> Drag; // для ползунков: доля 0..1 по X
        public Cursor Cursor = Cursors.Hand;
    }

    class LauncherForm : Form, IReport
    {
        const int Wd = 1000, Ht = 620, SideW = 232, TopH = 44;
        enum Page { Home, Settings, Console }

        Page page = Page.Home;
        readonly List<Hot> hots = new List<Hot>();
        readonly Dictionary<string, float> anim = new Dictionary<string, float>();
        string hover, dragId;
        Action<float> drag;
        RectangleF dragRect;
        float pageAnim = 1;
        readonly System.Windows.Forms.Timer timer = new System.Windows.Forms.Timer { Interval = 16 };
        readonly Image hero;

        // состояние запуска
        volatile bool busy, cancel;
        volatile string status = "Готов к запуску";
        long progDone, progTotal;
        Process game;
        bool error;
        float shimmer;

        // поля ввода
        readonly TextBox nick, width_, height_, javaPath, jvm, gameDir, modUrl, logBox, lLogin, lPass;
        readonly List<TextBox> settingsBoxes = new List<TextBox>();
        bool loginOpen;
        string loginMsg = "";
        bool loginBusy;
        Point dragFrom;
        bool moving;

        public LauncherForm()
        {
            Text = "Over Visuals Launcher";
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(Wd, Ht);
            BackColor = G.Bg;
            DoubleBuffered = true;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.UserPaint | ControlStyles.ResizeRedraw, true);
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            try
            {
                var s = typeof(LauncherForm).Assembly.GetManifestResourceStream("hero.jpg");
                if (s != null) hero = Image.FromStream(s);
            }
            catch { }

            nick = Box(Settings.Get("nick"), delegate (string v) { Settings.Set("nick", v.Trim()); });
            nick.MaxLength = 16;
            width_ = Box(Settings.Get("width"), delegate (string v) { Settings.Set("width", Digits(v)); });
            height_ = Box(Settings.Get("height"), delegate (string v) { Settings.Set("height", Digits(v)); });
            javaPath = Box(Settings.Get("java"), delegate (string v) { Settings.Set("java", v.Trim()); });
            jvm = Box(Settings.Get("jvm"), delegate (string v) { Settings.Set("jvm", v); });
            gameDir = Box(Settings.Get("gamedir"), delegate (string v) { Settings.Set("gamedir", v.Trim()); });
            modUrl = Box(Settings.Get("modurl"), delegate (string v) { Settings.Set("modurl", v.Trim()); });
            settingsBoxes.AddRange(new[] { width_, height_, javaPath, jvm, gameDir, modUrl });
            lLogin = Box("", null);
            lPass = Box("", null);
            lPass.UseSystemPasswordChar = true;
            lPass.KeyDown += delegate (object o, KeyEventArgs e) { if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; SignIn(); } };
            logBox = new TextBox
            {
                Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical, BorderStyle = BorderStyle.None, WordWrap = false,
                BackColor = Color.FromArgb(15, 15, 19), ForeColor = Color.FromArgb(200, 200, 210), Font = new Font(FontFamily.GenericMonospace, 9.5f),
            };
            Controls.Add(logBox);

            Shown += delegate { ActiveControl = null; };
            timer.Tick += delegate { Tick(); };
            timer.Start();
            Layout_();
        }

        static string Digits(string v)
        {
            var sb = new StringBuilder();
            foreach (char c in v) if (char.IsDigit(c)) sb.Append(c);
            return sb.ToString();
        }

        TextBox Box(string value, Action<string> changed)
        {
            var t = new TextBox { Text = value, BorderStyle = BorderStyle.None, BackColor = G.Card2, ForeColor = G.Fg, Font = G.F(14, false) };
            if (changed != null) t.TextChanged += delegate { changed(t.Text); };
            Controls.Add(t);
            return t;
        }

        // ---------------- анимации ----------------

        void Tick()
        {
            bool dirty = false;
            var keys = new List<string>(anim.Keys);
            foreach (string k in keys)
            {
                float target = k == hover ? 1 : 0;
                if (k.StartsWith("sel:")) continue;
                float v = anim[k] + (target - anim[k]) * 0.22f;
                if (Math.Abs(v - target) < 0.01f) v = target;
                if (v != anim[k]) { anim[k] = v; dirty = true; }
            }
            if (pageAnim < 1) { pageAnim = Math.Min(1, pageAnim + 0.09f); dirty = true; }
            if (busy || loginBusy) { shimmer = (shimmer + 0.02f) % 1f; dirty = true; }
            if (dirty) Invalidate();
        }

        float H(string id)
        {
            float v;
            if (!anim.TryGetValue(id, out v)) anim[id] = v = 0;
            return v;
        }

        void Go(Page p)
        {
            if (page == p) return;
            page = p;
            pageAnim = 0;
            Layout_();
            Invalidate();
        }

        // ---------------- раскладка полей ввода ----------------

        void Place(TextBox t, RectangleF r, bool visible)
        {
            t.Visible = visible;
            if (!visible) return;
            int h = t.PreferredHeight;
            t.SetBounds((int)r.X + 12, (int)(r.Y + (r.Height - h) / 2), (int)r.Width - 24, h);
        }

        RectangleF Content { get { return new RectangleF(SideW, TopH, Wd - SideW, Ht - TopH); } }

        // координаты полей - те же, что рисуются в OnPaint
        RectangleF NickRect { get { return new RectangleF(SideW + 28, 414, 300, 44); } }

        void Layout_()
        {
            bool home = page == Page.Home && !loginOpen, set = page == Page.Settings && !loginOpen;
            Place(nick, NickRect, home && !Auth.Signed);
            float lx = SideW + 28, rx = SideW + 28 + 362;
            Place(width_, new RectangleF(lx + 18, 200, 140, 38), set);
            Place(height_, new RectangleF(lx + 186, 200, 140, 38), set);
            Place(javaPath, new RectangleF(rx + 18, 156, 314, 38), set && Settings.Bool("customjava"));
            Place(jvm, new RectangleF(rx + 18, 228, 314, 38), set);
            Place(gameDir, new RectangleF(rx + 18, 360, 314, 38), set);
            Place(modUrl, new RectangleF(rx + 18, 432, 314, 38), set);
            logBox.Visible = page == Page.Console && !loginOpen;
            logBox.SetBounds(SideW + 28, TopH + 66, Wd - SideW - 56, Ht - TopH - 94);
            Place(lLogin, new RectangleF(Wd / 2 - 170, 262, 340, 42), loginOpen);
            Place(lPass, new RectangleF(Wd / 2 - 170, 334, 340, 42), loginOpen);
        }

        // ---------------- рисование ----------------

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            hots.Clear();

            g.Clear(G.Bg);
            DrawSide(g);
            DrawTopBar(g);
            var state = g.Save();
            float slide = (1 - Ease(pageAnim)) * 18;
            g.TranslateTransform(0, slide);
            if (page == Page.Home) DrawHome(g);
            else if (page == Page.Settings) DrawSettings(g);
            else DrawConsole(g);
            g.Restore(state);
            if (pageAnim < 1)
                using (var b = new SolidBrush(G.A(G.Bg, 1 - Ease(pageAnim)))) g.FillRectangle(b, Content);
            if (loginOpen) DrawLogin(g);
            using (var pen = new Pen(G.Line)) g.DrawRectangle(pen, 0, 0, Wd - 1, Ht - 1);
        }

        static float Ease(float t) { t = Math.Max(0, Math.Min(1, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }

        void AddHot(string id, RectangleF r, Action click)
        {
            hots.Add(new Hot { Id = id, R = r, Click = click });
        }

        void DrawSide(Graphics g)
        {
            using (var b = new SolidBrush(G.Side)) g.FillRectangle(b, 0, 0, SideW, Ht);
            using (var pen = new Pen(G.Line)) g.DrawLine(pen, SideW - 0.5f, 0, SideW - 0.5f, Ht);
            G.Logo(g, 38, 44, 16, G.Accent);
            G.Text(g, "Over Visuals", G.F(17, true), G.Fg, 64, 30);
            G.Text(g, "Launcher", G.F(12, false), G.Sub, 64, 52);

            string[] names = { "Играть", "Настройки", "Консоль" };
            Page[] pages = { Page.Home, Page.Settings, Page.Console };
            for (int i = 0; i < 3; i++)
            {
                var r = new RectangleF(14, 100 + i * 48, SideW - 28, 40);
                string id = "nav" + i;
                bool sel = page == pages[i];
                float h = H(id);
                if (sel) G.Fill(g, r, 11, G.A(G.Accent, 0.16f));
                else if (h > 0) G.Fill(g, r, 11, G.A(Color.White, 0.05f * h));
                if (sel) G.Fill(g, new RectangleF(r.X, r.Y + 11, 3, 18), 1.5f, G.Accent);
                NavIcon(g, i, r.X + 24, r.Y + 20, sel ? G.Accent : G.Mix(G.Sub, G.Fg, h));
                G.Text(g, names[i], G.F(14, sel), sel ? G.Fg : G.Mix(G.Sub, G.Fg, h), r.X + 46, r.Y + 11);
                Page p = pages[i];
                AddHot(id, r, delegate { Go(p); });
            }
            var site = new RectangleF(14, 100 + 3 * 48, SideW - 28, 40);
            float hs = H("site");
            if (hs > 0) G.Fill(g, site, 11, G.A(Color.White, 0.05f * hs));
            NavIcon(g, 3, site.X + 24, site.Y + 20, G.Mix(G.Sub, G.Fg, hs));
            G.Text(g, "Сайт", G.F(14, false), G.Mix(G.Sub, G.Fg, hs), site.X + 46, site.Y + 11);
            AddHot("site", site, delegate { Open(Auth.Site); });

            // аккаунт
            var card = new RectangleF(14, Ht - 86, SideW - 28, 70);
            G.Fill(g, card, 14, G.Card);
            string name = Auth.Signed ? Auth.Login : (nick.Text.Trim().Length > 0 ? nick.Text.Trim() : "Player");
            var av = new RectangleF(card.X + 12, card.Y + 15, 40, 40);
            G.Fill(g, av, 12, G.A(G.Accent, 0.25f));
            G.Center(g, name.Substring(0, 1).ToUpperInvariant(), G.F(18, true), G.Fg, av);
            G.Text(g, Clip(g, name, G.F(14, true), 110), G.F(14, true), G.Fg, card.X + 62, card.Y + 15);
            G.Text(g, Auth.Signed ? "UID " + Auth.Uid : "Гость", G.F(12, false), Auth.Signed ? G.Accent : G.Sub, card.X + 62, card.Y + 36);
            var btn = new RectangleF(card.Right - 56, card.Y + 21, 44, 28);
            float hb = H("acc");
            G.Fill(g, btn, 9, G.A(Color.White, 0.06f + 0.08f * hb));
            G.Center(g, Auth.Signed ? "Выйти" : "Войти", G.F(11, true), G.Fg, btn);
            AddHot("acc", btn, delegate
            {
                if (Auth.Signed) { Auth.SignOut(); Layout_(); Invalidate(); }
                else { loginOpen = true; loginMsg = ""; Layout_(); lLogin.Focus(); Invalidate(); }
            });
        }

        static string Clip(Graphics g, string s, Font f, float w)
        {
            if (G.W(g, s, f) <= w) return s;
            while (s.Length > 1 && G.W(g, s + "…", f) > w) s = s.Substring(0, s.Length - 1);
            return s + "…";
        }

        static void NavIcon(Graphics g, int i, float cx, float cy, Color c)
        {
            using (var pen = new Pen(c, 1.8f) { LineJoin = LineJoin.Round, StartCap = LineCap.Round, EndCap = LineCap.Round })
            using (var b = new SolidBrush(c))
            {
                if (i == 0) g.FillPolygon(b, new[] { new PointF(cx - 4, cy - 6), new PointF(cx + 6, cy), new PointF(cx - 4, cy + 6) });
                else if (i == 1)
                {
                    g.DrawEllipse(pen, cx - 3.5f, cy - 3.5f, 7, 7);
                    for (int k = 0; k < 8; k++)
                    {
                        double a = Math.PI / 4 * k;
                        g.DrawLine(pen, cx + (float)Math.Cos(a) * 5.5f, cy + (float)Math.Sin(a) * 5.5f, cx + (float)Math.Cos(a) * 7.5f, cy + (float)Math.Sin(a) * 7.5f);
                    }
                }
                else if (i == 2)
                {
                    g.DrawRectangle(pen, cx - 7, cy - 6, 14, 12);
                    g.DrawLine(pen, cx - 4, cy - 2, cx - 1, cy + 0.5f);
                    g.DrawLine(pen, cx - 1, cy + 0.5f, cx - 4, cy + 3);
                }
                else
                {
                    g.DrawEllipse(pen, cx - 7, cy - 7, 14, 14);
                    g.DrawEllipse(pen, cx - 3, cy - 7, 6, 14);
                    g.DrawLine(pen, cx - 7, cy, cx + 7, cy);
                }
            }
        }

        void DrawTopBar(Graphics g)
        {
            string[] titles = { "Играть", "Настройки", "Консоль" };
            G.Text(g, titles[(int)page], G.F(13, true), G.Sub, SideW + 28, 15);
            var close = new RectangleF(Wd - 46, 0, 46, 40);
            var min = new RectangleF(Wd - 92, 0, 46, 40);
            float hc = H("close"), hm = H("min");
            if (hc > 0) using (var b = new SolidBrush(G.A(G.Red, 0.85f * hc))) g.FillRectangle(b, close);
            if (hm > 0) using (var b = new SolidBrush(G.A(Color.White, 0.07f * hm))) g.FillRectangle(b, min);
            using (var pen = new Pen(G.Fg, 1.4f))
            {
                g.DrawLine(pen, close.X + 18, 15, close.X + 28, 25);
                g.DrawLine(pen, close.X + 28, 15, close.X + 18, 25);
                g.DrawLine(pen, min.X + 18, 20.5f, min.X + 28, 20.5f);
            }
            AddHot("close", close, delegate { Close(); });
            AddHot("min", min, delegate { WindowState = FormWindowState.Minimized; });
        }

        // ---------------- главная ----------------

        void DrawHome(Graphics g)
        {
            float x = SideW + 28, w = Wd - SideW - 56;
            var heroR = new RectangleF(x, 56, w, 236);
            using (var path = G.Round(heroR, 20))
            {
                var st = g.Save();
                g.SetClip(path);
                if (hero != null)
                {
                    float k = Math.Max(heroR.Width / hero.Width, heroR.Height / hero.Height);
                    float iw = hero.Width * k, ih = hero.Height * k;
                    g.DrawImage(hero, heroR.X + (heroR.Width - iw) / 2, heroR.Y + (heroR.Height - ih) * 0.55f, iw, ih);
                }
                else using (var b = new LinearGradientBrush(heroR, G.A(G.Accent, 0.6f), G.Card, 30f)) g.FillRectangle(b, heroR);
                using (var b = new LinearGradientBrush(heroR, Color.FromArgb(235, 10, 10, 14), Color.FromArgb(20, 10, 10, 14), 0f)) g.FillRectangle(b, heroR);
                using (var b = new LinearGradientBrush(new RectangleF(heroR.X, heroR.Bottom - 90, heroR.Width, 91), Color.FromArgb(0, 10, 10, 14), Color.FromArgb(170, 10, 10, 14), 90f))
                    g.FillRectangle(b, heroR.X, heroR.Bottom - 90, heroR.Width, 90);
                g.Restore(st);
            }
            G.Stroke(g, heroR, 20, G.A(Color.White, 0.08f));
            var badge = new RectangleF(heroR.X + 28, heroR.Y + 28, 0, 26);
            string bt = "Minecraft " + Installer.Mc + "  •  Fabric";
            badge.Width = G.W(g, bt, G.F(12, true)) + 24;
            G.Fill(g, badge, 13, G.A(G.Accent, 0.28f));
            G.Center(g, bt, G.F(12, true), G.Fg, badge);
            G.Text(g, "Over Visuals", G.F(44, true), G.Fg, heroR.X + 26, heroR.Y + 66);
            G.Text(g, "Визуальный клиент: Liquid Glass, Target HUD, ауры, трейлы,", G.F(14, false), G.A(G.Fg, 0.75f), heroR.X + 30, heroR.Y + 128);
            G.Text(g, "гардероб с косметикой, ножи и своё главное меню.", G.F(14, false), G.A(G.Fg, 0.75f), heroR.X + 30, heroR.Y + 148);

            // выбор версии
            G.Text(g, "ВЕРСИЯ ИГРЫ", G.F(11, true), G.Sub, x, 310);
            float vx = x;
            for (int i = 0; i < Installer.Versions.Length; i++)
            {
                string v = Installer.Versions[i][0];
                var r = new RectangleF(vx, 330, 150, 52);
                bool sel = Installer.Mc == v;
                string id = "ver" + i;
                float h = H(id);
                G.Fill(g, r, 14, sel ? G.A(G.Accent, 0.18f) : G.Mix(G.Card, G.Card2, h));
                G.Stroke(g, r, 14, sel ? G.A(G.Accent, 0.9f) : G.A(Color.White, 0.06f));
                G.Text(g, v, G.F(16, true), G.Fg, r.X + 16, r.Y + 8);
                G.Text(g, i == 0 ? "Fabric • стабильная" : "Fabric • новая", G.F(11, false), sel ? G.Mix(G.Accent, G.Fg, 0.4f) : G.Sub, r.X + 16, r.Y + 30);
                if (sel)
                {
                    var dot = new RectangleF(r.Right - 26, r.Y + 19, 14, 14);
                    G.Fill(g, dot, 7, G.Accent);
                    using (var pen = new Pen(Color.White, 1.8f)) g.DrawLines(pen, new[] { new PointF(dot.X + 3.5f, dot.Y + 7), new PointF(dot.X + 6, dot.Y + 9.5f), new PointF(dot.X + 10.5f, dot.Y + 4.5f) });
                }
                AddHot(id, r, delegate { if (!busy && game == null) { Settings.Set("version", v); status = "Готов к запуску"; error = false; Invalidate(); } });
                vx += 162;
            }

            // ник
            G.Text(g, Auth.Signed ? "АККАУНТ" : "НИК В ИГРЕ", G.F(11, true), G.Sub, x, 394);
            var nr = NickRect;
            G.Fill(g, nr, 12, G.Card2);
            if (Auth.Signed)
            {
                G.Text(g, Auth.Login, G.F(15, true), G.Fg, nr.X + 14, nr.Y + 12);
                G.Text(g, "вход с сайта", G.F(12, false), G.Accent, nr.X + 20 + G.W(g, Auth.Login, G.F(15, true)), nr.Y + 15);
            }

            // кнопка "Играть"
            var play = new RectangleF(x + w - 260, 330, 260, 128);
            float hp = H("play");
            Color a1 = G.Accent, a2 = G.Mix(G.Accent, Color.White, 0.25f);
            if (busy || game != null) { a1 = G.Mix(G.Card2, G.Accent, 0.35f); a2 = G.Mix(G.Card2, G.Accent, 0.5f); }
            using (var path = G.Round(play, 20))
            using (var b = new LinearGradientBrush(play, G.Mix(a1, Color.White, 0.08f * hp), G.Mix(a2, Color.White, 0.08f * hp), 20f))
                g.FillPath(b, path);
            if (busy)
            {
                var st = g.Save();
                using (var path = G.Round(play, 20)) g.SetClip(path);
                float sx = play.X - 120 + (play.Width + 240) * shimmer;
                using (var b = new LinearGradientBrush(new RectangleF(sx - 60, play.Y, 120, play.Height), Color.FromArgb(0, 255, 255, 255), Color.FromArgb(40, 255, 255, 255), 0f))
                {
                    var blend = new ColorBlend(3) { Colors = new[] { Color.FromArgb(0, 255, 255, 255), Color.FromArgb(46, 255, 255, 255), Color.FromArgb(0, 255, 255, 255) }, Positions = new[] { 0f, 0.5f, 1f } };
                    b.InterpolationColors = blend;
                    g.FillRectangle(b, sx - 60, play.Y, 120, play.Height);
                }
                g.Restore(st);
            }
            string pt = busy ? "ОТМЕНА" : game != null ? "ЗАКРЫТЬ ИГРУ" : "ИГРАТЬ";
            G.Center(g, pt, G.F(24, true), Color.White, new RectangleF(play.X, play.Y + 18, play.Width, 50));
            G.Center(g, busy ? "подготовка файлов" : game != null ? "игра запущена" : "Minecraft " + Installer.Mc, G.F(12, false), G.A(Color.White, 0.75f),
                new RectangleF(play.X, play.Y + 66, play.Width, 24));
            AddHot("play", play, delegate { PlayClick(); });

            // прогресс и статус
            var bar = new RectangleF(x, 482, w, 8);
            G.Fill(g, bar, 4, G.Card2);
            float frac = progTotal > 0 ? Math.Min(1f, (float)progDone / progTotal) : 0;
            if (busy && frac > 0) G.Fill(g, new RectangleF(bar.X, bar.Y, Math.Max(8, bar.Width * frac), bar.Height), 4, G.Accent);
            else if (!busy && !error && game != null) G.Fill(g, bar, 4, G.A(G.Green, 0.8f));
            Color sc = error ? G.Red : game != null ? G.Green : G.Sub;
            G.Text(g, status, G.F(13, false), sc, x, 500);
            if (busy && progTotal > 0)
            {
                string mb = (progDone / 1048576.0).ToString("0.0", CultureInfo.InvariantCulture) + " / " + (progTotal / 1048576.0).ToString("0.0", CultureInfo.InvariantCulture) + " МБ";
                G.Text(g, mb, G.F(13, true), G.Fg, x + w - G.W(g, mb, G.F(13, true)), 500);
            }

            // нижние карточки
            string[][] info =
            {
                new[] { "Память", (Settings.Int("ram") / 1024f).ToString("0.#", CultureInfo.InvariantCulture) + " ГБ" },
                new[] { "Java", Settings.Bool("customjava") ? "своя" : "встроенная 21" },
                new[] { "Окно", Settings.Bool("fullscreen") ? "полный экран" : Settings.Int("width") + " × " + Settings.Int("height") },
            };
            float cw = (w - 24) / 3;
            for (int i = 0; i < 3; i++)
            {
                var r = new RectangleF(x + i * (cw + 12), 534, cw, 58);
                string id = "info" + i;
                float h = H(id);
                G.Fill(g, r, 14, G.Mix(G.Card, G.Card2, h));
                G.Text(g, info[i][0], G.F(11, false), G.Sub, r.X + 16, r.Y + 11);
                G.Text(g, info[i][1], G.F(15, true), G.Fg, r.X + 16, r.Y + 28);
                AddHot(id, r, delegate { Go(Page.Settings); });
            }
        }

        // ---------------- настройки ----------------

        void Card(Graphics g, RectangleF r, string title)
        {
            G.Fill(g, r, 16, G.Card);
            G.Stroke(g, r, 16, G.A(Color.White, 0.04f));
            G.Text(g, title, G.F(15, true), G.Fg, r.X + 18, r.Y + 16);
        }

        void Label(Graphics g, string s, float x, float y) { G.Text(g, s, G.F(12, false), G.Sub, x, y); }

        void Field(Graphics g, RectangleF r) { G.Fill(g, r, 10, G.Card2); }

        void Toggle(Graphics g, string id, string label, string key, float x, float y, float w, Action after)
        {
            var row = new RectangleF(x, y, w, 30);
            bool on = Settings.Bool(key);
            float h = H(id);
            G.Text(g, label, G.F(13, false), G.Mix(G.A(G.Fg, 0.85f), G.Fg, h), x, y + 7);
            var sw = new RectangleF(x + w - 42, y + 5, 42, 22);
            G.Fill(g, sw, 11, on ? G.Accent : G.Line);
            G.Fill(g, new RectangleF(on ? sw.Right - 19 : sw.X + 3, sw.Y + 3, 16, 16), 8, Color.White);
            AddHot(id, row, delegate { Settings.Set(key, on ? "0" : "1"); if (after != null) after(); Invalidate(); });
        }

        void DrawSettings(Graphics g)
        {
            float lx = SideW + 28, rx = SideW + 28 + 362, cw = 350;

            // --- Игра ---
            var c1 = new RectangleF(lx, 56, cw, 248);
            Card(g, c1, "Игра");
            int ram = Settings.Int("ram");
            Label(g, "Оперативная память", lx + 18, 96);
            string rs = (ram / 1024f).ToString("0.0", CultureInfo.InvariantCulture) + " ГБ";
            G.Text(g, rs, G.F(13, true), G.Accent, c1.Right - 18 - G.W(g, rs, G.F(13, true)), 95);
            var track = new RectangleF(lx + 18, 128, cw - 36, 6);
            G.Fill(g, track, 3, G.Card2);
            float f = (ram - 1024) / (16384f - 1024);
            G.Fill(g, new RectangleF(track.X, track.Y, track.Width * f, 6), 3, G.Accent);
            float kx = track.X + track.Width * f;
            G.Fill(g, new RectangleF(kx - 9, track.Y - 6, 18, 18), 9, Color.White);
            hots.Add(new Hot
            {
                Id = "ram", R = new RectangleF(track.X - 10, track.Y - 12, track.Width + 20, 30),
                Drag = delegate (float t)
                {
                    int v = 1024 + (int)Math.Round(t * (16384 - 1024) / 512f) * 512;
                    Settings.Set("ram", Math.Max(1024, Math.Min(16384, v)).ToString());
                },
            });
            G.Text(g, "1 ГБ", G.F(11, false), G.Sub, track.X, 144);
            G.Text(g, "16 ГБ", G.F(11, false), G.Sub, track.Right - 30, 144);
            Label(g, "Размер окна", lx + 18, 178);
            Field(g, new RectangleF(lx + 18, 200, 140, 38));
            G.Center(g, "×", G.F(16, true), G.Sub, new RectangleF(lx + 158, 200, 28, 38));
            Field(g, new RectangleF(lx + 186, 200, 140, 38));
            Toggle(g, "full", "Полный экран", "fullscreen", lx + 18, 254, cw - 36, null);

            // --- Лаунчер ---
            var c2 = new RectangleF(lx, 316, cw, 260);
            Card(g, c2, "Лаунчер");
            Toggle(g, "hide", "Скрывать лаунчер во время игры", "hide", lx + 18, 356, cw - 36, null);
            Toggle(g, "upd", "Обновлять мод автоматически", "update", lx + 18, 392, cw - 36, null);
            Toggle(g, "con", "Открывать консоль при запуске", "console", lx + 18, 428, cw - 36, null);
            Label(g, "Цвет акцента", lx + 18, 490);
            for (int i = 0; i < G.Accents.Length; i++)
            {
                var r = new RectangleF(lx + 18 + i * 38, 514, 28, 28);
                bool sel = Settings.Int("accent") == i;
                if (sel) G.Stroke(g, new RectangleF(r.X - 3, r.Y - 3, 34, 34), 17, G.Accents[i]);
                G.Fill(g, r, 14, G.Accents[i]);
                int k = i;
                AddHot("acc" + i, r, delegate { Settings.Set("accent", k.ToString()); Invalidate(); });
            }

            // --- Java ---
            var c3 = new RectangleF(rx, 56, cw, 228);
            Card(g, c3, "Java");
            Toggle(g, "cj", "Своя Java вместо встроенной", "customjava", rx + 18, 92, cw - 36, delegate { Layout_(); });
            if (Settings.Bool("customjava")) { Label(g, "Путь к java(w).exe или папке Java", rx + 18, 134); Field(g, new RectangleF(rx + 18, 156, 314, 38)); }
            else G.Text(g, "Лаунчер сам скачает Java 21 от Mojang.", G.F(12, false), G.Sub, rx + 18, 140);
            Label(g, "Аргументы JVM", rx + 18, 206);
            Field(g, new RectangleF(rx + 18, 228, 314, 38));

            // --- Файлы ---
            var c4 = new RectangleF(rx, 296, cw, 280);
            Card(g, c4, "Файлы");
            Label(g, "Папка игры (пусто - по умолчанию)", rx + 18, 338);
            Field(g, new RectangleF(rx + 18, 360, 314, 38));
            Label(g, "Ссылка на мод (пусто - релизы GitHub)", rx + 18, 410);
            Field(g, new RectangleF(rx + 18, 432, 314, 38));
            string[] bt = { "Открыть папку", "Проверить файлы", "Сбросить" };
            float bx = rx + 18;
            for (int i = 0; i < 3; i++)
            {
                float bw = (314 - 16) / 3f;
                var r = new RectangleF(bx, 524, bw, 34);
                string id = "fb" + i;
                float h = H(id);
                G.Fill(g, r, 10, i == 2 ? G.A(G.Red, 0.12f + 0.12f * h) : G.A(Color.White, 0.06f + 0.06f * h));
                G.Center(g, bt[i], G.F(11, true), i == 2 ? G.Red : G.Fg, r);
                int k = i;
                AddHot(id, r, delegate { FileButton(k); });
                bx += bw + 8;
            }
        }

        void FileButton(int i)
        {
            if (i == 0)
            {
                Directory.CreateDirectory(Settings.GameDir);
                Open(Settings.GameDir);
            }
            else if (i == 1) { Go(Page.Home); Start(true); }
            else
            {
                if (MessageBox.Show(this, "Вернуть все настройки лаунчера по умолчанию?", "Over Visuals", MessageBoxButtons.YesNo) != DialogResult.Yes) return;
                Settings.Reset();
                foreach (var kv in new Dictionary<TextBox, string> { { nick, "nick" }, { width_, "width" }, { height_, "height" }, { javaPath, "java" }, { jvm, "jvm" }, { gameDir, "gamedir" }, { modUrl, "modurl" } })
                    kv.Key.Text = Settings.Get(kv.Value);
                Settings.Reset();
                Layout_();
                Invalidate();
            }
        }

        // ---------------- консоль ----------------

        void DrawConsole(Graphics g)
        {
            float x = SideW + 28, w = Wd - SideW - 56;
            G.Text(g, "Журнал установки и игры", G.F(15, true), G.Fg, x, 62);
            var box = new RectangleF(x - 10, TopH + 56, w + 20, Ht - TopH - 74);
            G.Fill(g, box, 14, Color.FromArgb(15, 15, 19));
            string[] bt = { "Копировать", "Очистить", "Логи игры" };
            float bx = x + w;
            for (int i = 2; i >= 0; i--)
            {
                float bw = G.W(g, bt[i], G.F(12, true)) + 24;
                bx -= bw;
                var r = new RectangleF(bx, 54, bw, 30);
                string id = "cb" + i;
                G.Fill(g, r, 9, G.A(Color.White, 0.06f + 0.06f * H(id)));
                G.Center(g, bt[i], G.F(12, true), G.Fg, r);
                int k = i;
                AddHot(id, r, delegate
                {
                    if (k == 0 && logBox.Text.Length > 0) Clipboard.SetText(logBox.Text);
                    else if (k == 1) logBox.Clear();
                    else if (k == 2) { string d = Path.Combine(Settings.GameDir, "logs"); Directory.CreateDirectory(d); Open(d); }
                });
                bx -= 8;
            }
        }

        // ---------------- вход ----------------

        void DrawLogin(Graphics g)
        {
            using (var b = new SolidBrush(Color.FromArgb(190, 6, 6, 8))) g.FillRectangle(b, 0, 0, Wd, Ht);
            var r = new RectangleF(Wd / 2 - 200, 140, 400, 340);
            G.Fill(g, r, 20, G.Card);
            G.Stroke(g, r, 20, G.A(Color.White, 0.07f));
            G.Logo(g, Wd / 2, 182, 18, G.Accent);
            G.Center(g, "Вход через аккаунт сайта", G.F(18, true), G.Fg, new RectangleF(r.X, 206, r.Width, 26));
            G.Text(g, "Логин или UID", G.F(12, false), G.Sub, Wd / 2 - 170, 244);
            G.Fill(g, new RectangleF(Wd / 2 - 170, 262, 340, 42), 11, G.Card2);
            G.Text(g, "Пароль", G.F(12, false), G.Sub, Wd / 2 - 170, 316);
            G.Fill(g, new RectangleF(Wd / 2 - 170, 334, 340, 42), 11, G.Card2);
            var ok = new RectangleF(Wd / 2 - 170, 392, 220, 42);
            G.Fill(g, ok, 12, G.A(G.Accent, loginBusy ? 0.5f : 0.9f + 0.1f * H("lok")));
            G.Center(g, loginBusy ? "Проверка…" : "Войти", G.F(14, true), Color.White, ok);
            AddHot("lok", ok, delegate { SignIn(); });
            var cancelR = new RectangleF(Wd / 2 + 58, 392, 112, 42);
            G.Fill(g, cancelR, 12, G.A(Color.White, 0.06f + 0.06f * H("lno")));
            G.Center(g, "Отмена", G.F(14, true), G.Fg, cancelR);
            AddHot("lno", cancelR, delegate { loginOpen = false; Layout_(); Invalidate(); });
            G.Center(g, loginMsg.Length > 0 ? loginMsg : "Нет аккаунта? Зарегистрируйтесь на сайте.", G.F(12, false), loginMsg.Length > 0 ? G.Red : G.Sub,
                new RectangleF(r.X, 444, r.Width, 22));
            if (loginMsg.Length == 0) AddHot("reg", new RectangleF(r.X, 444, r.Width, 22), delegate { Open(Auth.Site + "#register"); });
        }

        void SignIn()
        {
            if (loginBusy) return;
            string who = lLogin.Text.Trim(), pass = lPass.Text;
            if (who.Length == 0 || pass.Length == 0) { loginMsg = "Введите логин и пароль"; Invalidate(); return; }
            loginBusy = true;
            loginMsg = "";
            Invalidate();
            ThreadPool.QueueUserWorkItem(delegate
            {
                string err = Auth.SignIn(who, pass, false);
                BeginInvoke((Action)delegate
                {
                    loginBusy = false;
                    if (err != null) { loginMsg = "Ошибка: " + err; Invalidate(); return; }
                    Auth.Remember();
                    lPass.Text = "";
                    loginOpen = false;
                    Layout_();
                    Invalidate();
                });
            });
        }

        // ---------------- мышь ----------------

        Hot At(Point p)
        {
            for (int i = hots.Count - 1; i >= 0; i--)
            {
                var h = hots[i];
                if (loginOpen && !(h.Id == "lok" || h.Id == "lno" || h.Id == "reg" || h.Id == "close" || h.Id == "min")) continue;
                if (h.R.Contains(p)) return h;
            }
            return null;
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            if (moving) { Location = new Point(Location.X + e.X - dragFrom.X, Location.Y + e.Y - dragFrom.Y); return; }
            if (drag != null) { drag(Math.Max(0, Math.Min(1, (e.X - dragRect.X - 10) / (dragRect.Width - 20)))); Invalidate(); return; }
            var h = At(e.Location);
            string id = h != null ? h.Id : null;
            if (id != hover)
            {
                hover = id;
                if (id != null) H(id);
                Cursor = h != null ? h.Cursor : Cursors.Default;
            }
            base.OnMouseMove(e);
        }

        protected override void OnMouseLeave(EventArgs e) { hover = null; base.OnMouseLeave(e); }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            if (e.Button != MouseButtons.Left) return;
            var h = At(e.Location);
            if (h != null && h.Drag != null)
            {
                drag = h.Drag;
                dragRect = h.R;
                dragId = h.Id;
                OnMouseMove(e);
                return;
            }
            if (h != null) { h.Click(); return; }
            if (e.Y < TopH && e.X > SideW || e.Y < 80 && e.X < SideW) { moving = true; dragFrom = e.Location; }
            ActiveControl = null;
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            moving = false;
            drag = null;
            dragId = null;
            base.OnMouseUp(e);
        }

        static void Open(string what)
        {
            try { Process.Start(what); }
            catch
            {
                try { Process.Start(new ProcessStartInfo("xdg-open", "\"" + what + "\"") { UseShellExecute = false }); } catch { }
            }
        }

        // ---------------- запуск ----------------

        public void Status(string text) { status = text; }

        public void Progress(long done, long total)
        {
            progDone = done;
            progTotal = total;
        }

        public void Log(string line)
        {
            if (IsDisposed) return;
            try
            {
                BeginInvoke((Action)delegate
                {
                    if (logBox.TextLength > 400000) logBox.Text = logBox.Text.Substring(200000);
                    logBox.AppendText(line + Environment.NewLine);
                });
            }
            catch { }
        }

        public bool Cancelled { get { return cancel; } }

        void PlayClick()
        {
            if (busy) { cancel = true; status = "Отмена…"; return; }
            if (game != null)
            {
                try { if (!game.HasExited) game.Kill(); } catch { }
                return;
            }
            Start(false);
        }

        void Start(bool verify)
        {
            if (busy || game != null) return;
            string name = Auth.Signed ? Auth.Login : nick.Text.Trim();
            if (!System.Text.RegularExpressions.Regex.IsMatch(name, "^[A-Za-z0-9_]{3,16}$"))
            {
                error = true;
                status = "Ник: 3-16 символов, латиница, цифры и _";
                Invalidate();
                return;
            }
            busy = true;
            cancel = false;
            error = false;
            progDone = progTotal = 0;
            status = "Подготовка…";
            if (Settings.Bool("console")) Go(Page.Console);
            Log("==== " + DateTime.Now.ToString("dd.MM HH:mm:ss") + "  Minecraft " + Installer.Mc + ", ник " + name + " ====");
            var th = new Thread(delegate ()
            {
                try
                {
                    var spec = new Installer(this, verify).Prepare(name, Installer.OfflineUuid(name));
                    BeginInvoke((Action)delegate { Launch(spec); });
                }
                catch (OperationCanceledException)
                {
                    BeginInvoke((Action)delegate { busy = false; status = "Отменено"; progTotal = 0; Invalidate(); });
                }
                catch (Exception ex)
                {
                    Log("[ошибка] " + ex);
                    BeginInvoke((Action)delegate { busy = false; error = true; status = "Ошибка: " + ex.Message; progTotal = 0; Invalidate(); });
                }
            });
            th.IsBackground = true;
            th.Start();
            Invalidate();
        }

        void Launch(LaunchSpec spec)
        {
            busy = false;
            progTotal = 0;
            try
            {
                var psi = new ProcessStartInfo(spec.Java, Installer.Quote(spec.Args))
                {
                    WorkingDirectory = spec.WorkDir, UseShellExecute = false, CreateNoWindow = true,
                    RedirectStandardOutput = true, RedirectStandardError = true,
                    StandardOutputEncoding = Encoding.UTF8, StandardErrorEncoding = Encoding.UTF8,
                };
                game = new Process { StartInfo = psi, EnableRaisingEvents = true };
                game.OutputDataReceived += delegate (object o, DataReceivedEventArgs e) { if (e.Data != null) Log(e.Data); };
                game.ErrorDataReceived += delegate (object o, DataReceivedEventArgs e) { if (e.Data != null) Log(e.Data); };
                game.Exited += delegate
                {
                    int code = -1;
                    try { code = game.ExitCode; } catch { }
                    BeginInvoke((Action)delegate
                    {
                        game = null;
                        error = code != 0;
                        status = code == 0 ? "Игра закрыта" : "Игра закрылась с ошибкой (код " + code + ") - подробности в Консоли";
                        Show();
                        if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
                        Activate();
                        Invalidate();
                    });
                };
                game.Start();
                game.BeginOutputReadLine();
                game.BeginErrorReadLine();
                status = "Игра запущена";
                Log("[запуск] " + spec.Java);
                if (Settings.Bool("hide")) Hide();
            }
            catch (Exception ex)
            {
                game = null;
                error = true;
                status = "Не удалось запустить Java: " + ex.Message;
                Log("[ошибка] " + ex);
            }
            Invalidate();
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            cancel = true;
            base.OnFormClosing(e);
        }

        /** Для проверки вида без мыши: страница и снимок окна в файл. */
        public void Snapshot(string pageName, string file)
        {
            if (pageName == "settings") Go(Page.Settings);
            else if (pageName == "console") Go(Page.Console);
            else if (pageName == "login") { loginOpen = true; Layout_(); }
            pageAnim = 1;
            Invalidate();
            var until = DateTime.Now.AddSeconds(1.5);
            while (DateTime.Now < until) { Application.DoEvents(); Thread.Sleep(20); }
            var bmp = new Bitmap(Wd, Ht);
            using (var g = Graphics.FromImage(bmp)) g.CopyFromScreen(PointToScreen(Point.Empty), Point.Empty, new Size(Wd, Ht));
            bmp.Save(file, ImageFormat.Png);
            loginOpen = false;
            Layout_();
        }
    }

    static class Program
    {
        [STAThread]
        static void Main(string[] args)
        {
            bool created;
            using (new Mutex(true, "OverVisualsLauncher2", out created))
            {
                if (!created && args.Length == 0) return;
                Settings.Load();
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Auth.Restore();
                var form = new LauncherForm();
                if (args.Length >= 2 && args[0] == "--snapshot")
                {
                    form.Show();
                    Application.DoEvents();
                    for (int i = 1; i + 1 < args.Length; i += 2) form.Snapshot(args[i], args[i + 1]);
                    return;
                }
                Application.Run(form);
            }
        }
    }
}
