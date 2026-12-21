package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.conditional.RegistryLikeCondition;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.spawning.CobblemonSpawnPools;
import com.cobblemon.mod.common.api.spawning.condition.SpawningCondition;
import com.cobblemon.mod.common.api.spawning.detail.PokemonSpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import com.cobblemon.mod.common.pokemon.Species;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Rare Pokemon of every biome, taken from the live Cobblemon spawn pool (so datapacks count). The server sends it
 * to players with the mod when they join and after /reload; each client filters it by its own settings.
 */
public record BiomeRares(Map<ResourceLocation, List<Entry>> biomes) implements CustomPacketPayload {
    /**
     * @param everywhere true when it is here only by a spawn that covers most biomes of the game
     */
    public record Entry(SpawnWatcher.Kind kind, ResourceLocation species, Component name, boolean everywhere) {
    }

    public static final Type<BiomeRares> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "biome_rares"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BiomeRares> STREAM_CODEC =
            StreamCodec.of(BiomeRares::write, BiomeRares::read);

    private static void write(RegistryFriendlyByteBuf buf, BiomeRares rares) {
        // Every species is written once, biomes refer to it by number.
        Map<ResourceLocation, Integer> numbers = new LinkedHashMap<>();
        List<Entry> species = new ArrayList<>();
        rares.biomes.values().forEach(entries -> entries.forEach(entry -> {
            if (numbers.putIfAbsent(entry.species, species.size()) == null) {
                species.add(entry);
            }
        }));
        buf.writeVarInt(species.size());
        for (Entry entry : species) {
            buf.writeEnum(entry.kind);
            buf.writeResourceLocation(entry.species);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, entry.name);
        }
        buf.writeVarInt(rares.biomes.size());
        rares.biomes.forEach((biome, entries) -> {
            buf.writeResourceLocation(biome);
            buf.writeVarInt(entries.size());
            for (Entry entry : entries) {
                buf.writeVarInt(numbers.get(entry.species) * 2 + (entry.everywhere ? 1 : 0));
            }
        });
    }

    private static BiomeRares read(RegistryFriendlyByteBuf buf) {
        int speciesCount = buf.readVarInt();
        List<Entry> species = new ArrayList<>();
        for (int i = 0; i < speciesCount; i++) {
            species.add(new Entry(buf.readEnum(SpawnWatcher.Kind.class), buf.readResourceLocation(),
                    ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), false));
        }
        int biomeCount = buf.readVarInt();
        Map<ResourceLocation, List<Entry>> biomes = new HashMap<>();
        for (int i = 0; i < biomeCount; i++) {
            ResourceLocation biome = buf.readResourceLocation();
            int count = buf.readVarInt();
            List<Entry> entries = new ArrayList<>();
            for (int j = 0; j < count; j++) {
                int number = buf.readVarInt();
                Entry base = species.get(number / 2);
                entries.add(new Entry(base.kind, base.species, base.name, number % 2 == 1));
            }
            biomes.put(biome, entries);
        }
        return new BiomeRares(biomes);
    }

    @Override
    public Type<BiomeRares> type() {
        return TYPE;
    }

    /** The list of the loaded datapacks; null until a player with the mod needs it. Server thread only. */
    private static BiomeRares cached;

    /**
     * Called when the datapacks are sent: to one joining player, or to everyone after /reload (the spawn pool may
     * have changed, so the list is collected again).
     *
     * @param reload   true after /reload, false for a joining player
     * @param relevant the players that got the datapacks
     */
    static void onDatapackSync(boolean reload, List<ServerPlayer> relevant) {
        if (reload) {
            cached = null;
        }
        try {
            List<ServerPlayer> players = relevant.stream().filter(NotifierNetwork::canReceiveBiomeRares).toList();
            if (players.isEmpty()) {
                return;
            }
            BiomeRares rares = cached;
            if (rares == null) {
                rares = collect(players.getFirst().server.registryAccess());
                cached = rares;
            }
            for (ServerPlayer player : players) {
                NotifierNetwork.sendBiomeRares(player, rares);
            }
        } catch (RuntimeException exception) {
            Notifier.LOGGER.error("Could not collect the rare Pokemon of biomes", exception);
        }
    }

    /** Forgets the list, so the next world (or the next start of this one) collects its own. */
    static void onServerStopped() {
        cached = null;
    }

    public static BiomeRares collect(RegistryAccess registries) {
        List<Holder.Reference<Biome>> all = registries.registryOrThrow(Registries.BIOME).holders().toList();
        Map<ResourceLocation, Map<ResourceLocation, Entry>> found = new TreeMap<>();
        for (SpawnDetail detail : CobblemonSpawnPools.WORLD_SPAWN_POOL.getDetails()) {
            if (!(detail instanceof PokemonSpawnDetail pokemonDetail)) {
                continue;
            }
            Optional<Species> species = speciesOf(pokemonDetail);
            Optional<SpawnWatcher.Kind> kind = species.flatMap(s -> SpawnWatcher.kindOf(s.getLabels(), s.getResourceIdentifier().getPath()));
            if (kind.isEmpty()) {
                continue;
            }
            List<Holder.Reference<Biome>> allowed = all.stream().filter(b -> allows(detail, b, false)).toList();
            boolean everywhere = allowed.size() * 2 > all.size();
            ResourceLocation id = species.get().getResourceIdentifier();
            Entry entry = new Entry(kind.get(), id, species.get().getTranslatedName(), everywhere);
            for (Holder.Reference<Biome> biome : allowed) {
                if (allows(detail, biome, true)) {
                    // A spawn of its own beats the one that covers everything.
                    found.computeIfAbsent(biome.key().location(), key -> new TreeMap<>())
                            .merge(id, entry, (old, now) -> old.everywhere ? now : old);
                }
            }
        }
        Map<ResourceLocation, List<Entry>> result = new LinkedHashMap<>();
        found.forEach((biome, entries) -> result.put(biome, List.copyOf(entries.values())));
        return new BiomeRares(result);
    }

    private static Optional<Species> speciesOf(PokemonSpawnDetail detail) {
        String name = detail.getPokemon().getSpecies();
        if (name == null) {
            return Optional.empty();
        }
        ResourceLocation id = name.contains(":") ? ResourceLocation.tryParse(name)
                : ResourceLocation.tryBuild("cobblemon", name);
        return id == null ? Optional.empty() : Optional.ofNullable(PokemonSpecies.getByIdentifier(id));
    }

    /** @param withLight also drops spawns that need the sky or sky light in a biome that has neither */
    private static boolean allows(SpawnDetail detail, Holder<Biome> biome, boolean withLight) {
        for (SpawningCondition<?> condition : detail.getAnticonditions()) {
            Set<RegistryLikeCondition<Biome>> biomes = condition.getBiomes();
            if (biomes != null && !biomes.isEmpty() && fits(biomes, biome)) {
                return false;
            }
        }
        if (detail.getConditions().isEmpty()) {
            return true;
        }
        for (SpawningCondition<?> condition : detail.getConditions()) {
            Set<RegistryLikeCondition<Biome>> biomes = condition.getBiomes();
            if ((biomes == null || biomes.isEmpty() || fits(biomes, biome))
                    && !(withLight && needsSky(condition) && skyless(biome))) {
                return true;
            }
        }
        return false;
    }

    private static boolean fits(Set<RegistryLikeCondition<Biome>> conditions, Holder<Biome> biome) {
        for (RegistryLikeCondition<Biome> condition : conditions) {
            if (condition.fits(biome)) {
                return true;
            }
        }
        return false;
    }

    private static boolean needsSky(SpawningCondition<?> condition) {
        return Boolean.TRUE.equals(condition.getCanSeeSky())
                || condition.getMinSkyLight() != null && condition.getMinSkyLight() > 0;
    }

    /** The shared convention tag; NeoForge and Fabric both name it c:is_underground. */
    private static final TagKey<Biome> IS_UNDERGROUND =
            TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_underground"));

    private static boolean skyless(Holder<Biome> biome) {
        return biome.is(IS_UNDERGROUND) || biome.is(BiomeTags.IS_NETHER);
    }
}
