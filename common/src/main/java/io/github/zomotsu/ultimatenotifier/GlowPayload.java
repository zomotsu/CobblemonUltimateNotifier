package io.github.zomotsu.ultimatenotifier;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The glow at the edge of the screen that goes with a cry: it names nobody, only shows the side the cry came from.
 * Its own payload, so that players with an older version of the mod keep getting the cry.
 *
 * @param kind        gives the colour
 * @param source      where the Pokemon is now
 * @param directional glow on the side of the Pokemon instead of all around
 * @param isRepeat    the quiet second cry, with a weaker glow
 */
public record GlowPayload(SpawnWatcher.Kind kind, Vec3 source, boolean directional, boolean isRepeat)
        implements CustomPacketPayload {

    public static final Type<GlowPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "glow_v1"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GlowPayload> STREAM_CODEC =
            StreamCodec.of(GlowPayload::write, GlowPayload::read);

    /** How long the glow lasts, and how much of it is the rise. */
    public static final long MILLIS = 3500;
    private static final float RISE = 0.18F;

    private static void write(RegistryFriendlyByteBuf buf, GlowPayload glow) {
        buf.writeEnum(glow.kind);
        buf.writeDouble(glow.source.x);
        buf.writeDouble(glow.source.y);
        buf.writeDouble(glow.source.z);
        buf.writeBoolean(glow.directional);
        buf.writeBoolean(glow.isRepeat);
    }

    private static GlowPayload read(RegistryFriendlyByteBuf buf) {
        return new GlowPayload(buf.readEnum(SpawnWatcher.Kind.class),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readBoolean(), buf.readBoolean());
    }

    /**
     * Where the source is for a viewer, in degrees clockwise on the screen: 0 ahead (top edge), 90 on the right,
     * 180 behind (bottom edge).
     */
    public static float bearing(Vec3 viewer, float yaw, Vec3 source) {
        double toSource = Math.toDegrees(Math.atan2(viewer.x - source.x, source.z - viewer.z));
        return Mth.positiveModulo((float) toSource - yaw, 360F);
    }

    /** How bright a point of the edge is, 0..1, by its angle from the side that glows. */
    public static float spread(float degrees) {
        float half = (1F + Mth.cos(degrees * Mth.DEG_TO_RAD)) / 2F;
        return half * half * half * half;
    }

    /** Brightness over time, 0..1: a soft rise and a longer fade, no flash. */
    public static float brightness(long age) {
        float t = (float) age / MILLIS;
        if (t <= 0F || t >= 1F) {
            return 0F;
        }
        float x = t < RISE ? t / RISE : 1F - (t - RISE) / (1F - RISE);
        return x * x * (3F - 2F * x);
    }

    @Override
    public Type<GlowPayload> type() {
        return TYPE;
    }
}
