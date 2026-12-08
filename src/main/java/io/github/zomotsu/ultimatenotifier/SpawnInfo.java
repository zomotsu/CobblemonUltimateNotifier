package io.github.zomotsu.ultimatenotifier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/**
 * One announced spawn, as the server sends it to players who have the mod. Each client builds the message
 * and plays the sound by its own settings, within what the host allows.
 *
 * @param name        translated species name (a translatable component, so every client shows its own language)
 * @param showName    the host allows the species name; otherwise the client shows the atmospheric line
 * @param showCoords  the host allows coordinates
 * @param showBiome   the host allows the biome
 * @param notifySound the client may play its notification sound; false when this player already heard the cry
 */
public record SpawnInfo(SpawnWatcher.Kind kind, ResourceLocation species, Component name, int level, boolean shiny,
                        BlockPos pos, Optional<ResourceLocation> biome, ResourceLocation dimension,
                        boolean showName, boolean showCoords, boolean showBiome, boolean notifySound)
        implements CustomPacketPayload {

    /* A new id instead of a new version: an older client simply lacks the channel and gets the chat message. */
    public static final Type<SpawnInfo> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "spawn_v3"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpawnInfo> STREAM_CODEC =
            StreamCodec.of(SpawnInfo::write, SpawnInfo::read);

    /** The same spawn for another player: only whether the notification sound may play differs. */
    public SpawnInfo withNotifySound(boolean value) {
        return new SpawnInfo(kind, species, name, level, shiny, pos, biome, dimension, showName, showCoords, showBiome,
                value);
    }

    private static void write(RegistryFriendlyByteBuf buf, SpawnInfo info) {
        buf.writeEnum(info.kind);
        buf.writeResourceLocation(info.species);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, info.name);
        buf.writeVarInt(info.level);
        buf.writeBoolean(info.shiny);
        buf.writeBlockPos(info.pos);
        buf.writeOptional(info.biome, (b, id) -> b.writeResourceLocation(id));
        buf.writeResourceLocation(info.dimension);
        buf.writeBoolean(info.showName);
        buf.writeBoolean(info.showCoords);
        buf.writeBoolean(info.showBiome);
        buf.writeBoolean(info.notifySound);
    }

    private static SpawnInfo read(RegistryFriendlyByteBuf buf) {
        return new SpawnInfo(buf.readEnum(SpawnWatcher.Kind.class), buf.readResourceLocation(),
                ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readBoolean(),
                buf.readBlockPos(), buf.readOptional(b -> b.readResourceLocation()), buf.readResourceLocation(),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
    }

    @Override
    public Type<SpawnInfo> type() {
        return TYPE;
    }
}
