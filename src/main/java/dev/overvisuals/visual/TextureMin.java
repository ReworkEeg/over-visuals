package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

/**
 * Texture Minimalizer: текстуры блоков, предметов и сундуков становятся одноцветными.
 * Работает при загрузке атласов, поэтому после переключения ресурсы перезагружаются сами.
 */
public final class TextureMin {
    private static String applied;

    private TextureMin() { }

    private static String state() {
        var m = Modules.TEXTURE_MIN;
        return m.enabled ? m.i("style") + ":" + m.get("outline").on() : "off";
    }

    /** Каждый тик: если функцию переключили, перезагружаем текстуры (один раз, без спама). */
    public static void tick(MinecraftClient mc) {
        String s = state();
        if (applied == null) {
            applied = s; // при старте игра и так загрузила текстуры с текущими настройками
            return;
        }
        if (!s.equals(applied) && mc.getOverlay() == null) {
            applied = s;
            mc.reloadResources();
        }
    }

    private static boolean target(Identifier id) {
        if (id == null) return false;
        String p = id.getPath();
        return p.startsWith("block/") || p.startsWith("item/") || p.startsWith("entity/");
    }

    /** Перекрашивает картинку спрайта в один цвет (средний по непрозрачным пикселям). */
    public static void process(Identifier id, NativeImage img) {
        if (!Modules.TEXTURE_MIN.enabled || img == null || !target(id)) return;
        int w = img.getWidth(), h = img.getHeight();
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = img.getColorArgb(x, y), a = c >>> 24;
                if (a < 16) continue;
                r += (c >> 16 & 255) * a;
                g += (c >> 8 & 255) * a;
                b += (c & 255) * a;
                n += a;
            }
        if (n == 0) return;
        int ar = (int) (r / n), ag = (int) (g / n), ab = (int) (b / n);
        float avgL = (ar * 0.3f + ag * 0.59f + ab * 0.11f);
        boolean twoTone = Modules.TEXTURE_MIN.i("style") == 1, outline = Modules.TEXTURE_MIN.get("outline").on();
        int fh = h % w == 0 ? w : h; // кадры анимаций идут столбиком
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = img.getColorArgb(x, y), a = c >>> 24;
                if (a == 0) continue;
                float k = 1;
                if (twoTone) {
                    float l = (c >> 16 & 255) * 0.3f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f;
                    k = l < avgL - 6 ? 0.86f : 1.06f;
                }
                int fy = y % fh;
                if (outline && (x == 0 || fy == 0 || x == w - 1 || fy == fh - 1)) k *= 0.78f;
                img.setColorArgb(x, y, a << 24 | ch(ar, k) << 16 | ch(ag, k) << 8 | ch(ab, k));
            }
    }

    private static int ch(int v, float k) { return Math.max(0, Math.min(255, Math.round(v * k))); }
}
