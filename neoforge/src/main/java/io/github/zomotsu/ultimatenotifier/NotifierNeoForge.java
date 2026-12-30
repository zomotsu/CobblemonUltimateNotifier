package io.github.zomotsu.ultimatenotifier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/** NeoForge entry point: connects the shared code to NeoForge events, networking and config. */
@Mod(Notifier.MODID)
public final class NotifierNeoForge {
    public NotifierNeoForge(IEventBus modBus, ModContainer container) {
        Platform.set(new NeoForgePlatform());
        OldHostSettings.convert(FMLPaths.CONFIGDIR.get(), FMLPaths.GAMEDIR.get().resolve("defaultconfigs"));
        // COMMON, not SERVER: NeoForge locks SERVER settings while the world is open to other players.
        container.registerConfig(ModConfig.Type.COMMON, NotifierConfig.SPEC);
        modBus.addListener(NotifierNeoForge::registerPayloads);

        SpawnWatcher watcher = new SpawnWatcher();
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            // Entities loaded together with a chunk are not new spawns.
            if (!event.loadedFromDisk()) {
                watcher.onNewEntity(event.getEntity(), event.getLevel());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> watcher.onServerTick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> watcher.onServerStopping());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            watcher.onServerStopped();
            BiomeRares.onServerStopped();
        });
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) ->
                BiomeRares.onDatapackSync(event.getPlayer() == null, event.getRelevantPlayers().toList()));
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(Notifier::subscribeToMods));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // Optional, so players without the mod (or with an older one) can still join.
        event.registrar(NotifierNetwork.VERSION).optional().playToClient(SpawnInfo.TYPE, SpawnInfo.STREAM_CODEC,
                (info, context) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        NotifierNetwork.onSpawn(info);
                    }
                });
        event.registrar(NotifierNetwork.VERSION).optional().playToClient(CryPayload.TYPE, CryPayload.STREAM_CODEC,
                (cry, context) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        NotifierNetwork.onCry(cry);
                    }
                });
        event.registrar(NotifierNetwork.VERSION).optional().playToClient(GlowPayload.TYPE, GlowPayload.STREAM_CODEC,
                (glow, context) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        NotifierNetwork.onGlow(glow);
                    }
                });
        event.registrar(NotifierNetwork.VERSION).optional().playToClient(WatchedSpawn.TYPE, WatchedSpawn.STREAM_CODEC,
                (spawn, context) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        NotifierNetwork.onWatched(spawn);
                    }
                });
        event.registrar(NotifierNetwork.VERSION).optional().playToServer(WatchPayload.TYPE, WatchPayload.STREAM_CODEC,
                (watch, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        SpawnWatcher.onWatchList(player, watch);
                    }
                });
        event.registrar(NotifierNetwork.VERSION).optional().playToClient(BiomeRares.TYPE, BiomeRares.STREAM_CODEC,
                (rares, context) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        NotifierNetwork.onBiomeRares(rares);
                    }
                });
    }

    private static final class NeoForgePlatform implements Platform {
        @Override
        public boolean isModLoaded(String modId) {
            return ModList.get().isLoaded(modId);
        }

        @Override
        public boolean isClient() {
            return FMLEnvironment.dist.isClient();
        }

        @Override
        public List<ModFile> modFiles() {
            return ModList.get().getModFiles().stream().<ModFile>map(NeoForgeModFile::new).toList();
        }

        @Override
        public @Nullable ModFile ownFile() {
            ModList modList = ModList.get();
            IModFileInfo info = modList == null ? null : modList.getModFileById(Notifier.MODID);
            return info == null ? null : new NeoForgeModFile(info);
        }

        @Override
        public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
            return player.connection.hasChannel(type);
        }

        @Override
        public void send(ServerPlayer player, CustomPacketPayload payload) {
            PacketDistributor.sendToPlayer(player, payload);
        }

        /** Same place as before the Fabric port: PlayerPersisted/cobblemon_ultimate_notifier, kept after death. */
        @Override
        public CompoundTag playerData(ServerPlayer player) {
            return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(Notifier.MODID).copy();
        }

        @Override
        public void setPlayerData(ServerPlayer player, CompoundTag data) {
            CompoundTag root = player.getPersistentData();
            CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
            persisted.put(Notifier.MODID, data);
            root.put(Player.PERSISTED_NBT_TAG, persisted);
        }
    }

    private record NeoForgeModFile(IModFileInfo info) implements Platform.ModFile {
        @Override
        public String name() {
            return info.getFile().getFileName();
        }

        @Override
        public Path find(String... parts) {
            return info.getFile().findResource(parts);
        }
    }
}
