package dev.overvisuals.visual;

import dev.overvisuals.cos.Cos;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Где сейчас макушка вашего персонажа в мире (с учётом позы, эмоций и модели из гардероба). */
public final class HatSpot {
    private HatSpot() { }

    private static Matrix4f spot;
    private static long at;

    /** ms - пространство модели игрока; вызывается при отрисовке слоя косметики. */
    public static void record(MatrixStack ms, PlayerEntityRenderState state, PlayerEntityModel model) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !Cos.local(state)) return;
        Matrix4f m = new Matrix4f(ms.peek().getPositionMatrix());
        // в интерфейсе (инвентарь, колесо эмоций) масштаб - десятки пикселей, а в мире около единицы
        if (m.getScale(new Vector3f()).x > 4) return;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos(), feet = new Vec3d(state.x, state.y, state.z);
        Matrix4f head = new Matrix4f().translation((float) (cam.x - feet.x), (float) (cam.y - feet.y), (float) (cam.z - feet.z)).mul(m);
        Vector3f o = head.getTranslation(new Vector3f());
        if (o.length() > 12) return; // не мир: снимок модели для эффектов рисуется в нуле
        MatrixStack h = new MatrixStack();
        h.multiplyPositionMatrix(head);
        model.head.applyTransform(h);
        spot = new Matrix4f(h.peek().getPositionMatrix()).translate(0, (float) -Cos.headTop() / 16f - 0.05f, 0).scale(1, -1, -1);
        at = System.nanoTime();
    }

    public static Matrix4f get() { return System.nanoTime() - at < 250_000_000L ? spot : null; }
}
