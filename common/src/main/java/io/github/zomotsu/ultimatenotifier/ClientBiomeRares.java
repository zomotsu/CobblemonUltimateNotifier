package io.github.zomotsu.ultimatenotifier;

import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Client side: the rare Pokemon of biomes as the server sent them. */
final class ClientBiomeRares {
    private static Map<ResourceLocation, List<BiomeRares.Entry>> biomes = Map.of();

    private ClientBiomeRares() {
    }

    static void set(BiomeRares rares) {
        biomes = Map.copyOf(rares.biomes());
    }

    static void clear() {
        biomes = Map.of();
    }

    /** Names this player wants to see for the biome: by group, then by name. */
    static List<String> names(ResourceLocation biome) {
        if (!NotifierClientConfig.BIOME_LIST.get()) {
            return List.of();
        }
        Comparator<BiomeRares.Entry> byKind = Comparator.comparing(BiomeRares.Entry::kind);
        return biomes.getOrDefault(biome, List.of()).stream()
                .filter(entry -> NotifierClientConfig.wantsInBiome(entry.kind()))
                .filter(entry -> !entry.everywhere() || NotifierClientConfig.BIOME_EVERYWHERE.get())
                .sorted(byKind.thenComparing(entry -> entry.name().getString()))
                .map(entry -> entry.name().getString())
                .toList();
    }
}
