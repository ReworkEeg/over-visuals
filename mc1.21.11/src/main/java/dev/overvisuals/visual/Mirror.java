package dev.overvisuals.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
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
    private static GpuTexture color, depth;
    private static GpuTextureView colorView, depthView;

    public static GpuTextureView view() { return colorView; }

    public static void free() {
        if (colorView != null) colorView.close();
        if (color != null) color.close();
        if (depthView != null) depthView.close();
        if (depth != null) depth.close();
        color = depth = null;
        colorView = depthView = null;
        ready = false;
    }

    private static void ensure(int w, int h) {
        if (color != null && color.getWidth(0) == w && color.getHeight(0) == h) return;
        free();
        var dev = RenderSystem.getDevice();
        color = dev.createTexture(() -> "Over Visuals mirror", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST,
                TextureFormat.RGBA8, w, h, 1, 1);
        colorView = dev.createTextureView(color);
        depth = dev.createTexture(() -> "Over Visuals mirror depth", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST,
                TextureFormat.DEPTH32, w, h, 1, 1);
        depthView = dev.createTextureView(depth);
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
        var dispatcher = mc.gameRenderer.getEntityRenderDispatcher();
        try {
            dispatcher.render();
            imm.draw();
            int half = PostParams.quality() < 2 ? 2 : 1; // отражение размыто - половины разрешения хватает
            ensure(Math.max(1, mc.getFramebuffer().textureWidth / half), Math.max(1, mc.getFramebuffer().textureHeight / half));
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(color, 0, depth, 1.0);
            GlowAura.capturing = true;
            RenderSystem.outputColorTextureOverride = colorView;
            RenderSystem.outputDepthTextureOverride = depthView;
            GL11.glFrontFace(GL11.GL_CW); // зеркало меняет обход вершин
            var camera = mc.gameRenderer.getCamera();
            Vec3d cam = camera.getCameraPos();
            var cs = new net.minecraft.client.render.state.CameraRenderState();
            cs.initialized = true;
            cs.pos = cam;
            cs.orientation = new org.joml.Quaternionf(camera.getRotation());
            var mgr = mc.getEntityRenderDispatcher();
            double up = y - cam.y;
            for (Entity e : entities(mc)) {
                Vec3d p = e.getLerpedPos(delta);
                var state = mgr.getAndUpdateRenderState(e, delta);
                state.shadowPieces.clear();
                state.displayName = null;
                MatrixStack ms = new MatrixStack();
                ms.translate(0, up, 0);
                ms.scale(1, -1, 1);
                ms.translate(0, -up, 0);
                mgr.render(state, cs, p.x - cam.x, p.y - cam.y, p.z - cam.z, ms, mc.gameRenderer.getEntityRenderCommandQueue());
            }
            dispatcher.render();
            imm.draw();
            ready = true;
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Over Visuals] Отражение игрока выключено: " + t);
        } finally {
            GL11.glFrontFace(GL11.GL_CCW);
            GlowAura.capturing = false;
            GlowAura.end();
        }
    }
}
