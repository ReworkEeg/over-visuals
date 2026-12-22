package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import dev.overvisuals.visual.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Колесо эмоций (B): квадратные плашки со скруглёнными углами по кругу, выбор направлением мыши.
 * В центре - ваш персонаж, который показывает выбранную эмоцию.
 * ЛКМ или отпускание B - запустить, 1-8 - быстрый выбор, Esc - закрыть.
 */
public class EmoteWheel extends Screen {
    private static final float R = 128, TILE = 62, CENTER = 76;
    private static final int TXT = 0xFFF2F2F5;
    private float u, cx, cy, mx, my, open, dt;
    private static final int PER = 8;
    private static int page;
    private final float[] hov = new float[PER];
    private float pageAnim;
    private long last = System.nanoTime();
    private int sel = -1;
    private boolean released, closing;
    /** Для тестов: выбрать плашку без мыши. */
    public static int DEBUG_SEL = -1;

    public EmoteWheel() {
        super(Text.literal("Эмоции"));
        page = Emotes.last() / PER;
        released = !keyDown();
    }

    private static boolean keyDown() {
        var k = Emotes.key;
        if (k == null) return false;
        var b = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(k);
        return b.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM && dev.overvisuals.Compat.keyDown(b.getCode());
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    private void layout(double mouseX, double mouseY) {
        var mc = MinecraftClient.getInstance();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        u = Math.max(0.8f, fh / 540f);
        if ((R + TILE) * 2.3f * u > fh) u = fh / ((R + TILE) * 2.3f);
        cx = fw / u / 2f;
        cy = fh / u / 2f;
        double gs = mc.getWindow().getScaleFactor();
        mx = (float) (mouseX * gs / u);
        my = (float) (mouseY * gs / u);
    }

    private static int pages() { return (Emotes.NAMES.length + PER - 1) / PER; }

    private float[] tilePos(int i) {
        double a = -Math.PI / 2 + i * Math.PI * 2 / PER;
        return new float[]{cx + (float) Math.cos(a) * R, cy + (float) Math.sin(a) * R};
    }

    private int pick() {
        if (DEBUG_SEL >= 0) { page = DEBUG_SEL / PER; return DEBUG_SEL; }
        float dx = mx - cx, dy = my - cy;
        if (dx * dx + dy * dy < 44 * 44 || dy < -(R + TILE * 0.8f)) return -1;
        double a = Math.atan2(dy, dx) + Math.PI / 2;
        int i = page * PER + Math.floorMod((int) Math.round(a / (Math.PI * 2 / PER)), PER);
        return i < Emotes.NAMES.length ? i : -1;
    }

    private void rect(DrawContext c, float x, float y, float w, float h, float r, int col) {
        Draw.round(c, x * u, y * u, w * u, h * u, r * u, col);
    }

    private void outline(DrawContext c, float x, float y, float w, float h, float r, float lw, int col) {
        Draw.outline(c, x * u, y * u, w * u, h * u, r * u, Math.max(1f, lw * u), col, col);
    }

    private Fonts.Atlas font(float s) { return Fonts.get(Math.max(6, Math.round(s * u))); }

    private float fw(float s, String t) { return font(s).width(t) / u; }

    private void text(DrawContext c, float s, String t, float x, float y, int col) { Draw.text(c, font(s), t, x * u, y * u, col); }

    private void center(DrawContext c, float s, String t, float x, float y, int col) { text(c, s, t, x - fw(s, t) / 2f, y, col); }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        open = Math.max(0, Math.min(1, open + (closing ? -dt / 0.12f : dt / 0.18f)));
        if (closing && open <= 0) {
            Emotes.setPreview(-1);
            super.close();
            return;
        }
        layout(mouseX, mouseY);
        sel = pick();
        Emotes.setPreview(sel >= 0 ? sel : Emotes.last());
        // отпустили B после выбора - запускаем
        if (!released && !keyDown()) {
            released = true;
            if (sel >= 0) { play(sel); return; }
        }
        float k = 1 - (float) Math.pow(1 - open, 3);
        c.fill(0, 0, width, height, (int) (0x70 * k) << 24);
        Draw.begin(c);
        float base = Draw.fade;
        Draw.fade = base * k;
        float sc = 0.9f + 0.1f * k;
        int acc = Modules.MENU.f("sat") > 8 ? Theme.accent() | 0xFF000000 : 0xFFF2F2F5;
        // центр: персонаж с эмоцией
        float cs = CENTER * sc;
        rect(c, cx - cs, cy - cs, cs * 2, cs * 2, 26, 0xE60E0E12);
        outline(c, cx - cs, cy - cs, cs * 2, cs * 2, 26, 0.6f, 0x1CFFFFFF);
        int show = sel >= 0 ? sel : Emotes.last();
        Draw.end(c);
        float gs = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        player(c, cx * u / gs, (cy + cs * 0.5f) * u / gs, 34 * sc * u / gs);
        Draw.begin(c);
        String nm = Emotes.NAMES[show];
        rect(c, cx - fw(8, nm) / 2f - 8, cy + cs - 22, fw(8, nm) + 16, 15, 7.5f, 0xCC1A1A20);
        center(c, 8, nm, cx, cy + cs - 22 + (15 - font(8).lineHeight / u) / 2f, TXT);
        // вкладки
        float tw = 74, tgap = 6, tx0 = cx - (tw * pages() + tgap * (pages() - 1)) / 2f, ty0 = cy - R - TILE / 2f - 34;
        pageAnim += (page - pageAnim) * Math.min(1, dt * 14);
        rect(c, tx0 - 3, ty0 - 3, tw * pages() + tgap * (pages() - 1) + 6, 22, 11, 0xD90E0E12);
        rect(c, tx0 + pageAnim * (tw + tgap), ty0, tw, 16, 8, Draw.alpha(acc, 0.9f));
        for (int p = 0; p < pages(); p++) {
            String tn = "Эмоции " + (p + 1);
            float tx = tx0 + p * (tw + tgap);
            boolean act = p == page;
            center(c, 7, tn, tx + tw / 2f, ty0 + (16 - font(7).lineHeight / u) / 2f, act ? 0xFF0B0B0C : Draw.alpha(TXT, 0.6f));
        }
        // плашки текущей вкладки
        for (int j = 0; j < PER; j++) {
            int i = page * PER + j;
            if (i >= Emotes.NAMES.length) break;
            float[] p = tilePos(j);
            float px = cx + (p[0] - cx) * sc, py = cy + (p[1] - cy) * sc;
            hov[j] += ((i == sel ? 1 : 0) - hov[j]) * Math.min(1, dt * 16);
            float h = hov[j], s = TILE * (1 + 0.08f * h) * sc;
            float x = px - s / 2f, y = py - s / 2f;
            rect(c, x + 0, y + 3, s, s, 16, 0x40000000);
            rect(c, x, y, s, s, 16, Draw.lerpColor(0xEB131318, 0xF2202028, h));
            outline(c, x, y, s, s, 16, 0.6f + 0.6f * h, Draw.lerpColor(0x18FFFFFF, acc, h));
            boolean big = i == 0;
            if (big) center(c, 20, "67", px, py - font(20).lineHeight / u / 2f - 4, Draw.lerpColor(0xD9FFFFFF, acc, h));
            else glyph(c, i, px, py - 7, Draw.lerpColor(0xB3FFFFFF, TXT, h));
            String n = big ? "Шесть-семь" : Emotes.NAMES[i];
            center(c, 6.6f, n, px, y + s - 15, Draw.alpha(TXT, 0.55f + 0.45f * h));
            text(c, 5.6f, String.valueOf(j + 1), x + 7, y + 6, Draw.alpha(TXT, 0.28f));
        }
        // подсказка снизу
        String hint = sel >= 0 ? Emotes.HINTS[sel] : "Наведите на эмоцию  ·  ЛКМ или отпустите B - запустить  ·  Tab или колёсико - вкладка";
        float hw = fw(7, hint) + 20, hy = cy + R + TILE / 2f + 20;
        rect(c, cx - hw / 2f, hy, hw, 18, 9, 0xD9101014);
        center(c, 7, hint, cx, hy + (18 - font(7).lineHeight / u) / 2f, Draw.alpha(TXT, 0.75f));
        Draw.fade = base;
        Draw.end(c);
    }

    /** Простые значки эмоций: человечек в характерной позе. */
    private void glyph(DrawContext c, int i, float x, float y, int col) {
        float lw = Math.max(1.2f, 1.6f * u);
        Draw.circle(c, x * u, (y - 9) * u, 3 * u, col);
        line(c, x, y - 6, x, y + 4, lw, col);
        line(c, x, y + 4, x - 4, y + 11, lw, col);
        line(c, x, y + 4, x + 4, y + 11, lw, col);
        switch (i) {
            case 1 -> { line(c, x, y - 4, x - 6, y - 12, lw, col); line(c, x, y - 4, x + 6, y - 12, lw, col); line(c, x - 9, y - 13, x + 9, y - 13, lw, col); }
            case 2 -> { line(c, x, y - 4, x - 3, y + 6, lw, col); line(c, x, y - 4, x + 3, y + 6, lw, col); line(c, x - 7, y + 12, x + 7, y + 12, lw, col); }
            case 3 -> { line(c, x, y - 4, x - 3, y - 14, lw, col); line(c, x, y - 4, x + 3, y - 14, lw, col); line(c, x - 10, y - 15, x + 10, y - 15, lw, col); }
            case 4 -> { line(c, x, y - 4, x + 8, y + 1, lw, col); line(c, x, y - 4, x + 5, y + 4, lw, col); }
            case 5 -> { line(c, x, y - 4, x + 9, y - 11, lw, col); line(c, x, y - 4, x - 5, y - 8, lw, col); line(c, x - 5, y - 8, x - 1, y - 10, lw, col); }
            case 6 -> { line(c, x, y - 4, x - 7, y, lw, col); line(c, x, y - 4, x + 7, y - 7, lw, col); }
            case 7 -> { line(c, x, y - 4, x + 3, y - 9, lw, col); line(c, x + 3, y - 9, x + 3, y - 13, lw, col); line(c, x, y - 4, x - 7, y + 1, lw, col); }
            case 8 -> { line(c, x, y - 4, x - 6, y - 4, lw, col); line(c, x - 6, y - 4, x - 6, y - 10, lw, col); line(c, x, y - 4, x + 6, y - 4, lw, col); line(c, x + 6, y - 4, x + 6, y + 2, lw, col); }
            case 9 -> { line(c, x, y - 4, x - 5, y - 7, lw, col); line(c, x - 5, y - 7, x - 9, y - 4, lw, col); line(c, x, y - 4, x + 5, y - 1, lw, col); line(c, x + 5, y - 1, x + 9, y - 4, lw, col); }
            case 10 -> { line(c, x, y - 4, x - 7, y - 12, lw, col); line(c, x, y - 4, x + 7, y - 12, lw, col); }
            case 12 -> { line(c, x, y - 4, x - 2, y - 14, lw, col); line(c, x, y - 4, x + 2, y - 14, lw, col); }
            case 13 -> { line(c, x, y - 4, x - 8, y - 4, lw, col); line(c, x, y - 4, x + 8, y - 4, lw, col); }
            case 14 -> { line(c, x, y - 4, x + 5, y - 7, lw, col); line(c, x + 5, y - 7, x + 1, y - 10, lw, col); line(c, x, y - 4, x - 4, y + 3, lw, col); }
            case 15 -> { line(c, x, y - 4, x - 7, y + 1, lw, col); line(c, x, y - 4, x + 7, y + 1, lw, col); line(c, x - 8, y + 6, x + 8, y + 6, lw, col); }
            case 16 -> { line(c, x, y - 4, x - 7, y - 7, lw, col); line(c, x - 7, y - 7, x - 3, y - 13, lw, col); line(c, x, y - 4, x + 7, y - 7, lw, col); line(c, x + 7, y - 7, x + 3, y - 13, lw, col); }
            case 17 -> { line(c, x, y - 4, x + 8, y - 4, lw, col); line(c, x + 8, y - 4, x + 2, y, lw, col); line(c, x, y - 4, x - 4, y + 3, lw, col); }
            case 18 -> { line(c, x, y - 4, x - 7, y - 5, lw, col); line(c, x - 7, y - 5, x - 3, y - 9, lw, col); line(c, x, y - 4, x + 7, y + 1, lw, col); line(c, x, y + 4, x + 9, y + 5, lw, col); }
            default -> { line(c, x, y - 4, x - 5, y + 2, lw, col); line(c, x, y - 4, x + 5, y + 1, lw, col); }
        }
    }

    private void line(DrawContext c, float x1, float y1, float x2, float y2, float lw, int col) {
        Draw.line(c, x1 * u, y1 * u, x2 * u, y2 * u, lw, col);
    }

    private void play(int i) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Emotes.setPreview(-1);
        mc.setScreen(null);
        Emotes.start(mc, i, false);
        Config.save();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical != 0) {
            page = Math.floorMod(page + (vertical < 0 ? 1 : -1), pages());
        }
        return true;
    }

    private boolean onClick(double mouseX, double mouseY, int button) {
        layout(mouseX, mouseY);
        float tw = 74, tgap = 6, tx0 = cx - (tw * pages() + tgap * (pages() - 1)) / 2f, ty0 = cy - R - TILE / 2f - 34;
        for (int p = 0; p < pages(); p++) {
            float tx = tx0 + p * (tw + tgap);
            if (mx >= tx && mx <= tx + tw && my >= ty0 - 2 && my <= ty0 + 18) {
                page = p;
                return true;
            }
        }
        int p = pick();
        if (button == 0 && p >= 0) play(p);
        else if (button == 1) close();
        return true;
    }

    private Boolean onKey(int keyCode) {
        if (keyCode >= 49 && keyCode < 49 + PER && page * PER + keyCode - 49 < Emotes.NAMES.length) {
            play(page * PER + keyCode - 49);
            return true;
        }
        if (keyCode == 258) {
            page = (page + 1) % pages();
            return true;
        }
        if (keyCode == 256) {
            close();
            return true;
        }
        return null;
    }

    @Override
    public void close() {
        if (closing) return;
        closing = true;
    }

    @Override
    public void removed() {
        Emotes.setPreview(-1);
        super.removed();
    }

    private void player(DrawContext ctx, float x, float y, float size) {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null) return;
        float body = p.bodyYaw, yaw = p.getYaw(), pitch = p.getPitch(), prevHead = p.lastHeadYaw, head = p.headYaw, lastBody = p.lastBodyYaw;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf cam = new Quaternionf().rotateX((float) Math.toRadians(-8));
        rot.mul(cam);
        p.bodyYaw = 200; p.lastBodyYaw = 200;
        p.setYaw(200); p.setPitch(0);
        p.headYaw = 200; p.lastHeadYaw = 200;
        try {
            var st = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(p).getAndUpdateRenderState(p, 1f);
            st.light = 0xF000F0;
            st.shadowPieces.clear();
            st.outlineColor = 0;
            int half = (int) (size * 2.3f);
            ctx.addEntity(st, size, new Vector3f(0, p.getHeight() / 2f + 0.0625f, 0), rot, cam,
                    (int) x - half, (int) (y - half * 1.25f), (int) x + half, (int) (y + half * 0.75f));
        } finally {
            p.bodyYaw = body; p.lastBodyYaw = lastBody;
            p.setYaw(yaw); p.setPitch(pitch);
            p.lastHeadYaw = prevHead; p.headYaw = head;
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) { return onClick(click.x(), click.y(), click.button()); }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        Boolean r = onKey(input.key());
        return r != null ? r : super.keyPressed(input);
    }

}
