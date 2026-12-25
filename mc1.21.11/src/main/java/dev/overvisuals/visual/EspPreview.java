package dev.overvisuals.visual;

import dev.overvisuals.core.Module;
import dev.overvisuals.core.Modules;
import dev.overvisuals.ui.MenuDoll;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/** Превью Target ESP рядом с меню: ваш персонаж без косметики, а на нём настоящий эффект с текущими настройками. */
public final class EspPreview {
    private EspPreview() { }

    private static final float PITCH = 13; // чуть сверху, чтобы круги и орбиты читались
    /** Сейчас эффект рисуется для превью, а не в мире. */
    static boolean drawing;
    private static float clock;

    /** Сколько блоков от оси тела занимает эффект - под это подбирается масштаб. */
    public static float reach() {
        Module m = Modules.TARGET_ESP;
        float r = 0.69f * m.f("dist") / 100f, size = m.f("size");
        return switch (m.i("mode")) {
            case 2, 4 -> 0.8f;
            case 9, 13, 8 -> 0.6f + 0.3f * size;
            case 11 -> r * 1.2f + 0.1f + 0.3f * size;
            case 12 -> r + 0.5f + 0.35f * size;
            default -> r + 0.4f * size;
        };
    }

    /** cx, feetY - ступни в пикселях окна, block - пикселей в блоке, yaw - поворот персонажа. */
    public static void draw(MatrixStack ms, VertexConsumerProvider vcp, float cx, float feetY, float block, float yaw, float dt) {
        Module m = Modules.TARGET_ESP;
        clock = (clock + dt) % 36000f;
        double p = Math.toRadians(PITCH);
        Vec3d[] was = {Mesh.camera(), Mesh.right(), Mesh.up()};
        Vec3d look = new Vec3d(0, -Math.sin(p), Math.cos(p)), cam = new Vec3d(0, 0.95, 0).subtract(look.multiply(6));
        ms.push();
        ms.translate(cx, feetY, 0);
        if (m.i("mode") != 9) { // почти невидимая подложка: иначе игра отбрасывает слабое свечение и у ореолов виден край
            var vc = vcp.getBuffer(net.minecraft.client.render.RenderLayers.debugQuads());
            var at = ms.peek().getPositionMatrix();
            float s = block * 6, z = -block * 5;
            vc.vertex(at, -s, -s, z).color(0x01000000);
            vc.vertex(at, -s, s, z).color(0x01000000);
            vc.vertex(at, s, s, z).color(0x01000000);
            vc.vertex(at, s, -s, z).color(0x01000000);
            finish(vcp);
        }
        ms.scale(block, block, -block);
        ms.multiply(RotationAxis.POSITIVE_Z.rotation((float) Math.PI));
        ms.multiply(RotationAxis.POSITIVE_X.rotation((float) -p));
        if (m.i("mode") == 9) GlowAura.preview(() -> {
            body(ms, vcp, yaw);
            finish(vcp);
        }, m.color(), m.f("size"));
        body(ms, vcp, yaw);
        finish(vcp);
        if (m.i("mode") != 9) {
            drawing = true;
            Mesh.camera(cam, 0, PITCH);
            try {
                WorldVisuals.targetEsp(() -> ModelCapture.parts(MenuDoll.skinLayer(), c -> body(new MatrixStack(), c, yaw)),
                        Vec3d.ZERO, 1.8, 0.6, 1f, clock, true);
                ms.push();
                ms.translate(cam.x, cam.y, cam.z); // Mesh отсчитывает точки от камеры
                Mesh.flush(ms, vcp);
                ms.pop();
                finish(vcp);
                Mesh.drawGlow();
            } finally {
                drawing = false;
                Mesh.restore(was);
            }
        }
        ms.pop();
    }

    private static void body(MatrixStack ms, VertexConsumerProvider vcp, float yaw) {
        ms.push();
        ms.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
        MenuDoll.plain(ms, vcp);
        ms.pop();
    }

    private static void finish(VertexConsumerProvider vcp) {
        if (vcp instanceof VertexConsumerProvider.Immediate imm) imm.draw();
    }
}
