package io.github.zomotsu.ultimatenotifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared start of the mod. The loader entry points (NotifierNeoForge, NotifierFabric) call into this. */
public final class Notifier {
    public static final String MODID = "cobblemon_ultimate_notifier";
    static final Logger LOGGER = LoggerFactory.getLogger("CobblemonUltimateNotifier");

    private Notifier() {
    }

    /** Subscribes to the Cobblemon (and Raid Dens) events. Call once, after all mods are loaded. */
    static void subscribeToMods() {
        Marks.subscribeToCaptures();
        if (Platform.get().isModLoaded("cobblemonraiddens")) {
            try {
                RaidMarks.subscribe();
            } catch (RuntimeException | LinkageError error) {
                LOGGER.warn("Cobblemon Raid Dens is installed, but its events do not match what this mod was built against ({}); "
                        + "raid advancements are disabled, everything else keeps working.", error.toString());
            }
        }
    }
}
