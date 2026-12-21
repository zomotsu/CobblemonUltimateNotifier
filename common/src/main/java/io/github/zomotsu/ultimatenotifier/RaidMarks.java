package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.Priority;
import com.necro.raid.dens.common.events.RaidBattleEndEvent;
import com.necro.raid.dens.common.events.RaidEvents;
import com.necro.raid.dens.common.events.RewardPokemonEvent;

import java.util.function.Consumer;

/** Only loaded when Cobblemon Raid Dens is installed. */
final class RaidMarks {
    /**
     * Set after the first failure. The event methods are looked up only when an event arrives, so a newer Raid Dens
     * that changed them fails here and not at startup; the error must never reach Raid Dens, which would break the
     * end of the raid and its rewards.
     */
    private static volatile boolean disabled;

    private RaidMarks() {
    }

    static void subscribe() {
        // Sent once for every player who took part, win or lose.
        Consumer<RaidBattleEndEvent> ended = event -> {
            if (disabled) {
                return;
            }
            try {
                if (event.isWin()) {
                    Marks.raidWon(event.player(), event.raidBoss().getId());
                }
            } catch (RuntimeException | LinkageError error) {
                disable(error);
            }
        };
        RaidEvents.RAID_BATTLE_END.subscribe(Priority.LOWEST, ended);

        // Raid rewards go straight to the player and do not count as a normal capture.
        Consumer<RewardPokemonEvent> rewarded = event -> {
            if (disabled) {
                return;
            }
            try {
                if (!event.isCanceled()) {
                    Marks.pokemonObtained(event.getPlayer(), event.getPokemon());
                }
            } catch (RuntimeException | LinkageError error) {
                disable(error);
            }
        };
        RaidEvents.REWARD_POKEMON.subscribe(Priority.LOWEST, rewarded);
    }

    private static void disable(Throwable error) {
        if (!disabled) {
            disabled = true;
            Notifier.LOGGER.warn("Cobblemon Raid Dens events do not match what this mod was built against ({}); "
                    + "raid advancements are disabled until restart, raids themselves are not affected.",
                    error.toString());
        }
    }
}
