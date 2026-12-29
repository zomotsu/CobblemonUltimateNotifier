package io.github.zomotsu.ultimatenotifier;

import net.minecraft.resources.ResourceLocation;

import java.util.Set;

import static io.github.zomotsu.ultimatenotifier.NotifierClientConfig.*;

/** Optional client API. Bit order matches the six rows on the map page. */
public final class RadarMapSettings {
    private RadarMapSettings() {
    }

    public static int mask() {
        return (MAP_LEGENDARY.get() ? 1 : 0) | (MAP_MYTHICAL.get() ? 2 : 0)
                | (MAP_ULTRABEAST.get() ? 4 : 0) | (MAP_PARADOX.get() ? 8 : 0)
                | (MAP_SHINY.get() ? 16 : 0) | (MAP_LIST.get() ? 32 : 0);
    }

    /** RGB for the radar silhouette, independent of notification toggles. */
    public static int outlineColor(ResourceLocation species, Set<String> labels) {
        return SpawnWatcher.kindOf(labels, species.getPath())
                .map(NotifierClientConfig::nameColor)
                .orElseGet(() -> WATCH_COLOR.get().formatting()).getColor();
    }

    public static Set<ResourceLocation> species() {
        var names = WATCH_SPECIES.get();
        if (!MAP_LIST.get() || names.isEmpty()) return Set.of();
        return WatchNames.resolve(java.util.List.copyOf(names), WatchNames.index()).species();
    }
}
