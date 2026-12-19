package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Настоящее «жидкое стекло» для меню, HUD и кнопок: панель показывает то, что под ней,
 * с преломлением у краёв, матовым размытием, дисперсией в кромке и бликом.
 *
 * Снимок того, что под стеклом, берётся один раз за кадр - при первой стеклянной панели
 * после {@link #newFrame()}: всё, что нарисовано до неё (мир, фон, затемнение), видно сквозь стекло.
 */
public final class LiquidGlass {
    private LiquidGlass() { }

    private static final ShaderProgramKey KEY = new ShaderProgramKey(Identifier.of("overvisuals", "core/ov_liquid"), VertexFormats.POSITION, Defines.EMPTY);
    private static SimpleFramebuffer back;
    private static boolean dirty = true, broken;

    /** Начало кадра интерфейса: следующая стеклянная панель заново снимет фон. */
    public static void newFrame() {
        dirty = true;
    }

    /** Пока идёт анимация «Разбитое стекло»/«Разрыв бумаги» в меню, настоящее стекло выключено. */
    public static boolean off;

    /** Плазменные разводы внутри стекла (окно меню). */
    public static boolean plasma;

    public static boolean available() {
        return !broken;
    }

    /** Снять фон для стекла прямо сейчас (объёмное меню: до того, как кадр очищается под окно). */
    public static void prime(DrawContext ctx) {
        if (broken) return;
        try {
            capture(ctx);
        } catch (Throwable t) {
            broken = true;
        }
    }

    private static void capture(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ctx.draw(); // всё, что уже нарисовано, должно попасть в снимок
        Framebuffer main = mc.getFramebuffer();
        int w = main.textureWidth, h = main.textureHeight;
        if (back == null) {
            back = new SimpleFramebuffer(w, h, false);
            back.setTexFilter(GL11.GL_LINEAR);
        } else if (back.textureWidth != w || back.textureHeight != h) {
            back.resize(w, h);
            back.setTexFilter(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, back.fbo);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.beginWrite(false);
        dirty = false;
    }

    /**
     * Стеклянная панель. Координаты - как у {@link Draw} (с учётом текущей матрицы).
     * @param tint цвет подкраски (ARGB, альфа = сила подкраски)
     * @param alpha общая прозрачность (анимации появления)
     * @param s масштаб интерфейса (для толщины кромки и силы изгиба)
     * @return false, если шейдер недоступен - тогда нужно нарисовать обычную панель
     */
    public static boolean panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, int tint, float alpha) {
        if (off) return false; // окно разлетается (стекло/бумага): панель рисуется обычной, чтобы разбиться вместе с окном
        if (broken || w < 2 || h < 2 || alpha <= 0.003f) return !broken;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            if (dirty || back == null) capture(ctx);
            else ctx.draw();
            // прямоугольник в пикселях окна (снизу-слева), через текущую матрицу интерфейса
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            Vector4f a = m.transform(new Vector4f(x, y, 0, 1)), b = m.transform(new Vector4f(x + w, y + h, 0, 1));
            double gs = mc.getWindow().getScaleFactor();
            int fh = mc.getFramebuffer().textureHeight;
            float px0 = (float) (Math.min(a.x, b.x) * gs), px1 = (float) (Math.max(a.x, b.x) * gs);
            float py0 = (float) (Math.min(a.y, b.y) * gs), py1 = (float) (Math.max(a.y, b.y) * gs);
            float k = (px1 - px0) / Math.max(1e-3f, w); // масштаб координат Draw -> пиксели
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            ShaderProgram p = RenderSystem.setShader(KEY);
            if (p == null) throw new IllegalStateException("нет шейдера ov_liquid");
            RenderSystem.setShaderTexture(0, back.getColorAttachment());
            set(p, "Rect", px0, fh - py1, px1 - px0, py1 - py0);
            set(p, "Screen", mc.getFramebuffer().textureWidth, fh);
            set(p, "Radius", r * k);
            set(p, "Frost", Math.max(0f, 6.4f * s * k * Modules.MENU.f("gblur") / 100f));
            set(p, "Tint", ((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, ((tint >>> 24) & 255) / 255f);
            set(p, "Extra", plasma && Modules.MENU.on("gplasma") ? 1f : 0f, (System.currentTimeMillis() % 1200000L) / 1200000f);
            set(p, "Params", Modules.MENU.f("grefr") / 100f, 1f, alpha * Draw.fade, Math.max(0.5f, s * k));
            float e = 1.5f / Math.max(1e-3f, k); // запас в 1-2 пикселя под сглаживание края
            BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
            bb.vertex(m, x - e, y - e, 0);
            bb.vertex(m, x - e, y + h + e, 0);
            bb.vertex(m, x + w + e, y + h + e, 0);
            bb.vertex(m, x + w + e, y - e, 0);
            BufferRenderer.drawWithGlobalProgram(bb.end());
            RenderSystem.setShaderTexture(0, 0);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            return true;
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Liquid Glass выключено: " + t);
            return false;
        }
    }

    private static void set(ShaderProgram p, String name, float... v) {
        GlUniform u = p.getUniform(name);
        if (u == null) return;
        switch (v.length) {
            case 1 -> u.set(v[0]);
            case 2 -> u.set(v[0], v[1]);
            case 3 -> u.set(v[0], v[1], v[2]);
            default -> u.set(v[0], v[1], v[2], v[3]);
        }
    }
}
