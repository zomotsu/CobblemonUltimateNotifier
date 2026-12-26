package io.github.zomotsu.ultimatenotifier;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Builds the chat message of a spawn. Shared by the server fallback and by the client. */
public final class Messages {
    private static final String RUSSIAN = "ru_ru";
    private static volatile Map<String, String> russianFallbacks;

    /**
     * What a message shows. Without the name the cry is the only clue, so the coordinates stay hidden as well.
     *
     * @param nameColor colour of the Pokemon name for each kind
     */
    public record View(Function<SpawnWatcher.Kind, ChatFormatting> nameColor, boolean name, boolean coordinates,
                       boolean biome) {
        public View {
            coordinates = coordinates && name;
        }

        /** The host's settings, used for players without the mod. */
        public static View host(SpawnWatcher.Kind kind) {
            return new View(SpawnWatcher.Kind::nameColor, kind.showsName(),
                    NotifierConfig.SHOW_COORDINATES.get(), NotifierConfig.SHOW_BIOME.get());
        }

        /** The host's settings without a group: the global name switch. */
        public static View host() {
            return new View(SpawnWatcher.Kind::nameColor, NotifierConfig.SHOW_POKEMON_NAME.get(),
                    NotifierConfig.SHOW_COORDINATES.get(), NotifierConfig.SHOW_BIOME.get());
        }
    }

    private Messages() {
    }

    /** @param otherDimension adds the dimension line for a player who is elsewhere */
    public static MutableComponent build(SpawnInfo info, View view, boolean otherDimension) {
        return build(info, view, otherDimension, null);
    }

    /**
     * Builds the chat message with language-aware fallback strings for clients without the mod installed.
     *
     * @param otherDimension adds the dimension line for a player who is elsewhere
     * @param language       client locale from {@code ServerPlayer.getLanguage()}, or {@code null} for English fallback
     */
    public static MutableComponent build(SpawnInfo info, View view, boolean otherDimension, String language) {
        boolean russian = isRussian(language);
        MutableComponent message;
        if (view.name()) {
            MutableComponent name = Component.empty().append(info.name());
            if (info.shiny()) {
                name.append(" ★");
            }
            name.withStyle(view.nameColor().apply(info.kind()));
            String spawnKey = Notifier.MODID + ".spawn." + info.kind().key();
            message = Component.translatableWithFallback(spawnKey,
                    fallback(spawnKey, info.kind().fallback(), russian), name, info.level())
                    .withStyle(info.kind().color());
        } else {
            // No species, level, shiny star or group colour: the cry is the only clue.
            // Wrapped, so the coordinate and biome lines do not inherit the italics.
            String hiddenKey = Notifier.MODID + ".spawn.hidden";
            message = Component.empty().append(Component.translatableWithFallback(hiddenKey,
                    fallback(hiddenKey, "A powerful cry echoes nearby...", russian))
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        if (view.coordinates()) {
            String coordsKey = Notifier.MODID + ".coords";
            message.append("\n").append(Component.translatableWithFallback(coordsKey,
                    fallback(coordsKey, "Coordinates: %s, %s, %s", russian),
                    info.pos().getX(), info.pos().getY(), info.pos().getZ())
                    .withStyle(ChatFormatting.WHITE));
        }
        if (view.biome()) {
            String biomeKey = Notifier.MODID + ".biome";
            info.biome().ifPresent(biome -> message.append("\n").append(
                    Component.translatableWithFallback(biomeKey,
                                    fallback(biomeKey, "Biome: %s", russian),
                                    Component.translatable(Util.makeDescriptionId("biome", biome)))
                            .withStyle(ChatFormatting.GRAY)));
        }
        if (otherDimension) {
            String dimensionKey = Notifier.MODID + ".dimension";
            message.append("\n").append(Component.translatableWithFallback(dimensionKey,
                    fallback(dimensionKey, "Dimension: %s", russian),
                    dimensionName(info.dimension(), russian)).withStyle(ChatFormatting.GRAY));
        }
        return message;
    }

    /** The message about a Pokemon of the player's own list. Only clients with the mod show it. */
    public static MutableComponent watched(WatchedSpawn spawn, ChatFormatting color, boolean coordinates, boolean biome) {
        Component name = Component.empty().append(spawn.name()).append(spawn.shiny() ? " ★" : "").withStyle(color);
        MutableComponent message = Component.translatable(Notifier.MODID + (spawn.shiny() ? ".spawn.shiny" : ".spawn.watched"),
                name, spawn.level());
        if (coordinates) {
            spawn.pos().ifPresent(pos -> message.append("\n").append(Component.translatable(Notifier.MODID + ".coords",
                    pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.WHITE)));
        }
        if (biome) {
            spawn.biome().ifPresent(id -> message.append("\n").append(Component.translatable(Notifier.MODID + ".biome",
                    Component.translatable(Util.makeDescriptionId("biome", id))).withStyle(ChatFormatting.GRAY)));
        }
        return message;
    }

    static Component dimensionName(ResourceLocation dimension) {
        return dimensionName(dimension, false);
    }

    static Component dimensionName(ResourceLocation dimension, boolean russian) {
        if (dimension.getNamespace().equals("minecraft")
                && List.of("overworld", "the_nether", "the_end").contains(dimension.getPath())) {
            String english = switch (dimension.getPath()) {
                case "the_nether" -> "Nether";
                case "the_end" -> "The End";
                default -> "Overworld";
            };
            String key = Notifier.MODID + ".dimension." + dimension.getPath();
            return Component.translatableWithFallback(key, fallback(key, english, russian));
        }
        return Component.literal(dimension.toString());
    }

    static boolean isRussian(String language) {
        return RUSSIAN.equalsIgnoreCase(language);
    }

    private static String fallback(String key, String englishFallback, boolean russian) {
        return russian ? russianFallbacks().getOrDefault(key, englishFallback) : englishFallback;
    }

    private static Map<String, String> russianFallbacks() {
        Map<String, String> cached = russianFallbacks;
        if (cached != null) {
            return cached;
        }
        Map<String, String> loaded = new HashMap<>();
        try (InputStream stream = openLangFile(RUSSIAN)) {
            if (stream != null) {
                try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    for (String key : json.keySet()) {
                        loaded.put(key, json.get(key).getAsString());
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            Notifier.LOGGER.warn("Could not read {} fallback translations", RUSSIAN, exception);
        }
        russianFallbacks = Map.copyOf(loaded);
        return russianFallbacks;
    }

    private static InputStream openLangFile(String locale) throws IOException {
        Platform.ModFile modFile = Platform.get() == null ? null : Platform.get().ownFile();
        if (modFile != null) {
            Path path = modFile.find("assets", Notifier.MODID, "lang", locale + ".json");
            if (path != null && Files.isRegularFile(path)) {
                return Files.newInputStream(path);
            }
        }
        return Messages.class.getResourceAsStream("/assets/" + Notifier.MODID + "/lang/" + locale + ".json");
    }
}
