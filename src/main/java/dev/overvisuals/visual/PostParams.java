package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;

/** Значения эффектов «Шейдеров» (пресет или свои ползунки) и положение солнца на экране. */
public final class PostParams {
    private PostParams() { }

    //                                   bloom rays  ao    dof   vib   contr sharp vig   chroma grain warm
    private static final float[][] PRESETS = {
            {0.35f, 0.45f, 0.50f, 0.00f, 0.20f, 0.08f, 0.25f, 0.25f, 0.00f, 0.00f, 0.10f}, // Мягкий
            {0.75f, 0.90f, 0.85f, 0.00f, 0.35f, 0.15f, 0.40f, 0.35f, 0.00f, 0.00f, 0.15f}, // Ультра
            {0.50f, 0.70f, 0.60f, 0.80f, 0.10f, 0.20f, 0.20f, 0.60f, 0.35f, 0.35f, 0.25f}}; // Кино
    private static final String[] KEYS = {"bloom", "rays", "ao", "dof", "vibrance", "contrast", "sharp", "vignette", "chroma", "grain", "warm"};

    public static float[] values() {
        Module m = Modules.SHADERS;
        int p = m.i("preset");
        if (p < PRESETS.length) return PRESETS[p];
        float[] v = new float[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) v[i] = m.f(KEYS[i]) / 100f;
        return v;
    }

    /** {x, y (0..1, низ = 0), сила 0..1, 1 - луна}. */
    public static float[] sun(MinecraftClient mc) {
        float[] out = {0.5f, 0.5f, 0f, 0f};
        if (mc.world == null || !mc.world.getDimension().hasSkyLight()) return out;
        float delta = dev.overvisuals.Compat.tickDelta();
        double tod = (mc.world.getTimeOfDay() % 24000 + delta) / 24000.0 - 0.25; // как угол неба в игре
        tod = tod - Math.floor(tod);
        double a = (tod * 2 + (0.5 - Math.cos(tod * Math.PI) / 2)) / 3 * Math.PI * 2;
        double sx = -Math.sin(a), sy = Math.cos(a);
        boolean moon = sy < 0;
        if (moon) {
            sx = -sx;
            sy = -sy;
        }
        dev.overvisuals.ui.Proj.begin(mc);
        float[] p = dev.overvisuals.ui.Proj.dir(mc, sx * 100, sy * 100, 0);
        if (p == null) return out;
        int w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight();
        out[0] = p[0] / w;
        out[1] = 1f - p[1] / h;
        float edge = (float) Math.max(Math.abs(out[0] - 0.5), Math.abs(out[1] - 0.5));
        float vis = Math.max(0, Math.min(1, (1.1f - edge) / 0.5f));
        float horizon = (float) Math.max(0, Math.min(1, sy * 4));
        float rain = 1 - mc.world.getRainGradient(delta);
        out[2] = vis * horizon * rain * (moon ? 0.45f : 1f);
        out[3] = moon ? 1 : 0;
        return out;
    }

    public static float far(MinecraftClient mc) {
        return Math.max(64, mc.options.getClampedViewDistance() * 16 * 4f);
    }
}
