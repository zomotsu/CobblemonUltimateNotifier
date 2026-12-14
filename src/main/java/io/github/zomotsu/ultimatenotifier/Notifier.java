package io.github.zomotsu.ultimatenotifier;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(Notifier.MODID)
public final class Notifier {
    public static final String MODID = "cobblemon_ultimate_notifier";
    static final Logger LOGGER = LoggerFactory.getLogger("CobblemonUltimateNotifier");

    public Notifier(IEventBus modBus, ModContainer container) {
        // COMMON, not SERVER: NeoForge locks SERVER settings while the world is open to other players.
        container.registerConfig(ModConfig.Type.COMMON, NotifierConfig.SPEC);
        modBus.addListener(NotifierNetwork::register);
        SpawnWatcher watcher = new SpawnWatcher();
        NeoForge.EVENT_BUS.addListener(watcher::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(watcher::onServerTick);
        NeoForge.EVENT_BUS.addListener(watcher::onServerStopping);
        NeoForge.EVENT_BUS.addListener(watcher::onServerStopped);
        NeoForge.EVENT_BUS.addListener(BiomeRares::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(BiomeRares::onServerStopped);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            Marks.subscribeToCaptures();
            if (ModList.get().isLoaded("cobblemonraiddens")) {
                try {
                    RaidMarks.subscribe();
                } catch (RuntimeException | LinkageError error) {
                    LOGGER.warn("Cobblemon Raid Dens is installed, but its events do not match what this mod was built against ({}); "
                            + "raid advancements are disabled, everything else keeps working.", error.toString());
                }
            }
        }));
    }
}
