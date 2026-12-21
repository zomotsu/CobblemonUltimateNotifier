package io.github.zomotsu.ultimatenotifier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * The few things the shared code needs from the mod loader. NeoForge and Fabric each set their own at startup,
 * before anything else of the mod runs.
 */
public interface Platform {
    /** Whether a mod with this id is installed. */
    boolean isModLoaded(String modId);

    /** Whether this is the game client (also true for the server of a singleplayer world). */
    boolean isClient();

    /** Every installed mod file, Minecraft included, for reading files of other mods. */
    List<ModFile> modFiles();

    /** The file of this mod, or null if the loader does not know it (tests). */
    @Nullable
    ModFile ownFile();

    /** Whether the player's client has registered this payload, i.e. has this mod (in a version that knows it). */
    boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type);

    /** Sends a payload to one player. Check {@link #canSend} first. */
    void send(ServerPlayer player, CustomPacketPayload payload);

    /** A copy of this mod's data on the player, kept after death; empty if none. */
    CompoundTag playerData(ServerPlayer player);

    /** Replaces this mod's data on the player. */
    void setPlayerData(ServerPlayer player, CompoundTag data);

    /** One installed mod file. */
    interface ModFile {
        /** For log messages. */
        String name();

        /** A file inside the mod, by path parts ("assets", "cobblemon", "sounds.json"); null when it has none. */
        @Nullable
        Path find(String... parts);
    }

    /** The loader of this game. */
    static Platform get() {
        return Holder.platform;
    }

    static void set(Platform platform) {
        Holder.platform = Objects.requireNonNull(platform);
    }

    final class Holder {
        private static Platform platform;

        private Holder() {
        }
    }
}
