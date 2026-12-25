package io.github.zomotsu.ultimatenotifier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * A Pokemon from the player's own list (or a shiny one) appeared nearby.
 *
 * @param source      where it is, for the glow
 * @param directional the host allows the side to be shown
 * @param pos         only when the host allows coordinates
 * @param biome       only when the host allows the biome
 */
public record WatchedSpawn(ResourceLocation species, Component name, int level, boolean shiny, Vec3 source,
                           boolean directional, Optional<BlockPos> pos, Optional<ResourceLocation> biome)
        implements CustomPacketPayload {

    public static final Type<WatchedSpawn> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "watched_v1"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WatchedSpawn> STREAM_CODEC =
            StreamCodec.of(WatchedSpawn::write, WatchedSpawn::read);

    private static void write(RegistryFriendlyByteBuf buf, WatchedSpawn spawn) {
        buf.writeResourceLocation(spawn.species);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, spawn.name);
        buf.writeVarInt(spawn.level);
        buf.writeBoolean(spawn.shiny);
        buf.writeVec3(spawn.source);
        buf.writeBoolean(spawn.directional);
        buf.writeOptional(spawn.pos, (b, at) -> b.writeBlockPos(at));
        buf.writeOptional(spawn.biome, (b, id) -> b.writeResourceLocation(id));
    }

    private static WatchedSpawn read(RegistryFriendlyByteBuf buf) {
        return new WatchedSpawn(buf.readResourceLocation(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf),
                buf.readVarInt(), buf.readBoolean(), buf.readVec3(), buf.readBoolean(),
                buf.readOptional(b -> b.readBlockPos()), buf.readOptional(b -> b.readResourceLocation()));
    }

    @Override
    public Type<WatchedSpawn> type() {
        return TYPE;
    }
}
