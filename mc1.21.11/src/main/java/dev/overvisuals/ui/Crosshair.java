package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;

/** Custom Crosshair: свой прицел вместо обычного. Размеры заданы в пикселях экрана 1080p, края всегда по целым пикселям. */
public final class Crosshair {
    private Crosshair() { }

    private static final int CROSS = 0, TEE = 1, DOT = 2, CIRCLE = 3, CORNERS = 4, X = 5, CHEVRON = 6;
    private static float spread, aim;
    private static long last;

    /** true - прицел нарисован, обычный не нужен. */
    public static boolean render(DrawContext ctx) {
        Module m = Modules.CROSSHAIR;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.enabled || mc.player == null || mc.player.isSpectator() || !mc.options.getPerspective().isFirstPerson()
                || mc.inGameHud.getDebugHud().shouldShowDebugHud()) return false;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float cool = mc.player.getAttackCooldownProgress(dev.overvisuals.Compat.tickDelta());
        float want = 0;
        if (m.on("dynamic")) {
            var v = mc.player.getVelocity();
            want = (float) Math.min(1, Math.sqrt(v.x * v.x + v.z * v.z) * 3) * 0.6f + (mc.player.isOnGround() ? 0 : 0.5f) + (1 - cool) * 0.6f;
        }
        spread += (want - spread) * (1 - (float) Math.exp(-dt * 14));
        boolean on = m.on("target") && mc.targetedEntity instanceof LivingEntity e && e.isAlive();
        aim += ((on ? 1 : 0) - aim) * (1 - (float) Math.exp(-dt * 18));
        int w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight();
        Draw.begin(ctx);
        try {
            draw(ctx, m, w / 2, h / 2, h / 1080f, spread, Draw.lerpColor(m.color(), m.color("ctarget"), aim));
            if (m.on("cooldown") && cool < 1) {
                float k = Math.max(0.6f, h / 1080f), bw = Math.round(26 * k), bh = Math.max(2, Math.round(3 * k));
                float x = w / 2 - Math.round(bw / 2), y = h / 2 + Math.round((reach(m) + 12 + spread * 10) * k);
                Draw.round(ctx, x - 1, y - 1, bw + 2, bh + 2, (bh + 2) / 2f, 0x80000000);
                if (bw * cool >= 1) Draw.round(ctx, x, y, bw * cool, bh, bh / 2f, m.color());
            }
        } finally {
            Draw.end(ctx);
        }
        return true;
    }

    /** Предпросмотр в меню: прицел в покое, в настоящем размере. */
    static void preview(DrawContext ctx, float cx, float cy) {
        draw(ctx, Modules.CROSSHAIR, Math.round(cx), Math.round(cy), MinecraftClient.getInstance().getWindow().getFramebufferHeight() / 1080f, 0, Modules.CROSSHAIR.color());
    }

    /** Насколько прицел уходит от центра (для полоски отката). */
    private static float reach(Module m) {
        return m.i("shape") == DOT ? m.f("thick") : m.f("gap") + m.f("size");
    }

    private static void draw(DrawContext ctx, Module m, int cx, int cy, float k, float spread, int color) {
        color = Draw.alpha(color, m.f("alpha") / 100f);
        int o = m.on("outline") ? Math.max(1, Math.round(k)) : 0;
        if (o > 0) shape(ctx, m, cx, cy, k, spread, o, Draw.alpha(0xFF000000, 0.75f * m.f("alpha") / 100f));
        shape(ctx, m, cx, cy, k, spread, 0, color);
    }

    private static void shape(DrawContext ctx, Module m, int cx, int cy, float k, float spread, int o, int c) {
        int t = Math.max(1, Math.round(m.f("thick") * k)), len = Math.max(1, Math.round(m.f("size") * k));
        int gap = Math.round((m.f("gap") + spread * 10) * k), a = t / 2, b = t - a; // линия толщиной t занимает [-a; b)
        switch (m.i("shape")) {
            case CROSS, TEE -> {
                box(ctx, cx - a - gap - len, cy - a, len, t, o, c);
                box(ctx, cx + b + gap, cy - a, len, t, o, c);
                box(ctx, cx - a, cy + b + gap, t, len, o, c);
                if (m.i("shape") == CROSS) box(ctx, cx - a, cy - a - gap - len, t, len, o, c);
            }
            case CIRCLE -> Draw.arc(ctx, cx, cy, gap + len, t + o * 2, 0, Math.PI * 2, c);
            case CORNERS -> {
                int r = gap + len, l = Math.max(t, Math.round(len * 0.8f));
                for (int sx = -1; sx <= 1; sx += 2)
                    for (int sy = -1; sy <= 1; sy += 2) {
                        // уголок одним многоугольником не нарисовать: горизонталь целиком, вертикаль - без общего угла
                        box(ctx, sx < 0 ? cx - r : cx + r - l, sy < 0 ? cy - r : cy + r - t, l, t, o, c);
                        if (l > t) {
                            int y = sy < 0 ? cy - r + t + o : cy + r - l - o, h = l - t;
                            quad(ctx, (sx < 0 ? cx - r : cx + r - t) - o, y, t + o * 2, h, c);
                        }
                    }
            }
            case X -> {
                float in = gap * 0.71f + t * 0.5f, out = in + len * 0.71f, e = o * 0.71f;
                for (int sx = -1; sx <= 1; sx += 2)
                    for (int sy = -1; sy <= 1; sy += 2)
                        Draw.line(ctx, cx + sx * (in - e), cy + sy * (in - e), cx + sx * (out + e), cy + sy * (out + e), t + o * 2, c);
            }
            case CHEVRON -> {
                float y = cy + gap, d = len;
                float[] px = {cx - d, cx, cx + d}, py = {y + d, y, y + d};
                float w = t + o * 2;
                Draw.line(ctx, px[0], py[0], px[1], py[1], w, c);
                Draw.line(ctx, px[1], py[1], px[2], py[2], w, c);
            }
            default -> { }
        }
        if (m.i("shape") == DOT || m.on("dot")) {
            int d = m.i("shape") == DOT ? Math.max(2, t * 2) : Math.max(t, Math.round(2 * k)), s = d / 2;
            if (m.i("shape") == DOT || m.i("shape") == CIRCLE) Draw.circle(ctx, cx, cy, d / 2f + o, c);
            else box(ctx, cx - s, cy - s, d, d, o, c);
        }
    }

    private static void box(DrawContext ctx, int x, int y, int w, int h, int o, int c) { quad(ctx, x - o, y - o, w + o * 2, h + o * 2, c); }

    private static void quad(DrawContext ctx, int x, int y, int w, int h, int c) {
        if (w > 0 && h > 0) Draw.quads(ctx, new float[]{x, y, x, y + h, x + w, y + h, x + w, y}, new int[]{c, c, c, c}, 1);
    }
}
