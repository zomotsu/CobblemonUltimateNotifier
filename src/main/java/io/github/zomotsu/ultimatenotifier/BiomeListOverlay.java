package io.github.zomotsu.ultimatenotifier;

import com.chillpavz.wanderingtraveler.config.Anchor;
import com.chillpavz.wanderingtraveler.config.TravelerConfig;
import com.chillpavz.wanderingtraveler.title.TitleArt;
import com.chillpavz.wanderingtraveler.title.TitleState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client side: the list of rare Pokemon under the biome title of Wandering Traveler. Only reads the title that mod
 * is showing and its settings. Loaded only when that mod is installed.
 */
final class BiomeListOverlay {
    private static final String SEPARATOR = "•";
    /** GUI pixels per atlas texel at 100%. */
    private static final float TEXEL = 0.25F;
    private static final int FADE_IN_MILLIS = 400;
    private static final int FADE_OUT_MILLIS = 800;
    private static final int GAP = 3;
    private static final int EDGE = 8;

    private static Component lastTitle;
    private static List<String> names = List.of();
    private static List<List<Word>> lines = List.of();
    private static int linesScreenWidth;
    private static int linesScale;
    private static int color;
    private static long startedAt;
    private static Box title;
    private static boolean broken;

    /** One name; {@code letters} is null when the atlas lacks a letter, then the game font is used. */
    private record Word(String text, int[] letters, int width) {
    }

    /** Where the title is, in GUI pixels. */
    private record Box(int top, int bottom) {
    }

    private BiomeListOverlay() {
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.TITLE,
                ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "biome_list"), BiomeListOverlay::render);
    }

    private static void render(GuiGraphics gfx, DeltaTracker delta) {
        if (broken) {
            return;
        }
        try {
            draw(gfx);
        } catch (RuntimeException | LinkageError error) {
            disableOnTravelerError(error);
        }
    }

    private static void disableOnTravelerError(Throwable error) {
        if (!broken) {
            broken = true;
            names = List.of();
            lines = List.of();
            title = null;
            Notifier.LOGGER.warn(
                    "Wandering Traveler internal API changed or failed; disabling biome rare Pokemon overlay until restart",
                    error);
        }
    }

    private static void draw(GuiGraphics gfx) {
        Minecraft minecraft = Minecraft.getInstance();
        Component now;
        try {
            now = TravelerBridge.currentTitle();
        } catch (RuntimeException | LinkageError error) {
            disableOnTravelerError(error);
            return;
        }
        // Every title is a new component, so another object means another title.
        if (now != lastTitle) {
            lastTitle = now;
            if (now != null) {
                begin(now);
                if (broken) {
                    return;
                }
            }
        }
        if (names.isEmpty()) {
            return;
        }
        boolean travelerEnabled;
        try {
            travelerEnabled = TravelerBridge.isEnabled();
        } catch (RuntimeException | LinkageError error) {
            disableOnTravelerError(error);
            return;
        }
        if (!travelerEnabled || minecraft.level == null
                || Util.getMillis() - startedAt >= NotifierClientConfig.BIOME_SECONDS.get() * 1000L) {
            names = List.of();
            return;
        }
        if (now != null) {
            try {
                title = TravelerBridge.titleBox(gfx, minecraft.font);
            } catch (RuntimeException | LinkageError error) {
                disableOnTravelerError(error);
                return;
            }
        }
        if (title == null) {
            return;
        }
        int scalePercent = NotifierClientConfig.BIOME_SCALE.get();
        float scale = TEXEL * scalePercent / 100F;
        if (lines.isEmpty() || linesScreenWidth != gfx.guiWidth() || linesScale != scalePercent) {
            linesScreenWidth = gfx.guiWidth();
            linesScale = scalePercent;
            lines = wrap(minecraft.font, (int) ((gfx.guiWidth() - 2 * EDGE) / scale));
        }
        drawLines(gfx, minecraft.font, scale, alpha());
    }

    private static void begin(Component component) {
        names = List.of();
        lines = List.of();
        title = null;
        ResourceLocation biome = biomeOf(component);
        if (biome != null) {
            int fallbackColor;
            try {
                fallbackColor = TravelerBridge.textColor();
            } catch (RuntimeException | LinkageError error) {
                disableOnTravelerError(error);
                return;
            }
            names = ClientBiomeRares.names(biome).stream().map(name -> name.toUpperCase(Locale.ROOT)).toList();
            color = bright(biome.getNamespace().equals("minecraft")
                    ? BiomeColors.of(biome.getPath(), fallbackColor) : fallbackColor);
            startedAt = Util.getMillis();
        }
    }

    /** The biome of a title, null for a dimension title. */
    private static ResourceLocation biomeOf(Component component) {
        if (component.getContents() instanceof TranslatableContents contents
                && contents.getKey().startsWith("biome.")) {
            String id = contents.getKey().substring("biome.".length());
            int dot = id.indexOf('.');
            return dot < 0 ? null : ResourceLocation.tryBuild(id.substring(0, dot), id.substring(dot + 1));
        }
        return null;
    }

    private static float alpha() {
        long passed = Util.getMillis() - startedAt;
        float in = passed / (float) FADE_IN_MILLIS;
        float out = (NotifierClientConfig.BIOME_SECONDS.get() * 1000L - passed) / (float) FADE_OUT_MILLIS;
        return Math.clamp(Math.min(in, out), 0.0F, 1.0F);
    }

    private static List<List<Word>> wrap(Font font, int maxWidth) {
        List<List<Word>> result = new ArrayList<>();
        List<Word> line = new ArrayList<>();
        int width = 0;
        int separator = separatorWidth(font);
        for (String name : names) {
            Word word = word(font, name);
            if (!line.isEmpty() && width + separator + word.width > maxWidth) {
                result.add(line);
                line = new ArrayList<>();
                width = 0;
            }
            width += (line.isEmpty() ? 0 : separator) + word.width;
            line.add(word);
        }
        if (!line.isEmpty()) {
            result.add(line);
        }
        return result;
    }

    private static int separatorWidth(Font font) {
        return word(font, SEPARATOR).width + 2 * BiomeFont.SPACE;
    }

    private static Word word(Font font, String text) {
        int[] letters = new int[text.length()];
        int width = BiomeFont.OUTLINE;
        for (int i = 0; i < letters.length; i++) {
            char letter = text.charAt(i);
            letters[i] = letter == ' ' ? -1 : BiomeFont.index(letter);
            if (letter != ' ' && letters[i] < 0) {
                return new Word(text, null, (int) (font.width(text) / TEXEL));
            }
            width += letter == ' ' ? BiomeFont.SPACE : BiomeFont.width(letters[i]) - BiomeFont.OUTLINE;
        }
        return new Word(text, letters, width);
    }

    private static void drawLines(GuiGraphics gfx, Font font, float scale, float alpha) {
        boolean above;
        try {
            above = TravelerBridge.placeAbove();
        } catch (RuntimeException | LinkageError error) {
            disableOnTravelerError(error);
            return;
        }
        Word separator = word(font, SEPARATOR);
        int separatorWidth = separatorWidth(font);
        int lineHeight = Math.max(1, Math.round((BiomeFont.HEIGHT + 2) * scale));
        int y = above ? title.top - GAP - lineHeight * lines.size() : title.bottom + GAP;
        PoseStack pose = gfx.pose();
        for (List<Word> line : lines) {
            int width = (line.size() - 1) * separatorWidth;
            for (Word word : line) {
                width += word.width;
            }
            int xOffset;
            try {
                xOffset = TravelerBridge.lineX(gfx.guiWidth(), Math.round(width * scale));
            } catch (RuntimeException | LinkageError error) {
                disableOnTravelerError(error);
                return;
            }
            pose.pushPose();
            pose.translate(xOffset, y, 0.0F);
            pose.scale(scale, scale, 1.0F);
            int pen = 0;
            for (int i = 0; i < line.size(); i++) {
                if (i > 0) {
                    drawWord(gfx, font, separator, pen + BiomeFont.SPACE, alpha);
                    pen += separatorWidth;
                }
                drawWord(gfx, font, line.get(i), pen, alpha);
                pen += line.get(i).width;
            }
            pose.popPose();
            y += lineHeight;
        }
    }

    private static void drawWord(GuiGraphics gfx, Font font, Word word, int x, float alpha) {
        if (word.letters == null) {
            int opacity = Math.round(alpha * 255.0F);
            // The game font treats the lowest alpha values as fully opaque.
            if (opacity < 4) {
                return;
            }
            PoseStack pose = gfx.pose();
            pose.pushPose();
            pose.translate(x, BiomeFont.OUTLINE, 0.0F);
            pose.scale(1.0F / TEXEL, 1.0F / TEXEL, 1.0F);
            gfx.drawString(font, word.text, 0, 0, opacity << 24 | color, true);
            pose.popPose();
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gfx.setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, alpha);
        for (int letter : word.letters) {
            if (letter < 0) {
                x += BiomeFont.SPACE;
                continue;
            }
            int width = BiomeFont.width(letter);
            gfx.blit(BiomeFont.TEXTURE, x, 0, (float) (letter % BiomeFont.COLUMNS * BiomeFont.CELL_WIDTH),
                    (float) (letter / BiomeFont.COLUMNS * BiomeFont.HEIGHT), width, BiomeFont.HEIGHT,
                    BiomeFont.TEXTURE_SIZE, BiomeFont.TEXTURE_SIZE);
            x += width - BiomeFont.OUTLINE;
        }
        gfx.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    /** The same hue, bright enough for small letters. */
    private static int bright(int rgb) {
        int red = rgb >> 16 & 255;
        int green = rgb >> 8 & 255;
        int blue = rgb & 255;
        float factor = 240.0F / Math.max(1, Math.max(red, Math.max(green, blue)));
        return Math.min(255, Math.round(red * factor)) << 16 | Math.min(255, Math.round(green * factor)) << 8
                | Math.min(255, Math.round(blue * factor));
    }

    /**
     * Isolates direct references to Wandering Traveler's internal classes ({@code TitleState}, {@code TitleArt},
     * {@code TravelerConfig}, {@code Anchor}) so classloading {@link BiomeListOverlay} cannot fail at startup if a
     * newer Traveler version moves or changes them.
     */
    private static final class TravelerBridge {
        private TravelerBridge() {
        }

        static Component currentTitle() {
            return TitleState.text();
        }

        static boolean isEnabled() {
            return TravelerConfig.enabled;
        }

        static int textColor() {
            return TravelerConfig.textColor;
        }

        /** The same arithmetic Wandering Traveler uses to place its title. */
        static Box titleBox(GuiGraphics gfx, Font font) {
            TitleArt.Entry artwork = TitleState.artwork();
            int width = artwork != null ? artwork.widthUnits() : font.width(TitleState.text());
            int height = artwork != null ? TravelerConfig.ARTWORK_UNITS : font.lineHeight;
            float scale = artwork != null ? TravelerConfig.artworkScaleFor(width) : TravelerConfig.textScale();
            scale = Math.min(scale, Math.max(1, gfx.guiWidth() - 2 * EDGE) / (float) Math.max(1, width));
            int boxHeight = Math.round(height * scale);
            int top = TravelerConfig.anchor.y(gfx.guiHeight(), boxHeight) + TravelerConfig.offsetY;
            return new Box(top, top + boxHeight);
        }

        static boolean placeAbove() {
            Anchor anchor = TravelerConfig.anchor;
            return anchor == Anchor.BOTTOM_LEFT || anchor == Anchor.BOTTOM_CENTER || anchor == Anchor.BOTTOM_RIGHT;
        }

        static int lineX(int guiWidth, int lineWidth) {
            return TravelerConfig.anchor.x(guiWidth, lineWidth) + TravelerConfig.offsetX;
        }
    }
}
