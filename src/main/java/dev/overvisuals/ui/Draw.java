package dev.overvisuals.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/**
 * Сглаженная 2D-графика. Все координаты — в реальных пикселях экрана:
 * вызовите begin(), и "Масштаб интерфейса" игры перестаёт влиять на размер.
 */
public final class Draw {
    public static void begin(DrawContext ctx) {
        float inv = (float) (1.0 / MinecraftClient.getInstance().getWindow().getScaleFactor());
        ctx.getMatrices().push();
        ctx.getMatrices().scale(inv, inv, 1f);
    }

    public static void end(DrawContext ctx) {
        ctx.getMatrices().pop();
    }

    /** Общая прозрачность всего, что рисует Draw (для анимации появления меню). */
    public static float fade = 1f;

    private static int fade(int color) {
        if (fade >= 1f) return color;
        int a = (int) (((color >>> 24) & 0xFF) * Math.max(0f, fade));
        return (a << 24) | (color & 0xFFFFFF);
    }

    public static int alpha(int color, float a) {
        int al = (int) (((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (color & 0xFFFFFF);
    }

    /** Четырёхугольник с цветом на каждую вершину; порядок обхода исправляется сам. */
    /** То же без временных массивов (вызывается тысячи раз за кадр). */
    private static void quad4(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                              int c0, int c1, int c2, int c3) {
        float area = x0 * y1 - x1 * y0 + x1 * y2 - x2 * y1 + x2 * y3 - x3 * y2 + x3 * y0 - x0 * y3;
        c0 = fade(c0); c1 = fade(c1); c2 = fade(c2); c3 = fade(c3);
        if (area > 0) {
            vc.vertex(m, x3, y3, 0f).color(c3); vc.vertex(m, x2, y2, 0f).color(c2);
            vc.vertex(m, x1, y1, 0f).color(c1); vc.vertex(m, x0, y0, 0f).color(c0);
        } else {
            vc.vertex(m, x0, y0, 0f).color(c0); vc.vertex(m, x1, y1, 0f).color(c1);
            vc.vertex(m, x2, y2, 0f).color(c2); vc.vertex(m, x3, y3, 0f).color(c3);
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float[] x, float[] y, int[] c) {
        float area = 0;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            area += x[i] * y[j] - x[j] * y[i];
        }
        for (int k = 0; k < 4; k++) {
            int i = area > 0 ? 3 - k : k;
            vc.vertex(m, x[i], y[i], 0f).color(fade(c[i]));
        }
    }

    /** Выпуклый многоугольник с мягким краем в 1 пиксель. */
    private static void convex(DrawContext ctx, float[] px, float[] py, int color) {
        int n = px.length;
        float cx = 0, cy = 0;
        for (int i = 0; i < n; i++) {
            cx += px[i] / n;
            cy += py[i] / n;
        }
        float fx = cx, fy = cy;
        int clear = color & 0xFFFFFF;
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGui());
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            // заливка веером: один четырёхугольник закрывает два соседних треугольника (многоугольник выпуклый)
            for (int i = 0; i < n; i += 2) {
                int j = (i + 1) % n, k = (i + 2) % n;
                quad4(vc, m, fx, fy, px[i], py[i], px[j], py[j], px[k], py[k], color, color, color, color);
            }
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ax = px[i] - fx, ay = py[i] - fy, al = (float) Math.max(0.001, Math.sqrt(ax * ax + ay * ay));
                float bx = px[j] - fx, by = py[j] - fy, bl = (float) Math.max(0.001, Math.sqrt(bx * bx + by * by));
                quad4(vc, m, px[i], py[i], px[i] + ax / al, py[i] + ay / al, px[j] + bx / bl, py[j] + by / bl, px[j], py[j],
                        color, clear, clear, color);
            }
        });
    }

    /** Дуга-кольцо: от угла start (радианы, 0 - вправо, по часовой) на sweep, толщина width. */
    public static void arc(DrawContext ctx, float cx, float cy, float r, float width, double start, double sweep, int color) {
        if (Math.abs(sweep) < 1e-3) return;
        int seg = Math.max(4, (int) (Math.abs(sweep) / (Math.PI * 2) * 96));
        float ri = r - width / 2, ro = r + width / 2;
        int clear = color & 0xFFFFFF;
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGui());
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            for (int i = 0; i < seg; i++) {
                double a = start + sweep * i / seg, b = start + sweep * (i + 1) / seg;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
                quad(vc, m, new float[]{cx + ca * ri, cx + ca * ro, cx + cb * ro, cx + cb * ri},
                        new float[]{cy + sa * ri, cy + sa * ro, cy + sb * ro, cy + sb * ri}, new int[]{color, color, color, color});
                // мягкие края в 1 пиксель
                quad(vc, m, new float[]{cx + ca * ro, cx + ca * (ro + 1), cx + cb * (ro + 1), cx + cb * ro},
                        new float[]{cy + sa * ro, cy + sa * (ro + 1), cy + sb * (ro + 1), cy + sb * ro}, new int[]{color, clear, clear, color});
                quad(vc, m, new float[]{cx + ca * (ri - 1), cx + ca * ri, cx + cb * ri, cx + cb * (ri - 1)},
                        new float[]{cy + sa * (ri - 1), cy + sa * ri, cy + sb * ri, cy + sb * (ri - 1)}, new int[]{clear, color, color, clear});
            }
        });
        // скруглённые концы
        circle(ctx, cx + (float) Math.cos(start) * r, cy + (float) Math.sin(start) * r, width / 2, color);
        circle(ctx, cx + (float) Math.cos(start + sweep) * r, cy + (float) Math.sin(start + sweep) * r, width / 2, color);
    }

    /** Сегментов на четверть скругления: мелким углам хватает меньше вершин (их рисуются тысячи за кадр). */
    private static int segments(float r) { return Math.max(2, Math.min(8, (int) Math.ceil(r / 2.2f))); }

    /** Готовые синусы/косинусы четырёх углов для 2..8 сегментов (углы -90, 0, 90, 180 градусов). */
    private static final float[][] COS = new float[9][], SIN = new float[9][];
    static {
        float[] start = {-90, 0, 90, 180};
        for (int seg = 2; seg <= 8; seg++) {
            COS[seg] = new float[4 * (seg + 1)];
            SIN[seg] = new float[4 * (seg + 1)];
            int k = 0;
            for (float st : start)
                for (int i = 0; i <= seg; i++, k++) {
                    double a = Math.toRadians(st + 90.0 * i / seg);
                    COS[seg][k] = (float) Math.cos(a);
                    SIN[seg][k] = (float) Math.sin(a);
                }
        }
    }

    public static void round(DrawContext ctx, float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0.5f, Math.min(r, Math.min(w, h) / 2f));
        int seg = segments(r);
        float[] tc = COS[seg], ts = SIN[seg];
        float[] px = new float[tc.length], py = new float[tc.length];
        float[] cxs = {x + w - r, x + w - r, x + r, x + r}, cys = {y + r, y + h - r, y + h - r, y + r};
        for (int k = 0; k < tc.length; k++) {
            int c = k / (seg + 1);
            px[k] = cxs[c] + tc[k] * r;
            py[k] = cys[c] + ts[k] * r;
        }
        convex(ctx, px, py, color);
    }

    public static void circle(DrawContext ctx, float cx, float cy, float r, int color) {
        round(ctx, cx - r, cy - r, r * 2, r * 2, r, color);
    }

    public static void line(DrawContext ctx, float x1, float y1, float x2, float y2, float width, int color) {
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.max(0.001, Math.hypot(dx, dy));
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        convex(ctx, new float[]{x1 + nx, x2 + nx, x2 - nx, x1 - nx}, new float[]{y1 + ny, y2 + ny, y2 - ny, y1 - ny}, color);
    }

    /** Круглая иконка с лицом скина (лицо + слой шапки). */
    public static void face(DrawContext ctx, Identifier skin, float cx, float cy, float r) {
        faceLayer(ctx, skin, cx, cy, r, 8);
        faceLayer(ctx, skin, cx, cy, r, 40);
    }

    private static void faceLayer(DrawContext ctx, Identifier skin, float cx, float cy, float r, int u) {
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGuiTextured(skin));
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            int seg = 48;
            for (int i = 0; i < seg; i++) {
                double a = Math.PI * 2 * i / seg, b = Math.PI * 2 * (i + 1) / seg;
                // против часовой стрелки на экране (ось Y направлена вниз)
                faceVertex(vc, m, cx, cy, r, 0, 0, u);
                faceVertex(vc, m, cx, cy, r, (float) Math.cos(b), (float) Math.sin(b), u);
                faceVertex(vc, m, cx, cy, r, (float) Math.cos(a), (float) Math.sin(a), u);
                faceVertex(vc, m, cx, cy, r, 0, 0, u);
            }
        });
    }

    private static void faceVertex(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, float dx, float dy, int u) {
        vc.vertex(m, cx + dx * r, cy + dy * r, 0f)
                .texture((u + 4 + dx * 4) / 64f, (12 + dy * 4) / 64f)
                .color(fade(0xFFFFFFFF));
    }

    public static void text(DrawContext ctx, Fonts.Atlas font, String raw, float x, float y, int color) {
        final String s = dev.overvisuals.visual.PlayerUtils.protect(dev.overvisuals.core.Lang.shown(raw));
        int sx = Math.round(x), sy = Math.round(y);
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGuiTextured(font.id));
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            int cx = sx;
            for (int i = 0; i < s.length(); i++) {
                Fonts.Glyph g = font.glyph(s.charAt(i));
                float y1 = sy + font.lineHeight, x1 = cx + g.width;
                vc.vertex(m, cx, sy, 0f).texture(g.u0, g.v0).color(fade(color));
                vc.vertex(m, cx, y1, 0f).texture(g.u0, g.v1).color(fade(color));
                vc.vertex(m, x1, y1, 0f).texture(g.u1, g.v1).color(fade(color));
                vc.vertex(m, x1, sy, 0f).texture(g.u1, g.v0).color(fade(color));
                cx += g.advance;
            }
        });
    }

    /** Любой выпуклый многоугольник (например грань кубика на иконке). */
    public static void poly(DrawContext ctx, float[] xs, float[] ys, int color) {
        convex(ctx, xs, ys, color);
    }

    /** Много четырёхугольников одной пачкой: по 8 координат и 4 цвета на каждый. */
    public static void quads(DrawContext ctx, float[] v, int[] c, int n) {
        if (n == 0) return;
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGui());
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            for (int i = 0; i < n; i++) {
                int a = i * 8, b = i * 4;
                quad4(vc, m, v[a], v[a + 1], v[a + 2], v[a + 3], v[a + 4], v[a + 5], v[a + 6], v[a + 7], c[b], c[b + 1], c[b + 2], c[b + 3]);
            }
        });
    }

    /** Скруглённый прямоугольник с вертикальным градиентом сверху вниз. */
    public static void gradient(DrawContext ctx, float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        float[][] pts = roundPoints(x, y, w, h, r);
        float[] px = pts[0], py = pts[1];
        int n = px.length;
        float fx = x + w / 2, fy = y + h / 2;
        int mid = lerpColor(top, bottom, 0.5f);
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGui());
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                int ci = lerpColor(top, bottom, (py[i] - y) / h), cj = lerpColor(top, bottom, (py[j] - y) / h);
                quad(vc, m, new float[]{fx, px[i], px[j], fx}, new float[]{fy, py[i], py[j], fy}, new int[]{mid, ci, cj, mid});
                float ax = px[i] - fx, ay = py[i] - fy, al = (float) Math.max(0.001, Math.hypot(ax, ay));
                float bx = px[j] - fx, by = py[j] - fy, bl = (float) Math.max(0.001, Math.hypot(bx, by));
                quad(vc, m, new float[]{px[i], px[i] + ax / al, px[j] + bx / bl, px[j]},
                        new float[]{py[i], py[i] + ay / al, py[j] + by / bl, py[j]},
                        new int[]{ci, ci & 0xFFFFFF, cj & 0xFFFFFF, cj});
            }
        });
    }

    /** Скруглённая рамка толщиной width с вертикальным градиентом цвета (сверху top, снизу bottom). */
    public static void outline(DrawContext ctx, float x, float y, float w, float h, float r, float width, int top, int bottom) {
        if (w <= 0 || h <= 0 || width <= 0) return;
        int seg = segments(Math.max(0.5f, Math.min(r, Math.min(w, h) / 2f)));
        float[][] o = roundPoints(x, y, w, h, r, seg);
        float[][] i = roundPoints(x + width, y + width, w - 2 * width, h - 2 * width, Math.max(0.5f, r - width), seg);
        int n = o[0].length;
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGui());
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            for (int k = 0; k < n; k++) {
                int j = (k + 1) % n;
                int ck = lerpColor(top, bottom, (o[1][k] - y) / h), cj = lerpColor(top, bottom, (o[1][j] - y) / h);
                quad(vc, m, new float[]{o[0][k], o[0][j], i[0][j], i[0][k]}, new float[]{o[1][k], o[1][j], i[1][j], i[1][k]},
                        new int[]{ck, cj, cj, ck});
            }
        });
    }

    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 255, cb = (b >>> sh) & 255;
            r |= Math.round(ca + (cb - ca) * t) << sh;
        }
        return r;
    }

    private static float[][] roundPoints(float x, float y, float w, float h, float r) { return roundPoints(x, y, w, h, r, 0); }

    /** seg > 0 - заданное число сегментов (обводке нужно одинаковое число точек снаружи и внутри). */
    private static float[][] roundPoints(float x, float y, float w, float h, float r, int segFixed) {
        r = Math.max(0.5f, Math.min(r, Math.min(w, h) / 2f));
        int seg = segFixed > 0 ? segFixed : segments(r);
        float[] tc = COS[seg], ts = SIN[seg];
        float[] px = new float[tc.length], py = new float[tc.length];
        float[] cxs = {x + w - r, x + w - r, x + r, x + r}, cys = {y + r, y + h - r, y + h - r, y + r};
        for (int k = 0; k < tc.length; k++) {
            int c = k / (seg + 1);
            px[k] = cxs[c] + tc[k] * r;
            py[k] = cys[c] + ts[k] * r;
        }
        return new float[][]{px, py};
    }

    /** Отображение экранной точки в координаты текстуры (для картинок "на весь экран"). */
    public interface UV { float[] at(float x, float y); }

    /** Картинка в скруглённой рамке; uv задаёт, какая часть текстуры попадает в каждую точку экрана. */
    public static void image(DrawContext ctx, Identifier tex, float x, float y, float w, float h, float r, UV uv, int color) {
        if (w <= 0 || h <= 0) return;
        float[][] pts = r <= 0 ? new float[][]{{x, x + w, x + w, x}, {y, y, y + h, y + h}} : roundPoints(x, y, w, h, r);
        float[] px = pts[0], py = pts[1];
        int n = px.length;
        float fx = x + w / 2, fy = y + h / 2;
        float[] fc = uv.at(fx, fy);
        int c = fade(color);
        ctx.draw(provider -> {
            VertexConsumer vc = provider.getBuffer(RenderLayer.getGuiTextured(tex));
            Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float[] a = uv.at(px[i], py[i]), b = uv.at(px[j], py[j]);
                // против часовой стрелки на экране, как у face()
                vc.vertex(m, fx, fy, 0f).texture(fc[0], fc[1]).color(c);
                vc.vertex(m, px[j], py[j], 0f).texture(b[0], b[1]).color(c);
                vc.vertex(m, px[i], py[i], 0f).texture(a[0], a[1]).color(c);
                vc.vertex(m, fx, fy, 0f).texture(fc[0], fc[1]).color(c);
            }
        });
    }
}
