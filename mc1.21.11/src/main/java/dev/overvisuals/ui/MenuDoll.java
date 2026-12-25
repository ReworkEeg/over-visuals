package dev.overvisuals.ui;

import dev.overvisuals.Compat;
import dev.overvisuals.cos.Cos;
import dev.overvisuals.visual.Bend;
import dev.overvisuals.visual.BodyParts;
import dev.overvisuals.visual.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import java.util.function.BiConsumer;

/**
 * Персонаж главного меню: ваш скин и надетая косметика, без загруженного мира.
 * Его можно взять мышкой и таскать (качается и падает), крутить правой кнопкой и тыкать - отвечает анимациями.
 */
public final class MenuDoll {
    /** Рост в условных пикселях меню (экран 960 x 540). */
    static final float HEIGHT = 285;
    private static final float BLOCK = HEIGHT / 2f, PI = (float) Math.PI;

    // ---------------- модель ----------------
    private static PlayerEntityModel model;
    private static boolean slim;

    private static PlayerEntityModel model() {
        boolean s = Compat.slim();
        if (model == null || s != slim) {
            slim = s;
            model = new PlayerEntityModel(MinecraftClient.getInstance().getLoadedEntityModels()
                    .getModelPart(s ? new net.minecraft.client.render.entity.model.EntityModelLayer(net.minecraft.util.Identifier.ofVanilla("player_slim"), "main") : EntityModelLayers.PLAYER), s);
        }
        return model;
    }

    /** Чистая поза: руки чуть в стороны, части тела на месте; скрытое модулем BodyParts не видно. */
    private static ModelPart[] rest(PlayerEntityModel m) {
        ModelPart[] p = BodyParts.parts(m);
        float breath = 0.05f + 0.03f * (float) Math.sin(Cos.time() * 1.7);
        for (ModelPart q : p) {
            q.resetTransform();
            q.visible = true;
        }
        for (int i = 2; i < 6; i++) Bend.set(p[i], 0);
        p[2].roll = breath;
        p[3].roll = -breath;
        return p;
    }

    /** Тело и косметика; матрица - пространство модели. */
    private static void body(MatrixStack ms, VertexConsumerProvider vcp, PlayerEntityModel m) {
        Cos.dollHide(m);
        BodyParts.hide(m);
        var vc = vcp.getBuffer(RenderLayers.entityTranslucent(Compat.ownSkin()));
        for (ModelPart q : BodyParts.parts(m)) q.render(ms, vc, 0xF000F0, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
        try {
            Cos.doll(Cos.copy(ms), vcp, 0xF000F0, m);
        } catch (Throwable t) {
            Cos.warn(t);
        }
    }

    /** Из осей сущности (ступни в нуле, Y вверх) в пространство модели. */
    private static void toModel(MatrixStack ms) {
        ms.scale(-1, -1, 1);
        ms.translate(0, -1.501f, 0);
    }

    /** Спокойно стоящий персонаж для гардероба: ступни в (cx, feetY) пикселей окна, block - пикселей в блоке. */
    static BiConsumer<MatrixStack, VertexConsumerProvider> figure(float cx, float feetY, float block, float yaw) {
        return (ms, vcp) -> {
            ms.push();
            ms.translate(cx, feetY, 0);
            ms.scale(block, block, -block);
            ms.multiply(RotationAxis.POSITIVE_Z.rotation(PI));
            ms.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
            toModel(ms);
            PlayerEntityModel m = model();
            rest(m);
            body(ms, vcp, m);
            ms.pop();
        };
    }

    /** Тот же персонаж без косметики (превью Target ESP); матрица - оси сущности: ступни в нуле, Y вверх. */
    public static void plain(MatrixStack ms, VertexConsumerProvider vcp) {
        ms.push();
        toModel(ms);
        ModelPart[] parts = rest(model());
        var vc = vcp.getBuffer(skinLayer());
        for (ModelPart q : parts) q.render(ms, vc, 0xF000F0, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
        ms.pop();
    }

    public static net.minecraft.client.render.RenderLayer skinLayer() { return RenderLayers.entityTranslucent(Compat.ownSkin()); }

    /** Рисует 3D поверх уже нарисованного интерфейса; координаты - пиксели окна. */
    static void show(DrawContext ctx, BiConsumer<MatrixStack, VertexConsumerProvider> draw) {
        ctx.state.addSpecialElement(new dev.overvisuals.compat.CosPreview.State(java.util.List.of(), draw,
                ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight()));
    }

    /** То же, но не выходя за прямоугольник (пиксели окна). */
    static void show(DrawContext ctx, float x, float y, float w, float h, BiConsumer<MatrixStack, VertexConsumerProvider> draw) {
        double k = MinecraftClient.getInstance().getWindow().getScaleFactor();
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight(), x0 = (int) (x / k), y0 = (int) (y / k);
        var area = new net.minecraft.client.gui.ScreenRect(x0, y0, (int) Math.ceil((x + w) / k) - x0, (int) Math.ceil((y + h) / k) - y0);
        ctx.state.addSpecialElement(new dev.overvisuals.compat.CosPreview.State(java.util.List.of(), draw, 0, 0, sw, sh, 1f, area,
                net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState.createBounds(0, 0, sw, sh, area)));
    }

    /** Часть тела под точкой: dx, dy - доли роста от ступней (dx вправо по экрану, dy вверх); -1 - мимо. */
    static int partAt(float dx, float dy, boolean back) {
        float x = dx * 32 * (back ? -1 : 1), y = dy * 32; // пиксели модели
        if (y < -1 || y > 34 || Math.abs(x) > 9) return -1;
        if (y >= 24) return Math.abs(x) <= 6 ? 0 : -1;
        if (y >= 12) return Math.abs(x) <= 4 ? 1 : x < 0 ? 2 : 3; // правая рука персонажа - слева на экране
        return Math.abs(x) > 5 ? -1 : x < 0 ? 4 : 5;
    }

    // ---------------- физика ----------------
    // точка подвеса на оси тела: x от своего места, y от пола (вверх - минус), len - высота точки над ступнями
    private float x, y = -900, vx, vy, len = HEIGHT, tilt, tiltV, squash, squashV, yaw = 0.35f, yawV;
    private boolean held, turning, ground;
    private float holdDx, moved, pressX, pressY, lastMx, homeX, floorY, s = 1, mx, my;

    // ---------------- реакции ----------------
    private static final int NONE = 0, HEAD = 1, TICKLE = 2, WAVE_R = 3, WAVE_L = 4, HOP_R = 5, HOP_L = 6, FALL = 7, DANCE = 8;
    private static final float[] LENGTH = {0, 1.2f, 1.3f, 1.7f, 1.7f, 1.3f, 1.3f, 2.4f, 4.2857f};
    /** Танцы, которые начинаются и кончаются стоя. */
    private static final int[] DANCES = {0, 4, 5, 6, 7, 9, 10, 12, 16, 17, 18};
    private int react, pokes, inRow, dance;
    private float reactT, idle, sincePoke = 9;
    /** Сглаженные углы частей: pitch, yaw, roll, сгиб. */
    private final float[][] cur = new float[6][4];

    /** Поставить на место: снова упадёт сверху. */
    void drop() {
        x = vx = vy = tilt = tiltV = 0;
        len = HEIGHT;
        y = -900;
        ground = false;
        play(NONE);
    }

    void stop() {
        held = turning = false;
        play(NONE);
    }

    private void play(int r) {
        if (react == DANCE || r == DANCE) Emotes.preview = -1;
        react = r;
        reactT = 0;
        idle = 0;
        if (r == DANCE) Emotes.setPreview(DANCES[dance++ % DANCES.length]);
    }

    /** Для автоматических скриншотов. */
    void debug(int r) { play(r); }

    /** Его сейчас держат или крутят - кнопки под курсором не подсвечиваются. */
    boolean busy() { return held || turning; }

    boolean over(float px, float py) { return part(px, py) >= 0; }

    private int part(float px, float py) {
        // точка в осях тела: обратно к наклону вокруг подвеса
        double dx = px - (homeX + x * s), dy = py - (floorY + y * s), c = Math.cos(-tilt), n = Math.sin(-tilt);
        double lx = dx * c - dy * n, ly = dx * n + dy * c - len * s;
        return partAt((float) (lx / (HEIGHT * s)), (float) (-ly / (HEIGHT * s)), Math.cos(yaw) < 0);
    }

    boolean press(float px, float py, int button) {
        if (!over(px, py)) return false;
        if (button == 1) {
            turning = true;
            lastMx = px;
            return true;
        }
        if (button != 0) return false;
        held = true;
        moved = 0;
        pressX = px;
        pressY = py;
        return true;
    }

    void release() {
        if (held && moved < 6 * s) poke(part(pressX, pressY));
        held = turning = false;
    }

    private boolean dragged() { return held && moved >= 6 * s; }

    private void poke(int part) {
        if (part < 0) return;
        inRow = sincePoke < 1.6f ? inRow + 1 : 1;
        sincePoke = 0;
        pokes++;
        if (react == FALL && reactT < LENGTH[FALL]) return; // лежачего не тычут
        squashV -= 2.2f;
        yawV += (pressX > homeX + x * s ? -1 : 1) * 1.6f;
        if (inRow >= 6) {
            inRow = 0;
            play(FALL);
        } else if (pokes % 4 == 0) play(DANCE);
        else play(part + 1);
    }

    void tick(float dt, float homeX, float floorY, float s, float mx, float my, float screenW) {
        this.homeX = homeX;
        this.floorY = floorY;
        this.s = s;
        this.mx = mx;
        this.my = my;
        sincePoke += dt;
        idle += dt;
        reactT += dt;
        if (react != NONE && reactT > LENGTH[react]) play(NONE);
        if (react == NONE && idle > 14 && ground && !held) play(pokes++ % 2 == 0 ? WAVE_R : DANCE);
        int steps = Math.max(1, (int) Math.ceil(dt / 0.008f));
        if (held) {
            float d = (float) Math.hypot(mx - pressX, my - pressY);
            boolean was = dragged();
            moved = Math.max(moved, d);
            if (dragged() && !was) grab();
        }
        for (int i = 0; i < steps; i++) step(dt / steps, screenW);
        if (turning) {
            yawV = dt > 0 ? (mx - lastMx) / s * 0.012f / dt : 0;
            yawV = Math.max(-14, Math.min(14, yawV));
            lastMx = mx;
        }
        yaw += yawV * dt;
        if (!turning) yawV *= (float) Math.exp(-3.5 * dt);
    }

    /** Взяли: подвес переезжает туда, где схватили. */
    private void grab() {
        play(NONE);
        float feet = y + len * (float) Math.cos(tilt);
        float at = Math.max(HEIGHT * 0.05f, Math.min(HEIGHT * 1.02f, feet - (pressY - floorY) / s));
        y += (len - at) * (float) Math.cos(tilt);
        x -= (len - at) * (float) Math.sin(tilt);
        len = at;
        holdDx = x - (pressX - homeX) / s;
        ground = false;
    }

    private void step(float dt, float screenW) {
        if (dragged()) {
            holdDx *= (float) Math.exp(-6 * dt);
            float tx = (mx - homeX) / s + holdDx, ty = (my - floorY) / s, k = 1 - (float) Math.exp(-22 * dt);
            float nvx = (tx - x) * k / dt, nvy = (ty - y) * k / dt;
            // тело отстаёт от руки и качается; схваченный за ноги повисает вниз головой
            float side = len > HEIGHT * 0.5f ? 1 : -1;
            tiltV += (nvx - vx) * 0.0045f * side * (float) Math.cos(tilt);
            tiltV += -46 * (float) Math.sin(tilt) * side * dt;
            tiltV *= (float) Math.exp(-2.4 * dt);
            tiltV = Math.max(-16, Math.min(16, tiltV));
            vx = nvx;
            vy = nvy;
            x += vx * dt;
            y += vy * dt;
        } else {
            if (Math.abs(tilt) > PI) tilt -= Math.signum(tilt) * 2 * PI;
            tiltV += (-170 * tilt - 17 * tiltV) * dt;
            if (!ground) {
                vx = Math.max(-1500, Math.min(1500, vx));
                vy = Math.max(-1500, vy) + 2600 * dt;
            } else vx *= (float) Math.exp(-9 * dt);
            x += vx * dt;
            y += vy * dt;
            float c = (float) Math.cos(tilt), low = y + Math.max(len * c, (len - HEIGHT) * c);
            if (ground) y -= low;
            else if (low >= 0 && vy > 0) {
                y -= low;
                squashV -= Math.min(9, vy * 0.0055f);
                if (vy > 420) vy *= -0.26f;
                else {
                    vy = 0;
                    ground = true;
                }
                vx *= 0.6f;
            }
            float left = -homeX / s + HEIGHT * 0.3f, right = (screenW - homeX) / s - HEIGHT * 0.3f;
            if (x < left || x > right) {
                x = Math.max(left, Math.min(right, x));
                vx *= -0.45f;
            }
        }
        tilt += tiltV * dt;
        squashV += (-330 * squash - 17 * squashV) * dt;
        squash = Math.max(-0.35f, Math.min(0.25f, squash + squashV * dt));
    }

    // ---------------- поза ----------------
    private static float smooth(float v) {
        v = Math.max(0, Math.min(1, v));
        return v * v * (3 - 2 * v);
    }

    private static void set(ModelPart p, float pitch, float yaw, float roll, float k) {
        p.pitch += (pitch - p.pitch) * k;
        p.yaw += (yaw - p.yaw) * k;
        p.roll += (roll - p.roll) * k;
    }

    private ModelPart[] pose(PlayerEntityModel m, float dt) {
        ModelPart[] p = rest(m);
        float t = reactT, T = LENGTH[react], e = react == NONE ? 0 : smooth(t / 0.16f) * smooth((T - t) / 0.28f);
        // взгляд за курсором
        float hx = homeX + x * s, hy = floorY + (y + len - HEIGHT * 0.88f) * s;
        float want = (float) Math.atan2(mx - hx, 330 * s), face = (float) Math.IEEEremainder(yaw - want, 2 * PI);
        boolean sees = Math.abs(face) < 1.9f;
        p[0].yaw = sees ? Math.max(-0.95f, Math.min(0.95f, face)) : 0;
        p[0].pitch = sees ? Math.max(-0.6f, Math.min(0.6f, (float) Math.atan2(my - hy, 330 * s))) : 0;
        float now = (float) (Cos.time() % 1000), sw = (float) Math.sin(now * 13);
        if (dragged()) {
            // болтается: ноги отстают, руки машут
            float lag = Math.max(-0.8f, Math.min(0.8f, -tiltV * 0.09f));
            boolean upside = len < HEIGHT * 0.5f;
            set(p[2], upside ? -2.9f : -0.2f, 0, upside ? 0.3f + 0.1f * sw : 1.15f + 0.4f * sw, 1);
            set(p[3], upside ? -2.9f : -0.2f, 0, upside ? -0.3f + 0.1f * sw : -1.15f + 0.4f * sw, 1);
            set(p[4], 0.35f * sw, 0, 0.12f + lag * 0.5f, 1);
            set(p[5], -0.35f * sw, 0, -0.12f + lag * 0.5f, 1);
            Bend.set(p[4], 0.35f + 0.3f * sw);
            Bend.set(p[5], 0.35f - 0.3f * sw);
        } else if (!ground) {
            set(p[2], 0, 0, 2.3f + 0.25f * sw, 1);
            set(p[3], 0, 0, -2.3f + 0.25f * sw, 1);
            set(p[4], -0.35f, 0, 0.15f, 1);
            set(p[5], 0.35f, 0, -0.15f, 1);
        } else switch (react) {
            case HEAD -> { // хватается за голову и трясёт ей
                set(p[0], -0.25f, (float) Math.sin(t * 17) * 0.45f, 0, e);
                set(p[2], -2.75f, 0.45f, 0, e);
                set(p[3], -2.75f, -0.45f, 0, e);
            }
            case TICKLE -> { // щекотно: сгибается, руки к животу, трясётся
                float j = (float) Math.sin(t * 38) * 0.07f;
                set(p[0], 0.45f + j, 0, j, e);
                set(p[2], -0.75f + j, -0.65f, 0, e);
                set(p[3], -0.75f - j, 0.65f, 0, e);
                Bend.set(p[2], -0.9f * e);
                Bend.set(p[3], -0.9f * e);
            }
            case WAVE_R, WAVE_L -> {
                int a = react == WAVE_R ? 2 : 3, d = a == 2 ? 1 : -1;
                set(p[a], 0, 0, d * (2.55f + 0.35f * (float) Math.sin(t * 13)), e);
                set(p[0], p[0].pitch, p[0].yaw, d * -0.14f, e);
            }
            case HOP_R, HOP_L -> { // прыгает на одной ноге, другую поджал
                int a = react == HOP_R ? 4 : 5;
                set(p[a], -1.15f, 0, 0, e);
                Bend.set(p[a], 1.7f * e);
                set(p[a - 2], -1.0f, 0, 0, e);
                set(p[7 - a], 0, 0, (a == 4 ? -1 : 1) * 1.1f, e);
            }
            case FALL -> {
                set(p[2], -0.3f, 0, 1.4f + 0.12f * sw, e);
                set(p[3], -0.5f, 0, -0.1f, e);
                set(p[4], -0.35f + 0.25f * sw, 0, 0.1f, e);
                set(p[5], -0.35f - 0.25f * sw, 0, -0.1f, e);
                set(p[0], 0, 0.3f * sw, 0, e);
            }
            case DANCE -> Emotes.pose(p[0], p[1], p[2], p[3], p[4], p[5]);
            default -> { }
        }
        // позы переходят друг в друга плавно
        float k = 1 - (float) Math.exp(-(react == DANCE ? 34 : 20) * dt);
        for (int i = 0; i < 6; i++) {
            float[] c = cur[i];
            float bend = i < 2 ? 0 : ((Bend.Part) (Object) p[i]).overvisuals$bend();
            c[0] += (p[i].pitch - c[0]) * k;
            c[1] += (p[i].yaw - c[1]) * k;
            c[2] += (p[i].roll - c[2]) * k;
            c[3] += (bend - c[3]) * k;
            p[i].pitch = c[0];
            p[i].yaw = c[1];
            p[i].roll = c[2];
            if (i >= 2) Bend.set(p[i], Math.abs(c[3]) < 0.01f ? 0 : c[3]);
        }
        return p;
    }

    // ---------------- отрисовка ----------------
    /** Мягкая тень на полу: чем выше персонаж, тем она шире и бледнее. */
    void shadow(DrawContext ctx) {
        float up = Math.max(0, -(y + len * (float) Math.cos(tilt))) / HEIGHT, k = 1 / (1 + up * 1.6f);
        float w = HEIGHT * 0.42f * s * (1 + up * 0.35f), h = 15 * s;
        for (int i = 0; i < 6; i++) {
            float q = 1 - i / 7f;
            Draw.round(ctx, homeX + x * s - w * q / 2, floorY - h * q / 2 + 2 * s, w * q, h * q, h * q / 2, Draw.alpha(0xFF000000, 0.11f * k));
        }
    }

    void draw(DrawContext ctx, float dt, float offsetX) {
        show(ctx, (ms, vcp) -> {
            ms.push();
            ms.translate(homeX + x * s + offsetX, floorY + y * s, 0);
            ms.multiply(RotationAxis.POSITIVE_Z.rotation(tilt));
            ms.translate(0, len * s, 0);
            float b = BLOCK * s, wide = 1 - squash * 0.55f;
            ms.scale(b * wide, b * (1 + squash), -b * wide);
            ms.multiply(RotationAxis.POSITIVE_Z.rotation(PI));
            float t = reactT;
            if (react == FALL) {
                float k = smooth(t / 0.4f) * smooth((LENGTH[FALL] - t) / 0.45f);
                ms.translate(0.9f * k, 0.27f * k, 0);
                ms.multiply(RotationAxis.POSITIVE_Z.rotation(PI / 2 * k + 0.06f * (float) Math.sin(t * 22) * k * (t < 0.8f ? 1 : 0)));
            } else if (react == HOP_R || react == HOP_L) {
                float k = smooth(t / 0.16f) * smooth((LENGTH[react] - t) / 0.28f);
                ms.translate(0, 0.2f * Math.abs((float) Math.sin(t * PI / 0.325f)) * k, 0);
            }
            ms.multiply(RotationAxis.POSITIVE_Y.rotation(yaw + (react == DANCE ? (float) Math.toRadians(Emotes.bodyYaw()) : 0)));
            if (react == DANCE && ground) Emotes.transform(ms, true);
            toModel(ms);
            PlayerEntityModel m = model();
            pose(m, dt);
            body(ms, vcp, m);
            ms.pop();
        });
    }
}
