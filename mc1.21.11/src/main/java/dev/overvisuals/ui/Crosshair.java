package dev.overvisuals.ui;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Custom Crosshair: свой прицел вместо ванильного (и указатель объёмного меню). */
public final class Crosshair {
    private Crosshair() { }

    private static float spread;
    private static long last = System.nanoTime();

    /** Вместо ванильного прицела. false - пусть рисует ваниль. */
    public static boolean render(DrawContext ctx) {
        Module m = Modules.CROSSHAIR;
        if (!m.enabled) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.currentScreen != null) return true;
        if (!mc.options.getPerspective().isFirstPerson() || mc.player.isSpectator()) return true;
        if (mc.inGameHud.getDebugHud().shouldShowDebugHud()) return false;
        float gs = (float) mc.getWindow().getScaleFactor();
        Draw.begin(ctx);
        draw(ctx, mc.getWindow().getFramebufferWidth() / 2f, mc.getWindow().getFramebufferHeight() / 2f, gs, 1f, true);
        Draw.end(ctx);
        return true;
    }

    /**
     * Рисует прицел с центром (cx, cy) в пикселях Draw. u - размер одного «пикселя интерфейса».
     * live - учитывать движение, удар и цель (для меню - нет).
     */
    public static void draw(DrawContext ctx, float cx, float cy, float u, float alpha, boolean live) {
        Module m = Modules.CROSSHAIR;
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float cool = 1f;
        boolean onTarget = false;
        float want = 0;
        if (live && mc.player != null) {
            cool = mc.player.getAttackCooldownProgress(0);
            onTarget = mc.targetedEntity != null;
            if (m.on("dynamic")) {
                var v = mc.player.getVelocity();
                float sp = (float) Math.sqrt(v.x * v.x + v.z * v.z);
                want = Math.min(1f, sp * 5f) * 4f + (1 - cool) * 3f + (mc.player.isOnGround() ? 0 : 2f);
            }
        }
        spread += (want - spread) * Math.min(1f, dt * 14);
        int color = onTarget && m.on("target") ? 0xFFFF4A4A : m.color();
        color = Draw.alpha(color, alpha);
        int out = Draw.alpha(0xC0000000, alpha);
        boolean outline = m.on("outline");
        int style = m.i("style");
        float len = m.f("len") * u, gap = (m.f("gap") + spread) * u, t = m.f("thick") * u, o = Math.max(1f, u * 0.6f);

        // обводка снизу, потом цвет
        for (int pass = outline ? 0 : 1; pass < 2; pass++) {
            boolean back = pass == 0;
            int c = back ? out : color;
            float e = back ? o : 0;
            switch (style) {
                case 0, 1 -> { // крест (+ точка)
                    bar(ctx, cx - t / 2 - e, cy - gap - len - e, t + 2 * e, len + 2 * e, c);
                    bar(ctx, cx - t / 2 - e, cy + gap - e, t + 2 * e, len + 2 * e, c);
                    bar(ctx, cx - gap - len - e, cy - t / 2 - e, len + 2 * e, t + 2 * e, c);
                    bar(ctx, cx + gap - e, cy - t / 2 - e, len + 2 * e, t + 2 * e, c);
                    if (style == 1) bar(ctx, cx - t / 2 - e, cy - t / 2 - e, t + 2 * e, t + 2 * e, c);
                }
                case 2 -> { // точка
                    float r = Math.max(t, 1.2f * u);
                    Draw.circle(ctx, cx, cy, r + e, c);
                }
                case 3, 4 -> { // круг (+ точка)
                    float r = gap + len / 2;
                    Draw.arc(ctx, cx, cy, r, t + 2 * e, 0, Math.PI * 2, c);
                    if (style == 4) Draw.circle(ctx, cx, cy, Math.max(t, 1.2f * u) + e, c);
                }
                case 5 -> { // уголки
                    float a = gap + len * 0.4f, l = len * 0.7f;
                    for (int sx = -1; sx <= 1; sx += 2)
                        for (int sy = -1; sy <= 1; sy += 2) {
                            float x = cx + sx * a, y = cy + sy * a;
                            float hx = sx < 0 ? x - e : x - l - e, vy = sy < 0 ? y - e : y - l - e;
                            bar(ctx, hx, y - t / 2 - e + (sy < 0 ? t / 2 : -t / 2), l + 2 * e, t + 2 * e, c);
                            bar(ctx, x - t / 2 - e + (sx < 0 ? t / 2 : -t / 2), vy, t + 2 * e, l + 2 * e, c);
                        }
                }
                default -> { }
            }
        }
        // индикатор удара: дуга, которая заполняется, пока восстанавливается удар
        if (live && m.on("cooldown") && cool < 0.999f) {
            float r = gap + len + 4 * u;
            Draw.arc(ctx, cx, cy, r, 1.6f * u, -Math.PI / 2, Math.PI * 2, Draw.alpha(0x50000000, alpha));
            Draw.arc(ctx, cx, cy, r, 1.6f * u, -Math.PI / 2, Math.PI * 2 * cool, color);
        }
    }

    private static void bar(DrawContext ctx, float x, float y, float w, float h, int c) {
        Draw.round(ctx, x, y, w, h, Math.min(w, h) * 0.3f, c);
    }
}
