// Over Visuals Launcher — запуск Minecraft 1.21.4 с модом, сборка .jar и установка в обычный Minecraft.
// Собирается в один .exe для .NET Framework 4 (уже есть в Windows 10 и 11).
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.IO;
using System.Net;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Windows.Forms;

[assembly: System.Reflection.AssemblyTitle("Over Visuals Launcher")]
[assembly: System.Reflection.AssemblyProduct("Over Visuals")]
[assembly: System.Reflection.AssemblyVersion("1.0.0.0")]

namespace OverVisuals
{
    static class Theme
    {
        public static readonly Color Bg = Color.FromArgb(11, 11, 12);
        public static readonly Color Side = Color.FromArgb(17, 17, 19);
        public static readonly Color Card = Color.FromArgb(23, 23, 26);
        public static readonly Color Hover = Color.FromArgb(34, 34, 38);
        public static readonly Color Line = Color.FromArgb(44, 44, 49);
        public static readonly Color White = Color.FromArgb(245, 245, 245);
        public static readonly Color Grey = Color.FromArgb(139, 139, 144);
        public static readonly Color Red = Color.FromArgb(240, 80, 70);
        public static readonly Color Green = Color.FromArgb(90, 220, 120);

        public static Font Font(float size, bool bold = true)
        {
            return new Font("Arial", size, bold ? FontStyle.Bold : FontStyle.Regular, GraphicsUnit.Pixel);
        }

        public static GraphicsPath Round(RectangleF r, float radius)
        {
            var p = new GraphicsPath();
            float d = Math.Min(radius * 2, Math.Min(r.Width, r.Height));
            if (d <= 0.5f) { p.AddRectangle(r); return p; }
            p.AddArc(r.X, r.Y, d, d, 180, 90);
            p.AddArc(r.Right - d, r.Y, d, d, 270, 90);
            p.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
            p.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            p.CloseFigure();
            return p;
        }

        public static Color Mix(Color a, Color b, float k)
        {
            k = Math.Max(0, Math.Min(1, k));
            return Color.FromArgb((int)(a.A + (b.A - a.A) * k), (int)(a.R + (b.R - a.R) * k),
                (int)(a.G + (b.G - a.G) * k), (int)(a.B + (b.B - a.B) * k));
        }
    }

    /** Скруглённая кнопка с плавной подсветкой. */
    class FlatButton : Control
    {
        public bool Primary;
        float hover, press;
        bool inside, down;
        readonly System.Windows.Forms.Timer anim = new System.Windows.Forms.Timer { Interval = 15 };

        public FlatButton(string text, bool primary)
        {
            Text = text;
            Primary = primary;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.UserPaint |
                     ControlStyles.ResizeRedraw | ControlStyles.SupportsTransparentBackColor, true);
            BackColor = Color.Transparent;
            Cursor = Cursors.Hand;
            Font = Theme.Font(primary ? 20 : 14);
            anim.Tick += delegate
            {
                float th = inside && Enabled ? 1 : 0, tp = down ? 1 : 0;
                hover += (th - hover) * 0.25f;
                press += (tp - press) * 0.35f;
                if (Math.Abs(th - hover) < 0.01f && Math.Abs(tp - press) < 0.01f) { hover = th; press = tp; anim.Stop(); }
                Invalidate();
            };
        }

        protected override void OnMouseEnter(EventArgs e) { inside = true; anim.Start(); base.OnMouseEnter(e); }
        protected override void OnMouseLeave(EventArgs e) { inside = false; down = false; anim.Start(); base.OnMouseLeave(e); }
        protected override void OnMouseDown(MouseEventArgs e) { down = true; anim.Start(); base.OnMouseDown(e); }
        protected override void OnMouseUp(MouseEventArgs e) { down = false; anim.Start(); base.OnMouseUp(e); }
        protected override void OnEnabledChanged(EventArgs e) { Invalidate(); base.OnEnabledChanged(e); }
        protected override void OnTextChanged(EventArgs e) { Invalidate(); base.OnTextChanged(e); }

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;
            float shrink = press * 2;
            var r = new RectangleF(shrink, shrink, Width - 1 - shrink * 2, Height - 1 - shrink * 2);
            Color fill, text;
            if (Primary)
            {
                fill = Enabled ? Theme.Mix(Theme.White, Color.FromArgb(205, 205, 210), hover) : Theme.Line;
                text = Enabled ? Theme.Bg : Theme.Grey;
            }
            else
            {
                fill = Theme.Mix(Theme.Card, Theme.Hover, hover);
                text = Enabled ? Theme.Mix(Theme.Grey, Theme.White, 0.6f + hover * 0.4f) : Theme.Line;
            }
            using (var path = Theme.Round(r, Primary ? 14 : 10))
            using (var b = new SolidBrush(fill)) g.FillPath(b, path);
            if (!Primary)
                using (var path = Theme.Round(r, 10))
                using (var p = new Pen(Theme.Mix(Theme.Line, Color.FromArgb(70, 70, 78), hover))) g.DrawPath(p, path);
            TextRenderer.DrawText(g, Text, Font, Rectangle.Round(r), text,
                TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPadding);
        }
    }

    /** Ползунок памяти. */
    class Slider : Control
    {
        public int Min = 2, Max = 12, Value = 4;
        public event EventHandler Changed;
        bool drag;

        public Slider()
        {
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.UserPaint |
                     ControlStyles.ResizeRedraw | ControlStyles.SupportsTransparentBackColor, true);
            BackColor = Color.Transparent;
            Cursor = Cursors.Hand;
        }

        void SetFrom(int x)
        {
            float k = Math.Max(0, Math.Min(1, (x - 9f) / (Width - 18f)));
            int v = (int)Math.Round(Min + (Max - Min) * k);
            if (v != Value) { Value = v; Invalidate(); if (Changed != null) Changed(this, EventArgs.Empty); }
        }

        protected override void OnMouseDown(MouseEventArgs e) { drag = true; SetFrom(e.X); }
        protected override void OnMouseMove(MouseEventArgs e) { if (drag) SetFrom(e.X); }
        protected override void OnMouseUp(MouseEventArgs e) { drag = false; }

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            float k = (Value - Min) / (float)(Max - Min), cy = Height / 2f, x = 9 + (Width - 18) * k;
            using (var path = Theme.Round(new RectangleF(9, cy - 3, Width - 18, 6), 3))
            using (var b = new SolidBrush(Theme.Line)) g.FillPath(b, path);
            using (var path = Theme.Round(new RectangleF(9, cy - 3, x - 9, 6), 3))
            using (var b = new SolidBrush(Theme.White)) g.FillPath(b, path);
            using (var b = new SolidBrush(Theme.White)) g.FillEllipse(b, x - 9, cy - 9, 18, 18);
            using (var b = new SolidBrush(Theme.Bg)) g.FillEllipse(b, x - 4, cy - 4, 8, 8);
        }
    }

    class LauncherForm : Form
    {
        readonly string dir = AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\', '/');
        readonly TextBox nick = new TextBox();
        readonly Slider ram = new Slider();
        readonly FlatButton play = new FlatButton("ИГРАТЬ", true);
        readonly FlatButton build = new FlatButton("Собрать .jar", false);
        readonly FlatButton install = new FlatButton("Установить в Minecraft", false);
        readonly FlatButton folder = new FlatButton("Папка мода", false);
        readonly FlatButton logToggle = new FlatButton("Показать лог", false);
        readonly FlatButton javaBtn = new FlatButton("Скачать Java 21", false);
        readonly FlatButton models = new FlatButton("Модели", false);
        readonly FlatButton logout = new FlatButton("Выйти", false);
        // ---- GitHub ----
        readonly FlatButton gitBtn = new FlatButton("GitHub: обновления", false);
        readonly TextBox repoBox = new TextBox(), branchBox = new TextBox(), tokenBox = new TextBox();
        readonly FlatButton gitSave = new FlatButton("Сохранить", true);
        readonly FlatButton gitUpdate = new FlatButton("Обновить сейчас", false);
        readonly FlatButton gitAuto = new FlatButton("", false);
        readonly FlatButton gitBack = new FlatButton("Назад", false);
        bool gitShown, autoUpdate = true;
        readonly RichTextBox log = new RichTextBox();
        readonly System.Windows.Forms.Timer spin = new System.Windows.Forms.Timer { Interval = 16 };
        readonly Dictionary<string, string> props = new Dictionary<string, string>();

        Process task;
        string taskName = "";
        string status = "Готово к запуску";
        Color statusColor = Theme.Grey;
        float angle;
        int javaMajor;
        bool logShown;
        Point dragFrom;

        public LauncherForm()
        {
            Text = "Over Visuals Launcher";
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(940, 580);
            BackColor = Theme.Bg;
            DoubleBuffered = true;
            Font = Theme.Font(14);
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            Region = new Region(Theme.Round(new RectangleF(0, 0, 940, 580), 18));

            nick.BorderStyle = BorderStyle.None;
            nick.BackColor = Theme.Card;
            nick.ForeColor = Theme.White;
            nick.Font = Theme.Font(18);
            nick.MaxLength = 16;
            nick.SetBounds(392, 185, 480, 24);
            nick.TextChanged += delegate { Invalidate(); };
            Controls.Add(nick);

            ram.SetBounds(376, 282, 400, 30);
            ram.Changed += delegate { Invalidate(); };
            Controls.Add(ram);

            play.SetBounds(376, 340, 512, 64);
            play.Click += delegate { if (task != null && taskName == "play") StopTask(); else Play(); };
            Controls.Add(play);

            build.SetBounds(376, 420, 160, 42);
            build.Click += delegate { Build(null); };
            install.SetBounds(546, 420, 222, 42);
            install.Click += delegate { Install(); };
            folder.SetBounds(778, 420, 110, 42);
            folder.Click += delegate { Process.Start("explorer.exe", "\"" + dir + "\""); };
            logToggle.SetBounds(376, 472, 160, 36);
            logToggle.Font = Theme.Font(13);
            logToggle.Click += delegate { ShowLog(!logShown); };
            models.SetBounds(546, 472, 120, 36);
            models.Font = Theme.Font(13);
            models.Click += delegate
            {
                using (var dlg = new OpenFileDialog())
                {
                    dlg.Title = "Добавить модель Blockbench или аватар Figura";
                    dlg.Filter = "Модели (*.bbmodel;*.zip)|*.bbmodel;*.zip";
                    dlg.Multiselect = true;
                    if (dlg.ShowDialog(this) == DialogResult.OK) ImportModels(dlg.FileNames);
                    else OpenModels();
                }
            };
            AllowDrop = true;
            DragEnter += (s, e) => { if (e.Data.GetDataPresent(DataFormats.FileDrop)) e.Effect = DragDropEffects.Copy; };
            DragDrop += (s, e) => ImportModels((string[])e.Data.GetData(DataFormats.FileDrop));
            Controls.Add(models);
            javaBtn.SetBounds(36, 456, 248, 36);
            gitBtn.SetBounds(36, 500, 248, 36);
            gitBtn.Font = Theme.Font(13);
            gitBtn.Click += delegate { ShowGit(true); };
            Controls.Add(gitBtn);
            foreach (var tb in new[] { repoBox, branchBox, tokenBox })
            {
                tb.BorderStyle = BorderStyle.None;
                tb.BackColor = Theme.Card;
                tb.ForeColor = Theme.White;
                tb.Font = Theme.Font(16);
                tb.Visible = false;
                Controls.Add(tb);
            }
            repoBox.SetBounds(392, 177, 480, 22);
            branchBox.SetBounds(392, 257, 480, 22);
            tokenBox.SetBounds(392, 337, 480, 22);
            tokenBox.UseSystemPasswordChar = true;
            gitSave.SetBounds(376, 392, 200, 48);
            gitSave.Font = Theme.Font(16);
            gitSave.Click += delegate { SaveSettings(); SetStatus("Настройки GitHub сохранены", Theme.Green); };
            gitUpdate.SetBounds(586, 392, 200, 48);
            gitUpdate.Click += delegate { SaveSettings(); UpdateFromGitHub(true, ok => { }); };
            gitAuto.SetBounds(376, 452, 300, 36);
            gitAuto.Font = Theme.Font(13);
            gitAuto.Click += delegate { autoUpdate = !autoUpdate; gitAuto.Text = AutoText(); SaveSettings(); };
            gitBack.SetBounds(776, 18, 112, 36);
            gitBack.Font = Theme.Font(13);
            gitBack.Click += delegate { ShowGit(false); };
            foreach (var b in new Control[] { gitSave, gitUpdate, gitAuto, gitBack }) { b.Visible = false; Controls.Add(b); }
            javaBtn.Visible = false;
            javaBtn.Click += delegate { Process.Start("https://adoptium.net/temurin/releases/?version=21"); };
            Controls.AddRange(new Control[] { build, install, folder, logToggle, javaBtn });

            log.BorderStyle = BorderStyle.None;
            log.BackColor = Color.FromArgb(8, 8, 9);
            log.ForeColor = Color.FromArgb(170, 170, 176);
            log.Font = new Font("Consolas", 9.5f);
            log.ReadOnly = true;
            log.WordWrap = false;
            log.SetBounds(336, 64, 580, 470);
            log.Visible = false;
            Controls.Add(log);

            spin.Tick += delegate { angle += 0.6f; Invalidate(new Rectangle(60, 70, 200, 200)); };
            spin.Start();

            LoadSettings();
            if (Auth.Login.Length > 0)
            {
                nick.Text = Auth.Login; // ник = логин аккаунта
                nick.ReadOnly = true;
            }
            logout.SetBounds(214, 374, 70, 28);
            logout.Font = Theme.Font(12);
            logout.Click += delegate
            {
                Auth.Remember(false);
                SaveSettings();
                Application.Restart();
                Environment.Exit(0);
            };
            Controls.Add(logout);
            LoadProps();
            CheckJava();
            FormClosing += delegate { SaveSettings(); };
            Shown += delegate { nick.SelectionStart = nick.Text.Length; nick.SelectionLength = 0; ActiveControl = play; };
        }

        // ---------------- Отрисовка ----------------
        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;

            using (var b = new SolidBrush(Theme.Side)) g.FillRectangle(b, 0, 0, 320, Height);
            DrawLogo(g, 160, 170, 74);
            Center(g, "Over Visuals", Theme.Font(30), Theme.White, 160, 290);
            Center(g, "Minecraft 1.21.4  •  Fabric", Theme.Font(14, false), Theme.Grey, 160, 326);

            // проверка Java внизу слева
            string java = javaMajor >= 21 ? "Java " + javaMajor + " найдена" : "Java 21 скачается автоматически";
            Color jc = javaMajor >= 21 ? Theme.Green : Theme.Red;
            using (var b = new SolidBrush(jc)) g.FillEllipse(b, 36, 437, 9, 9);
            TextRenderer.DrawText(g, java, Theme.Font(13), new Point(52, 433), Theme.Mix(Theme.Grey, Theme.White, 0.4f));
            TextRenderer.DrawText(g, "v1.1", Theme.Font(12, false), new Point(36, 548), Theme.Line);

            // аккаунт
            using (var path = Theme.Round(new RectangleF(28, 364, 264, 48), 12))
            using (var b = new SolidBrush(Theme.Card)) g.FillPath(b, path);
            TextRenderer.DrawText(g, Shorten(Auth.Login, 16), Theme.Font(15), new Point(42, 370), Theme.White);
            TextRenderer.DrawText(g, "UID " + Auth.Uid, Theme.Font(12, false), new Point(42, 390), Theme.Grey);

            // заголовок окна и кнопки
            TextRenderer.DrawText(g, "—", Theme.Font(16), new Point(868, 18), Theme.Grey);
            TextRenderer.DrawText(g, "✕", Theme.Font(16), new Point(902, 18), Theme.Grey);

            if (logShown)
            {
                TextRenderer.DrawText(g, "Лог", Theme.Font(22), new Point(336, 26), Theme.White);
                return;
            }
            if (gitShown)
            {
                TextRenderer.DrawText(g, "GitHub", Theme.Font(30), new Point(372, 64), Theme.White);
                TextRenderer.DrawText(g, "Лаунчер скачивает мод из вашего репозитория и обновляет его перед игрой", Theme.Font(13, false),
                    new Point(374, 110), Theme.Grey);
                string[] labels = { "Репозиторий (владелец/название)", "Ветка", "Токен доступа (для закрытого репозитория)" };
                for (int i = 0; i < 3; i++)
                {
                    TextRenderer.DrawText(g, labels[i], Theme.Font(14), new Point(376, 136 + i * 80), Theme.Grey);
                    using (var path = Theme.Round(new RectangleF(376, 163 + i * 80, 512, 46), 12))
                    {
                        using (var b = new SolidBrush(Theme.Card)) g.FillPath(b, path);
                        using (var pen = new Pen(Theme.Line)) g.DrawPath(pen, path);
                    }
                }
                TextRenderer.DrawText(g, "Токен хранится только на этом компьютере в зашифрованном виде.", Theme.Font(12, false),
                    new Point(376, 498), Theme.Grey);
                using (var b = new SolidBrush(statusColor)) g.FillEllipse(b, 376, 526, 8, 8);
                TextRenderer.DrawText(g, Shorten(status, 70), Theme.Font(13, false), new Point(390, 522), Theme.Mix(Theme.Grey, Theme.White, 0.3f));
                return;
            }
            TextRenderer.DrawText(g, "Запуск", Theme.Font(30), new Point(372, 64), Theme.White);
            TextRenderer.DrawText(g, "Офлайн-ник для одиночной игры и серверов без лицензии", Theme.Font(13, false),
                new Point(374, 110), Theme.Grey);

            TextRenderer.DrawText(g, "Ник", Theme.Font(14), new Point(376, 150), Theme.Grey);
            bool ok = Regex.IsMatch(nick.Text, "^[A-Za-z0-9_]{3,16}$");
            using (var path = Theme.Round(new RectangleF(376, 172, 512, 50), 12))
            {
                using (var b = new SolidBrush(Theme.Card)) g.FillPath(b, path);
                using (var p = new Pen(nick.Text.Length == 0 || ok ? Theme.Line : Theme.Red)) g.DrawPath(p, path);
            }
            if (nick.Text.Length > 0 && !ok)
                TextRenderer.DrawText(g, "Только латиница, цифры и _, от 3 до 16 символов", Theme.Font(12, false),
                    new Point(376, 226), Theme.Red);

            TextRenderer.DrawText(g, "Память", Theme.Font(14), new Point(376, 252), Theme.Grey);
            TextRenderer.DrawText(g, ram.Value + " ГБ", Theme.Font(16), new Point(800, 285), Theme.White);

            // строка состояния
            using (var b = new SolidBrush(statusColor)) g.FillEllipse(b, 682, 486, 8, 8);
            TextRenderer.DrawText(g, Shorten(status, 30), Theme.Font(13, false), new Point(696, 482), Theme.Mix(Theme.Grey, Theme.White, 0.3f));
            if (status.Length > 30)
                TextRenderer.DrawText(g, Shorten(status.Substring(29), 34), Theme.Font(13, false), new Point(696, 500), Theme.Mix(Theme.Grey, Theme.White, 0.3f));
        }

        static string Shorten(string s, int n) { return s.Length <= n ? s : s.Substring(0, n - 1) + "…"; }

        static void Center(Graphics g, string s, Font f, Color c, int cx, int cy)
        {
            var size = TextRenderer.MeasureText(g, s, f, Size.Empty, TextFormatFlags.NoPadding);
            TextRenderer.DrawText(g, s, f, new Point(cx - size.Width / 2, cy - size.Height / 2), c, TextFormatFlags.NoPadding);
        }

        /** Вращающийся шестиугольник "OV", как в главном меню мода. */
        void DrawLogo(Graphics g, float cx, float cy, float r)
        {
            for (int layer = 0; layer < 2; layer++)
            {
                float rr = layer == 0 ? r : r * 0.78f, rot = (layer == 0 ? angle : -angle * 1.4f) * (float)Math.PI / 180;
                var pts = new PointF[6];
                for (int i = 0; i < 6; i++)
                {
                    double a = rot + Math.PI / 3 * i;
                    pts[i] = new PointF(cx + (float)Math.Cos(a) * rr, cy + (float)Math.Sin(a) * rr);
                }
                using (var p = new Pen(layer == 0 ? Theme.White : Color.FromArgb(90, 245, 245, 245), layer == 0 ? 4 : 2))
                {
                    p.LineJoin = LineJoin.Round;
                    g.DrawPolygon(p, pts);
                }
            }
            Center(g, "OV", Theme.Font(40), Theme.White, (int)cx, (int)cy + 1);
        }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            if (e.Y < 50 && e.X > 860 && e.X < 892) { WindowState = FormWindowState.Minimized; return; }
            if (e.Y < 50 && e.X >= 892) { Close(); return; }
            dragFrom = e.Location;
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            if (e.Button == MouseButtons.Left && dragFrom.Y < 60)
                Location = new Point(Location.X + e.X - dragFrom.X, Location.Y + e.Y - dragFrom.Y);
        }

        string AutoText() { return autoUpdate ? "Обновлять перед игрой: да" : "Обновлять перед игрой: нет"; }

        void ShowGit(bool show)
        {
            gitShown = show;
            if (show && logShown) ShowLog(false);
            foreach (Control c in new Control[] { repoBox, branchBox, tokenBox, gitSave, gitUpdate, gitAuto, gitBack }) c.Visible = show;
            foreach (Control c in new Control[] { nick, ram, play, build, install, folder, models, logToggle }) c.Visible = !show;
            gitAuto.Text = AutoText();
            Invalidate();
        }

        void ShowLog(bool show)
        {
            logShown = show;
            log.Visible = show;
            nick.Visible = ram.Visible = play.Visible = build.Visible = install.Visible = folder.Visible = models.Visible = !show;
            logToggle.Text = show ? "Назад" : "Показать лог";
            logToggle.SetBounds(show ? 776 : 376, show ? 18 : 472, show ? 112 : 160, 36);
            logToggle.BringToFront();
            Invalidate();
        }

        void SetStatus(string text, Color color)
        {
            if (InvokeRequired) { BeginInvoke((Action)(() => SetStatus(text, color))); return; }
            status = text;
            statusColor = color;
            Invalidate(gitShown ? new Rectangle(370, 515, 560, 30) : new Rectangle(670, 470, 270, 60));
        }

        void Log(string line)
        {
            if (line == null) return;
            if (InvokeRequired) { BeginInvoke((Action)(() => Log(line))); return; }
            if (log.TextLength > 400000) log.Clear();
            log.AppendText(line + "\n");
            log.ScrollToCaret();
        }

        // ---------------- Свои модели ----------------
        string ModelsDir { get { return Path.Combine(dir, "run", "overvisuals", "models"); } }

        void OpenModels()
        {
            try { Directory.CreateDirectory(ModelsDir); } catch { }
            Process.Start("explorer.exe", "\"" + ModelsDir + "\"");
        }

        /** Копирует .bbmodel или достаёт модели из zip аватара Figura в папку моделей игры. */
        void ImportModels(string[] files)
        {
            int added = 0;
            try
            {
                Directory.CreateDirectory(ModelsDir);
                foreach (var f in files)
                {
                    if (f.EndsWith(".bbmodel", StringComparison.OrdinalIgnoreCase))
                    {
                        File.Copy(f, Path.Combine(ModelsDir, Path.GetFileName(f)), true);
                        added++;
                    }
                    else if (f.EndsWith(".zip", StringComparison.OrdinalIgnoreCase))
                    {
                        string name = Path.GetFileNameWithoutExtension(f);
                        string target = Path.Combine(ModelsDir, name);
                        using (var zip = System.IO.Compression.ZipFile.OpenRead(f))
                        {
                            foreach (var entry in zip.Entries)
                            {
                                if (!entry.FullName.EndsWith(".bbmodel", StringComparison.OrdinalIgnoreCase)) continue;
                                Directory.CreateDirectory(target);
                                string file = Path.GetFileName(entry.FullName);
                                using (var src = entry.Open())
                                using (var dst = File.Create(Path.Combine(target, file))) src.CopyTo(dst);
                                added++;
                            }
                        }
                    }
                }
            }
            catch (Exception ex)
            {
                SetStatus("Не удалось добавить модель: " + ex.Message, Theme.Red);
                return;
            }
            if (added == 0) SetStatus("В файлах нет моделей .bbmodel", Theme.Red);
            else SetStatus("Добавлено моделей: " + added + ". Включите Model в игре", Theme.Green);
        }

        // ---------------- Настройки ----------------
        string SettingsFile { get { return Path.Combine(dir, "launcher.ini"); } }

        void LoadSettings()
        {
            nick.Text = "Player";
            branchBox.Text = "main";
            repoBox.Text = Auth.Repo; // репозиторий из сборки, если в настройках пусто
            ram.Value = 4;
            try
            {
                if (!File.Exists(SettingsFile)) return;
                foreach (var l in File.ReadAllLines(SettingsFile))
                {
                    int i = l.IndexOf('=');
                    if (i < 0) continue;
                    string k = l.Substring(0, i).Trim(), v = l.Substring(i + 1).Trim();
                    if (k == "nick") nick.Text = v;
                    if (k == "ram") { int r; if (int.TryParse(v, out r)) ram.Value = Math.Max(ram.Min, Math.Min(ram.Max, r)); }
                    if (k == "repo") repoBox.Text = v;
                    if (k == "branch") branchBox.Text = v;
                    if (k == "auto") autoUpdate = v != "0";
                    if (k == "token") tokenBox.Text = Unprotect(v);
                }
            }
            catch { }
        }

        void SaveSettings()
        {
            try
            {
                string auth = Auth.IniValue("auth"); // сохранённый вход не теряется
                File.WriteAllText(SettingsFile, "nick=" + nick.Text + "\nram=" + ram.Value + "\nrepo=" + repoBox.Text.Trim() +
                    "\nbranch=" + branchBox.Text.Trim() + "\nauto=" + (autoUpdate ? 1 : 0) + "\ntoken=" + Protect(tokenBox.Text.Trim()) + "\nauth=" + auth + "\n");
            }
            catch { }
        }

        /** Токен шифруется средствами Windows (DPAPI): расшифровать его можно только под вашей учётной записью. */
        static string Protect(string plain)
        {
            if (string.IsNullOrEmpty(plain)) return "";
            try
            {
                byte[] data = System.Security.Cryptography.ProtectedData.Protect(Encoding.UTF8.GetBytes(plain), null,
                    System.Security.Cryptography.DataProtectionScope.CurrentUser);
                return Convert.ToBase64String(data);
            }
            catch { return ""; }
        }

        static string Unprotect(string stored)
        {
            if (string.IsNullOrEmpty(stored)) return "";
            try
            {
                byte[] data = System.Security.Cryptography.ProtectedData.Unprotect(Convert.FromBase64String(stored), null,
                    System.Security.Cryptography.DataProtectionScope.CurrentUser);
                return Encoding.UTF8.GetString(data);
            }
            catch { return ""; }
        }

        void LoadProps()
        {
            try
            {
                foreach (var l in File.ReadAllLines(Path.Combine(dir, "gradle.properties")))
                {
                    int i = l.IndexOf('=');
                    if (i > 0) props[l.Substring(0, i).Trim()] = l.Substring(i + 1).Trim();
                }
            }
            catch
            {
                if (Repo.Length == 0) SetStatus("Укажите репозиторий в «GitHub» или положите лаунчер в папку мода", Theme.Red);
            }
        }

        string Prop(string k, string def) { string v; return props.TryGetValue(k, out v) ? v : def; }

        // ---------------- Java ----------------
        string JavaBin(string exe)
        {
            string tools = Path.Combine(dir, ".tools", "jdk", "bin", exe + ".exe"); // JDK, скачанная _gradle.bat
            if (File.Exists(tools)) return tools;
            string home = Environment.GetEnvironmentVariable("JAVA_HOME");
            if (!string.IsNullOrEmpty(home) && File.Exists(Path.Combine(home, "bin", exe + ".exe"))) return Path.Combine(home, "bin", exe + ".exe");
            return exe;
        }

        void CheckJava()
        {
            new Thread(() =>
            {
                int major = 0;
                try
                {
                    var psi = new ProcessStartInfo(JavaBin("javac"), "-version")
                    { UseShellExecute = false, RedirectStandardOutput = true, RedirectStandardError = true, CreateNoWindow = true };
                    using (var p = Process.Start(psi))
                    {
                        string all = p.StandardOutput.ReadToEnd() + p.StandardError.ReadToEnd();
                        p.WaitForExit(5000);
                        var m = Regex.Match(all, @"javac (\d+)");
                        if (m.Success) major = int.Parse(m.Groups[1].Value);
                    }
                }
                catch { }
                BeginInvoke((Action)(() =>
                {
                    javaMajor = major;
                    javaBtn.Visible = major < 21;
                    if (major < 21) SetStatus("JDK 21 скачается сама при первом запуске", Theme.Grey);
                    Invalidate();
                }));
            }) { IsBackground = true }.Start();
        }

        // ---------------- Задачи ----------------
        void Busy(bool busy, string name)
        {
            taskName = busy ? name : "";
            build.Enabled = install.Enabled = gitUpdate.Enabled = !busy;
            play.Enabled = !busy || name == "play";
            play.Text = busy && name == "play" ? "ОСТАНОВИТЬ" : "ИГРАТЬ";
        }

        bool Ready()
        {
            if (!File.Exists(Path.Combine(dir, "_gradle.bat")))
            {
                MessageBox.Show("Мод ещё не скачан. Откройте «GitHub: обновления» слева, укажите репозиторий и токен,\nлибо положите OverVisualsLauncher.exe в папку мода.",
                    "Over Visuals", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return false;
            }
            return task == null;
        }

        void RunGradle(string args, string name, Action<bool> done)
        {
            Busy(true, name);
            Log("> gradle " + args);
            var psi = new ProcessStartInfo("cmd.exe", "/c \"\"" + Path.Combine(dir, "_gradle.bat") + "\" " + args + "\"")
            {
                WorkingDirectory = dir,
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
            };
            try
            {
                var enc = Encoding.GetEncoding(System.Globalization.CultureInfo.CurrentCulture.TextInfo.OEMCodePage);
                psi.StandardOutputEncoding = enc;
                psi.StandardErrorEncoding = enc;
            }
            catch { }
            var p = new Process { StartInfo = psi, EnableRaisingEvents = true };
            DataReceivedEventHandler onLine = (s, e) =>
            {
                if (e.Data == null) return;
                Log(e.Data);
                Progress(e.Data);
            };
            p.OutputDataReceived += onLine;
            p.ErrorDataReceived += onLine;
            p.Exited += (s, e) =>
            {
                bool ok = p.ExitCode == 0;
                BeginInvoke((Action)(() =>
                {
                    task = null;
                    Busy(false, "");
                    done(ok);
                }));
            };
            try
            {
                p.Start();
                p.BeginOutputReadLine();
                p.BeginErrorReadLine();
                task = p;
            }
            catch (Exception ex)
            {
                Busy(false, "");
                SetStatus("Не удалось запустить: " + ex.Message, Theme.Red);
            }
        }

        /** Понятный статус по строкам Gradle и игры. */
        void Progress(string line)
        {
            if (line.Contains("Downloading Gradle")) SetStatus("Скачивание Gradle (один раз)…", Theme.White);
            else if (line.Contains("> Task :download") || line.Contains("Downloading")) SetStatus("Скачивание Minecraft (первый раз несколько минут)…", Theme.White);
            else if (line.Contains("> Task :compileJava")) SetStatus("Сборка мода…", Theme.White);
            else if (line.Contains("> Task :runClient")) SetStatus("Запуск игры…", Theme.White);
            else if (line.Contains("Loading Minecraft")) SetStatus("Загрузка Minecraft…", Theme.White);
            else if (line.Contains("Sound engine started") || line.Contains("Created:")) SetStatus("Игра запущена", Theme.Green);
            else if (line.Contains("Stopping!")) SetStatus("Игра закрывается…", Theme.Grey);
            else if (line.Contains("ERROR: JDK 21")) SetStatus("Не найдена JDK 21", Theme.Red);
            else if (line.Contains("BUILD FAILED") || line.Contains("FAILURE:")) SetStatus("Ошибка, откройте лог", Theme.Red);
        }

        void StopTask()
        {
            if (task == null) return;
            try { Process.Start(new ProcessStartInfo("taskkill", "/PID " + task.Id + " /T /F") { CreateNoWindow = true, UseShellExecute = false }); }
            catch { }
            SetStatus("Остановлено", Theme.Grey);
        }

        void Play()
        {
            if (!Regex.IsMatch(nick.Text, "^[A-Za-z0-9_]{3,16}$"))
            {
                SetStatus("Введите ник: латиница, цифры и _, 3-16 символов", Theme.Red);
                nick.Focus();
                return;
            }
            if (task != null) return;
            SaveSettings();
            if (Repo.Length > 0 && (autoUpdate || !HasProject))
            {
                UpdateFromGitHub(false, ok => { if (ok) PlayNow(); });
                return;
            }
            PlayNow();
        }

        void PlayNow()
        {
            if (!Ready()) return;
            try
            {
                string cfg = Path.Combine(dir, "run", "config");
                Directory.CreateDirectory(cfg);
                File.WriteAllText(Path.Combine(cfg, "overvisuals_launcher.txt"), nick.Text + "\nuid=" + Auth.Uid + "\n", new UTF8Encoding(false));
            }
            catch (Exception ex) { Log("Не удалось записать ник: " + ex.Message); }
            SetStatus("Подготовка…", Theme.White);
            RunGradle("runClient -PovRam=" + (ram.Value * 1024), "play", ok =>
            {
                if (ok) SetStatus("Игра закрыта", Theme.Grey);
                else if (statusColor != Theme.Red && status != "Остановлено") SetStatus("Игра завершилась с ошибкой, откройте лог", Theme.Red);
            });
        }

        // ---------------- GitHub ----------------
        string Repo { get { return repoBox.Text.Trim().Trim('/').Replace("https://github.com/", "").Replace(".git", ""); } }
        string Branch { get { return string.IsNullOrWhiteSpace(branchBox.Text) ? "main" : branchBox.Text.Trim(); } }
        string ShaFile { get { return Path.Combine(dir, ".ov-version"); } }
        bool HasProject { get { return File.Exists(Path.Combine(dir, "_gradle.bat")) && File.Exists(Path.Combine(dir, "build.gradle")); } }

        /** GET к GitHub: токен отправляется только на api.github.com, переадресации выполняются без него. */
        HttpWebResponse GitGet(string url, string accept)
        {
            for (int hop = 0; hop < 5; hop++)
            {
                var req = (HttpWebRequest)WebRequest.Create(url);
                req.UserAgent = "OverVisualsLauncher/1.0";
                req.Accept = accept;
                req.AllowAutoRedirect = false;
                req.Timeout = 30000;
                string token = tokenBox.Text.Trim();
                if (token.Length > 0 && new Uri(url).Host == "api.github.com") req.Headers["Authorization"] = "Bearer " + token;
                req.Headers["X-GitHub-Api-Version"] = "2022-11-28";
                HttpWebResponse resp;
                try { resp = (HttpWebResponse)req.GetResponse(); }
                catch (WebException we)
                {
                    var r = we.Response as HttpWebResponse;
                    if (r == null) throw new Exception("нет связи с GitHub: " + we.Message);
                    int code = (int)r.StatusCode;
                    r.Close();
                    if (code == 401) throw new Exception("токен неверный или истёк");
                    if (code == 403) throw new Exception("доступ запрещён (у токена нет права Contents: Read или превышен лимит)");
                    if (code == 404) throw new Exception("репозиторий или ветка не найдены (проверьте название и доступ токена)");
                    throw new Exception("GitHub ответил " + code);
                }
                int status = (int)resp.StatusCode;
                if (status >= 300 && status < 400)
                {
                    url = resp.Headers["Location"];
                    resp.Close();
                    continue;
                }
                return resp;
            }
            throw new Exception("слишком много переадресаций");
        }

        /**
         * Скачивает свежий код мода из репозитория (если есть новые коммиты) и раскладывает его рядом с лаунчером.
         * Папки run (миры, настройки), .gradle-dist и сам лаунчер не трогаются.
         */
        void UpdateFromGitHub(bool manual, Action<bool> done)
        {
            if (Repo.Length == 0 || !Repo.Contains("/"))
            {
                if (manual) SetStatus("Укажите репозиторий в формате владелец/название", Theme.Red);
                done(HasProject);
                return;
            }
            Busy(true, "update");
            new Thread(() =>
            {
                bool ok = false;
                try
                {
                    ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
                    SetStatus("Проверка обновлений на GitHub…", Theme.White);
                    string sha;
                    using (var r = GitGet("https://api.github.com/repos/" + Repo + "/commits/" + Uri.EscapeDataString(Branch), "application/vnd.github+json"))
                    using (var rd = new StreamReader(r.GetResponseStream()))
                    {
                        var m = Regex.Match(rd.ReadToEnd(), "\"sha\"\\s*:\\s*\"([0-9a-f]{40})\"");
                        if (!m.Success) throw new Exception("не удалось прочитать последний коммит");
                        sha = m.Groups[1].Value;
                    }
                    string have = File.Exists(ShaFile) ? File.ReadAllText(ShaFile).Trim() : "";
                    if (have == sha && HasProject)
                    {
                        SetStatus("Мод актуален (" + sha.Substring(0, 7) + ")", Theme.Green);
                        ok = true;
                        return;
                    }
                    SetStatus("Скачивание мода " + sha.Substring(0, 7) + "…", Theme.White);
                    string zip = Path.Combine(Path.GetTempPath(), "overvisuals-" + sha + ".zip");
                    using (var r = GitGet("https://api.github.com/repos/" + Repo + "/zipball/" + sha, "application/vnd.github+json"))
                    using (var src = r.GetResponseStream())
                    using (var dst = File.Create(zip)) src.CopyTo(dst);
                    SetStatus("Распаковка…", Theme.White);
                    Extract(zip);
                    try { File.Delete(zip); } catch { }
                    File.WriteAllText(ShaFile, sha);
                    Log("Обновлено до коммита " + sha);
                    SetStatus("Мод обновлён до " + sha.Substring(0, 7), Theme.Green);
                    ok = true;
                }
                catch (Exception ex)
                {
                    Log("Ошибка обновления: " + ex);
                    SetStatus("GitHub: " + ex.Message + (HasProject ? ". Запуск локальной версии" : ""), Theme.Red);
                    ok = HasProject;
                }
                finally
                {
                    bool result = ok;
                    BeginInvoke((Action)(() =>
                    {
                        Busy(false, "");
                        props.Clear();
                        LoadProps();
                        done(result);
                    }));
                }
            }) { IsBackground = true }.Start();
        }

        void Extract(string zip)
        {
            string self = Path.GetFileName(Application.ExecutablePath);
            // старый код удаляется целиком, чтобы удалённые в репозитории файлы не мешали сборке
            string srcDir = Path.Combine(dir, "src");
            if (Directory.Exists(srcDir)) Directory.Delete(srcDir, true);
            using (var archive = System.IO.Compression.ZipFile.OpenRead(zip))
            {
                foreach (var e in archive.Entries)
                {
                    int slash = e.FullName.IndexOf('/');
                    if (slash < 0) continue;
                    string rel = e.FullName.Substring(slash + 1);
                    if (rel.Length == 0 || rel.EndsWith("/")) continue;
                    string first = rel.Split('/')[0];
                    if (first == "run" || first == ".gradle-dist" || first == ".gradle" || first == "build") continue;
                    if (rel.Equals(self, StringComparison.OrdinalIgnoreCase) || rel == "launcher.ini") continue;
                    string target = Path.GetFullPath(Path.Combine(dir, rel.Replace('/', Path.DirectorySeparatorChar)));
                    if (!target.StartsWith(Path.GetFullPath(dir), StringComparison.OrdinalIgnoreCase)) continue; // защита от "../"
                    Directory.CreateDirectory(Path.GetDirectoryName(target));
                    using (var s = e.Open())
                    using (var d = File.Create(target)) s.CopyTo(d);
                }
            }
        }

        string ModJar()
        {
            string libs = Path.Combine(dir, "build", "libs");
            if (!Directory.Exists(libs)) return null;
            foreach (var f in Directory.GetFiles(libs, "over-visuals-*.jar"))
                if (!f.EndsWith("-sources.jar")) return f;
            return null;
        }

        void Build(Action<string> then)
        {
            if (!Ready()) return;
            SetStatus("Сборка мода…", Theme.White);
            RunGradle("build", "build", ok =>
            {
                string jar = ModJar();
                if (!ok || jar == null) { SetStatus("Сборка не удалась, откройте лог", Theme.Red); return; }
                SetStatus("Готово: " + Path.GetFileName(jar), Theme.Green);
                if (then != null) then(jar);
                else Process.Start("explorer.exe", "/select,\"" + jar + "\"");
            });
        }

        // ---------------- Установка в обычный Minecraft ----------------
        void Install()
        {
            string mc = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".minecraft");
            if (!Directory.Exists(mc))
            {
                MessageBox.Show("Папка .minecraft не найдена. Установите официальный лаунчер Minecraft и запустите его один раз.",
                    "Over Visuals", MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }
            if (MessageBox.Show("Будет установлено в " + mc + ":\n\n• профиль Fabric для Minecraft " + Prop("minecraft_version", "1.21.4") +
                    "\n• Fabric API и Over Visuals в папку mods\n\nМоды из mods не удаляются. Продолжить?",
                    "Установка в Minecraft", MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes) return;
            Build(jar => new Thread(() => InstallWork(mc, jar)) { IsBackground = true }.Start());
        }

        void InstallWork(string mc, string jar)
        {
            BeginInvoke((Action)(() => Busy(true, "install")));
            try
            {
                ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072; // TLS 1.2
                string mcv = Prop("minecraft_version", "1.21.4"), loader = Prop("loader_version", "0.16.10"),
                    api = Prop("fabric_version", "0.119.4+1.21.4");
                string temp = Path.Combine(Path.GetTempPath(), "overvisuals-install");
                Directory.CreateDirectory(temp);

                SetStatus("Скачивание установщика Fabric…", Theme.White);
                string installer = Path.Combine(temp, "fabric-installer.jar");
                Download("https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.0.1/fabric-installer-1.0.1.jar", installer);

                SetStatus("Установка профиля Fabric…", Theme.White);
                var psi = new ProcessStartInfo(JavaBin("java"), "-jar \"" + installer + "\" client -dir \"" + mc + "\" -mcversion " + mcv + " -loader " + loader)
                { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true, RedirectStandardError = true };
                using (var p = Process.Start(psi))
                {
                    Log(p.StandardOutput.ReadToEnd());
                    Log(p.StandardError.ReadToEnd());
                    p.WaitForExit();
                    if (p.ExitCode != 0) throw new Exception("установщик Fabric завершился с ошибкой (см. лог)");
                }

                string mods = Path.Combine(mc, "mods");
                Directory.CreateDirectory(mods);
                if (Directory.GetFiles(mods, "fabric-api-*.jar").Length == 0)
                {
                    SetStatus("Скачивание Fabric API…", Theme.White);
                    string url = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/" + Uri.EscapeDataString(api) +
                                 "/fabric-api-" + Uri.EscapeDataString(api) + ".jar";
                    Download(url, Path.Combine(mods, "fabric-api-" + api + ".jar"));
                }
                foreach (var old in Directory.GetFiles(mods, "over-visuals-*.jar")) File.Delete(old);
                File.Copy(jar, Path.Combine(mods, Path.GetFileName(jar)), true);

                SetStatus("Установлено! Профиль fabric-loader-" + mcv + " в официальном лаунчере", Theme.Green);
                BeginInvoke((Action)(() => MessageBox.Show(
                    "Готово!\n\nОткройте официальный лаунчер Minecraft, выберите профиль «fabric-loader-" + mcv + "» и нажмите «Играть».",
                    "Over Visuals", MessageBoxButtons.OK, MessageBoxIcon.Information)));
            }
            catch (Exception ex)
            {
                Log("Ошибка установки: " + ex);
                SetStatus("Ошибка установки: " + ex.Message, Theme.Red);
            }
            finally
            {
                BeginInvoke((Action)(() => Busy(false, "")));
            }
        }

        void Download(string url, string file)
        {
            Log("Скачивание " + url);
            using (var wc = new WebClient())
            {
                wc.Headers.Add("User-Agent", "OverVisualsLauncher/1.0");
                wc.DownloadFile(url, file);
            }
        }
    }

    /** Аккаунт Over Visuals: проверка логина и пароля по accounts.json из репозитория на GitHub. */
    static class Auth
    {
        /** Подставляется при сборке на GitHub (workflow release). Пусто - берётся репозиторий из настроек лаунчера. */
        public const string BuiltRepo = "__OV_REPO__";
        public static string Login = "", Uid = "", Hash = "";

        public static string Dir { get { return AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\', '/'); } }
        static string Ini { get { return Path.Combine(Dir, "launcher.ini"); } }

        public static string IniValue(string key)
        {
            try
            {
                if (!File.Exists(Ini)) return "";
                foreach (var l in File.ReadAllLines(Ini))
                {
                    int i = l.IndexOf('=');
                    if (i > 0 && l.Substring(0, i).Trim() == key) return l.Substring(i + 1).Trim();
                }
            }
            catch { }
            return "";
        }

        public static void SetIni(string key, string value)
        {
            try
            {
                var lines = File.Exists(Ini) ? new List<string>(File.ReadAllLines(Ini)) : new List<string>();
                lines.RemoveAll(l => l.StartsWith(key + "="));
                if (value != null) lines.Add(key + "=" + value);
                File.WriteAllLines(Ini, lines.ToArray());
            }
            catch { }
        }

        public static string Repo
        {
            get
            {
                string r = IniValue("repo").Trim('/').Replace("https://github.com/", "").Replace(".git", "");
                if (r.Contains("/")) return r;
                return BuiltRepo.StartsWith("__") ? "" : BuiltRepo;
            }
        }

        public static string Branch { get { string b = IniValue("branch"); return b.Length > 0 ? b : "main"; } }

        public static string Site
        {
            get
            {
                string r = Repo;
                if (!r.Contains("/")) return "";
                string[] p = r.Split('/');
                return "https://" + p[0].ToLowerInvariant() + ".github.io/" + p[1] + "/";
            }
        }

        /** PBKDF2-HMAC-SHA256 (в .NET Framework 4 встроен только SHA1). */
        public static string Pbkdf2(string password, string saltHex, int iter)
        {
            byte[] salt = new byte[saltHex.Length / 2];
            for (int i = 0; i < salt.Length; i++) salt[i] = Convert.ToByte(saltHex.Substring(i * 2, 2), 16);
            using (var hmac = new System.Security.Cryptography.HMACSHA256(Encoding.UTF8.GetBytes(password)))
            {
                byte[] block = new byte[salt.Length + 4];
                Buffer.BlockCopy(salt, 0, block, 0, salt.Length);
                block[block.Length - 1] = 1; // номер блока 1: нужно 32 байта = один блок SHA-256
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

        /** Список аккаунтов: {uid, login, salt, hash, iter}. */
        public static List<string[]> Accounts()
        {
            string repo = Repo;
            if (!repo.Contains("/")) throw new Exception("не задан репозиторий (владелец/название)");
            ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
            var req = (HttpWebRequest)WebRequest.Create("https://raw.githubusercontent.com/" + repo + "/" + Uri.EscapeDataString(Branch) +
                "/docs/accounts.json?t=" + DateTime.UtcNow.Ticks);
            req.UserAgent = "OverVisualsLauncher/1.0";
            req.Timeout = 20000;
            req.Headers["Cache-Control"] = "no-cache";
            string json;
            try
            {
                using (var r = req.GetResponse())
                using (var rd = new StreamReader(r.GetResponseStream(), Encoding.UTF8)) json = rd.ReadToEnd();
            }
            catch (WebException we)
            {
                var hr = we.Response as HttpWebResponse;
                if (hr != null && (int)hr.StatusCode == 404) throw new Exception("в репозитории нет docs/accounts.json");
                throw new Exception("нет связи с GitHub");
            }
            var list = new List<string[]>();
            foreach (Match m in Regex.Matches(json, "\\{[^{}]*\\}"))
            {
                string o = m.Value;
                Func<string, string> f = k =>
                {
                    var mm = Regex.Match(o, "\"" + k + "\"\\s*:\\s*\"?([^\",}]*)\"?");
                    return mm.Success ? mm.Groups[1].Value.Trim() : "";
                };
                if (f("login").Length > 0) list.Add(new[] { f("uid"), f("login"), f("salt"), f("hash"), f("iter") });
            }
            return list;
        }

        /** Вход: логин или UID и пароль. Возвращает текст ошибки или null. */
        public static string SignIn(string who, string password, bool hashed)
        {
            List<string[]> list;
            try { list = Accounts(); }
            catch (Exception ex) { return ex.Message; }
            foreach (var a in list)
            {
                if (!a[1].Equals(who, StringComparison.OrdinalIgnoreCase) && a[0] != who) continue;
                int iter;
                if (!int.TryParse(a[4], out iter)) iter = 120000;
                string h = hashed ? password : Pbkdf2(password, a[2], iter);
                if (h != a[3]) return "неверный пароль";
                Login = a[1];
                Uid = a[0];
                Hash = h;
                return null;
            }
            return "аккаунт не найден (после регистрации подождите до 5 минут)";
        }

        public static void Remember(bool on)
        {
            if (!on) { SetIni("auth", null); return; }
            try
            {
                byte[] data = System.Security.Cryptography.ProtectedData.Protect(Encoding.UTF8.GetBytes(Login + "\n" + Hash), null,
                    System.Security.Cryptography.DataProtectionScope.CurrentUser);
                SetIni("auth", Convert.ToBase64String(data));
            }
            catch { }
        }

        /** Сохранённый вход (логин и хэш, зашифрованы Windows). */
        public static string[] Remembered()
        {
            try
            {
                string v = IniValue("auth");
                if (v.Length == 0) return null;
                byte[] data = System.Security.Cryptography.ProtectedData.Unprotect(Convert.FromBase64String(v), null,
                    System.Security.Cryptography.DataProtectionScope.CurrentUser);
                string[] p = Encoding.UTF8.GetString(data).Split('\n');
                return p.Length == 2 ? p : null;
            }
            catch { return null; }
        }
    }

    /** Окно входа перед лаунчером. */
    class LoginForm : Form
    {
        readonly TextBox login = new TextBox(), pass = new TextBox(), repo = new TextBox();
        readonly FlatButton enter = new FlatButton("ВОЙТИ", true);
        readonly FlatButton register = new FlatButton("Регистрация на сайте", false);
        readonly FlatButton remember = new FlatButton("", false);
        bool rememberOn = true, needRepo, busy;
        string error = "";
        Point dragFrom;

        public LoginForm()
        {
            Text = "Over Visuals — вход";
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(440, 600);
            BackColor = Theme.Bg;
            DoubleBuffered = true;
            Font = Theme.Font(14);
            try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }
            Region = new Region(Theme.Round(new RectangleF(0, 0, 440, 600), 18));
            needRepo = !Auth.Repo.Contains("/");

            int y = needRepo ? 236 : 256;
            foreach (var tb in new[] { login, pass, repo })
            {
                tb.BorderStyle = BorderStyle.None;
                tb.BackColor = Theme.Card;
                tb.ForeColor = Theme.White;
                tb.Font = Theme.Font(17);
                Controls.Add(tb);
            }
            login.MaxLength = 16;
            login.SetBounds(56, y, 328, 24);
            pass.UseSystemPasswordChar = true;
            pass.SetBounds(56, y + 82, 328, 24);
            repo.SetBounds(56, y + 164, 328, 24);
            repo.Visible = needRepo;
            login.Text = Auth.IniValue("nick");
            remember.SetBounds(40, needRepo ? 470 : 410, 360, 34);
            remember.Font = Theme.Font(13);
            remember.Text = RememberText();
            remember.Click += delegate { rememberOn = !rememberOn; remember.Text = RememberText(); };
            enter.SetBounds(40, needRepo ? 512 : 456, 360, 56);
            enter.Click += delegate { SignIn(); };
            register.SetBounds(40, needRepo ? 572 - 4 : 524, 360, 40);
            register.Visible = !needRepo;
            register.Click += delegate { if (Auth.Site.Length > 0) Process.Start(Auth.Site + "#register"); };
            Controls.AddRange(new Control[] { remember, enter, register });
            AcceptButton = null;
            KeyPreview = true;
            KeyDown += (s, e) => { if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; SignIn(); } if (e.KeyCode == Keys.Escape) Close(); };
            Shown += delegate { (login.Text.Length > 0 ? pass : login).Focus(); };
        }

        string RememberText() { return rememberOn ? "✓  Запомнить меня" : "Запомнить меня"; }

        void SignIn()
        {
            if (busy) return;
            if (needRepo)
            {
                string r = repo.Text.Trim().Trim('/').Replace("https://github.com/", "");
                if (!Regex.IsMatch(r, "^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")) { Error("Укажите репозиторий: владелец/название"); return; }
                Auth.SetIni("repo", r);
            }
            if (login.Text.Trim().Length == 0 || pass.Text.Length == 0) { Error("Введите логин (или UID) и пароль"); return; }
            busy = true;
            enter.Enabled = false;
            enter.Text = "Проверка…";
            string who = login.Text.Trim(), pw = pass.Text;
            new Thread(() =>
            {
                string err = Auth.SignIn(who, pw, false);
                BeginInvoke((Action)(() =>
                {
                    busy = false;
                    enter.Enabled = true;
                    enter.Text = "ВОЙТИ";
                    if (err != null) { Error("Ошибка: " + err); return; }
                    Auth.Remember(rememberOn);
                    DialogResult = DialogResult.OK;
                    Close();
                }));
            }) { IsBackground = true }.Start();
        }

        void Error(string text) { error = text; Invalidate(); }

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;
            // логотип
            var pts = new PointF[6];
            for (int i = 0; i < 6; i++)
            {
                double a = Math.PI / 3 * i - Math.PI / 2;
                pts[i] = new PointF(220 + (float)Math.Cos(a) * 38, 86 + (float)Math.Sin(a) * 38);
            }
            using (var p = new Pen(Theme.White, 4) { LineJoin = LineJoin.Round }) g.DrawPolygon(p, pts);
            Draw(g, "OV", Theme.Font(26), Theme.White, 220, 87, true);
            Draw(g, "Вход в Over Visuals", Theme.Font(24), Theme.White, 220, 152, true);
            Draw(g, "Аккаунт с сайта: логин или UID и пароль", Theme.Font(13, false), Theme.Grey, 220, 182, true);
            TextRenderer.DrawText(g, "✕", Theme.Font(16), new Point(406, 14), Theme.Grey);

            int y = needRepo ? 236 : 256;
            Field(g, "Логин или UID", y);
            Field(g, "Пароль", y + 82);
            if (needRepo) Field(g, "Репозиторий GitHub (владелец/название)", y + 164);
            if (error.Length > 0)
            {
                var r = new Rectangle(40, needRepo ? 432 : 372, 360, 34);
                TextRenderer.DrawText(g, error, Theme.Font(13), r, Theme.Red,
                    TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.WordBreak);
            }
        }

        void Field(Graphics g, string label, int y)
        {
            TextRenderer.DrawText(g, label, Theme.Font(13), new Point(42, y - 30), Theme.Grey);
            using (var path = Theme.Round(new RectangleF(40, y - 12, 360, 48), 12))
            using (var b = new SolidBrush(Theme.Card)) g.FillPath(b, path);
        }

        static void Draw(Graphics g, string s, Font f, Color c, int cx, int cy, bool center)
        {
            var size = TextRenderer.MeasureText(g, s, f, Size.Empty, TextFormatFlags.NoPadding);
            TextRenderer.DrawText(g, s, f, new Point(center ? cx - size.Width / 2 : cx, cy - size.Height / 2), c, TextFormatFlags.NoPadding);
        }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            if (e.Y < 44 && e.X > 396) { Close(); return; }
            dragFrom = e.Location;
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            if (e.Button == MouseButtons.Left && dragFrom.Y < 60)
                Location = new Point(Location.X + e.X - dragFrom.X, Location.Y + e.Y - dragFrom.Y);
        }
    }

    static class Program
    {
        [STAThread]
        static void Main()
        {
            bool created;
            using (new Mutex(true, "OverVisualsLauncher", out created))
            {
                if (!created) return;
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                // сохранённый вход проверяется по актуальному списку аккаунтов; иначе - окно входа
                string[] saved = Auth.Remembered();
                bool ok = saved != null && Auth.SignIn(saved[0], saved[1], true) == null;
                if (!ok)
                    using (var login = new LoginForm())
                        if (login.ShowDialog() != DialogResult.OK) return;
                Application.Run(new LauncherForm());
            }
        }
    }
}
