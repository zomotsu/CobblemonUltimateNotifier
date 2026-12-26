package io.github.zomotsu.ultimatenotifier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;

import java.util.List;
import java.util.Locale;

/** The first page of the settings, one row for each file, in the look of {@link SettingsList}. Client only. */
public final class SettingsHub extends OptionsSubScreen {
    private final ConfigurationScreen plain;
    private final String modId;
    private final List<String> icons;
    private final SectionFactory section;
    private RestartType restart = RestartType.NONE;

    /** The screen of one file. */
    @FunctionalInterface
    public interface SectionFactory {
        Screen open(Screen parent, ModConfig.Type type, ModConfig config, Component title);
    }

    /**
     * @param plain NeoForge's own first page: it asks to leave the world or the game when a change needs that
     * @param icons an item for each file, in the order of {@link ModConfig.Type}
     */
    public SettingsHub(ConfigurationScreen plain, Screen parent, String modId, List<String> icons, SectionFactory section) {
        super(parent, Minecraft.getInstance().options, Component.translatable(modId + ".configuration.title"));
        this.plain = plain;
        this.modId = modId;
        this.icons = icons;
        this.section = section;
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
    protected void addOptions() {
        SettingsList rows = (SettingsList) list;
        int page = 0;
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig config : ModConfigs.getConfigSet(type)) {
                if (!config.getModId().equals(modId)) {
                    continue;
                }
                String name = "section." + config.getFileName().replaceAll("[^a-zA-Z0-9]+", ".").toLowerCase(Locale.ENGLISH);
                Button open = Button.builder(text("open"), b -> minecraft.setScreen(section.open(this, type, config, text(name + ".title")))).build();
                open.active = canEdit(type, config);
                Component hint = text(open.active ? "page." + page : "page.closed");
                rows.row(RowsScreen.item(icons.get(page++)), text(name), () -> hint, null, open);
            }
        }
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
        if (restart == RestartType.NONE) {
            super.onClose();
            return;
        }
        plain.init(minecraft, width, height);
        plain.needsRestart = restart;
        plain.onClose();
    }
}
