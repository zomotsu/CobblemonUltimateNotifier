package io.github.zomotsu.ultimatenotifier;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.TranslatableEnum;
import net.neoforged.neoforgespi.language.IModFileInfo;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The sound played with a spawn message. Shown as a cycle button in the config screen. */
public enum NotifySound implements TranslatableEnum {
    POKEMON_CRY(null, "Pokemon cry"),
    SHINY_CHIME("cobblemon:particle.wild_shiny_chime", "Shiny chime"),
    EVOLUTION("cobblemon:evolution.notification", "Evolution"),
    BELL("minecraft:block.bell.use", "Bell"),
    CHALLENGE("minecraft:ui.toast.challenge_complete", "Challenge fanfare");

    /** Played instead of a cry when the species has none. */
    static final NotifySound CRY_FALLBACK = SHINY_CHIME;

    private final ResourceLocation sound;
    private final String fallbackName;

    /**
     * Cry sound names found in the cobblemon sounds.json files, keyed by the species name without
     * punctuation ("chiyu" -> "pokemon.chi-yu.cry"); read once.
     */
    private static volatile Map<String, String> knownCries;
    /** Cry sound keys whose file in the mod jar is the silent placeholder. */
    private static volatile java.util.Set<String> silentCries = java.util.Set.of();
    /** Smaller than this an .ogg is the silent placeholder (Cobblemon 1.8.4 ships 3574-byte ones; real cries are far larger). */
    public static final int SILENT_MAX_BYTES = 6000;

    NotifySound(String sound, String fallbackName) {
        this.sound = sound == null ? null : ResourceLocation.parse(sound);
        this.fallbackName = fallbackName;
    }

    @Override
    public Component getTranslatedName() {
        return Component.translatableWithFallback(
                Notifier.MODID + ".sound." + name().toLowerCase(Locale.ROOT), fallbackName);
    }

    /** Sound id for this choice and species (the species id path, for example "jirachi"). */
    public ResourceLocation soundFor(String species) {
        if (this != POKEMON_CRY) {
            return sound;
        }
        // Cobblemon names a few cries differently from the species id: "chi-yu" for the species "chiyu".
        String cry = cries().get(squash(species));
        return cry != null ? ResourceLocation.fromNamespaceAndPath("cobblemon", cry) : CRY_FALLBACK.sound;
    }

    /**
     * The cry found in the mod jars for a name compared without punctuation ("chiyu", "lycanrocdusk"), or null.
     * Not the sound registry: Cobblemon does not register its cries on the server.
     */
    static ResourceLocation knownCry(String name) {
        String cry = cries().get(squash(name));
        return cry == null ? null : ResourceLocation.fromNamespaceAndPath("cobblemon", cry);
    }

    /** Whether a cobblemon cry id was found in the mod jars. */
    public static boolean isKnownCry(ResourceLocation id) {
        return id.getNamespace().equals("cobblemon") && cries().containsValue(id.getPath());
    }

    /** Whether the mod jars hold only the silent placeholder for this cry (a client resource pack may still fix it). */
    static boolean isSilentInJar(ResourceLocation id) {
        cries();
        return silentCries.contains(id.getPath());
    }

    /**
     * The server cannot see client sound definitions, so the cries are read from the mod jars directly.
     * Every mod that adds a "cobblemon" sounds.json is included (Cobblemon itself and species add-ons).
     */
    private static Map<String, String> cries() {
        Map<String, String> result = knownCries;
        if (result != null) {
            return result;
        }
        result = new HashMap<>();
        java.util.Set<String> silent = new java.util.HashSet<>();
        for (IModFileInfo info : ModList.get().getModFiles()) {
            Path file = info.getFile().findResource("assets", "cobblemon", "sounds.json");
            if (!Files.isRegularFile(file)) {
                continue;
            }
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonObject sounds = JsonParser.parseReader(reader).getAsJsonObject();
                for (String key : sounds.keySet()) {
                    if (key.startsWith("pokemon.") && key.endsWith(".cry") && key.length() > 12) {
                        String name = squash(key.substring(8, key.length() - 4));
                        // An exact "pokemon.<species>.cry" wins over a spelling that only matches without punctuation.
                        if (!result.containsKey(name) || key.equals("pokemon." + name + ".cry")) {
                            result.put(name, key);
                        }
                        if (isPlaceholder(info, sounds.get(key))) {
                            silent.add(key);
                        } else {
                            silent.remove(key);
                        }
                    }
                }
            } catch (IOException | RuntimeException exception) {
                Notifier.LOGGER.warn("Could not read Pokemon cries from {}", info.getFile().getFileName(), exception);
            }
        }
        Notifier.LOGGER.info("Found {} Pokemon cry sounds, {} of them are silent placeholders in the mod jars"
                + " (a resource pack may still replace them on the client)", result.size(), silent.size());
        silentCries = java.util.Set.copyOf(silent);
        knownCries = Map.copyOf(result);
        return knownCries;
    }

    /** Whether the first sound of a sounds.json entry is a tiny .ogg in this mod file (a silent placeholder). */
    private static boolean isPlaceholder(IModFileInfo info, com.google.gson.JsonElement entry) {
        try {
            com.google.gson.JsonArray list = entry.getAsJsonObject().getAsJsonArray("sounds");
            if (list == null || list.isEmpty()) {
                return false;
            }
            com.google.gson.JsonElement first = list.get(0);
            String name = first.isJsonObject() ? first.getAsJsonObject().get("name").getAsString() : first.getAsString();
            ResourceLocation id = ResourceLocation.parse(name);
            Path ogg = info.getFile().findResource("assets", id.getNamespace(), "sounds", id.getPath() + ".ogg");
            return Files.isRegularFile(ogg) && Files.size(ogg) < SILENT_MAX_BYTES;
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    /** Lower case, letters and digits only. */
    private static String squash(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
