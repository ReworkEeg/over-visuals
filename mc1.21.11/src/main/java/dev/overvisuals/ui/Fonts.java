package dev.overvisuals.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Жирный Arial: берётся из системы. Если Arial нет (Linux), используется метрически
 * совместимый Liberation Sans Bold из ресурсов мода. Под каждый размер строится свой атлас.
 */
public final class Fonts {
    private static final String CHARS;
    static {
        StringBuilder b = new StringBuilder();
        for (char c = 32; c < 127; c++) b.append(c);
        for (char c = 0x0400; c <= 0x045F; c++) b.append(c);
        b.append("ҐґЄєІіЇї«»—–…•№°❤✓·×→←↑↓");
        CHARS = b.toString();
    }

    private static final Map<Integer, Atlas> CACHE = new HashMap<>();
    private static Font base;

    public static final class Glyph {
        public final float u0, v0, u1, v1;
        public final int width, advance;

        Glyph(float u0, float v0, float u1, float v1, int width, int advance) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.width = width;
            this.advance = advance;
        }
    }

    public static final class Atlas {
        public final Identifier id;
        public final int lineHeight;
        private final Map<Character, Glyph> glyphs = new HashMap<>();

        Atlas(Identifier id, int lineHeight) {
            this.id = id;
            this.lineHeight = lineHeight;
        }

        public Glyph glyph(char c) {
            Glyph g = glyphs.get(c);
            return g != null ? g : glyphs.get('?');
        }

        public int width(String s) {
            int w = 0;
            for (int i = 0; i < s.length(); i++) w += glyph(s.charAt(i)).advance;
            return w;
        }
    }

    private static Font base() {
        if (base != null) return base;
        String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        if (Arrays.asList(families).contains("Arial")) {
            base = new Font("Arial", Font.BOLD, 14);
        } else {
            try (InputStream in = Fonts.class.getResourceAsStream("/assets/overvisuals/font/LiberationSans-Bold.ttf")) {
                base = Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                base = new Font(Font.SANS_SERIF, Font.BOLD, 14);
            }
        }
        return base;
    }

    public static Atlas get(int px) {
        px = Math.max(8, Math.min(128, px));
        Atlas a = CACHE.get(px);
        if (a == null) {
            a = build(px);
            CACHE.put(px, a);
        }
        return a;
    }

    private static Atlas build(int px) {
        Font font = base().deriveFont((float) px);
        int size = px <= 24 ? 512 : px <= 40 ? 1024 : 2048;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setFont(font);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.WHITE);
        FontMetrics fm = g.getFontMetrics();
        int line = fm.getAscent() + fm.getDescent();
        Identifier id = Identifier.of("overvisuals", "font_" + px);
        Atlas atlas = new Atlas(id, line);
        int x = 2, y = 2;
        for (int i = 0; i < CHARS.length(); i++) {
            char c = CHARS.charAt(i);
            int adv = fm.charWidth(c);
            int w = adv + 2;
            if (x + w + 2 >= size) {
                x = 2;
                y += line + 4;
            }
            if (y + line >= size) break;
            g.drawString(String.valueOf(c), x, y + fm.getAscent());
            atlas.glyphs.put(c, new Glyph(x / (float) size, y / (float) size,
                    (x + w) / (float) size, (y + line) / (float) size, w, adv));
            x += w + 4;
        }
        g.dispose();

        NativeImage nat = new NativeImage(size, size, true);
        for (int iy = 0; iy < size; iy++) {
            for (int ix = 0; ix < size; ix++) {
                nat.setColorArgb(ix, iy, (img.getRGB(ix, iy) & 0xFF000000) | 0xFFFFFF);
            }
        }
        NativeImageBackedTexture tex = dev.overvisuals.Compat.texture(nat);
        dev.overvisuals.Compat.linear(tex);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
        return atlas;
    }
}
