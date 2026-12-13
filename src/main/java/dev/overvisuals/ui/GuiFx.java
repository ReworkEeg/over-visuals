package dev.overvisuals.ui;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Анимации открытия и закрытия меню: «Разбитое стекло» и «Разрыв бумаги».
 * Кадр меню рисуется как обычно, снимается в текстуру, под ним возвращается фон,
 * а потом снимок рисуется кусками - осколками или двумя половинами листа, - которые разлетаются или собираются.
 */
public final class GuiFx {
    private GuiFx() { }

    private static SimpleFramebuffer bg, gui;
    private static List<Piece> pieces = new ArrayList<>();
    private static float px, py, pw, ph;
    private static int pmode = -1;
    private static long seed = 1;

    /** Новое открытие - новый узор трещин. */
    public static void reseed() {
        seed = System.nanoTime();
        pmode = -1;
    }

    private static SimpleFramebuffer fit(SimpleFramebuffer fb, int w, int h) {
        if (fb == null) {
            fb = new SimpleFramebuffer(w, h, false);
            fb.setTexFilter(GL11.GL_LINEAR);
        } else if (fb.textureWidth != w || fb.textureHeight != h) {
            fb.resize(w, h);
            fb.setTexFilter(GL11.GL_LINEAR);
        }
        return fb;
    }

    private static void blit(Framebuffer from, Framebuffer to) {
        int w = from.textureWidth, h = from.textureHeight;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.fbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.fbo);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    /** До рисования окна: запоминаем фон (мир и затемнение). */
    public static void begin(DrawContext ctx) {
        ctx.draw();
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        bg = fit(bg, main.textureWidth, main.textureHeight);
        gui = fit(gui, main.textureWidth, main.textureHeight);
        blit(main, bg);
        main.beginWrite(false);
    }

    /**
     * После рисования окна: снимок окна, возврат фона и куски.
     * @param mode 1 - стекло, 2 - бумага
     * @param t 0 - окно целое, 1 - полностью разлетелось
     * @param x,y,w,h прямоугольник окна в пикселях
     */
    public static void end(DrawContext ctx, int mode, float t, float x, float y, float w, float h) {
        ctx.draw();
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        blit(main, gui);
        blit(bg, main);
        main.beginWrite(false);
        pieces(ctx, mode, t, x, y, w, h, false);
    }

    /** Объёмное меню: куски окна рисуются на прозрачный кадр, а потом он проецируется в мир ({@link #holo}). */
    public static void holoFx(DrawContext ctx, int mode, float t, float x, float y, float w, float h) {
        ctx.draw();
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        blit(main, gui);
        main.beginWrite(false);
        GL11.glClearColor(0, 0, 0, 0);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        pieces(ctx, mode, t, x, y, w, h, true);
    }

    /** @param premul снимок с прозрачным фоном (цвет уже умножен на альфу) */
    private static void pieces(DrawContext ctx, int mode, float t, float x, float y, float w, float h, boolean premul) {
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        if (mode != pmode || Math.abs(x - px) > 1 || Math.abs(y - py) > 1 || Math.abs(w - pw) > 1 || Math.abs(h - ph) > 1) {
            pmode = mode;
            px = x;
            py = y;
            pw = w;
            ph = h;
            pieces = mode == 1 ? glass(x, y, w, h) : paper(x, y, w, h);
        }
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        float fw = main.textureWidth, fh = main.textureHeight;
        float crack = mode == 1 ? Math.min(1, t / 0.18f) : 0, move = mode == 1 ? Math.max(0, (t - 0.18f) / 0.82f) : t;

        RenderSystem.enableBlend();
        if (premul) RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        // куски снимка
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, gui.getColorAttachment());
        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
        int n = 0;
        for (Piece p : pieces) {
            float a = p.alpha(move);
            if (a <= 0.004f) continue;
            float[] q = p.transform(move);
            int c = ((int) (a * 255) << 24) | p.tint(move);
            if (premul) { int ai = (int) (a * 255); c = (ai << 24) | (ai << 16) | (ai << 8) | ai; }
            for (int i = 1; i + 1 < p.pts.length / 2; i++) {
                for (int k : new int[]{0, i, i + 1}) {
                    float sx = p.pts[k * 2], sy = p.pts[k * 2 + 1];
                    bb.vertex(m, q[k * 2], q[k * 2 + 1], 0).texture(sx / fw, 1 - sy / fh).color(c);
                    n++;
                }
            }
        }
        if (n > 0) BufferRenderer.drawWithGlobalProgram(bb.end());
        else bb.endNullable();
        RenderSystem.defaultBlendFunc();
        // кромки: блестящие трещины стекла или волокна рваной бумаги
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        n = 0;
        float scale = Math.max(1, h / 520f);
        for (Piece p : pieces) {
            float a = p.alpha(move);
            float ea = mode == 1 ? a * (0.5f * crack * (1 - move) + 0.22f * Math.min(1, move * 6)) : a * Math.min(1, move * 10) * 0.9f;
            if (ea <= 0.01f) continue;
            float[] q = p.transform(move);
            int edgeColor = mode == 1 ? 0xFFFFFF : 0xEDE6DA;
            float width = (mode == 1 ? 1.1f : 2.6f) * scale;
            int len = p.pts.length / 2;
            for (int i = 0; i < len; i++) {
                if (p.edge != null && !p.edge[i]) continue;
                int j = (i + 1) % len;
                n += line(bb, m, q[i * 2], q[i * 2 + 1], q[j * 2], q[j * 2 + 1], width, ((int) (ea * 255) << 24) | edgeColor);
            }
        }
        if (n > 0) BufferRenderer.drawWithGlobalProgram(bb.end());
        else bb.endNullable();
        RenderSystem.setShaderTexture(0, 0);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    /** Объёмное меню: до окна - запоминаем фон и рисуем окно на прозрачный кадр. */
    public static void holoBegin(DrawContext ctx) {
        begin(ctx);
        LiquidGlass.prime(ctx); // стекло окна показывает мир, а не прозрачный кадр
        GL11.glClearColor(0, 0, 0, 0);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
    }

    /** Объёмное меню: снимок окна натягивается сеткой на плоскость в мире (см. {@link Holo}). */
    public static void holo(DrawContext ctx, float x, float y, float w, float h, float alpha) {
        ctx.draw();
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        blit(main, gui);
        blit(bg, main);
        main.beginWrite(false);
        Matrix4f m4 = ctx.getMatrices().peek().getPositionMatrix();
        float fw = main.textureWidth, fh = main.textureHeight;
        int nx = 28, ny = 18;
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, gui.getColorAttachment());
        BufferBuilder bb = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
        // снимок с прозрачным фоном уже «умножен» на альфу, поэтому и цвет вершины умножаем
        int a = Math.round(255 * Math.max(0, Math.min(1, alpha)));
        int c = (a << 24) | (a << 16) | (a << 8) | a;
        int n = 0;
        float[] pr = new float[32];
        for (int j = 0; j < ny; j++)
            for (int i = 0; i < nx; i++) {
                float x0 = x + w * i / nx, x1 = x + w * (i + 1) / nx, y0 = y + h * j / ny, y1 = y + h * (j + 1) / ny;
                // часть клетки за камерой обрезается, а не пропадает целиком
                float[] poly = Holo.clip(new float[]{x0, y0, x0, y1, x1, y1, x1, y0});
                if (poly == null) continue;
                int m = poly.length / 2;
                boolean ok = true;
                for (int q = 0; q < m && ok; q++) ok = Holo.project(poly[q * 2], poly[q * 2 + 1], pr, q * 2);
                if (!ok) continue;
                for (int q = 1; q + 1 < m; q++)
                    for (int v : new int[]{0, q, q + 1}) {
                        bb.vertex(m4, pr[v * 2], pr[v * 2 + 1], 0).texture(poly[v * 2] / fw, 1 - poly[v * 2 + 1] / fh).color(c);
                        n++;
                    }
            }
        if (n > 0) BufferRenderer.drawWithGlobalProgram(bb.end());
        else bb.endNullable();
        RenderSystem.setShaderTexture(0, 0);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    private static int line(BufferBuilder bb, Matrix4f m, float x0, float y0, float x1, float y1, float w, int c) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 0.01f) return 0;
        float nx = -dy / l * w / 2, ny = dx / l * w / 2;
        bb.vertex(m, x0 + nx, y0 + ny, 0).color(c);
        bb.vertex(m, x1 + nx, y1 + ny, 0).color(c);
        bb.vertex(m, x1 - nx, y1 - ny, 0).color(c);
        bb.vertex(m, x0 + nx, y0 + ny, 0).color(c);
        bb.vertex(m, x1 - nx, y1 - ny, 0).color(c);
        bb.vertex(m, x0 - nx, y0 - ny, 0).color(c);
        return 6;
    }

    /** Кусок: многоугольник (первая точка - центр веера) и его движение. */
    private static final class Piece {
        float[] pts;
        boolean[] edge; // какие стороны рисовать кромкой (null - все)
        float cx, cy, vx, vy, spin, flip, delay, gravity, pivotX, pivotY;
        boolean paper;

        float local(float t) {
            return Math.max(0, Math.min(1, (t - delay) / (1 - delay)));
        }

        float alpha(float t) {
            float k = local(t);
            float f = paper ? (k - 0.55f) / 0.45f : (k - 0.35f) / 0.65f;
            f = Math.max(0, Math.min(1, f));
            return 1 - f * f * (3 - 2 * f);
        }

        /** Стекло чуть светлеет, когда осколок поворачивается к свету. */
        int tint(float t) {
            if (paper) return 0xFFFFFF;
            return 0xFFFFFF;
        }

        float[] transform(float t) {
            float k = local(t);
            float[] out = new float[pts.length];
            if (paper) {
                float ang = spin * (float) Math.pow(k, 1.4);
                float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
                float tx = vx * k, ty = gravity * k * k;
                for (int i = 0; i < pts.length; i += 2) {
                    float x = pts[i] - pivotX, y = pts[i + 1] - pivotY;
                    out[i] = pivotX + x * cos - y * sin + tx;
                    out[i + 1] = pivotY + x * sin + y * cos + ty;
                }
                return out;
            }
            float ang = spin * k, cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
            float sx = (float) Math.cos(flip * k) * (1 - 0.25f * k); // поворот осколка «вглубь» - сжатие по одной оси
            float tx = vx * k, ty = vy * k + gravity * k * k;
            for (int i = 0; i < pts.length; i += 2) {
                float x = (pts[i] - cx) * sx, y = (pts[i + 1] - cy) * (1 - 0.25f * k);
                out[i] = cx + x * cos - y * sin + tx;
                out[i + 1] = cy + x * sin + y * cos + ty;
            }
            return out;
        }
    }

    // ---------- стекло ----------

    private static List<Piece> glass(float x, float y, float w, float h) {
        Random r = new Random(seed);
        List<Piece> out = new ArrayList<>();
        float ix = x + w * (0.4f + r.nextFloat() * 0.2f), iy = y + h * (0.38f + r.nextFloat() * 0.2f);
        float reach = (float) Math.hypot(w, h);
        int rays = 15;
        float[] radii = {0, 0.06f, 0.15f, 0.28f, 0.45f, 0.68f, 1.0f};
        float[] ang = new float[rays];
        for (int i = 0; i < rays; i++) ang[i] = (float) (Math.PI * 2 * (i + 0.5f * (r.nextFloat() - 0.5f)) / rays);
        // общие вершины сетки: трещины соединяются
        float[][] vx = new float[radii.length][rays], vy = new float[radii.length][rays];
        for (int j = 0; j < radii.length; j++)
            for (int i = 0; i < rays; i++) {
                float rr = radii[j] * reach * (j == 0 ? 0 : 0.85f + 0.3f * r.nextFloat());
                float a = ang[i] + (j == 0 ? 0 : (r.nextFloat() - 0.5f) * 0.18f);
                vx[j][i] = ix + (float) Math.cos(a) * rr;
                vy[j][i] = iy + (float) Math.sin(a) * rr;
            }
        for (int j = 0; j + 1 < radii.length; j++)
            for (int i = 0; i < rays; i++) {
                int i2 = (i + 1) % rays;
                float[] poly = j == 0
                        ? new float[]{ix, iy, vx[1][i], vy[1][i], vx[1][i2], vy[1][i2]}
                        : new float[]{vx[j][i], vy[j][i], vx[j][i2], vy[j][i2], vx[j + 1][i2], vy[j + 1][i2], vx[j + 1][i], vy[j + 1][i]};
                // крупные внешние ячейки делим ещё раз поперёк - осколки разного размера
                List<float[]> parts = new ArrayList<>();
                if (j >= 3 && r.nextFloat() < 0.7f) {
                    float s1 = 0.35f + r.nextFloat() * 0.3f, s2 = 0.35f + r.nextFloat() * 0.3f;
                    float ax = lerp(poly[0], poly[6], s1), ay = lerp(poly[1], poly[7], s1);
                    float bx = lerp(poly[2], poly[4], s2), by = lerp(poly[3], poly[5], s2);
                    parts.add(new float[]{poly[0], poly[1], poly[2], poly[3], bx, by, ax, ay});
                    parts.add(new float[]{ax, ay, bx, by, poly[4], poly[5], poly[6], poly[7]});
                } else parts.add(poly);
                for (float[] part : parts) {
                    float[] c = clip(part, x, y, x + w, y + h);
                    if (c.length < 6 || area(c) < 4) continue;
                    Piece p = new Piece();
                    float mx = 0, my = 0;
                    for (int k = 0; k < c.length; k += 2) { mx += c[k]; my += c[k + 1]; }
                    mx /= c.length / 2f;
                    my /= c.length / 2f;
                    // веер из центра: вставляем центр первой точкой
                    float[] fan = new float[c.length + 4];
                    fan[0] = mx;
                    fan[1] = my;
                    System.arraycopy(c, 0, fan, 2, c.length);
                    fan[fan.length - 2] = c[0];
                    fan[fan.length - 1] = c[1];
                    p.pts = fan;
                    p.edge = new boolean[fan.length / 2];
                    for (int k = 1; k + 1 < p.edge.length; k++) {
                        // стороны многоугольника, без спиц веера и без края самого окна - только трещины
                        float ax = fan[k * 2], ay = fan[k * 2 + 1], bx = fan[k * 2 + 2], by = fan[k * 2 + 3];
                        boolean border = Math.abs(ax - bx) < 0.5f && (Math.abs(ax - x) < 0.5f || Math.abs(ax - x - w) < 0.5f)
                                || Math.abs(ay - by) < 0.5f && (Math.abs(ay - y) < 0.5f || Math.abs(ay - y - h) < 0.5f);
                        p.edge[k] = !border;
                    }
                    p.cx = mx;
                    p.cy = my;
                    float dx = mx - ix, dy = my - iy, d = (float) Math.max(20, Math.hypot(dx, dy));
                    float push = (0.35f + r.nextFloat() * 0.5f) * reach * (0.55f + 0.45f * (1 - Math.min(1, d / reach)));
                    p.vx = dx / d * push;
                    p.vy = dy / d * push * 0.6f - reach * 0.12f * r.nextFloat();
                    p.gravity = h * (1.1f + r.nextFloat() * 0.6f);
                    p.spin = (r.nextFloat() - 0.5f) * 5f;
                    p.flip = (r.nextFloat() - 0.5f) * 6f;
                    p.delay = Math.min(0.35f, d / reach * 0.4f) * (0.7f + 0.3f * r.nextFloat()); // от точки удара наружу
                    out.add(p);
                }
            }
        return out;
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static float area(float[] p) {
        float s = 0;
        int n = p.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s += p[i * 2] * p[j * 2 + 1] - p[j * 2] * p[i * 2 + 1];
        }
        return Math.abs(s) / 2;
    }

    /** Отсечение многоугольника прямоугольником (Сазерленд-Ходжмен). */
    private static float[] clip(float[] poly, float x0, float y0, float x1, float y1) {
        float[] cur = poly;
        for (int side = 0; side < 4; side++) {
            List<Float> o = new ArrayList<>();
            int n = cur.length / 2;
            for (int i = 0; i < n; i++) {
                float ax = cur[i * 2], ay = cur[i * 2 + 1], bx = cur[((i + 1) % n) * 2], by = cur[((i + 1) % n) * 2 + 1];
                boolean ina = inside(side, ax, ay, x0, y0, x1, y1), inb = inside(side, bx, by, x0, y0, x1, y1);
                if (ina) { o.add(ax); o.add(ay); }
                if (ina != inb) {
                    float t;
                    if (side == 0) t = (x0 - ax) / (bx - ax);
                    else if (side == 1) t = (x1 - ax) / (bx - ax);
                    else if (side == 2) t = (y0 - ay) / (by - ay);
                    else t = (y1 - ay) / (by - ay);
                    o.add(ax + (bx - ax) * t);
                    o.add(ay + (by - ay) * t);
                }
            }
            cur = new float[o.size()];
            for (int i = 0; i < cur.length; i++) cur[i] = o.get(i);
            if (cur.length < 6) return cur;
        }
        return cur;
    }

    private static boolean inside(int side, float x, float y, float x0, float y0, float x1, float y1) {
        return switch (side) {
            case 0 -> x >= x0;
            case 1 -> x <= x1;
            case 2 -> y >= y0;
            default -> y <= y1;
        };
    }

    // ---------- бумага ----------

    private static List<Piece> paper(float x, float y, float w, float h) {
        Random r = new Random(seed);
        // рваная линия сверху вниз: крупные изгибы и мелкие зубчики
        List<float[]> tear = new ArrayList<>();
        float mid = x + w * (0.47f + r.nextFloat() * 0.06f), drift = 0;
        int steps = Math.max(24, (int) (h / 9));
        for (int i = 0; i <= steps; i++) {
            float ty = y + h * i / steps;
            drift += (r.nextFloat() - 0.5f) * w * 0.012f;
            drift *= 0.93f;
            float big = (float) Math.sin(i * 0.31 + seed % 7) * w * 0.018f;
            float tooth = (i % 2 == 0 ? 1 : -1) * w * (0.002f + r.nextFloat() * 0.005f);
            tear.add(new float[]{mid + drift * 6 + big + tooth, ty});
        }
        List<Piece> out = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            boolean left = side == 0;
            List<Float> pts = new ArrayList<>();
            float ex = left ? x : x + w;
            float fanX = left ? x + (mid - x) * 0.45f : mid + (x + w - mid) * 0.55f;
            pts.add(fanX);
            pts.add(y + h / 2);
            // обход: угол сверху, рваная кромка сверху вниз, угол снизу
            pts.add(ex);
            pts.add(y);
            for (float[] p : tear) { pts.add(p[0]); pts.add(p[1]); }
            pts.add(ex);
            pts.add(y + h);
            pts.add(ex);
            pts.add(y);
            Piece p = new Piece();
            p.paper = true;
            p.pts = new float[pts.size()];
            for (int i = 0; i < p.pts.length; i++) p.pts[i] = pts.get(i);
            p.edge = new boolean[p.pts.length / 2];
            for (int i = 2; i < 2 + tear.size() - 1; i++) p.edge[i] = true; // кромкой рисуется только разрыв
            p.pivotX = left ? x : x + w;
            p.pivotY = y + h;
            p.spin = (left ? -1 : 1) * (0.55f + r.nextFloat() * 0.15f);
            p.vx = (left ? -1 : 1) * w * 0.22f;
            p.gravity = h * 0.85f;
            p.delay = left ? 0 : 0.04f;
            out.add(p);
        }
        return out;
    }
}
