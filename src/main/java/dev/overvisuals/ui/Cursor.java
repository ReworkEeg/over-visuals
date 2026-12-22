package dev.overvisuals.ui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

/**
 * Курсор для полного экрана (F11): на части видеокарт системный курсор там пропадает, поэтому его рисует сама игра.
 * В окне остаётся обычный системный курсор.
 */
public final class Cursor {
    private Cursor() { }

    private static boolean hidden;

    public static void init() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterRender(screen).register((s, ctx, mx, my, d) -> draw(ctx)));
    }

    private static void draw(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var win = mc.getWindow();
        long id = win.getHandle();
        int mode = GLFW.glfwGetInputMode(id, GLFW.GLFW_CURSOR);
        if (!win.isFullscreen()) {
            if (hidden && mode == GLFW.GLFW_CURSOR_HIDDEN) GLFW.glfwSetInputMode(id, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            hidden = false;
            return;
        }
        if (mc.mouse.isCursorLocked() || mode == GLFW.GLFW_CURSOR_DISABLED) return;
        if (mode == GLFW.GLFW_CURSOR_NORMAL) { // иначе там, где системный виден, их было бы два
            GLFW.glfwSetInputMode(id, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
            hidden = true;
        }
        float fw = win.getFramebufferWidth(), fh = win.getFramebufferHeight();
        float x = (float) mc.mouse.getX() * fw / Math.max(1, win.getWidth()), y = (float) mc.mouse.getY() * fh / Math.max(1, win.getHeight());
        float s = Math.max(1, Math.min(3, fh / 1080f)), old = Draw.fade;
        ctx.draw();
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 900);
        Draw.begin(ctx);
        try {
            Draw.fade = 1;
            float[] px = {x, x, x + 5 * s, x + 12.5f * s}, py = {y, y + 17.5f * s, y + 13.2f * s, y + 12.6f * s};
            for (int i = 0; i < 4; i++) Draw.line(ctx, px[i], py[i], px[(i + 1) % 4], py[(i + 1) % 4], 3.2f * s, 0xFF101116);
            Draw.poly(ctx, new float[]{px[0], px[1], px[2]}, new float[]{py[0], py[1], py[2]}, 0xFFFFFFFF);
            Draw.poly(ctx, new float[]{px[0], px[2], px[3]}, new float[]{py[0], py[2], py[3]}, 0xFFFFFFFF);
            Draw.line(ctx, px[0], py[0], px[2], py[2], 1.2f * s, 0xFFFFFFFF); // шов между половинами
        } finally {
            Draw.fade = old;
            Draw.end(ctx);
            ctx.draw();
            ctx.getMatrices().pop();
        }
    }
}
