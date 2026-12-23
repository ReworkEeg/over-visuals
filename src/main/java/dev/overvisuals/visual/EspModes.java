package dev.overvisuals.visual;

import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Дополнительные режимы Target ESP: свечение, игральные карты, атом, сердца. */
public final class EspModes {
    private EspModes() {}

    // ---------------- Призраки ----------------
    /**
     * Три потока светящихся частиц летают вокруг середины цели по трём ровным наклонным круговым орбитам.
     * У каждого потока длинный плавный хвост: частицы к концу мельчают и тают. При ударе по цели краснеют.
     */
    public static void ghosts(Vec3d base, double h, double r, float time, float size, int color, int hurt) {
        Vec3d c = base.add(0, h * 0.5, 0);
        double radius = 0.62 * Math.max(1, r / 0.7) * size;
        float hurtK = hurt > 0 ? (float) Math.sin(hurt * Math.PI / 10) : 0;
        int tint = Shapes.blend(Fx.white(color, 0.15f), 0xFFFF3A3A, hurtK);
        Vec3d right = Mesh.right(), up = Mesh.up();
        int count = 34;
        for (int k = 0; k < 3; k++) {
            // своя наклонная плоскость орбиты для каждого потока: ровный круг, а не "восьмёрка"
            double tilt = 0.75, yaw = k * Math.PI * 2 / 3 + time * 0.25;
            Vec3d u = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
            Vec3d side = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3d v = side.multiply(Math.cos(tilt)).add(0, Math.sin(tilt) * (k == 1 ? -1 : 1), 0);
            double head = time * 2.6 + k * 2.1;
            for (int i = 0; i < count; i++) {
                float p = i / (float) count;
                double ang = head - i * 0.075;
                Vec3d pos = c.add(u.multiply(Math.cos(ang) * radius)).add(v.multiply(Math.sin(ang) * radius * 0.92));
                double sz = 0.15 * size * Math.pow(1 - p, 0.9) + 0.012;
                float a = (float) Math.pow(1 - p, 1.6) * 0.55f;
                sprite(pos, sz, tint, a, right, up);
                if (i == 0) sprite(pos, sz * 0.45, 0xFFFFFFFF, 0.7f, right, up); // яркая голова
            }
        }
    }

    // ---------------- Кристаллы 2.0 ----------------
    /**
     * Цельные одноцветные кристаллы вокруг цели: у плеч по паре крупных, как крылья, у тела кольцо мелких.
     * Все лежат почти горизонтально, остриём наружу, кружат ровно и вместе; каждый светится выбранным цветом и освещает цель и землю рядом с собой.
     */
    public static void crystals2(Vec3d base, double h, double r, float time, float size, int color, List<ModelCapture.Part> body, boolean ground) {
        LAMPS.clear();
        double turn = time * 0.55;
        for (int i = 0; i < 4; i++) { // четыре «крыла»: верхний кристалл больше, нижний меньше и ближе
            double a = turn + i * Math.PI / 2, bob = Math.sin(time * 1.5 + i * 1.57) * 0.05;
            Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a));
            crystal2(base.add(out.multiply(r * 1.2 + 0.08)).add(0, h * 0.86 + bob, 0), out, 1.3, 0.25 * size, 0.105 * size, time * 0.9 + i, color);
            crystal2(base.add(out.multiply(r * 1.02 + 0.05)).add(0, h * 0.64 + bob * 0.6, 0), out, 1.34, 0.17 * size, 0.078 * size, -time * 0.9 + i, color);
        }
        for (int i = 0; i < 8; i++) { // кольцо у тела: два ряда со сдвигом
            double a = -turn * 1.25 + i * Math.PI / 4, y = h * (i % 2 == 0 ? 0.5 : 0.27) + Math.sin(time * 1.8 + i * 0.785) * 0.045;
            Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a));
            crystal2(base.add(out.multiply(r * 0.86 + 0.04)).add(0, y, 0), out, 1.38, 0.105 * size, 0.062 * size, time * 1.2 + i * 0.7, color);
        }
        shine(base, body, color, ground);
    }

    /** Источник света: точка и сила. */
    private record Lamp(Vec3d p, double power) { }
    private static final List<Lamp> LAMPS = new java.util.ArrayList<>();

    /** Свет кристаллов на теле цели и на земле: ярче рядом с кристаллом, на дальней стороне его нет. */
    private static void shine(Vec3d base, List<ModelCapture.Part> body, int color, boolean ground) {
        double lift = 0.035;
        for (ModelCapture.Part p : body) if (p.layer().toString().contains("armor")) lift = 0.08;
        int light = Fx.white(color, 0.12f);
        Echo.Shape shape = Echo.build(body);
        for (Echo.Face f : shape.faces()) {
            Vec3d o = base.add(f.n().multiply(lift)), a = o.add(f.a()), b = o.add(f.b()), c = o.add(f.c()), d = o.add(f.d());
            if (f.n().dotProduct(Mesh.camera().subtract(a)) <= 0) continue;
            int nu = shape.fine() ? 1 : cells(a.distanceTo(b)), nv = shape.fine() ? 1 : cells(b.distanceTo(c));
            for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
                Vec3d p0 = at(a, b, c, d, i / (double) nu, j / (double) nv), p1 = at(a, b, c, d, (i + 1.0) / nu, j / (double) nv),
                        p2 = at(a, b, c, d, (i + 1.0) / nu, (j + 1.0) / nv), p3 = at(a, b, c, d, i / (double) nu, (j + 1.0) / nv);
                Mesh.glow(p0, p1, p2, p3, lit(p0, f.n(), light), lit(p1, f.n(), light), lit(p2, f.n(), light), lit(p3, f.n(), light));
            }
        }
        if (!ground) return;
        for (Lamp l : LAMPS) { // мягкие пятна света на земле под кристаллами
            double up = l.p.y - base.y, r = 0.35 + up * 0.35;
            float k = (float) (0.16 * l.power / (0.6 + up));
            Vec3d c = new Vec3d(l.p.x, base.y + 0.02, l.p.z);
            for (int ring = 0; ring < 3; ring++) for (int i = 0; i < 12; i++) {
                double a1 = Math.PI * i / 6, a2 = Math.PI * (i + 1) / 6, r1 = r * ring / 3, r2 = r * (ring + 1) / 3;
                int in = Mesh.alpha(color, k * (float) Math.pow(1 - ring / 3.0, 1.8)), out = Mesh.alpha(color, k * (float) Math.pow(1 - (ring + 1) / 3.0, 1.8));
                Mesh.glow(c.add(Math.cos(a1) * r1, 0, Math.sin(a1) * r1), c.add(Math.cos(a2) * r1, 0, Math.sin(a2) * r1),
                        c.add(Math.cos(a2) * r2, 0, Math.sin(a2) * r2), c.add(Math.cos(a1) * r2, 0, Math.sin(a1) * r2), in, in, out, out);
            }
        }
    }

    private static int cells(double len) { return Math.max(1, Math.min(4, (int) Math.round(len / 0.16))); }

    private static Vec3d at(Vec3d a, Vec3d b, Vec3d c, Vec3d d, double u, double v) { return a.lerp(b, u).lerp(d.lerp(c, u), v); }

    private static int lit(Vec3d p, Vec3d n, int color) {
        double sum = 0;
        for (Lamp l : LAMPS) {
            double x = l.p.x - p.x, y = l.p.y - p.y, z = l.p.z - p.z, d2 = x * x + y * y + z * z;
            if (d2 > 0.8) continue;
            double dot = (x * n.x + y * n.y + z * n.z) / Math.sqrt(d2 + 1e-6);
            if (dot > 0) sum += l.power * dot * Math.pow(1 - d2 / 0.8, 2) / (1 + d2 * 14);
        }
        return Mesh.alpha(color, (float) Math.min(0.55, sum));
    }

    /** Гранёный кристалл с двумя остриями (силуэт - ромб), чуть отклонённый наружу. Весь одного ровного цвета, без граней и оттенков. */
    private static void crystal2(Vec3d c, Vec3d out, double lean, double len, double wid, double spin, int color) {
        Vec3d up = new Vec3d(0, Math.cos(lean), 0).add(out.multiply(Math.sin(lean)));
        Vec3d side = new Vec3d(-out.z, 0, out.x), front = up.crossProduct(side).normalize();
        Vec3d top = c.add(up.multiply(len)), bot = c.subtract(up.multiply(len));
        Vec3d[] m = new Vec3d[4];
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            m[i] = c.add(side.multiply(Math.cos(a) * wid)).add(front.multiply(Math.sin(a) * wid));
        }
        int fill = Fx.white(color, 0.72f) | 0xFF000000, edge = Fx.white(color, 0.8f);
        Vec3d view = Mesh.camera().subtract(c).normalize();
        // свет стоит за кристаллом, поэтому не засвечивает грани: широкое сияние, ядро и блеск вдоль оси
        Vec3d g = c.subtract(view.multiply(len * 1.05));
        float breath = 0.88f + 0.12f * (float) Math.sin(spin * 2.1);
        Mesh.halo(g, len * 2.2 + 0.24, color, 0.5f * breath);
        Mesh.halo(g, len * 1.55, edge, 0.6f * breath);
        LAMPS.add(new Lamp(c, (0.32 + len * 1.1) * breath));
        Mesh.softLine(g.subtract(up.multiply(len * 1.5)), g, 0, wid * 3.4, Mesh.alpha(edge, 0), Mesh.alpha(edge, 0.45f));
        Mesh.softLine(g, g.add(up.multiply(len * 1.5)), wid * 3.4, 0, Mesh.alpha(edge, 0.45f), Mesh.alpha(edge, 0));
        for (int i = 0; i < 4; i++) {
            Vec3d a = m[i], b = m[(i + 1) % 4];
            for (int half = 0; half < 2; half++) {
                Vec3d tip = half == 0 ? top : bot, n = a.subtract(tip).crossProduct(b.subtract(tip)).normalize();
                if (n.dotProduct(a.add(b).multiply(0.5).subtract(c)) < 0) n = n.multiply(-1);
                if (n.dotProduct(view) <= 0) continue;
                Mesh.solid(tip, a, b, tip, fill, fill, fill, fill);
                Mesh.solid(tip, b, a, tip, fill, fill, fill, fill);
                Mesh.depth(tip, a, b, tip);
            }
        }
    }

    /** Крупный кристалл-октаэдр: светлые пастельные грани, чуть прозрачный, медленно кувыркается, мягко светится. */
    static void gem(Vec3d c, double spin, double size, int color) {
        double ax = spin, ay = spin * 0.7 + 1.3;
        // оси повёрнутого октаэдра
        Vec3d x = new Vec3d(Math.cos(ay), 0, Math.sin(ay));
        Vec3d z = new Vec3d(-Math.sin(ay), 0, Math.cos(ay));
        Vec3d y = new Vec3d(0, 1, 0);
        Vec3d y2 = y.multiply(Math.cos(ax)).add(z.multiply(Math.sin(ax)));
        Vec3d z2 = z.multiply(Math.cos(ax)).subtract(y.multiply(Math.sin(ax)));
        double w = size * 0.78;
        Vec3d top = c.add(y2.multiply(size * 1.15)), bot = c.subtract(y2.multiply(size * 1.15));
        Vec3d[] mid = {c.add(x.multiply(w)), c.add(z2.multiply(w)), c.subtract(x.multiply(w)), c.subtract(z2.multiply(w))};
        int pastel = Fx.white(color, 0.45f);
        Vec3d light = new Vec3d(0.3, 0.9, 0.3).normalize();
        for (int i = 0; i < 4; i++) {
            Vec3d a = mid[i], b = mid[(i + 1) % 4];
            for (int half = 0; half < 2; half++) {
                Vec3d tip = half == 0 ? top : bot;
                Vec3d nrm = a.subtract(tip).crossProduct(b.subtract(tip));
                double l = nrm.lengthSquared() < 1e-12 ? 0.5 : Math.abs(nrm.normalize().dotProduct(light));
                float k = (float) (0.7 + 0.45 * l);
                int face = Mesh.alpha(Fx.white(scale(pastel, Math.min(1f, k)), k > 1 ? (k - 1) * 1.5f : 0f), 0.78f);
                Mesh.solid(tip, a, b, tip, face);
                // мягкий свет от граней
                Mesh.glow(tip, a, b, tip, Mesh.alpha(pastel, 0.32f), Mesh.alpha(color, 0.1f), Mesh.alpha(color, 0.1f), Mesh.alpha(pastel, 0.32f));
            }
        }
        Mesh.orb(c, size * 2.2, color, 0.1f);
    }

    private static int scale(int c, float k) {
        return 0xFF000000 | ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }

    /** Лёгкая цветная подсветка самой цели (один слой поверх модели). */
    static void tintBody(Vec3d base, List<ModelCapture.Part> parts, int color, float a) {
        Vec3d camera = Mesh.camera();
        int col = Mesh.alpha(color, a);
        for (ModelCapture.Part part : parts) {
            if (part.layer().toString().contains("item")) continue;
            for (ModelCapture.Vertex[] q : part.quads()) {
                Vec3d[] p = new Vec3d[4];
                for (int i = 0; i < 4; i++) {
                    Vec3d w = base.add(q[i].pos());
                    Vec3d d = camera.subtract(w);
                    p[i] = d.lengthSquared() < 1e-6 ? w : w.add(d.normalize().multiply(0.01));
                }
                Mesh.glow(p[0], p[1], p[2], p[3], col, col, col, col);
            }
        }
    }

    /** Мягкая светящаяся точка: яркий центр, прозрачные края (дешевле, чем орб). */
    private static void sprite(Vec3d p, double r, int color, float a, Vec3d right, Vec3d up) {
        if (a <= 0.01f || r <= 0.002) return;
        int n = 8;
        int core = Mesh.alpha(color, a), edge = Mesh.alpha(color, 0f);
        for (int i = 0; i < n; i++) {
            double a1 = Math.PI * 2 * i / n, a2 = Math.PI * 2 * (i + 1) / n;
            Vec3d p1 = p.add(right.multiply(Math.cos(a1) * r)).add(up.multiply(Math.sin(a1) * r));
            Vec3d p2 = p.add(right.multiply(Math.cos(a2) * r)).add(up.multiply(Math.sin(a2) * r));
            Mesh.glow(p, p1, p2, p2, core, edge, edge, edge);
        }
    }

    // ---------------- Рамка ----------------
    /** Скорость вращения рамки и квадрата, радиан в секунду (оборот примерно за 4 секунды). */
    private static final double SPIN = 1.5;

    /**
     * Можно ли рисовать метку поверх цели: цель видна хотя бы частично. За стеной метка прячется как обычно,
     * а в виде от третьего лица не ложится на спину самого игрока.
     */
    private static boolean inView(Vec3d base, double h, Vec3d mark) {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return false;
        Vec3d cam = Mesh.camera();
        if (!mc.options.getPerspective().isFirstPerson() && mc.player.getBoundingBox().expand(0.15).raycast(cam, mark).isPresent()) return false;
        for (double k : new double[]{0.55, 0.92, 0.12}) {
            if (mc.world.raycast(new net.minecraft.world.RaycastContext(cam, base.add(0, h * k, 0), net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                    net.minecraft.world.RaycastContext.FluidHandling.NONE, mc.player)).getType() == net.minecraft.util.hit.HitResult.Type.MISS) return true;
        }
        return false;
    }

    private static final net.minecraft.util.Identifier FRAME = Motes.tex("frame");

    /**
     * Светящийся скруглённый квадрат на груди цели из четырёх толстых скобок с разрывами посередине сторон.
     * Всегда смотрит на камеру, крутится и чуть "дышит", видна поверх цели; при ударе вздрагивает и краснеет.
     */
    public static void frame(Vec3d base, double h, double width, float time, float size, int color, int hurt) {
        Vec3d c = base.add(0, h * 0.55, 0), to = Mesh.camera().subtract(c);
        double dist = to.length(), k = Math.max(1, width / 0.6), out = Math.min(0.56 * k, dist * 0.6);
        // впереди тела и рук, но видимый размер от этого не меняется
        if (dist > 1e-3) c = c.add(to.multiply(out / dist));
        double half = 0.56 * k * size * (1 - out / Math.max(1e-3, dist)) * (1 + 0.03 * Math.sin(time * 3)) * (1 + hurt * 0.02);
        double ang = time * SPIN;
        Vec3d rt = Mesh.right(), up = Mesh.up();
        Vec3d ax = rt.multiply(Math.cos(ang)).add(up.multiply(Math.sin(ang))).multiply(half);
        Vec3d ay = up.multiply(Math.cos(ang)).subtract(rt.multiply(Math.sin(ang))).multiply(half);
        Mesh.onTop = inView(base, h, c);
        int tint = hurt > 0 ? Shapes.blend(color, 0xFFFF4A4A, hurt / 10.0) : color;
        Mesh.sprite(FRAME, c, ax, ay, Mesh.alpha(tint, 0.85f + 0.15f * (float) Math.sin(time * 3)), 0.5f, 0, 1, 1);
        Mesh.sprite(FRAME, c.add(to.multiply(0.004 / Math.max(0.1, dist))), ax, ay, Fx.white(tint, 0.18f), 0, 0, 0.5f, 1);
        Mesh.onTop = false;
    }

    // ---------------- Кресты ----------------
    /**
     * Объёмные светящиеся кресты летают вокруг цели на разной высоте. Каждый повёрнут к камере и покачивается,
     * поэтому форма всегда читается; при ударе они разлетаются шире и краснеют.
     * kind: 0 - обычные, 1 - готические (расширенные заострённые концы), 2 - плюсы.
     */
    static void crosses(Vec3d base, double h, double r, float time, float size, int color, int hurt, int kind) {
        int n = 7;
        double kick = hurt / 10.0;
        int tint = hurt > 0 ? Shapes.blend(color, 0xFFFF4040, Math.min(1, hurt / 3.0)) : color; // красный держится, потом быстро уходит
        for (int i = 0; i < n; i++) {
            double a = time * 0.8 + i * Math.PI * 2 / n;
            double y = h * (0.16 + 0.72 * ((i * 0.618) % 1.0)) + Math.sin(time * 1.9 + i * 1.7) * 0.07;
            double d = r * (1.08 + 0.28 * kick * kick);
            Vec3d c = base.add(Math.cos(a) * d, y, Math.sin(a) * d);
            cross(c, Math.sin(time * 1.6 + i * 2.1) * 0.6, Math.sin(time * 1.3 + i) * 0.12, 0.23 * size * (1 + 0.12 * kick), kind, tint);
        }
    }

    /** Крест одного ровного цвета: s - половина высоты, turn - поворот от камеры, lean - наклон. */
    private static void cross(Vec3d c, double turn, double lean, double s, int kind, int color) {
        Vec3d to = Mesh.camera().subtract(c);
        double yaw = Math.atan2(to.z, to.x) + turn;
        Vec3d z = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw)), side = new Vec3d(-z.z, 0, z.x), top = new Vec3d(0, 1, 0);
        Vec3d x = side.multiply(Math.cos(lean)).add(top.multiply(Math.sin(lean))), y = top.multiply(Math.cos(lean)).subtract(side.multiply(Math.sin(lean)));
        double w = s * (kind == 2 ? 0.27 : kind == 1 ? 0.12 : 0.15); // половина толщины бруска
        z = z.multiply(kind == 2 ? w * 0.7 : s * 0.12);
        double arm = kind == 2 ? s * 0.8 : s * 0.62, up = kind == 2 ? arm : s * 0.68, down = kind == 2 ? arm : s * 1.32;
        Vec3d mid = kind == 2 ? c : c.add(y.multiply(s * 0.32));
        Vec3d back = c.subtract(to.multiply(s * 0.5 / Math.max(0.1, to.length())));
        float breath = 0.9f + 0.1f * (float) Math.sin(turn * 4);
        int pale = Fx.white(color, 0.45f), fill = Fx.white(color, 0.35f) | 0xFF000000;
        Mesh.soft = true;
        Mesh.halo(back, s * 2.5, color, 0.5f * breath);
        bar(back.add(y.multiply(mid.subtract(c).dotProduct(y))), x, arm * 1.3, w * 6, Mesh.alpha(pale, 0.38f * breath));
        bar(back, y, s * 1.3, w * 6, Mesh.alpha(pale, 0.42f * breath));
        Mesh.soft = false;
        block(mid.add(x.multiply(-w)).add(y.multiply(-w)), mid.add(x.multiply(w)).add(y.multiply(-w)), mid.add(x.multiply(w)).add(y.multiply(w)),
                mid.add(x.multiply(-w)).add(y.multiply(w)), z, fill);
        ray(mid, y, x, z, w, up, kind, fill);
        ray(mid, y.multiply(-1), x, z, w, down, kind, fill);
        ray(mid, x, y, z, w, arm, kind, fill);
        ray(mid, x.multiply(-1), y, z, w, arm, kind, fill);
    }

    private static void bar(Vec3d c, Vec3d dir, double len, double wid, int color) {
        Vec3d a = c.subtract(dir.multiply(len)), b = c.add(dir.multiply(len));
        Mesh.softLine(a, c, 0, wid, Mesh.alpha(color, 0), color);
        Mesh.softLine(c, b, wid, 0, color, Mesh.alpha(color, 0));
    }

    /** Луч креста из середины вдоль dir; у готического конец шире и заострён. */
    private static void ray(Vec3d m, Vec3d dir, Vec3d x, Vec3d z, double w, double len, int kind, int color) {
        Vec3d a = m.add(dir.multiply(w));
        if (kind != 1) {
            Vec3d b = m.add(dir.multiply(len));
            block(a.subtract(x.multiply(w)), a.add(x.multiply(w)), b.add(x.multiply(w)), b.subtract(x.multiply(w)), z, color);
            return;
        }
        double wide = w * 2.3, end = w * 2.6;
        Vec3d b = m.add(dir.multiply(len - end)), e = m.add(dir.multiply(len - end * 0.55)), tip = m.add(dir.multiply(len));
        block(a.subtract(x.multiply(w)), a.add(x.multiply(w)), b.add(x.multiply(w * 0.8)), b.subtract(x.multiply(w * 0.8)), z, color);
        block(b.subtract(x.multiply(w * 0.8)), b.add(x.multiply(w * 0.8)), e.add(x.multiply(wide)), e.subtract(x.multiply(wide)), z, color);
        block(e.subtract(x.multiply(wide)), e.add(x.multiply(wide)), tip, tip, z, color);
    }

    /** Четырёхугольник a-b-c-d, выдавленный на z в обе стороны; слой глубины прячет ореол за ним. */
    private static void block(Vec3d a, Vec3d b, Vec3d c, Vec3d d, Vec3d z, int color) {
        Vec3d[] f = {a.add(z), b.add(z), c.add(z), d.add(z)}, k = {a.subtract(z), b.subtract(z), c.subtract(z), d.subtract(z)};
        plate(f[0], f[1], f[2], f[3], color);
        plate(k[3], k[2], k[1], k[0], color);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            if (f[i] != f[j]) plate(f[i], k[i], k[j], f[j], color);
        }
    }

    private static void plate(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int color) {
        Mesh.solid(a, b, c, d, color);
        Mesh.depth(a, b, c, d);
    }

    // ---------------- Квадрат ----------------
    /**
     * Плоский прицел на голове цели: четыре толстых скруглённых уголка складываются в ромб, вокруг - мягкое
     * свечение. Всегда смотрит на камеру, медленно вращается, при ударе по цели вздрагивает и краснеет.
     */
    public static void square(Vec3d base, double h, double width, float time, float size, int color, int hurt) {
        // на верхней части туловища, чуть впереди, чтобы тело его не закрывало
        Vec3d c = base.add(0, h * 0.62, 0);
        Vec3d toCam = Mesh.camera().subtract(c);
        if (toCam.lengthSquared() > 1e-6) c = c.add(toCam.normalize().multiply(Math.max(0.24, width * 0.4)));
        double scale = Math.max(1, width / 0.6) * size * (1 + hurt * 0.015);
        // картинка-маркер (4 светящиеся стрелки), медленно вращается и чуть "дышит"; при ударе - красная
        double half = 0.5 * scale * (1 + 0.05 * Math.sin(time * 3.2));
        double ang = time * SPIN;
        Vec3d cr = Mesh.right(), cu = Mesh.up();
        Vec3d ax = cr.multiply(Math.cos(ang)).add(cu.multiply(Math.sin(ang))).multiply(half);
        Vec3d ay = cu.multiply(Math.cos(ang)).subtract(cr.multiply(Math.sin(ang))).multiply(half);
        int tint = hurt > 0 ? Shapes.blend(color, 0xFFFF4A4A, hurt / 10.0) : color;
        Mesh.onTop = inView(base, h, c);
        Mesh.sprite(SQUARE, c, ax, ay, Fx.white(tint, 0.8f));
        Mesh.onTop = false;
    }

    private static int dim(int c, float k) {
        return 0xFF000000 | ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }

    private static final net.minecraft.util.Identifier SQUARE = net.minecraft.util.Identifier.of("overvisuals", "textures/esp/square.png");

    /** Круглая точка в плоскости экрана (скругление концов линий). */
    private static void dot(Vec3d c, double r, int color, Vec3d right, Vec3d up) {
        int n = 10;
        for (int i = 0; i < n; i++) {
            double a1 = Math.PI * 2 * i / n, a2 = Math.PI * 2 * (i + 1) / n;
            Vec3d p1 = c.add(right.multiply(Math.cos(a1) * r)).add(up.multiply(Math.sin(a1) * r));
            Vec3d p2 = c.add(right.multiply(Math.cos(a2) * r)).add(up.multiply(Math.sin(a2) * r));
            Mesh.solid(c, p1, p2, p2, color);
        }
    }

    private static Vec3d point(Vec3d c, Vec3d ax, Vec3d ay, double x, double y) {
        return c.add(ax.multiply(x)).add(ay.multiply(y));
    }

    // ---------------- Свечение ----------------
    /** Мягкое свечение по контуру тела: несколько всё более широких и прозрачных оболочек. */
    public static void glow(Vec3d base, List<ModelCapture.Part> parts, float time, float size, int color) {
        Vec3d camera = Mesh.camera();
        float pulse = 0.8f + 0.2f * (float) Math.sin(time * 3);
        double[] grow = {0.0, 0.045 * size, 0.1 * size};
        float[] alpha = {0.2f, 0.1f, 0.05f};
        double cy = 0;
        int count = 0;
        for (ModelCapture.Part part : parts) {
            if (part.layer().toString().contains("item")) continue;
            for (ModelCapture.Vertex[] q : part.quads()) {
                cy += q[0].pos().y;
                count++;
            }
        }
        if (count == 0) return;
        cy /= count;
        for (int layer = 0; layer < 3; layer++) {
            int col = Mesh.alpha(color, alpha[layer] * pulse);
            for (ModelCapture.Part part : parts) {
                if (part.layer().toString().contains("item")) continue;
                for (ModelCapture.Vertex[] q : part.quads()) {
                    Vec3d[] p = new Vec3d[4];
                    for (int i = 0; i < 4; i++) {
                        Vec3d v = q[i].pos();
                        // раздуваем от оси тела, чтобы оболочка обнимала силуэт
                        Vec3d out = new Vec3d(v.x, (v.y - cy) * 0.6, v.z);
                        if (out.lengthSquared() > 1e-6) v = v.add(out.normalize().multiply(grow[layer]));
                        Vec3d w = base.add(v);
                        Vec3d d = camera.subtract(w);
                        p[i] = d.lengthSquared() < 1e-6 ? w : w.add(d.normalize().multiply(0.012));
                    }
                    Mesh.glow(p[0], p[1], p[2], p[3], col, col, col, col);
                }
            }
        }
    }

    // ---------------- Плоские фигуры ----------------
    /** Многоугольник веером из точки (cx, cy) в плоскости right/up. */
    private static void flat(Vec3d o, Vec3d right, Vec3d up, double scale, double cx, double cy, double[] xs, double[] ys,
                             int color) {
        Vec3d c = o.add(right.multiply(cx * scale)).add(up.multiply(cy * scale));
        for (int i = 0; i < xs.length; i++) {
            int j = (i + 1) % xs.length;
            Vec3d a = o.add(right.multiply(xs[i] * scale)).add(up.multiply(ys[i] * scale));
            Vec3d b = o.add(right.multiply(xs[j] * scale)).add(up.multiply(ys[j] * scale));
            Mesh.solid(c, a, b, b, color);
        }
    }

    private static double[][] heartShape(boolean flip) {
        int n = 32;
        double[] xs = new double[n], ys = new double[n];
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n;
            xs[i] = 16 * Math.pow(Math.sin(t), 3) / 17.0;
            ys[i] = (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 17.0;
            if (flip) ys[i] = -ys[i];
        }
        return new double[][]{xs, ys};
    }

    private static final double[][] HEART = heartShape(false), SPADE = heartShape(true);

    private static double[][] circle(double r, double cx, double cy) {
        int n = 18;
        double[] xs = new double[n], ys = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = cx + Math.cos(Math.PI * 2 * i / n) * r;
            ys[i] = cy + Math.sin(Math.PI * 2 * i / n) * r;
        }
        return new double[][]{xs, ys};
    }

    /** Масть: 0 - черви, 1 - пики, 2 - бубны, 3 - трефы. */
    private static void suit(Vec3d o, Vec3d right, Vec3d up, double size, int kind, int color) {
        switch (kind) {
            case 0 -> flat(o, right, up, size, 0, 0.05, HEART[0], HEART[1], color);
            case 1 -> {
                flat(o, right, up, size, 0, -0.05, SPADE[0], SPADE[1], color);
                flat(o, right, up, size, 0, -0.7, new double[]{-0.28, 0.28, 0.05, -0.05}, new double[]{-0.95, -0.95, -0.3, -0.3}, color);
            }
            case 2 -> flat(o, right, up, size, 0, 0, new double[]{0, 0.62, 0, -0.62}, new double[]{0.95, 0, -0.95, 0}, color);
            default -> {
                double[][] a = circle(0.33, 0, 0.42), b = circle(0.33, -0.38, -0.08), c = circle(0.33, 0.38, -0.08);
                flat(o, right, up, size, 0, 0.42, a[0], a[1], color);
                flat(o, right, up, size, -0.38, -0.08, b[0], b[1], color);
                flat(o, right, up, size, 0.38, -0.08, c[0], c[1], color);
                flat(o, right, up, size, 0, -0.1, new double[]{-0.2, 0.2, 0.2, -0.2}, new double[]{0.2, 0.2, -0.1, -0.1}, color);
                flat(o, right, up, size, 0, -0.7, new double[]{-0.28, 0.28, 0.05, -0.05}, new double[]{-0.95, -0.95, -0.2, -0.2}, color);
            }
        }
    }

    /** Скруглённый прямоугольник hw x hh (половины размеров). */
    private static double[][] roundRect(double hw, double hh, double r) {
        int seg = 4;
        double[] xs = new double[4 * (seg + 1)], ys = new double[4 * (seg + 1)];
        double[][] c = {{hw - r, hh - r, 0}, {-hw + r, hh - r, 90}, {-hw + r, -hh + r, 180}, {hw - r, -hh + r, 270}};
        int k = 0;
        for (double[] cc : c) {
            for (int i = 0; i <= seg; i++) {
                double a = Math.toRadians(cc[2] + 90.0 * i / seg);
                xs[k] = cc[0] + Math.cos(a) * r;
                ys[k] = cc[1] + Math.sin(a) * r;
                k++;
            }
        }
        return new double[][]{xs, ys};
    }

    // ---------------- Карты ----------------
    private static final String[] RANKS = {"A", "K", "Q", "J", "10", "9"};

    /** Шесть маленьких игральных карт кружат вокруг всей модели на разной высоте и плавно переворачиваются. */
    public static void cards(Vec3d base, double h, double r, float time, float size, int color) {
        double w = 0.085 * size, hh = 0.12 * size;
        double[][] body = roundRect(w, hh, 0.018 * size), inner = roundRect(w - 0.007 * size, hh - 0.007 * size, 0.014 * size);
        double[][] back = roundRect(w - 0.016 * size, hh - 0.016 * size, 0.01 * size);
        Vec3d up = new Vec3d(0, 1, 0);
        int count = 6;
        for (int i = 0; i < count; i++) {
            // каждая карта на своей высоте, со своей скоростью и направлением
            double level = 0.12 + 0.8 * i / (count - 1.0);
            double dir = i % 2 == 0 ? 1 : -1;
            double a = dir * time * (0.8 + 0.15 * i) + i * 2.1;
            double radius = r * (0.95 + 0.2 * Math.sin(level * Math.PI)) + 0.08;
            Vec3d pos = base.add(Math.cos(a) * radius, h * level + Math.sin(time * 1.8 + i * 1.3) * 0.06, Math.sin(a) * radius);
            double flip = time * 1.6 + i * 0.9;
            Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a)), side = new Vec3d(-Math.sin(a), 0, Math.cos(a));
            Vec3d n = out.multiply(Math.cos(flip)).add(side.multiply(Math.sin(flip)));
            Vec3d right = n.multiply(-1).crossProduct(up).normalize();
            Vec3d tilt = up.add(n.multiply(0.15)).add(right.multiply(0.12 * Math.sin(time + i))).normalize();
            Vec3d front = pos.add(n.multiply(0.003)), rear = pos.subtract(n.multiply(0.003));
            Mesh.orb(pos, 0.2 * size, color, 0.14f);
            int suit = i % 4;
            boolean red = suit == 0 || suit == 2;
            int ink = red ? 0xFFD42A36 : 0xFF17171C;
            // лицо: серая кайма, белое поле, масть по центру и значение в углу
            flat(front, right, tilt, 1, 0, 0, body[0], body[1], 0xFFB9B9C0);
            flat(front.add(n.multiply(0.001)), right, tilt, 1, 0, 0, inner[0], inner[1], 0xFFFAFAF6);
            Vec3d face = front.add(n.multiply(0.002));
            suit(face.add(tilt.multiply(-hh * 0.1)), right, tilt, 0.045 * size, suit, ink);
            WorldText.add(RANKS[i % RANKS.length], face.add(right.multiply(-w * 0.55)).add(tilt.multiply(hh * 0.68)), right, tilt,
                    0.045 * size, ink);
            // рубашка цвета ESP
            Vec3d bRight = right.multiply(-1);
            flat(rear, bRight, tilt, 1, 0, 0, body[0], body[1], 0xFFF2F2F2);
            flat(rear.subtract(n.multiply(0.001)), bRight, tilt, 1, 0, 0, back[0], back[1], color);
            suit(rear.subtract(n.multiply(0.002)), bRight, tilt, 0.035 * size, 2, Mesh.alpha(0xFFFFFFFF, 0.55f));
        }
    }

    // ---------------- Атом ----------------
    /** Три наклонные орбиты с бегущими электронами. */
    public static void atom(Vec3d base, double h, double r, float time, float size, int color) {
        Vec3d c = base.add(0, h * 0.55, 0);
        double radius = (r * 1.2 + 0.15) * size;
        for (int k = 0; k < 3; k++) {
            double yaw = k * Math.PI / 3 + time * 0.25, tilt = Math.toRadians(62);
            Vec3d u = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
            Vec3d side = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3d v = side.multiply(Math.cos(tilt)).add(0, Math.sin(tilt), 0);
            Vec3d prev = null;
            for (int i = 0; i <= 40; i++) {
                double th = Math.PI * 2 * i / 40;
                Vec3d p = c.add(u.multiply(Math.cos(th) * radius)).add(v.multiply(Math.sin(th) * radius * 0.92));
                if (prev != null) Mesh.line(prev, p, 0.014 * size, Mesh.alpha(color, 0.45f), true);
                prev = p;
            }
            double e = time * 2.6 + k * 2.1;
            for (int j = 0; j < 12; j++) {
                double th = e - j * 0.07;
                Vec3d p = c.add(u.multiply(Math.cos(th) * radius)).add(v.multiply(Math.sin(th) * radius * 0.92));
                float f = 1 - j / 12f;
                Mesh.orb(p, 0.13 * size * f, color, f);
            }
        }
    }

    // ---------------- Сердца ----------------
    /** Сердечки поднимаются по спирали вокруг цели и тают. */
    public static void hearts(Vec3d base, double h, double r, float time, float size, int color) {
        Vec3d right = Mesh.right(), up = Mesh.up();
        int n = 9;
        for (int i = 0; i < n; i++) {
            double k = (time * 0.32 + i / (double) n) % 1.0;
            double a = i * Math.PI * 2 / n + time * 0.7;
            double rr = r * 1.15 + 0.08 * Math.sin(time * 2 + i);
            Vec3d p = base.add(Math.cos(a) * rr, 0.1 + k * h * 1.15, Math.sin(a) * rr);
            float fade = (float) Math.sin(k * Math.PI);
            double sz = 0.14 * size * (0.6 + 0.4 * fade);
            Mesh.orb(p, sz * 3, color, fade * 0.25f);
            // сердце слегка покачивается
            double wob = Math.sin(time * 3 + i) * 0.25;
            Vec3d rr2 = right.multiply(Math.cos(wob)).add(up.multiply(Math.sin(wob)));
            Vec3d uu2 = up.multiply(Math.cos(wob)).subtract(right.multiply(Math.sin(wob)));
            flat(p, rr2, uu2, sz, 0, 0.05, HEART[0], HEART[1], Mesh.alpha(color, fade * 0.95f));
        }
    }

    // ---------------- Молнии ----------------
    /**
     * Молнии: три изломанные дуги вокруг цели, вспыхивают по очереди. Каждая дуга - 3 опорные дуги,
     * каждый отрезок рекурсивно делится с шумовым смещением (излом) и редкими боковыми отростками.
     */
    public static void lightning(Vec3d base, double h, double r, float time, float size, int color, int hurtTime) {
        float flash = (float) Math.sin(Math.max(0, hurtTime) * Math.PI / 10.0) * 0.5f;
        int col = mixRgb(color, 0xFFFF3030, flash);
        double radius = r * 0.85 + 0.12;
        int cell = (int) (time * 6f);
        float cellFrac = time * 6f - cell;
        for (int bolt = 0; bolt < 3; bolt++) {
            float phase = time * 1.3f + bolt / 3f;
            int fc = (int) Math.floor(phase);
            float ff = phase - fc;
            float fadeIn = clamp01(ff / 0.08f), fadeOut = 1 - clamp01((ff - 0.42f) / 0.3f);
            float k = fadeIn * fadeOut * clamp01(0.55f + 0.45f * noise(bolt, 900, cell * 4));
            if (k <= 0.01f) continue;
            double bob = h * 0.16 * Math.sin(time * 1.7 + bolt * 2.1);
            double baseA = noise(bolt, 11, fc) * Math.PI;
            double arc = 0.6 + 0.5 * Math.abs(noise(bolt, 12, fc));
            double dir = noise(bolt, 13, fc) >= 0 ? 1 : -1;
            double startY = h * (0.85 + 0.05 * noise(bolt, 14, fc)), drop = h * 0.67;
            double br = radius * (1 + 0.12 * noise(bolt, 15, fc));
            double scroll = time * 0.9;
            Vec3d prev = null;
            for (int i = 0; i < 4; i++) {
                double t = i / 3.0;
                double a = baseA + scroll + dir * arc * Math.PI * 2 * t;
                Vec3d p = base.add(Math.cos(a) * br, startY - drop * t + bob, Math.sin(a) * br);
                if (prev != null) {
                    int seed = ((bolt * 131 + i) * 17 + fc * 101) | 1;
                    // широкое мягкое свечение и яркое ядро
                    split(prev, p, 4, 0.16 * size * k, Mesh.alpha(col, 0.4f * k), Mesh.alpha(col, 0.4f * k), seed, 0, cell, cellFrac);
                    split(prev, p, 4, 0.055 * size * k, Mesh.alpha(col, k), Mesh.alpha(col, k), seed, 0, cell, cellFrac);
                }
                prev = p;
            }
        }
    }

    private static void split(Vec3d a, Vec3d b, int depth, double w, int ca, int cb, int seed, int level, int cell, float cf) {
        Vec3d d = b.subtract(a);
        double len = d.length();
        if (depth <= 0 || len < 1e-4) {
            Mesh.softLine(a, b, w, w, ca, cb);
            return;
        }
        Vec3d dir = d.multiply(1 / len);
        Vec3d ref = Math.abs(dir.y) >= 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d p1 = dir.crossProduct(ref);
        p1 = p1.lengthSquared() < 1e-10 ? new Vec3d(1, 0, 0) : p1.normalize();
        Vec3d p2 = dir.crossProduct(p1);
        float h1 = smooth(seed, 0, cell, cf), h2 = smooth(seed, 1, cell, cf);
        Vec3d mid = a.add(b).multiply(0.5).add(p1.multiply(h1 * len * 0.3)).add(p2.multiply(h2 * len * 0.3));
        int cm = Mesh.alpha(ca, ((((ca >>> 24) & 255) + ((cb >>> 24) & 255)) / 2f) / 255f);
        split(a, mid, depth - 1, w, ca, cm, seed * 2 + 7, level, cell, cf);
        split(mid, b, depth - 1, w, cm, cb, seed * 2 + 9, level, cell, cf);
        if (level < 2 && depth >= 2 && smooth(seed, 2, cell, cf) > 0.45f) { // боковой отросток, тает к концу
            float b1 = smooth(seed, 3, cell, cf), b2 = smooth(seed, 4, cell, cf);
            Vec3d bd = dir.multiply(0.4).add(p1.multiply(b1)).add(p2.multiply(b2));
            if (bd.lengthSquared() < 1e-10) bd = dir;
            Vec3d end = mid.add(bd.normalize().multiply(len * 0.75));
            int cs = Mesh.alpha(cm, (((cm >>> 24) & 255) / 255f) * 0.7f);
            split(mid, end, Math.min(depth - 1, 3), w * 0.55, cs, Mesh.alpha(cm, 0), seed * 3 + 13, level + 1, cell, cf);
        }
    }

    private static float noise(int a, int b, int c) {
        int x = a * 374761393 + b * 668265263 + c * 1274126177;
        x = (x ^ x >>> 13) * 1274126177;
        x ^= x >>> 16;
        return (x & 65535) / 32768f - 1f;
    }

    private static float smooth(int a, int b, int cell, float t) {
        float f = noise(a, b, cell * 4), g = noise(a, b, (cell + 1) * 4);
        return f + (g - f) * t * t * (3 - 2 * t);
    }

    private static float clamp01(float v) { return Math.max(0, Math.min(1, v)); }

    private static int mixRgb(int c, int d, float k) {
        k = clamp01(k);
        int r = (int) (((c >> 16) & 255) + (((d >> 16) & 255) - ((c >> 16) & 255)) * k);
        int g = (int) (((c >> 8) & 255) + (((d >> 8) & 255) - ((c >> 8) & 255)) * k);
        int b = (int) ((c & 255) + ((d & 255) - (c & 255)) * k);
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }
}
