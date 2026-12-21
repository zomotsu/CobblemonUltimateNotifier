package io.github.zomotsu.ultimatenotifier;

import java.util.Map;

/** Average colour of the letters of each Wandering Traveler title. */
final class BiomeColors {
    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("badlands", 0xC5712C),
            Map.entry("bamboo_jungle", 0x8A8D41),
            Map.entry("basalt_deltas", 0x56575B),
            Map.entry("beach", 0xCAD0D2),
            Map.entry("birch_forest", 0xA8B793),
            Map.entry("cherry_grove", 0xEE87BE),
            Map.entry("cold_ocean", 0x3449AD),
            Map.entry("crimson_forest", 0xAC2426),
            Map.entry("dappled_forest", 0xB7521D),
            Map.entry("dark_forest", 0x4C7427),
            Map.entry("deep_cold_ocean", 0x344AAD),
            Map.entry("deep_dark", 0x074C58),
            Map.entry("deep_frozen_ocean", 0x8FB6FA),
            Map.entry("deep_lukewarm_ocean", 0x3C8FC8),
            Map.entry("deep_ocean", 0x3159A7),
            Map.entry("desert", 0xDDD2A5),
            Map.entry("dripstone_caves", 0x876B5D),
            Map.entry("end_barrens", 0xDFE1A2),
            Map.entry("end_highlands", 0xDEE0A1),
            Map.entry("end_midlands", 0xDEE0A2),
            Map.entry("eroded_badlands", 0xAA6D38),
            Map.entry("flower_forest", 0x5E7A35),
            Map.entry("forest", 0x53782A),
            Map.entry("frozen_ocean", 0x8FB7FB),
            Map.entry("frozen_peaks", 0xBACFEE),
            Map.entry("frozen_river", 0xA3C3FB),
            Map.entry("grove", 0x627655),
            Map.entry("ice_spikes", 0xA1C0FA),
            Map.entry("jagged_peaks", 0xC3CBCB),
            Map.entry("jungle", 0x4C7315),
            Map.entry("lukewarm_ocean", 0x3D91CA),
            Map.entry("lush_caves", 0x7B8139),
            Map.entry("mangrove_swamp", 0x6D7928),
            Map.entry("meadow", 0x7EA869),
            Map.entry("mushroom_fields", 0xC07065),
            Map.entry("nether_wastes", 0x7A4436),
            Map.entry("ocean", 0x3159A7),
            Map.entry("old_growth_birch_forest", 0xA7B692),
            Map.entry("old_growth_pine_taiga", 0x535733),
            Map.entry("old_growth_spruce_taiga", 0x525834),
            Map.entry("pale_garden", 0x74746E),
            Map.entry("plains", 0x8BAC59),
            Map.entry("river", 0x325F9C),
            Map.entry("savanna", 0x857E44),
            Map.entry("savanna_plateau", 0x847D44),
            Map.entry("small_end_islands", 0xDADC9F),
            Map.entry("snowy_beach", 0xE3E4D4),
            Map.entry("snowy_plains", 0xDBE5EB),
            Map.entry("snowy_slopes", 0xD0DEE5),
            Map.entry("snowy_taiga", 0x617553),
            Map.entry("soul_sand_valley", 0x766657),
            Map.entry("sparse_jungle", 0x497515),
            Map.entry("stony_peaks", 0x8B8B8A),
            Map.entry("stony_shore", 0x7B7978),
            Map.entry("sulfur_caves", 0xBC9C5F),
            Map.entry("sunflower_plains", 0x8CAC4E),
            Map.entry("swamp", 0x6D683B),
            Map.entry("taiga", 0x4F6941),
            Map.entry("the_end", 0xE0E2A3),
            Map.entry("warm_ocean", 0x4B8EA3),
            Map.entry("warped_forest", 0x2D896C),
            Map.entry("windswept_forest", 0x576D46),
            Map.entry("windswept_gravelly_hills", 0x84807F),
            Map.entry("windswept_hills", 0x787878),
            Map.entry("windswept_savanna", 0x716E6A),
            Map.entry("wooded_badlands", 0x725E38));

    private BiomeColors() {
    }

    /** Colour for a vanilla biome, or the fallback. */
    static int of(String path, int fallback) {
        return COLORS.getOrDefault(path, fallback);
    }
}
