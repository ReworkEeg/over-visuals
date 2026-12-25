package web;
import dev.overvisuals.visual.*;
import net.minecraft.util.math.Vec3d;
import org.teavm.jso.JSExport;
import org.teavm.jso.JSObject;
import org.teavm.jso.typedarrays.*;
import java.util.*;
public final class Main {
    public static void main(String[] a) { }
    static final Float32Array BODY = new Float32Array(8 * 4 * 6 * 16);
    static int bn;
    static List<ModelCapture.Vertex[]> quads = new ArrayList<>();
    static final double S = 0.9375 / 16;

    /** Коробка модели игрока: углы в пикселях модели, развёртка скина 64x64, поворот вокруг опорной точки. */
    static void box(double x, double y, double z, int w, int h, int d, int u, int v, double grow, double px, double py, double rx, double rz, double ry, boolean solid) {
        double x1 = x - grow, y1 = y - grow, z1 = z - grow, x2 = x + w + grow, y2 = y + h + grow, z2 = z + d + grow;
        // передняя сторона смотрит в +z; развёртка: справа, спереди, слева, сзади, верх, низ
        face(new double[][]{{x1, y2, z2}, {x2, y2, z2}, {x2, y1, z2}, {x1, y1, z2}}, u + d, v + d, w, h, px, py, rx, rz, ry, 0, 0, 1, solid);
        face(new double[][]{{x2, y2, z1}, {x1, y2, z1}, {x1, y1, z1}, {x2, y1, z1}}, u + d + w + d, v + d, w, h, px, py, rx, rz, ry, 0, 0, -1, solid);
        face(new double[][]{{x1, y2, z1}, {x1, y2, z2}, {x1, y1, z2}, {x1, y1, z1}}, u, v + d, d, h, px, py, rx, rz, ry, -1, 0, 0, solid);
        face(new double[][]{{x2, y2, z2}, {x2, y2, z1}, {x2, y1, z1}, {x2, y1, z2}}, u + d + w, v + d, d, h, px, py, rx, rz, ry, 1, 0, 0, solid);
        face(new double[][]{{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}}, u + d, v, w, d, px, py, rx, rz, ry, 0, 1, 0, solid);
        face(new double[][]{{x1, y1, z2}, {x2, y1, z2}, {x2, y1, z1}, {x1, y1, z1}}, u + d + w, v, w, d, px, py, rx, rz, ry, 0, -1, 0, solid);
    }
    static void face(double[][] p, int u, int v, int w, int h, double px, double py, double rx, double rz, double ry, double nx, double ny, double nz, boolean solid) {
        ModelCapture.Vertex[] q = new ModelCapture.Vertex[4];
        double[] n = turn(nx, ny, nz, rx, rz, ry);
        for (int i = 0; i < 4; i++) {
            double[] r = turn(p[i][0] - px, p[i][1] - py, p[i][2], rx, rz, ry);
            ModelCapture.Vertex k = q[i] = new ModelCapture.Vertex();
            k.x = (float) ((r[0] + px) * S); k.y = (float) ((r[1] + py) * S); k.z = (float) (r[2] * S);
            k.nx = (float) n[0]; k.ny = (float) n[1]; k.nz = (float) n[2];
            k.u = (u + (i == 1 || i == 2 ? w : 0)) / 64f; k.v = (v + (i > 1 ? h : 0)) / 64f;
            int o = bn++ * 8;
            BODY.set(o, k.x); BODY.set(o + 1, k.y); BODY.set(o + 2, k.z); BODY.set(o + 3, k.u); BODY.set(o + 4, k.v);
            BODY.set(o + 5, k.nx); BODY.set(o + 6, k.ny); BODY.set(o + 7, k.nz);
        }
        if (solid) quads.add(q);
    }
    static double[] turn(double x, double y, double z, double rx, double rz, double ry) {
        double a = y * Math.cos(rx) - z * Math.sin(rx), b = y * Math.sin(rx) + z * Math.cos(rx);
        double c = x * Math.cos(rz) - a * Math.sin(rz), d = x * Math.sin(rz) + a * Math.cos(rz);
        return new double[]{c * Math.cos(ry) + b * Math.sin(ry), d, -c * Math.sin(ry) + b * Math.cos(ry)};
    }
    static void body(double t) {
        bn = 0; quads = new ArrayList<>();
        double sway = Math.cos(t * 1.8) * 0.05 + 0.05, swing = Math.sin(t * 1.34) * 0.05, look = Math.sin(t * 0.5) * 0.22, nod = Math.sin(t * 0.8) * 0.05;
        for (int k = 0; k < 2; k++) { // сначала тело, затем второй слой скина
            boolean s = k == 0; double g = k * 0.28;
            box(-4, 24, -4, 8, 8, 8, k * 32, 0, k * 0.5, 0, 24, nod, 0, look, s);
            box(-4, 12, -2, 8, 12, 4, 16, 16 + k * 16, g, 0, 0, 0, 0, 0, s);
            box(-8, 12, -2, 4, 12, 4, 40, 16 + k * 16, g, -5, 22, swing, -sway, 0, s);
            box(4, 12, -2, 4, 12, 4, k == 0 ? 32 : 48, 48, g, 5, 22, -swing, sway, 0, s);
            box(-4, 0, -2, 4, 12, 4, 0, 16 + k * 16, g * 0.95, 0, 0, 0, 0, 0, s);
            box(0, 0, -2, 4, 12, 4, k == 0 ? 16 : 0, 48, g * 0.95, 0, 0, 0, 0, 0, s);
        }
    }
    /** Собирает кадр: камера и оси экрана - в координатах цели (ноги в нуле). */
    @JSExport
    public static void frame(int mode, double clock, double speed, double size, double dist, int kind, int color,
                             double cx, double cy, double cz, double rx, double ry, double rz, double ux, double uy, double uz) {
        Out.clear();
        body(clock);
        if (mode == 9) return;
        Mesh.view(new Vec3d(cx, cy, cz), new Vec3d(rx, ry, rz), new Vec3d(ux, uy, uz));
        List<ModelCapture.Part> parts = List.of(new ModelCapture.Part("skin", quads));
        WorldVisuals.targetEsp(mode, color, (float) speed, (float) size, (float) dist, kind, () -> parts, Vec3d.ZERO, 1.8, 0.6, 1f, (float) clock, true);
    }
    @JSExport public static JSObject data(int k) { return k < 3 ? Out.F[k] : k == 3 ? Out.TF : BODY; }
    @JSExport public static int count(int k) { return k < 3 ? Out.N[k] : k == 3 ? Out.tn : bn; }
    @JSExport public static int tex(int i) { return Out.TK[i]; }
}
