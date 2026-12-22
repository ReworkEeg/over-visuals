package dev.overvisuals.ui;

import dev.overvisuals.core.Lang;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Экран загрузки: знак, название, тонкая полоса и что сейчас грузится. */
public final class LoadScreen {
    private LoadScreen() { }

    public static final int BG = 0xFF0B0B0F;
    private static float shown;
    private static long last;
    private static boolean broken;

    public static void render(DrawContext ctx, float alpha, float progress, String label) {
        if (broken || alpha <= 0.004f) return;
        float old = Draw.fade;
        try {
            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - last) / 1e9f);
            last = now;
            if (progress < shown - 0.5f) shown = 0; // новая загрузка
            shown += (Math.max(shown, progress) - shown) * Math.min(1, dt * 9);
            if (progress >= 0.999f && shown > 0.985f) shown = 1;
            MinecraftClient mc = MinecraftClient.getInstance();
            float w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight(), s = Math.max(0.75f, h / 720f);
            float cx = w / 2, cy = h * 0.44f, t = (now / 1_000_000L % 1_000_000L) / 1000f;
            Draw.begin(ctx);
            Draw.fade = alpha;
            // мягкий свет за знаком
            for (int i = 7; i >= 1; i--) Draw.circle(ctx, cx, cy, (34 + i * 17) * s, Draw.alpha(0xFFFFFFFF, 0.007f + 0.003f * (float) Math.sin(t * 1.6f)));
            Draw.arc(ctx, cx, cy, 46 * s, 2 * s, 0, Math.PI * 2, 0x14FFFFFF);
            Draw.arc(ctx, cx, cy, 46 * s, 2 * s, t * 2.6, 1.1 + 0.5 * Math.sin(t * 1.9), 0xFFF2F2F5);
            OverUi.icon(ctx, "logo", cx, cy, 20 * s, 0xFFF2F2F5, BG);
            Fonts.Atlas big = Fonts.get(Math.round(24 * s)), small = Fonts.get(Math.round(12 * s));
            String name = "Over Visuals", l = Lang.t(label), pc = Math.round(shown * 100) + "%";
            Draw.text(ctx, big, name, cx - big.width(name) / 2f, cy + 70 * s, 0xFFF2F2F5);
            float bw = 260 * s, by = cy + 122 * s;
            Draw.round(ctx, cx - bw / 2, by, bw, 3 * s, 1.5f * s, 0x1CFFFFFF);
            Draw.round(ctx, cx - bw / 2, by, Math.max(3 * s, bw * shown), 3 * s, 1.5f * s, 0xFFF2F2F5);
            Draw.text(ctx, small, l, cx - bw / 2, by + 11 * s, 0x90F2F2F5);
            Draw.text(ctx, small, pc, cx + bw / 2 - small.width(pc), by + 11 * s, 0x90F2F2F5);
            Draw.end(ctx);
        } catch (Throwable e) {
            broken = true; // загрузка игры важнее картинки
            System.err.println("[Over Visuals] Экран загрузки: " + e);
        } finally {
            Draw.fade = old;
        }
    }
}
