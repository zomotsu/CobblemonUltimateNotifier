package io.github.zomotsu.ultimatenotifier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Optional;

/** A spawn written across the screen: the name in big block letters, small lines above and below. Client only. */
final class ScreenText {
    static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(Notifier.MODID, "screen_text");

    private static final long MILLIS = 4500;
    private static final long FADE_IN = 250;
    private static final long FADE_OUT = 700;
    /** Later ones are dropped: they are in the chat or not worth a minute of titles. */
    private static final int MAX_WAITING = 3;
    /** Above the crosshair and below the boss bars. */
    private static final float TOP = 0.2F;
    private static final float NAME_SCALE = 0.5F;
    private static final float HIDDEN_SCALE = 1.5F;
    private static final float MAX_WIDTH = 0.8F;
    private static final int GAP = 3;

    /** @param name null for a spawn whose name the host hides; then only {@code above} is drawn, larger */
    record Text(Component above, @Nullable String name, int color, Component below) {
    }

    private static final Deque<Text> WAITING = new ArrayDeque<>();
    private static @Nullable Text current;
    private static long startedAt;

    private ScreenText() {
    }

    static void show(SpawnInfo info, Messages.View view, boolean otherDimension) {
        add(text(info, view, otherDimension));
    }

    static Text text(SpawnInfo info, Messages.View view, boolean otherDimension) {
        if (!view.name()) {
            return new Text(Component.translatable(Notifier.MODID + ".spawn.hidden").withStyle(ChatFormatting.ITALIC), null,
                    0xFFFFFF, details(0, view.coordinates() ? Optional.of(info.pos()) : Optional.empty(),
                    view.biome() ? info.biome() : Optional.empty(), otherDimension ? info.dimension() : null));
        }
        return new Text(headline(info.kind().key(), info.shiny()), info.name().getString(),
                rgb(view.nameColor().apply(info.kind())),
                details(info.level(), view.coordinates() ? Optional.of(info.pos()) : Optional.empty(),
                        view.biome() ? info.biome() : Optional.empty(), otherDimension ? info.dimension() : null));
    }

    static void show(WatchedSpawn spawn, ChatFormatting color, boolean coordinates, boolean biome) {
        add(text(spawn, color, coordinates, biome));
    }

    static Text text(WatchedSpawn spawn, ChatFormatting color, boolean coordinates, boolean biome) {
        return new Text(headline(spawn.shiny() ? "shiny" : "watched", spawn.shiny()), spawn.name().getString(), rgb(color),
                details(spawn.level(), coordinates ? spawn.pos() : Optional.empty(),
                        biome ? spawn.biome() : Optional.empty(), null));
    }

    static void clear() {
        WAITING.clear();
        current = null;
    }

    private static void add(Text text) {
        if (WAITING.size() < MAX_WAITING) {
            WAITING.add(text);
        }
    }

    private static Component headline(String kind, boolean shiny) {
        MutableComponent line = Component.translatable(Notifier.MODID + ".screen." + kind);
        return shiny ? Component.literal("★ ").append(line).append(" ★") : line;
    }

    private static Component details(int level, Optional<BlockPos> pos, Optional<ResourceLocation> biome,
                                     @Nullable ResourceLocation dimension) {
        MutableComponent line = Component.empty();
        if (!NotifierClientConfig.SCREEN_DETAILS.get()) {
            return line;
        }
        if (level > 0 && NotifierClientConfig.SCREEN_LEVEL.get()) {
            join(line, Component.translatable(Notifier.MODID + ".screen.level", level));
        }
        biome.ifPresent(id -> join(line, Component.translatable(Util.makeDescriptionId("biome", id))));
        pos.ifPresent(at -> join(line, Component.literal(at.getX() + ", " + at.getY() + ", " + at.getZ())));
        if (dimension != null) {
            join(line, Messages.dimensionName(dimension));
        }
        return line;
    }

    private static void join(MutableComponent line, Component part) {
        if (!line.getSiblings().isEmpty()) {
            line.append(" · ");
        }
        line.append(part);
    }

    private static int rgb(ChatFormatting color) {
        Integer value = color.getColor();
        return value == null ? 0xFFFFFF : value;
    }

    static void render(GuiGraphics gfx, DeltaTracker delta) {
        long now = Util.getMillis();
        if (current != null && now - startedAt >= MILLIS) {
            current = null;
        }
        if (current == null) {
            current = WAITING.poll();
            startedAt = now;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (current == null || minecraft.options.hideGui || minecraft.player == null) {
            return;
        }
        long age = now - startedAt;
        draw(gfx, minecraft.font, current, alpha(age), gfx.guiWidth(), gfx.guiHeight() * TOP, MAX_WIDTH);
    }

    /** The same text on the small screen of the settings, {@code age} milliseconds after it was shown. */
    static void preview(GuiGraphics gfx, int width, int height, Text text, long age) {
        if (age < MILLIS) {
            draw(gfx, Minecraft.getInstance().font, text, alpha(age), width, height * 0.07F, 0.95F);
        }
    }

    private static float alpha(long age) {
        return Math.clamp(Math.min(age / (float) FADE_IN, (MILLIS - age) / (float) FADE_OUT), 0F, 1F);
    }

    private static void draw(GuiGraphics gfx, Font font, Text text, float alpha, int width, float y, float part) {
        float maxWidth = width * part;
        if (text.name == null) {
            y += line(gfx, font, text.above, width, y, Math.min(HIDDEN_SCALE, maxWidth / font.width(text.above)), 0xFFFFFF, alpha);
        } else {
            y += line(gfx, font, text.above, width, y, Math.min(1F, maxWidth / font.width(text.above)), text.color, alpha);
            y += name(gfx, font, text.name, width, y, maxWidth, text.color, alpha);
        }
        // Without any detail the line is empty and has no width.
        line(gfx, font, text.below, width, y, Math.min(1F, maxWidth / Math.max(1, font.width(text.below))), 0xFFFFFF, alpha);
    }

    /** One centred line in the font of the game. Returns the height it took. */
    private static float line(GuiGraphics gfx, Font font, Component text, int screen, float y, float scale, int color,
                              float alpha) {
        int opacity = Math.round(alpha * 255F);
        // The game font treats the lowest alpha values as fully opaque.
        if (opacity >= 4) {
            PoseStack pose = gfx.pose();
            pose.pushPose();
            pose.translate(screen / 2F, y, 0F);
            pose.scale(scale, scale, 1F);
            gfx.drawString(font, text, -font.width(text) / 2, 0, opacity << 24 | color, true);
            pose.popPose();
        }
        return font.lineHeight * scale + GAP;
    }

    /** The name in the block letters of the biome list; in the game font when a letter is missing there. */
    private static float name(GuiGraphics gfx, Font font, String name, int screen, float y, float maxWidth, int color,
                              float alpha) {
        String text = name.toUpperCase(Locale.ROOT);
        int width = BiomeFont.OUTLINE;
        for (char letter : text.toCharArray()) {
            int index = BiomeFont.index(letter);
            if (letter != ' ' && index < 0) {
                return line(gfx, font, Component.literal(name), screen, y, Math.min(2.5F, maxWidth / font.width(name)), color, alpha);
            }
            width += letter == ' ' ? BiomeFont.SPACE : BiomeFont.width(index) - BiomeFont.OUTLINE;
        }
        float scale = Math.min(NAME_SCALE, maxWidth / width);
        PoseStack pose = gfx.pose();
        pose.pushPose();
        pose.translate(screen / 2F - width * scale / 2F, y, 0F);
        pose.scale(scale, scale, 1F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gfx.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha);
        int x = 0;
        for (char letter : text.toCharArray()) {
            if (letter == ' ') {
                x += BiomeFont.SPACE;
                continue;
            }
            int index = BiomeFont.index(letter);
            gfx.blit(BiomeFont.TEXTURE, x, 0, (float) (index % BiomeFont.COLUMNS * BiomeFont.CELL_WIDTH),
                    (float) (index / BiomeFont.COLUMNS * BiomeFont.HEIGHT), BiomeFont.width(index), BiomeFont.HEIGHT,
                    BiomeFont.TEXTURE_SIZE, BiomeFont.TEXTURE_SIZE);
            x += BiomeFont.width(index) - BiomeFont.OUTLINE;
        }
        gfx.setColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
        pose.popPose();
        return BiomeFont.HEIGHT * scale + GAP;
    }
}
