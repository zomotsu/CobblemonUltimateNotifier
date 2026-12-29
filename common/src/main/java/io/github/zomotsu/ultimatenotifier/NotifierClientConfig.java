package io.github.zomotsu.ultimatenotifier;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.List;
import java.util.Locale;

/**
 * Personal settings of each player (config/cobblemon_ultimate_notifier-client.toml). The host decides what is announced
 * at all; these decide what this player sees and hears. Key names differ from the host config on purpose: the config
 * screen translates both by key.
 */
public final class NotifierClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue NOTIFY_ME = BUILDER
            .comment("Show notifications to me")
            .define("notifyMe", true);
    public static final ModConfigSpec.BooleanValue SHOW_LEGENDARY = BUILDER
            .comment("Show legendary Pokemon").define("showLegendary", true);
    public static final ModConfigSpec.BooleanValue SHOW_MYTHICAL = BUILDER
            .comment("Show mythical Pokemon").define("showMythical", true);
    public static final ModConfigSpec.BooleanValue SHOW_ULTRA_BEAST = BUILDER
            .comment("Show Ultra Beasts").define("showUltraBeast", true);
    public static final ModConfigSpec.BooleanValue SHOW_PARADOX = BUILDER
            .comment("Show Paradox Pokemon").define("showParadox", true);

    /* The player's own list. Rare groups stay with the host: a list must not tell what the host hides. */
    public static final ModConfigSpec.BooleanValue WATCH_SHINY = BUILDER
            .comment("Tell me about every shiny Pokemon that appears nearby").define("watchShiny", false);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WATCH_SPECIES = BUILDER
            .comment("Tell me when one of these Pokemon appears nearby, e.g. [\"eevee\", \"dratini\"]")
            .defineListAllowEmpty("watchSpecies", List.of(), () -> "", entry -> entry instanceof String);

    /** Where a message about a spawn is shown. */
    public enum MessagePlace implements TranslatableEnum {
        CHAT, SCREEN, BOTH;

        public boolean chat() {
            return this != SCREEN;
        }

        public boolean screen() {
            return this != CHAT;
        }

        @Override
        public Component getTranslatedName() {
            return Component.translatable(Notifier.MODID + ".configuration.messagePlace." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static final ModConfigSpec.EnumValue<MessagePlace> MESSAGE_PLACE = BUILDER
            .comment("Where messages are shown: CHAT, SCREEN (big letters across the screen) or BOTH")
            .defineEnum("messagePlace", MessagePlace.CHAT);
    public static final ModConfigSpec.BooleanValue CRY_GLOW = BUILDER
            .comment("A soft glow at the edge of the screen, on the side the cry came from").define("cryGlow", true);
    public static final ModConfigSpec.BooleanValue OTHER_DIMENSIONS = BUILDER
            .comment("Show spawns from other dimensions").define("otherDimensions", true);
    public static final ModConfigSpec.BooleanValue COORDINATES = BUILDER
            .comment("Show coordinates (when allowed by the host)").define("coordinates", true);
    public static final ModConfigSpec.BooleanValue BIOME = BUILDER
            .comment("Show biome (when allowed by the host)").define("biome", true);
    public static final ModConfigSpec.BooleanValue SCREEN_DETAILS = BUILDER
            .comment("Show a line with details under the name in the middle of the screen").define("screenDetails", true);
    public static final ModConfigSpec.BooleanValue SCREEN_LEVEL = BUILDER
            .comment("Show the level in that line").define("screenLevel", true);
    public static final ModConfigSpec.BooleanValue PLAY_SOUND = BUILDER
            .comment("Play a notification sound").define("playSound", true);
    public static final ModConfigSpec.EnumValue<NotifySound> SOUND_CHOICE = BUILDER
            .comment("Which sound to play (POKEMON_CRY plays the species cry, or the shiny chime if unavailable)")
            .defineEnum("soundChoice", NotifySound.POKEMON_CRY);
    public static final ModConfigSpec.IntValue VOLUME = BUILDER
            .comment("Sound volume in percent")
            .defineInRange("volume", 100, 0, 100);
    public static final ModConfigSpec.EnumValue<NameColor> LEGENDARY_COLOR = BUILDER
            .comment("Legendary name colour").defineEnum("legendaryColor", NameColor.GOLD);
    public static final ModConfigSpec.EnumValue<NameColor> MYTHICAL_COLOR = BUILDER
            .comment("Mythical name colour")
            .defineEnum("mythicalColor", NameColor.LIGHT_PURPLE);
    public static final ModConfigSpec.EnumValue<NameColor> ULTRA_BEAST_COLOR = BUILDER
            .comment("Ultra Beast name colour")
            .defineEnum("ultraBeastColor", NameColor.AQUA);
    public static final ModConfigSpec.EnumValue<NameColor> PARADOX_COLOR = BUILDER
            .comment("Paradox name colour").defineEnum("paradoxColor", NameColor.GREEN);
    public static final ModConfigSpec.EnumValue<NameColor> WATCH_COLOR = BUILDER
            .comment("Colour of Pokemon from my list and of shiny ones").defineEnum("watchColor", NameColor.YELLOW);

    /* Pokemon of the biome, under the biome title of Wandering Traveler. Each group has its own switch. */
    static {
        BUILDER.comment("Rare Pokemon listed under the biome title (requires Wandering Traveler)")
                .push("biomeList");
    }

    public static final ModConfigSpec.BooleanValue BIOME_LIST = BUILDER
            .comment("Show the rare Pokemon list under the biome title")
            .define("biomeListShow", true);
    public static final ModConfigSpec.BooleanValue BIOME_LEGENDARY = BUILDER
            .comment("Include legendary Pokemon in the list").define("biomeLegendary", true);
    public static final ModConfigSpec.BooleanValue BIOME_MYTHICAL = BUILDER
            .comment("Include mythical Pokemon in the list").define("biomeMythical", true);
    public static final ModConfigSpec.BooleanValue BIOME_ULTRA_BEAST = BUILDER
            .comment("Include Ultra Beasts in the list").define("biomeUltraBeast", false);
    public static final ModConfigSpec.BooleanValue BIOME_PARADOX = BUILDER
            .comment("Include Paradox Pokemon in the list").define("biomeParadox", false);
    public static final ModConfigSpec.BooleanValue BIOME_EVERYWHERE = BUILDER
            .comment("Also include species from enabled groups that can spawn in almost any biome")
            .define("biomeEverywhere", false);
    public static final ModConfigSpec.IntValue BIOME_SECONDS = BUILDER
            .comment("Seconds the list stays on screen")
            .defineInRange("biomeSeconds", 5, 1, 30);
    public static final ModConfigSpec.IntValue BIOME_SCALE = BUILDER
            .comment("Letter size of the list in percent")
            .defineInRange("biomeScale", 100, 50, 200);

    static {
        BUILDER.pop();
    }

    static {
        BUILDER.push("radarMap");
    }

    public static final ModConfigSpec.BooleanValue MAP_LEGENDARY = BUILDER.define("mapLegendary", true);
    public static final ModConfigSpec.BooleanValue MAP_MYTHICAL = BUILDER.define("mapMythical", true);
    public static final ModConfigSpec.BooleanValue MAP_ULTRABEAST = BUILDER.define("mapUltraBeast", true);
    public static final ModConfigSpec.BooleanValue MAP_PARADOX = BUILDER.define("mapParadox", true);
    public static final ModConfigSpec.BooleanValue MAP_SHINY = BUILDER.define("mapShiny", true);
    public static final ModConfigSpec.BooleanValue MAP_LIST = BUILDER.define("mapList", true);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private NotifierClientConfig() {
    }

    /** Whether this player wants to see the kind. */
    public static boolean wants(SpawnWatcher.Kind kind) {
        return switch (kind) {
            case LEGENDARY -> SHOW_LEGENDARY.get();
            case MYTHICAL -> SHOW_MYTHICAL.get();
            case ULTRA_BEAST -> SHOW_ULTRA_BEAST.get();
            case PARADOX -> SHOW_PARADOX.get();
        };
    }

    /** Whether this player wants the kind in the list under the biome title. */
    public static boolean wantsInBiome(SpawnWatcher.Kind kind) {
        return switch (kind) {
            case LEGENDARY -> BIOME_LEGENDARY.get();
            case MYTHICAL -> BIOME_MYTHICAL.get();
            case ULTRA_BEAST -> BIOME_ULTRA_BEAST.get();
            case PARADOX -> BIOME_PARADOX.get();
        };
    }

    public static ChatFormatting nameColor(SpawnWatcher.Kind kind) {
        ModConfigSpec.EnumValue<NameColor> value = switch (kind) {
            case LEGENDARY -> LEGENDARY_COLOR;
            case MYTHICAL -> MYTHICAL_COLOR;
            case ULTRA_BEAST -> ULTRA_BEAST_COLOR;
            case PARADOX -> PARADOX_COLOR;
        };
        return value.get().formatting();
    }

    /** What this player's message shows: this player's choice, within what the host allows. */
    public static Messages.View view(SpawnInfo info) {
        return new Messages.View(NotifierClientConfig::nameColor, info.showName(),
                COORDINATES.get() && info.showCoords(), BIOME.get() && info.showBiome());
    }
}
