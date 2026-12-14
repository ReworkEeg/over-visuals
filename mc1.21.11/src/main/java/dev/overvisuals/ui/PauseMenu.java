package dev.overvisuals.ui;

import dev.overvisuals.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.StatsScreen;
import net.minecraft.text.Text;

/** Меню паузы Over: графитовые кнопки, цвет акцента Over, красная кнопка выхода. */
public class PauseMenu extends Screen {
    private float s, mx, my, pw, ph, dt, openK;
    private long last = System.nanoTime();
    private final java.util.Map<String, Float> anim = new java.util.HashMap<>();

    public PauseMenu() {
        super(Text.literal("Меню"));
    }

    private void layout(double mouseX, double mouseY) {
        MinecraftClient mc = MinecraftClient.getInstance();
        pw = mc.getWindow().getFramebufferWidth();
        ph = mc.getWindow().getFramebufferHeight();
        s = Math.max(0.55f, Math.min(pw / 960f, ph / 540f));
        mx = (float) (mouseX * mc.getWindow().getScaleFactor());
        my = (float) (mouseY * mc.getWindow().getScaleFactor());
    }

    private boolean lan() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.isIntegratedServerRunning() && mc.getServer() != null && !mc.getServer().isRemote();
    }

    /** Кнопки: id, текст, иконка, ряд, колонка (-1 - на всю ширину), вид (0 обычная, 1 акцент, 2 красная). */
    private record B(int id, String label, String icon, int row, int col, int kind) { }

    private java.util.List<B> buttons() {
        MinecraftClient mc = MinecraftClient.getInstance();
        java.util.List<B> l = new java.util.ArrayList<>();
        l.add(new B(0, "Вернуться к игре", "play", 0, -1, 1));
        l.add(new B(1, "Достижения", "folder", 1, 0, 0));
        l.add(new B(2, "Статистика", "grid", 1, 1, 0));
        l.add(new B(3, "Настройки", "gear", 2, 0, 0));
        l.add(new B(4, "Over Visuals", "logo", 2, 1, 0));
        l.add(new B(5, "Гардероб", "shirt", 3, 0, 0));
        l.add(new B(6, "Редактор HUD", "hud", 3, 1, 0));
        int row = 4;
        if (lan()) l.add(new B(7, "Открыть для сети", "people", row++, -1, 0));
        l.add(new B(8, mc.isInSingleplayer() ? "Сохранить и выйти" : "Отключиться", "power", row, -1, 2));
        return l;
    }

    private int rows() { return lan() ? 6 : 5; }

    private float top() { return ph / 2f - (28 + rows() * 30 + 30) * s / 2f + (1 - ease(openK)) * 10 * s; }

    private float[] rect(B b) {
        float w = 306 * s, x = pw / 2f - w / 2f, y = top() + 28 * s + b.row * 30 * s;
        if (b.col < 0) return new float[]{x, y, w, 24 * s};
        return new float[]{x + b.col * 156 * s, y, 150 * s, 24 * s};
    }

    private float[] langRect() { return new float[]{pw / 2f - 12 * s, top() + 28 * s + rows() * 30 * s + 6 * s, 24 * s, 24 * s}; }

    private static float ease(float x) { return 1 - (float) Math.pow(1 - Math.max(0, Math.min(1, x)), 3); }

    private float animate(String key, boolean on) {
        float v = anim.getOrDefault(key, 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 14);
        anim.put(key, v);
        return v;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        openK = Math.min(1f, openK + dt / 0.25f);
        layout(mouseX, mouseY);
        float base = Draw.fade;
        Draw.begin(ctx);
        Draw.fade = ease(openK);
        Draw.gradient(ctx, -10, -10, pw + 20, ph + 20, 0, 0xA00E0E10, 0xC00E0E10);
        Fonts.Atlas title = Fonts.get(Math.max(6, Math.round(12 * s)));
        Draw.text(ctx, title, "Меню", pw / 2f - title.width("Меню") / 2f, top(), OverUi.TEXT);
        for (B b : buttons()) {
            float[] r = rect(b);
            float h = animate("b" + b.id, OverUi.in(mx, my, r[0], r[1], r[2], r[3]));
            OverUi.button(ctx, r[0], r[1], r[2], r[3], s, b.label, b.icon, b.kind, h);
        }
        float[] lr = langRect();
        float hl = animate("lang", OverUi.in(mx, my, lr[0], lr[1], lr[2], lr[3]));
        OverUi.iconButton(ctx, lr[0], lr[1], lr[2], s, "globe", false, hl);
        Fonts.Atlas f = Fonts.get(Math.max(6, Math.round(6 * s)));
        String ver = "Over Visuals · Minecraft " + net.minecraft.SharedConstants.getGameVersion().name();
        Draw.text(ctx, f, ver, 16 * s, ph - 16 * s - f.lineHeight, OverUi.DIM);
        OverUi.icon(ctx, "logo", pw - 34 * s, ph - 34 * s, 18 * s, Draw.alpha(OverUi.accent(), 0.12f), OverUi.BG);
        Draw.fade = base;
        Draw.end(ctx);
    }

    boolean click(double mouseX, double mouseY, int button) {
        layout(mouseX, mouseY);
        if (button != 0) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        float[] lr = langRect();
        if (OverUi.in(mx, my, lr[0], lr[1], lr[2], lr[3])) {
            mc.setScreen(new net.minecraft.client.gui.screen.option.LanguageOptionsScreen(this, mc.options, mc.getLanguageManager()));
            return true;
        }
        for (B b : buttons()) {
            float[] r = rect(b);
            if (!OverUi.in(mx, my, r[0], r[1], r[2], r[3])) continue;
            switch (b.id) {
                case 0 -> mc.setScreen(null);
                case 1 -> mc.setScreen(new AdvancementsScreen(mc.player.networkHandler.getAdvancementHandler(), this));
                case 2 -> mc.setScreen(new StatsScreen(this, mc.player.getStatHandler()));
                case 3 -> mc.setScreen(new OptionsScreen(this, mc.options));
                case 4 -> mc.setScreen(ClickGui.menu());
                case 5 -> mc.setScreen(new CosmeticsScreen());
                case 6 -> mc.setScreen(new HudEditor());
                case 7 -> mc.setScreen(new net.minecraft.client.gui.screen.OpenToLanScreen(this));
                case 8 -> {
                    if (mc.isInSingleplayer()) Compat.quit(mc);
                    else mc.setScreen(new ConfirmQuit(this));
                }
            }
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click c, boolean doubled) { return click(c.x(), c.y(), c.button()); }

    /** Окно "Выход с сервера": Отмена / Выйти. */
    public static class ConfirmQuit extends Screen {
        private final Screen parent;
        private float s, mx, my, pw, ph, h0, h1, k;
        private long last = System.nanoTime();

        public ConfirmQuit(Screen parent) {
            super(Text.literal("Выход с сервера"));
            this.parent = parent;
        }

        private void layout(double mouseX, double mouseY) {
            MinecraftClient mc = MinecraftClient.getInstance();
            pw = mc.getWindow().getFramebufferWidth();
            ph = mc.getWindow().getFramebufferHeight();
            s = Math.max(0.55f, Math.min(pw / 960f, ph / 540f));
            mx = (float) (mouseX * mc.getWindow().getScaleFactor());
            my = (float) (mouseY * mc.getWindow().getScaleFactor());
        }

        private float[] btn(int i) { return new float[]{pw / 2f - 153 * s + i * 156 * s, ph / 2f + 14 * s, 150 * s, 24 * s}; }

        @Override
        public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - last) / 1e9f);
            last = now;
            k = Math.min(1f, k + dt / 0.2f);
            layout(mouseX, mouseY);
            float base = Draw.fade;
            Draw.begin(ctx);
            Draw.fade = ease(k);
            Draw.gradient(ctx, -10, -10, pw + 20, ph + 20, 0, 0xB00E0E10, 0xD00E0E10);
            Fonts.Atlas t = Fonts.get(Math.max(6, Math.round(12 * s))), f = Fonts.get(Math.max(6, Math.round(7 * s)));
            float y = ph / 2f - 40 * s;
            Draw.round(ctx, pw / 2f - 12 * s, y - 30 * s, 24 * s, 24 * s, 8 * s, Draw.alpha(OverUi.RED, 0.18f));
            OverUi.icon(ctx, "power", pw / 2f, y - 18 * s, 5.5f * s, OverUi.RED, OverUi.BG);
            String title = "Выход с сервера", text = "Вы уверены, что хотите выйти с сервера?";
            Draw.text(ctx, t, title, pw / 2f - t.width(title) / 2f, y, OverUi.TEXT);
            Draw.text(ctx, f, text, pw / 2f - f.width(text) / 2f, y + t.lineHeight + 6 * s, OverUi.DIM);
            float[] a = btn(0), b = btn(1);
            h0 += ((OverUi.in(mx, my, a[0], a[1], a[2], a[3]) ? 1 : 0) - h0) * Math.min(1f, dt * 14);
            h1 += ((OverUi.in(mx, my, b[0], b[1], b[2], b[3]) ? 1 : 0) - h1) * Math.min(1f, dt * 14);
            OverUi.button(ctx, a[0], a[1], a[2], a[3], s, "Отмена", "back", 0, h0);
            OverUi.button(ctx, b[0], b[1], b[2], b[3], s, "Выйти", "power", 2, h1);
            Draw.fade = base;
            Draw.end(ctx);
        }

        boolean click(double mouseX, double mouseY, int button) {
            layout(mouseX, mouseY);
            if (button != 0) return true;
            MinecraftClient mc = MinecraftClient.getInstance();
            float[] a = btn(0), b = btn(1);
            if (OverUi.in(mx, my, a[0], a[1], a[2], a[3])) mc.setScreen(parent);
            else if (OverUi.in(mx, my, b[0], b[1], b[2], b[3])) Compat.quit(mc);
            return true;
        }

        @Override
        public void close() { MinecraftClient.getInstance().setScreen(parent); }

        @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click c, boolean doubled) { return click(c.x(), c.y(), c.button()); }
    }
}
