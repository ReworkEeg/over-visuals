package dev.overvisuals.net;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Общая часть мода (работает и на сервере): игроки с Over Visuals сообщают о себе серверу,
 * а сервер с этим модом рассылает им список, чтобы у них был значок OV у ника.
 * Обычный сервер без мода эти сообщения просто не принимает.
 */
public final class OvNetwork implements ModInitializer {
    /** Клиент: "у меня есть Over Visuals". */
    public record Hello() implements CustomPayload {
        public static final Id<Hello> ID = new Id<>(Identifier.of("overvisuals", "hello"));
        public static final PacketCodec<RegistryByteBuf, Hello> CODEC = PacketCodec.unit(new Hello());

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Сервер: список всех игроков с модом. */
    public record Users(List<UUID> uuids) implements CustomPayload {
        public static final Id<Users> ID = new Id<>(Identifier.of("overvisuals", "users"));
        public static final PacketCodec<RegistryByteBuf, Users> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC.collect(PacketCodecs.toList()), Users::uuids, Users::new);

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Шахматы: сообщение другому игроку с модом (to - кому, from - от кого, data - текст хода). */
    public record ChessMsg(UUID to, UUID from, String data) implements CustomPayload {
        public static final Id<ChessMsg> ID = new Id<>(Identifier.of("overvisuals", "chess"));
        public static final PacketCodec<RegistryByteBuf, ChessMsg> CODEC = PacketCodec.tuple(
                Uuids.PACKET_CODEC, ChessMsg::to, Uuids.PACKET_CODEC, ChessMsg::from, PacketCodecs.STRING, ChessMsg::data, ChessMsg::new);

        @Override
        public Id<? extends CustomPayload> getId() { return ID; }
    }

    private static final Set<UUID> USERS = new LinkedHashSet<>();

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Hello.ID, Hello.CODEC);
        PayloadTypeRegistry.playS2C().register(Users.ID, Users.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Hello.ID, (payload, context) -> {
            if (USERS.add(context.player().getUuid())) broadcast(context.server());
            else ServerPlayNetworking.send(context.player(), new Users(new ArrayList<>(USERS)));
        });
        PayloadTypeRegistry.playC2S().register(ChessMsg.ID, ChessMsg.CODEC);
        PayloadTypeRegistry.playS2C().register(ChessMsg.ID, ChessMsg.CODEC);
        // сервер с модом просто пересылает ход нужному игроку
        ServerPlayNetworking.registerGlobalReceiver(ChessMsg.ID, (payload, context) -> {
            if (payload.data().length() > 200) return;
            ServerPlayerEntity target = context.server().getPlayerManager().getPlayer(payload.to());
            if (target != null && ServerPlayNetworking.canSend(target, ChessMsg.ID)) {
                ServerPlayNetworking.send(target, new ChessMsg(payload.to(), context.player().getUuid(), payload.data()));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (USERS.remove(handler.getPlayer().getUuid())) broadcast(server);
        });
    }

    private static void broadcast(MinecraftServer server) {
        Users list = new Users(new ArrayList<>(USERS));
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (USERS.contains(p.getUuid()) && ServerPlayNetworking.canSend(p, Users.ID)) ServerPlayNetworking.send(p, list);
        }
    }
}
