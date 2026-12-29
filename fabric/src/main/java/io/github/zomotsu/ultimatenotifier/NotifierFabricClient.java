package io.github.zomotsu.ultimatenotifier;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.client.ConfigScreenFactoryRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * Client side: each player's own settings (cobblemon_ultimate_notifier-client.toml) and the config screen in
 * Mod Menu, which shows both the player's settings and the host's.
 */
public final class NotifierFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        NeoForgeConfigRegistry.INSTANCE.register(Notifier.MODID, ModConfig.Type.CLIENT, NotifierClientConfig.SPEC);
        ConfigScreenFactoryRegistry.INSTANCE.register(Notifier.MODID, (mod, parent) ->
                new SettingsHub(new ConfigurationScreen(mod, parent), parent, Notifier.MODID, SettingsScreen.PAGES, SettingsScreen::new, SidePanel::new));

        // Fabric runs these on the client main thread.
        ClientPlayNetworking.registerGlobalReceiver(SpawnInfo.TYPE, (info, context) -> NotifierNetwork.onSpawn(info));
        ClientPlayNetworking.registerGlobalReceiver(CryPayload.TYPE, (cry, context) -> NotifierNetwork.onCry(cry));
        ClientPlayNetworking.registerGlobalReceiver(GlowPayload.TYPE, (glow, context) -> NotifierNetwork.onGlow(glow));
        ClientPlayNetworking.registerGlobalReceiver(WatchedSpawn.TYPE, (spawn, context) -> NotifierNetwork.onWatched(spawn));
        ClientPlayNetworking.registerGlobalReceiver(BiomeRares.TYPE,
                (rares, context) -> NotifierNetwork.onBiomeRares(rares));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientBiomeRares.clear();
            CryGlow.clear();
            ScreenText.clear();
            ClientWatch.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> ClientWatch.tick(
                () -> ClientPlayNetworking.canSend(WatchPayload.TYPE), ClientPlayNetworking::send));
        HudRenderCallback.EVENT.register(CryGlow::render);
        HudRenderCallback.EVENT.register(ScreenText::render);

        // F3+T or a changed resource pack list may swap silent placeholder cries for real ones, or back.
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "silent_cries");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager resourceManager) {
                        ClientNotifications.clearSilentCache();
                    }
                });

        // The overlay class touches Wandering Traveler, so it is loaded only next to it.
        if (FabricLoader.getInstance().isModLoaded("wanderingtraveler")) {
            HudRenderCallback.EVENT.register((gfx, delta) -> BiomeListOverlay.render(gfx, delta));
        }
    }
}
