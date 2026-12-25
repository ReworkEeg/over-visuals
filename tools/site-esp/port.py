import re,os
V=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../src/main/java/dev/overvisuals/visual/'); O='src/main/java/dev/overvisuals/visual/'
def rd(n): return open(V+n+'.java').read()
def fn(src,sig):
    i=src.index(sig); i=src.rindex('\n',0,i)+1; j=src.index('{',i); d=0
    while True:
        d+={'{':1,'}':-1}.get(src[j],0); j+=1
        if d==0: return src[i:j]+'\n'
m=rd('Mesh')
keep=['public static void solid(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color)','public static void orb(','static void halo(','private static int mixWhite(','public static void softLine(','private static void disc(','public static void ring(','public static void line(','public static int alpha(int']
body=''.join(fn(m,k) for k in keep).replace('        if (grab(a, b, c, d, color, color, color, color, true)) return;\n','').replace('SOLID.add(new Quad(a, b, c, d, color, color, color, color));','web.Out.quad(web.Out.SOLID, a, b, c, d, color, color, color, color);')
open(O+'Mesh.java','w').write('''package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
import web.Out;
public final class Mesh {
    static boolean soft, onTop;
    private static Vec3d camera = Vec3d.ZERO, right = new Vec3d(1, 0, 0), up = new Vec3d(0, 1, 0);
    public static void view(Vec3d c, Vec3d r, Vec3d u) { camera = c; right = r; up = u; soft = onTop = false; }
    public static Vec3d right() { return right; }
    public static Vec3d up() { return up; }
    public static Vec3d camera() { return camera; }
    static void depth(Vec3d a, Vec3d b, Vec3d c, Vec3d d) { Out.quad(Out.GLOW, a, b, c, d, 0, 0, 0, 0); }
    public static void solid(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) { Out.quad(Out.SOLID, a, b, c, d, ca, cb, cc, cd); }
    public static void glow(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ca, int cb, int cc, int cd) { Out.quad(soft ? Out.SOFT : Out.GLOW, a, b, c, d, ca, cb, cc, cd); }
    public static void sprite(String tex, Vec3d c, Vec3d ax, Vec3d ay, int color) { sprite(tex, c, ax, ay, color, 0, 0, 1, 1); }
    public static void sprite(String tex, Vec3d c, Vec3d ax, Vec3d ay, int color, float u0, float v0, float u1, float v1) {
        Out.tex(tex.equals("square") ? 0 : 1, c.subtract(ax).add(ay), c.add(ax).add(ay), c.add(ax).subtract(ay), c.subtract(ax).subtract(ay), color, u0, v0, u1, v1);
    }
'''+body+'}\n')
e=rd('EspModes')
e=e.replace(fn(e,'private static boolean inView('),'    private static boolean inView(Vec3d a, double h, Vec3d m) { return true; }\n')
e=e.replace('net.minecraft.util.Identifier FRAME = Motes.tex("frame")','String FRAME = "frame"').replace('net.minecraft.util.Identifier SQUARE = net.minecraft.util.Identifier.of("overvisuals", "textures/esp/square.png")','String SQUARE = "square"')
assert 'net.minecraft.client' not in e and 'Identifier' not in e
open(O+'EspModes.java','w').write(e)
for n in ('Dove','Echo'): open(O+n+'.java','w').write(rd(n))
open(O+'Fx.java','w').write('package dev.overvisuals.visual;\npublic final class Fx {\n'+fn(rd('Fx'),'public static int white(')+'}\n')
open(O+'Shapes.java','w').write('package dev.overvisuals.visual;\npublic final class Shapes {\n'+fn(rd('Shapes'),'public static int blend(')+'}\n')
w=rd('WorldVisuals')
t=fn(w,'static void targetEsp(').replace('Module m = Modules.TARGET_ESP;\n        int color = m.color();','').replace('m.f("speed")','speed').replace('m.f("size")','sz').replace('m.f("dist")','dist').replace('m.i("mode")','mode').replace('m.i("cross")','kind')
t=t.replace('static void targetEsp(','public static void targetEsp(int mode, int color, float speed, float sz, float dist, int kind, ')
open(O+'WorldVisuals.java','w').write('package dev.overvisuals.visual;\nimport net.minecraft.util.math.Vec3d;\nimport java.util.*;\npublic final class WorldVisuals {\n'+t+''.join(fn(w,k) for k in ('static void crystal(','private static void scan(','private static Vec3d lift(','private static List<Vec3d> clip('))+'}\n')
open(O+'WorldText.java','w').write('''package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
final class WorldText {
    static final String ORDER = "A,K,Q,J,10,9";
    static void add(String s, Vec3d c, Vec3d r, Vec3d u, double h, int color) {
        int i = java.util.Arrays.asList(ORDER.split(",")).indexOf(s);
        Vec3d x = r.multiply(h * 0.62), y = u.multiply(h * 0.62);
        web.Out.tex(2, c.subtract(x).add(y), c.add(x).add(y), c.add(x).subtract(y), c.subtract(x).subtract(y), color, i / 6f, 0, (i + 1) / 6f, 1);
    }
}
''')
open(O+'ModelCapture.java','w').write('''package dev.overvisuals.visual;
import net.minecraft.util.math.Vec3d;
import java.util.List;
public final class ModelCapture {
    public static final class Vertex {
        public float x, y, z, u, v, nx, ny, nz;
        public Vec3d pos() { return new Vec3d(x, y, z); }
    }
    public record Part(String layer, List<Vertex[]> quads) { }
}
''')
