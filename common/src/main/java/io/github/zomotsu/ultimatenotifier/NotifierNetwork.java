package io.github.zomotsu.ultimatenotifier;

import net.minecraft.server.level.ServerPlayer;

/**
 * The payloads of the mod. All are optional, so players without the mod (or with an older one) can still join.
 * Each loader registers them and calls the {@code on...} methods on the client main thread.
 */
public final class NotifierNetwork {
    public static final String VERSION = "1";

    private NotifierNetwork() {
    }

    /**
     * True when the player's client has this mod and builds the message itself. A player without a real
     * network channel (made by a mod or a test) gets the ready chat message instead.
     */
    public static boolean canReceive(ServerPlayer player) {
        return canSend(player, SpawnInfo.TYPE);
    }

    /** True when the player's client has 1.7.0 or newer and picks the cry itself. */
    public static boolean canReceiveCry(ServerPlayer player) {
        return canSend(player, CryPayload.TYPE);
    }

    /** True when the player's client has the mod and takes the rare Pokemon list of biomes. */
    static boolean canReceiveBiomeRares(ServerPlayer player) {
        return canSend(player, BiomeRares.TYPE);
    }

    private static boolean canSend(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
        try {
            return player.connection != null && Platform.get().canSend(player, type);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    static void sendSpawn(ServerPlayer player, SpawnInfo info) {
        Platform.get().send(player, info);
    }

    static void sendCry(ServerPlayer player, CryPayload cry) {
        Platform.get().send(player, cry);
    }

    /** Only for a client that knows it: the glow is an extra to the cry. */
    static void sendGlow(ServerPlayer player, GlowPayload glow) {
        if (canSend(player, GlowPayload.TYPE)) {
            Platform.get().send(player, glow);
        }
    }

    static void sendWatched(ServerPlayer player, WatchedSpawn spawn) {
        if (canSend(player, WatchedSpawn.TYPE)) {
            Platform.get().send(player, spawn);
        }
    }

    static void sendBiomeRares(ServerPlayer player, BiomeRares rares) {
        if (canReceiveBiomeRares(player)) {
            Platform.get().send(player, rares);
        }
    }

    // Client side. The loader calls these only on the game client.

    static void onSpawn(SpawnInfo info) {
        ClientNotifications.show(info);
    }

    static void onCry(CryPayload cry) {
        ClientNotifications.playCry(cry);
    }

    static void onGlow(GlowPayload glow) {
        CryGlow.show(glow);
    }

    static void onWatched(WatchedSpawn spawn) {
        ClientWatch.show(spawn);
    }

    static void onBiomeRares(BiomeRares rares) {
        ClientBiomeRares.set(rares);
    }
}
