package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Редактор HUD: рамки у всех элементов, а управление то же, что и в чате (HudDrag). */
public class HudEditor extends Screen {
    public HudEditor() { super(Text.literal("HUD Editor")); }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { context.fill(0, 0, width, height, 0x40000000); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        HudDrag.outline(ctx, true);
        if (!Hud.RECTS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float pw = mc.getWindow().getFramebufferWidth(), ph = mc.getWindow().getFramebufferHeight();
        Fonts.Atlas f = Fonts.get(Math.round(13 * Math.max(0.75f, ph / 720f)));
        String none = "Включите элементы HUD в меню (вкладка HUD)";
        Draw.begin(ctx);
        Draw.text(ctx, f, none, (pw - f.width(none)) / 2, ph / 2, 0xFFF5F5F5);
        Draw.end(ctx);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        HudDrag.press(click.x(), click.y(), click.button());
        return true;
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double dx, double dy) {
        HudDrag.drag(click.x(), click.y());
        return true;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        HudDrag.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        HudDrag.scroll(mouseX, mouseY, vertical);
        return true;
    }

    @Override
    public void removed() { HudDrag.release(); }

    @Override
    public void close() {
        Config.save();
        MinecraftClient.getInstance().setScreen(ClickGui.menu());
    }
}
