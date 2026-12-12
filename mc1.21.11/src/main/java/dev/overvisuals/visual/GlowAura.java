package dev.overvisuals.visual;

/** На 1.21.11 свечение (GlowAura) пока не работает: другой GPU-конвейер. Методы оставлены пустыми. */
public final class GlowAura {
    private GlowAura() { }
    public static boolean capturing;
    public static boolean handReady;
    public static boolean handOn() { return false; }
    public static void begin() { }
    public static void end() { }
    public static void afterHand() { }
    public static void target(net.minecraft.entity.LivingEntity t, float delta, int color, float size) { }
}
