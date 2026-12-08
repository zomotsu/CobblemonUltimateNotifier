package io.github.zomotsu.ultimatenotifier;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

/** Colour of the Pokemon name in a spawn message. Shown as a cycle button in the config screen. */
public enum NameColor implements TranslatableEnum {
    GOLD(ChatFormatting.GOLD, "Gold"),
    YELLOW(ChatFormatting.YELLOW, "Yellow"),
    RED(ChatFormatting.RED, "Red"),
    DARK_RED(ChatFormatting.DARK_RED, "Dark red"),
    LIGHT_PURPLE(ChatFormatting.LIGHT_PURPLE, "Pink"),
    DARK_PURPLE(ChatFormatting.DARK_PURPLE, "Purple"),
    BLUE(ChatFormatting.BLUE, "Blue"),
    DARK_BLUE(ChatFormatting.DARK_BLUE, "Dark blue"),
    AQUA(ChatFormatting.AQUA, "Aqua"),
    DARK_AQUA(ChatFormatting.DARK_AQUA, "Dark aqua"),
    GREEN(ChatFormatting.GREEN, "Green"),
    DARK_GREEN(ChatFormatting.DARK_GREEN, "Dark green"),
    WHITE(ChatFormatting.WHITE, "White"),
    GRAY(ChatFormatting.GRAY, "Gray"),
    DARK_GRAY(ChatFormatting.DARK_GRAY, "Dark gray"),
    BLACK(ChatFormatting.BLACK, "Black");

    private final ChatFormatting formatting;
    private final String fallbackName;

    NameColor(ChatFormatting formatting, String fallbackName) {
        this.formatting = formatting;
        this.fallbackName = fallbackName;
    }

    public ChatFormatting formatting() {
        return formatting;
    }

    /** The name is painted in its own colour, so the choice is visible on the button. */
    @Override
    public Component getTranslatedName() {
        return Component.translatableWithFallback(
                        Notifier.MODID + ".color." + name().toLowerCase(Locale.ROOT), fallbackName)
                .withStyle(formatting);
    }
}
