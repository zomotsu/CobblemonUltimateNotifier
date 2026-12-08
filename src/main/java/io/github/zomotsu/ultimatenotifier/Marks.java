package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Hidden per-player advancements that quest mods can check.
 * <ul>
 * <li>{@code cobblemon_ultimate_notifier:caught/legendary_N} - N different legendary species obtained</li>
 * <li>{@code cobblemon_ultimate_notifier:caught/mythical_N} - N different mythical species obtained</li>
 * <li>{@code cobblemon_ultimate_notifier:boss/NAME} - a raid against that vanilla boss was won</li>
 * </ul>
 */
final class Marks {
    private static final int[] LEGENDARY_STEPS = {1, 3, 5, 10};
    private static final int[] MYTHICAL_STEPS = {1, 3, 5};
    /** The criterion used by every advancement file of this mod. */
    private static final String CRITERION = "done";
    private static final String BOSS_NAMESPACE = "cobblemon_vanilla_bosses";
    private static final String BOSS_PREFIX = "raid_";

    private Marks() {
    }

    static void subscribeToCaptures() {
        Consumer<PokemonCapturedEvent> captured = event -> pokemonObtained(event.getPlayer(), event.getPokemon());
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.LOWEST, captured);
    }

    static void pokemonObtained(ServerPlayer player, Pokemon pokemon) {
        // A problem here must never break catching itself.
        try {
            Set<String> labels = SpawnWatcher.labels(pokemon);
            String species = pokemon.getSpecies().getResourceIdentifier().toString();
            if (labels.contains("legendary")) {
                count(player, "legendary", species, LEGENDARY_STEPS);
            }
            if (labels.contains("mythical")) {
                count(player, "mythical", species, MYTHICAL_STEPS);
            }
        } catch (RuntimeException exception) {
            Notifier.LOGGER.error("Could not record a caught Pokemon", exception);
        }
    }

    static void raidWon(ServerPlayer player, ResourceLocation raidBoss) {
        if (raidBoss == null || !raidBoss.getNamespace().equals(BOSS_NAMESPACE)
                || !raidBoss.getPath().startsWith(BOSS_PREFIX)) {
            return;
        }
        try {
            grant(player, "boss/" + raidBoss.getPath().substring(BOSS_PREFIX.length()));
        } catch (RuntimeException exception) {
            Notifier.LOGGER.error("Could not record a raid victory", exception);
        }
    }

    /** Remembers the species on the player (kept after death) and grants every step reached. */
    private static void count(ServerPlayer player, String group, String species, int[] steps) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag own = persisted.getCompound(Notifier.MODID);
        ListTag list = own.getList(group, Tag.TAG_STRING);
        StringTag entry = StringTag.valueOf(species);
        if (!list.contains(entry)) {
            list.add(entry);
        }
        own.put(group, list);
        persisted.put(Notifier.MODID, own);
        root.put(Player.PERSISTED_NBT_TAG, persisted);

        for (int step : steps) {
            if (list.size() >= step) {
                grant(player, "caught/" + group + "_" + step);
            }
        }
    }

    private static void grant(ServerPlayer player, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Notifier.MODID, path);
        AdvancementHolder advancement = player.server.getAdvancements().get(id);
        if (advancement != null && player.getAdvancements().award(advancement, CRITERION)) {
            Notifier.LOGGER.info("{} earned {}", player.getGameProfile().getName(), id);
        }
    }
}
