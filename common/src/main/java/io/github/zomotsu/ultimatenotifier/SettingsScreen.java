package io.github.zomotsu.ultimatenotifier;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** The settings of the Notifier in the look of {@link RowsScreen}. Client only. */
public final class SettingsScreen extends RowsScreen {
    private static final String KEY = "cobblemon_ultimate_notifier.configuration.";
    /** Icons of the first page: the host's settings, the player's own. */
    public static final List<String> PAGES = List.of("minecraft:lectern", "minecraft:ender_eye");

    /** The option a heading stands above, and the end of the heading's translation key. */
    public static final Map<String, String> HEADINGS = Map.ofEntries(
            Map.entry("showLegendary", "showKinds"),
            Map.entry("watchShiny", "watch"),
            Map.entry("messagePlace", "look"),
            Map.entry("coordinates", "details"),
            Map.entry("playSound", "sound"),
            Map.entry("legendaryColor", "colors"),
            Map.entry("biomeLegendary", "biomeKinds"),
            Map.entry("biomeSeconds", "biomeLook"),
            Map.entry("biomeList", "biomeTitle"),
            Map.entry("spawnAlert", "how"),
            Map.entry("legendaryAlert", "kinds"),
            Map.entry("allDimensions", "message"),
            Map.entry("sound", "noMod"),
            Map.entry("directionalCry", "cry"),
            Map.entry("enableRepeatCry", "repeat"),
            Map.entry("silentCryFallback", "fallback"));

    /** The item before each option or section. */
    public static final Map<String, String> ICONS = Map.<String, String>ofEntries(
            Map.entry("notifyMe", "minecraft:bell"),
            Map.entry("showLegendary", "cobblemon:master_ball"),
            Map.entry("showMythical", "cobblemon:cherish_ball"),
            Map.entry("showUltraBeast", "cobblemon:beast_ball"),
            Map.entry("showParadox", "cobblemon:timer_ball"),
            Map.entry("watchShiny", "cobblemon:shiny_stone"),
            Map.entry("watchSpecies", "minecraft:spyglass"),
            Map.entry("messagePlace", "minecraft:oak_sign"),
            Map.entry("cryGlow", "minecraft:glowstone_dust"),
            Map.entry("otherDimensions", "minecraft:ender_pearl"),
            Map.entry("coordinates", "minecraft:compass"),
            Map.entry("biome", "minecraft:grass_block"),
            Map.entry("screenDetails", "minecraft:name_tag"),
            Map.entry("screenLevel", "minecraft:experience_bottle"),
            Map.entry("playSound", "minecraft:note_block"),
            Map.entry("soundChoice", "minecraft:music_disc_cat"),
            Map.entry("volume", "minecraft:goat_horn"),
            Map.entry("legendaryColor", "cobblemon:master_ball"),
            Map.entry("mythicalColor", "cobblemon:cherish_ball"),
            Map.entry("ultraBeastColor", "cobblemon:beast_ball"),
            Map.entry("paradoxColor", "cobblemon:timer_ball"),
            Map.entry("watchColor", "cobblemon:shiny_stone"),
            Map.entry("radarMap", "minecraft:map"),
            Map.entry("mapLegendary", "cobblemon:master_ball"),
            Map.entry("mapMythical", "cobblemon:cherish_ball"),
            Map.entry("mapUltraBeast", "cobblemon:beast_ball"),
            Map.entry("mapParadox", "cobblemon:timer_ball"),
            Map.entry("mapShiny", "cobblemon:shiny_stone"),
            Map.entry("mapList", "minecraft:spyglass"),
            Map.entry("biomeList", "minecraft:filled_map"),
            Map.entry("biomeListShow", "minecraft:filled_map"),
            Map.entry("biomeLegendary", "cobblemon:master_ball"),
            Map.entry("biomeMythical", "cobblemon:cherish_ball"),
            Map.entry("biomeUltraBeast", "cobblemon:beast_ball"),
            Map.entry("biomeParadox", "cobblemon:timer_ball"),
            Map.entry("biomeEverywhere", "minecraft:grass_block"),
            Map.entry("biomeSeconds", "minecraft:clock"),
            Map.entry("biomeScale", "minecraft:name_tag"),
            Map.entry("enabled", "minecraft:bell"),
            Map.entry("legendaryAlert", "cobblemon:master_ball"),
            Map.entry("mythicalAlert", "cobblemon:cherish_ball"),
            Map.entry("ultraBeastAlert", "cobblemon:beast_ball"),
            Map.entry("paradoxAlert", "cobblemon:timer_ball"),
            Map.entry("mythicalAsLegendary", "cobblemon:cherish_ball"),
            Map.entry("personalLists", "minecraft:writable_book"),
            Map.entry("spawnAlert", "minecraft:goat_horn"),
            Map.entry("directionalCry", "minecraft:compass"),
            Map.entry("cryRadius", "minecraft:spyglass"),
            Map.entry("cryVolume", "minecraft:note_block"),
            Map.entry("enableRepeatCry", "minecraft:repeater"),
            Map.entry("repeatCryDelaySeconds", "minecraft:clock"),
            Map.entry("repeatCryVolumeMultiplier", "minecraft:note_block"),
            Map.entry("repeatCryCancelDistance", "minecraft:leather_boots"),
            Map.entry("silentCryFallback", "minecraft:jukebox"),
            Map.entry("customFallbackSound", "minecraft:music_disc_13"),
            Map.entry("fallbackCryLegendary", "cobblemon:master_ball"),
            Map.entry("fallbackCryMythical", "cobblemon:cherish_ball"),
            Map.entry("fallbackCryUltraBeast", "cobblemon:beast_ball"),
            Map.entry("fallbackCryParadox", "cobblemon:timer_ball"),
            Map.entry("allDimensions", "minecraft:ender_pearl"),
            Map.entry("showCoordinates", "minecraft:compass"),
            Map.entry("showBiome", "minecraft:grass_block"),
            Map.entry("sound", "minecraft:note_block"),
            Map.entry("soundType", "minecraft:music_disc_cat"),
            Map.entry("soundVolume", "minecraft:goat_horn"),
            Map.entry("legendaryNameColor", "cobblemon:master_ball"),
            Map.entry("mythicalNameColor", "cobblemon:cherish_ball"),
            Map.entry("ultraBeastNameColor", "cobblemon:beast_ball"),
            Map.entry("paradoxNameColor", "cobblemon:timer_ball"));

    public SettingsScreen(Screen parent, ModConfig.Type type, ModConfig config, Component title) {
        super(parent, type, config, title);
    }

    private SettingsScreen(Context parentContext, Screen parent, Map<String, Object> valueSpecs, String key,
                           Set<? extends UnmodifiableConfig.Entry> entries, Component title) {
        super(parentContext, parent, valueSpecs, key, entries, title);
    }

    @Override
    protected RowsScreen section(Map<String, Object> valueSpecs, String key, Set<? extends UnmodifiableConfig.Entry> entries, Component title) {
        return new SettingsScreen(context, this, valueSpecs, key, entries, title);
    }

    private static String leaf(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }

    @Override
    protected String icon(String path) {
        return ICONS.get(leaf(path));
    }

    /** In a world of somebody else the host's settings of this computer do nothing, and those of the host are not known. */
    static boolean guest() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getConnection() != null && !minecraft.hasSingleplayerServer();
    }

    @Override
    protected String heading(String path) {
        // The first option of the host's page and of the section in it.
        if ((path.equals("enabled") || path.equals("spawnAlert.directionalCry")) && guest()) {
            return KEY + "heading.guest";
        }
        String heading = HEADINGS.get(leaf(path));
        return heading == null ? null : KEY + "heading." + heading;
    }

    /** Beside the player's own settings stands a small game screen that shows what they do. */
    private NoticePreview preview;

    @Override
    protected void init() {
        if (context.modSpec() == NotifierClientConfig.SPEC && context.keylist().isEmpty()) {
            preview = addRenderableWidget(new NoticePreview());
        }
        super.init();
    }

    @Override
    protected int above(boolean visible, int x, int y, int width, int room) {
        if (preview == null) {
            return 0;
        }
        preview.visible = visible;
        preview.place(x, y, width, room);
        return preview.getHeight();
    }

    @Override
    protected void onChanged(String key) {
        super.onChanged(key);
        if (preview != null) {
            preview.changed(key);
        }
    }

    /** The map belongs to the Pokémon Radar of Create: Cobbleworks. */
    @Override
    protected Component blocked(String path) {
        return leaf(path).equals("radarMap") && !Platform.get().isModLoaded("factoriomon")
                ? Component.translatable(KEY + "radarMap.blocked").withStyle(ChatFormatting.RED) : super.blocked(path);
    }

    /** The player's list is picked on a screen of its own, with a search and portraits. */
    @Override
    @SuppressWarnings("unchecked")
    protected <T> Element createList(String key, ModConfigSpec.ListValueSpec spec, ModConfigSpec.ConfigValue<List<T>> list) {
        Element element = super.createList(key, spec, list);
        if (!key.equals("watchSpecies") || element == null) {
            return element;
        }
        Button button = Button.builder(Component.translatable(KEY + "open"), pressed -> minecraft.setScreen(
                        new WatchListScreen(this, Component.translatable(getTranslationKey(key)), (List<String>) list.getRaw(), names -> {
                            Consumer<List<T>> apply = value -> {
                                list.set(value);
                                onChanged(key);
                            };
                            undoManager.add(apply, (List<T>) names, apply, list.getRaw());
                        })))
                .tooltip(Tooltip.create(getTooltipComponent(key, null))).width(Button.DEFAULT_WIDTH).build();
        return new Element(element.name(), element.tooltip(), button, false);
    }

    /** A colour is shown on the name of a Pokemon of that kind. */
    @Override
    protected Component hint(String path, String key, Object value) {
        if (value instanceof NameColor color) {
            String species = switch (leaf(path)) {
                case "legendaryColor", "legendaryNameColor" -> "mewtwo";
                case "mythicalColor", "mythicalNameColor" -> "mew";
                case "ultraBeastColor", "ultraBeastNameColor" -> "naganadel";
                case "paradoxColor", "paradoxNameColor" -> "greattusk";
                default -> "eevee";
            };
            return Component.translatable("cobblemon.species." + species + ".name").withStyle(color.formatting());
        }
        if (leaf(path).equals("watchSpecies") && value instanceof List<?> names && !names.isEmpty()) {
            return Component.literal(WatchListScreen.shown(names));
        }
        if ((leaf(path).equals("screenDetails") || leaf(path).equals("screenLevel"))
                && !NotifierClientConfig.MESSAGE_PLACE.get().screen()) {
            return Component.translatable(KEY + "screenDetails.chat");
        }
        if (leaf(path).equals("screenLevel") && !NotifierClientConfig.SCREEN_DETAILS.get()) {
            return Component.translatable(KEY + "screenDetails.hint.off");
        }
        SpawnWatcher.Kind kind = switch (path) {
            case "showLegendary" -> SpawnWatcher.Kind.LEGENDARY;
            case "showMythical" -> SpawnWatcher.Kind.MYTHICAL;
            case "showUltraBeast" -> SpawnWatcher.Kind.ULTRA_BEAST;
            case "showParadox" -> SpawnWatcher.Kind.PARADOX;
            default -> null;
        };
        // Switched on here, a message still comes only when the host sends it.
        if (kind != null && Boolean.TRUE.equals(value)) {
            if (guest()) {
                return Component.translatable(KEY + "show.hint.guest");
            }
            if (NotifierConfig.SPEC.isLoaded() && !kind.messagesOn()) {
                return Component.translatable(KEY + "show.hint.hostOff").withStyle(ChatFormatting.GOLD);
            }
        }
        return super.hint(path, key, value);
    }
}
