package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.Species;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Turns what a player typed into species: "Eevee", "mr mime" or the name in the language of the game. */
public final class WatchNames {
    /** @param unknown what was typed but is no Pokemon, as typed */
    public record Result(Set<ResourceLocation> species, List<String> unknown) {
    }

    private WatchNames() {
    }

    /** Every name a species can be typed by: its id and its name in the language of this game. */
    public static Map<String, ResourceLocation> index() {
        Map<String, ResourceLocation> names = new HashMap<>();
        for (Species species : PokemonSpecies.getSpecies()) {
            names.putIfAbsent(plain(species.getTranslatedName().getString()), species.getResourceIdentifier());
        }
        // The id wins over a name another species happens to have in some language.
        for (Species species : PokemonSpecies.getSpecies()) {
            names.put(plain(species.getResourceIdentifier().getPath()), species.getResourceIdentifier());
        }
        return names;
    }

    /** One entry may hold several names separated by commas. */
    public static Result resolve(Collection<? extends String> entries, Map<String, ResourceLocation> index) {
        Set<ResourceLocation> species = new LinkedHashSet<>();
        Set<String> unknown = new LinkedHashSet<>();
        for (String entry : entries) {
            for (String part : entry.split("[,;]")) {
                String typed = part.trim();
                if (typed.isEmpty()) {
                    continue;
                }
                String name = typed.toLowerCase(Locale.ROOT).startsWith("cobblemon:")
                        ? typed.substring("cobblemon:".length()) : typed;
                ResourceLocation id = index.get(plain(name));
                if (id == null) {
                    unknown.add(typed);
                } else if (species.size() < WatchPayload.MAX_SPECIES) {
                    species.add(id);
                }
            }
        }
        return new Result(species, List.copyOf(unknown));
    }

    /** Case, spaces, dots and dashes do not matter; the signs of the two Nidoran are the letters of their ids. */
    private static String plain(String name) {
        StringBuilder result = new StringBuilder();
        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) {
            switch (c) {
                case '♀' -> result.append('f');
                case '♂' -> result.append('m');
                case 'ё' -> result.append('е');
                case 'é' -> result.append('e');
                default -> {
                    if (Character.isLetterOrDigit(c)) {
                        result.append(c);
                    }
                }
            }
        }
        return result.toString();
    }
}
