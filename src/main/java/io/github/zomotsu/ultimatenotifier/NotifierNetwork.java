package io.github.zomotsu.ultimatenotifier;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The spawn payload. Optional, so players without the mod (or with an older one) can still join. */
public final class NotifierNetwork {
    private static final String VERSION = "1";

    private NotifierNetwork() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(VERSION).optional().playToClient(SpawnInfo.TYPE, SpawnInfo.STREAM_CODEC,
                NotifierNetwork::onClient);
        event.registrar(VERSION).optional().playToClient(CryPayload.TYPE, CryPayload.STREAM_CODEC,
                NotifierNetwork::onCry);
        event.registrar(VERSION).optional().playToClient(BiomeRares.TYPE, BiomeRares.STREAM_CODEC,
                NotifierNetwork::onBiomeRares);
    }

    /**
     * True when the player's client has this mod and builds the message itself. A player without a real
     * network channel (made by a mod or a test) gets the ready chat message instead.
     */
    public static boolean canReceive(ServerPlayer player) {
        try {
            return player.connection != null && player.connection.hasChannel(SpawnInfo.TYPE);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    /** True when the player's client has 1.7.0 or newer and picks the cry itself. */
    public static boolean canReceiveCry(ServerPlayer player) {
        try {
            return player.connection != null && player.connection.hasChannel(CryPayload.TYPE);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static void onCry(CryPayload cry, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            ClientNotifications.playCry(cry);
        }
    }

    /** True when the player's client has the mod and takes the rare Pokemon list of biomes. */
    static boolean canReceiveBiomeRares(ServerPlayer player) {
        try {
            return player.connection != null && player.connection.hasChannel(BiomeRares.TYPE);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    static void sendBiomeRares(ServerPlayer player, BiomeRares rares) {
        if (canReceiveBiomeRares(player)) {
            PacketDistributor.sendToPlayer(player, rares);
        }
    }

    private static void onBiomeRares(BiomeRares rares, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            ClientBiomeRares.set(rares);
        }
    }

    private static void onClient(SpawnInfo info, IPayloadContext context) {
        // Runs on the client main thread. The client class is only touched on the client.
        if (FMLEnvironment.dist.isClient()) {
            ClientNotifications.show(info);
        }
    }
}
