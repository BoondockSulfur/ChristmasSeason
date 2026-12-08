# ChristmasSeason 🎄

**Transform your Minecraft world into a winter wonderland!**

A comprehensive Christmas plugin featuring biome snowfall, snowstorms, NPCs, gifts, and much more. Now with **Multi-Platform Support** for Paper, Purpur, **and Folia** (MC 1.21.3+ and 26.x)!

Looking for the Fabric version? See [ChristmasSeason-Fabric](https://github.com/BoondockSulfur/ChristmasSeason-Fabric).

---

## 🌟 Features

### ❄️ Dynamic Biome System
- **Player-Bubble:** Snow biomes appear in a configurable radius around players
- **3D-Biome Changes:** Works with 1.18+ Multi-Y-Level Biomes
- **Automatic Restore:** Original biomes are saved in SQLite database
- **Smart Caching:** Performance-optimized with budget system (prevents TPS spikes), adaptive budget keeps up with fast-flying players
- **Natural snow stays:** only snow and ice from the event are removed on restore
- **Blacklist:** Nether/End biomes remain unchanged, cave biomes are only converted where they reach the surface

### 🌨️ Snowstorms
- **Auto Mode:** Alternates between snowfall and sunshine
- **Manual Mode:** Permanent snowfall
- **None Mode:** Biome changes only, no weather

### 🎁 Interactive Elements
- **Gifts:** Randomly spawning chests with loot (common/extra/rare)
- **Decorations:** Glowing items spawn around players
- **Wichtel:** Mischievous baby zombies that carry off loose items and items from item frames (back in their frame or spot when the Wichtel dies or disappears) and play harmless pranks: running away with their loot, snowballs, tied shoelaces, opening doors and blowing out candles, hiding
- **Elves:** Friendly allays that chase thieving Wichtel and fly the loot back to its item frame, owner or spot, heal hurt players, hand out treats, show the way to gifts and let crops grow
- **Opt-out:** players switch Wichtel, elves or snowmen off for themselves with `/xmasoptout`; every mob feature can be switched off in `mobs.yml`
- **Snowmen:** Snow golems that pelt players and hostile mobs with harmless snowballs (knockback only)
- **Custom looks:** own looks for Wichtel, elves, snowmen, gifts and decoration items - player heads without a resource pack, or models and textures from your pack, with an example pack (see [Custom Looks](#-custom-looks))

### 📅 Season & Calendar
- **Schedule:** activates and deactivates the event automatically by date (`schedule.*`, year-spanning windows like 12-01 → 01-06)
- **Advent calendar:** `/advent` opens one door per day with configurable rewards, per-day overrides and console commands
- **Multiple worlds:** `snowWorlds` list in addition to `snowWorld`
- **Exclusion zones:** rectangles, WorldGuard region IDs or all GriefPrevention claims stay free of snow biomes
- **Instant snow:** optional snow layers and frozen water the moment a chunk is converted
- **Whole-world conversion:** `/xmas biome convert-all` for maps and servers that want everything white
- **Runtime toggles:** `/xmas feature <name> on|off` without editing the config (only that one line in the file changes)
- **Gift statistics:** first opener is tracked, `/xmas stats`, PlaceholderAPI placeholders, API events for other plugins
- **9 languages:** English, German, French, Spanish, Portuguese (Brazil), Polish, Russian, Dutch and Italian (`language` in config.yml). Translations are machine-assisted - please report mistakes on [GitHub](https://github.com/BoondockSulfur/ChristmasSeason/issues)

### 🛡️ Protection & Safety
- **Region Protection:** No spawns in WorldGuard regions or GriefPrevention claims (soft dependency)
- **Backup System:** Automatic SAFE/timestamp/emergency backups of the biome database (WAL-safe, rotated)
- **Startup Safety Checks:** DB integrity check, crash detection via emergency backups
- **Update Checker:** `/xmas update check` + clickable admin notifications (Modrinth/CurseForge), can be disabled
- **Restart-safe tracking:** gift chests, decorations and event mobs are recognised again after a restart or `/xmas reload` and keep their remaining lifetime (caps and `/xmas off` cleanup keep working)
- **Custom biome support:** snapshots store fully namespaced biome keys, so Terralith/data-pack biomes restore correctly

### 🔧 Performance Features
- **SQLite Snapshots:** Compressed biome storage (~5-10 MB instead of 156 MB)
- **Unlimited Chunks:** No more 2000-chunk limit
- **Budget System:** Max chunks per tick configurable (`perTickBudget`)
- **Multi-Threading Ready:** Folia support with regionalized threading

---

## 🚀 Multi-Platform Support

**One JAR works on all platforms!**

| Platform | Status | Scheduler Type | Performance |
|----------|--------|----------------|-------------|
| **Paper** | ✅ Tested (1.21.10, 1.21.11, 26.3) | Global Timer | 18-20 TPS |
| **Folia** | ✅ Tested (1.21.11, 26.1.2, 26.3) | Player-based Entity Scheduler | Optimal for 50+ players |
| **Purpur** | ✅ Compatible | Global Timer | 18-20 TPS |

**Automatic Detection:** The plugin detects the platform on startup and chooses the optimal strategy!

> **Note:** Since v2.3.0 the plugin uses Paper's Adventure API - plain Spigot is no longer supported. Use Paper or a Paper fork.

> **Fabric:** A Fabric/Quilt version with the same features is available as a separate mod: [ChristmasSeason-Fabric](https://github.com/BoondockSulfur/ChristmasSeason-Fabric).

---

## 📦 Installation

1. **Download:** Get `ChristmasSeason-2.8.0.jar`
2. **Installation:** Copy the JAR to the `plugins/` folder
3. **Server Start:** Start your server (Paper/Purpur/Folia)
4. **Configuration:** Adjust `config.yml` (optional)
5. **Activation:** `/xmas on` - Done! 🎄

**Requirements:**
- Minecraft 1.21.3+ or 26.x (`api-version: 1.21.3` - older servers refuse to load the plugin instead of crashing later)
- Java 21+ (Minecraft 26.x servers require Java 25+)
- Paper/Purpur/Folia server (no plain Spigot - Adventure API required)

---

## 🎮 Commands

| Command | Description | Permission |
|---------|-------------|------------|
| `/xmas on` | Activates ChristmasSeason | `xmas.admin` |
| `/xmas off` | Deactivates and restores biomes | `xmas.admin` |
| `/xmas status` | Shows status (active/inactive) | `xmas.admin` |
| `/xmas reload` | Reloads configuration | `xmas.admin` |
| `/xmas biome set <biome> [radius]` | Manually sets biomes (only when active, radius up to 32, excluded areas are skipped) | `xmas.admin` |
| `/xmas biome clearsnap` | Deletes biome snapshot database (guarded) | `xmas.admin` |
| `/xmas biome info` | Why is this spot snowy? Current vs. original biome, snapshot, exclusion | `xmas.admin` |
| `/xmas biome compare <backup>` | Compares current biomes with a backup | `xmas.admin` |
| `/xmas biome fix-diff <backup> confirm` | Restores differing chunks from a backup (only while the event is off) | `xmas.admin` |
| `/xmas backup <list\|restore\|create\|clear>` | Manages biome database backups (`restore` only while the event is off, `restore`/`clear` need `confirm`) | `xmas.admin` |
| `/xmas update check` | Checks Modrinth for updates | `xmas.admin` |
| `/xmas biome convert-all [radius] [world] confirm` | Converts every generated chunk around spawn (budgeted, radius up to 1000) | `xmas.admin` |
| `/xmas feature <name> <on\|off>` | Toggles biome/snowstorm/decoration/gifts/wichtel/elves/snowmen/advent at runtime | `xmas.admin` |
| `/xmas stats [player]` | Gift statistics (top 10 + player) | `xmas.admin` |
| `/xmas storm <on\|off\|toggle\|status\|pulse [seconds]>` | Controls the snowstorm (`off` pauses the auto phases) | `xmas.admin` |
| `/xmas debug [verbose]` | Toggles debug output in the console | `xmas.admin` |
| `/xmasgift` | Spawns a gift chest at your position (snow worlds only, on air or a snow layer) | `xmas.admin` |
| `/advent [status\|<day>]` | Opens today's advent door / shows the calendar | `xmas.advent` (default: everyone) |
| `/xmasoptout [wichtel\|elves\|snowmen\|all]` | Shows or toggles your own opt-out of the festive mobs | `xmas.optout` (default: everyone) |

**Permissions:** `xmas.admin` (all admin commands), `xmas.advent` (calendar, default true), `xmas.optout` (opt-out, default true), `xmas.bypass.snowmen` (never targeted by snowmen).

**PlaceholderAPI** (optional): `%xmas_active%`, `%xmas_snowstorm%`, `%xmas_days_until_start%`, `%xmas_days_left%`, `%xmas_gifts_opened%`, `%xmas_gifts_opened_total%`, `%xmas_advent_claimed%`, `%xmas_advent_today%`, `%xmas_tracked_mobs%`, `%xmas_tracked_gifts%`.

**API events** (`de.boondocksulfur.christmas.api`): `XmasStateChangeEvent`, `GiftSpawnEvent` (cancellable), `GiftOpenEvent`, `AdventClaimEvent` (cancellable).

**Examples:**
```
/xmas on                          # Starts winter wonderland
/xmas biome set snowy_plains 2    # Changes 5x5 chunks to snowy plains
/xmas off                         # Restores everything back
```

---

## ⚙️ Configuration

### Default Settings (recommended):

```yaml
snowWorld: "world"
snowWorlds: []            # additional snow worlds
language: "en"  # en, de, fr, es, pt_BR, pl, ru, nl, it

schedule:
  enabled: false
  start: "12-01"          # MM-dd, may span New Year
  end: "01-06"
  timezone: ""            # e.g. Europe/Berlin (also used by the advent calendar)

biome:
  enabled: true
  target: "SNOWY_PLAINS"
  changeMinY: 50            # Y range of surface biomes that are changed/restored;
  changeMaxY: 200           # snow/ice clean-up on restore covers this range (+8 blocks) only
  enableSnapshot: true      # Important for restore!

  playerBubble:
    enabled: true
    radiusChunks: 2         # 5x5 chunks around player
    refreshClient: true     # Immediate client updates
    tickIntervalTicks: 10   # Every 0.5 seconds
    perTickBudget: 8        # 8 chunks per interval (16 chunks/s)
    adaptiveBudget:
      enabled: true         # up to perTickBudget x maxMultiplier while the server has headroom
      targetMspt: 30
      maxMultiplier: 3

  exclude:
    biomes: []              # biomes that are never converted, e.g. - DESERT
    areas: []               # - {world: world, x1: -100, z1: -100, x2: 100, z2: 100}
    worldGuardRegions: []   # - spawn   or   - world:spawn
    griefPreventionClaims: false

  instantSnow:
    enabled: false          # snow layers + frozen water right when a chunk is converted
    coverage: 0.8

  restore:
    perTick: 4              # 4 chunks per tick during /xmas off (also concurrency of compare/fix-diff)
    removeSnowLayers: true  # remove snow layers on restore where the original biome is not snowy
    removeIce: true         # replace plain ice with water where the original biome is not icy

snowstorm:
  enabled: true
  mode: auto                # auto = phases, manual = always on, none = weather untouched
  auto:
    onSeconds: 150
    offSeconds: 45

decoration:
  enabled: true
  intervalSeconds: 35
  spawnChance: 0.35
  lifetimeSeconds: 180
  glow: true

gifts:
  enabled: true
  globalIntervalSeconds: 160
  chancePerInterval: 0.35
  lifetimeSeconds: 300
  broadcastOnSpawn: true
  broadcastOnOpen: false
  contents:
    commonItems: "4-7"
    extraItems: "1-3"
    rareChance: 0.6
    secondRareChance: 0.25  # only when the first rare item dropped
  lootTables:               # "MATERIAL:amount" or {material, amount: "1-3", weight, name, lore, enchantments, glow}
    rare:
      - material: DIAMOND_SWORD
        weight: 1
        name: "&bIcicle"
        enchantments: {sharpness: 2}

advent:
  enabled: true
  month: 12
  firstDay: 1
  lastDay: 24
  allowCatchUp: false
  default:
    items: [COOKIE:4]       # given every day
    randomPool:             # one weighted pick per day
      - {material: DIAMOND, weight: 1}
      - {material: EMERALD, amount: "2-4", weight: 3}
  days:
    "24":
      items: [{material: ENCHANTED_GOLDEN_APPLE, name: "&6Christmas Apple"}]

updateChecker:
  enabled: true
  notifyOps: true
```

Wichtel, elves and snowmen live in **`mobs.yml`** - every feature has its own switch:

```yaml
wichtel:
  enabled: true
  steal:                    # one loose item or item-frame item, returned to its frame/spot on death/despawn
    items: true             # never in WorldGuard regions/claims, near a recent death, shulker boxes or bundles
    itemFrames: true
    chance: 0.25
    blacklist: []
  pranks:
    enabled: true           # master switch for the pranks below
    chance: 0.1
    playerCooldownSeconds: 90
    runAway: true
    snowball: true
    tieShoes: true
    doorsAndCandles: true
    hide: true

elves:
  enabled: true
  helpers:
    enabled: true           # master switch for the help below
    chance: 0.15
    playerCooldownSeconds: 120
    returnLoot: true
    chaseWichtel: true
    heal: true
    giftTrail: true
    treats: true
    treatDistance: 3        # treats only for players this close, handed over by the elf
    growCrops: true

snowmen:
  enabled: true
  lifetimeSeconds: 600      # 0 = stay until /xmas off
  attackIntervalSeconds: 3
  attackChance: 0.5
  attackPlayers: true       # no damage, knockback only
  attackMobs: true
```

> **Restore and player-placed blocks:** on `/xmas off` snow layers and plain ice on the surface of
> the restored area are removed wherever the original biome is not naturally snowy/icy. Columns that
> already had snow or ice before the event, and snow/ice placed by players while the event was
> active, are kept. Snow blocks, packed ice and blue ice are never touched. `removeSnowLayers` /
> `removeIce` switch the clean-up off entirely.

> **Custom biomes:** `biome.target` accepts namespaced keys such as `terralith:alpine_grove`.
> Snapshots taken with v2.4.0+ store the full key; older snapshots (v2.3.0 and before) are read
> as vanilla `minecraft:` biomes.

---

## 🎨 Custom Looks

Resource packs change a texture for *every* zombie, allay or chest. To give only the event
objects their own look, ChristmasSeason dresses them up or puts a model on top of them. The
[example resource pack](example-resourcepack/) shows every option with ready-made files.

> Players without the pack see missing textures. Use pack based looks only together with a
> server resource pack (`require-resource-pack=true`). `head` and outfit colors work for everyone.

### Wichtel (`mobs.yml` → `wichtel.appearance`)

```yaml
appearance:
  mode: model                     # vanilla | head | model
  headTexture: ""                 # for head
  model: "christmasseason:wichtel_head"
  hideZombie: false               # model: false = the model is only the head
  outfit:
    helmet: ""                    # dyed leather, hex color, empty = not worn
    chestplate: "#2E7D32"
    leggings: "#C62828"
    boots: "#5D4037"
    equipment: "christmasseason:wichtel"   # equipment texture from your pack
```

- **`head`** – a player head with your texture, no resource pack needed. `headTexture` takes
  the *Value* (Base64) of a head, e.g. from [minecraft-heads.com](https://minecraft-heads.com),
  a `textures.minecraft.net` URL or just the texture hash.
- **`model`** – an item model from your pack, worn in the head slot. With `hideZombie: true` the
  zombie turns invisible and the model is the whole Wichtel (it does not walk). With
  `hideZombie: false` the model is a head (face, hat) on the visible, dressed zombie.
- **`outfit`** – clothes that move with the Wichtel. Colors dye leather pieces; `equipment`
  names an equipment texture (`assets/<ns>/equipment/<name>.json`) worn on all four pieces.
  Wichtel are baby zombies: since 26.x they use the `humanoid_baby` layer with its own 64×64
  layout (see the example pack). The outfit gives no armor and is never dropped.

### Elves and snowmen (`mobs.yml` → `elves.appearance`, `snowmen.appearance`)

```yaml
appearance:
  mode: model                     # vanilla | head | model
  model: "christmasseason:elf"
  scale: 1.0
  offsetY: 0.0
  bob: 0.08                       # hover height in blocks, 0 = still
  wings:                          # elves; empty model = no wings
    model: "christmasseason:elf_wing"
    offsetY: 0.05
    offsetBack: 0.1
    strokeTicks: 4
```

The mob turns invisible and carries the look on top; its name stays visible above it. A model
cannot be animated by the game itself, so the plugin moves it: `bob` lets it hover, `wings` shows a wing model left and right
that flaps. The client interpolates between the poses, a few small packets per second.
The front of a model is its **north** side.

### Gifts (`config.yml` → `gifts.appearance`)

```yaml
appearance:
  mode: model                     # vanilla | trapped_chest | head | model
  model: "christmasseason:gift"
  scale: 1.01
  offsetY: 0.0
```

- **`trapped_chest`** – gifts are trapped chests; give `entity/chest/trapped*.png` your own
  texture. The lid still opens, normal chests stay as they are, but trapped chests built by
  players look the same.
- **`head` / `model`** – gifts spawn as barrels under the look (a chest lid would poke through).
  A broken gift drops a gift item with the look as its icon; placed again it becomes a
  decoration gift: a barrel with the look that never expires and stays after `/xmas off`.
  Keep `scale` a little above 1 so the barrel does not shine through.

### Decoration items (`config.yml` → `decoration.models`)

```yaml
decoration:
  models:
    COOKIE: "christmasseason:gingerbread"
    MELON_SLICE: "christmasseason:candy_cane"   # add MELON_SLICE to decoration.drops
```

The items stay what they are and keep the model in the inventory. Items with a model cannot be
placed as blocks (a candle would lose its look), so pick a base item that fits: a food item
makes the decoration edible, e.g. a candy cane on `MELON_SLICE`.

### Resource pack models

`model` keys point to item model definitions (Minecraft 1.21.4+ format):

```
assets/christmasseason/items/elf.json         {"model": {"type": "minecraft:model", "model": "christmasseason:item/elf"}}
assets/christmasseason/models/item/elf.json   your model, e.g. exported from Blockbench
assets/christmasseason/textures/item/elf.png
```

---

## 🔧 Performance Tuning

### For Paper/Purpur:

Chunks are spread evenly over the interval; one chunk costs about 2 ms on the main thread.

**Standard (recommended):**
- `perTickBudget: 8` - 16 chunks per second, keeps up with flying players
- `tickIntervalTicks: 10` - New chunks are picked up every 0.5 seconds

**Weak Servers:**
- `perTickBudget: 4` - 4 chunks per second, safer with TPS issues
- `tickIntervalTicks: 20` - Every second

**Strong Servers:**
- `perTickBudget: 12` - 24 chunks per second
- `tickIntervalTicks: 10` - Every 0.5 seconds

### For Folia:

**Recommended (parallel threads!):**
- `perTickBudget: 25` - All chunks instantly
- `radiusChunks: 3` - Larger radius (7x7)
- `tickIntervalTicks: 20` - Very frequent updates

**Why?** Folia uses regionalized threads - each player gets their own timer!

---

## 📊 Performance Benchmarks

**Tested on Paper (1422 chunks):**
- **Biome Restore:** 17.8 seconds (99.86% success rate)
- **TPS:** Stable 18-20 TPS during `/xmas on`
- **Chunk Processing:** 12 chunks/tick = ~2 ticks (0.1s) for player bubble

**Folia Advantages:**
- Parallel chunk processing across regions
- No main thread blocking
- Better for 50+ players

---

## 🐛 Troubleshooting

### Problem: TPS drops on Paper
**Solution:** Reduce `perTickBudget` to 6 or increase `tickIntervalTicks` to 60

### Problem: Biomes don't change
**Solution:**
1. Check `/xmas status` - does it show `ON`?
2. Check `snowWorld: "world"` in config.yml
3. Are you in the correct world?

### Problem: Chunk stripes after `/xmas off`
**Solution:**
1. `/xmas on` - Reactivate ChristmasSeason
2. `/xmas biome set snowy_plains 2` - Repair manually
3. `/xmas off` - Restore (now with manual fixes)

### Problem: `/xmas biome set` doesn't work
**Solution:** The command only works when ChristmasSeason is active (`/xmas on`)

### Problem: Emergency backups after every restart
**Cause:** The server was stopped while the event was active - that is normal during the season.
**Solution:** Nothing to do. Only the newest three emergency backups are kept; `/xmas backup clear confirm` removes them. The startup only warns if the event is active and the snapshot database is missing - then restore one of them before `/xmas off`.

### Problem: Snow layers or ice remain after `/xmas off`
**Cause:** The restore only removes snow/ice where the *original* biome is not naturally snowy or icy (snowy_*, frozen_*, ice_*, grove, jagged_peaks). Snow in those biomes is natural and stays.
**Check:** stand on the spot and run `/xmas biome info` - it shows the original biome and whether it counts as naturally snowy.
**Note:** `/xmas storm off` now pauses the auto phases until `/xmas storm on` or the next reload.

### Problem: Custom biomes came back as plains
**Cause:** Snapshot taken with v2.3.0 or older (keys stored without namespace).
**Solution:** Update to v2.4.0 before `/xmas on`; existing old snapshots can be fixed with `/xmas biome fix-diff <backup>` only if a backup from a newer version exists.

---

## 🔄 Migration Guide

### From v2.7.1 to v2.8.0

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.8.0.jar`
3. **Start the server** - done! The new `appearance` keys (Wichtel, elves, snowmen, gifts) and `decoration.models` are added with the normal look

### From v2.7.0 to v2.7.1

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.7.1.jar`
3. **Start the server** - done! `/xmasgift` now only works in snow worlds

### From v2.6.0 to v2.7.0

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.7.0.jar`
3. **Start the server** - done! Optional new key `biome.exclude.biomes` keeps chosen biomes unconverted

### From v2.5.x to v2.6.0

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.6.0.jar`
3. **Start the server** - the event state (`active`) moves from `config.yml` to `data/state.yml` automatically; the old `active` line in `config.yml` is ignored from now on

### From v2.4.x to v2.5.0

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.5.0.jar`
3. **Start the server** - the `spawning`, `wichtel`, `elves` and `snowmen` sections move from `config.yml` to the new `mobs.yml` automatically, existing values are kept

### From v2.3.0 to v2.4.0

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.4.0.jar`
3. **Start the server** - done!

**Changes:**
- ✅ Config compatible - new optional sections: `schedule`, `advent`, `announcements`, `spawning`, `biome.exclude`, `biome.instantSnow`, `biome.convertAll`, `gifts.contents`, `gifts.effects`, plus keys `snowWorlds`, `biome.restore.removeSnowLayers/removeIce`, `wichtel.stealOnlyDecorations`, `*.maxNearPlayer`, `snowmen.lifetimeSeconds`, `elves.lifetimeSeconds/world`, `updateChecker.*`
- ✅ New commands `/advent`, `/xmas feature`, `/xmas stats`, `/xmas biome convert-all`; new permissions `xmas.advent`, `xmas.bypass.snowmen`
- ✅ Database compatible - new snapshots use namespaced biome keys, old ones are still read
- ✅ `api-version` raised to `1.21.3` (the real minimum since v2.3.0)
- ⚠️ Language files were reworked: delete `messages_en.yml`/`messages_de.yml` from the plugin folder if you never edited them, otherwise the bundled defaults fill in the new keys

### From v2.0.0 to v2.1.0

**Recommended for all Folia servers!** This update fixes critical thread-safety issues.

1. **Stop the server**
2. **Replace the JAR** with `ChristmasSeason-2.1.0.jar`
3. **Start the server** - done!

**Changes:**
- ✅ Config remains identical
- ✅ Database fully compatible
- ✅ Critical Folia fixes (no more crashes during `/xmas off`)
- ✅ Complete internationalization (all logs respect `language` setting)
- ✅ Fixed TPS drops on Folia with `perTickBudget` enforcement

### From v1.4.1

**Good news:** Version 2.1 is fully compatible!

1. **Stop the server**
2. **Replace the old JAR** with `ChristmasSeason-2.1.0.jar`
3. **Start the server** - done!

**Changes:**
- ✅ Config remains identical (optional: add `perTickBudget: 12`)
- ✅ Database compatible (SQLite automatically migrated)
- ✅ Same performance on Paper as v1.4.1
- ✅ Bonus: Now works on Folia too!

---

## 📝 Changelog

See [CHANGELOG.md](CHANGELOG.md) for detailed version history.

**v2.8.0 Highlights:**
- 🎨 Custom looks for Wichtel, elves, snowmen and gifts (head texture or resource pack model), gift items and decoration gifts, example resource pack
- ⛄ Snowmen no longer attack creepers
- 🐛 Fixes for datapack biomes, gift chests, Wichtel spawns and Folia

**v2.7.1 Highlights:**
- 🐛 Bug fixes for `/xmas biome set`, `convert-all`, `fix-diff` and gift loot; less server load from hoppers and chunk loading

**v2.7.0 Highlights:**
- 🏜️ `biome.exclude.biomes` keeps chosen biomes (e.g. a desert) unconverted
- 🧹 Restore also removes snow and ice under vines, lily pads and ladders, under later builds and in unloaded neighbouring chunks

**v2.6.0 Highlights:**
- ❄️ Natural snow next to converted chunks stays after `/xmas off`
- 🎁 Gifts, decorations and mobs spawn on snowy ground again; gift chests no longer drop their loot or leave snowy ground behind
- 🔄 Remaining lifetimes survive restarts; event state in `data/state.yml`, `/xmas feature` no longer rewrites config.yml
- ⚡ Adaptive budget on by default
- 🧵 Fabric/Quilt version available: [ChristmasSeason-Fabric](https://github.com/BoondockSulfur/ChristmasSeason-Fabric)

**v2.5.x Highlights:**
- 🧝 Wichtel pranks, helpful elves, player opt-out, `mobs.yml`
- 🕳️ Cave biomes reaching the surface turn wintry; chunks skipped by fast players are converted later

**v2.4.0 Highlights:**
- 🔥 Backups are complete again (WAL checkpoint before every copy - timestamp and emergency backups silently lost the newest chunks before)
- 🔥 Custom/data-pack biomes restore correctly (namespaced snapshot keys)
- 🔥 `/xmas biome compare` and `fix-diff` no longer touch the world from an async thread
- 🔄 Restart/reload-safe tracking of gift chests, decorations and event mobs
- 🧹 Emergency backups rotated (max 3); chunk loads no longer bypass the per-tick budget
- 🧝 Wichtel/elves only collect decoration items (never player drops); safer hopping
- 🌐 All code comments, Javadoc and messages in English (German language file included)
- 📅 Schedule, advent calendar, multiple snow worlds, exclusion zones, instant snow, whole-world conversion, weighted loot, runtime feature toggles, gift statistics, PlaceholderAPI and API events

**v2.1.0 Highlights:**
- 🔥 **CRITICAL:** Fixed Folia crashes during `/xmas off` (thread-safety violations)
- 🔥 **CRITICAL:** Fixed TPS drops to 16 on Folia (proper `perTickBudget` enforcement)
- 🔥 **CRITICAL:** Fixed `/xmas biome set` not creating snapshots correctly
- 🌐 Complete internationalization (all 68+ log messages now respect `language` setting)
- 🔄 Automatic chunk retry mechanism (fixes "missing chunks" issue)
- ✅ Fixed client-side biome caching after `/xmas off`

**v2.0.0 Highlights:**
- 🎄 Multi-Platform Support (Paper/Purpur/Folia)
- ⚡ Chunk Queue System (prevents TPS spikes)
- 🐛 Race Condition Fixes (biome set, restore)
- 🚀 2x faster biome updates (perTickBudget: 12)
- 🔧 Improved cache management

---

## 📜 License

**MIT License**

Copyright (c) 2025 Boondock_Sulfur

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

---

## 🎯 Developer Notes

### Dependencies:
- **Paper API** 26.1.2.build.72-stable (one JAR covers 1.21.3+ and 26.x, api-version 1.21.3)
- **FoliaLib** 0.4.3 (shaded & relocated)
- **SQLite JDBC** 3.45.0.0 (shaded)

### Build:
```bash
mvn clean package
```

### Scheduler Usage:
```java
FoliaSchedulerHelper scheduler = new FoliaSchedulerHelper(plugin);

// Global Task (Weather, etc.)
scheduler.runGlobalTask(() -> { ... });

// Location-based Task (Chunks, Blocks)
scheduler.runAtLocation(location, () -> { ... });

// Entity-based Task (Mobs, Items)
scheduler.runForEntity(entity, () -> { ... });
```

---

**Have fun with ChristmasSeason! 🎄❄️**
