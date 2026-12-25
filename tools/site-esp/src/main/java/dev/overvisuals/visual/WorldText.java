package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
final class WorldText {
    static final String ORDER = "A,K,Q,J,10,9";
    static void add(String s, Vec3d c, Vec3d r, Vec3d u, double h, int color) {
        int i = java.util.Arrays.asList(ORDER.split(",")).indexOf(s);
        Vec3d x = r.multiply(h * 0.62), y = u.multiply(h * 0.62);
        web.Out.tex(2, c.subtract(x).add(y), c.add(x).add(y), c.add(x).subtract(y), c.subtract(x).subtract(y), color, i / 6f, 0, (i + 1) / 6f, 1);
    }
}
