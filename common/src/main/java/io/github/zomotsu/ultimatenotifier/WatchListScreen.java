package io.github.zomotsu.ultimatenotifier;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** The player's own list: every Pokemon with a search on the left, the chosen ones on the right. Client only. */
final class WatchListScreen extends Screen {
    private static final String KEY = Notifier.MODID + ".watchList.";
    private static final String NAME_START = "cobblemon.species.";
    private static final String NAME_END = ".name";
    private static final int ROW = 22;
    private static final int TOP = 62;
    private static final int GAP = 12;

    /** @param id null for a typed name that is no Pokemon */
    private record Row(ResourceLocation id, String name, String english) {
    }

    private record Portrait(RenderablePokemon pokemon, FloatingState state) {
    }

    private final Screen parent;
    private final Consumer<List<String>> save;
    private final List<Row> all = new ArrayList<>();
    private final List<Row> mine = new ArrayList<>();
    private final Map<ResourceLocation, Portrait> portraits = new HashMap<>();
    private final ItemStack ball = RowsScreen.item("cobblemon:poke_ball");
    private List<Row> found = List.of();
    private EditBox field;
    private boolean changed;
    /** Scroll of the left and the right column, in rows. */
    private final int[] scroll = new int[2];
    private int dragging = -1;

    WatchListScreen(Screen parent, Component title, Collection<? extends String> value, Consumer<List<String>> save) {
        super(title);
        this.parent = parent;
        this.save = save;
        load(value);
    }

    private void load(Collection<? extends String> value) {
        boolean inWorld = PokemonSpecies.getSpecies().iterator().hasNext();
        if (inWorld) {
            for (Species species : PokemonSpecies.getImplemented()) {
                all.add(row(species));
            }
        } else {
            // The species come with a world. Before one is entered the language files know the names.
            english().forEach((path, name) -> all.add(new Row(ResourceLocation.fromNamespaceAndPath("cobblemon", path),
                    Language.getInstance().getOrDefault(NAME_START + path + NAME_END, name), name)));
        }
        all.sort(Comparator.comparing(row -> row.name.toLowerCase(Locale.ROOT)));
        Map<String, ResourceLocation> index;
        Map<ResourceLocation, Row> byId = new HashMap<>();
        all.forEach(row -> byId.put(row.id, row));
        if (inWorld) {
            index = WatchNames.index();
        } else {
            index = new HashMap<>();
            all.forEach(row -> index.putIfAbsent(WatchNames.plain(row.name), row.id));
            all.forEach(row -> index.put(WatchNames.plain(row.id.getPath()), row.id));
        }
        WatchNames.Result typed = WatchNames.resolve(value, index);
        for (ResourceLocation id : typed.species()) {
            Row known = byId.get(id);
            mine.add(known != null ? known : row(PokemonSpecies.getByIdentifier(id)));
        }
        typed.unknown().forEach(name -> mine.add(new Row(null, name, name)));
    }

    private static Row row(Species species) {
        return new Row(species.getResourceIdentifier(), species.getTranslatedName().getString(), species.getName());
    }

    /** Species id and English name, from Cobblemon's language file. */
    private static Map<String, String> english() {
        Map<String, String> names = new HashMap<>();
        var resources = net.minecraft.client.Minecraft.getInstance().getResourceManager();
        for (var resource : resources.getResourceStack(ResourceLocation.fromNamespaceAndPath("cobblemon", "lang/en_us.json"))) {
            try (var reader = resource.openAsReader()) {
                JsonObject lines = GsonHelper.parse(reader);
                for (String key : lines.keySet()) {
                    if (key.startsWith(NAME_START) && key.endsWith(NAME_END) && key.length() > NAME_START.length() + NAME_END.length()) {
                        String path = key.substring(NAME_START.length(), key.length() - NAME_END.length());
                        if (path.indexOf('.') < 0 && ResourceLocation.isValidPath(path)) {
                            names.put(path, lines.get(key).getAsString());
                        }
                    }
                }
            } catch (IOException | JsonParseException | UnsupportedOperationException e) {
                // A broken resource pack only costs its own names.
            }
        }
        return names;
    }

    /** The saved entries in the language of the game, for the line under the option. */
    static String shown(Collection<?> entries) {
        List<String> names = new ArrayList<>();
        for (Object entry : entries) {
            String key = NAME_START + WatchNames.plain(String.valueOf(entry)) + NAME_END;
            names.add(Language.getInstance().getOrDefault(key, String.valueOf(entry)));
        }
        return String.join(", ", names);
    }

    @Override
    protected void init() {
        String text = field == null ? "" : field.getValue();
        int fieldWidth = Math.min(220, width - 40);
        field = new EditBox(font, (width - fieldWidth) / 2, 24, fieldWidth, 18, Component.translatable(KEY + "search"));
        field.setMaxLength(40);
        field.setValue(text);
        field.setResponder(ignored -> search());
        addRenderableWidget(field);
        setInitialFocus(field);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds((width - 150) / 2, height - 26, 150, 20).build());
        search();
    }

    private void search() {
        String query = WatchNames.plain(field.getValue());
        scroll[0] = 0;
        if (query.isEmpty()) {
            found = all;
            return;
        }
        List<List<Row>> ranks = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (Row row : all) {
            int rank = Math.min(rank(query, row.name), Math.min(rank(query, row.english), rank(query, row.id.getPath())));
            if (rank < 3) {
                ranks.get(rank).add(row);
            }
        }
        found = ranks.stream().flatMap(List::stream).toList();
    }

    /** 0 the whole name, 1 its beginning, 2 a part of it, 3 no match. */
    private static int rank(String query, String name) {
        String plain = WatchNames.plain(name);
        return plain.equals(query) ? 0 : plain.startsWith(query) ? 1 : plain.contains(query) ? 2 : 3;
    }

    private void toggle(Row row) {
        boolean added = !mine.remove(row);
        if (added) {
            if (mine.size() >= WatchPayload.MAX_SPECIES) {
                return;
            }
            mine.addFirst(row);
            scroll[1] = 0;
        }
        changed = true;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), added ? 1.4F : 0.8F, 0.2F));
    }

    private List<Row> rows(int column) {
        return column == 0 ? found : mine;
    }

    private int columnWidth() {
        return Math.min(200, (width - 20 - GAP) / 2);
    }

    private int left(int column) {
        return column == 0 ? width / 2 - GAP / 2 - columnWidth() : width / 2 + GAP / 2;
    }

    private int visible() {
        return Math.max(1, (height - 34 - TOP) / ROW);
    }

    private int columnAt(double x, double y) {
        if (y < TOP || y >= TOP + visible() * ROW) {
            return -1;
        }
        for (int column = 0; column < 2; column++) {
            if (x >= left(column) && x < left(column) + columnWidth()) {
                return column;
            }
        }
        return -1;
    }

    private Row rowAt(double x, double y) {
        int column = columnAt(x, y);
        if (column < 0 || onBar(column, x)) {
            return null;
        }
        int index = scroll[column] + (int) (y - TOP) / ROW;
        return index < rows(column).size() ? rows(column).get(index) : null;
    }

    private boolean onBar(int column, double x) {
        return rows(column).size() > visible() && x >= left(column) + columnWidth() - 8;
    }

    private void scrollTo(int column, int row) {
        scroll[column] = Math.clamp(row, 0, Math.max(0, rows(column).size() - visible()));
    }

    private void drag(double y) {
        double part = (y - TOP) / (visible() * ROW);
        scrollTo(dragging, (int) Math.round(part * rows(dragging).size() - visible() / 2.0));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        int column = columnAt(x, y);
        if (button == 0 && column >= 0) {
            if (onBar(column, x)) {
                dragging = column;
                drag(y);
                return true;
            }
            Row row = rowAt(x, y);
            if (row != null) {
                toggle(row);
                scrollTo(1, scroll[1]);
            }
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dragging >= 0) {
            drag(y);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        dragging = -1;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int column = columnAt(x, y);
        if (column < 0) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        scrollTo(column, scroll[column] - (int) Math.signum(vertical) * 2);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && field.isFocused()) {
            if (!field.getValue().isBlank() && !found.isEmpty()) {
                if (!mine.contains(found.getFirst())) {
                    toggle(found.getFirst());
                }
                field.setValue("");
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        if (changed) {
            changed = false;
            save.accept(mine.stream().map(row -> row.id == null ? row.name : row.id.getPath()).toList());
        }
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 9, 0xFFFFFFFF);
        if (field.getValue().isEmpty()) {
            // The hint of a field hides while it has the focus, and this one starts with it.
            g.drawString(font, field.getMessage(), field.getX() + 12, field.getY() + 5, 0xFF808080);
        }
        Row hovered = dragging >= 0 ? null : rowAt(mouseX, mouseY);
        for (int column = 0; column < 2; column++) {
            int x = left(column);
            int w = columnWidth();
            List<Row> rows = rows(column);
            Component heading = column == 0 ? Component.translatable(KEY + "all") : Component.translatable(KEY + "mine", mine.size());
            g.drawString(font, heading, x + 2, TOP - 13, 0xFFFFD966);
            g.fill(x, TOP - 2, x + w, TOP + visible() * ROW + 2, 0x60000000);
            if (rows.isEmpty()) {
                g.drawWordWrap(font, Component.translatable(KEY + (column == 0 ? "none" : "empty")), x + 8, TOP + 8, w - 16, 0xFFA8A8A8);
                continue;
            }
            for (int i = 0; i < visible() && scroll[column] + i < rows.size(); i++) {
                Row row = rows.get(scroll[column] + i);
                draw(g, row, column, x + 2, TOP + i * ROW, w - (rows.size() > visible() ? 11 : 4), row == hovered && columnAt(mouseX, mouseY) == column);
            }
            if (rows.size() > visible()) {
                int track = visible() * ROW;
                int bar = Math.max(12, track * visible() / rows.size());
                int at = TOP + (track - bar) * scroll[column] / (rows.size() - visible());
                g.fill(x + w - 6, TOP, x + w - 2, TOP + track, 0x40FFFFFF);
                g.fill(x + w - 6, at, x + w - 2, at + bar, 0xFFC0C0C0);
            }
        }
    }

    private void draw(GuiGraphics g, Row row, int column, int x, int y, int w, boolean over) {
        if (over) {
            g.fill(x, y, x + w, y + ROW - 1, 0x30FFFFFF);
        }
        portrait(g, row, x + 1, y);
        boolean chosen = column == 1 || mine.contains(row);
        int room = w - 24 - 16;
        String name = row.name;
        if (font.width(name) > room) {
            name = font.plainSubstrByWidth(name, room - font.width("...")).stripTrailing() + "...";
        }
        boolean two = row.id == null || !row.english.equalsIgnoreCase(row.name);
        g.drawString(font, name, x + 24, y + (two ? 2 : 7), chosen && column == 0 ? 0xFFFFD966 : 0xFFFFFFFF);
        if (two) {
            // The English name under a translated one, so both can be recognised.
            String line = row.id == null ? Component.translatable(KEY + "unknown").getString() : row.english;
            g.drawString(font, font.plainSubstrByWidth(line, room), x + 24, y + 12, row.id == null ? 0xFFFF7165 : 0xFFA8A8A8);
        }
        mark(g, x + w - 12, y + 7, chosen, over || row.id == null);
    }

    /** Plus to add, a tick for a chosen one, a cross to take it off. */
    private static void mark(GuiGraphics g, int x, int y, boolean chosen, boolean over) {
        if (!chosen) {
            int color = over ? 0xFFFFFFFF : 0xFF7FD67F;
            g.fill(x + 3, y, x + 4, y + 7, color);
            g.fill(x, y + 3, x + 7, y + 4, color);
            return;
        }
        for (int i = 0; i < 7; i++) {
            if (over) {
                g.fill(x + i, y + i, x + i + 1, y + i + 1, 0xFFFF7165);
                g.fill(x + 6 - i, y + i, x + 7 - i, y + i + 1, 0xFFFF7165);
            } else {
                int row = y + (i < 3 ? 3 + i : 7 - i);
                g.fill(x + i, row, x + i + 1, row + 2, 0xFF7FD67F);
            }
        }
    }

    /** The model needs a world; before one is entered a Poke Ball stands in. */
    private void portrait(GuiGraphics g, Row row, int x, int y) {
        Portrait portrait = row.id == null || minecraft.level == null ? null : portraits.computeIfAbsent(row.id, id -> {
            Species species = PokemonSpecies.getByIdentifier(id);
            return species == null ? null : new Portrait(new RenderablePokemon(species, Set.of(), ItemStack.EMPTY), new FloatingState());
        });
        if (portrait == null) {
            g.renderItem(ball, x + 2, y + 2);
            return;
        }
        g.flush();
        g.enableScissor(x, y, x + 21, y + ROW - 1);
        g.pose().pushPose();
        g.pose().translate(x + 10.5F, y + 1, 0);
        g.pose().scale(2.7F, 2.7F, 1);
        PokemonGuiUtilsKt.drawProfilePokemon(portrait.pokemon, g.pose(),
                new Quaternionf().rotationXYZ((float) Math.toRadians(13), (float) Math.toRadians(35), 0), PoseType.PROFILE, portrait.state,
                0, 4.5F, ProfileTransformType.PROFILE, false, 1, 1, 1, 1, 0, 0, 15);
        g.pose().popPose();
        g.disableScissor();
    }
}
