# Cobblemon Ultimate Notifier

![Cobblemon Ultimate Notifier: know when a legendary Pokémon appears](docs/cover.jpg)

**Cobblemon Ultimate Notifier** (`cobblemon_ultimate_notifier`) is a Minecraft 1.21.1 mod for **NeoForge and Fabric** and **Cobblemon 1.8.x** that alerts players when rare wild Pokémon appear — combining directional in-world cries, smart audio fallbacks, customizable chat alerts, an optional biome overlay for **Wandering Traveler**, and hidden progression advancements for modpack quests.

| The screen glows on its side | The name on the screen (optional) |
|:---:|:---:|
| ![Golden glow on the right edge of the screen, on the side of Ho-Oh](docs/glow.jpg) | ![The words Legendary Pokémon Moltres with level, biome and coordinates](docs/name.jpg) |

---

## Key Features

- **Rare Wild Spawn Detection**
  - Monitors wild spawns across four categories: **Legendary**, **Mythical**, **Ultra Beasts**, and **Paradox Pokémon**.
  - Properly treats all eight legendary Paradox species (*Koraidon*, *Miraidon*, *Walking Wake*, *Gouging Fire*, *Raging Bolt*, *Iron Leaves*, *Iron Boulder*, *Iron Crown*) as **Legendary**.
  - Automatically ignores player/trainer-owned Pokémon, battle clones, uncatchable entities, chunk reloads from disk, and raid-den dimensions (`cobblemonraiddens`), tagging each announced Pokémon so it is never announced twice.
- **Directional In-World Cries & Single Repeat**
  - Plays the spawned Pokémon's cry to players within a configurable radius (`cryRadius`, default `256` blocks, or `-1` for the whole dimension).
  - **Directional audio** (`directionalCry`): places the sound 10 blocks from the listener towards the Pokémon with distance-attenuation compensation so players wearing headphones can hear which direction the cry came from at consistent volume.
  - **Quiet repeat cry** (`enableRepeatCry`): repeats the cry once (default after `60` seconds at `55%` volume) if the Pokémon is still wild, alive, not in battle, and no player has come within `repeatCryCancelDistance` (`16` blocks).
- **Glow on a Cry**
  - With the cry, the edge of the screen glows softly for a few seconds on the side of the Pokémon, and follows that side as you turn. The colour tells the category; no name, no coordinates.
  - Works with the sound off too. Each player can turn it off (`cryGlow` in the client config). Both the server and the player need the mod.
- **Your Own List and Shiny Pokémon**
  - Each player with the mod can list the Pokémon they look for (`watchSpecies`: a screen with portraits and a search that knows names in English and in the language of the game) and turn on every shiny one (`watchShiny`, off by default). Within `cryRadius` they get a message, a sound and the glow, in a colour of their own (`watchColor`).
  - The four rare categories stay with the host: a list never tells what the host hides. The host can turn the lists off (`personalLists`). Both the server and the player need the mod.
- **Map for the Pokémon Radar**
  - The Pokémon Radar of **Create: Cobbleworks 1.4.0** (NeoForge) shows the Pokémon chosen on the page **Map** of the client settings. They do not depend on notifications.
- **Text Across the Screen**
  - `messagePlace` in the client config: messages in chat (`CHAT`, the default), in big block letters across the screen (`SCREEN`), or `BOTH`. Messages about the four rare categories come only when the host turned them on, with the name only when the host chose that; the list above works without that.
  - `screenDetails` and `screenLevel` take the whole line or only the level away from under the big name; the chat keeps them.
- **Live Preview in the Settings**
  - Beside the client settings a small game screen plays the notification: a Pokémon appears, and the message, the glow and the sound follow your settings at once. Click it for the next Pokémon. It works in the main menu too, with a Poké Ball in place of the model.
  - A panel explains the option under the pointer, a search looks through all settings at once (just start typing), and an arrow beside every changed option brings its default back.
  - On and off are switches now, a button that opens another page has an arrow, and a button with several choices has a dot for each.
- **Flexible Chat Modes (Atmospheric or Explicit)**
  - Supports silent cry-only hunts, atmospheric unnamed alerts (*"A powerful cry echoes nearby..."* with no species, level, shiny star, group, or coordinates), or full named announcements with level, shiny `★` indicator, optional coordinates, biome, and dimension lines.
  - Each category has one setting in the host config (`legendaryAlert`, `mythicalAlert`, `ultraBeastAlert`, `paradoxAlert`): `OFF`, `CRY` (only the cry, the default), `CRY_HINT` (the cry and a message without the name), `CRY_NAME` (the cry and the name) or `NAME` (only the name). Settings of older versions are converted at the first start.
  - The settings screen says when a message is off because of the host, and that the host settings of your own game do nothing on somebody else's server.
- **Two-Tier Host & Player Configuration**
  - **Host config** (`config/cobblemon_ultimate_notifier-common.toml`): controls which categories are announced, chat/cry behavior, cry radius, and whether coordinates, biomes, or cross-dimension notifications are permitted at all.
  - **Client config** (`config/cobblemon_ultimate_notifier-client.toml` and the in-game config screen: the **Config** button in the NeoForge mod list, or Mod Menu on Fabric): lets each player with the mod toggle notifications, filter categories/dimensions, hide coordinates or biome lines, pick their preferred notification sound and volume, and customize per-category name colours — always within the limits allowed by the host.
- **Optional Wandering Traveler Integration (`1.6.0+`)**
  - Displays a stylized 3D-lettered list of rare Pokémon that can spawn in the current biome directly beneath (or above, depending on anchor) **Wandering Traveler**'s biome title banner.
  - Computed dynamically on the server from Cobblemon's live world spawn pool (respecting custom datapacks and `/reload`) and filtered per player on the client.

---

## Server-Side Operation (No Client Mod Required)

`Cobblemon Ultimate Notifier` registers all custom network payloads (`spawn_v3`, `cry_v1`, `glow_v1`, `watched_v1`, `watch_v1`, `biome_rares`) as **optional**:

- **Vanilla + Cobblemon clients without this mod installed can join the server normally.**
- When a spawn occurs, the server checks whether each recipient has the mod's network channels:
  - **Players with the mod** receive compact `SpawnInfo` and `CryPayload` packets so their client formats the message, applies personal colour/filter/sound preferences, and checks local resource packs.
  - **Players without the mod** automatically receive a ready-made system chat message built from the host's settings and a standard `ClientboundSoundPacket` positioned using the exact same directional math.
- **Language-Aware Server Fallbacks**:
  - Because clients without the mod do not have `cobblemon_ultimate_notifier` language files, the server inspects the player's client language (`ServerPlayer.clientInformation().language()`) when building fallback chat components (`ru_ru` clients receive Russian fallback text, while all other locales receive English fallback text).
  - Embedded Pokémon species names (`cobblemon.species.<id>.name`) and biome names (`biome.<namespace>.<id>`) remain translatable components, so every client renders them in its own selected language.

---

## Fallback Cry Chain (Works Without the CCC Resource Pack)

Base Cobblemon ships tiny silent placeholder `.ogg` files (< 6 KB) for many Legendary, Mythical, Ultra Beast, and Paradox cries unless a community resource pack such as **Cobblemon Cries (CCC)** is installed on the client.

`Cobblemon Ultimate Notifier` scans `assets/cobblemon/sounds.json` and `.ogg` sizes across loaded mod JARs (and active client resource packs when the mod is installed on the client) to detect silent placeholders and never leave a spawn silent.

When `silentCryFallback = true` (default), candidate cries are resolved in order:

1. **Form-specific cry** — `cobblemon:pokemon.<species>_<aspect>.cry` (if present and non-silent).
2. **Species cry** — exact `sounds.json` match normalized without punctuation (e.g. `pokemon.chi-yu.cry` for `chiyu`) plus `cobblemon:pokemon.<species>.cry` (so clients with CCC or another cry resource pack always play the genuine species cry).
3. **Custom fallback sound** — `customFallbackSound` in `cobblemon_ultimate_notifier-common.toml` (if configured to a valid sound ID).
4. **Prefix-related species cry** — an ordinary species whose real cry is included in base Cobblemon:
   - `iron*` -> `metagross` (`cobblemon:pokemon.metagross.cry`)
   - `tapu*` -> `ampharos` (`cobblemon:pokemon.ampharos.cry`)
   - `regi*` -> `golurk` (`cobblemon:pokemon.golurk.cry`)
   - `ultra*` -> `vikavolt` (`cobblemon:pokemon.vikavolt.cry`)
5. **Category fallback species cry** (configurable in `cobblemon_ultimate_notifier-common.toml`):
   - **Legendary** (`fallbackCryLegendary`): `tyranitar`
   - **Mythical** (`fallbackCryMythical`): `gardevoir`
   - **Ultra Beast** (`fallbackCryUltraBeast`): `golisopod`
   - **Paradox** (`fallbackCryParadox`): `salamence`
   If the configured species is silent too (configs written before 1.7.6), the default species above is used.
6. **Final safety fallback** — Cobblemon's wild shiny chime (`cobblemon:particle.wild_shiny_chime`).

---

## Hidden Advancements for Modpack Authors

For integration with quest mods (such as **FTB Quests**), the mod includes **11 hidden advancements** (no `display` block, no toast/chat spam) using the `minecraft:impossible` trigger with a single criterion named `"done"`.

### Caught Species Milestones (7 Advancements)

Tracked per player in persistent player data (NeoForge: player NBT `PlayerPersisted -> cobblemon_ultimate_notifier`; Fabric: a Fabric API data attachment), surviving player death and counting **distinct species** obtained via Poké Ball capture (and raid rewards when **Cobblemon Raid Dens** is installed):

| Advancement ID | Condition |
| --- | --- |
| `cobblemon_ultimate_notifier:caught/legendary_1` | Obtain **1** distinct Legendary Pokémon species |
| `cobblemon_ultimate_notifier:caught/legendary_3` | Obtain **3** distinct Legendary Pokémon species |
| `cobblemon_ultimate_notifier:caught/legendary_5` | Obtain **5** distinct Legendary Pokémon species |
| `cobblemon_ultimate_notifier:caught/legendary_10` | Obtain **10** distinct Legendary Pokémon species |
| `cobblemon_ultimate_notifier:caught/mythical_1` | Obtain **1** distinct Mythical Pokémon species |
| `cobblemon_ultimate_notifier:caught/mythical_3` | Obtain **3** distinct Mythical Pokémon species |
| `cobblemon_ultimate_notifier:caught/mythical_5` | Obtain **5** distinct Mythical Pokémon species |

### Raid Boss Victories (4 Advancements)

Granted to each participating player upon winning a raid against the corresponding boss when **Cobblemon Raid Dens** (`cobblemonraiddens`) and `cobblemon_vanilla_bosses` raid definitions are installed:

| Advancement ID | Raid Boss ID |
| --- | --- |
| `cobblemon_ultimate_notifier:boss/elder_guardian` | `cobblemon_vanilla_bosses:raid_elder_guardian` |
| `cobblemon_ultimate_notifier:boss/ender_dragon` | `cobblemon_vanilla_bosses:raid_ender_dragon` |
| `cobblemon_ultimate_notifier:boss/warden` | `cobblemon_vanilla_bosses:raid_warden` |
| `cobblemon_ultimate_notifier:boss/wither` | `cobblemon_vanilla_bosses:raid_wither` |

---

## Dependencies

- **Minecraft**: `1.21.1`
- **Mod loader**, one of:
  - **NeoForge** `21.1.267+`
  - **Fabric Loader** `0.17.2+` with **Fabric API**. Forge Config API Port is bundled in the jar; **Mod Menu** is optional and opens the config screen
- **Cobblemon** *(required)*: `[1.8.4, 1.9.0)`
- **Cobblemon Raid Dens** *(optional, server/both)*: `[0.14.4,)`
- **Wandering Traveler** *(optional, client)*: `1.6.0+` (built against `1.6.0`; if a newer version changes the internals the overlay relies on, the overlay turns itself off with a log warning and the game keeps running)

---

## Support

The mod is free. If you enjoy it, you can [support me on Ko-fi](https://ko-fi.com/zomotsu).

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 Zomotsu.
