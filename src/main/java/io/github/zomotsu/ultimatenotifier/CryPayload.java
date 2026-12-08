package io.github.zomotsu.ultimatenotifier;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A cry for a player who has the mod. Cobblemon cries exist only in the client sounds.json (they are not in the
 * server sound registry), so the client picks the first sound it really has and falls back to the shiny chime.
 *
 * @param sounds      candidate sound ids, best first (form cry, species cry)
 * @param source      where the Pokemon is now
 * @param gain        how loud the player should hear it, 0..1
 * @param directional place the sound towards the Pokemon instead of at the player
 */
public record CryPayload(List<ResourceLocation> sounds, Vec3 source, float gain, boolean directional)
        implements CustomPacketPayload {

    public static final Type<CryPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "cry_v1"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CryPayload> STREAM_CODEC =
            StreamCodec.of(CryPayload::write, CryPayload::read);

    private static void write(RegistryFriendlyByteBuf buf, CryPayload cry) {
        buf.writeVarInt(cry.sounds.size());
        for (ResourceLocation sound : cry.sounds) {
            buf.writeResourceLocation(sound);
        }
        buf.writeDouble(cry.source.x);
        buf.writeDouble(cry.source.y);
        buf.writeDouble(cry.source.z);
        buf.writeFloat(cry.gain);
        buf.writeBoolean(cry.directional);
    }

    private static CryPayload read(RegistryFriendlyByteBuf buf) {
        int count = Math.min(buf.readVarInt(), 16);
        List<ResourceLocation> sounds = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            sounds.add(buf.readResourceLocation());
        }
        Vec3 source = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        return new CryPayload(List.copyOf(sounds), source, buf.readFloat(), buf.readBoolean());
    }

    @Override
    public Type<CryPayload> type() {
        return TYPE;
    }
}
