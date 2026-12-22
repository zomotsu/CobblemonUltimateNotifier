package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Which cry a Pokemon has and where and how loud to play it. Shared by the server and the client. */
public final class Cries {
    /** How far from the listener a directional cry is placed. */
    static final double DIRECTION_OFFSET = 10.0;
    /** Vanilla attenuation distance; Cobblemon's cries do not set their own. */
    private static final double ATTENUATION = 16.0;
    /** A sound placed away from the listener can never be heard at full gain, so the target is capped. */
    private static final float MAX_GAIN = 0.95F;

    private Cries() {
    }

    /** Where to play a sound and the volume to give it. */
    public record Placement(Vec3 point, float volume) {
    }

    /**
     * Cry sound ids for this Pokemon, best first. Cobblemon names form cries "pokemon.&lt;species&gt;_&lt;aspect&gt;.cry"
     * (lycanroc_dusk, raichu_alolan, palafin_hero); the cries found in the mod jars give the exact spelling
     * ("chi-yu" for the species "chiyu"). The plain guess is kept last for a cry that only a resource pack adds.
     */
    public static List<ResourceLocation> candidates(Pokemon pokemon) {
        return candidates(pokemon, null);
    }

    /**
     * Species whose cry stands in for a silent one, by species-name prefix. Base Cobblemon has only silent
     * placeholders for every legendary, mythical, Ultra Beast and Paradox cry, so these are ordinary Pokemon.
     */
    private static final java.util.Map<String, String> RELATED = java.util.Map.of(
            "iron", "metagross", "tapu", "ampharos", "regi", "golurk", "ultra", "vikavolt");

    /**
     * Fallback cries after the species' own: custom sound, a related species, the group's species from the config, then a
     * built-in one: configs written before 1.7.6 name species whose cry is silent (dialga and others).
     */
    public static List<ResourceLocation> fallbacks(String species, SpawnWatcher.Kind kind) {
        List<ResourceLocation> result = new ArrayList<>();
        if (kind == null || !NotifierConfig.SILENT_CRY_FALLBACK.get()) {
            return result;
        }
        String custom = NotifierConfig.CUSTOM_FALLBACK_SOUND.get().trim();
        if (!custom.isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(custom);
            if (id != null) {
                add(result, id);
            }
        }
        for (java.util.Map.Entry<String, String> related : RELATED.entrySet()) {
            if (species.startsWith(related.getKey()) && !species.equals(related.getValue())) {
                add(result, NotifySound.knownCry(related.getValue()));
            }
        }
        add(result, NotifySound.knownCry(switch (kind) {
            case LEGENDARY -> NotifierConfig.FALLBACK_LEGENDARY.get();
            case MYTHICAL -> NotifierConfig.FALLBACK_MYTHICAL.get();
            case ULTRA_BEAST -> NotifierConfig.FALLBACK_ULTRA_BEAST.get();
            case PARADOX -> NotifierConfig.FALLBACK_PARADOX.get();
        }));
        add(result, NotifySound.knownCry(builtInFallback(kind)));
        return result;
    }

    /** The species of a group whose cry is included in base Cobblemon; also the default of the config. */
    static String builtInFallback(SpawnWatcher.Kind kind) {
        return switch (kind) {
            case LEGENDARY -> NotifierConfig.CRY_LEGENDARY;
            case MYTHICAL -> NotifierConfig.CRY_MYTHICAL;
            case ULTRA_BEAST -> NotifierConfig.CRY_ULTRA_BEAST;
            case PARADOX -> NotifierConfig.CRY_PARADOX;
        };
    }

    public static List<ResourceLocation> candidates(Pokemon pokemon, SpawnWatcher.Kind kind) {
        String species = pokemon.getSpecies().getResourceIdentifier().getPath();
        List<ResourceLocation> result = new ArrayList<>();
        for (String aspect : new TreeSet<>(pokemon.getAspects())) {
            add(result, NotifySound.knownCry(species + aspect));
        }
        add(result, NotifySound.knownCry(species));
        add(result, ResourceLocation.fromNamespaceAndPath("cobblemon", "pokemon." + species + ".cry"));
        for (ResourceLocation fallback : fallbacks(species, kind)) {
            add(result, fallback);
        }
        return List.copyOf(result);
    }

    /** What the server itself plays (for players without the mod): the first cry found in the jars, else the chime. */
    public static ResourceLocation serverChoice(List<ResourceLocation> candidates) {
        for (ResourceLocation id : candidates) {
            if (NotifySound.isKnownCry(id) && !NotifySound.isSilentInJar(id)) {
                return id;
            }
        }
        return NotifySound.CRY_FALLBACK.soundFor("");
    }

    private static void add(List<ResourceLocation> list, ResourceLocation id) {
        if (id != null && !list.contains(id)) {
            list.add(id);
        }
    }

    /**
     * Places a cry for a listener. A directional cry is put {@link #DIRECTION_OFFSET} blocks towards the Pokemon
     * (or at the Pokemon when it is closer), and its volume is raised to make up for the linear fall-off, so the
     * player hears about {@code gain} either way.
     */
    public static Placement place(Vec3 listener, Vec3 source, boolean directional, float gain) {
        if (!directional) {
            return new Placement(listener, gain);
        }
        Vec3 towards = source.subtract(listener);
        double distance = towards.length();
        if (distance < 1.0E-3) {
            return new Placement(listener, gain);
        }
        double offset = Math.min(distance, DIRECTION_OFFSET);
        Vec3 point = listener.add(towards.scale(offset / distance));
        return new Placement(point, volumeAt(gain, offset));
    }

    /**
     * Volume to give a sound {@code distance} blocks away so it is heard at {@code gain}. Minecraft plays a sound
     * with volume v at gain min(v, 1) * (1 - d / (16 * max(v, 1))): volume above 1 only widens the range.
     */
    static float volumeAt(float gain, double distance) {
        if (gain <= 0F || distance <= 0) {
            return Math.max(gain, 0F);
        }
        double target = Math.min(gain, MAX_GAIN);
        double base = 1.0 - distance / ATTENUATION;
        if (base > 0 && target <= base) {
            return (float) (target / base);
        }
        return (float) (distance / (ATTENUATION * (1.0 - target)));
    }
}
