package dev.overvisuals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/** Мелкие отличия API 1.21.11 от 1.21.4 в одном месте. */
public final class Compat {
    private Compat() { }

    public static Identifier skin(AbstractClientPlayerEntity p) {
        return p.getSkin().body().texturePath();
    }

    public static Identifier skin(java.util.UUID uuid) {
        return DefaultSkinHelper.getSkinTextures(uuid).body().texturePath();
    }

    public static Identifier skin(com.mojang.authlib.GameProfile profile) {
        try {
            var t = MinecraftClient.getInstance().getSkinProvider().supplySkinTextures(profile, false).get();
            if (t != null) return t.body().texturePath();
        } catch (Throwable ignored) { }
        return DefaultSkinHelper.getSkinTextures(profile).body().texturePath();
    }

    public static NativeImageBackedTexture texture(NativeImage img) {
        return new NativeImageBackedTexture(() -> "overvisuals", img);
    }

    /** Плавная (линейная) фильтрация текстуры. */
    public static void linear(AbstractTexture tex) {
        try {
            ((dev.overvisuals.mixin.AbstractTextureAccessor) tex).overvisuals$setSampler(
                    RenderSystem.getSamplerCache().get(com.mojang.blaze3d.textures.AddressMode.CLAMP_TO_EDGE,
                            com.mojang.blaze3d.textures.AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false));
        } catch (Throwable ignored) { }
    }

    public static void linear(Identifier id) {
        linear(MinecraftClient.getInstance().getTextureManager().getTexture(id));
    }

    /** Значок эффекта зелья. */
    public static void effectIcon(DrawContext ctx, RegistryEntry<StatusEffect> effect, int x, int y, int size, int color) {
        Identifier id = effect.getKey().map(k -> k.getValue().withPrefixedPath("mob_effect/")).orElse(null);
        if (id == null) return;
        ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, id, x, y, size, size, color);
    }

    public static void texture(DrawContext ctx, Identifier id, int x, int y, float u, float v, int w, int h, int rw, int rh, int tw, int th) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, rw, rh, tw, th);
    }

    public static Identifier skin(net.minecraft.client.network.PlayerListEntry e) {
        return e.getSkinTextures().body().texturePath();
    }

    public static java.util.UUID id(net.minecraft.client.network.PlayerListEntry e) {
        return e.getProfile().id();
    }

    public static float tickDelta() {
        return net.minecraft.client.MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(true);
    }

    public static boolean invertY() {
        return net.minecraft.client.MinecraftClient.getInstance().options.getInvertMouseY().getValue();
    }

    public static boolean keyDown(int code) {
        return net.minecraft.client.util.InputUtil.isKeyPressed(net.minecraft.client.MinecraftClient.getInstance().getWindow(), code);
    }

    public static net.minecraft.util.math.Vec3d pos(net.minecraft.entity.Entity e) {
        return e.getEntityPos();
    }

    public static int slot(net.minecraft.entity.player.PlayerEntity p) {
        return p.getInventory().getSelectedSlot();
    }

    public static void setSlot(net.minecraft.entity.player.PlayerEntity p, int s) {
        p.getInventory().setSelectedSlot(s);
    }

    public static net.minecraft.util.math.Vec3d camPos(net.minecraft.client.render.Camera c) {
        return c.getCameraPos();
    }

    /** Скриншот как по F2 (файл в screenshots с датой в имени). */
    public static void screenshot(net.minecraft.client.MinecraftClient mc, java.util.function.Consumer<net.minecraft.text.Text> done) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(mc.runDirectory, null, mc.getFramebuffer(), 1, done);
    }

    /** Выход из мира или с сервера, как кнопка в меню паузы. */
    public static void quit(net.minecraft.client.MinecraftClient mc) {
        mc.getAbuseReportContext().tryShowDraftScreen(mc, mc.currentScreen,
                () -> mc.disconnect(net.minecraft.client.world.ClientWorld.QUITTING_MULTIPLAYER_TEXT), true);
    }
    /** Ник игрока из таба. */
    public static String name(net.minecraft.client.network.PlayerListEntry e) {
        return e.getProfile().name();
    }

    /** Сдвиг части модели (в пикселях модели). */
    public static void move(net.minecraft.client.model.ModelPart p, float x, float y, float z) {
        p.originX += x;
        p.originY += y;
        p.originZ += z;
    }

    private static net.minecraft.entity.player.SkinTextures own() {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            var t = mc.getSkinProvider().supplySkinTextures(mc.getGameProfile(), false).get();
            if (t != null) return t;
        } catch (Throwable ignored) { }
        return DefaultSkinHelper.getSkinTextures(mc.getGameProfile());
    }

    /** Скин игрока, который запустил игру (работает и без мира). */
    public static Identifier ownSkin() { return own().body().texturePath(); }

    /** Тонкие ли у этого скина руки. */
    public static boolean slim() { return own().model() == net.minecraft.entity.player.PlayerSkinType.SLIM; }
}
