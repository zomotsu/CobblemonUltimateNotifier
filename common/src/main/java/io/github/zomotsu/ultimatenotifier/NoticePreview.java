package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.cobblemon.mod.common.pokemon.Species;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A small game screen beside the player's own settings: a Pokemon appears, and the message, the glow and the sound are
 * those of the present settings, drawn by the same code as in the game. Client only.
 */
final class NoticePreview extends AbstractButton {
    private static final String KEY = Notifier.MODID + ".configuration.preview";
    /** The scene starts again by itself after this long, without the sound. */
    private static final long LOOP = 7000;
    private static final long APPEARS = 350;
    /** A slider reports every step of a drag; the sound waits for the last one. */
    private static final long SOUND_DELAY = 300;
    private static final int TITLE = 13;
    private static final int CAPTION = 16;
    private static final int GROUND = 40;
    private static final int LEVEL = 70;
    private static final BlockPos PLACE = new BlockPos(128, 71, -245);

    /** What appears. {@code kind} is null for a Pokemon of the player's own list and for a shiny one. */
    private enum Scene {
        LEGENDARY(SpawnWatcher.Kind.LEGENDARY, "mewtwo"),
        MYTHICAL(SpawnWatcher.Kind.MYTHICAL, "mew"),
        ULTRA_BEAST(SpawnWatcher.Kind.ULTRA_BEAST, "naganadel"),
        PARADOX(SpawnWatcher.Kind.PARADOX, "greattusk"),
        SHINY(null, "eevee"),
        LISTED(null, "eevee");

        private final @Nullable SpawnWatcher.Kind kind;
        private final String species;

        Scene(@Nullable SpawnWatcher.Kind kind, String species) {
            this.kind = kind;
            this.species = species;
        }
    }

    private record Portrait(RenderablePokemon pokemon, FloatingState state) {
    }

    private final Font font = Minecraft.getInstance().font;
    private final ItemStack ball = RowsScreen.item("cobblemon:poke_ball");
    private final Map<Scene, Portrait> portraits = new HashMap<>();
    private Scene scene = Scene.LEGENDARY;
    private boolean elsewhere;
    private long startedAt = Util.getMillis();
    private long soundAt = -1;
    private @Nullable SoundInstance playing;

    NoticePreview() {
        super(0, 0, 0, 0, Component.translatable(KEY));
        setTooltip(Tooltip.create(Component.translatable(KEY + ".tooltip")));
        if (!shown(scene)) {
            scene = next();
        }
    }

    /** Fits the preview into the room beside the rows. */
    void place(int x, int y, int width, int room) {
        setRectangle(width, Math.min(room, TITLE + Math.round(width * 0.66F) + CAPTION), x, y);
    }

    /** An option has been changed: plays the scene that shows it. */
    void changed(String key) {
        long now = Util.getMillis();
        if (key.equals("volume") || key.equals("playSound") || key.equals("soundChoice")) {
            stopSound();
            soundAt = now + (key.equals("volume") ? SOUND_DELAY : 0);
            return;
        }
        portraits.remove(Scene.LISTED);
        elsewhere = key.equals("otherDimensions");
        scene = switch (key) {
            case "showLegendary", "legendaryColor" -> Scene.LEGENDARY;
            case "showMythical", "mythicalColor" -> Scene.MYTHICAL;
            case "showUltraBeast", "ultraBeastColor" -> Scene.ULTRA_BEAST;
            case "showParadox", "paradoxColor" -> Scene.PARADOX;
            case "watchShiny" -> Scene.SHINY;
            case "watchSpecies", "watchColor" -> Scene.LISTED;
            // The other dimension is told of rare kinds only.
            case "otherDimensions" -> scene.kind == null ? Scene.LEGENDARY : scene;
            default -> scene;
        };
        startedAt = now;
    }

    @Override
    public void onPress() {
        scene = next();
        elsewhere = false;
        startedAt = Util.getMillis();
        stopSound();
        soundAt = startedAt;
    }

    private Scene next() {
        Scene[] all = Scene.values();
        for (int i = 1; i <= all.length; i++) {
            Scene other = all[(scene.ordinal() + i) % all.length];
            if (shown(other)) {
                return other;
            }
        }
        return all[(scene.ordinal() + 1) % all.length];
    }

    /** Whether the player's settings let the notice of this scene through. */
    private boolean shown(Scene scene) {
        return switch (scene) {
            case SHINY -> NotifierClientConfig.WATCH_SHINY.get();
            case LISTED -> !NotifierClientConfig.WATCH_SPECIES.get().isEmpty();
            default -> NotifierClientConfig.wants(scene.kind);
        };
    }

    private boolean told() {
        return NotifierClientConfig.NOTIFY_ME.get() && (shown(scene) || scene == Scene.LISTED)
                && (!elsewhere || NotifierClientConfig.OTHER_DIMENSIONS.get());
    }

    private void stopSound() {
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
            playing = null;
        }
    }

    /** The first Pokemon of the player's list, or Eevee as an example. */
    private ResourceLocation species() {
        if (scene == Scene.LISTED) {
            for (String entry : NotifierClientConfig.WATCH_SPECIES.get()) {
                String path = WatchNames.plain(entry);
                if (net.minecraft.locale.Language.getInstance().has("cobblemon.species." + path + ".name")) {
                    return ResourceLocation.fromNamespaceAndPath("cobblemon", path);
                }
            }
        }
        return ResourceLocation.fromNamespaceAndPath("cobblemon", scene.species);
    }

    private static ResourceLocation vanilla(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        if (now - startedAt >= LOOP) {
            startedAt = now;
        }
        boolean told = told();
        if (soundAt >= 0 && now >= soundAt) {
            soundAt = -1;
            if (told) {
                playing = ClientNotifications.playSound(species());
            }
        }
        int x = getX() + 1;
        int y = getY() + TITLE + 1;
        int w = width - 2;
        int h = height - TITLE - CAPTION - 2;
        g.drawString(font, getMessage(), getX(), getY() + 1, 0xFFFFD966);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFF707070);
        g.flush();
        g.enableScissor(x, y, x + w, y + h);
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        land(g, w, h);
        pokemon(g, x, y, w, h, now - startedAt, partialTick);
        if (told) {
            // Above the model.
            g.pose().translate(0F, 0F, 300F);
            notice(g, w, h, now - startedAt);
        }
        g.flush();
        g.pose().popPose();
        g.disableScissor();

        Component caption = Component.translatable(KEY + (told ? ".next" : ".off"));
        int line = getY() + height - CAPTION + 4;
        for (FormattedCharSequence part : font.split(caption, width).stream().limit(1).toList()) {
            g.drawString(font, part, getX(), line, told ? 0xFFA8A8A8 : 0xFFFF7165);
            line += 10;
        }
    }

    private void land(GuiGraphics g, int w, int h) {
        g.fillGradient(0, 0, w, h - GROUND, elsewhere ? 0xFF2A0707 : 0xFF6FA5F0, elsewhere ? 0xFF6E1F14 : 0xFFC5DDFA);
        TextureAtlasSprite top = block(elsewhere ? "block/crimson_nylium_side" : "block/grass_block_side");
        TextureAtlasSprite below = block(elsewhere ? "block/netherrack" : "block/dirt");
        for (int at = 0; at < w; at += 16) {
            g.blit(at, h - GROUND, 0, 16, 16, top);
            g.blit(at, h - GROUND + 16, 0, 16, 16, below);
            g.blit(at, h - GROUND + 32, 0, 16, 16, below);
        }
    }

    private static TextureAtlasSprite block(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(vanilla(path));
    }

    /** The model needs a world; without one, or without a model, a Poke Ball stands in. */
    private void pokemon(GuiGraphics g, int x, int y, int w, int h, long age, float partialTick) {
        float grown = Math.clamp(age / (float) APPEARS, 0.01F, 1F);
        // A little larger than life for a moment, as things that pop up are.
        float pop = grown < 1F ? grown * (1F + 0.35F * (1F - grown)) : 1F;
        float size = h * 0.42F;
        float centre = w * 0.74F;
        float feet = h - GROUND + 3F;
        Portrait portrait = Minecraft.getInstance().level == null ? null : portraits.computeIfAbsent(scene, key -> {
            Species species = PokemonSpecies.getByIdentifier(species());
            // One that Cobblemon has no model for yet would be a green doll.
            return species == null || !species.getImplemented() ? null : new Portrait(new RenderablePokemon(species,
                    key == Scene.SHINY ? Set.of("shiny") : Set.of(), ItemStack.EMPTY), new FloatingState());
        });
        g.pose().pushPose();
        g.pose().translate(centre, feet, 0F);
        g.pose().scale(pop, pop, 1F);
        if (portrait == null) {
            float scale = size / 24F;
            g.pose().scale(scale, scale, 1F);
            g.renderItem(ball, -8, -14);
        } else {
            float scale = 2.7F * size / 21F;
            g.flush();
            g.pose().translate(0F, -size, 0F);
            g.pose().scale(scale, scale, 1F);
            PokemonGuiUtilsKt.drawProfilePokemon(portrait.pokemon, g.pose(),
                    new Quaternionf().rotationXYZ((float) Math.toRadians(13), (float) Math.toRadians(35), 0), PoseType.PROFILE,
                    portrait.state, partialTick, 4.5F, ProfileTransformType.PROFILE, false, 1, 1, 1, 1, 0, 0, 15);
        }
        g.pose().popPose();
        g.flush();
    }

    private void notice(GuiGraphics g, int w, int h, long age) {
        Component name = Component.translatable("cobblemon.species." + species().getPath() + ".name");
        boolean coordinates = NotifierClientConfig.COORDINATES.get();
        boolean biome = NotifierClientConfig.BIOME.get();
        ResourceLocation where = vanilla(elsewhere ? "crimson_forest" : "meadow");
        ChatFormatting color;
        Component chat;
        ScreenText.Text screen;
        if (scene.kind == null) {
            WatchedSpawn spawn = new WatchedSpawn(species(), name, LEVEL, scene == Scene.SHINY, Vec3.ZERO, true,
                    Optional.of(PLACE), Optional.of(where));
            color = NotifierClientConfig.WATCH_COLOR.get().formatting();
            chat = Messages.watched(spawn, color, coordinates, biome);
            screen = ScreenText.text(spawn, color, coordinates, biome);
        } else {
            SpawnInfo info = new SpawnInfo(scene.kind, species(), name, LEVEL, false, PLACE, Optional.of(where),
                    vanilla(elsewhere ? "the_nether" : "overworld"), true, true, true, true);
            Messages.View view = NotifierClientConfig.view(info);
            color = NotifierClientConfig.nameColor(scene.kind);
            chat = Messages.build(info, view, elsewhere);
            screen = ScreenText.text(info, view, elsewhere);
        }
        // The cry of another dimension is not heard, so nothing glows for it.
        if (NotifierClientConfig.CRY_GLOW.get() && !elsewhere) {
            CryGlow.preview(g, w, h, age, color);
        }
        NotifierClientConfig.MessagePlace place = NotifierClientConfig.MESSAGE_PLACE.get();
        if (place.chat() && age >= APPEARS) {
            List<FormattedCharSequence> lines = font.split(chat, w - 8);
            int y = h - 3 - lines.size() * 9;
            g.fill(0, y, w, y + lines.size() * 9, 0x90000000);
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, 4, y + 1, 0xFFFFFFFF);
                y += 9;
            }
        }
        if (place.screen()) {
            ScreenText.preview(g, w, h, screen, age);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
