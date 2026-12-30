package io.github.zomotsu.ultimatenotifier;

import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.config.ModConfig;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/** Fabric entry point: connects the shared code to Fabric API events, networking and Forge Config API Port. */
public final class NotifierFabric implements ModInitializer {
    private static final SpawnWatcher WATCHER = new SpawnWatcher();

    /** This mod's data on a player (caught legendaries for the advancements), saved with the player and kept after death. */
    private static final AttachmentType<CompoundTag> PLAYER_DATA = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "player_data"),
            builder -> builder.persistent(CompoundTag.CODEC).copyOnDeath());

    /** Server tick of the last /reload seen; the datapacks are then sent to each player in turn. */
    private static int reloadTick = -1;

    @Override
    public void onInitialize() {
        Platform.set(new FabricPlatform());
        FabricLoader loader = FabricLoader.getInstance();
        OldHostSettings.convert(loader.getConfigDir(), loader.getGameDir().resolve("defaultconfigs"));
        // COMMON, not SERVER, the same as on NeoForge (one file, config/cobblemon_ultimate_notifier-common.toml).
        NeoForgeConfigRegistry.INSTANCE.register(Notifier.MODID, ModConfig.Type.COMMON, NotifierConfig.SPEC);

        // Fabric channels are optional: players without the mod can still join.
        PayloadTypeRegistry.playS2C().register(SpawnInfo.TYPE, SpawnInfo.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(CryPayload.TYPE, CryPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(GlowPayload.TYPE, GlowPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(BiomeRares.TYPE, BiomeRares.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(WatchedSpawn.TYPE, WatchedSpawn.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(WatchPayload.TYPE, WatchPayload.STREAM_CODEC);
        // Fabric runs this on the server thread.
        ServerPlayNetworking.registerGlobalReceiver(WatchPayload.TYPE,
                (watch, context) -> SpawnWatcher.onWatchList(context.player(), watch));

        ServerTickEvents.END_SERVER_TICK.register(WATCHER::onServerTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> WATCHER.onServerStopping());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            WATCHER.onServerStopped();
            BiomeRares.onServerStopped();
            reloadTick = -1;
        });
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> {
            // After /reload this runs once for every player: collect the list again only for the first one.
            boolean reload = false;
            if (!joined) {
                int tick = player.server.getTickCount();
                reload = tick != reloadTick;
                reloadTick = tick;
            }
            BiomeRares.onDatapackSync(reload, List.of(player));
        });

        Notifier.subscribeToMods();
    }

    /**
     * Called by {@link io.github.zomotsu.ultimatenotifier.mixin.ServerLevelMixin} for every entity newly added to a
     * level (spawns, commands, eggs), but not for entities loaded together with a chunk.
     */
    public static void onNewEntity(Entity entity, ServerLevel level) {
        WATCHER.onNewEntity(entity, level);
    }

    private static final class FabricPlatform implements Platform {
        @Override
        public boolean isModLoaded(String modId) {
            return FabricLoader.getInstance().isModLoaded(modId);
        }

        @Override
        public boolean isClient() {
            return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
        }

        @Override
        public List<ModFile> modFiles() {
            return FabricLoader.getInstance().getAllMods().stream().<ModFile>map(FabricModFile::new).toList();
        }

        @Override
        public @Nullable ModFile ownFile() {
            return FabricLoader.getInstance().getModContainer(Notifier.MODID).map(FabricModFile::new).orElse(null);
        }

        @Override
        public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
            return ServerPlayNetworking.canSend(player, type);
        }

        @Override
        public void send(ServerPlayer player, CustomPacketPayload payload) {
            ServerPlayNetworking.send(player, payload);
        }

        @Override
        public CompoundTag playerData(ServerPlayer player) {
            CompoundTag data = player.getAttached(PLAYER_DATA);
            return data == null ? new CompoundTag() : data.copy();
        }

        @Override
        public void setPlayerData(ServerPlayer player, CompoundTag data) {
            player.setAttached(PLAYER_DATA, data.copy());
        }
    }

    private record FabricModFile(ModContainer container) implements Platform.ModFile {
        @Override
        public String name() {
            return container.getMetadata().getId();
        }

        @Override
        public @Nullable Path find(String... parts) {
            return container.findPath(String.join("/", parts)).orElse(null);
        }
    }
}
