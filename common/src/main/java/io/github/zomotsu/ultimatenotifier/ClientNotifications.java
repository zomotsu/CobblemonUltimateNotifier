package io.github.zomotsu.ultimatenotifier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Client side: shows a spawn received from the server by this player's own settings. Client only. */
final class ClientNotifications {
    private ClientNotifications() {
    }

    static void show(SpawnInfo info) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null
                || !NotifierClientConfig.NOTIFY_ME.get() || !NotifierClientConfig.wants(info.kind())) {
            return;
        }
        boolean otherDimension = !minecraft.level.dimension().location().equals(info.dimension());
        if (otherDimension && !NotifierClientConfig.OTHER_DIMENSIONS.get()) {
            return;
        }
        Messages.View view = NotifierClientConfig.view(info);
        NotifierClientConfig.MessagePlace place = NotifierClientConfig.MESSAGE_PLACE.get();
        if (place.chat()) {
            minecraft.gui.getChat().addMessage(Messages.build(info, view, otherDimension));
        }
        if (place.screen()) {
            ScreenText.show(info, view, otherDimension);
        }
        // A player who already heard the cry gets no second sound.
        if (info.notifySound()) {
            playSound(info.species());
        }
    }

    /** The sound of a message, as this player has set it; null when it is off. */
    static @Nullable SoundInstance playSound(ResourceLocation species) {
        float volume = NotifierClientConfig.VOLUME.get() / 100F;
        if (!NotifierClientConfig.PLAY_SOUND.get() || volume <= 0F) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ResourceLocation sound = NotifierClientConfig.SOUND_CHOICE.get().soundFor(species.getPath());
        // A resource pack may lack the cry; the client knows exactly which sounds it has.
        if (minecraft.getSoundManager().getSoundEvent(sound) == null || isSilent(minecraft, sound)) {
            sound = NotifySound.CRY_FALLBACK.soundFor(species.getPath());
        }
        SoundInstance played = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(sound), 1.0F, volume);
        minecraft.getSoundManager().play(played);
        return played;
    }

    private static final java.util.Map<ResourceLocation, Boolean> SILENT = new java.util.concurrent.ConcurrentHashMap<>();

    /** Forgets which cries are silent: resource packs (such as CCC) may have been turned on or off. */
    static void clearSilentCache() {
        SILENT.clear();
    }

    /**
     * Whether the first file of a sound is a tiny placeholder .ogg (Cobblemon ships silent ones for most species;
     * a resource pack such as CCC replaces them with real cries). Only Cobblemon cries are checked; cached.
     */
    static boolean isSilent(Minecraft minecraft, ResourceLocation id) {
        if (!id.getNamespace().equals("cobblemon") || !id.getPath().endsWith(".cry")) {
            return false;
        }
        return SILENT.computeIfAbsent(id, key -> {
            try {
                var events = minecraft.getSoundManager().getSoundEvent(key);
                var sound = events == null ? null : events.getSound(net.minecraft.util.RandomSource.create());
                if (sound == null || sound == net.minecraft.client.sounds.SoundManager.EMPTY_SOUND) {
                    return false;
                }
                // getLocation() is the sound id; the file is sounds/<id>.ogg, which getPath() gives.
                ResourceLocation file = sound.getPath();
                var resource = minecraft.getResourceManager().getResource(file);
                if (resource.isEmpty()) {
                    return false;
                }
                try (java.io.InputStream in = resource.get().open()) {
                    byte[] buffer = in.readNBytes(NotifySound.SILENT_MAX_BYTES);
                    boolean silent = buffer.length < NotifySound.SILENT_MAX_BYTES;
                    if (silent) {
                        Notifier.LOGGER.info("The cry {} is a silent placeholder ({} bytes), using a fallback", key,
                                buffer.length);
                    }
                    return silent;
                }
            } catch (java.io.IOException | RuntimeException exception) {
                return false;
            }
        });
    }

    /** Plays a spawn cry (or its repeat) in the world, towards the Pokemon when the host asks for it. */
    static void playCry(CryPayload cry) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || !NotifierClientConfig.NOTIFY_ME.get()
                || cry.gain() <= 0F) {
            return;
        }
        // Cobblemon cries live only in the client sounds.json, so the client decides which one exists.
        ResourceLocation sound = null;
        for (ResourceLocation candidate : cry.sounds()) {
            if (minecraft.getSoundManager().getSoundEvent(candidate) != null && !isSilent(minecraft, candidate)) {
                sound = candidate;
                break;
            }
        }
        if (sound == null) {
            sound = NotifySound.CRY_FALLBACK.soundFor("");
        }
        Notifier.LOGGER.info("Playing the cry {} (candidates: {})", sound, cry.sounds());
        Vec3 listener = minecraft.gameRenderer.getMainCamera().getPosition();
        Cries.Placement placement = Cries.place(listener, cry.source(), cry.directional(), cry.gain());
        minecraft.getSoundManager().play(new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(sound),
                SoundSource.MASTER, placement.volume(), 1.0F, SoundInstance.createUnseededRandom(),
                placement.point().x, placement.point().y, placement.point().z));
    }
}
