package io.github.zomotsu.ultimatenotifier;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

/**
 * Until 1.12 a group was set in three places (on or off, its chat, its cry) on top of three switches for all groups.
 * This turns them into the one choice of {@link NotifierConfig.Alert}. The loader throws unknown options out of the file
 * when it reads it, so this has to run before the config is registered.
 */
public final class OldHostSettings {
    private static final String FILE = Notifier.MODID + "-common.toml";
    private static final List<String> GROUPS = List.of("legendary", "mythical", "ultraBeast", "paradox");

    private OldHostSettings() {
    }

    /** @param defaults the folder a modpack puts first-start settings in; the loader copies the file from there itself */
    public static void convert(Path configs, Path defaults) {
        Path file = configs.resolve(FILE);
        try {
            if (!Files.exists(file) && Files.exists(defaults.resolve(FILE))) {
                Files.createDirectories(configs);
                Files.copy(defaults.resolve(FILE), file);
            }
            if (!Files.exists(file)) {
                return;
            }
            CommentedConfig config;
            try (Reader reader = Files.newBufferedReader(file)) {
                config = new TomlParser().parse(reader);
            }
            if (!convert(config)) {
                return;
            }
            Path fresh = configs.resolve(FILE + ".new");
            try (Writer writer = Files.newBufferedWriter(fresh)) {
                new TomlWriter().write(config, writer);
            }
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
            Notifier.LOGGER.info("Converted the host settings of an older version: {}", file);
        } catch (java.io.IOException | RuntimeException exception) {
            Notifier.LOGGER.error("Could not convert the old settings in {}", file, exception);
        }
    }

    /** Adds the new options. Returns false when there is nothing to convert. */
    public static boolean convert(CommentedConfig config) {
        if (config.isEmpty() || GROUPS.stream().anyMatch(group -> config.contains(group + "Alert"))) {
            return false;
        }
        boolean relabelled = flag(config, "mythicalAsLegendary", false);
        for (String group : GROUPS) {
            // Mythical ones called legendary used to follow the chat and cry of the legendary ones.
            String rules = relabelled && group.equals("mythical") ? "legendary" : group;
            config.set(group + "Alert", (flag(config, group, true) ? alert(config, rules) : NotifierConfig.Alert.OFF).name());
        }
        return true;
    }

    private static NotifierConfig.Alert alert(CommentedConfig config, String group) {
        boolean cry = flag(config, "spawnAlert.playPokemonCry", true) && flag(config, "spawnAlert." + group + "Cry", true);
        Object value = config.get("spawnAlert." + group + "Chat");
        String chat = value == null ? "DEFAULT" : value.toString().toUpperCase(Locale.ROOT);
        if (!List.of("OFF", "HIDDEN", "NAMED").contains(chat)) {
            chat = !flag(config, "spawnAlert.showChatMessage", false) ? "OFF"
                    : flag(config, "spawnAlert.showPokemonName", false) ? "NAMED" : "HIDDEN";
        }
        return switch (chat) {
            case "NAMED" -> cry ? NotifierConfig.Alert.CRY_NAME : NotifierConfig.Alert.NAME;
            // Its message speaks of a cry, so there is no such choice without one.
            case "HIDDEN" -> NotifierConfig.Alert.CRY_HINT;
            default -> cry ? NotifierConfig.Alert.CRY : NotifierConfig.Alert.OFF;
        };
    }

    private static boolean flag(CommentedConfig config, String path, boolean otherwise) {
        return config.get(path) instanceof Boolean value ? value : otherwise;
    }
}
