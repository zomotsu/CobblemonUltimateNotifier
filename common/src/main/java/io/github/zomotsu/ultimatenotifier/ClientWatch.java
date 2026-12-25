package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** The player's own list: tells the server about it and shows what the server found. Client only. */
final class ClientWatch {
    /** A list with a common species must not turn into a stream of sounds. */
    private static final long SOUND_PAUSE_MILLIS = 3000;

    /**
     * The settings the server knows; null when it has not been told anything in this world yet. The loaded language is a
     * new object after every change, and names may be typed in it.
     */
    private record Settings(boolean shiny, List<String> names, Language language) {
    }

    private static @Nullable Settings sent;
    private static int ticks;
    private static long lastSound;

    private ClientWatch() {
    }

    static void clear() {
        sent = null;
    }

    /** Once a second: the settings may change at any time, in the config screen or in the file. */
    static void tick(BooleanSupplier serverListens, Consumer<WatchPayload> sender) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || ++ticks % 20 != 0) {
            return;
        }
        boolean on = NotifierClientConfig.NOTIFY_ME.get();
        Settings now = new Settings(on && NotifierClientConfig.WATCH_SHINY.get(),
                on ? List.copyOf(NotifierClientConfig.WATCH_SPECIES.get()) : List.of(),
                Language.getInstance());
        // Species arrive from the server a little after joining.
        if (now.equals(sent) || !serverListens.getAsBoolean() || !PokemonSpecies.getSpecies().iterator().hasNext()) {
            return;
        }
        WatchNames.Result found = now.names().isEmpty() ? new WatchNames.Result(Set.of(), List.of())
                : WatchNames.resolve(now.names(), WatchNames.index());
        sender.accept(new WatchPayload(now.shiny(), found.species()));
        sent = now;
        if (!found.unknown().isEmpty()) {
            minecraft.gui.getChat().addMessage(Component.translatable(Notifier.MODID + ".watch.unknown",
                    String.join(", ", found.unknown())).withStyle(ChatFormatting.GRAY));
        }
    }

    static void show(WatchedSpawn spawn) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !NotifierClientConfig.NOTIFY_ME.get()) {
            return;
        }
        ChatFormatting color = NotifierClientConfig.WATCH_COLOR.get().formatting();
        boolean coordinates = NotifierClientConfig.COORDINATES.get();
        boolean biome = NotifierClientConfig.BIOME.get();
        NotifierClientConfig.MessagePlace place = NotifierClientConfig.MESSAGE_PLACE.get();
        if (place.chat()) {
            minecraft.gui.getChat().addMessage(Messages.watched(spawn, color, coordinates, biome));
        }
        if (place.screen()) {
            ScreenText.show(spawn, color, coordinates, biome);
        }
        CryGlow.show(spawn.source(), spawn.directional(), color);
        long now = Util.getMillis();
        if (now - lastSound >= SOUND_PAUSE_MILLIS) {
            lastSound = now;
            ClientNotifications.playSound(spawn.species());
        }
    }
}
