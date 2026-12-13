package dev.overvisuals.visual;

import dev.overvisuals.core.Modules;
import dev.overvisuals.ui.Draw;
import dev.overvisuals.ui.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Бильярд, который видите только вы. Стол из маленьких кубиков ставится перед игроком,
 * кий целится туда, куда вы смотрите; удерживайте ЛКМ для силы, отпустите для удара.
 */
public final class Pool {
    /** Размеры в блоках: игровое поле L x W, радиус шара R, высота сукна H. */
    private static final double L = 3.0, W = 1.5, R = 0.05, H = 0.85;
    private static final double CUSHION = 0.06, RAIL = 0.2;

    private static final class Ball {
        final int n;
        double u, w, vu, vw;
        boolean in;
        float sink = -1;
        double pu, pw, su, sw;
        final Quaternionf spin = new Quaternionf();

        Ball(int n, double u, double w) {
            this.n = n;
            this.u = u;
            this.w = w;
            spin.rotationXYZ(n * 1.3f, n * 0.7f, n * 2.1f);
        }

        double speed() { return Math.sqrt(vu * vu + vw * vw); }
    }

    private static final int[] COLORS = {0xFFF6F3E8, 0xFFF2C200, 0xFF1E4FB8, 0xFFD0201A, 0xFF5B2A86, 0xFFF07818,
            0xFF0E7A3A, 0xFF7A1E1E, 0xFF151515};
    private static final double[][] POCKETS = {
            {-L / 2 - 0.03, -W / 2 - 0.03, 0.115}, {L / 2 + 0.03, -W / 2 - 0.03, 0.115},
            {-L / 2 - 0.03, W / 2 + 0.03, 0.115}, {L / 2 + 0.03, W / 2 + 0.03, 0.115},
            {0, -W / 2 - 0.05, 0.1}, {0, W / 2 + 0.05, 0.1}};

    private static final List<Ball> BALLS = new ArrayList<>();
    private static Vec3d origin;
    private static Quaternionf rot;
    private static Vec3d axisU, axisW;
    private static boolean charging;
    private static float power, charge, strike = -1, lastPull, rerack = -1;
    private static double aimU = 1, aimW;
    private static boolean aiming;
    private static long last = System.nanoTime();

    public static void reset() {
        origin = null;
        BALLS.clear();
        charging = false;
        aiming = false;
    }

    /** Пока вы целитесь, ЛКМ не уходит в игру (не ломает блоки и не бьёт). */
    public static boolean blocking() { return Modules.POOL.enabled && aiming; }

    private static void place(MinecraftClient mc) {
        Vec3d look = mc.player.getRotationVector();
        Vec3d ex = new Vec3d(look.x, 0, look.z);
        ex = ex.lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : ex.normalize();
        origin = mc.player.getEntityPos().add(ex.multiply(L / 2 + CUSHION + RAIL + 0.8));
        rot = Shapes.look(ex);
        axisU = ex;
        axisW = Shapes.dir(rot, 1, 0, 0);
        rack();
    }

    private static void rack() {
        BALLS.clear();
        BALLS.add(new Ball(0, -L / 4, 0));
        int[] order = {1, 9, 2, 10, 8, 3, 11, 4, 12, 5, 13, 6, 14, 7, 15};
        int k = 0;
        for (int row = 0; row < 5; row++) {
            for (int j = 0; j <= row; j++) {
                double u = L / 4 + row * R * Math.sqrt(3) * 1.01;
                double w = (j - row / 2.0) * R * 2.02;
                BALLS.add(new Ball(order[k++], u, w));
            }
        }
        rerack = -1;
    }

    private static Vec3d world(double u, double w, double y) {
        return origin.add(axisU.multiply(u)).add(axisW.multiply(w)).add(0, y, 0);
    }

    private static Ball cue() {
        for (Ball b : BALLS) if (b.n == 0) return b;
        return null;
    }

    private static boolean stopped() {
        for (Ball b : BALLS) if (!b.in && (b.sink >= 0 || b.speed() > 0)) return false;
        return true;
    }

    public static void render(MinecraftClient mc) {
        long now = System.nanoTime();
        float dt = mc.isPaused() ? 0 : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        if (!Modules.POOL.enabled || mc.player == null) {
            if (origin != null) reset();
            return;
        }
        if (origin == null) place(mc);
        if (mc.player.getEntityPos().squaredDistanceTo(origin) > 96 * 96) return;

        int steps = 8;
        for (int i = 0; i < steps; i++) physics(dt / steps);
        rules(dt);
        input(mc, dt);
        drawTable();
        for (Ball b : BALLS) if (!b.in) drawBall(b);
        drawCue(mc);
    }

    // ---------------- Физика ----------------
    private static void physics(float dt) {
        if (dt <= 0) return;
        for (Ball b : BALLS) {
            if (b.in) continue;
            if (b.sink >= 0) {
                b.sink += dt;
                if (b.sink > 0.35f) {
                    b.in = true;
                    b.vu = b.vw = 0;
                }
                continue;
            }
            double s = b.speed();
            if (s <= 0) continue;
            b.u += b.vu * dt;
            b.w += b.vw * dt;
            // качение по сукну: постоянное торможение и немного сопротивления
            double ns = Math.max(0, s - 0.42 * dt) * (1 - 0.18 * dt);
            if (ns < 0.012) ns = 0;
            b.vu *= ns / s;
            b.vw *= ns / s;
            Vec3d v = axisU.multiply(b.vu).add(axisW.multiply(b.vw));
            Vec3d axis = new Vec3d(0, 1, 0).crossProduct(v);
            if (axis.lengthSquared() > 1e-10) {
                axis = axis.normalize();
                float angle = (float) (s * dt / R);
                b.spin.premul(new Quaternionf().rotationAxis(angle, (float) axis.x, (float) axis.y, (float) axis.z));
            }
            if (pocket(b)) continue;
            double maxU = L / 2 - R, maxW = W / 2 - R;
            if (Math.abs(b.u) > maxU) {
                b.u = Math.signum(b.u) * maxU;
                cushionHit(b, Math.abs(b.vu));
                b.vu = -b.vu * 0.76;
                b.vw *= 0.94;
            }
            if (Math.abs(b.w) > maxW) {
                b.w = Math.signum(b.w) * maxW;
                cushionHit(b, Math.abs(b.vw));
                b.vw = -b.vw * 0.76;
                b.vu *= 0.94;
            }
        }
        for (int i = 0; i < BALLS.size(); i++) {
            Ball a = BALLS.get(i);
            if (a.in || a.sink >= 0) continue;
            for (int j = i + 1; j < BALLS.size(); j++) {
                Ball c = BALLS.get(j);
                if (c.in || c.sink >= 0) continue;
                double du = a.u - c.u, dw = a.w - c.w, d = Math.sqrt(du * du + dw * dw);
                if (d >= 2 * R || d < 1e-9) continue;
                double nu = du / d, nw = dw / d;
                double push = (2 * R - d) / 2;
                a.u += nu * push;
                a.w += nw * push;
                c.u -= nu * push;
                c.w -= nw * push;
                double rel = (a.vu - c.vu) * nu + (a.vw - c.vw) * nw;
                if (rel >= 0) continue;
                double j2 = -(1 + 0.95) * rel / 2;
                a.vu += j2 * nu;
                a.vw += j2 * nw;
                c.vu -= j2 * nu;
                c.vw -= j2 * nw;
                Sounds.play("click", volume() * (float) Math.min(1, -rel / 3));
            }
        }
    }

    private static boolean pocket(Ball b) {
        for (double[] p : POCKETS) {
            double du = b.u - p[0], dw = b.w - p[1];
            if (du * du + dw * dw < p[2] * p[2]) {
                b.sink = 0;
                b.su = b.u;
                b.sw = b.w;
                b.pu = p[0];
                b.pw = p[1];
                Sounds.play("pocket", volume());
                return true;
            }
        }
        return false;
    }

    private static void cushionHit(Ball b, double speed) {
        if (speed > 0.15) Sounds.play("cushion", volume() * (float) Math.min(1, speed / 3));
    }

    private static float volume() { return Modules.POOL.f("volume") / 100f; }

    /** Возврат битка, новая партия после того как забиты все шары или чёрная восьмёрка. */
    private static void rules(float dt) {
        if (rerack >= 0) {
            rerack += dt;
            if (rerack > 2.5f) rack();
            return;
        }
        boolean eight = false, all = true;
        for (Ball b : BALLS) {
            if (b.n == 8 && b.in) eight = true;
            if (b.n != 0 && !b.in) all = false;
        }
        if (eight || all) {
            rerack = 0;
            return;
        }
        Ball cue = cue();
        if (cue != null && cue.in && stopped()) {
            cue.in = false;
            cue.sink = -1;
            cue.u = -L / 4;
            cue.w = 0;
            cue.vu = cue.vw = 0;
            for (int tries = 0; tries < 40 && blocked(cue); tries++) cue.w += (tries % 2 == 0 ? 1 : -1) * R * 2.2 * (tries / 2 + 1);
        }
    }

    private static boolean blocked(Ball cue) {
        for (Ball b : BALLS) {
            if (b == cue || b.in) continue;
            double du = b.u - cue.u, dw = b.w - cue.w;
            if (du * du + dw * dw < 4 * R * R) return true;
        }
        return false;
    }

    // ---------------- Управление ----------------
    private static void input(MinecraftClient mc, float dt) {
        Ball cue = cue();
        Vec3d look = mc.player.getRotationVector();
        double lu = look.dotProduct(axisU), lw = look.dotProduct(axisW), len = Math.sqrt(lu * lu + lw * lw);
        if (len > 1e-4) {
            aimU = lu / len;
            aimW = lw / len;
        }
        aiming = cue != null && !cue.in && cue.sink < 0 && stopped() && rerack < 0 && mc.currentScreen == null
                && mc.player.getEntityPos().add(0, 1, 0).distanceTo(world(cue.u, cue.w, H)) < 4.5;
        if (strike >= 0) strike += dt;
        boolean pressed = mc.options.attackKey.isPressed();
        if (aiming && pressed) {
            charging = true;
            charge += dt;
            double k = (charge / 1.3) % 2;
            power = (float) (k < 1 ? k : 2 - k);
        } else if (charging) {
            charging = false;
            if (aiming) {
                double speed = 0.35 + power * 6.5;
                cue.vu = aimU * speed;
                cue.vw = aimW * speed;
                lastPull = 0.06f + power * 0.45f;
                strike = 0;
                Sounds.play("cue", volume() * (0.4f + power * 0.6f));
            }
            charge = 0;
            power = 0;
        }
    }

    // ---------------- Отрисовка ----------------
    private static final int FELT = 0xFF1C6B38, CUSH = 0xFF175A2E, WOOD_A = 0xFF5E3518, WOOD_B = 0xFF6B3E1D,
            WOOD_DARK = 0xFF35200E, LEATHER = 0xFF2B1A10;

    private static final Mesh.Cache TABLE_CACHE = new Mesh.Cache();

    private static void drawTable() {
        Mesh.cached(TABLE_CACHE, java.util.List.of(origin, axisU), Pool::buildTable);
    }

    private static void buildTable() {
        double hu = L / 2, hw = W / 2, in = CUSHION, out = CUSHION + RAIL;
        // сукно и короб под ним
        Shapes.box(origin, rot, -hw - in, H - 0.08, -hu - in, hw + in, H, hu + in, FELT);
        Shapes.rbox(origin, rot, -hw - out + 0.04, H - 0.3, -hu - out + 0.04, hw + out - 0.04, H - 0.07,
                hu + out - 0.04, 0.03, WOOD_DARK);
        // борта (резиновые подушки) между лузами
        double gap = 0.11;
        for (int s = -1; s <= 1; s += 2) {
            cushion(-hw - in, hw + in, s, -hu + gap, -gap, true);
            cushion(-hw - in, hw + in, s, gap, hu - gap, true);
            cushion(-hu - in, hu + in, s, -hw + gap, hw - gap, false);
        }
        // деревянная рама из маленьких кубиков
        double c = 0.09;
        int i = 0;
        for (double w = -hw - out; w < hw + out - 1e-6; w += c) {
            int j = 0;
            for (double u = -hu - out; u < hu + out - 1e-6; u += c, j++) {
                double mw = w + c / 2, mu = u + c / 2;
                boolean inner = Math.abs(mw) < hw + in && Math.abs(mu) < hu + in;
                if (inner || nearPocket(mu, mw, 0.12)) continue;
                int color = (i + j) % 2 == 0 ? WOOD_A : WOOD_B;
                Shapes.box(origin, rot, w, H - 0.07, u, w + c, H + 0.045, u + c, color);
            }
            i++;
        }
        // метки-ромбики на раме
        for (int s = -1; s <= 1; s += 2) {
            for (int k = -3; k <= 3; k++) {
                if (k == 0) continue;
                pearl(s * (hw + in + RAIL / 2), k * L / 8);
            }
            for (int k = -1; k <= 1; k++) pearl(k * W / 4, s * (hu + in + RAIL / 2));
        }
        // лузы: чёрная дыра, кожаный ободок и сетка снизу
        for (double[] p : POCKETS) {
            Vec3d top = Shapes.point(origin, rot, p[1], 0, p[0]);
            Quaternionf up = Shapes.look(new Vec3d(0, 1, 0));
            Shapes.lathe(top, up, new double[]{H - 0.22, H + 0.047}, new double[]{0.095, 0.095}, 16, 0xFF050505);
            Shapes.torus(top.add(0, H + 0.047, 0), new Quaternionf(), 0.1, 0.02, 16, LEATHER);
            Shapes.lathe(top, up, new double[]{H - 0.5, H - 0.42, H - 0.22}, new double[]{0.0, 0.07, 0.095}, 10,
                    0xFF3A3A36);
        }
        // ножки из кубиков
        for (int s = -1; s <= 1; s += 2) {
            for (int t = -1; t <= 1; t += 2) {
                double lw = s * (hw - 0.05), lu = t * (hu - 0.35);
                double size = 0.18;
                for (double y = 0.06; y < H - 0.3; y += size) {
                    int color = ((int) (y / size)) % 2 == 0 ? WOOD_A : WOOD_B;
                    Shapes.box(origin, rot, lw - size / 2, y, lu - size / 2, lw + size / 2,
                            Math.min(y + size, H - 0.3), lu + size / 2, color);
                }
                Shapes.rbox(origin, rot, lw - 0.13, 0, lu - 0.13, lw + 0.13, 0.07, lu + 0.13, 0.02, WOOD_DARK);
            }
        }
    }

    private static void cushion(double a1, double a2, int side, double from, double to, boolean longSide) {
        double edge = longSide ? W / 2 : L / 2;
        double p1 = side * edge, p2 = side * (edge + CUSHION);
        double lo = Math.min(p1, p2), hi = Math.max(p1, p2);
        if (longSide) Shapes.rbox(origin, rot, lo, H, from, hi, H + 0.04, to, 0.012, CUSH);
        else Shapes.rbox(origin, rot, from, H, lo, to, H + 0.04, hi, 0.012, CUSH);
    }

    private static void pearl(double w, double u) {
        Shapes.ball(origin, rot, w, H + 0.05, u, 0.022, 0.008, 0.022, 8, 0xFFF0EBDD);
    }

    private static boolean nearPocket(double u, double w, double r) {
        for (double[] p : POCKETS) {
            double du = u - p[0], dw = w - p[1];
            if (du * du + dw * dw < r * r) return true;
        }
        return false;
    }

    private static void drawBall(Ball b) {
        double u = b.u, w = b.w, y = H + R;
        if (b.sink >= 0) {
            float k = Math.min(1, b.sink / 0.35f);
            u = b.su + (b.pu - b.su) * Math.min(1, k * 1.6);
            w = b.sw + (b.pw - b.sw) * Math.min(1, k * 1.6);
            y -= k * k * 0.25;
        }
        Vec3d c = world(u, w, y);
        // мягкая тень на сукне
        if (b.sink < 0) {
            // непрозрачная тень (полупрозрачная пропускала бы сквозь сукно текстуры мира)
            Vec3d s = world(u + 0.012, w + 0.012, H + 0.002);
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12, e = Math.PI * 2 * (i + 1) / 12;
                Mesh.solid(s, s.add(Math.cos(a) * R * 1.15, 0, Math.sin(a) * R * 1.15),
                        s.add(Math.cos(e) * R * 1.15, 0, Math.sin(e) * R * 1.15), s, 0xFF0E3D1F);
                Mesh.solid(s.add(0, 0.0005, 0), s.add(Math.cos(a) * R * 0.75, 0.0005, Math.sin(a) * R * 0.75),
                        s.add(Math.cos(e) * R * 0.75, 0.0005, Math.sin(e) * R * 0.75), s.add(0, 0.0005, 0), 0xFF0A2E17);
            }
        }
        int color = b.n == 0 ? COLORS[0] : COLORS[b.n > 8 ? b.n - 8 : b.n];
        boolean stripe = b.n > 8;
        int lon = 14, lat = 9;
        for (int i = 0; i < lat; i++) {
            double a = Math.PI * i / lat - Math.PI / 2, e = Math.PI * (i + 1) / lat - Math.PI / 2;
            double mid = (a + e) / 2;
            int col;
            if (b.n == 0) col = COLORS[0];
            else if (mid > 1.2) col = 0xFF1A1A1A;                // номер
            else if (mid > 0.85) col = COLORS[0];                // белый кружок под номером
            else if (stripe) col = Math.abs(mid) < 0.55 ? color : COLORS[0];
            else col = color;
            for (int j = 0; j < lon; j++) {
                double p = Math.PI * 2 * j / lon, q = Math.PI * 2 * (j + 1) / lon;
                Mesh.shaded(on(c, b.spin, a, p), on(c, b.spin, a, q), on(c, b.spin, e, q), on(c, b.spin, e, p), col, c);
            }
        }
        // блик
        Mesh.orb(c.add(-0.015, R * 0.75, -0.015), R * 0.5, 0xFFFFFF, 0.35f);
    }

    private static Vec3d on(Vec3d c, Quaternionf spin, double lat, double lon) {
        Vector3f v = spin.transform(new Vector3f((float) (Math.cos(lat) * Math.cos(lon) * R),
                (float) (Math.sin(lat) * R), (float) (Math.cos(lat) * Math.sin(lon) * R)));
        return c.add(v.x, v.y, v.z);
    }

    private static void drawCue(MinecraftClient mc) {
        Ball cue = cue();
        if (cue == null || cue.in) return;
        double pull;
        if (aiming && strike < 0) pull = charging ? 0.06 + power * 0.45 : 0.06;
        else if (strike >= 0 && strike < 0.5f) {
            float k = Math.min(1, strike / 0.07f);
            pull = lastPull + (-0.03 - lastPull) * k;
            if (strike > 0.3f) pull = -0.03 + (strike - 0.3f) * 1.5;
        } else {
            strike = -1;
            return;
        }
        if (!aiming && strike < 0) return;
        Vec3d dir = axisU.multiply(aimU).add(axisW.multiply(aimW));
        if (strike >= 0) dir = axisU.multiply(lastU).add(axisW.multiply(lastW));
        else {
            lastU = aimU;
            lastW = aimW;
        }
        Vec3d ball = world(cue.u, cue.w, H + R);
        Vec3d tip = ball.subtract(dir.multiply(R + 0.012 + pull)).add(0, 0.01, 0);
        Vec3d butt = tip.subtract(dir.multiply(1.45)).add(0, 0.16, 0);
        Quaternionf q = Shapes.look(tip.subtract(butt));
        double len = tip.distanceTo(butt);
        double k = len / 1.45;
        Shapes.lathe(butt, q, new double[]{0, 0.01 * k, 0.05 * k}, new double[]{0.0, 0.029, 0.029}, 12, 0xFF151515);
        Shapes.lathe(butt, q, new double[]{0.05 * k, 0.3 * k}, new double[]{0.029, 0.026}, 12, 0xFF3B1E0C);
        Shapes.lathe(butt, q, new double[]{0.3 * k, 0.62 * k}, new double[]{0.026, 0.023}, 12, 0xFF2A2A2A);
        Shapes.lathe(butt, q, new double[]{0.62 * k, 0.7 * k}, new double[]{0.023, 0.022}, 12, 0xFFEDE3C8);
        Shapes.lathe(butt, q, new double[]{0.7 * k, 0.78 * k}, new double[]{0.022, 0.021}, 12, 0xFF3B1E0C);
        Shapes.lathe(butt, q, new double[]{0.78 * k, 1.39 * k}, new double[]{0.021, 0.0135}, 12, 0xFFE2C48E);
        Shapes.lathe(butt, q, new double[]{1.39 * k, 1.44 * k}, new double[]{0.0135, 0.013}, 12, 0xFFF4F2EC);
        Shapes.lathe(butt, q, new double[]{1.44 * k, 1.45 * k, len}, new double[]{0.013, 0.0125, 0.0}, 12, 0xFF2E5FB0);

        if (!aiming) return;
        guide(cue, dir);
    }

    private static double lastU = 1, lastW;

    /** Шкала силы удара внизу экрана. */
    public static void hud(DrawContext ctx, MinecraftClient mc) {
        if (!Modules.POOL.enabled || !charging || !aiming) return;
        float s = Math.max(0.75f, mc.getWindow().getFramebufferHeight() / 720f);
        float w = 220 * s, h = 14 * s;
        float x = (mc.getWindow().getFramebufferWidth() - w) / 2f;
        float y = mc.getWindow().getFramebufferHeight() * 0.62f;
        Fonts.Atlas f = Fonts.get(Math.round(14 * s));
        String label = "Сила удара " + Math.round(power * 100) + "%";
        Draw.begin(ctx);
        Draw.round(ctx, x - 6 * s, y - f.lineHeight - 12 * s, w + 12 * s, h + f.lineHeight + 18 * s, 9 * s, 0xC80B0B0C);
        Draw.text(ctx, f, label, x + (w - f.width(label)) / 2f, y - f.lineHeight - 6 * s, 0xFFF5F5F5);
        Draw.round(ctx, x, y, w, h, h / 2, 0xFF2A2A2E);
        int col = power < 0.5f ? 0xFF4CD964 : power < 0.8f ? 0xFFF2C230 : 0xFFF0453A;
        if (power > 0.01f) Draw.round(ctx, x, y, Math.max(h, w * power), h, h / 2, col);
        Draw.end(ctx);
    }

    /** Пунктир прицела до первого шара или борта и "призрачный" шар в точке касания. */
    private static void guide(Ball cue, Vec3d dir) {
        double best = 6;
        Ball target = null;
        for (Ball b : BALLS) {
            if (b == cue || b.in || b.sink >= 0) continue;
            double fu = b.u - cue.u, fw = b.w - cue.w;
            double along = fu * aimU + fw * aimW;
            if (along <= 0) continue;
            double side2 = fu * fu + fw * fw - along * along;
            if (side2 > 4 * R * R) continue;
            double t = along - Math.sqrt(4 * R * R - side2);
            if (t < best) {
                best = t;
                target = b;
            }
        }
        double wallU = aimU > 1e-6 ? (L / 2 - R - cue.u) / aimU : aimU < -1e-6 ? (-L / 2 + R - cue.u) / aimU : 9;
        double wallW = aimW > 1e-6 ? (W / 2 - R - cue.w) / aimW : aimW < -1e-6 ? (-W / 2 + R - cue.w) / aimW : 9;
        if (target == null) best = Math.min(best, Math.min(wallU, wallW));
        double y = H + 0.004;
        for (double t = R; t < best; t += 0.08) {
            double e = Math.min(best, t + 0.045);
            Mesh.line(world(cue.u + aimU * t, cue.w + aimW * t, y), world(cue.u + aimU * e, cue.w + aimW * e, y),
                    0.012, 0x99FFFFFF, true);
        }
        double gu = cue.u + aimU * best, gw = cue.w + aimW * best;
        for (int i = 0; i < 20; i++) {
            double a = Math.PI * 2 * i / 20, e = Math.PI * 2 * (i + 1) / 20;
            Mesh.line(world(gu + Math.cos(a) * R, gw + Math.sin(a) * R, y), world(gu + Math.cos(e) * R, gw + Math.sin(e) * R, y),
                    0.008, 0xB0FFFFFF, true);
        }
        if (target != null) {
            double nu = target.u - gu, nw = target.w - gw, n = Math.sqrt(nu * nu + nw * nw);
            if (n > 1e-6) {
                nu /= n;
                nw /= n;
                Mesh.line(world(target.u, target.w, y), world(target.u + nu * 0.4, target.w + nw * 0.4, y), 0.012,
                        0x80FFD040, true);
            }
        }
    }
}
