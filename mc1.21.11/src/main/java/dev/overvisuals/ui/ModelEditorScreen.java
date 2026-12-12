package dev.overvisuals.ui;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import dev.overvisuals.cos.Cos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Быстрый редактор моделей: выбираете надетый предмет и двигаете, крутите и меняете размер ползунками.
 * Изменения видны сразу на вашем персонаже (превью можно вращать мышью) и сохраняются для каждого предмета.
 */
public class ModelEditorScreen extends Screen {
    private static final String[] LABELS = {"Сдвиг X", "Сдвиг Y", "Сдвиг Z", "Поворот X", "Поворот Y", "Поворот Z", "Размер"};
    private static final float[][] RANGE = {{-24, 24, 0.5f}, {-24, 24, 0.5f}, {-24, 24, 0.5f},
            {-180, 180, 5}, {-180, 180, 5}, {-180, 180, 5}, {10, 400, 5}};
    private static final float WIN_W = 900, WIN_H = 560, LIST_W = 230, PANEL_X = 560;

    private static String selectedId;
    private static float spin = 200, tilt = 0;

    private final Screen parent;
    private final Map<String, Float> anim = new HashMap<>();
    private float s, mx, my, dt;
    private long last = System.nanoTime();
    private int drag = -1;
    private boolean rotating;
    private float lastMx, lastMy;

    public ModelEditorScreen(Screen parent) {
        super(Text.literal("Редактор моделей"));
        this.parent = parent;
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0x88000000);
    }

    /** Все надетые предметы, которые можно править. */
    private static List<Cos.Entry> items() {
        List<Cos.Entry> out = new ArrayList<>();
        for (Cos.Slot sl : Cos.WEARABLE) out.addAll(Cos.worn(sl));
        out.addAll(Cos.worn(Cos.Slot.ELYTRA));
        return out;
    }

    private static Cos.Entry current(List<Cos.Entry> list) {
        for (Cos.Entry e : list) if (e.id().equals(selectedId)) return e;
        if (list.isEmpty()) return null;
        selectedId = list.get(0).id();
        return list.get(0);
    }

    private float pw() { return MinecraftClient.getInstance().getWindow().getFramebufferWidth(); }

    private float ph() { return MinecraftClient.getInstance().getWindow().getFramebufferHeight(); }

    private float left() { return (pw() - WIN_W * s) / 2; }

    private float top() { return (ph() - WIN_H * s) / 2; }

    private float[] row(int i) { return new float[]{left() + 14 * s, top() + 64 * s + i * 40 * s, (LIST_W - 28) * s, 34 * s}; }

    private float[] slider(int i) { return new float[]{left() + PANEL_X * s, top() + 70 * s + i * 52 * s, (WIN_W - PANEL_X - 24) * s, 46 * s}; }

    private float[] button(int i) {
        float w = ((WIN_W - PANEL_X - 24) - 10) / 2 * s;
        return new float[]{left() + PANEL_X * s + i * (w + 10 * s), top() + (WIN_H - 50) * s, w, 36 * s};
    }

    private float[] preview() { return new float[]{left() + LIST_W * s, top() + 54 * s, (PANEL_X - LIST_W - 16) * s, (WIN_H - 70) * s}; }

    private boolean inside(float[] r) { return mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]; }

    private float animate(String key, boolean on) {
        float v = anim.getOrDefault(key, 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 14f);
        anim.put(key, v);
        return v;
    }

    private static String fit(Fonts.Atlas f, String s, float w) {
        if (f.width(s) <= w) return s;
        while (s.length() > 1 && f.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static String num(float v) {
        return v == Math.round(v) ? String.valueOf(Math.round(v)) : String.valueOf(Math.round(v * 10) / 10f);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        double gs = mc.getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        s = Math.min(pw() / (WIN_W + 20), ph() / (WIN_H + 20));
        Fonts.Atlas title = Fonts.get(Math.round(20 * s)), f = Fonts.get(Math.round(13 * s)), small = Fonts.get(Math.round(11 * s));
        int accent = Theme.accent();
        List<Cos.Entry> list = items();
        Cos.Entry cur = current(list);
        float[] ed = cur == null ? Cos.NO_EDIT.clone() : Cos.edit(cur.id());

        if (drag >= 0 && cur != null) {
            float[] r = slider(drag);
            float tx = r[0] + 10 * s, tw = r[2] - 20 * s;
            float[] rg = RANGE[drag];
            float k = Math.max(0, Math.min(1, (mx - tx) / tw));
            ed[drag] = Math.round((rg[0] + k * (rg[1] - rg[0])) / rg[2]) * rg[2];
            Cos.setEdit(cur.id(), ed);
        }
        if (rotating) {
            spin += (mx - lastMx) * 0.6f;
            tilt = Math.max(-35, Math.min(35, tilt + (my - lastMy) * 0.3f));
        }
        lastMx = mx;
        lastMy = my;

        Draw.begin(ctx);
        Theme.window(ctx, left(), top(), WIN_W * s, WIN_H * s, 16 * s, s);
        Draw.round(ctx, left(), top(), LIST_W * s - 6 * s, WIN_H * s, 16 * s, Draw.alpha(0xFF000000, 0.25f));
        Draw.text(ctx, title, "Редактор моделей", left() + 22 * s, top() + 20 * s, 0xFFF5F5F5);
        if (list.isEmpty()) {
            Draw.text(ctx, f, "Сначала наденьте что-нибудь", left() + 22 * s, top() + 70 * s, 0xFF9A9AA2);
            Draw.text(ctx, small, "в гардеробе", left() + 22 * s, top() + 90 * s, 0xFF77777E);
        }
        for (int i = 0; i < list.size() && i < 11; i++) {
            Cos.Entry e = list.get(i);
            float[] r = row(i);
            boolean on = cur != null && e.id().equals(cur.id());
            float h = animate("r" + i, inside(r));
            if (on) Draw.round(ctx, r[0], r[1], r[2], r[3], 10 * s, 0xFFF5F5F5);
            else Draw.round(ctx, r[0], r[1], r[2], r[3], 9 * s, Draw.alpha(Theme.hover(), h));
            String nm = fit(f, e.name(), r[2] - 24 * s);
            Draw.text(ctx, f, nm, r[0] + 12 * s, r[1] + 4 * s, on ? 0xFF0B0B0C : 0xFFE0E0E4);
            Draw.text(ctx, small, e.slot().title + (Cos.edited(e.id()) ? "  •  изменён" : ""), r[0] + 12 * s,
                    r[1] + 4 * s + f.lineHeight, on ? 0xFF55555C : 0xFF77777E);
        }
        float[] pv = preview();
        Draw.round(ctx, pv[0], pv[1], pv[2], pv[3], 14 * s, Draw.alpha(0xFF000000, 0.22f));
        Draw.text(ctx, small, "Тяните мышью, чтобы повернуть", pv[0] + 12 * s, pv[1] + pv[3] - small.lineHeight - 10 * s, 0xFF77777E);
        for (int i = 0; i < 7; i++) {
            float[] r = slider(i);
            float[] rg = RANGE[i];
            float h = animate("s" + i, inside(r) || drag == i);
            Draw.round(ctx, r[0], r[1], r[2], r[3], 10 * s, Draw.lerpColor(Theme.card(), Theme.hover(), h * 0.6f));
            Draw.text(ctx, small, LABELS[i], r[0] + 10 * s, r[1] + 6 * s, 0xFFB8B8BE);
            String val = num(ed[i]) + (i < 3 ? " px" : i < 6 ? "°" : "%");
            Draw.text(ctx, small, val, r[0] + r[2] - 10 * s - small.width(val), r[1] + 6 * s, 0xFFF5F5F5);
            float tx = r[0] + 10 * s, tw = r[2] - 20 * s, ty = r[1] + r[3] - 13 * s;
            float t = (ed[i] - rg[0]) / (rg[1] - rg[0]);
            float zero = ((i == 6 ? 100 : 0) - rg[0]) / (rg[1] - rg[0]);
            Draw.round(ctx, tx, ty - 2 * s, tw, 4 * s, 2 * s, 0xFF2A2A30);
            float a = Math.min(t, zero), b = Math.max(t, zero);
            Draw.round(ctx, tx + tw * a, ty - 2 * s, tw * (b - a), 4 * s, 2 * s, accent);
            Draw.circle(ctx, tx + tw * zero, ty, 2.5f * s, 0xFF77777E);
            Draw.circle(ctx, tx + tw * t, ty, 6.5f * s, 0xFFF5F5F5);
        }
        String[] labels = {"Сбросить", "Готово"};
        for (int i = 0; i < 2; i++) {
            float[] r = button(i);
            float h = animate("b" + i, inside(r));
            Draw.round(ctx, r[0], r[1], r[2], r[3], 9 * s, i == 1 ? Draw.lerpColor(0xFFE8E8EC, 0xFFFFFFFF, h)
                    : Draw.lerpColor(Theme.card(), Theme.hover(), h));
            Draw.text(ctx, f, labels[i], r[0] + (r[2] - f.width(labels[i])) / 2, r[1] + (r[3] - f.lineHeight) / 2f,
                    i == 1 ? 0xFF0B0B0C : 0xFFF5F5F5);
        }
        Draw.text(ctx, small, "Колесо мыши над ползунком - точная настройка", left() + PANEL_X * s, top() + 40 * s, 0xFF77777E);
        Draw.end(ctx);

        ClientPlayerEntity p = mc.player;
        if (p != null) {
            float cx = (float) ((pv[0] + pv[2] / 2) / gs), cy = (float) ((pv[1] + pv[3] * 0.56f) / gs);
            float size = (float) (pv[3] / gs * 0.28f);
            drawPlayer(ctx, p, cx, cy, size);
        }
    }

    private static void drawPlayer(DrawContext ctx, ClientPlayerEntity p, float x, float y, float size) {
        float body = p.bodyYaw, yaw = p.getYaw(), pitch = p.getPitch(), prevHead = p.lastHeadYaw, head = p.headYaw;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf cam = new Quaternionf().rotateX((float) Math.toRadians(tilt));
        rot.mul(cam);
        p.bodyYaw = 180 + spin;
        p.setYaw(180 + spin);
        p.setPitch(0);
        p.headYaw = p.getYaw();
        p.lastHeadYaw = p.getYaw();
        boolean on = Modules.COSMETICS.enabled;
        Modules.COSMETICS.enabled = true;
        try {
            var st = net.minecraft.client.MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(p).getAndUpdateRenderState(p, 1f);
            st.light = 0xF000F0;
            st.shadowPieces.clear();
            st.outlineColor = 0;
            int half = (int) (size * 1.6f);
            ctx.addEntity(st, size, new Vector3f(0, p.getHeight() / 2f + 0.0625f, 0), rot, cam,
                    (int) x - half, (int) y - half, (int) x + half, (int) y + half);
        } finally {
            Modules.COSMETICS.enabled = on;
            p.bodyYaw = body;
            p.setYaw(yaw);
            p.setPitch(pitch);
            p.lastHeadYaw = prevHead;
            p.headYaw = head;
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click$, boolean doubled$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        double gs = MinecraftClient.getInstance().getWindow().getScaleFactor();
        mx = (float) (mouseX * gs);
        my = (float) (mouseY * gs);
        lastMx = mx;
        lastMy = my;
        List<Cos.Entry> list = items();
        Cos.Entry cur = current(list);
        for (int i = 0; i < list.size() && i < 11; i++) {
            if (inside(row(i))) {
                selectedId = list.get(i).id();
                return true;
            }
        }
        if (cur != null) for (int i = 0; i < 7; i++) {
            if (inside(slider(i))) {
                if (button == 1) { // правая кнопка - вернуть значение по умолчанию
                    float[] ed = Cos.edit(cur.id());
                    ed[i] = Cos.NO_EDIT[i];
                    Cos.setEdit(cur.id(), ed);
                } else drag = i;
                return true;
            }
        }
        if (inside(preview())) {
            rotating = true;
            return true;
        }
        if (inside(button(0)) && cur != null) Cos.setEdit(cur.id(), null);
        else if (inside(button(1))) close();
        return true;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click$) {
        double mouseX = click$.x(), mouseY = click$.y();
        int button = click$.button();
        if (drag >= 0) Config.save();
        drag = -1;
        rotating = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        Cos.Entry cur = current(items());
        if (cur == null) return true;
        for (int i = 0; i < 7; i++) {
            if (!inside(slider(i))) continue;
            float[] ed = Cos.edit(cur.id());
            float[] rg = RANGE[i];
            ed[i] = Math.max(rg[0], Math.min(rg[1], ed[i] + (v > 0 ? rg[2] : -rg[2])));
            Cos.setEdit(cur.id(), ed);
            Config.save();
        }
        return true;
    }

    @Override
    public void close() {
        Config.save();
        MinecraftClient.getInstance().setScreen(parent);
    }

    /** Для проверки: выбрать предмет и выставить правку. */
    public static void debug(String id, float[] edit, float rotate) {
        selectedId = id;
        spin = rotate;
        if (edit != null) Cos.setEdit(id, edit);
    }
}
