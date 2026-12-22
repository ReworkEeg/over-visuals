package dev.overvisuals.visual;

import net.minecraft.client.gl.SimpleFramebuffer;
import dev.overvisuals.core.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ground Shader: отражение самого игрока и мобов рядом. Их копия, перевёрнутая относительно земли, рисуется
 * в отдельный буфер тем же взглядом, а шейдер показывает её на мокрой поверхности. Поэтому себя видно
 * и от первого лица, когда смотришь под ноги.
 */
public final class Mirror {
    private Mirror() { }

    private static boolean broken;
    /** Высота зеркала в этом кадре и готов ли буфер. */
    public static float planeY;
    public static boolean ready;
    private static SimpleFramebuffer fb;
    private static boolean writing;

    /** Буфер, в который сейчас рисуют слои игры (null - обычный экран). */
    public static net.minecraft.client.gl.Framebuffer target() { return writing ? fb : null; }

    public static int texture() { return fb == null ? 0 : fb.getColorAttachment(); }

    public static void free() {
        if (fb != null) fb.delete();
        fb = null;
        ready = false;
    }

    /** Высота поверхности под игроком: относительно неё строится зеркальная копия. */
    private static float plane(MinecraftClient mc, float delta) {
        Vec3d p = mc.player.getLerpedPos(delta);
        var hit = mc.world.raycast(new RaycastContext(p.add(0, 0.4, 0), p.add(0, -12, 0), RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, mc.player));
        return hit.getType() == HitResult.Type.MISS ? Float.NaN : (float) hit.getPos().y;
    }

    /** Игрок и до шести ближайших существ. */
    private static List<Entity> entities(MinecraftClient mc) {
        List<Entity> out = new ArrayList<>();
        if (!dev.overvisuals.car.Cars.hidePlayer() && !mc.player.isSpectator()) out.add(mc.player);
        List<LivingEntity> near = mc.world.getEntitiesByClass(LivingEntity.class, mc.player.getBoundingBox().expand(14, 5, 14),
                e -> e != mc.player && !e.isInvisible() && !KillEffects.isHidden(e));
        near.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(mc.player)));
        // тех, кто за спиной, в кадре всё равно нет
        Vec3d eye = dev.overvisuals.Compat.camPos(mc.gameRenderer.getCamera()), look = Vec3d.fromPolar(0, mc.gameRenderer.getCamera().getYaw());
        int left = PostParams.quality() == 0 ? 3 : 6;
        for (LivingEntity e : near) {
            if (left == 0) break;
            if ((e.getX() - eye.x) * look.x + (e.getZ() - eye.z) * look.z < -1.5) continue;
            left--;
            out.addAll(ServerModels.withParts(e));
        }
        return out;
    }

    public static boolean wanted(MinecraftClient mc) {
        return !broken && mc.player != null && mc.world != null && Modules.GROUND_SHADER.enabled && Modules.GROUND_SHADER.on("self")
                && PostParams.wet(mc) > 0.01f;
    }

    public static void render(MinecraftClient mc, float delta) {
        ready = false;
        if (!wanted(mc) || GlowAura.capturing) return;
        float y = plane(mc, delta);
        // камера ниже земли или смотрит в небо - отражения не видно
        if (Float.isNaN(y) || dev.overvisuals.Compat.camPos(mc.gameRenderer.getCamera()).y < y || mc.gameRenderer.getCamera().getPitch() < -55) return;
        planeY = y;
        var imm = mc.getBufferBuilders().getEntityVertexConsumers();
        var main = mc.getFramebuffer();
        var disp = mc.getEntityRenderDispatcher();
        try {
            imm.draw();
            int half = PostParams.quality() < 2 ? 2 : 1; // отражение размыто - половины разрешения хватает
            int w = Math.max(1, main.textureWidth / half), h = Math.max(1, main.textureHeight / half);
            if (fb == null) {
                fb = new SimpleFramebuffer(w, h, true);
                fb.setTexFilter(GL11.GL_LINEAR);
            } else if (fb.textureWidth != w || fb.textureHeight != h) {
                fb.resize(w, h);
                fb.setTexFilter(GL11.GL_LINEAR);
            }
            fb.setClearColor(0, 0, 0, 0);
            fb.clear();
            fb.beginWrite(true);
            GlowAura.capturing = true;
            writing = true;
            GL11.glFrontFace(GL11.GL_CW); // зеркало меняет обход вершин
            Vec3d cam = mc.gameRenderer.getCamera().getPos();
            double up = y - cam.y;
            disp.setRenderShadows(false);
            for (Entity e : entities(mc)) {
                Vec3d p = e.getLerpedPos(delta);
                MatrixStack ms = new MatrixStack();
                ms.translate(0, up, 0);
                ms.scale(1, -1, 1);
                ms.translate(0, -up, 0);
                disp.render(e, p.x - cam.x, p.y - cam.y, p.z - cam.z, delta, ms, imm, disp.getLight(e, delta));
            }
            imm.draw();
            ready = true;
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Отражение игрока выключено: " + t);
        } finally {
            GL11.glFrontFace(GL11.GL_CCW);
            disp.setRenderShadows(mc.options.getEntityShadows().getValue());
            GlowAura.capturing = false;
            writing = false;
            main.beginWrite(true);
        }
    }
}
