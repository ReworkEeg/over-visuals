package web;
import net.minecraft.util.math.Vec3d;
import org.teavm.jso.typedarrays.*;
/** Буферы вершин: 0 - плотные, 1 - свечение, 2 - мягкое свечение, 3 - картинки (3 текстуры), 4 - тело. */
public final class Out {
    public static final int SOLID = 0, GLOW = 1, SOFT = 2;
    private static final int MAX = 1 << 17;
    static final Float32Array[] F = new Float32Array[3];
    static final Int32Array[] I = new Int32Array[3];
    static final int[] N = new int[3];
    static final Float32Array TF = new Float32Array(6 * 512);
    static final Int32Array TI = new Int32Array(TF.getBuffer());
    static int tn;
    static final int[] TK = new int[128];
    static { for (int k = 0; k < 3; k++) { F[k] = new Float32Array(MAX * 4); I[k] = new Int32Array(F[k].getBuffer()); } }
    static void clear() { N[0] = N[1] = N[2] = tn = 0; }
    private static void v(int k, Vec3d p, int c) {
        int o = N[k]++ * 4; Float32Array f = F[k];
        f.set(o, (float) p.x); f.set(o + 1, (float) p.y); f.set(o + 2, (float) p.z); I[k].set(o + 3, c);
    }
    public static void quad(int k, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) {
        if (N[k] + 4 > MAX) return;
        v(k, a, ca); v(k, b, cb); v(k, c, cc); v(k, d, cd);
    }
    private static void t(Vec3d p, int c, float u, float v) {
        int o = tn++ * 6;
        TF.set(o, (float) p.x); TF.set(o + 1, (float) p.y); TF.set(o + 2, (float) p.z); TI.set(o + 3, c); TF.set(o + 4, u); TF.set(o + 5, v);
    }
    public static void tex(int kind, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int col, float u0, float v0, float u1, float v1) {
        if (tn + 4 > 512) return;
        TK[tn / 4] = kind;
        t(a, col, u0, v0); t(b, col, u1, v0); t(c, col, u1, v1); t(d, col, u0, v1);
    }
}
