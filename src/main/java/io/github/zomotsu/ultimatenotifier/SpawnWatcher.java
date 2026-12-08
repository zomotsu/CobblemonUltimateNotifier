package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class SpawnWatcher {
    /** Saved on the Pokemon, so the same one is never announced twice. */
    private static final String ANNOUNCED_TAG = Notifier.MODID + "_announced";
    /** Owner, battle and other properties are applied shortly after the entity appears. */
    private static final int DELAY_TICKS = 5;
    private static final String RAID_NAMESPACE = "cobblemonraiddens";

    /** Test hook: receives every announcement that is about to be sent. */
    public static volatile Consumer<Announcement> listener = announcement -> { };

    public enum Kind {
        LEGENDARY("legendary", "A legendary Pokemon appeared: %s (Lv. %s)!", ChatFormatting.GOLD,
                NotifierConfig.LEGENDARY_NAME_COLOR),
        MYTHICAL("mythical", "A mythical Pokemon appeared: %s (Lv. %s)!", ChatFormatting.LIGHT_PURPLE,
                NotifierConfig.MYTHICAL_NAME_COLOR),
        ULTRA_BEAST("ultra_beast", "An Ultra Beast appeared: %s (Lv. %s)!", ChatFormatting.DARK_AQUA,
                NotifierConfig.ULTRA_BEAST_NAME_COLOR),
        PARADOX("paradox", "A Paradox Pokemon appeared: %s (Lv. %s)!", ChatFormatting.DARK_GREEN,
                NotifierConfig.PARADOX_NAME_COLOR);

        private final String key;
        private final String fallback;
        private final ChatFormatting color;
        private final ModConfigSpec.EnumValue<NameColor> nameColor;

        Kind(String key, String fallback, ChatFormatting color, ModConfigSpec.EnumValue<NameColor> nameColor) {
            this.key = key;
            this.fallback = fallback;
            this.color = color;
            this.nameColor = nameColor;
        }

        /** Colour of the headline text around the name. */
        public ChatFormatting color() {
            return color;
        }

        /** Part of the translation key of the headline. */
        public String key() {
            return key;
        }

        /** Headline used when the language file has no line. */
        public String fallback() {
            return fallback;
        }

        /** How this group is announced in chat; DEFAULT is resolved from the two global settings. */
        public NotifierConfig.ChatMode chatMode() {
            NotifierConfig.ChatMode mode = switch (this) {
                case LEGENDARY -> NotifierConfig.LEGENDARY_CHAT.get();
                case MYTHICAL -> NotifierConfig.MYTHICAL_CHAT.get();
                case ULTRA_BEAST -> NotifierConfig.ULTRA_BEAST_CHAT.get();
                case PARADOX -> NotifierConfig.PARADOX_CHAT.get();
            };
            if (mode != NotifierConfig.ChatMode.DEFAULT) {
                return mode;
            }
            if (!NotifierConfig.SHOW_CHAT_MESSAGE.get()) {
                return NotifierConfig.ChatMode.OFF;
            }
            return NotifierConfig.SHOW_POKEMON_NAME.get() ? NotifierConfig.ChatMode.NAMED
                    : NotifierConfig.ChatMode.HIDDEN;
        }

        /** Whether the species name is shown: an explicit mode decides, DEFAULT follows showPokemonName. */
        public boolean showsName() {
            NotifierConfig.ChatMode mode = switch (this) {
                case LEGENDARY -> NotifierConfig.LEGENDARY_CHAT.get();
                case MYTHICAL -> NotifierConfig.MYTHICAL_CHAT.get();
                case ULTRA_BEAST -> NotifierConfig.ULTRA_BEAST_CHAT.get();
                case PARADOX -> NotifierConfig.PARADOX_CHAT.get();
            };
            return mode == NotifierConfig.ChatMode.DEFAULT ? NotifierConfig.SHOW_POKEMON_NAME.get()
                    : mode == NotifierConfig.ChatMode.NAMED;
        }

        /** Whether this group's cry is played (on top of the global playPokemonCry). */
        public boolean cryEnabled() {
            return switch (this) {
                case LEGENDARY -> NotifierConfig.LEGENDARY_CRY.get();
                case MYTHICAL -> NotifierConfig.MYTHICAL_CRY.get();
                case ULTRA_BEAST -> NotifierConfig.ULTRA_BEAST_CRY.get();
                case PARADOX -> NotifierConfig.PARADOX_CRY.get();
            };
        }

        /** Colour of the Pokemon name, from the config. Mythical labelled as legendary get the legendary one. */
        public ChatFormatting nameColor() {
            return nameColor.get().formatting();
        }
    }

    /**
     * {@code message} and {@code sound} are what a player without the mod gets (host settings);
     * {@code sound} is null when no sound is played. {@code info} is what players with the mod get.
     * {@code cry} is the cry the server plays to players without the mod, null when cries are off.
     */
    public record Announcement(Kind kind, String species, Component message, ResourceLocation sound, SpawnInfo info,
                               ResourceLocation cry) {
    }

    /** Test hook: receives every player who was sent a cry, and whether it was the repeat. */
    public static volatile BiConsumer<ServerPlayer, Boolean> cryListener = (player, isRepeat) -> { };

    /** Test hook: who is told in chat. The server's player list unless a test supplies its own players. */
    public static volatile java.util.function.Function<MinecraftServer, List<ServerPlayer>> chatPlayers =
            server -> server.getPlayerList().getPlayers();

    /** How one player was told about a spawn. */
    public enum Delivery { PAYLOAD, CHAT }

    /** Test hook: receives every player that was told, and how. */
    public static volatile BiConsumer<ServerPlayer, Delivery> deliveryListener = (player, delivery) -> { };

    private static final class Pending {
        private final PokemonEntity entity;
        private int ticks = DELAY_TICKS;

        private Pending(PokemonEntity entity) {
            this.entity = entity;
        }
    }

    /** A cry repeated once if nobody found the Pokemon. No reference to the entity: it is looked up by UUID. */
    private record RepeatCry(ResourceKey<Level> dimension, UUID entity, int dueTick, List<ResourceLocation> sounds,
                             ResourceLocation serverSound) {
    }

    private final Queue<Pending> pending = new ConcurrentLinkedQueue<>();
    private final Queue<RepeatCry> repeats = new ConcurrentLinkedQueue<>();

    void onEntityJoin(EntityJoinLevelEvent event) {
        // Entities loaded together with a chunk are not new spawns.
        if (event.getLevel().isClientSide() || event.loadedFromDisk()) {
            return;
        }
        if (event.getEntity() instanceof PokemonEntity entity) {
            pending.add(new Pending(entity));
        }
    }

    void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Pending> iterator = pending.iterator(); iterator.hasNext(); ) {
            Pending next = iterator.next();
            if (--next.ticks > 0) {
                continue;
            }
            iterator.remove();
            try {
                announce(event.getServer(), next.entity);
            } catch (RuntimeException exception) {
                Notifier.LOGGER.error("Could not announce a Pokemon spawn", exception);
            }
        }
        int now = event.getServer().getTickCount();
        for (Iterator<RepeatCry> iterator = repeats.iterator(); iterator.hasNext(); ) {
            RepeatCry next = iterator.next();
            if (next.dueTick() > now) {
                continue;
            }
            iterator.remove();
            try {
                repeat(event.getServer(), next);
            } catch (RuntimeException exception) {
                Notifier.LOGGER.error("Could not repeat a Pokemon cry", exception);
            }
        }
    }

    void onServerStopping(ServerStoppingEvent event) {
        repeats.clear();
    }

    void onServerStopped(ServerStoppedEvent event) {
        pending.clear();
        repeats.clear();
    }

    private void announce(MinecraftServer server, PokemonEntity entity) {
        if (!NotifierConfig.ENABLED.get() || entity.isRemoved() || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        ResourceLocation dimension = level.dimension().location();
        if (dimension.getNamespace().equals(RAID_NAMESPACE)) {
            return;
        }
        Pokemon pokemon = entity.getPokemon();
        // Skip anything that belongs to a player or trainer, and battle copies.
        if (!pokemon.isWild() || entity.getOwnerUUID() != null || entity.isBattleClone()
                || entity.isUncatchable() || entity.getBattleId() != null
                || pokemon.getPersistentData().getBoolean(ANNOUNCED_TAG)) {
            return;
        }
        Optional<Kind> kind = classify(pokemon);
        if (kind.isEmpty()) {
            return;
        }
        pokemon.getPersistentData().putBoolean(ANNOUNCED_TAG, true);

        BlockPos pos = entity.blockPosition();
        SpawnInfo info = new SpawnInfo(kind.get(), pokemon.getSpecies().getResourceIdentifier(),
                pokemon.getSpecies().getTranslatedName(), pokemon.getLevel(), pokemon.getShiny(), pos,
                level.getBiome(pos).unwrapKey().map(ResourceKey::location), dimension,
                kind.get().showsName(), NotifierConfig.SHOW_COORDINATES.get(),
                NotifierConfig.SHOW_BIOME.get(), true);

        // Players without the mod get a ready message and sound made by the host's settings.
        Messages.View hostView = Messages.View.host(kind.get());
        MutableComponent message = Messages.build(info, hostView, false);
        String species = info.species().getPath();
        float volume = NotifierConfig.SOUND_VOLUME.get() / 100F;
        ResourceLocation soundId = NotifierConfig.SOUND.get() && volume > 0F
                ? NotifierConfig.SOUND_TYPE.get().soundFor(species) : null;
        // Cobblemon cries are not registered on the server, so the sound is sent by its id.
        SoundEvent sound = soundId == null ? null : SoundEvent.createVariableRangeEvent(soundId);

        float cryGain = NotifierConfig.CRY_VOLUME.get().floatValue();
        List<ResourceLocation> cries = NotifierConfig.PLAY_POKEMON_CRY.get() && kind.get().cryEnabled() && cryGain > 0F
                ? Cries.candidates(pokemon, kind.get()) : List.of();
        ResourceLocation cryId = cries.isEmpty() ? null : Cries.serverChoice(cries);
        listener.accept(new Announcement(kind.get(), species, message, soundId, info, cryId));
        Notifier.LOGGER.info("{} {} (level {}) appeared in {} at {} {} {}", kind.get(), species,
                pokemon.getLevel(), dimension, pos.getX(), pos.getY(), pos.getZ());

        // The cry: only players of this dimension within the radius hear it.
        Set<UUID> heard = new HashSet<>();
        if (cryId != null) {
            Vec3 source = entity.getEyePosition();
            for (ServerPlayer player : playersInCryRange(level, source)) {
                sendCry(player, cries, cryId, source, cryGain, false);
                heard.add(player.getUUID());
            }
            if (NotifierConfig.ENABLE_REPEAT_CRY.get()) {
                repeats.add(new RepeatCry(level.dimension(), entity.getUUID(),
                        server.getTickCount() + NotifierConfig.REPEAT_CRY_DELAY_SECONDS.get() * 20, cries, cryId));
            }
        }

        if (kind.get().chatMode() == NotifierConfig.ChatMode.OFF) {
            return;
        }
        for (ServerPlayer player : chatPlayers.apply(server)) {
            boolean sameDimension = player.level() == level;
            if (!sameDimension && !NotifierConfig.ALL_DIMENSIONS.get()) {
                continue;
            }
            // Whoever heard the cry gets no second sound with the message.
            boolean heardCry = heard.contains(player.getUUID());
            if (NotifierNetwork.canReceive(player)) {
                PacketDistributor.sendToPlayer(player, info.withNotifySound(!heardCry));
                deliveryListener.accept(player, Delivery.PAYLOAD);
                continue;
            }
            String language = player.getLanguage();
            player.sendSystemMessage(sameDimension && !Messages.isRussian(language)
                    ? message : Messages.build(info, hostView, !sameDimension, language));
            if (sound != null && !heardCry) {
                player.playNotifySound(sound, SoundSource.MASTER, volume, 1.0F);
            }
            deliveryListener.accept(player, Delivery.CHAT);
        }
    }

    /** The single quiet repeat: only if the Pokemon is still wild, free, alive and nobody is near it. */
    private static void repeat(MinecraftServer server, RepeatCry task) {
        if (!NotifierConfig.ENABLED.get() || !NotifierConfig.PLAY_POKEMON_CRY.get()
                || !NotifierConfig.ENABLE_REPEAT_CRY.get()) {
            return;
        }
        ServerLevel level = server.getLevel(task.dimension());
        // Null also when its chunk was unloaded or it despawned.
        if (level == null || !(level.getEntity(task.entity()) instanceof PokemonEntity entity)) {
            return;
        }
        if (!entity.isAlive() || entity.isRemoved() || entity.getOwnerUUID() != null
                || !entity.getPokemon().isWild() || entity.isBattling() || entity.getBattleId() != null
                || entity.isBusy()) {
            return;
        }
        Vec3 source = entity.getEyePosition();
        double cancel = NotifierConfig.REPEAT_CRY_CANCEL_DISTANCE.get();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(source) < cancel * cancel) {
                return;
            }
        }
        float gain = (float) (NotifierConfig.CRY_VOLUME.get() * NotifierConfig.REPEAT_CRY_VOLUME_MULTIPLIER.get());
        if (gain <= 0F) {
            return;
        }
        List<ServerPlayer> players = playersInCryRange(level, source);
        for (ServerPlayer player : players) {
            sendCry(player, task.sounds(), task.serverSound(), source, gain, true);
        }
        BlockPos pos = entity.blockPosition();
        Notifier.LOGGER.info("Repeated the cry of {} at {} {} {} for {} player(s)",
                entity.getPokemon().getSpecies().getResourceIdentifier().getPath(), pos.getX(), pos.getY(),
                pos.getZ(), players.size());
    }

    /** Players of the level within the cry radius of the source; radius -1 means everyone in the level. */
    private static List<ServerPlayer> playersInCryRange(ServerLevel level, Vec3 source) {
        int radius = NotifierConfig.CRY_RADIUS.get();
        List<ServerPlayer> result = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (radius < 0 || player.distanceToSqr(source) <= (double) radius * radius) {
                result.add(player);
            }
        }
        return result;
    }

    /**
     * Sends one cry. A client with the mod gets the candidates and picks the sound it has; any other client gets a
     * plain sound packet with the cry the server found in the mod jars (the chime if none), placed the same way.
     */
    private static void sendCry(ServerPlayer player, List<ResourceLocation> sounds, ResourceLocation serverSound,
                                Vec3 source, float gain, boolean isRepeat) {
        boolean directional = NotifierConfig.DIRECTIONAL_CRY.get();
        if (NotifierNetwork.canReceiveCry(player)) {
            PacketDistributor.sendToPlayer(player, new CryPayload(sounds, source, gain, directional));
        } else {
            Cries.Placement placement = Cries.place(player.getEyePosition(), source, directional, gain);
            player.connection.send(new ClientboundSoundPacket(
                    Holder.direct(SoundEvent.createVariableRangeEvent(serverSound)), SoundSource.MASTER,
                    placement.point().x, placement.point().y, placement.point().z, placement.volume(), 1.0F,
                    player.getRandom().nextLong()));
        }
        cryListener.accept(player, isRepeat);
    }

    /** Labels of the species and of the current form together. */
    static Set<String> labels(Pokemon pokemon) {
        Set<String> labels = new HashSet<>(pokemon.getSpecies().getLabels());
        labels.addAll(pokemon.getForm().getLabels());
        return labels;
    }

    /**
     * The eight legendary Paradox Pokemon (the box legends and the Treasures of Ruin style ones). Cobblemon labels
     * some of them only "paradox"; they are announced as legendary, whatever their labels say.
     */
    public static final Set<String> LEGENDARY_PARADOX = Set.of("koraidon", "miraidon", "walkingwake", "gougingfire",
            "ragingbolt", "ironleaves", "ironboulder", "ironcrown");

    /** Group of a species by its labels alone, whatever the settings are. */
    public static Optional<Kind> kindOf(Set<String> labels) {
        return kindOf(labels, null);
    }

    /** As {@link #kindOf(Set)}, with the species id: the eight legendary Paradox Pokemon are legendary. */
    public static Optional<Kind> kindOf(Set<String> labels, String species) {
        if (labels.contains("mythical")) {
            return Optional.of(Kind.MYTHICAL);
        }
        if (labels.contains("legendary") || (species != null && LEGENDARY_PARADOX.contains(species))) {
            return Optional.of(Kind.LEGENDARY);
        }
        if (labels.contains("ultra_beast")) {
            return Optional.of(Kind.ULTRA_BEAST);
        }
        return labels.contains("paradox") ? Optional.of(Kind.PARADOX) : Optional.empty();
    }

    /** Which headline the Pokemon gets, or nothing if it should not be announced. */
    public static Optional<Kind> classify(Pokemon pokemon) {
        return classify(labels(pokemon), pokemon.getSpecies().getResourceIdentifier().getPath());
    }

    /** The settings-aware group of a species; legendary beats paradox. */
    public static Optional<Kind> classify(Set<String> labels, String species) {
        boolean legendary = labels.contains("legendary") || LEGENDARY_PARADOX.contains(species);
        boolean mythical = labels.contains("mythical");

        if (mythical && NotifierConfig.MYTHICAL.get()) {
            return Optional.of(NotifierConfig.MYTHICAL_AS_LEGENDARY.get() ? Kind.LEGENDARY : Kind.MYTHICAL);
        }
        // Some mods mark a species as both (for example Mew), so legendary is checked on its own.
        if (legendary && NotifierConfig.LEGENDARY.get()) {
            return Optional.of(Kind.LEGENDARY);
        }
        if (legendary || mythical) {
            return Optional.empty();
        }
        if (labels.contains("ultra_beast")) {
            return NotifierConfig.ULTRA_BEAST.get() ? Optional.of(Kind.ULTRA_BEAST) : Optional.empty();
        }
        if (labels.contains("paradox")) {
            return NotifierConfig.PARADOX.get() ? Optional.of(Kind.PARADOX) : Optional.empty();
        }
        return Optional.empty();
    }

}
