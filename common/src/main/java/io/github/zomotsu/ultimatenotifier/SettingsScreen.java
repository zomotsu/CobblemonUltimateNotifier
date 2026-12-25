package io.github.zomotsu.ultimatenotifier;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.Range;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The config screen with headings between the options and the default value in the tooltip. Only the look: the files
 * and their keys do not depend on it. Client only.
 */
public final class SettingsScreen extends ConfigurationSectionScreen {
    private static final String KEY = "cobblemon_ultimate_notifier.configuration.";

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
            Map.entry("legendary", "kinds"),
            Map.entry("allDimensions", "message"),
            Map.entry("sound", "noMod"),
            Map.entry("showChatMessage", "chat"),
            Map.entry("playPokemonCry", "cry"),
            Map.entry("enableRepeatCry", "repeat"),
            Map.entry("silentCryFallback", "fallback"));

    public SettingsScreen(Screen parent, ModConfig.Type type, ModConfig config, Component title) {
        super(parent, type, config, title);
    }

    private SettingsScreen(Context parentContext, Screen parent, Map<String, Object> valueSpecs, String key,
                           Set<? extends UnmodifiableConfig.Entry> entries, Component title) {
        super(parentContext, parent, valueSpecs, key, entries, title);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    protected ConfigurationSectionScreen rebuild() {
        super.rebuild();
        // One row for each option, in the order of the spec; anything else is not ours to rearrange.
        if (list == null || list.children().size() != context.entries().size()) {
            return this;
        }
        List rows = list.children();
        List<Object> options = new ArrayList<>(rows);
        rows.clear();
        int i = 0;
        for (UnmodifiableConfig.Entry entry : context.entries()) {
            String heading = HEADINGS.get(entry.getKey());
            if (heading != null) {
                Component text = Component.translatable(KEY + "heading." + heading)
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
                list.addSmall(new StringWidget(310, Button.DEFAULT_HEIGHT, text, font).alignLeft(), null);
            }
            rows.add(options.get(i++));
        }
        return this;
    }

    @Override
    protected Component getTooltipComponent(String key, Range<?> range) {
        Component text = super.getTooltipComponent(key, range);
        ModConfigSpec.ValueSpec spec = getValueSpec(key);
        if (spec == null || "".equals(spec.getDefault()) || List.of().equals(spec.getDefault())) {
            return text;
        }
        return Component.empty().append(text).append("\n\n").append(
                Component.translatable(KEY + "default", shown(spec.getDefault())).withStyle(ChatFormatting.GRAY));
    }

    private static Component shown(Object value) {
        return switch (value) {
            case Boolean on -> on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            case TranslatableEnum named -> named.getTranslatedName();
            default -> Component.literal(String.valueOf(value));
        };
    }

    /** As the parent does it, but the section opens in this class too. */
    @Override
    protected Element createSection(String key, UnmodifiableConfig subconfig, UnmodifiableConfig subsection) {
        Element element = super.createSection(key, subconfig, subsection);
        if (element == null || element.widget() == null) {
            return element;
        }
        Button button = Button.builder(element.widget().getMessage(), pressed -> minecraft.setScreen(
                        sectionCache.computeIfAbsent(key, k -> new SettingsScreen(context, this, subconfig.valueMap(), key,
                                subsection.entrySet(), Component.translatable(getTranslationKey(key))).rebuild())))
                .tooltip(Tooltip.create(getTooltipComponent(key, null))).width(Button.DEFAULT_WIDTH).build();
        return new Element(element.name(), element.tooltip(), button, false);
    }
}
