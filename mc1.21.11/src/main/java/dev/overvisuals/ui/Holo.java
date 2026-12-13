package dev.overvisuals.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

/**
 * Объёмное меню в мире: окно - плита с толщиной, висит перед игроком и не привязано к экрану, взгляд (центр экрана) - указатель,
 * мышь крутит камеру как в игре, ЛКМ/ПКМ нажимают рукой (с взмахом).
 * Всё окно рисуется как обычно, а потом каждая его вершина проецируется с плоскости в мире на экран.
 */
public final class Holo {
    private Holo() { }

    /** Включён ли объёмный вид в мире в настройках меню. */
    public static boolean enabled() {
        return dev.overvisuals.core.Modules.MENU.i("view") == 0 && MinecraftClient.getInstance().player != null;
    }

    /** Сейчас рисуется окно для вида в мире (жидкое стекло и тени в этот момент выключены). */
    public static boolean drawing;
    private static final double THICK = 0.1;
    /** Ближе этого к глазам окно обрезается (как ближняя плоскость камеры). */
    private static final double NEAR = 0.06;
    private static final double DIST = 1.45;

    // плоскость окна в мире (центр, вправо, вверх, нормаль) и метров на пиксель
    private static Vec3d anchor = Vec3d.ZERO, right = Vec3d.ZERO, up = Vec3d.ZERO, normal = Vec3d.ZERO;
    private static double k;
    // камера этого кадра
    private static Vec3d eye = Vec3d.ZERO, fwd = Vec3d.ZERO, cRight = Vec3d.ZERO, cUp = Vec3d.ZERO;
    private static float pw, ph, focal, unfold = 1;
    private static double lastX = Double.NaN, lastY;
    private static boolean grabbed;

    private static Vec3d look(float yaw, float pitch) {
        float p = pitch * MathHelper.RADIANS_PER_DEGREE, y = -yaw * MathHelper.RADIANS_PER_DEGREE;
        float cp = MathHelper.cos(p);
        return new Vec3d(MathHelper.sin(y) * cp, -MathHelper.sin(p), MathHelper.cos(y) * cp);
    }

    private static float fov() {
        return MinecraftClient.getInstance().options.getFov().getValue();
    }

    /** При открытии меню: окно встаёт перед глазами. */
    public static void open() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        pw = mc.getWindow().getFramebufferWidth();
        ph = mc.getWindow().getFramebufferHeight();
        Vec3d e = mc.player.getCameraPosVec(dev.overvisuals.Compat.tickDelta());
        Vec3d l = look(mc.player.getYaw(), MathHelper.clamp(mc.player.getPitch(), -35, 35));
        anchor = e.add(l.multiply(DIST));
        right = l.crossProduct(new Vec3d(0, 1, 0)).normalize();
        up = right.crossProduct(l).normalize();
        normal = l.multiply(-1);
        focal = (float) (ph / 2 / Math.tan(Math.toRadians(fov()) / 2));
        k = 0.9 * DIST / focal;
        lastX = Double.NaN;
    }

    /** Курсор прячется и мышь крутит камеру. */
    public static void grab() {
        MinecraftClient mc = MinecraftClient.getInstance();
        GLFW.glfwSetInputMode(mc.getWindow().getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        grabbed = true;
        lastX = Double.NaN;
    }

    public static void release() {
        if (!grabbed) return;
        grabbed = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        long h = mc.getWindow().getHandle();
        GLFW.glfwSetInputMode(h, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        GLFW.glfwSetCursorPos(h, mc.getWindow().getWidth() / 2.0, mc.getWindow().getHeight() / 2.0);
    }

    /** Каждый кадр: поворот камеры мышью (как в игре) и камера для проекции. */
    public static void frame(float openAnim) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        pw = mc.getWindow().getFramebufferWidth();
        ph = mc.getWindow().getFramebufferHeight();
        focal = (float) (ph / 2 / Math.tan(Math.toRadians(fov()) / 2));
        unfold = Math.max(0.02f, openAnim);
        if (grabbed) {
            double x = mc.mouse.getX(), y = mc.mouse.getY();
            if (!Double.isNaN(lastX)) {
                double d = mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2, f = d * d * d * 8.0;
                double dx = (x - lastX) * f, dy = (y - lastY) * f * (dev.overvisuals.Compat.invertY() ? -1 : 1);
                if (dx != 0 || dy != 0) mc.player.changeLookDirection(dx, dy);
            }
            lastX = x;
            lastY = y;
        }
        eye = mc.player.getCameraPosVec(dev.overvisuals.Compat.tickDelta());
        fwd = look(mc.player.getYaw(), mc.player.getPitch());
        Vec3d r = fwd.crossProduct(new Vec3d(0, 1, 0));
        cRight = r.lengthSquared() < 1e-6 ? new Vec3d(1, 0, 0) : r.normalize();
        cUp = cRight.crossProduct(fwd).normalize();
    }

    /** Точка окна (пиксели экрана) в мире. */
    private static Vec3d world(float x, float y) {
        return anchor.add(right.multiply((x - pw / 2) * k)).add(up.multiply(-(y - ph / 2) * k * unfold));
    }

    /** Точка окна -> экран. false, если точка за спиной. */
    public static boolean project(float x, float y, float[] out, int o) {
        Vec3d rel = world(x, y).subtract(eye);
        double d = rel.dotProduct(fwd);
        if (d < NEAR * 0.7) return false;
        out[o] = (float) (pw / 2 + rel.dotProduct(cRight) / d * focal);
        out[o + 1] = (float) (ph / 2 - rel.dotProduct(cUp) / d * focal);
        return true;
    }

    /** Глубина точки окна линейна по x и y: d = a*x + b*y + c. Возвращает {a, b, c - NEAR} для отсечения. */
    public static float[] near() {
        double a = k * right.dotProduct(fwd), b = -k * unfold * up.dotProduct(fwd);
        double c = anchor.subtract(eye).dotProduct(fwd) - a * pw / 2 - b * ph / 2;
        return new float[]{(float) a, (float) b, (float) (c - NEAR)};
    }

    /** Отсекает многоугольник (x, y по 2 числа) по ближней плоскости. null - целиком за камерой. */
    public static float[] clip(float[] xy) {
        float[] pl = near();
        int n = xy.length / 2;
        float[] out = new float[(n + 2) * 2];
        int m = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float da = pl[0] * xy[i * 2] + pl[1] * xy[i * 2 + 1] + pl[2], db = pl[0] * xy[j * 2] + pl[1] * xy[j * 2 + 1] + pl[2];
            if (da >= 0) { out[m * 2] = xy[i * 2]; out[m * 2 + 1] = xy[i * 2 + 1]; m++; }
            if ((da >= 0) != (db >= 0)) {
                float t = da / (da - db);
                out[m * 2] = xy[i * 2] + (xy[j * 2] - xy[i * 2]) * t;
                out[m * 2 + 1] = xy[i * 2 + 1] + (xy[j * 2 + 1] - xy[i * 2 + 1]) * t;
                m++;
            }
        }
        return m < 3 ? null : java.util.Arrays.copyOf(out, m * 2);
    }

    /** Ходьба с открытым меню: клавиши движения читаются напрямую. */
    public static void move(boolean allowed) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var o = mc.options;
        for (net.minecraft.client.option.KeyBinding kb : new net.minecraft.client.option.KeyBinding[]{
                o.forwardKey, o.backKey, o.leftKey, o.rightKey, o.jumpKey, o.sneakKey, o.sprintKey}) {
            var key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(kb);
            boolean down = allowed && key.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM
                    && key.getCode() >= 0 && dev.overvisuals.Compat.keyDown(key.getCode());
            kb.setPressed(down);
        }
    }

    /** Куда на окне смотрит игрок (пиксели окна), или null, если мимо. */
    public static float[] pointer() {
        double denom = fwd.dotProduct(normal);
        if (Math.abs(denom) < 1e-6) return null;
        double t = anchor.subtract(eye).dotProduct(normal) / denom;
        if (t <= 0) return null;
        Vec3d hit = eye.add(fwd.multiply(t)).subtract(anchor);
        return new float[]{(float) (pw / 2 + hit.dotProduct(right) / k), (float) (ph / 2 - hit.dotProduct(up) / (k * unfold))};
    }

    /** Скруглённый прямоугольник окна по контуру (по часовой), в пикселях окна. */
    private static float[] outline(float x, float y, float w, float h, float r) {
        int seg = 6;
        float[] out = new float[4 * (seg + 1) * 2];
        float[][] c = {{x + w - r, y + r, -90}, {x + w - r, y + h - r, 0}, {x + r, y + h - r, 90}, {x + r, y + r, 180}};
        int o = 0;
        for (float[] cc : c)
            for (int i = 0; i <= seg; i++) {
                double a = Math.toRadians(cc[2] + 90.0 * i / seg);
                out[o++] = cc[0] + (float) Math.cos(a) * r;
                out[o++] = cc[1] + (float) Math.sin(a) * r;
            }
        return out;
    }

    /** Толщина плиты: задняя грань и бока. Рисуется до окна, окно ложится сверху как передняя грань. */
    public static void slab(DrawContext ctx, float x, float y, float w, float h, float r, float alpha) {
        float[] pts = outline(x, y, w, h, r);
        int n = pts.length / 2;
        float[] front = new float[n * 2], back = new float[n * 2];
        Vec3d push = normal.multiply(-THICK);
        boolean[] ok = new boolean[n];
        boolean all = true;
        for (int i = 0; i < n; i++) {
            Vec3d rel = world(pts[i * 2], pts[i * 2 + 1]).add(push).subtract(eye);
            double d = rel.dotProduct(fwd);
            ok[i] = project(pts[i * 2], pts[i * 2 + 1], front, i * 2) && d >= NEAR;
            all &= ok[i];
            if (!ok[i]) continue;
            back[i * 2] = (float) (pw / 2 + rel.dotProduct(cRight) / d * focal);
            back[i * 2 + 1] = (float) (ph / 2 - rel.dotProduct(cUp) / d * focal);
        }
        float[] bx = new float[n], by = new float[n];
        for (int i = 0; i < n; i++) { bx[i] = back[i * 2]; by[i] = back[i * 2 + 1]; }
        if (all) Draw.poly(ctx, bx, by, Draw.alpha(0xFF08090C, alpha));
        float cx = x + w / 2, cy = y + h / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            if (!ok[i] || !ok[j]) continue;
            // свет сверху: верхний торец светлее, нижний темнее
            float mxp = (pts[i * 2] + pts[j * 2]) / 2 - cx, myp = (pts[i * 2 + 1] + pts[j * 2 + 1]) / 2 - cy;
            float len = (float) Math.sqrt(mxp * mxp + myp * myp) + 1e-3f;
            float light = 0.5f - 0.5f * myp / len;
            int col = Draw.lerpColor(0xFF0C0D11, 0xFF3A3F4A, light);
            Draw.poly(ctx, new float[]{front[i * 2], front[j * 2], back[j * 2], back[i * 2]},
                    new float[]{front[i * 2 + 1], front[j * 2 + 1], back[j * 2 + 1], back[i * 2 + 1]}, Draw.alpha(col, alpha));
        }
    }

    /** Указатель: точка, куда смотрит игрок. */
    public static void pointer(DrawContext ctx, float s, float alpha, boolean onWindow) {
        float cx = pw / 2, cy = ph / 2;
        if (dev.overvisuals.core.Modules.CROSSHAIR.enabled) {
            Crosshair.draw(ctx, cx, cy, (float) MinecraftClient.getInstance().getWindow().getScaleFactor(), alpha, false);
            return;
        }
        Draw.circle(ctx, cx, cy, (onWindow ? 7 : 5) * s, Draw.alpha(0xFF000000, 0.35f * alpha));
        Draw.arc(ctx, cx, cy, 5f * s, 1.5f * s, 0, Math.PI * 2, Draw.alpha(0xFFFFFFFF, 0.9f * alpha));
        Draw.circle(ctx, cx, cy, 1.8f * s, Draw.alpha(0xFFFFFFFF, alpha));
    }
}
