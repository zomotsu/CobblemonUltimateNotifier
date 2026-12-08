package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.Priority;
import com.necro.raid.dens.common.events.RaidBattleEndEvent;
import com.necro.raid.dens.common.events.RaidEvents;
import com.necro.raid.dens.common.events.RewardPokemonEvent;

import java.util.function.Consumer;

/** Only loaded when Cobblemon Raid Dens is installed. */
final class RaidMarks {
    private RaidMarks() {
    }

    static void subscribe() {
        // Sent once for every player who took part, win or lose.
        Consumer<RaidBattleEndEvent> ended = event -> {
            if (event.isWin()) {
                Marks.raidWon(event.player(), event.raidBoss().getId());
            }
        };
        RaidEvents.RAID_BATTLE_END.subscribe(Priority.LOWEST, ended);

        // Raid rewards go straight to the player and do not count as a normal capture.
        Consumer<RewardPokemonEvent> rewarded = event -> {
            if (!event.isCanceled()) {
                Marks.pokemonObtained(event.getPlayer(), event.getPokemon());
            }
        };
        RaidEvents.REWARD_POKEMON.subscribe(Priority.LOWEST, rewarded);
    }
}
