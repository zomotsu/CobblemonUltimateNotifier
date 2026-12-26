package io.github.zomotsu.ultimatenotifier;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

public final class NotifierConfig {
    /** Species whose cries are included in base Cobblemon, one for each group. */
    static final String CRY_LEGENDARY = "tyranitar";
    static final String CRY_MYTHICAL = "gardevoir";
    static final String CRY_ULTRA_BEAST = "golisopod";
    static final String CRY_PARADOX = "salamence";

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ENABLED = BUILDER
            .comment("Enable notifications")
            .define("enabled", true);
    public static final ModConfigSpec.BooleanValue LEGENDARY = BUILDER
            .comment("Announce legendary Pokemon")
            .define("legendary", true);
    public static final ModConfigSpec.BooleanValue MYTHICAL = BUILDER
            .comment("Announce mythical Pokemon")
            .define("mythical", true);
    public static final ModConfigSpec.BooleanValue ULTRA_BEAST = BUILDER
            .comment("Announce Ultra Beasts")
            .define("ultraBeast", true);
    public static final ModConfigSpec.BooleanValue PARADOX = BUILDER
            .comment("Announce Paradox Pokemon")
            .define("paradox", true);
    public static final ModConfigSpec.BooleanValue MYTHICAL_AS_LEGENDARY = BUILDER
            .comment("Label mythical Pokemon as legendary")
            .define("mythicalAsLegendary", false);
    public static final ModConfigSpec.BooleanValue PERSONAL_LISTS = BUILDER
            .comment("Players with the mod may be told about shiny Pokemon and species of their own list, within cryRadius")
            .define("personalLists", true);

    /* How a spawn is announced: chat, the cry and its single repeat. Only real spawns; the biome list is not affected. */
    static {
        BUILDER.comment("How a spawn is announced: chat and the cry")
                .push("spawnAlert");
    }

    public static final ModConfigSpec.BooleanValue SHOW_CHAT_MESSAGE = BUILDER
            .comment("Write a chat message about the spawn. false: chat stays silent, only the cry is heard")
            .define("showChatMessage", false);
    public static final ModConfigSpec.BooleanValue SHOW_POKEMON_NAME = BUILDER
            .comment("Name the species in the message. false: an atmospheric line without species, level or group")
            .define("showPokemonName", false);

    /** How a group is announced in chat. DEFAULT follows showChatMessage / showPokemonName. */
    public enum ChatMode implements TranslatableEnum {
        DEFAULT, OFF, HIDDEN, NAMED;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(Notifier.MODID + ".configuration.chatMode." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static final ModConfigSpec.EnumValue<ChatMode> LEGENDARY_CHAT = BUILDER
            .comment("Chat for legendary Pokemon: DEFAULT (follow the two settings above), OFF, HIDDEN (no name), NAMED")
            .defineEnum("legendaryChat", ChatMode.DEFAULT);
    public static final ModConfigSpec.EnumValue<ChatMode> MYTHICAL_CHAT = BUILDER
            .comment("Chat for mythical Pokemon: DEFAULT, OFF, HIDDEN, NAMED")
            .defineEnum("mythicalChat", ChatMode.DEFAULT);
    public static final ModConfigSpec.EnumValue<ChatMode> ULTRA_BEAST_CHAT = BUILDER
            .comment("Chat for Ultra Beasts: DEFAULT, OFF, HIDDEN, NAMED")
            .defineEnum("ultraBeastChat", ChatMode.DEFAULT);
    public static final ModConfigSpec.EnumValue<ChatMode> PARADOX_CHAT = BUILDER
            .comment("Chat for Paradox Pokemon: DEFAULT, OFF, HIDDEN, NAMED")
            .defineEnum("paradoxChat", ChatMode.DEFAULT);
    public static final ModConfigSpec.BooleanValue PLAY_POKEMON_CRY = BUILDER
            .comment("Play the cry of the spawned Pokemon to nearby players")
            .define("playPokemonCry", true);
    public static final ModConfigSpec.BooleanValue LEGENDARY_CRY = BUILDER
            .comment("Cry for legendary Pokemon (requires playPokemonCry)")
            .define("legendaryCry", true);
    public static final ModConfigSpec.BooleanValue MYTHICAL_CRY = BUILDER
            .comment("Cry for mythical Pokemon (requires playPokemonCry)")
            .define("mythicalCry", true);
    public static final ModConfigSpec.BooleanValue ULTRA_BEAST_CRY = BUILDER
            .comment("Cry for Ultra Beasts (requires playPokemonCry)")
            .define("ultraBeastCry", true);
    public static final ModConfigSpec.BooleanValue PARADOX_CRY = BUILDER
            .comment("Cry for Paradox Pokemon (requires playPokemonCry)")
            .define("paradoxCry", true);
    public static final ModConfigSpec.BooleanValue DIRECTIONAL_CRY = BUILDER
            .comment("true: the cry sounds 10 blocks from the player towards the Pokemon; false: right at the player")
            .define("directionalCry", true);
    public static final ModConfigSpec.IntValue CRY_RADIUS = BUILDER
            .comment("Cry hearing radius in blocks; -1: every player in the same dimension")
            .defineInRange("cryRadius", 256, -1, 100000);
    public static final ModConfigSpec.DoubleValue CRY_VOLUME = BUILDER
            .comment("Volume of the first cry (0.0-1.0)")
            .defineInRange("cryVolume", 1.0, 0.0, 1.0);
    public static final ModConfigSpec.BooleanValue ENABLE_REPEAT_CRY = BUILDER
            .comment("Repeat the cry once if nobody has found the Pokemon")
            .define("enableRepeatCry", true);
    public static final ModConfigSpec.IntValue REPEAT_CRY_DELAY_SECONDS = BUILDER
            .comment("Seconds before the repeat cry")
            .defineInRange("repeatCryDelaySeconds", 60, 1, 3600);
    public static final ModConfigSpec.DoubleValue REPEAT_CRY_VOLUME_MULTIPLIER = BUILDER
            .comment("Volume multiplier of the repeat cry")
            .defineInRange("repeatCryVolumeMultiplier", 0.55, 0.0, 1.0);
    public static final ModConfigSpec.IntValue REPEAT_CRY_CANCEL_DISTANCE = BUILDER
            .comment("No repeat cry if any player is closer to the Pokemon than this many blocks")
            .defineInRange("repeatCryCancelDistance", 16, 0, 100000);
    public static final ModConfigSpec.BooleanValue SILENT_CRY_FALLBACK = BUILDER
            .comment("Many species have a silent placeholder file as their cry in base Cobblemon. true: play a fallback cry instead")
            .define("silentCryFallback", true);
    public static final ModConfigSpec.ConfigValue<String> CUSTOM_FALLBACK_SOUND = BUILDER
            .comment("Custom sound ID played instead of a silent cry (e.g. cobblemon:pokemon.tyranitar.cry); empty: not used")
            .define("customFallbackSound", "");
    public static final ModConfigSpec.ConfigValue<String> FALLBACK_LEGENDARY = BUILDER
            .comment("Fallback cry species for legendary Pokemon")
            .define("fallbackCryLegendary", CRY_LEGENDARY);
    public static final ModConfigSpec.ConfigValue<String> FALLBACK_MYTHICAL = BUILDER
            .comment("Fallback cry species for mythical Pokemon")
            .define("fallbackCryMythical", CRY_MYTHICAL);
    public static final ModConfigSpec.ConfigValue<String> FALLBACK_ULTRA_BEAST = BUILDER
            .comment("Fallback cry species for Ultra Beasts")
            .define("fallbackCryUltraBeast", CRY_ULTRA_BEAST);
    public static final ModConfigSpec.ConfigValue<String> FALLBACK_PARADOX = BUILDER
            .comment("Fallback cry species for Paradox Pokemon")
            .define("fallbackCryParadox", CRY_PARADOX);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec.BooleanValue ALL_DIMENSIONS = BUILDER
            .comment("Also notify players in other dimensions")
            .define("allDimensions", true);
    public static final ModConfigSpec.BooleanValue SHOW_COORDINATES = BUILDER
            .comment("Include coordinates in spawn messages that name the Pokemon (limits every player)")
            .define("showCoordinates", false);
    public static final ModConfigSpec.BooleanValue SHOW_BIOME = BUILDER
            .comment("Include biome in spawn messages (limits every player)")
            .define("showBiome", false);
    public static final ModConfigSpec.BooleanValue SOUND = BUILDER
            .comment("Play a notification sound")
            .define("sound", true);
    public static final ModConfigSpec.EnumValue<NotifySound> SOUND_TYPE = BUILDER
            .comment("Which sound to play (POKEMON_CRY plays the species cry, or the shiny chime if unavailable)")
            .defineEnum("soundType", NotifySound.POKEMON_CRY);
    public static final ModConfigSpec.IntValue SOUND_VOLUME = BUILDER
            .comment("Sound volume in percent")
            .defineInRange("soundVolume", 70, 0, 100);
    public static final ModConfigSpec.EnumValue<NameColor> LEGENDARY_NAME_COLOR = BUILDER
            .comment("Name colour of a legendary Pokemon")
            .defineEnum("legendaryNameColor", NameColor.GOLD);
    public static final ModConfigSpec.EnumValue<NameColor> MYTHICAL_NAME_COLOR = BUILDER
            .comment("Name colour of a mythical Pokemon")
            .defineEnum("mythicalNameColor", NameColor.LIGHT_PURPLE);
    public static final ModConfigSpec.EnumValue<NameColor> ULTRA_BEAST_NAME_COLOR = BUILDER
            .comment("Name colour of an Ultra Beast")
            .defineEnum("ultraBeastNameColor", NameColor.AQUA);
    public static final ModConfigSpec.EnumValue<NameColor> PARADOX_NAME_COLOR = BUILDER
            .comment("Name colour of a Paradox Pokemon")
            .defineEnum("paradoxNameColor", NameColor.GREEN);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private NotifierConfig() {
    }
}
