package dev.overvisuals;

import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;

/** Мелкие отличия API 1.21.4 от 1.21.11 (то, что общий код вызывает одинаково). */
public final class Compat {
    private Compat() { }

    public static Identifier skin(PlayerListEntry e) {
        return e.getSkinTextures().texture();
    }

    public static java.util.UUID id(PlayerListEntry e) {
        return e.getProfile().getId();
    }

    public static float tickDelta() {
        return net.minecraft.client.MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
    }

    public static boolean invertY() {
        return net.minecraft.client.MinecraftClient.getInstance().options.getInvertYMouse().getValue();
    }

    public static boolean keyDown(int code) {
        return net.minecraft.client.util.InputUtil.isKeyPressed(net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle(), code);
    }

    public static net.minecraft.util.math.Vec3d pos(net.minecraft.entity.Entity e) {
        return e.getPos();
    }

    public static int slot(net.minecraft.entity.player.PlayerEntity p) {
        return p.getInventory().selectedSlot;
    }

    public static void setSlot(net.minecraft.entity.player.PlayerEntity p, int s) {
        p.getInventory().selectedSlot = s;
    }

    public static net.minecraft.util.math.Vec3d camPos(net.minecraft.client.render.Camera c) {
        return c.getPos();
    }

    public static net.minecraft.client.texture.NativeImageBackedTexture texture(net.minecraft.client.texture.NativeImage img) {
        return new net.minecraft.client.texture.NativeImageBackedTexture(img);
    }

    /** Скриншот как по F2 (файл в screenshots с датой в имени). */
    public static void screenshot(net.minecraft.client.MinecraftClient mc, java.util.function.Consumer<net.minecraft.text.Text> done) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(mc.runDirectory, null, mc.getFramebuffer(), done);
    }

    public static Identifier skin(net.minecraft.client.network.AbstractClientPlayerEntity p) {
        return p.getSkinTextures().texture();
    }

    /** Выход из мира или с сервера, как кнопка в меню паузы. */
    public static void quit(net.minecraft.client.MinecraftClient mc) {
        boolean sp = mc.isInSingleplayer();
        net.minecraft.client.network.ServerInfo info = mc.getCurrentServerEntry();
        mc.world.disconnect();
        if (sp) mc.disconnect(new net.minecraft.client.gui.screen.MessageScreen(net.minecraft.text.Text.translatable("menu.savingLevel")));
        else mc.disconnect();
        net.minecraft.client.gui.screen.TitleScreen t = new net.minecraft.client.gui.screen.TitleScreen();
        if (sp) mc.setScreen(t);
        else if (info != null && info.isRealm()) mc.setScreen(new net.minecraft.client.realms.gui.screen.RealmsMainScreen(t));
        else mc.setScreen(new net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen(t));
    }
    /** Ник игрока из таба. */
    public static String name(net.minecraft.client.network.PlayerListEntry e) {
        return e.getProfile().getName();
    }

    /** Сдвиг части модели (в пикселях модели). */
    public static void move(net.minecraft.client.model.ModelPart p, float x, float y, float z) {
        p.pivotX += x;
        p.pivotY += y;
        p.pivotZ += z;
    }

    private static net.minecraft.client.util.SkinTextures own() {
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        return mc.getSkinProvider().getSkinTextures(mc.getGameProfile());
    }

    /** Скин игрока, который запустил игру (работает и без мира). */
    public static Identifier ownSkin() { return own().texture(); }

    /** Тонкие ли у этого скина руки. */
    public static boolean slim() { return own().model() == net.minecraft.client.util.SkinTextures.Model.SLIM; }
}
