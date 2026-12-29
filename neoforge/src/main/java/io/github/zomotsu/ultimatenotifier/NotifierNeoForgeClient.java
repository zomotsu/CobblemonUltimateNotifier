package io.github.zomotsu.ultimatenotifier;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client side: each player's own settings (cobblemon_ultimate_notifier-client.toml) and the "Config" button in the mod
 * list, which shows both the player's settings and the host's.
 */
@Mod(value = Notifier.MODID, dist = Dist.CLIENT)
public final class NotifierNeoForgeClient {
    public NotifierNeoForgeClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, NotifierClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) ->
                new SettingsHub(new ConfigurationScreen(mod, parent), parent, Notifier.MODID, SettingsScreen.PAGES, SettingsScreen::new, SidePanel::new));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            ClientBiomeRares.clear();
            CryGlow.clear();
            ScreenText.clear();
            ClientWatch.clear();
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ClientWatch.tick(() -> {
            var connection = Minecraft.getInstance().getConnection();
            return connection != null && connection.hasChannel(WatchPayload.TYPE);
        }, PacketDistributor::sendToServer));
        modBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerBelow(VanillaGuiLayers.TITLE, ScreenText.LAYER, ScreenText::render));
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerBelowAll(CryGlow.LAYER, CryGlow::render));
        // F3+T or a changed resource pack list may swap silent placeholder cries for real ones, or back.
        modBus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(
                (ResourceManagerReloadListener) resourceManager -> ClientNotifications.clearSilentCache()));
        // The overlay class touches Wandering Traveler, so it is loaded only next to it.
        if (ModList.get().isLoaded("wanderingtraveler")) {
            modBus.addListener((RegisterGuiLayersEvent event) ->
                    event.registerBelow(VanillaGuiLayers.TITLE, BiomeListOverlay.LAYER, BiomeListOverlay::render));
        }
    }
}
