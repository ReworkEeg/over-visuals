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

    private static final float[] ZERO = new float[11];

    /** Эффекты «Шейдеров» или нули, если включён только Ground Shader. */
    public static float[] effects() { return Modules.SHADERS.enabled ? values() : ZERO; }

    public static boolean active() { return Modules.SHADERS.enabled || Modules.GROUND_SHADER.enabled; }

    /** Насколько сейчас мокро, 0..1. */
    public static float wet(MinecraftClient mc) {
        float rain = mc.world == null ? 0 : mc.world.getRainGradient(dev.overvisuals.Compat.tickDelta());
        return Modules.GROUND_SHADER.i("when") == 1 ? rain : 1f;
    }

    /** Качество отражений: 0 - быстро, 1 - обычно, 2 - красиво. */
    public static int quality() {
        return Math.max(Modules.GROUND_SHADER.enabled ? Modules.GROUND_SHADER.i("gq") : 0, Modules.SHADERS.enabled ? Modules.SHADERS.i("quality") : 0);
    }

    private static float outdoor = 1;

    /**
     * Дополнительно: {высота зеркала, сила отражения игрока, под водой, качество}, {частота капель, скорость, размер, облака},
     * {направление солнца x, y, z, сила света}, {закат, дымка, отражения в воде, сияние солнца}.
     */
    public static float[] extra(MinecraftClient mc) {
        float[] e = new float[16];
        Module g = Modules.GROUND_SHADER, s = Modules.SHADERS;
        float delta = dev.overvisuals.Compat.tickDelta(), rain = mc.world.getRainGradient(delta);
        e[0] = Mirror.planeY;
        e[1] = Mirror.ready ? g.f("selfk") / 100f * wet(mc) : 0;
        e[2] = s.enabled && s.on("under") && mc.gameRenderer.getCamera().getSubmersionType() == net.minecraft.block.enums.CameraSubmersionType.WATER ? 1 : 0;
        e[3] = s.enabled ? s.i("quality") : 1;
        boolean drops = Raindrops.on();
        e[4] = drops ? 0.25f + 0.75f * g.f("dropcount") / 100f : 0.7f;
        e[5] = drops ? g.f("dropspeed") / 100f : 1;
        e[6] = drops ? g.f("dropsize") / 100f : 1;
        // облака + качество отражений * 2
        e[7] = (g.enabled && g.on("clouds") || s.enabled ? 1 : 0) + 2 * quality();
        if (!mc.world.getDimension().hasSkyLight()) return e;
        double tod = (mc.world.getTimeOfDay() % 24000 + delta) / 24000.0 - 0.25;
        tod -= Math.floor(tod);
        double a = (tod * 2 + (0.5 - Math.cos(tod * Math.PI) / 2)) / 3 * Math.PI * 2;
        float sx = (float) -Math.sin(a), sy = (float) Math.cos(a);
        float set = Math.max(0, 1 - Math.abs(sy) / 0.35f);
        boolean moon = sy < 0;
        if (moon) {
            sx = -sx;
            sy = -sy;
        }
        // в пещере и дома солнце не светит: смотрим на свет неба у камеры
        var pos = net.minecraft.util.math.BlockPos.ofFloored(dev.overvisuals.Compat.camPos(mc.gameRenderer.getCamera()));
        float sky = Math.min(1, mc.world.getLightLevel(net.minecraft.world.LightType.SKY, pos) / 12f);
        outdoor += (sky - outdoor) * 0.05f;
        float k = Math.min(1, sy * 5) * (1 - rain * 0.85f) * outdoor;
        e[8] = sx;
        e[9] = sy;
        e[10] = 0;
        e[11] = s.enabled && s.on("light") ? s.f("lightk") / 100f * k * (moon ? 0.35f : 1) : 0;
        e[12] = set * (1 - rain);
        e[13] = s.enabled && s.on("haze") ? outdoor * (moon ? 0.4f : 1) : 0;
        e[14] = s.enabled && s.on("reflect") ? 0.85f : 0;
        e[15] = k * (moon ? 0.3f : 1);
        return e;
    }

    /** Ground Shader: {сила, лужи, m00, m11, наклон, поворот, рябь, время, x, y, z}. */
    public static float[] ground(MinecraftClient mc, float time) {
        float[] g = new float[12];
        Module m = Modules.GROUND_SHADER;
        net.minecraft.client.render.Camera cam = mc.gameRenderer.getCamera();
        dev.overvisuals.ui.Proj.begin(mc);
        float rain = mc.world == null ? 0 : mc.world.getRainGradient(dev.overvisuals.Compat.tickDelta());
        float wet = m.i("when") == 1 ? rain : 1f;
        g[0] = m.enabled ? m.f("strength") / 100f * wet : 0f;
        g[1] = m.f("puddles") / 100f;
        g[2] = dev.overvisuals.ui.Proj.m00();
        g[3] = dev.overvisuals.ui.Proj.m11();
        g[4] = (float) Math.toRadians(cam.getPitch());
        g[5] = (float) Math.toRadians(cam.getYaw());
        g[6] = Raindrops.on() ? 1f : m.on("ripples") ? rain : 0f;
        g[7] = time;
        net.minecraft.util.math.Vec3d c = dev.overvisuals.Compat.camPos(cam);
        g[8] = (float) (c.x - Math.floor(c.x / 4096.0) * 4096.0);
        g[9] = (float) c.y;
        g[10] = (float) (c.z - Math.floor(c.z / 4096.0) * 4096.0);
        g[11] = skyPacked(mc, rain);
        return g;
    }

    /** Цвет неба для луж: день/ночь по времени суток, в дождь темнее; со Skybox - его цвет. RGB в одном float. */
    private static float skyPacked(MinecraftClient mc, float rain) {
        int c;
        if (Modules.SKYBOX.enabled) c = Sky.color(0, 1f);
        else {
            double t = mc.world == null ? 6000 : mc.world.getTimeOfDay() % 24000L;
            float day = (float) Math.max(0, Math.min(1, Math.cos((t / 24000.0 - 0.25) * Math.PI * 2) * 2 + 0.5));
            float dr = 0.47f, dg = 0.65f, db = 1f, nr = 0.03f, ng = 0.04f, nb = 0.09f;
            float r = nr + (dr - nr) * day, gg = ng + (dg - ng) * day, b = nb + (db - nb) * day;
            float grey = (r + gg + b) / 3f * 0.85f;
            r += (grey - r) * rain * 0.8f; gg += (grey - gg) * rain * 0.8f; b += (grey - b) * rain * 0.8f;
            c = (int) (r * 255) << 16 | (int) (gg * 255) << 8 | (int) (b * 255);
        }
        return (float) (c & 0xFFFFFF);
    }

    public static float far(MinecraftClient mc) {
        return Math.max(64, mc.options.getClampedViewDistance() * 16 * 4f);
    }
}
