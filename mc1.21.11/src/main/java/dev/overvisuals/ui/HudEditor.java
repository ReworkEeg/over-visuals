package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Module;
import dev.overvisuals.core.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.Map;

/**
 * Редактор HUD: элементы перетаскиваются мышью, колесо меняет размер, ПКМ выключает элемент.
 * При перетаскивании элементы прилипают к центру и краям экрана.
 */
public class HudEditor extends Screen {
    private Module dragging;
    private float offX, offY;
    private boolean snapX, snapY;
    private long opened = System.nanoTime();

    public HudEditor() {
        super(Text.literal("HUD Editor"));
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0x40000000);
    }

    private float gs() { return (float) MinecraftClient.getInstance().getWindow().getScaleFactor(); }

    private Module at(float mx, float my) {
        Module found = null;
        for (Map.Entry<Module, float[]> e : Hud.RECTS.entrySet()) {
            float[] r = e.getValue();
            if (mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) found = e.getKey();
        }
        return found;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        MinecraftClient mc = MinecraftClient.getInstance();
        float pw = mc.getWindow().getFramebufferWidth(), ph = mc.getWindow().getFramebufferHeight();
        float s = Math.max(0.75f, ph / 720f);
        float mx = mouseX * gs(), my = mouseY * gs();
        float show = Math.min(1f, (System.nanoTime() - opened) / 2.2e8f);
        Fonts.Atlas f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(11 * s));
        int accent = Theme.accent();
        Draw.begin(ctx);
        Draw.fade = show;
        // направляющие по центру экрана
        if (dragging != null) {
            if (snapX) Draw.line(ctx, pw / 2, 0, pw / 2, ph, 1.5f * s, Draw.alpha(accent, 0.8f));
            if (snapY) Draw.line(ctx, 0, ph / 2, pw, ph / 2, 1.5f * s, Draw.alpha(accent, 0.8f));
        }
        Module hover = dragging != null ? dragging : at(mx, my);
        for (Map.Entry<Module, float[]> e : Hud.RECTS.entrySet()) {
            float[] r = e.getValue();
            boolean on = e.getKey() == hover;
            float pad = 3 * s;
            Draw.outline(ctx, r[0] - pad, r[1] - pad, r[2] + 2 * pad, r[3] + 2 * pad, 10 * s, (on ? 2 : 1) * s,
                    Draw.alpha(on ? accent : 0xFFFFFFFF, on ? 1f : 0.45f), Draw.alpha(on ? accent : 0xFFFFFFFF, on ? 0.8f : 0.25f));
            String name = e.getKey().name + (on ? "  " + e.getKey().i("size") + "%" : "");
            float lw = small.width(name) + 12 * s, ly = r[1] - pad - small.lineHeight - 8 * s;
            if (ly < 2 * s) ly = r[1] + r[3] + pad + 2 * s;
            Draw.round(ctx, r[0] - pad, ly, lw, small.lineHeight + 6 * s, 5 * s, on ? accent : 0xCC101014);
            Draw.text(ctx, small, name, r[0] - pad + 6 * s, ly + 3 * s, on ? 0xFF0B0B0C : 0xFFF5F5F5);
        }
        // подсказка сверху
        String hint = "Тяните мышью  ·  Колесо - размер  ·  ПКМ - скрыть  ·  Esc - готово";
        float hw = f.width(hint) + 28 * s, hx = (pw - hw) / 2, hy = 14 * s;
        Theme.panel(ctx, hx, hy, hw, f.lineHeight + 16 * s, 10 * s, s, 0.9f);
        Draw.text(ctx, f, hint, hx + 14 * s, hy + 8 * s, 0xFFF5F5F5);
        if (Hud.RECTS.isEmpty()) {
            String none = "Включите элементы HUD в меню (вкладка HUD)";
            Draw.text(ctx, f, none, (pw - f.width(none)) / 2, ph / 2, 0xFFF5F5F5);
        }
        Draw.fade = 1f;
        Draw.end(ctx);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click$, boolean doubled$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        float mx = (float) mouseX * gs(), my = (float) mouseY * gs();
        Module m = at(mx, my);
        if (m == null) return true;
        if (button == 1) {
            m.enabled = false;
            Config.save();
            return true;
        }
        if (button == 0) {
            float[] r = Hud.RECTS.get(m);
            // Info, приклеенный к Watermark, отклеивается, как только его начинают тянуть
            if (m == dev.overvisuals.core.Modules.INFO && m.on("attach")) {
                m.get("attach").value = 0;
                m.get("x").value = r[0] / MinecraftClient.getInstance().getWindow().getFramebufferWidth() * 100;
                m.get("y").value = r[1] / MinecraftClient.getInstance().getWindow().getFramebufferHeight() * 100;
            }
            dragging = m;
            offX = mx - r[0];
            offY = my - r[1];
        }
        return true;
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click$, double deltaX, double deltaY) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        if (dragging == null) return true;
        float[] r = Hud.RECTS.get(dragging);
        if (r == null) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        float pw = mc.getWindow().getFramebufferWidth(), ph = mc.getWindow().getFramebufferHeight();
        float snap = 10 * Math.max(0.75f, ph / 720f);
        float x = (float) mouseX * gs() - offX, y = (float) mouseY * gs() - offY;
        x = Math.max(0, Math.min(pw - r[2], x));
        y = Math.max(0, Math.min(ph - r[3], y));
        // прилипание к центру экрана и к краям
        snapX = Math.abs(x + r[2] / 2 - pw / 2) < snap;
        snapY = Math.abs(y + r[3] / 2 - ph / 2) < snap;
        if (snapX) x = pw / 2 - r[2] / 2;
        if (snapY) y = ph / 2 - r[3] / 2;
        if (x < snap) x = 0;
        if (y < snap) y = 0;
        if (pw - r[2] - x < snap) x = pw - r[2];
        if (ph - r[3] - y < snap) y = ph - r[3];
        set(dragging.get("x"), x / pw * 100);
        set(dragging.get("y"), y / ph * 100);
        return true;
    }

    /** Без округления до шага ползунка, чтобы элемент не прыгал. */
    private static void set(Setting st, double v) {
        st.value = Math.max(st.min, Math.min(st.max, v));
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        if (dragging != null) Config.save();
        dragging = null;
        snapX = snapY = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        Module m = at((float) mouseX * gs(), (float) mouseY * gs());
        if (m == null) return true;
        Setting size = m.get("size");
        size.set(size.value + Math.signum(vertical) * 5);
        Config.save();
        return true;
    }

    @Override
    public void close() {
        Config.save();
        MinecraftClient.getInstance().setScreen(ClickGui.menu());
    }
}
