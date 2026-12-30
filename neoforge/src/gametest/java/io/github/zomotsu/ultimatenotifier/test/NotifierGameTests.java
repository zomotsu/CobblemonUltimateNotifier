package io.github.zomotsu.ultimatenotifier.test;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import java.util.Set;
import com.necro.raid.dens.common.data.raid.RaidBoss;
import com.necro.raid.dens.common.events.RaidBattleEndEvent;
import com.necro.raid.dens.common.events.RaidEvents;
import com.necro.raid.dens.common.events.RewardPokemonEvent;
import com.necro.raid.dens.common.registry.CustomRaidRegistries;
import net.minecraft.server.level.ServerPlayer;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import io.netty.buffer.Unpooled;
import io.github.zomotsu.ultimatenotifier.BiomeRares;
import io.github.zomotsu.ultimatenotifier.Cries;
import io.github.zomotsu.ultimatenotifier.GlowPayload;
import io.github.zomotsu.ultimatenotifier.Messages;
import io.github.zomotsu.ultimatenotifier.NameColor;
import io.github.zomotsu.ultimatenotifier.NotifierClientConfig;
import io.github.zomotsu.ultimatenotifier.NotifierConfig;
import io.github.zomotsu.ultimatenotifier.OldHostSettings;
import io.github.zomotsu.ultimatenotifier.NotifierNetwork;
import io.github.zomotsu.ultimatenotifier.NotifySound;
import io.github.zomotsu.ultimatenotifier.SpawnInfo;
import io.github.zomotsu.ultimatenotifier.SpawnWatcher;
import io.github.zomotsu.ultimatenotifier.WatchNames;
import io.github.zomotsu.ultimatenotifier.WatchPayload;
import io.github.zomotsu.ultimatenotifier.WatchedSpawn;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

@GameTestHolder("cobblemon_ultimate_notifier_test")
@PrefixGameTestTemplate(false)
public final class NotifierGameTests {
    private static final List<SpawnWatcher.Announcement> SEEN = new CopyOnWriteArrayList<>();

    /** Every option has a short name (the config screen cuts longer ones) and a description in both languages. */
    @GameTest(template = "empty")
    public static void settingsAreReadable(GameTestHelper helper) throws java.io.IOException {
        var specs = List.of(NotifierConfig.SPEC.getSpec(), NotifierClientConfig.SPEC.getSpec());
        for (String lang : List.of("en_us", "ru_ru")) {
            var texts = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(net.neoforged.fml.ModList.get()
                    .getModFileById("cobblemon_ultimate_notifier").getFile()
                    .findResource("assets", "cobblemon_ultimate_notifier", "lang", lang + ".json"))).getAsJsonObject();
            for (var spec : specs) {
                readable(helper, texts, spec, lang);
            }
            // The line under a name has room for about 40 letters.
            texts.entrySet().stream().filter(e -> e.getKey().contains(".configuration.") && e.getKey().contains(".hint"))
                    .forEach(e -> helper.assertTrue(e.getValue().getAsString().length() <= 40, lang + ": too long: " + e.getValue()));
        }
        helper.succeed();
    }

    private static void readable(GameTestHelper helper, com.google.gson.JsonObject texts,
                                 com.electronwill.nightconfig.core.UnmodifiableConfig spec, String lang) {
        for (var entry : spec.entrySet()) {
            String key = "cobblemon_ultimate_notifier.configuration." + entry.getKey();
            helper.assertTrue(texts.has(key) && texts.has(key + ".tooltip"), lang + ": no text for " + entry.getKey());
            helper.assertTrue(texts.get(key).getAsString().length() <= 25, lang + ": too long: " + texts.get(key));
            if (entry.getRawValue() instanceof com.electronwill.nightconfig.core.UnmodifiableConfig section) {
                readable(helper, texts, section, lang);
            }
        }
    }

    private static void spawn(GameTestHelper helper, String properties) {
        PokemonEntity entity = PokemonProperties.Companion.parse(properties).createEntity(helper.getLevel());
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        entity.setNoAi(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(entity), "could not spawn " + properties);
    }

    private static void alerts(NotifierConfig.Alert alert) {
        for (var group : List.of(NotifierConfig.LEGENDARY, NotifierConfig.MYTHICAL, NotifierConfig.ULTRA_BEAST, NotifierConfig.PARADOX)) {
            group.set(alert);
        }
    }

    private static List<String> converted(String toml) {
        var config = new com.electronwill.nightconfig.toml.TomlParser().parse(toml);
        if (!OldHostSettings.convert(config)) {
            return List.of();
        }
        return java.util.stream.Stream.of("legendary", "mythical", "ultraBeast", "paradox").map(g -> config.<String>get(g + "Alert")).toList();
    }

    /** The settings of 1.12 and older keep their meaning in the one choice for each group. */
    @GameTest(template = "empty")
    public static void oldHostSettingsAreKept(GameTestHelper helper) throws java.io.IOException {
        Map<String, List<String>> cases = new java.util.LinkedHashMap<>();
        cases.put("enabled = true", List.of("CRY", "CRY", "CRY", "CRY"));
        // A pack with named messages about two groups and the other two off.
        String pack = "ultraBeast = false\nparadox = false\nmythicalAsLegendary = true\nshowCoordinates = true\n[spawnAlert]\nshowChatMessage = false\nshowPokemonName = true\n"
                + "legendaryChat = \"NAMED\"\nmythicalChat = \"NAMED\"\nultraBeastChat = \"OFF\"\nparadoxChat = \"OFF\"\ncryRadius = 99";
        cases.put(pack, List.of("CRY_NAME", "CRY_NAME", "OFF", "OFF"));
        cases.put("[spawnAlert]\nshowChatMessage = true", List.of("CRY_HINT", "CRY_HINT", "CRY_HINT", "CRY_HINT"));
        cases.put("[spawnAlert]\nshowChatMessage = true\nshowPokemonName = true\nplayPokemonCry = false\nparadoxChat = \"off\"", List.of("NAME", "NAME", "NAME", "OFF"));
        cases.put("[spawnAlert]\nlegendaryCry = false\nmythicalChat = \"HIDDEN\"\nultraBeastChat = \"NAMED\"\nultraBeastCry = false", List.of("OFF", "CRY_HINT", "NAME", "CRY"));
        cases.put("mythicalAsLegendary = true\n[spawnAlert]\nlegendaryChat = \"NAMED\"\nmythicalChat = \"OFF\"", List.of("CRY_NAME", "CRY_NAME", "CRY", "CRY"));
        cases.put("legendaryAlert = \"OFF\"\n[spawnAlert]\nshowChatMessage = true", List.of());
        cases.put("", List.of());
        cases.forEach((toml, expected) -> helper.assertTrue(converted(toml).equals(expected), toml + " became " + converted(toml)));

        // The file of a modpack's defaults, then a second start, then a broken file.
        var folder = java.nio.file.Files.createTempDirectory("notifier");
        var configs = folder.resolve("config");
        var defaults = java.nio.file.Files.createDirectories(folder.resolve("defaultconfigs"));
        var file = configs.resolve("cobblemon_ultimate_notifier-common.toml");
        java.nio.file.Files.writeString(defaults.resolve(file.getFileName()), pack);
        OldHostSettings.convert(configs, defaults);
        var written = new com.electronwill.nightconfig.toml.TomlParser().parse(java.nio.file.Files.readString(file));
        helper.assertTrue("CRY_NAME".equals(written.get("legendaryAlert")) && "OFF".equals(written.get("paradoxAlert"))
                && written.getInt("spawnAlert.cryRadius") == 99, "file became " + written);
        written.set("paradoxAlert", "NAME");
        String chosen = new com.electronwill.nightconfig.toml.TomlWriter().writeToString(written);
        java.nio.file.Files.writeString(file, chosen);
        OldHostSettings.convert(configs, defaults);
        helper.assertTrue(java.nio.file.Files.readString(file).equals(chosen), "a new file was converted again");
        java.nio.file.Files.writeString(file, "legendary = = no");
        OldHostSettings.convert(configs, defaults);
        helper.assertTrue(java.nio.file.Files.readString(file).equals("legendary = = no"), "a broken file was changed");
        helper.succeed();
    }

    private static List<String> seen() {
        return SEEN.stream().map(a -> a.species() + ":" + a.kind()).sorted().toList();
    }

    /** Checks the colour of the Pokemon name and that the rest of the headline keeps its own colour. */
    private static void assertColors(GameTestHelper helper, SpawnWatcher.Announcement announcement,
                                     ChatFormatting name, ChatFormatting headline) {
        Component message = announcement.message();
        Component shown = (Component) ((TranslatableContents) message.getContents()).getArgs()[0];
        helper.assertTrue(TextColor.fromLegacyFormat(name).equals(shown.getStyle().getColor()),
                announcement.species() + " name colour is " + shown.getStyle().getColor());
        helper.assertTrue(TextColor.fromLegacyFormat(headline).equals(message.getStyle().getColor()),
                announcement.species() + " headline colour is " + message.getStyle().getColor());
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void announcesOnlyWildLegendaryAndMythical(GameTestHelper helper) {
        SpawnWatcher.listener = announcement -> {
            SEEN.add(announcement);
            System.out.println("[notifier-test] message: " + announcement.message().getString().replace("\n", " | "));
        };
        // The colour checks need the named headline; the 1.7.0 default hides the species.
        alerts(NotifierConfig.Alert.CRY_NAME);
        helper.runAtTickTime(1, () -> {
            for (String species : List.of("koraidon", "jirachi", "mew", "pikachu", "nihilego", "walkingwake",
                    "ditto")) {
                spawn(helper, species + " level=50");
            }
            spawn(helper, "ditto level=60 alpha=true");
            spawn(helper, "mewtwo level=50 uncatchable=true");
        });
        helper.runAtTickTime(30, () -> {
            List<String> expected = List.of("jirachi:MYTHICAL", "koraidon:LEGENDARY",
                    "mew:MYTHICAL", "nihilego:ULTRA_BEAST", "walkingwake:LEGENDARY");
            helper.assertTrue(seen().equals(expected), "default settings announced " + seen());
            Map<SpawnWatcher.Kind, ChatFormatting[]> colors = Map.of(
                    SpawnWatcher.Kind.LEGENDARY, new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.GOLD},
                    SpawnWatcher.Kind.MYTHICAL,
                    new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.LIGHT_PURPLE},
                    SpawnWatcher.Kind.ULTRA_BEAST, new ChatFormatting[]{ChatFormatting.AQUA, ChatFormatting.DARK_AQUA},
                    SpawnWatcher.Kind.PARADOX, new ChatFormatting[]{ChatFormatting.GREEN, ChatFormatting.DARK_GREEN});
            for (SpawnWatcher.Announcement announcement : SEEN) {
                String cry = "cobblemon:pokemon." + announcement.species() + ".cry";
                helper.assertTrue(cry.equals(String.valueOf(announcement.sound())),
                        announcement.species() + " played " + announcement.sound());
                ChatFormatting[] color = colors.get(announcement.kind());
                assertColors(helper, announcement, color[0], color[1]);
            }
            NotifierConfig.LEGENDARY_NAME_COLOR.set(NameColor.AQUA);
            NotifierConfig.MYTHICAL_NAME_COLOR.set(NameColor.GREEN);
            SEEN.clear();
            NotifierConfig.MYTHICAL.set(NotifierConfig.Alert.OFF);
            spawn(helper, "jirachi level=50");
            spawn(helper, "mew level=50");
        });
        helper.runAtTickTime(60, () -> {
            List<String> expected = List.of("mew:LEGENDARY");
            helper.assertTrue(seen().equals(expected), "mythical off announced " + seen());
            assertColors(helper, SEEN.get(0), ChatFormatting.AQUA, ChatFormatting.GOLD);
            SEEN.clear();
            NotifierConfig.MYTHICAL.set(NotifierConfig.Alert.CRY_NAME);
            NotifierConfig.MYTHICAL_AS_LEGENDARY.set(true);
            spawn(helper, "jirachi level=50");
        });
        helper.runAtTickTime(90, () -> {
            List<String> expected = List.of("jirachi:LEGENDARY");
            helper.assertTrue(seen().equals(expected), "relabel announced " + seen());
            SEEN.clear();
            NotifierConfig.MYTHICAL_AS_LEGENDARY.set(false);
            NotifierConfig.ENABLED.set(false);
            spawn(helper, "koraidon level=50");
        });
        helper.runAtTickTime(120, () -> {
            helper.assertTrue(SEEN.isEmpty(), "disabled mod announced " + seen());
            NotifierConfig.ENABLED.set(true);
            spawn(helper, "jirachi level=50");
        });
        helper.runAtTickTime(150, () -> {
            helper.assertTrue(seen().equals(List.of("jirachi:MYTHICAL")), "colour check announced " + seen());
            assertColors(helper, SEEN.get(0), ChatFormatting.GREEN, ChatFormatting.LIGHT_PURPLE);
            for (NameColor choice : NameColor.values()) {
                helper.assertTrue(!choice.getTranslatedName().getString().isBlank(), "no name for " + choice);
            }
            NotifierConfig.LEGENDARY_NAME_COLOR.set(NameColor.GOLD);
            NotifierConfig.MYTHICAL_NAME_COLOR.set(NameColor.LIGHT_PURPLE);
            alerts(NotifierConfig.Alert.CRY);
            SEEN.clear();
            helper.succeed();
        });
    }

    /**
     * Every legendary, mythical, Ultra Beast and Paradox species is announced, has a translated name
     * and plays its own cry, not the fallback chime.
     */
    @GameTest(template = "empty")
    public static void everySpecialSpeciesHasNameAndCry(GameTestHelper helper) {
        Map<SpawnWatcher.Kind, List<String>> found = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        String fallback = NotifySound.POKEMON_CRY.soundFor("not_a_species").toString();
        for (Species species : PokemonSpecies.getSpecies()) {
            Set<String> labels = species.getLabels();
            if (!(labels.contains("legendary") || labels.contains("mythical") || labels.contains("ultra_beast")
                    || labels.contains("paradox"))) {
                continue;
            }
            String id = species.getResourceIdentifier().getPath();
            Pokemon pokemon = species.create(50);
            Optional<SpawnWatcher.Kind> kind = SpawnWatcher.classify(pokemon);
            if (kind.isEmpty()) {
                problems.add(id + ": not announced");
                continue;
            }
            found.computeIfAbsent(kind.get(), k -> new ArrayList<>()).add(id);
            String cry = NotifySound.POKEMON_CRY.soundFor(id).toString();
            if (cry.equals(fallback)) {
                problems.add(id + ": no cry");
            }
            String key = "cobblemon.species." + id + ".name";
            String name = species.getTranslatedName().getString();
            if (name.isBlank() || name.equals(key)) {
                problems.add(id + ": no name");
            }
        }
        found.forEach((kind, ids) -> System.out.println("[notifier-test] " + kind + " " + ids.size() + ": " + ids));
        helper.assertTrue(problems.isEmpty(), "problems: " + problems);
        int legendary = found.getOrDefault(SpawnWatcher.Kind.LEGENDARY, List.of()).size();
        int mythical = found.getOrDefault(SpawnWatcher.Kind.MYTHICAL, List.of()).size();
        helper.assertTrue(legendary + mythical == 100, "legendary + mythical = " + (legendary + mythical));
        helper.assertTrue(found.getOrDefault(SpawnWatcher.Kind.ULTRA_BEAST, List.of()).size() == 11,
                "ultra beasts: " + found.get(SpawnWatcher.Kind.ULTRA_BEAST));
        helper.assertTrue(found.getOrDefault(SpawnWatcher.Kind.PARADOX, List.of()).size() == 14,
                "paradox: " + found.get(SpawnWatcher.Kind.PARADOX));
        for (String ruin : List.of("chiyu", "chienpao", "tinglu", "wochien")) {
            String cry = NotifySound.POKEMON_CRY.soundFor(ruin).toString();
            helper.assertTrue(cry.contains("pokemon.") && cry.contains("-"), ruin + " cry resolved to " + cry);
        }
        helper.succeed();
    }

    private static List<String> rares(BiomeRares rares, String biome, boolean everywhere) {
        return rares.biomes().getOrDefault(ResourceLocation.withDefaultNamespace(biome), List.of()).stream()
                .filter(entry -> entry.everywhere() == everywhere)
                .filter(entry -> entry.kind() == SpawnWatcher.Kind.LEGENDARY
                        || entry.kind() == SpawnWatcher.Kind.MYTHICAL)
                .map(entry -> entry.species().getPath()).sorted().toList();
    }

    /** Rare Pokemon of biomes from the live spawn pool, and the payload that carries them. Needs ATM spawns in run. */
    @GameTest(template = "empty")
    public static void biomeRaresFollowTheSpawnPool(GameTestHelper helper) {
        BiomeRares rares = BiomeRares.collect(helper.getLevel().registryAccess());
        for (Map.Entry<ResourceLocation, List<BiomeRares.Entry>> biome : rares.biomes().entrySet()) {
            System.out.println("[notifier-rares] " + biome.getKey() + " own=" + rares(rares, biome.getKey().getPath(), false)
                    + " everywhere=" + rares(rares, biome.getKey().getPath(), true));
        }
        helper.assertTrue(rares(rares, "deep_dark", false).equals(
                List.of("cosmog", "darkrai", "marshadow", "regidrago")), "deep dark: " + rares(rares, "deep_dark", false));
        helper.assertTrue(rares(rares, "swamp", false).equals(
                List.of("enamorus", "keldeo", "pecharunt", "wochien")), "swamp: " + rares(rares, "swamp", false));
        helper.assertTrue(rares(rares, "basalt_deltas", false).equals(List.of("chiyu", "reshiram")),
                "basalt: " + rares(rares, "basalt_deltas", false));
        helper.assertTrue(rares(rares, "taiga", false).isEmpty(), "taiga: " + rares(rares, "taiga", false));
        helper.assertTrue(rares(rares, "crimson_forest", false).isEmpty(), "crimson forest is not empty");
        helper.assertTrue(rares(rares, "taiga", true).containsAll(List.of("raikou", "entei", "latios", "arceus")),
                "everywhere: " + rares(rares, "taiga", true));
        // Articuno has a spawn of its own in the cold and a common one elsewhere.
        helper.assertTrue(rares(rares, "snowy_plains", false).contains("articuno")
                && rares(rares, "plains", true).contains("articuno"), "articuno is in the wrong group");

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        BiomeRares.STREAM_CODEC.encode(buf, rares);
        System.out.println("[notifier-rares] payload bytes " + buf.writerIndex());
        BiomeRares back = BiomeRares.STREAM_CODEC.decode(buf);
        helper.assertTrue(buf.readableBytes() == 0 && back.biomes().keySet().equals(rares.biomes().keySet()),
                "payload lost biomes");
        rares.biomes().forEach((biome, entries) -> helper.assertTrue(entries.equals(back.biomes().get(biome)),
                "payload changed " + biome));
        helper.succeed();
    }

    /** The Ultra Beast and Paradox switches. No Ditto is announced, not even an alpha. */
    @GameTest(template = "empty")
    public static void dittoAndRareSwitches(GameTestHelper helper) {
        Pokemon ditto = PokemonProperties.Companion.parse("ditto level=20").create();
        Pokemon alpha = PokemonProperties.Companion.parse("ditto level=60 alpha=true").create();
        Pokemon beast = PokemonProperties.Companion.parse("nihilego level=50").create();
        Pokemon paradox = PokemonProperties.Companion.parse("greattusk level=50").create();
        helper.assertTrue(alpha.isAlpha() && !ditto.isAlpha(), "alpha property not applied");
        try {
            helper.assertTrue(SpawnWatcher.classify(ditto).isEmpty(), "plain ditto announced");
            helper.assertTrue(SpawnWatcher.classify(alpha).isEmpty(), "alpha ditto announced");
            NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.OFF);
            NotifierConfig.PARADOX.set(NotifierConfig.Alert.OFF);
            helper.assertTrue(SpawnWatcher.classify(beast).isEmpty(), "ultra beast announced while off");
            helper.assertTrue(SpawnWatcher.classify(paradox).isEmpty(), "paradox announced while off");
            NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.CRY);
            NotifierConfig.PARADOX.set(NotifierConfig.Alert.CRY);
            helper.assertTrue(SpawnWatcher.classify(paradox).equals(Optional.of(SpawnWatcher.Kind.PARADOX)),
                    "paradox: " + SpawnWatcher.classify(paradox));
        } finally {
            NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.CRY);
            NotifierConfig.PARADOX.set(NotifierConfig.Alert.CRY);
        }
        helper.succeed();
    }

    /** The sound choice: a species cry when Cobblemon has one, the shiny chime otherwise. */
    @GameTest(template = "empty")
    public static void soundChoiceResolvesCries(GameTestHelper helper) {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("jirachi", "cobblemon:pokemon.jirachi.cry");
        expected.put("mewtwo", "cobblemon:pokemon.mewtwo.cry");
        expected.put("koraidon", "cobblemon:pokemon.koraidon.cry");
        expected.put("not_a_species", "cobblemon:particle.wild_shiny_chime");
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            String got = NotifySound.POKEMON_CRY.soundFor(entry.getKey()).toString();
            helper.assertTrue(got.equals(entry.getValue()), entry.getKey() + " cry resolved to " + got);
        }
        helper.assertTrue(NotifySound.BELL.soundFor("jirachi").toString().equals("minecraft:block.bell.use"),
                "bell does not depend on the species");
        helper.assertTrue(NotifySound.CHALLENGE.soundFor("jirachi").toString()
                .equals("minecraft:ui.toast.challenge_complete"), "challenge sound changed");
        for (NotifySound choice : NotifySound.values()) {
            String name = choice.getTranslatedName().getString();
            System.out.println("[notifier-test] sound " + choice + " = " + name + " -> " + choice.soundFor("jirachi"));
            helper.assertTrue(!name.isBlank(), "no name for " + choice);
        }
        helper.assertTrue(NotifierConfig.SOUND_TYPE.get() == NotifySound.POKEMON_CRY, "default is not the cry");
        helper.assertTrue(NotifierConfig.SOUND_VOLUME.get() == 70, "default volume changed");
        helper.succeed();
    }

    /** Quest marks: caught legendaries and won boss raids, counted separately for every player. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void questMarksAreGrantedPerPlayer(GameTestHelper helper) {
        ServerPlayer first = testPlayer(helper, "TesterOne");
        ServerPlayer second = testPlayer(helper, "TesterTwo");

        capture(helper, first, "pikachu");
        helper.assertTrue(!has(first, "caught/legendary_1"), "pikachu counted as legendary");
        capture(helper, first, "koraidon");
        capture(helper, first, "koraidon");
        helper.assertTrue(has(first, "caught/legendary_1"), "first legendary not recorded");
        capture(helper, first, "miraidon");
        helper.assertTrue(!has(first, "caught/legendary_3"), "the same species was counted twice");
        // A raid reward counts too.
        RaidEvents.REWARD_POKEMON.postWithResult(new RewardPokemonEvent(first, pokemon("zekrom")));
        helper.assertTrue(has(first, "caught/legendary_3"), "third legendary not recorded");
        helper.assertTrue(!has(first, "caught/mythical_1"), "legendary counted as mythical");
        capture(helper, first, "jirachi");
        helper.assertTrue(has(first, "caught/mythical_1"), "mythical not recorded");
        helper.assertTrue(!has(second, "caught/legendary_1"), "marks leaked to another player");

        // Raid bosses are loaded on demand, so ask for them and check a little later.
        Map<String, CompletableFuture<Optional<RaidBoss>>> bosses = new LinkedHashMap<>();
        for (String name : List.of("ender_dragon", "elder_guardian", "warden", "wither")) {
            bosses.put(name, CustomRaidRegistries.RAID_REGISTRY.requestRaidBoss(
                    ResourceLocation.parse("cobblemon_vanilla_bosses:raid_" + name)));
        }
        helper.runAtTickTime(60, () -> {
            RaidBoss wither = loaded(helper, bosses.get("wither"), "wither");
            RaidEvents.RAID_BATTLE_END.emit(new RaidBattleEndEvent(first, wither, pokemon("pikachu"), false, 0F, false));
            helper.assertTrue(!has(first, "boss/wither"), "a lost raid was recorded as a win");
            RaidEvents.RAID_BATTLE_END.emit(new RaidBattleEndEvent(second, wither, pokemon("pikachu"), false, 0F, true));
            helper.assertTrue(has(second, "boss/wither"), "raid win not recorded");
            helper.assertTrue(!has(first, "boss/wither") && !has(second, "boss/warden"), "wrong player or boss");
            for (String name : bosses.keySet()) {
                RaidBoss boss = loaded(helper, bosses.get(name), name);
                RaidEvents.RAID_BATTLE_END.emit(new RaidBattleEndEvent(first, boss, pokemon("pikachu"), false, 0F, true));
                helper.assertTrue(has(first, "boss/" + name), "win over " + name + " not recorded");
            }
            System.out.println("[notifier-test] quest marks verified");
            helper.succeed();
        });
    }

    private static RaidBoss loaded(GameTestHelper helper, CompletableFuture<Optional<RaidBoss>> future, String name) {
        Optional<RaidBoss> boss = future.getNow(Optional.empty());
        helper.assertTrue(boss.isPresent(), "raid boss is not loaded: " + name);
        return boss.get();
    }

    /** A real server player whose outgoing packets are dropped, because there is no client. */
    private static ServerPlayer testPlayer(GameTestHelper helper, String name) {
        var server = helper.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, cookie) {
            @Override
            public void send(Packet<?> packet) {
            }

            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
            }
        };
        return player;
    }

    private static Pokemon pokemon(String species) {
        return PokemonProperties.Companion.parse(species + " level=50").create();
    }

    private static void capture(GameTestHelper helper, ServerPlayer player, String species) {
        EmptyPokeBallEntity ball = new EmptyPokeBallEntity(helper.getLevel());
        CobblemonEvents.POKEMON_CAPTURED.emit(new PokemonCapturedEvent(pokemon(species), player, ball));
    }

    private static boolean has(ServerPlayer player, String mark) {
        var advancement = player.server.getAdvancements().get(
                ResourceLocation.parse("cobblemon_ultimate_notifier:" + mark));
        if (advancement == null) {
            throw new IllegalStateException("missing advancement " + mark);
        }
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static SpawnInfo sampleInfo(GameTestHelper helper, boolean withBiome) {
        Species jirachi = PokemonSpecies.getByName("jirachi");
        return new SpawnInfo(SpawnWatcher.Kind.MYTHICAL, jirachi.getResourceIdentifier(), jirachi.getTranslatedName(),
                42, true, new BlockPos(10, -20, 300),
                withBiome ? Optional.of(ResourceLocation.parse("minecraft:plains")) : Optional.empty(),
                ResourceLocation.parse("minecraft:the_nether"), true, true, true, true);
    }

    /** The spawn payload reaches a client unchanged, with and without a biome. */
    @GameTest(template = "empty")
    public static void spawnPayloadRoundTrip(GameTestHelper helper) {
        for (boolean withBiome : List.of(true, false)) {
            SpawnInfo info = sampleInfo(helper, withBiome);
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                    helper.getLevel().registryAccess());
            SpawnInfo.STREAM_CODEC.encode(buf, info);
            SpawnInfo back = SpawnInfo.STREAM_CODEC.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0, "bytes left after decoding: " + buf.readableBytes());
            helper.assertTrue(back.equals(info), "payload changed: " + info + " -> " + back);
        }
        helper.succeed();
    }

    /** The glow reaches a client unchanged, points to the side of the Pokemon and fades in and out. */
    @GameTest(template = "empty")
    public static void glowPointsToThePokemon(GameTestHelper helper) {
        GlowPayload glow = new GlowPayload(SpawnWatcher.Kind.MYTHICAL, new Vec3(1.5, -20, 300), true, true);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        GlowPayload.STREAM_CODEC.encode(buf, glow);
        helper.assertTrue(GlowPayload.STREAM_CODEC.decode(buf).equals(glow) && buf.readableBytes() == 0, "payload changed");

        // Yaw 0 looks south (+z), so west (-x) is on the right; yaw 90 looks west.
        Vec3 viewer = new Vec3(10, 64, 10);
        float[][] cases = {{0, 0, 50, 0}, {0, -50, 0, 90}, {0, 0, -50, 180}, {0, 50, 0, 270}, {90, -50, 0, 0},
                {-630, -50, 0, 0}, {90, 0, -50, 90}};
        for (float[] c : cases) {
            float bearing = GlowPayload.bearing(viewer, c[0], viewer.add(c[1], 7, c[2]));
            helper.assertTrue(Math.abs(net.minecraft.util.Mth.degreesDifference(bearing, c[3])) < 0.01F,
                    "yaw " + c[0] + ", towards " + c[1] + " " + c[2] + ": " + bearing + ", expected " + c[3]);
        }
        helper.assertTrue(GlowPayload.spread(0) > 0.99F && GlowPayload.spread(360) > 0.99F
                && GlowPayload.spread(90) < 0.1F && GlowPayload.spread(180) < 0.01F, "the glow is not on one side");
        helper.assertTrue(GlowPayload.brightness(0) == 0F && GlowPayload.brightness(GlowPayload.MILLIS) == 0F
                && GlowPayload.brightness(630) > 0.99F, "brightness over time");
        helper.succeed();
    }

    /** A player's own list: names in any spelling, only what was asked for, and never what the host decides about. */
    // Own batch: it changes global settings and hooks.
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ownList")
    public static void ownListTellsOnlyWhatWasAsked(GameTestHelper helper) {
        var index = WatchNames.index();
        var typed = WatchNames.resolve(List.of("Eevee, mr mime", "cobblemon:DITTO", " ", "Nidoran♀", "pikachoo", "Mewtwo"), index);
        Set<ResourceLocation> expected = java.util.stream.Stream.of("eevee", "mrmime", "ditto", "nidoranf", "mewtwo")
                .map(id -> ResourceLocation.fromNamespaceAndPath("cobblemon", id)).collect(java.util.stream.Collectors.toSet());
        helper.assertTrue(typed.species().equals(expected) && typed.unknown().equals(List.of("pikachoo")), "typed names: " + typed);
        for (Species species : PokemonSpecies.getSpecies()) {
            ResourceLocation id = species.getResourceIdentifier();
            helper.assertTrue(WatchNames.resolve(List.of(id.getPath()), index).species().equals(Set.of(id)), "cannot type " + id);
        }

        ServerPlayer player = testPlayer(helper, "ListTester");
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(at.getX(), at.getY(), at.getZ());
        helper.getLevel().addNewPlayer(player);
        List<WatchedSpawn> told = new CopyOnWriteArrayList<>();
        SpawnWatcher.watchedListener = (target, spawn) -> {
            if (target == player) {
                told.add(spawn);
            }
        };
        SpawnWatcher.onWatchList(player, roundTrip(helper, WatchPayload.STREAM_CODEC, new WatchPayload(false, typed.species())));
        helper.runAtTickTime(1, () -> {
            spawn(helper, "eevee level=12 shiny=false");
            spawn(helper, "pikachu level=12 shiny=true");
            spawn(helper, "mewtwo level=50");
            spawn(helper, "ditto level=9 uncatchable=true");
        });
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(told.size() == 1 && told.get(0).species().getPath().equals("eevee")
                    && told.get(0).level() == 12 && !told.get(0).shiny(), "list only: " + told);
            helper.assertTrue(told.get(0).pos().isEmpty() && told.get(0).biome().isEmpty(), "hidden place was sent: " + told);
            helper.assertTrue(roundTrip(helper, WatchedSpawn.STREAM_CODEC, told.get(0)).toString().equals(told.get(0).toString()),
                    "payload changed");
            told.clear();
            SpawnWatcher.onWatchList(player, new WatchPayload(true, Set.of()));
            spawn(helper, "eevee level=12 shiny=false");
            spawn(helper, "pikachu level=13 shiny=true");
            spawn(helper, "mewtwo level=50 shiny=true");
        });
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(told.size() == 1 && told.get(0).species().getPath().equals("pikachu") && told.get(0).shiny(),
                    "shiny only: " + told);
            Component message = Messages.watched(told.get(0), ChatFormatting.YELLOW, true, true);
            helper.assertTrue(keys(message).contains("cobblemon_ultimate_notifier.spawn.shiny")
                    && !message.getString().contains("\n"), "message: " + message.getString());
            told.clear();
            NotifierConfig.PERSONAL_LISTS.set(false);
            spawn(helper, "pikachu level=13 shiny=true");
        });
        helper.runAtTickTime(60, () -> {
            helper.assertTrue(told.isEmpty(), "told although the host said no: " + told);
            NotifierConfig.PERSONAL_LISTS.set(true);
            NotifierConfig.LEGENDARY.set(NotifierConfig.Alert.OFF);
            SpawnWatcher.onWatchList(player, new WatchPayload(false, typed.species()));
            spawn(helper, "mewtwo level=50");
            player.moveTo(at.getX() + 300, at.getY(), at.getZ());
            spawn(helper, "eevee level=12");
        });
        helper.runAtTickTime(80, () -> {
            try {
                helper.assertTrue(told.isEmpty(), "a switched-off group or a far Pokemon was told: " + told);
                helper.assertTrue(!NotifierClientConfig.WATCH_SHINY.getDefault() && NotifierClientConfig.WATCH_SPECIES.getDefault().isEmpty()
                        && NotifierClientConfig.MESSAGE_PLACE.getDefault() == NotifierClientConfig.MessagePlace.CHAT, "defaults");
            } finally {
                NotifierConfig.LEGENDARY.set(NotifierConfig.Alert.CRY);
                SpawnWatcher.onWatchList(player, WatchPayload.NOTHING);
                SpawnWatcher.watchedListener = (target, spawn) -> { };
                SEEN.clear();
                helper.getLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
            helper.succeed();
        });
    }

    private static <T> T roundTrip(GameTestHelper helper, net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        codec.encode(buf, value);
        T back = codec.decode(buf);
        helper.assertTrue(buf.readableBytes() == 0, "bytes left: " + buf.readableBytes());
        return back;
    }

    /** A client builds the message by its own settings: name colour, coordinates, biome, dimension line. */
    @GameTest(template = "empty")
    public static void messageFollowsPlayerSettings(GameTestHelper helper) {
        SpawnInfo info = sampleInfo(helper, true);
        Messages.View full = new Messages.View(kind -> ChatFormatting.BLUE, true, true, true);
        Component message = Messages.build(info, full, true);
        String text = message.getString();
        System.out.println("[notifier-test] client message: " + text.replace("\n", " | "));
        Component shown = (Component) ((TranslatableContents) message.getContents()).getArgs()[0];
        helper.assertTrue(TextColor.fromLegacyFormat(ChatFormatting.BLUE).equals(shown.getStyle().getColor()),
                "name colour is " + shown.getStyle().getColor());
        helper.assertTrue(TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE).equals(message.getStyle().getColor()),
                "headline colour is " + message.getStyle().getColor());
        helper.assertTrue(shown.getString().endsWith("★"), "shiny star missing: " + shown.getString());
        helper.assertTrue(text.contains("42") && text.contains("10, -20, 300"), "level or coordinates missing: " + text);
        List<String> lines = List.of("cobblemon_ultimate_notifier.coords", "cobblemon_ultimate_notifier.biome",
                "cobblemon_ultimate_notifier.dimension", "cobblemon_ultimate_notifier.dimension.the_nether");
        Set<String> fullKeys = keys(message);
        helper.assertTrue(fullKeys.containsAll(lines), "full message keys: " + fullKeys);
        String enFallback = ((TranslatableContents) Messages.build(info, full, true, "de_de").getContents()).getFallback();
        String ruFallback = ((TranslatableContents) Messages.build(info, full, true, "ru_ru").getContents()).getFallback();
        helper.assertTrue("A mythical Pokemon appeared: %s (Lv. %s)!".equals(enFallback),
                "non-ru fallback should be English, got: " + enFallback);
        helper.assertTrue(ruFallback != null && !ruFallback.equals(enFallback)
                        && ruFallback.chars().anyMatch(ch -> ch >= 0x0400 && ch <= 0x04FF),
                "ru_ru fallback should be Russian, got: " + ruFallback);
        Component bareMessage = Messages.build(info, new Messages.View(kind -> ChatFormatting.GOLD, true, false, false), false);
        Set<String> bareKeys = keys(bareMessage);
        helper.assertTrue(bareKeys.stream().noneMatch(lines::contains), "lines shown while off: " + bareKeys);
        helper.assertTrue(!bareMessage.getString().contains("\n"), "extra lines: " + bareMessage.getString());
        // The host view is what players without the mod get, and it follows the host config.
        boolean coordinates = NotifierConfig.SHOW_COORDINATES.get();
        NotifierConfig.SHOW_COORDINATES.set(false);
        try {
            helper.assertTrue(!keys(Messages.build(info, Messages.View.host(true), false))
                            .contains("cobblemon_ultimate_notifier.coords"),
                    "host view ignores the host config");
        } finally {
            NotifierConfig.SHOW_COORDINATES.set(coordinates);
        }
        helper.succeed();
    }

    /** Without the name the message gives no species, level, star, group or place; the cry keeps its loudness. */
    @GameTest(template = "empty")
    public static void hiddenNameAndCryPlacement(GameTestHelper helper) {
        SpawnInfo info = sampleInfo(helper, true);
        Component hidden = Messages.build(info, new Messages.View(kind -> ChatFormatting.BLUE, false, true, false),
                false);
        Set<String> hiddenKeys = keys(hidden);
        String text = hidden.getString();
        System.out.println("[notifier-test] hidden message: " + text.replace("\n", " | "));
        helper.assertTrue(hiddenKeys.contains("cobblemon_ultimate_notifier.spawn.hidden")
                        && !hiddenKeys.contains("cobblemon_ultimate_notifier.coords") && !text.contains("300"),
                "hidden message keys: " + hiddenKeys);
        // The same for players without the mod, even when the host allows coordinates.
        boolean allowed = NotifierConfig.SHOW_COORDINATES.get();
        NotifierConfig.SHOW_COORDINATES.set(true);
        try {
            helper.assertTrue(!Messages.View.host(false).name() && !Messages.View.host(false).coordinates(),
                    "the host view gives the place of an unnamed Pokemon");
        } finally {
            NotifierConfig.SHOW_COORDINATES.set(allowed);
        }
        helper.assertTrue(hiddenKeys.stream().noneMatch(
                        key -> key.startsWith("cobblemon_ultimate_notifier.spawn.mythical")
                                || key.startsWith("cobblemon.species")) && !text.contains("★") && !text.contains("42"),
                "hidden message gives the Pokemon away: " + text);
        helper.assertTrue(NotifierConfig.PARADOX.getDefault() == NotifierConfig.Alert.CRY && NotifierConfig.LEGENDARY.getDefault() == NotifierConfig.Alert.CRY
                && !NotifierConfig.SHOW_COORDINATES.get() && !NotifierConfig.SHOW_BIOME.get()
                && NotifierConfig.DIRECTIONAL_CRY.get()
                && NotifierConfig.CRY_RADIUS.get() == 256 && NotifierConfig.ENABLE_REPEAT_CRY.get()
                && NotifierConfig.REPEAT_CRY_DELAY_SECONDS.get() == 60
                && NotifierConfig.REPEAT_CRY_CANCEL_DISTANCE.get() == 16, "1.7.0 defaults changed: alert=" + NotifierConfig.PARADOX.getDefault() + " coords=" + NotifierConfig.SHOW_COORDINATES.get() + " biome=" + NotifierConfig.SHOW_BIOME.get());

        Vec3 ear = new Vec3(0, 64, 0);
        // Far away: placed 10 blocks towards the Pokemon, heard at the asked gain.
        for (float gain : new float[]{0.2F, 0.55F, 0.9F}) {
            Cries.Placement far = Cries.place(ear, new Vec3(100, 64, 0), true, gain);
            double heard = Math.min(far.volume(), 1F) * (1 - 10.0 / (16.0 * Math.max(far.volume(), 1F)));
            helper.assertTrue(Math.abs(far.point().x - 10) < 1.0E-6 && Math.abs(heard - gain) < 1.0E-4,
                    "gain " + gain + " placed at " + far.point() + " volume " + far.volume() + " heard " + heard);
        }
        Cries.Placement near = Cries.place(ear, new Vec3(4, 64, 0), true, 0.5F);
        helper.assertTrue(Math.abs(near.point().x - 4) < 1.0E-6, "a near cry is not at the Pokemon: " + near);
        Cries.Placement plain = Cries.place(ear, new Vec3(100, 64, 0), false, 0.7F);
        helper.assertTrue(plain.point().equals(ear) && plain.volume() == 0.7F, "non-directional cry moved: " + plain);
        helper.succeed();
    }


    /** The eight legendary Paradox Pokemon are legendary, with priority over the paradox label; the other 14 stay. */
    @GameTest(template = "empty")
    public static void legendaryParadoxesAreLegendary(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        try {
            for (String id : SpawnWatcher.LEGENDARY_PARADOX) {
                Pokemon pokemon = PokemonProperties.Companion.parse(id + " level=50").create();
                Optional<SpawnWatcher.Kind> kind = SpawnWatcher.classify(pokemon);
                if (!kind.equals(Optional.of(SpawnWatcher.Kind.LEGENDARY))) {
                    problems.add(id + " -> " + kind);
                }
                // Labels alone, as the biome list sees it: the species id decides.
                if (!SpawnWatcher.kindOf(Set.of("paradox"), id).equals(Optional.of(SpawnWatcher.Kind.LEGENDARY))) {
                    problems.add(id + " by labels paradox only");
                }
            }
            helper.assertTrue(SpawnWatcher.LEGENDARY_PARADOX.size() == 8, "the set is not eight species");
            // A switched-off paradox group does not take them along, a switched-off legendary group does.
            NotifierConfig.PARADOX.set(NotifierConfig.Alert.OFF);
            if (SpawnWatcher.classify(PokemonProperties.Companion.parse("walkingwake level=50").create()).isEmpty()) {
                problems.add("walkingwake lost with paradox off");
            }
            NotifierConfig.PARADOX.set(NotifierConfig.Alert.CRY);
            NotifierConfig.LEGENDARY.set(NotifierConfig.Alert.OFF);
            if (SpawnWatcher.classify(PokemonProperties.Companion.parse("walkingwake level=50").create()).isPresent()) {
                problems.add("walkingwake announced with legendary off");
            }
        } finally {
            NotifierConfig.PARADOX.set(NotifierConfig.Alert.CRY);
            NotifierConfig.LEGENDARY.set(NotifierConfig.Alert.CRY);
        }
        for (String id : List.of("greattusk", "screamtail", "roaringmoon", "ironhands", "ironvaliant")) {
            Optional<SpawnWatcher.Kind> kind = SpawnWatcher.classify(
                    PokemonProperties.Companion.parse(id + " level=50").create());
            if (!kind.equals(Optional.of(SpawnWatcher.Kind.PARADOX))) {
                problems.add(id + " -> " + kind);
            }
        }
        Optional<SpawnWatcher.Kind> beast = SpawnWatcher.classify(
                PokemonProperties.Companion.parse("nihilego level=50").create());
        if (!beast.equals(Optional.of(SpawnWatcher.Kind.ULTRA_BEAST))) {
            problems.add("nihilego -> " + beast);
        }
        helper.assertTrue(problems.isEmpty(), "legendary paradox problems: " + problems);
        helper.succeed();
    }

    /** Chat and cry are separate per group: a cry without chat, chat without a cry, and the group is still announced. */
    // Own batch: it changes global settings and hooks, so nothing else may run next to it.
    @GameTest(template = "empty", timeoutTicks = 200, batch = "cryChatSplit")
    public static void cryWithoutChatAndChatWithoutCry(GameTestHelper helper) {
        ServerPlayer player = testPlayer(helper, "CryTester");
        player.moveTo(helper.absolutePos(new BlockPos(2, 2, 2)).getX(), helper.absolutePos(new BlockPos(2, 2, 2)).getY(),
                helper.absolutePos(new BlockPos(2, 2, 2)).getZ());
        helper.getLevel().addNewPlayer(player);
        SpawnWatcher.chatPlayers = server -> List.of(player);
        List<String> cries = new CopyOnWriteArrayList<>();
        List<String> chats = new CopyOnWriteArrayList<>();
        SEEN.clear();
        SpawnWatcher.listener = SEEN::add;
        SpawnWatcher.cryListener = (target, repeat) -> cries.add(target.getGameProfile().getName());
        SpawnWatcher.deliveryListener = (target, delivery) -> chats.add(target.getGameProfile().getName());
        boolean repeatWas = NotifierConfig.ENABLE_REPEAT_CRY.get();
        NotifierConfig.ENABLE_REPEAT_CRY.set(false);
        NotifierConfig.PARADOX.set(NotifierConfig.Alert.CRY);
        NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.NAME);
        // The player's settings say so when the host sends no messages about a group.
        helper.assertTrue(!SpawnWatcher.Kind.PARADOX.messagesOn() && SpawnWatcher.Kind.ULTRA_BEAST.messagesOn(),
                "messagesOn does not follow the host's chat settings");
        NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.OFF);
        boolean groupOff = !SpawnWatcher.Kind.ULTRA_BEAST.messagesOn();
        NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.NAME);
        helper.assertTrue(groupOff, "messagesOn is true for a group the host does not announce");
        helper.runAtTickTime(1, () -> spawn(helper, "greattusk level=50"));
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(seen().equals(List.of("greattusk:PARADOX")), "cry-only group announced " + seen());
            helper.assertTrue(cries.size() == 1 && chats.isEmpty(),
                    "cry without chat: cries=" + cries + " chats=" + chats);
            SEEN.clear();
            cries.clear();
            spawn(helper, "nihilego level=50");
        });
        helper.runAtTickTime(60, () -> {
            try {
                helper.assertTrue(seen().equals(List.of("nihilego:ULTRA_BEAST")), "chat-only group announced " + seen());
                helper.assertTrue(chats.size() == 1 && cries.isEmpty(),
                        "chat without cry: cries=" + cries + " chats=" + chats);
                helper.assertTrue(SEEN.get(0).info().showName(), "NAMED chat should carry the name");
                helper.assertTrue(SEEN.get(0).cry() == null, "a muted group still got a server cry");
            } finally {
                SpawnWatcher.chatPlayers = server -> server.getPlayerList().getPlayers();
                helper.getLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                NotifierConfig.PARADOX.set(NotifierConfig.Alert.CRY);
                NotifierConfig.ULTRA_BEAST.set(NotifierConfig.Alert.CRY);
                NotifierConfig.ENABLE_REPEAT_CRY.set(repeatWas);
                SpawnWatcher.cryListener = (target, repeat) -> { };
                SpawnWatcher.deliveryListener = (target, delivery) -> { };
                SEEN.clear();
            }
            helper.succeed();
        });
    }

    /** Translation keys used anywhere in a message, so the check does not depend on the server language. */
    private static Set<String> keys(Component component) {
        Set<String> found = new java.util.HashSet<>();
        if (component.getContents() instanceof TranslatableContents translatable) {
            found.add(translatable.getKey());
            for (Object arg : translatable.getArgs()) {
                if (arg instanceof Component inner) {
                    found.addAll(keys(inner));
                }
            }
        }
        for (Component sibling : component.getSiblings()) {
            found.addAll(keys(sibling));
        }
        return found;
    }

    /** A player whose client has no mod (no payload channel) gets the ready chat message, as before 1.5.0. */
    @GameTest(template = "empty")
    public static void playerWithoutModGetsChat(GameTestHelper helper) {
        ServerPlayer player = testPlayer(helper, "NoModTester");
        helper.assertTrue(!NotifierNetwork.canReceive(player), "a client without the mod was given the payload");
        helper.succeed();
    }

    /** A species with a silent placeholder cry still gets fallback candidates: its group's cry is a known, resolvable one. */
    @GameTest(template = "empty")
    public static void silentCriesGetFallbacks(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (SpawnWatcher.Kind kind : SpawnWatcher.Kind.values()) {
            for (String id : List.of("guzzlord", "kartana", "ironbundle", "tapukoko", "mewtwo")) {
                List<net.minecraft.resources.ResourceLocation> fallbacks = io.github.zomotsu.ultimatenotifier.Cries.fallbacks(id, kind);
                if (fallbacks.isEmpty()) {
                    problems.add(kind + "/" + id + ": no fallback");
                }
                for (net.minecraft.resources.ResourceLocation fallback : fallbacks) {
                    if (!io.github.zomotsu.ultimatenotifier.NotifySound.isKnownCry(fallback)) {
                        problems.add(kind + "/" + id + ": unknown fallback " + fallback);
                    }
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "fallback problems: " + problems);
        helper.succeed();
    }

    /**
     * Every special Pokemon with a silent cry gets a real one from the Cobblemon jar, not the chime: with the default
     * config, and with the species that configs written before 1.7.6 hold (their cries are silent).
     */
    @GameTest(template = "empty")
    public static void silentCriesResolveToRealOnes(GameTestHelper helper) {
        List<String> problems = new java.util.ArrayList<>();
        var settings = List.of(NotifierConfig.FALLBACK_LEGENDARY, NotifierConfig.FALLBACK_MYTHICAL,
                NotifierConfig.FALLBACK_ULTRA_BEAST, NotifierConfig.FALLBACK_PARADOX);
        List<String> before = settings.stream().map(setting -> setting.get()).toList();
        List<String> defaults = settings.stream().map(setting -> setting.getDefault()).toList();
        try {
            for (List<String> values : List.of(defaults, List.of("dialga", "giratina", "buzzwole", "roaringmoon"))) {
                for (int i = 0; i < values.size(); i++) {
                    settings.get(i).set(values.get(i));
                }
                for (SpawnWatcher.Kind kind : SpawnWatcher.Kind.values()) {
                    for (String id : List.of("dialga", "mew", "ironhands", "tapukoko", "regice", "ultranecrozma")) {
                        String cry = io.github.zomotsu.ultimatenotifier.Cries.serverChoice(
                                io.github.zomotsu.ultimatenotifier.Cries.fallbacks(id, kind)).toString();
                        if (!cry.endsWith(".cry")) {
                            problems.add(values.get(0) + "/" + kind + "/" + id + ": " + cry);
                        }
                    }
                }
            }
        } finally {
            for (int i = 0; i < before.size(); i++) {
                settings.get(i).set(before.get(i));
            }
        }
        helper.assertTrue(problems.isEmpty(), "no real cry: " + problems);
        helper.succeed();
    }
}
