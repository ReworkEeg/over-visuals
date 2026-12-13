package dev.overvisuals.ui;

import net.minecraft.client.gui.DrawContext;

/** Матрица интерфейса одинаково для обеих версий игры. */
public final class GuiMat {
    private GuiMat() { }
    public static void push(DrawContext ctx) { ctx.getMatrices().push(); }
    public static void pop(DrawContext ctx) { ctx.getMatrices().pop(); }
    public static void translate(DrawContext ctx, float x, float y) { ctx.getMatrices().translate(x, y, 0); }
    public static void scale(DrawContext ctx, float x, float y) { ctx.getMatrices().scale(x, y, 1); }
}
