package io.github.zomotsu.ultimatenotifier.test;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.authlib.GameProfile;
import io.github.zomotsu.ultimatenotifier.BiomeRares;
import io.github.zomotsu.ultimatenotifier.NotifierConfig;
import io.github.zomotsu.ultimatenotifier.NotifySound;
import io.github.zomotsu.ultimatenotifier.Platform;
import io.github.zomotsu.ultimatenotifier.SpawnWatcher;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Checks of the parts that differ between the loaders: new spawns seen through the ServerLevel mixin, cries found
 * in the mod files, the player data attachment, the shared biome tags and the config of Forge Config API Port.
 * The full behaviour is covered by the NeoForge game tests on the same shared code.
 */
public final class FabricNotifierGameTests implements FabricGameTest {
    private static final List<SpawnWatcher.Announcement> SEEN = new CopyOnWriteArrayList<>();

    private static void spawn(GameTestHelper helper, String properties) {
        PokemonEntity entity = PokemonProperties.Companion.parse(properties).createEntity(helper.getLevel());
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        entity.setNoAi(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(entity), "could not spawn " + properties);
    }

    private static List<String> seen() {
        return SEEN.stream().map(a -> a.species() + ":" + a.kind()).sorted().toList();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 100)
    public void announcesNewSpawns(GameTestHelper helper) {
        SEEN.clear();
        SpawnWatcher.listener = SEEN::add;
        helper.runAtTickTime(1, () -> {
            for (String species : List.of("koraidon", "jirachi", "pikachu", "nihilego")) {
                spawn(helper, species + " level=50");
            }
            spawn(helper, "mewtwo level=50 uncatchable=true");
        });
        helper.runAtTickTime(40, () -> {
            List<String> expected = List.of("jirachi:MYTHICAL", "koraidon:LEGENDARY", "nihilego:ULTRA_BEAST");
            helper.assertTrue(seen().equals(expected), "announced " + seen());
            for (SpawnWatcher.Announcement announcement : SEEN) {
                // The cry was found in Cobblemon's sounds.json through the Fabric mod files.
                String cry = "cobblemon:pokemon." + announcement.species() + ".cry";
                helper.assertTrue(cry.equals(String.valueOf(announcement.sound())),
                        announcement.species() + " played " + announcement.sound());
            }
            SpawnWatcher.listener = announcement -> { };
            SEEN.clear();
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void findsCriesInModFiles(GameTestHelper helper) {
        helper.assertTrue(Platform.get().modFiles().size() > 3, "mod files: " + Platform.get().modFiles().size());
        helper.assertTrue(Platform.get().ownFile() != null, "own mod file not found");
        String cry = NotifySound.POKEMON_CRY.soundFor("jirachi").toString();
        helper.assertTrue(cry.equals("cobblemon:pokemon.jirachi.cry"), "jirachi cry is " + cry);
        helper.assertTrue(NotifierConfig.ENABLED.get(), "config not loaded");
        helper.succeed();
    }

    /**
     * Base Cobblemon spawns no legendaries (add-ons such as Legends Reborn do), so the list may be empty here; it must
     * still be collected, and the shared c:is_underground tag must be filled on Fabric.
     */
    @GameTest(template = EMPTY_STRUCTURE)
    public void collectsBiomeRares(GameTestHelper helper) {
        BiomeRares rares = BiomeRares.collect(helper.getLevel().registryAccess());
        helper.assertTrue(rares.biomes() != null, "no list");
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        TagKey<Biome> underground = TagKey.create(Registries.BIOME, ResourceLocation.parse("c:is_underground"));
        helper.assertTrue(biomes.getHolderOrThrow(Biomes.DRIPSTONE_CAVES).is(underground), "c:is_underground is empty");
        helper.assertTrue(!biomes.getHolderOrThrow(Biomes.PLAINS).is(underground), "plains are underground");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void keepsCaughtLegendariesOnThePlayer(GameTestHelper helper) {
        ServerPlayer player = testPlayer(helper, "FabricTester");
        capture(helper, player, "pikachu");
        capture(helper, player, "koraidon");
        CompoundTag data = Platform.get().playerData(player);
        helper.assertTrue(data.getList("legendary", Tag.TAG_STRING).size() == 1, "player data: " + data);
        var advancement = player.server.getAdvancements().get(
                ResourceLocation.parse("cobblemon_ultimate_notifier:caught/legendary_1"));
        helper.assertTrue(advancement != null, "advancement not loaded");
        helper.assertTrue(player.getAdvancements().getOrStartProgress(advancement).isDone(), "advancement not granted");
        helper.succeed();
    }

    private static void capture(GameTestHelper helper, ServerPlayer player, String species) {
        EmptyPokeBallEntity ball = new EmptyPokeBallEntity(helper.getLevel());
        CobblemonEvents.POKEMON_CAPTURED.emit(new PokemonCapturedEvent(
                PokemonProperties.Companion.parse(species + " level=50").create(), player, ball));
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

    /**
     * Every special Pokemon with a silent cry gets a real one from the Cobblemon jar, not the chime: with the default
     * config, and with the species that configs written before 1.7.6 hold (their cries are silent).
     */
    @GameTest(template = EMPTY_STRUCTURE)
    public void silentCriesResolveToRealOnes(GameTestHelper helper) {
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
