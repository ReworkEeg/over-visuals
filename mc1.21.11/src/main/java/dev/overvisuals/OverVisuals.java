package dev.overvisuals;

import dev.overvisuals.core.Config;
import dev.overvisuals.core.Modules;
import dev.overvisuals.ui.ClickGui;
import dev.overvisuals.ui.Hud;
import dev.overvisuals.ui.MainMenu;
import net.minecraft.client.gui.screen.TitleScreen;
import dev.overvisuals.visual.Combat;
import dev.overvisuals.visual.Extras;
import dev.overvisuals.visual.Pet;
import dev.overvisuals.visual.Emotes;
import dev.overvisuals.visual.FakePlayer;
import dev.overvisuals.visual.KillEffects;
import dev.overvisuals.visual.WorldVisuals;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.ActionResult;

public class OverVisuals implements ClientModInitializer {
    private static final KeyBinding.Category CAT = KeyBinding.Category.create(net.minecraft.util.Identifier.of("overvisuals", "main"));

    @Override
    public void onInitializeClient() {
        Config.load();
        dev.overvisuals.ui.Cursor.init();
        net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry.register(
                c -> new dev.overvisuals.compat.CosPreview.Renderer(c.vertexConsumers()));
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof net.minecraft.client.render.entity.PlayerEntityRenderer pr) helper.register(new dev.overvisuals.cos.CosFeature(pr));
        });
        KeyBinding open = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.overvisuals.menu", InputUtil.Type.KEYSYM, 344, CAT)); // 344 = правый Shift
        KeyBinding emote = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.overvisuals.emote", InputUtil.Type.KEYSYM, 66, CAT)); // 66 = B
        KeyBinding inspect = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.overvisuals.inspect", InputUtil.Type.KEYSYM, 82, CAT)); // 82 = R
        KeyBinding zoom = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.overvisuals.zoom", InputUtil.Type.KEYSYM, 67, CAT)); // 67 = C

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            dev.overvisuals.visual.WaveMark.tick(client);
            dev.overvisuals.core.Accounts.fromLauncher();
            dev.overvisuals.ui.Island.key(client);
            dev.overvisuals.visual.TextureMin.tick(client);
            if (client.world != null) MainMenu.vanilla = false;
            if (client.currentScreen instanceof TitleScreen && !dev.overvisuals.core.Modules.MENU.get("setup").on())
                client.setScreen(new dev.overvisuals.ui.SetupScreen()); // первый запуск: привет, язык, вид меню
            else if (client.currentScreen instanceof TitleScreen && !MainMenu.vanilla) client.setScreen(new MainMenu());
            if (client.currentScreen != null && client.currentScreen.getClass() == net.minecraft.client.gui.screen.GameMenuScreen.class
                    && ((net.minecraft.client.gui.screen.GameMenuScreen) client.currentScreen).shouldShowMenu()
                    && dev.overvisuals.core.Modules.MENU.get("pause").on()) client.setScreen(new dev.overvisuals.ui.PauseMenu());
            while (open.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(dev.overvisuals.ui.ClickGui.menu());
            }
            if (client.world == null || client.player == null) {
                Combat.reset();
                FakePlayer.reset();
                Extras.reset();
                WorldVisuals.reset();
                dev.overvisuals.visual.WorldPlus.reset();
                Emotes.reset();
                return;
            }
            Modules.COSMETICS.enabled = true;
            Modules.PET.enabled = true;
            Emotes.tick(client, emote);
            // клавиша C занята в игре ("сохранить хотбар"), поэтому состояние читаем напрямую с клавиатуры
            dev.overvisuals.visual.Utilities.zoomKey(client.currentScreen == null && held(client, zoom));
            while (inspect.wasPressed()) dev.overvisuals.visual.Weapons.inspect();
            dev.overvisuals.visual.Weapons.tick(client);
            dev.overvisuals.car.Cars.tick(client);
            dev.overvisuals.ui.Island.Tps.tick(client);
            dev.overvisuals.visual.Utilities.tick(client);
            dev.overvisuals.visual.PlayerUtils.tick(client);
            dev.overvisuals.visual.FpsBoost.tick(client);
            dev.overvisuals.visual.PlayerPlus.tick(client);
            dev.overvisuals.visual.WorldPlus.tick(client);
            if (client.isPaused()) return;
            FakePlayer.tick(client);
            Combat.tick(client);
            Extras.tick(client);
            Pet.tick(client);
            WorldVisuals.tick(client);
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient()) {
                // FAIL: удар по манекену не уходит на сервер
                if (FakePlayer.hit(entity)) return ActionResult.FAIL;
                Combat.onAttack(entity);
                dev.overvisuals.visual.WorldPlus.onAttack(entity);
            }
            return ActionResult.PASS;
        });

        // сообщаем серверу с Over Visuals, что у нас тоже мод, и получаем список таких игроков
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
                dev.overvisuals.net.OvNetwork.Users.ID, (payload, context) -> dev.overvisuals.net.OvUsers.set(payload.uuids()));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            dev.overvisuals.ui.IslandInfo.message(message.getString()); // таймеры PvP/телепорта для Dynamic Island
            if (overlay) dev.overvisuals.visual.PlayerPlus.onMessage(message.getString()); // титры/actionbar "Победа!"
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            dev.overvisuals.net.OvUsers.clear();
            if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(dev.overvisuals.net.OvNetwork.Hello.ID)) {
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new dev.overvisuals.net.OvNetwork.Hello());
            }
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register(
                (world, chunk) -> dev.overvisuals.visual.ChunkAnim.forget(chunk.getPos().x, chunk.getPos().z));
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> dev.overvisuals.net.OvUsers.clear());

        // ники и метки над миром - под всем остальным HUD (таб, чат, скорборд, панели мода)
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.MISC_OVERLAYS,
                net.minecraft.util.Identifier.of("overvisuals", "world_labels"), (context, counter) -> dev.overvisuals.ui.HudPlus.world(context));
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CHAT, net.minecraft.util.Identifier.of("overvisuals", "hud"), (context, counter) -> {
            // под чатом и списком игроков: чат и таб всегда читаются поверх панелей мода
            context.getMatrices().pushMatrix();
            try {
                dev.overvisuals.ui.Gps.render(context);
                Hud.render(context);
                dev.overvisuals.ui.LoadScreen.outro(context);
            } finally {
                context.getMatrices().popMatrix();
            }
        });

        // /browser [адрес] - браузер внутри игры
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("browser")
                        .executes(c -> {
                            openBrowser(null);
                            return 1;
                        })
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                .argument("url", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(c -> {
                                    openBrowser(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "url"));
                                    return 1;
                                }))));

        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var L = (java.util.function.Function<String, com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>>)
                    net.fabricmc.fabric.api.client.command.v2.ClientCommandManager::literal;
            var name = (java.util.function.Supplier<com.mojang.brigadier.builder.RequiredArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource, String>>)
                    () -> net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString());
            dispatcher.register(L.apply("gps").then(name.get().executes(c -> {
                c.getSource().sendFeedback(net.minecraft.text.Text.literal(dev.overvisuals.ui.Gps.set(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name"))));
                return 1;
            })).executes(c -> { c.getSource().sendFeedback(net.minecraft.text.Text.literal("/gps <x> <z> или /gps off")); return 1; }));
            dispatcher.register(L.apply("wp")
                    .then(L.apply("add").executes(c -> { c.getSource().sendFeedback(net.minecraft.text.Text.literal(dev.overvisuals.visual.WorldPlus.addWaypoint(null))); return 1; })
                            .then(name.get().executes(c -> { c.getSource().sendFeedback(net.minecraft.text.Text.literal(
                                    dev.overvisuals.visual.WorldPlus.addWaypoint(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name")))); return 1; })))
                    .then(L.apply("del").then(name.get().executes(c -> {
                        boolean ok = dev.overvisuals.visual.WorldPlus.removeWaypoint(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name"));
                        c.getSource().sendFeedback(net.minecraft.text.Text.literal(ok ? "Точка удалена" : "Нет такой точки"));
                        return 1;
                    })))
                    .then(L.apply("clear").executes(c -> { dev.overvisuals.visual.WorldPlus.clearWaypoints(); c.getSource().sendFeedback(net.minecraft.text.Text.literal("Все точки этого мира удалены")); return 1; }))
                    .then(L.apply("list").executes(c -> {
                        var list = dev.overvisuals.visual.WorldPlus.here(net.minecraft.client.MinecraftClient.getInstance());
                        if (list.isEmpty()) c.getSource().sendFeedback(net.minecraft.text.Text.literal("Точек нет. /wp add <имя>"));
                        for (var w : list) c.getSource().sendFeedback(net.minecraft.text.Text.literal(String.format(java.util.Locale.ROOT,
                                "%s: %.0f %.0f %.0f", w.name(), w.x(), w.y(), w.z())));
                        return 1;
                    }))
                    .executes(c -> { c.getSource().sendFeedback(net.minecraft.text.Text.literal("/wp add <имя>, /wp del <имя>, /wp list, /wp clear")); return 1; }));
        });

        WorldRenderEvents.AFTER_ENTITIES.register(c -> {
            dev.overvisuals.compat.WorldRenderContext context = dev.overvisuals.compat.WorldRenderContext.of(c);
            WorldVisuals.render(context);
            KillEffects.render(context);
            dev.overvisuals.car.Cars.render(context);
            WorldVisuals.flush(context);
        });
        WorldRenderEvents.END_MAIN.register(c -> {
            WorldVisuals.flushLate(dev.overvisuals.compat.WorldRenderContext.of(c));
            dev.overvisuals.visual.Shaders.apply();
            dev.overvisuals.visual.Raindrops.draw();
        });

        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((c, outline) -> {
            if (!Modules.BLOCK_OVERLAY.enabled) return true;
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.world == null) return true;
            WorldVisuals.blockOverlay(dev.overvisuals.compat.WorldRenderContext.of(c),
                    new dev.overvisuals.compat.WorldRenderContext.BlockOutlineContext(outline.pos(), mc.world.getBlockState(outline.pos())));
            return false;
        });
    }

    /** Открыть браузер после того, как закроется чат с командой. */
    public static void openBrowser(String url) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        mc.send(() -> mc.setScreen(new dev.overvisuals.ui.BrowserScreen(url)));
    }

    /** Зажата ли клавиша бинда (клавиатура или мышь), даже если её же использует другой бинд. */
    private static boolean held(net.minecraft.client.MinecraftClient mc, KeyBinding kb) {
        InputUtil.Key k = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(kb);
        if (k.getCode() < 0) return false;
        long w = mc.getWindow().getHandle();
        if (k.getCategory() == InputUtil.Type.MOUSE) return org.lwjgl.glfw.GLFW.glfwGetMouseButton(w, k.getCode()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        return InputUtil.isKeyPressed(mc.getWindow(), k.getCode());
    }
}
