package io.github.zomotsu.ultimatenotifier;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Set;

/**
 * What one player asked to be told about, from the client to the server. Only the server sees every spawn, so it has to
 * know the list.
 *
 * @param shiny   any shiny Pokemon
 * @param species ids of the species on the list
 */
public record WatchPayload(boolean shiny, Set<ResourceLocation> species) implements CustomPacketPayload {
    /** More than anyone types by hand; keeps a broken client from sending the server a huge list. */
    static final int MAX_SPECIES = 512;
    public static final WatchPayload NOTHING = new WatchPayload(false, Set.of());

    public static final Type<WatchPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "watch_v1"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WatchPayload> STREAM_CODEC =
            StreamCodec.of(WatchPayload::write, WatchPayload::read);

    public WatchPayload {
        species = Set.copyOf(species);
    }

    public boolean matches(ResourceLocation id, boolean isShiny) {
        return shiny && isShiny || species.contains(id);
    }

    public boolean isEmpty() {
        return !shiny && species.isEmpty();
    }

    private static void write(RegistryFriendlyByteBuf buf, WatchPayload watch) {
        buf.writeBoolean(watch.shiny);
        buf.writeCollection(watch.species, (b, id) -> b.writeResourceLocation(id));
    }

    private static WatchPayload read(RegistryFriendlyByteBuf buf) {
        return new WatchPayload(buf.readBoolean(), buf.readCollection(
                net.minecraft.network.FriendlyByteBuf.limitValue(HashSet::new, MAX_SPECIES), b -> b.readResourceLocation()));
    }

    @Override
    public Type<WatchPayload> type() {
        return TYPE;
    }
}
