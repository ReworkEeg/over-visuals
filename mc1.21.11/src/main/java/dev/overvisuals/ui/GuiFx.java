package dev.overvisuals.ui;

import net.minecraft.client.gui.DrawContext;

/** На 1.21.11 анимации «стекло» и «бумага» заменяются плавной (нужен снимок кадра, которого здесь пока нет). */
public final class GuiFx {
    private GuiFx() { }
    public static final boolean SUPPORTED = false;
    public static void reseed() { }
    public static void begin(DrawContext ctx) { }
    public static void end(DrawContext ctx, int mode, float t, float x, float y, float w, float h) { }
}
