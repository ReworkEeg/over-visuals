package dev.overvisuals.ui;

import net.minecraft.client.gui.DrawContext;

/** На 1.21.11 шейдерное стекло недоступно: панели Liquid Glass рисуются без преломления. */
public final class LiquidGlass {
    private LiquidGlass() { }
    public static void newFrame() { }
    public static boolean available() { return false; }
    public static boolean panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, int tint, float alpha) { return false; }
}
