package io.github.zomotsu.ultimatenotifier;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;

/** The first page of the settings, one row for each file, in the look of {@link SettingsList}. Client only. */
public final class SettingsHub extends OptionsSubScreen {
    private final ConfigurationScreen plain;
    private final String modId;
    private final List<String> icons;
    private final SectionFactory section;
    private final BiFunction<Component, Component, SidePanel> panels;
    private final Map<ModConfig, RowsScreen> pages = new HashMap<>();
    private RestartType restart = RestartType.NONE;
    private SidePanel panel;
    private EditBox search;
    private String query = "";

    /** The screen of one file. */
    @FunctionalInterface
    public interface SectionFactory {
        RowsScreen open(Screen parent, ModConfig.Type type, ModConfig config, Component title);
    }

    /**
     * @param plain NeoForge's own first page: it asks to leave the world or the game when a change needs that
     * @param icons an item for each file, in the order of {@link ModConfig.Type}
     */
    public SettingsHub(ConfigurationScreen plain, Screen parent, String modId, List<String> icons, SectionFactory section,
                       BiFunction<Component, Component, SidePanel> panels) {
        super(parent, Minecraft.getInstance().options, Component.translatable(modId + ".configuration.title"));
        this.plain = plain;
        this.modId = modId;
        this.icons = icons;
        this.section = section;
        this.panels = panels;
    }

    void needs(RestartType type) {
        restart = restart.with(type);
    }

    private Component text(String key) {
        return Component.translatable(modId + ".configuration." + key);
    }

    @Override
    protected void addContents() {
        list = layout.addToContents(new SettingsList(minecraft, width, this));
        addOptions();
    }

    @Override
    protected void init() {
        super.init();
        search = addRenderableWidget(SidePanel.search(font, text("search"), typed -> {
            if (!typed.equals(query)) {
                query = typed;
                refresh();
                list.setScrollAmount(0);
            }
        }));
        search.setValue(query);
        panel = addRenderableWidget(panels.apply(title, text("panel")));
        repositionElements();
    }

    @Override
    protected void repositionElements() {
        super.repositionElements();
        if (panel != null) {
            panel.arrange(this, layout, (SettingsList) list, search, (visible, x, y, width, room) -> 0);
        }
    }

    /** Back from a page: its rows may have other values now. */
    @Override
    public void added() {
        super.added();
        if (list != null) {
            refresh();
        }
    }

    void refresh() {
        list.children().clear();
        addOptions();
    }

    @Override
    protected void addOptions() {
        SettingsList rows = (SettingsList) list;
        List<RowsScreen.Page> found = new ArrayList<>();
        boolean searching = !query.isBlank();
        int page = 0;
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig config : ModConfigs.getConfigSet(type)) {
                if (!config.getModId().equals(modId)) {
                    continue;
                }
                String name = "section." + config.getFileName().replaceAll("[^a-zA-Z0-9]+", ".").toLowerCase(Locale.ENGLISH);
                boolean open = canEdit(type, config);
                RowsScreen screen = !open ? null : pages.computeIfAbsent(config, file -> {
                    RowsScreen made = section.open(this, type, file, text(name + ".title"));
                    made.width = width;
                    made.height = height;
                    return made;
                });
                String icon = icons.get(page);
                boolean elsewhere = type == ModConfig.Type.COMMON && SettingsScreen.guest();
                Component hint = !open ? text("page.closed") : elsewhere
                        ? text("page.guest").copy().withStyle(ChatFormatting.GOLD) : text("page." + page);
                page++;
                if (searching) {
                    if (open) {
                        found.addAll(screen.everything(text(name)));
                    }
                } else if (open && screen.onlySections()) {
                    // A page of nothing but sections would only be one click more.
                    rows.heading(text(name));
                    screen.showSections(rows);
                } else {
                    Button button = Button.builder(text("open"), b -> minecraft.setScreen(screen)).build();
                    button.active = open;
                    rows.row(RowsScreen.item(icon), text(name), () -> hint,
                            Component.empty().append(text(name).copy().withStyle(ChatFormatting.BOLD)).append("\n\n").append(hint), button);
                }
            }
        }
        if (searching) {
            RowsScreen.show(rows, found, query, text("nothing"));
        }
    }

    @Override
    public boolean charTyped(char letter, int modifiers) {
        if (super.charTyped(letter, modifiers)) {
            return true;
        }
        if (search.visible && !search.isFocused() && Character.isLetter(letter)) {
            setFocused(search);
            return search.charTyped(letter, modifiers);
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && !query.isEmpty()) {
            search.setValue("");
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    /** The rules of NeoForge's own page: a server file belongs to the world, and other players may be in it. */
    private boolean canEdit(ModConfig.Type type, ModConfig config) {
        if (!((ModConfigSpec) config.getSpec()).isLoaded()) {
            return false;
        }
        return type != ModConfig.Type.SERVER || (minecraft.getCurrentServer() == null || minecraft.isSingleplayer())
                && !(minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer().isPublished());
    }

    @Override
    public void onClose() {
        pages.values().forEach(RowsScreen::finish);
        if (restart == RestartType.NONE) {
            super.onClose();
            return;
        }
        plain.init(minecraft, width, height);
        plain.needsRestart = restart;
        plain.onClose();
    }
}
