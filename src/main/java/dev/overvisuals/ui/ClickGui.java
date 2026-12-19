package dev.overvisuals.ui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

/** Меню Over Visuals: одно меню (Deck) и общие значки разделов. */
public final class ClickGui {
    private ClickGui() { }

    public static Screen menu() { return new DeckGui(); }

    static void icon(DrawContext ctx, String kind, float cx, float cy, float k, int ink, int fill) {
        icon(ctx, kind, cx, cy, k, ink, fill, 0f);
    }

    static void icon(DrawContext ctx, String kind, float cx, float cy, float k, int ink, int fill, float rot) {
        switch (kind) {
            case "player" -> {
                Draw.circle(ctx, cx, cy - 5 * k, 5.5f * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy + 2.5f * k, 19 * k, 9 * k, 4.5f * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy + 8.5f * k, 19 * k, 4 * k, 0, fill);
            }
            case "gear" -> {
                for (int i = 0; i < 8; i++) {
                    double a = rot + i * Math.PI / 4;
                    float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
                    Draw.line(ctx, cx + dx * 7 * k, cy + dy * 7 * k, cx + dx * 12.5f * k, cy + dy * 12.5f * k, 4.6f * k, ink);
                }
                Draw.circle(ctx, cx, cy, 9.5f * k, ink);
                Draw.circle(ctx, cx, cy, 4.2f * k, fill);
            }
            case "search" -> {
                Draw.circle(ctx, cx - 2 * k, cy - 2 * k, 9 * k, ink);
                Draw.circle(ctx, cx - 2 * k, cy - 2 * k, 6.2f * k, fill);
                Draw.line(ctx, cx + 4.5f * k, cy + 4.5f * k, cx + 11 * k, cy + 11 * k, 3.2f * k, ink);
            }
            case "eye" -> {
                int n = 14;
                for (int side = -1; side <= 1; side += 2)
                    for (int i = 0; i < n; i++) {
                        float a = -1 + 2f * i / n, b = -1 + 2f * (i + 1) / n;
                        Draw.line(ctx, cx + a * 12 * k, cy + side * (1 - a * a) * 7.5f * k,
                                cx + b * 12 * k, cy + side * (1 - b * b) * 7.5f * k, 2.2f * k, ink);
                    }
                Draw.circle(ctx, cx, cy, 4 * k, ink);
            }
            case "hud" -> {
                Draw.round(ctx, cx - 12 * k, cy - 9 * k, 24 * k, 16 * k, 3 * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy - 6.5f * k, 19 * k, 11 * k, 1.5f * k, fill);
                Draw.round(ctx, cx - 6 * k, cy - 4 * k, 7 * k, 2.4f * k, 1 * k, ink);
                Draw.round(ctx, cx - 6 * k, cy, 11 * k, 2.4f * k, 1 * k, ink);
                Draw.round(ctx, cx - 6 * k, cy + 9 * k, 12 * k, 2.6f * k, 1.3f * k, ink);
            }
            case "grid" -> {
                for (int i = 0; i < 4; i++) {
                    float qx = cx + (i % 2 == 0 ? -10.5f : 1.5f) * k, qy = cy + (i < 2 ? -10.5f : 1.5f) * k;
                    Draw.round(ctx, qx, qy, 9 * k, 9 * k, 2.5f * k, ink);
                }
            }
            case "shirt" -> {
                Draw.poly(ctx, new float[]{cx - 5 * k, cx - 12 * k, cx - 9 * k, cx - 7 * k, cx - 7 * k, cx + 7 * k, cx + 7 * k, cx + 9 * k, cx + 12 * k, cx + 5 * k},
                        new float[]{cy - 10 * k, cy - 6 * k, cy, cy - 2 * k, cy + 10 * k, cy + 10 * k, cy - 2 * k, cy, cy - 6 * k, cy - 10 * k}, ink);
                Draw.circle(ctx, cx, cy - 10 * k, 3.2f * k, fill);
            }
            case "folder" -> {
                Draw.round(ctx, cx - 12 * k, cy - 9 * k, 10 * k, 6 * k, 2 * k, ink);
                Draw.round(ctx, cx - 12 * k, cy - 6 * k, 24 * k, 16 * k, 3 * k, ink);
                Draw.round(ctx, cx - 9.5f * k, cy - 2.5f * k, 19 * k, 10 * k, 1.5f * k, fill);
            }
            default -> { // ползунки
                float[] pos = {-4, 5, -1};
                for (int i = 0; i < 3; i++) {
                    float ly = cy + (i - 1) * 7.5f * k;
                    Draw.round(ctx, cx - 12 * k, ly - 1.2f * k, 24 * k, 2.4f * k, 1.2f * k, ink);
                    Draw.circle(ctx, cx + pos[i] * k, ly, 3.6f * k, ink);
                    Draw.circle(ctx, cx + pos[i] * k, ly, 1.8f * k, fill);
                }
            }
        }
    }

}
