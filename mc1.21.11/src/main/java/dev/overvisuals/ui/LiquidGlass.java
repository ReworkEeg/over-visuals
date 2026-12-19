package dev.overvisuals.ui;

import dev.overvisuals.core.Modules;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.UniformType;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/**
 * «Жидкое стекло» для меню, HUD и кнопок на 1.21.11: панель показывает мир под собой
 * с преломлением у краёв, матовым размытием, дисперсией в кромке и бликом.
 * Интерфейс здесь рисуется отложенно, поэтому под стеклом виден кадр мира (снимок перед отрисовкой интерфейса).
 */
public final class LiquidGlass {
    private LiquidGlass() { }

    public static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of("overvisuals", "pipeline/liquid"))
            .withVertexShader(Identifier.of("overvisuals", "core/ov_liquid"))
            .withFragmentShader(Identifier.of("overvisuals", "core/ov_liquid"))
            .withUniform("Globals", UniformType.UNIFORM_BUFFER)
            .withSampler("Sampler0")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build();
    private static final Matrix3x2f IDENT = new Matrix3x2f();
    private static GpuTexture back;
    private static GpuTextureView backView;
    private static boolean broken, wanted;

    public static void newFrame() { }

    /** Пока идёт анимация «Разбитое стекло»/«Разрыв бумаги» в меню, настоящее стекло выключено. */
    public static boolean off;

    /** Плазменные разводы внутри стекла (окно меню). */
    public static boolean plasma;

    public static boolean available() {
        return !broken;
    }

    /** Перед отрисовкой интерфейса: снимок кадра мира, если в этом кадре есть стеклянные панели. */
    public static void captureIfNeeded() {
        if (!wanted || broken) return;
        wanted = false;
        try {
            Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
            int w = main.textureWidth, h = main.textureHeight;
            var dev = RenderSystem.getDevice();
            if (back == null || back.getWidth(0) != w || back.getHeight(0) != h) {
                if (backView != null) backView.close();
                if (back != null) back.close();
                back = dev.createTexture(() -> "Over Visuals glass", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, w, h, 1, 1);
                backView = dev.createTextureView(back);
            }
            dev.createCommandEncoder().copyTextureToTexture(main.getColorAttachment(), back, 0, 0, 0, 0, 0, w, h);
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Liquid Glass выключено: " + t);
        }
    }

    private static void ensureTexture() {
        if (back != null) return;
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        int w = main.textureWidth, h = main.textureHeight;
        var dev = RenderSystem.getDevice();
        back = dev.createTexture(() -> "Over Visuals glass", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, TextureFormat.RGBA8, w, h, 1, 1);
        backView = dev.createTextureView(back);
    }

    /** Элемент интерфейса: одна стеклянная панель. */
    private record Panel(Matrix3x2f pose, float x, float y, float w, float h, float e, float cx, float cy, float k,
                         int hx, int hy, int radius, int frost, int tint, float alpha, float scale,
                         @Nullable ScreenRect scissorArea, ScreenRect bounds, TextureSetup textureSetup,
                         boolean pl, float @Nullable [] quad) implements SimpleGuiElementRenderState {
        @Override
        public void setupVertices(VertexConsumer vc) {
            float[][] pts = {{x - e, y - e}, {x - e, y + h + e}, {x + w + e, y + h + e}, {x + w + e, y - e}};
            for (int i = 0; i < 4; i++) {
                float[] p = pts[i];
                // точка относительно центра панели в пикселях окна, ось Y вверх (как gl_FragCoord)
                float lx = (p[0] - cx) * k, ly = -(p[1] - cy) * k;
                (quad != null ? vc.vertex(IDENT, quad[i * 2], quad[i * 2 + 1]) : vc.vertex(pose, p[0], p[1])).color(tint).texture(lx, ly).overlay(radius, frost).light(hx, hy)
                        .normal(Math.max(0, Math.min(1, alpha)), Math.max(0, Math.min(1, scale / 4f)), refrZ(pl));
            }
        }

        @Override
        public RenderPipeline pipeline() { return PIPELINE; }

        /** Преломление в Normal.z; отрицательное значение включает разводы. */
        private static float refrZ(boolean pl) {
            float z = Math.max(0, Math.min(1, Modules.MENU.f("grefr") / 200f));
            return pl ? -Math.max(0.02f, z) : z;
        }
    }

    /**
     * Стеклянная панель. Координаты - как у {@link Draw} (с учётом текущей матрицы).
     * @return false, если стекло недоступно - тогда нужно нарисовать обычную панель
     */
    public static boolean panel(DrawContext ctx, float x, float y, float w, float h, float r, float s, int tint, float alpha) {
        if (off) return false; // окно разлетается (стекло/бумага): панель рисуется обычной, чтобы разбиться вместе с окном
        if (broken || w < 2 || h < 2 || alpha <= 0.003f) return !broken;
        try {
            ensureTexture();
            wanted = true;
            MinecraftClient mc = MinecraftClient.getInstance();
            Matrix3x2f pose = new Matrix3x2f(ctx.getMatrices());
            Vector2f a = pose.transformPosition(x, y, new Vector2f()), b = pose.transformPosition(x + w, y + h, new Vector2f());
            double gs = mc.getWindow().getScaleFactor();
            float px0 = (float) (Math.min(a.x, b.x) * gs), px1 = (float) (Math.max(a.x, b.x) * gs);
            float py0 = (float) (Math.min(a.y, b.y) * gs), py1 = (float) (Math.max(a.y, b.y) * gs);
            float k = (px1 - px0) / Math.max(1e-3f, w); // масштаб координат Draw -> пиксели окна
            float e = 1.5f / Math.max(1e-3f, k);
            int x0 = (int) Math.floor(Math.min(a.x, b.x)) - 2, y0 = (int) Math.floor(Math.min(a.y, b.y)) - 2;
            ScreenRect bounds = new ScreenRect(x0, y0, (int) Math.ceil(Math.abs(b.x - a.x)) + 4, (int) Math.ceil(Math.abs(b.y - a.y)) + 4);
            ScreenRect sc = ctx.scissorStack.peekLast();
            if (sc != null) bounds = sc.intersection(bounds);
            if (bounds == null) return true;
            TextureSetup tex = TextureSetup.of(backView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
            Panel panel = new Panel(pose, x, y, w, h, e, x + w / 2f, y + h / 2f, k,
                    Math.round((px1 - px0) / 2f), Math.round((py1 - py0) / 2f), Math.round(r * k), Math.round(Math.max(0f, 6.4f * s * k * Modules.MENU.f("gblur") / 100f)),
                    tint, alpha * Draw.fade, Math.max(0.5f, s * k), sc, bounds, tex, plasma && Modules.MENU.on("gplasma"), null);
            if (Holo.drawing && GuiFx.capture != null) {
                // объёмное меню: стекло встаёт в очередь вместе с остальным окном и потом проецируется в мир
                if (sc != null) return false; // внутри прокручиваемого списка - обычная панель
                float[] c = new float[8];
                float[][] pts = {{x - e, y - e}, {x - e, y + h + e}, {x + w + e, y + h + e}, {x + w + e, y - e}};
                Vector2f v = new Vector2f();
                for (int i = 0; i < 4; i++) {
                    pose.transformPosition(pts[i][0], pts[i][1], v);
                    c[i * 2] = (float) (v.x * gs);
                    c[i * 2 + 1] = (float) (v.y * gs);
                }
                GuiFx.capture.add(new Deferred(panel, c));
                return true;
            }
            ctx.state.addSimpleElement(panel);
            return true;
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Liquid Glass выключено: " + t);
            return false;
        }
    }

    /** Стеклянная панель объёмного меню: углы в пикселях окна, проецируются в момент вывода. */
    static final class Deferred {
        private final Panel panel;
        private final float[] corners;

        Deferred(Panel panel, float[] corners) {
            this.panel = panel;
            this.corners = corners;
        }

        void emit(DrawContext ctx) {
            double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
            float[] q = new float[8];
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                if (!Holo.project(corners[i * 2], corners[i * 2 + 1], q, i * 2)) return;
                q[i * 2] /= (float) gs;
                q[i * 2 + 1] /= (float) gs;
                x0 = Math.min(x0, q[i * 2]); y0 = Math.min(y0, q[i * 2 + 1]);
                x1 = Math.max(x1, q[i * 2]); y1 = Math.max(y1, q[i * 2 + 1]);
            }
            int bx = (int) Math.floor(x0) - 2, by = (int) Math.floor(y0) - 2;
            ScreenRect b = new ScreenRect(bx, by, (int) Math.ceil(x1 - x0) + 4, (int) Math.ceil(y1 - y0) + 4);
            Panel p = panel;
            ctx.state.addSimpleElement(new Panel(p.pose(), p.x(), p.y(), p.w(), p.h(), p.e(), p.cx(), p.cy(), p.k(), p.hx(), p.hy(),
                    p.radius(), p.frost(), p.tint(), p.alpha(), p.scale(), null, b, p.textureSetup(), p.pl(), q));
        }
    }
}
