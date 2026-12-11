# Frostbound (Fabric 1.21.1)

A collection of winter features, built as one mod split into **modules**. Each module can be switched off in `config/frostbound.json` (restart needed):

```json
{
  "modules": { "environment": true, "frozenMobs": true, "ice": true, "christmas": true, "noThirst": true },
  "environment": { "coldBiomesOnly": true },
  "campfire": { "warmthRadius": 7.0, "warmthHeight": 3, "showWarmthRing": true },
  "christmas": { "presents": { "frozenMobsWeight": 30, "giftWeight": 35, "coalWeight": 20, "explodeWeight": 15, "...": "see Christmas" } },
  "iceBalls": { "damage": 3.0, "weakToIceMultiplier": 2.0, "slownessSeconds": 4, "slownessLevel": 2, "freezeWaterRadius": 2, "cooldownTicks": 10 },
  "conductivity": { "chance": 0.05, "damageMultiplier": 1.5, "radius": 1.5 },
  "frostTiers": { "coldArmor": 0.5, "frozenArmor": 0.5, "frozenToughness": 0.5, "coldDurability": 0.25, "icyDurability": 0.15,
                  "coldAttackDamage": 0.5, "frozenAttackDamage": 0.5 },
  "frostBonuses": { "snowstride": { "icy": 0.04, "frozen": 0.08 }, "...": "see Imbuement Table" },
  "habanero": { "wildMaxCelsius": -13.0, "spicySeconds": 120 },
  "insulation": { "flameExtractsForFull": 4 },
  "alphaWolf": { "health": 90.0, "initialPackSize": 7, "maxPackSize": 9, "...": "see Alpha Wolf" },
  "packInstinct": { "belowHealth": 8.0, "cooldownSeconds": 60.0, "...": "see Alpha Wolf" },
  "lifeSteal": { "healPerLevel": 0.1 },
  "markOfThePack": { "wolves": 2, "lifetimeSeconds": 30.0, "cooldownSeconds": 60.0 },
  "giantMushrooms": { "capHardness": 1.6, "hoeBlocks": { "wood": 1, "iron": 3, "netherite": 5, "...": "" }, "capCollapseBelow": 0.2, "...": "see Giant Mushrooms" },
  "dryCaves": { "generate": true, "temperature": "HOT", "compressedCoalBurnTicks": 8000, "blazeFollowRange": 20.0, "...": "see Dry Forested Caves" },
  "caveGear": { "firegladeArmor": 12.0, "scytheBreakPower": 6, "milestoneBlocks": 250, "netherBlade": { "...": "" }, "savannaBow": { "...": "" }, "iceBound": { "...": "" } },
  "visionDash": { "distance": 4.0, "cooldownSeconds": 6.0, "...": "see Cave progression" },
  "alchemy": { "sampleCosts": [3, 6, 9, 12, 18, 24, 30, 42], "sporeBase": 50.0, "sporeGrowth": 1.2, "...": "see Cave progression" },
  "locators": { "sporeRange": 6000, "sporeStageDistances": [6000, 3000, 1200, 400, 48], "compassRange": 128640, "compassDamage": 1.0, "...": "see Locators" }
}
```

| Module | What it does |
|---|---|
| `environment` | Only cold biomes generate, and every Overworld biome becomes a winter variant with its own temperature, snow, ice and colours |
| `ice` | Ice drops when mined with a pickaxe better than stone (iron or up, plus the copper pickaxe; tag `frostbound:ice_mining_tools`), no Silk Touch needed, and it no longer melts to water, packed and blue ice can't be crafted, blue ice doesn't generate, new ice textures |
| `frozenMobs` | Some hostile mobs spawn Frozen: tougher, slower, icy |
| `christmas` | Christmas tree clearings with surprise presents (needs DecorationX: Christmas; presents need Supplementaries) |
| `noThirst` | With Tough As Nails: its thirst is switched off and its thirst items are removed, so only temperature is left (see [No Thirst](#no-thirst-tough-as-nails)) |

Items like the **Ice Ball**, **copper gear**, the **Imbuement Table**, **habaneros**, the **Alpha Wolf** and its drops, **Giant Mushrooms** the **Dry Forested Caves** (with their mobs and Compressed Coal) and the **cave progression** (Fireglade, the mushroom tools, the Nether Blade, the Savanna Bow, the Vision Dash, the alchemy station) and the **locators** (the Wayward Spores, the Bone Compass) aren't a module: they're always there (so saved items never disappear), and `iceBalls` / `conductivity` / `frostTiers` / `frostBonuses` / `habanero` / `insulation` / `alphaWolf` / `packInstinct` / `lifeSteal` / `markOfThePack` / `giantMushrooms` / `dryCaves` / `caveGear` / `visionDash` / `alchemy` / `locators` in the config only set their balance (`dryCaves.generate` turns the biome off for new chunks).

**Required mods:** Fabric API and **Trinkets** (3.10+, which brings Cardinal Components API with it). Trinkets gives players the necklace slot the Mark of the Pack is worn in, and Frostbound adds an **Ability Scroll** slot of its own for the Vision Dash.

**Meant to be played with:** **Tough As Nails** (for temperature; Frostbound turns its thirst off, see the `noThirst` module) and **Farmer's Delight Refabricated** (its cooking pot turns [habaneros](#habanero-peppers-farmers-delight) into hot sauce and flame extract; without it the peppers still grow, but there's nothing to cook them in).

## Hearts and vessels

You start with **5 hearts** and can grow to **20**. Vessels are always available (they aren't a module). Hold right click to use one; letting go early cancels without using it up.

- **Frozen Flesh**: ice in the centre, rotten flesh above, below and to each side (makes 2). Frozen zombies, husks and drowned also drop it (35%, more with Looting) when the Frozen Mobs module is on.
- **Frozen Vessel**: 5 frozen flesh in a plus, 4 copper ingots in the corners. Thaws into you as a **Frozen Heart**: an ice heart drawn after your other hearts (golden hearts too). It takes damage before anything else, never heals, cracks when half gone and shatters when it breaks. It's lost on death. A cracked one can be mended with another vessel; a whole one can't be stacked. Golden apples still work as usual and stay gold. Void damage and `/kill` go straight past it.
- **Revitalized Vessel VI–XX**: a Frozen Vessel in the centre, surrounded by a material. Each gives one permanent heart, in order: VI gives your 6th heart, up to XX for your 20th. While you hold it, it beats faster and faster, then pops up on screen like a totem. The tooltip says whether it's ready, already used, or which vessel you need first. The materials get harder, so they work as a quest book:

| Vessel | Surround the Frozen Vessel with | Vessel | Surround the Frozen Vessel with |
|---|---|---|---|
| VI | 8 copper ingots | XIV | 8 blaze rods |
| VII | 8 iron ingots | XV | 8 ender pearls |
| VIII | 8 packed ice | XVI | 8 netherite scrap |
| IX | 8 gold ingots | XVII | 8 shulker shells |
| X | 8 amethyst shards | XVIII | 4 totems of undying (plus shape) |
| XI | 8 diamonds | XIX | 4 netherite ingots (plus shape) |
| XII | 8 emeralds | XX | 4 nether stars (plus shape) |
| XIII | 8 nether quartz | | |

Permanent hearts are saved on the player and kept through death. Blue ice isn't used because the ice module stops it generating.

## Winter Environment

Every Overworld biome keeps its ID and terrain but becomes a cold, snowy version of itself. The Nether, the End and cave biomes are left alone.

### Cold biomes only

New terrain only uses cold biomes: snowy plains, ice spikes, the taigas, groves, peaks and slopes, windswept hills, frozen rivers, cold and frozen oceans, plus Frostbound's own **Sparse Forest**. Every other vanilla biome is swapped for a cold one in the same spot of vanilla's climate grid, so the terrain (vanilla or Tectonic) stays the same; only the biome on it changes. Turn it off with `"coldBiomesOnly": false`.

| Removed | Generates instead |
|---|---|
| plains, sunflower plains, flower forest, savanna, savanna plateau, meadow | Sparse Forest |
| forest, birch forest, sparse jungle | taiga |
| old growth birch forest | old growth pine taiga |
| dark forest, jungle, bamboo jungle | old growth spruce taiga |
| swamp, mangrove swamp, wooded badlands | snowy taiga |
| desert, badlands, mushroom fields | snowy plains |
| eroded badlands | ice spikes |
| windswept savanna / cherry grove | windswept hills / grove |
| beach, river | snowy beach, frozen river |
| ocean, lukewarm, warm (and deep) | cold ocean / deep cold ocean |

**Sparse Forest** (`frostbound:sparse_forest`, −12 °C): open snowy land with occasional small oaks, flowers, pumpkins and grass. The only biome with horses and donkeys; rabbits and the usual farm animals spawn here too. It gets mineshafts, pillager outposts, ruined portals, trial chambers and strongholds like plains did; no villages for now.

Roughly what a new world looks like (sampled over 40 km, vanilla terrain): taiga 19%, Sparse Forest 18%, old growth taigas 8%, snowy plains 5%, snowy taiga 3%, ice spikes and mountains about 2%. Most of the rest is ocean and frozen rivers.

- Only **newly generated chunks** change. In an existing world, explored chunks keep their biomes, so there's a visible seam at the old border.
- Mods that bring their own Overworld biome list (e.g. Terralith) aren't affected. Tectonic only reshapes terrain, so it works.
- Structures that only spawn in removed biomes are gone from new terrain: plains/desert/savanna villages, desert pyramids, jungle temples, witch huts, woodland mansions, warm ocean ruins. Taiga and snowy villages still spawn. The same goes for anything only found in those biomes, such as bamboo, cocoa, melons, cactus, pandas, parrots and camels.

| Band | Biomes | Winter °C | Water |
|---|---|---|---|
| Arctic | snowy plains/taiga/slopes/beach, ice spikes, grove, frozen & jagged peaks, frozen river/oceans | −20 to −30 | frozen solid (oceans: ice floes) |
| Boreal | taigas, windswept hills/forest, stony peaks & shore, cold oceans | −13 to −18 | frozen solid (oceans: ice floes) |
| Temperate | plains, forests, birch, dark forest, meadow, cherry grove, swamp, river, beach, ocean | −7 to −12 | frozen solid (oceans: ice floes) |
| Mild | jungles, savannas, mangrove swamp, mushroom fields, lukewarm oceans | −3 to −6 | frozen solid (oceans: ice floes) |
| Dry | desert, badlands, warm ocean | −1 to −2 | frozen solid (warm ocean: stays open) |

- **Snow everywhere:** it snows instead of raining, snow builds up, and grass turns snowy. Each band has its own colour palette (grass, foliage, water, sky, fog).
- **Snow on plants:** snow settles *into* short grass, ferns, flowers, dead bushes, saplings, mushrooms, sweet berry bushes, pink petals and the bottom of tall plants, instead of leaving holes around them. These plants have a `snowy` block state, and the snowy version draws a thin snow layer around the plant. Breaking it gives the plant as normal. Modded plants that extend these vanilla plant types get it too. **With Snow! Real Magic installed this turns itself off** and Snow! Real Magic handles snow in plants instead (plants then get no `snowy` state from Frostbound).
- **Water:** "ice floes" uses vanilla's frozen-ocean pattern, so about half is open water (it rains over the open patches). The warm ocean never freezes, though snow still falls on it (only relevant in old chunks or with `coldBiomesOnly` off).
- **Wildlife:** snow foxes, white rabbits and cold frogs everywhere. Strays join skeletons outside the arctic. Mushroom fields stay free of monsters.

### Animals

Food animals live in the forests and goats in the harsh land (`environment/WinterWildlife.java`):

| Biomes | Animals |
|---|---|
| Sparse Forest | farm animals, rabbits, and the **only horses and donkeys** (taken out of every other biome, including old chunks of plains and savanna) |
| taiga, snowy taiga, old growth taigas, windswept forest | sheep, cows, chickens, pigs, wolves, rabbits, foxes (vanilla) |
| grove | sheep and **goats** (herds of 2–4), plus vanilla's wolves, rabbits and foxes |
| snowy plains | **goats**, plus vanilla's rabbits and polar bears |
| windswept hills, windswept gravelly hills | **goats** and llamas: no sheep, cows, chickens or pigs |
| snowy slopes, frozen and jagged peaks | goats (vanilla) |
| ice spikes | desolate: only vanilla's rabbits and the odd polar bear |

**Goats** are the food of the harsh biomes:
- They drop **1–2 mutton** (cooked if they die burning, up to +1 per Looting level), like sheep. Babies drop nothing.
- **They ram whatever hurts them** instead of running away. The goat backs off 4–7 blocks in a straight line, lowers its head for a second with the prepare-ram sound (your cue to step aside), then charges: 1 heart and a hard knockback, half the knockback through a shield. After a ram it calms down, so each ram takes another hit to set off. A goat forgets its attacker 10 s after the last hit, or once it's more than 24 blocks away. Creative and spectator players are left alone, and in Peaceful the charge doesn't hurt players (as with vanilla rams).
- Vanilla's own rams (now and then, at any mob or player nearby) are unchanged, and so are screaming goats.
- Config: `goats.retaliate` (true) and `goats.grudgeSeconds` (10).
- **Modded biomes** get a winter version automatically, based on how warm they originally were.
- **Existing worlds:** snowfall, freezing and colours apply straight away. Snow builds up on old chunks during snowfall.

### Temperature mods (Tough As Nails)
- Every Overworld biome is in `toughasnails:cold_biomes`. Tough As Nails checks cold before neutral, warm and hot, so this overrides its own defaults.
- Known limitation for now: biomes Tough As Nails already lists as `icy_biomes` (the snowy ones) stay icy, because it checks icy first.
- Every biome's vanilla temperature is `0.15 + °C / 40`, so mods that read vanilla temperature get the same winter values.
- For code: `FrostboundClimate.getCelsius(biome)` and `FrostboundClimate.isArctic(biome)`.
- In Tough As Nails, being *cold* does no harm; only *icy* freezes you. Night, snowfall, being wet and high altitude each push you one step colder. Caves (below Y=50) always count as neutral, except the [Dry Forested Caves](#dry-forested-caves), which are Hot.

## No Thirst (Tough As Nails)

Frostbound is played with Tough As Nails for its temperature, but not its thirst. With TAN installed and the `noThirst` module on (the default):

- **Thirst is off:** no thirst bar, no drinking from water, no thirst effects or slower healing. It's forced off whatever `config/toughasnails/thirst.toml` says (that file still reads `enable_thirst = true`; ignore it). Works on servers too: TAN syncs its config to players and the switch applies on both sides.
- **Thirst items are gone:** every canteen (leather, copper, iron, gold, diamond, netherite; empty, water, dirty and purified), the dirty and purified water bottles, the seven juices, the **Water Purifier** and the **Rain Collector**. They can't be crafted or purified (any recipe that makes one is dropped, data packs' too, and so is every water purifier recipe), they're out of the creative tabs, and the wandering trader never offers juice (it picks another trade instead).
- **Water Cleansing** (an enchantment that only goes on canteens) is taken out of the loot and trade tags, so its books stop turning up, and its book is out of the creative tabs.
- **Kept:** all of TAN's temperature content: thermometer, temperature gauge, thermoregulator, wool and leaf armour, ice cream, Charc-Os, Thermal Tuning, the climatologist and its houses.
- **Existing worlds:** the items stay registered (another mod's items can't be unregistered), so any already in a chest or inventory stay there (with thirst off they do nothing for you). No new ones can be made or found.
- Without Tough As Nails the module does nothing. Set `"noThirst": false` to get TAN's thirst back.

## Christmas

Built from other mods' blocks, so it only loads when they're installed (all data is in the built-in pack `resourcepacks/christmas`):

| Needs | For |
|---|---|
| **DecorationX: Christmas** | the module at all (without it nothing is added) |
| **Supplementaries** | the presents you can open (without it the trees come without them) |

**Christmas tree clearings** (`frostbound:christmas_tree`): a DecorationX Grand Christmas Tree (classic, multicolour, silver & blue or white frost, picked at random) on a round patch of snow, with five Supplementaries presents "from Santa" around it, three DecorationX present piles, two Christmas lanterns and a snowman. They're rare: at most one per 36×36 chunks (about 580 blocks), and only in Sparse Forest, taigas, snowy plains and groves. Snow never settles on the tree, the presents or the lanterns (they're in `minecraft:snow_layer_cannot_survive_on`), only on the floor around them.

**Presents:** right-click one of the tree's Supplementaries presents once and one of these happens:

| Outcome | Chance | What happens |
|---|---|---|
| Frozen mobs | 30% | the present bursts and 1–3 Frozen mobs (zombie, skeleton, spider or stray) climb out |
| Gift | 35% | one decent item pops out (see below) |
| Coal | 20% | one lump of coal |
| Explosion | 15% | it starts hissing and smoking, then explodes 2 seconds later (strength 2, a bit weaker than a creeper) |

A message above the hotbar says which it was. Presents players wrap themselves open normally.

All of it is set in `config/frostbound.json` under `christmas.presents` (restart to apply): `frozenMobsWeight`, `giftWeight`, `coalWeight`, `explodeWeight` (relative chances; 0 turns one off), `minMobs`/`maxMobs`, `frozenMobs` (list of mob IDs), `fuseTicks` (20 = 1 second) and `explosionPower` (creeper 3, TNT 4).

**Gifts** come from `data/frostbound/loot_table/chests/christmas_present.json` (override it with a data pack to change them): iron, gold, emeralds, diamonds, lapis, golden apples, ender pearls, experience bottles, an enchanted book, pickaxe or bow, a saddle, name tag or diamond horse armour, fireworks, and things a cold-only world lacks (sugar cane, melon seeds, cocoa beans). Rarely a snow globe, music box or music disc.

Try it: `/locate structure frostbound:christmas_tree`, or `/place structure frostbound:christmas_tree` where you stand.

## Frozen Mobs

| | Effect |
|---|---|
| Speed | −35% movement |
| Health | +75% max health (they spawn at full health) |
| Damage | ×1.5 on everything they deal: melee, arrows, creeper blasts |
| Frostbite | Their hits give you Slowness I (3s) and frost your screen edges |
| Weakness | Take ×2 fire/lava damage |
| Heft | +30% knockback resistance |
| Drops | 1–2 ice, 0–3 snowballs, 0–2 ice balls, rare packed ice (Looting boosts all of these) |
| Visuals | Shiver (the powder-snow shake), pale ice-blue tint, drifting snowflakes, shatter on death |

Spawn chance: **8%** normally, **30%** in arctic biomes (≤ −20 °C). Mobs that can roll Frozen: zombie, zombie villager, husk, drowned, skeleton, spider, cave spider, creeper, slime, witch, pillager, vindicator.

## Ice Balls

`frostbound:ice_ball`, in the Combat tab next to snowballs. Stacks to 16. Right-click to throw it like a snowball (same arc and speed), with a half-second cooldown. It shatters into ice chips and snowflakes on whatever it hits:

| Hits | What happens |
|---|---|
| A mob or player | 3 damage (1½ hearts), Slowness II for 4 s, frosted screen edges (no freeze damage), and puts them out if they're burning |
| Blaze, magma cube, strider | double damage (the tag `frostbound:weak_to_ice`) |
| A Frozen mob | takes the damage, but it's made of ice: no Slowness, no frost |
| Still water | freezes a disc of frosted ice (radius 2) on the surface, like Frost Walker. A quick bridge over open water; it melts again in daylight |
| Fire, a lit campfire or candle | puts it out, like a water splash potion |

- **Dispensers** fire them, so they work in traps.
- **Crafting:** an ice block surrounded by 4 snowballs (plus shape) makes 4 ice balls. Unlocks in the recipe book once you pick up ice.
- **Drops:** Frozen mobs drop 0–2.
- **Balance:** `iceBalls` in `config/frostbound.json` (restart to apply): `damage`, `weakToIceMultiplier`, `slownessSeconds` (0 turns it off), `slownessLevel` (1 = Slowness I), `freezeWaterRadius` (0 turns it off), `cooldownTicks` (20 = 1 second).

Try it: `/give @s frostbound:ice_ball 16`.

## Fire Starting

The first way to get warm, before flint and steel.

- **Fire Starter** (`frostbound:fire_starter`, Tools tab): two sticks, crafted anywhere (even the 2×2 grid). 5 durability.
- **Campfire Base** (`frostbound:campfire_base`, Functional Blocks tab): any four logs that burn, in any arrangement, so it fits the 2×2 inventory grid. An unlit campfire; breaks with an axe and drops itself.
- **Wood blocks** (bark on all sides, plain and stripped) now come from the **stonecutter**, 1 log → 1 wood. Vanilla's 2×2 Wood recipe would clash with the campfire base, so it's switched off (`data/minecraft/recipe/*_wood.json`). Nether stems still make hyphae the vanilla way, since they don't burn.

Hold right-click with the fire starter on a campfire base (or any unlit campfire, such as one an ice ball put out) and a bar appears under the crosshair. A marker sweeps back and forth; left-click while it's over the green. Each hit fills a pip, moves the green zone and speeds the marker up a little. **Three hits in a row** light the fire (the base becomes a lit vanilla campfire, facing the same way) and cost 1 durability. **A miss** costs 1 durability and resets the streak. Letting go of right-click or looking away ends the attempt (the streak resets, durability spent stays spent). A perfect run gets 5 fires out of one fire starter.

The client draws the bar and judges each click; the server keeps the streak, takes durability and lights the fire (`com.frostbound.campfire`, `client.campfire.FireStarterMinigame`).

Try it: `/give @s frostbound:fire_starter` and `/give @s frostbound:campfire_base`.

### Warmth (with Tough As Nails)

A lit campfire warms you (one step on Tough As Nails' scale) anywhere within **7 blocks** of it: a circle round the fire, from 3 blocks below it to 3 above. Standing on the 7th block straight out still counts; 5 and 5 on the diagonal (7.1 away) does too. A soul campfire doesn't warm (TAN counts it as cooling), and nor does an unlit one.

- **The ring:** a soft orange ring on the ground round every lit campfire near you marks the edge of the warm area. It follows the ground (up a step, over snow), glows brighter while you're inside and fades out as you walk away (gone 12 blocks past it). Switch it off in **Options → Video Settings → Campfire Warmth Ring** (the last button; changes apply at once and are saved in `config/frostbound.json` as `campfire.showWarmthRing`). Without Tough As Nails campfires don't warm anything, so there's no ring and no button.
- **Why it's a circle:** on its own Tough As Nails finds heat by spreading out through the air round you `near_heat_cool_proximity` steps (8), which reaches a campfire 7 blocks straight out but only 3 or 4 blocks out on the diagonals, and a fire 7 blocks overhead. Frostbound takes campfires out of that search and puts in the one inside the circle (`mixin/campfire/TemperatureHelperImplMixin`), so the warm area is exactly what the ring shows. Other heat sources (fire, lava, lanterns, magma) still work TAN's way. Unlike TAN's search, a wall doesn't block a campfire's warmth.
- **Which blocks:** the tag `frostbound:warming_campfires` (`minecraft:campfire`; a data pack can add more, lit ones only if they have a `lit` property).
- **Balance:** `campfire` in `config/frostbound.json`: `warmthRadius` (7.0) and `warmthHeight` (3) need a restart; `showWarmthRing` doesn't. The radius is read on each side, so on a server keep the players' copy the same as the server's or the ring won't match.

Try it: place a campfire, light it, and watch the thermometer or TAN's temperature gauge as you walk across the ring.

## Copper Gear

Copper tools and armour from Minecraft 1.21.9 ("The Copper Age"), brought back to 1.21.1 with the same stats, recipes and textures (the textures and the armour equip sound come straight from the 1.21.10 game files). They're `frostbound:` items, so `/give @s frostbound:copper_sword`.

| Item | Stats | Recipe |
|---|---|---|
| Copper Sword | 5 damage, 1.6 speed, 190 durability | like any sword, with copper ingots |
| Copper Axe | 9 damage, 0.8 speed | like any axe |
| Copper Pickaxe, Shovel, Hoe | mine what stone mines **plus iron ore** (diamond/gold/redstone no), dig speed 5 | like any tool |
| Copper Helmet / Chestplate / Leggings / Boots | 2 / 4 / 3 / 1 armour, durability 121 / 176 / 165 / 143 | like any armour |
| Copper Horse Armor | 4 armour | not craftable: found in dungeons, desert and jungle temples, nether fortresses, strongholds, end cities and village weaponsmiths (as often as iron horse armour) |
| Copper Nugget | | 1 ingot ↔ 9 nuggets; smelting or blasting copper gear gives a nugget |

Copper sits between stone and iron, and **iron needs it**: stone (and wooden and golden) pickaxes can't mine iron ore, deepslate iron ore or raw iron blocks any more (they break them slowly and get nothing), so the early game goes wood → stone → copper → iron. The blocks are in the tag `frostbound:needs_copper_tool` (which also takes any modded ore in `c:ores/iron`), added to `minecraft:incorrect_for_stone_tool`. Copper lasts longer than stone (190 vs 131) and digs faster. Tools are repaired with copper ingots (tag `frostbound:copper_tool_materials`), armour can be enchanted and trimmed, and the copper pickaxe also mines ice when the ice module is on.

### Conductivity

Every copper tool has the **Conductivity** passive, shown at the top of its tooltip:

> <span style="color:#FFAA00">Conductivity</span>
> 10% chance to arc to mobs within 1.5<br>
> blocks of the target, for 90% damage.<br>
> Each mob hit can arc on in turn,<br>
> 5% weaker each link down the chain.

When you hit a mob in melee with a copper tool there's a 10% chance the hit arcs: every other mob within 1.5 blocks of the one you hit takes 90% of your hit's damage, with a crackle and a line of sparks. **It chains:** every mob it shocks rolls the same 10% to arc on from itself, to the mobs within 1.5 blocks of *it*, and so on with no limit, so a packed swarm can light up end to end. Each mob is shocked at most once per chain, and each link down the chain is **5% weaker** than the one before, all worked out from your original hit (90%, 85%, 80%..., never under 5%). The mob you hit takes its normal damage. One roll per swing (a sword's sweep doesn't roll again). It never hits you, your pets, your teammates, armour stands or other players (a mob holding a copper weapon can shock players). Deaths read "was electrocuted by".

- **Balance:** `conductivity` in `config/frostbound.json` (restart): `chance` (0.1 = 10%, 0 turns it off), `damageMultiplier` (0.9 = 90%, the first link), `chainFalloff` (0.05 = 5% less each link after), `radius` (blocks). The tooltip numbers follow the config.
- **Which weapons conduct:** the item tag `frostbound:conductive` (the five copper tools); a data pack can add any item.
- **Passives** are a small framework (`com.frostbound.passives`): each is a name, a colour, an item tag and a description, and the tooltip layout is shared. A description can be several short lines (`\n` in the lang string; each line is wrapped only if it's still too wide) and its numbers can carry a style (bold, a colour). See `CLAUDE.md` for how to add one.

Try it: `/give @s frostbound:copper_sword`, then `/summon pig` a few times close together and hit one (or set `chance` to 1 in the config to see it every hit).

## Imbuement Table

`frostbound:imbuement_table` (Functional Blocks tab, next to the smithing table): a smithing table that's been frozen over, with a snow cap and icicles, its wood turned a frozen navy, its tools turned to ice, and an ice grid set into the top with a darker centre. **Recipe:** a smithing table in the middle, ice on its four sides, iron ingots in the corners; it unlocks once you pick up ice. Mined with an axe.

Right-click it for a 3×3 grid like a crafting table's, with a result slot. The **centre slot takes armour and weapons** (helmets, chestplates, leggings, boots, turtle shells, modded armour; swords, axes, the mace and the trident; not horse armour, elytra, tools or bows). **Cold, Icy and Frozen are for armour only**; weapons go in the centre for [add-ons](#add-on-slots). It's darker and set apart from the eight outer slots by a small gap. Shift-click puts armour or a weapon in the centre and anything else around it. Whatever's left in the grid comes back to you when you close it. Taking the result uses up the piece and the items around it.

### The menu

The screen is the table frozen over: a frosty panel with a snow cap and icicles, and a dark ice recess where snow drifts down behind the slots.

- **Working:** when the ring around the piece makes an upgrade, the eight outer slots light up in the new tier's colour, a wave of light running clockwise round them. The centre glows, the arrow fills with ice, and the tier it makes ("Icy ★★") shows over the result.
- **Imbuing:** taking the result throws a burst of frost out of the result box, and the ring flashes.
- **The tier ladder** along the bottom of the recess shows the path Cold → Icy → Frozen, each tier with its ring item (and how many per slot) and its stars. With armour in the centre, the tiers it already has are ticked, the next one pulses (Cold, Icy or Frozen alike) and the ones after are frosted over; with a weapon in the centre they're all frosted over. Hover a tier to see what goes around the piece and what it gives armour (with the config's numbers), and whether this piece is ready for it.

The panel is painted by `tools/ImbuementGuiTexture.java` (`java tools/ImbuementGuiTexture.java`); edit and re-run it rather than editing the PNG. The animation is in `client/imbuement/ImbuementScreen`.

### Cold, Icy and Frozen gear

Armour only: a weapon in the centre makes nothing from ice (it takes add-ons instead), and a weapon frosted before this rule keeps its tag but gets nothing from it.

| Tier | Put around the piece | Armour gets | Name |
|---|---|---|---|
| **Cold** | 1 ice in each of the 8 slots | +0.5 armour, +25% durability | <span style="color:#CDE7F2">Cold</span> Iron Chestplate <span style="color:#CDE7F2">★</span> |
| **Icy** (from Cold) | 4 packed ice in each slot (32) | +15% more durability (+40% in all) and its material's bonus | <span style="color:#A3C9DE">Icy</span> Iron Chestplate <span style="color:#CDE7F2">★</span><span style="color:#A3C9DE">★</span> |
| **Frozen** (from Icy) | 1 blue ice in each slot | +0.5 more armour (+1 in all), +0.5 toughness, the stronger bonus | <span style="color:#7FA7C6">Frozen</span> Iron Chestplate <span style="color:#CDE7F2">★</span><span style="color:#A3C9DE">★</span><span style="color:#7FA7C6">★</span> |

**How it looks:** frosty gear shows it, in the inventory, in your hand, on the ground and worn. A still frost pattern is laid over the item and the worn armour (drawn the way the enchantment glint is, so it sits only on the item and works alongside enchantments and trims), and it glistens slowly:

- **Cold:** a light sprinkle of pale rime specks.
- **Icy:** small frost crystals branching across it; worn, it now and then sheds a snowflake.
- **Frozen:** dense crystals over a faint icy sheen, a deeper blue; worn, it sheds snowflakes more often, with the odd glint.

(The frost textures are `textures/misc/frost_{cold,icy,frozen}.png`; the colours and glisten are in `client/imbuement/FrostRenderLayers`.)

In the tooltip the tier's name comes before the item's ("Frozen Iron Chestplate") in that tier's colour, and the stars after it, each a soft blue a little deeper than the one before (`FrostTier.starColor`; names in `frostbound.frost_tier.*` in the lang file). **Every bonus shows as a little (+x) in the tier's colour after vanilla's number**, so you can see what the frost added: "+8 Armor (+1)", "+2 Armor Toughness (+0.5)". Vanilla's number stays the item's own; the piece really gives both (a player in that Frozen chestplate has 9 armour). Frosty gear also always shows its durability, with the extra from frost: "Durability: 739 / 739 (+211)" (vanilla only shows durability with advanced tooltips, on a damaged item; with them on, the (+x) goes on that line). The tier is stored on the item (`frostbound:frost_tier`, 1–3) and the stats are worked out from the config whenever they're needed, so they follow config changes and carry over when you smith a diamond piece into netherite. Enchanting, trims, repairs and the anvil all keep it.

**Blue ice:** with the `ice` module on, blue ice doesn't generate and can't be crafted, so Frozen needs blue ice from somewhere else (a wandering trader, another mod, or with the module off).

### Material bonuses (Icy and Frozen)

Each armour material gets one bonus, shown as a passive at the top of the tooltip, its name coloured after what it does: white Snowstride (snow), yellow Superconductor (electricity), blue Frostmail (protection), red Cold Iron (damage), pink Hearthgold (healing, like Regeneration), aqua Diamond Dust (frost), orange Quenched (fire, like Fire Resistance), dark aqua Tidefrost (water, like Water Breathing). Every bonus is **per piece worn and adds up**, and a Frozen piece counts the Frozen number, so a mixed set still works. The weaker materials get the more useful bonuses, so every set is worth imbuing:

| Material | Bonus | Icy / Frozen, per piece | Full set Icy / Frozen |
|---|---|---|---|
| Leather | **Snowstride**: faster on snow and ice (snow layers, snow blocks, powder snow, snowy grass, any ice) | +4% / +8% speed | +16% / +32% |
| Copper | **Superconductor**: any melee hit, with any weapon, can arc like Conductivity (the chain rolls the same chance) | 1.5% / 3% chance | 6% / 12%, plus the copper weapon's 5% |
| Chainmail | **Frostmail**: less damage from arrows, tridents and other projectiles | −5% / −10% | −20% / −40% |
| Iron | **Cold Iron**: more melee damage to undead (zombies, skeletons, strays, ...) | +4% / +8% | +16% / +32% |
| Gold | **Hearthgold**: heals half a heart every 20 s / 10 s, each piece on its own | | half a heart every 5 s / 2.5 s (like Regeneration I) |
| Diamond | **Diamond Dust**: melee attackers take part of the damage back as frost ("was frozen solid trying to hurt") | 5% / 10% | 20% / 40% |
| Netherite | **Quenched**: less fire and lava damage | −6% / −12% | −24% / −48% |
| Turtle shell | **Tidefrost**: the helmet's Water Breathing lasts longer | +10 s / +20 s | (helmet only) |

- **Balance:** `frostTiers` (armour, toughness and durability per tier) and `frostBonuses` (each bonus as `{ "icy": ..., "frozen": ... }`; Hearthgold and Tidefrost are in seconds) in `config/frostbound.json`. The tooltips follow the config.
- **Which items have which bonus:** item tags `frostbound:snowstride`, `superconductor`, `frostmail`, `cold_iron`, `hearthgold`, `diamond_dust`, `quenched`, `tidefrost`. A data pack can give modded armour a bonus; any armour can be imbued for the stats. **Which weapons go in the centre (for add-ons):** `frostbound:imbuable_weapons` (swords, axes, the mace, the trident).
- Code: `com.frostbound.imbuement` (`FrostTiers` the tiers, recipes and stats, `FrostBonuses` the bonuses, `ImbuementTableBlock` the block, `ImbuementScreenHandler` the menu), `mixin/imbuement` (stats, the (+x) on attribute lines, damage), `client/imbuement` (the animated screen, stars and the durability line, frost layers, snowflakes), `mixin/imbuement/client` (frost on items and worn armour).

Try it: `/give @s frostbound:imbuement_table`, `/give @s minecraft:iron_chestplate`, `/give @s minecraft:ice 8`, `/give @s minecraft:packed_ice 32`, `/give @s minecraft:blue_ice 8`. Or straight to a tier: `/give @s minecraft:leather_boots[frostbound:frost_tier=3]`.

### Add-on slots

Every piece of gear the table takes (armour and weapons) has **two add-on slots**, so you choose what each piece specialises in. Add-ons go in at the imbuement table: the gear in the centre and **one add-on item in any one outer slot**, the other seven empty. The ring glows in the add-on's colour, its name shows over the result, and taking the result uses up one add-on (its container, like flame extract's bottle, is left in its slot or handed to you) and puts it in the gear's next free slot. The same add-on can fill both slots, and then counts twice. A piece with both slots full takes no more. Add-ons sit beside the frost tier: an Icy piece stays Icy, and Cold/Icy/Frozen can still be added afterwards. Smithing into netherite, the anvil and enchanting keep them.

The slots show in the tooltip **under the stats** (after the attribute lines and the durability line, before the advanced tooltip's item id), one bracket pair per slot:

| Tooltip | Meaning |
|---|---|
| <span style="color:#AAAAAA">[ ] [ ]</span> | two empty slots (grey brackets) |
| <span style="color:#FFAA00">[🔥]</span> <span style="color:#AAAAAA">[ ]</span> | flame extract in the first slot (gold brackets round its icon) |
| <span style="color:#FFAA00">[🔥] [🔥]</span> | flame extract in both |

| Add-on | Goes on | What it does |
|---|---|---|
| **Flame Extract** | armour | **Insulation**, see below |

- **Flame extract's insulation** (shown on the piece as the gold **Flame Lined** passive, "25% insulation"): each flame extract in the armour you wear is a quarter of full insulation, so it takes **four**: one in each piece of a full set, or both slots of just **two** pieces. Partly insulated, powder snow freezes you that much slower (25% slower per extract). **Fully insulated, you can't freeze at all** (powder snow, a Frozen mob's Frostbite), and with Tough As Nails you're kept **one step warmer** (never pushed into Hot), like two pieces of warm clothing. Only worn armour counts. `insulation.flameExtractsForFull` in the config.
- The add-ons are stored on the item as `frostbound:addons` (a list of add-on ids, in slot order). The icons are glyphs in the `frostbound:addons` font (`assets/frostbound/font/addons.json`; the flame is `textures/font/addon_flame.png`, from `tools/HabaneroTextures.java`).
- **Adding an add-on (code):** `GearAddons.register(new GearAddon("<id>", () -> ITEM, "<glyph>", colour, fits))` as a constant on the class that implements it (see `addons/FlameExtract.ADDON`), a bitmap glyph for its icon in `font/addons.json`, the lang key `addon.frostbound.<id>`, a passive on the gear that has it (so the tooltip says what it does), the effect itself (`GearAddons.count(stack, addon)` / `countWorn(entity, addon)`), and GameTests.
- Code: `com.frostbound.addons` (`GearAddons` the slots, the component, the table match and the tooltip line; `GearAddon`; `FlameExtract` the insulation), `mixin/addons/InsulationMixin` (no freezing, slower freezing), `compat/TanTemperature` (the step warmer), `client/addons/AddonSlotTooltips` (the line under the stats).

Try it: `/give @s frostbound:flame_extract 4`, `/give @s minecraft:iron_chestplate`, or straight to a full piece: `/give @s minecraft:iron_chestplate[frostbound:addons=["flame_extract","flame_extract"]]`.

## Habanero Peppers (Farmer's Delight)

Habaneros grow wild in the **very coldest biomes**: the arctic and boreal ones, such as stony peaks, frozen and jagged peaks, snowy slopes, snowy plains, grove, taigas and the windswept hills. Not in the milder ones like forests, plains or meadows, and **never in ice spikes**, oceans, rivers or caves. "Very cold" is a winter temperature (`environment/WinterClimate`) of **−13 °C or colder** (`habanero.wildMaxCelsius`; biomes from other mods get theirs from how warm they were); the biome tag `frostbound:no_wild_habaneros` keeps them out of a biome anyway (ice spikes). They grow on the ground those biomes are made of (dirt, grass, stone, gravel, calcite, snow blocks: `frostbound:wild_habanero_grows_on`), in small patches.

- **Wild Habanero** (`frostbound:wild_habanero`): a frosted bush with orange peppers. Breaks instantly; drops 1–2 **Habaneros** (more with Fortune) and, half the time, **Habanero Seeds**. Shears take the bush itself.
- **Habanero Seeds** grow on farmland like wheat (4 stages: sprouts, leaves, white flowers, ripe orange peppers) and give 1–2 peppers (Fortune helps) and seeds back. A habanero crafts into a seed. Villagers plant them, bees grow them.
- **Hot Sauce**: **two habaneros** in Farmer's Delight's **cooking pot** over heat (a stove, or anything else FD counts as heat), served into a **glass bottle**. Craft it (shapeless, anywhere in the grid) with **any savory dish** to make the dish **Spicy**; the bottle comes back. Savory dishes are the tag `frostbound:savory_dishes`: cooked meats and fish, baked potatoes, stews and soups, Farmer's Delight's meals (`farmersdelight:meals`), sandwiches, wraps, dumplings and the like (not sweets). A spicy dish shows the red **Spicy** passive: "Warms you up for 2 minutes once eaten." Eating it gives the **Spicy** effect for **2 minutes** (`habanero.spicySeconds`): with Tough As Nails you're one step warmer (never pushed into Hot), and frost thaws off you, so powder snow takes twice as long to freeze you. A dish can only be spiced once.
- **Flame Extract**: cooked in a **pot of lava**. Right-click a cooking pot with a **lava bucket** and the lava goes into the pot (the bucket comes back empty) instead of its menu opening; lava pops and crackles out of it now and then, and its menu shows a **lava bucket next to the fire icon** (hover it for what it's for). Then cook **three habaneros** in it over heat, served into a glass bottle. Each flame extract uses the lava up, so pour in a new bucket for the next one. While it holds lava the pot cooks nothing else (no stews in lava), and flame extract only cooks in lava. An empty bucket takes the lava back out; breaking the pot loses it. Flame extract is an armour **add-on** for insulation (see [Add-on slots](#add-on-slots)). Fireproof.

The two cooking recipes (`data/frostbound/recipe/cooking/`) only load when Farmer's Delight is installed (`fabric:load_conditions`). Recipe viewers show flame extract as just three habaneros: the lava is the pot's, not an ingredient. Frostbound doesn't compile against Farmer's Delight; the lava pot hooks only FD's own method names, which are the same in every 1.21.1 build, so any 1.21.1 Farmer's Delight Refabricated works (checked against 3.2.8 and 3.3.6). Habanero items are also in `c:crops/habanero` and `c:seeds/habanero`, and the wild bush in `farmersdelight:wild_crops`.

- Code: `com.frostbound.habanero` (`Habaneros` registers everything and picks the biomes, `HabaneroCropBlock`, `WildHabaneroBlock`, `SpicyDishRecipe`, `SpicyEffect`, `LavaPots` the lava pot and its right-click), `mixin/habanero` (`LivingEntityEatMixin` eating a spicy dish; `CookingPotBlockEntityMixin` the pot's lava: which recipes it cooks, using it up, sending it to clients, the lava pops; `BlockEntityLavaMixin` saving it; `client/CookingPotScreenMixin` the lava bucket in the menu). Worldgen: `worldgen/configured_feature` and `placed_feature/patch_wild_habaneros.json` (how many and how often).
- Art: `tools/HabaneroTextures.java` paints the pepper (diagonal like vanilla's carrot, shaded in Farmer's Delight's style), seeds, crop stages, wild bush, the hot sauce bottle (red cap, label), the flame extract flask (a glowing core in a corked round flask), the Spicy icon and the add-on flame. Run it like the Alpha's (`java tools/HabaneroTextures.java ~/.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar`) rather than editing the PNGs.

Try it: `/give @s frostbound:habanero 16`, `/give @s farmersdelight:cooking_pot`, `/give @s farmersdelight:stove`, `/give @s minecraft:lava_bucket` (right-click the pot with it), `/give @s minecraft:glass_bottle 4`, `/give @s frostbound:hot_sauce`, `/give @s minecraft:cooked_beef`. Find a wild one: `/locate biome minecraft:stony_peaks`, or `/place feature frostbound:patch_wild_habaneros` on stone or grass.

## Alpha Wolf

An early-game Overworld boss: a big black wolf with a frost-tipped ruff, a scarred eye and burning red eyes, in spiked armour, leading a pack. It's balanced for a player with **7 hearts**, **iron armour** and a **shield**, a **copper sword** and an **iron axe**, a **bow with 8 arrows** and some cooked mutton, and **no golden apples** (`/arena kit` in the dev arena gives exactly that), and it's about reading the pack's tells and using the den, not a huge health bar.

**Finding one: the Wolf Den.** An open, roofless ring of old mossy stone brick, about 34 blocks across (room for the whole fight to stay inside), in cold forests and plains (taiga, snowy taiga, snowy plains, the old-growth taigas, grove, Sparse Forest). It has:

- a stepped dais in the middle where the Alpha sleeps;
- eight thick pillars about 10 blocks out: some standing, with vines and a lantern on top, some broken stumps, and sometimes one fallen across the floor;
- an open ring of floor between the pillars and the wall, about 14 blocks out (rubble and bones at most);
- a broken wall, 1–3 blocks high, with gaps to walk in through;
- scattered bones and skulls, and a chest at the foot of a pillar.

The ground is levelled into a clearing around it.

**Where dens are:** in rings round the world's spawn, so the first Alpha is a short trip away but never on your doorstep: **one den 500–1000 blocks from spawn, two 1000–2000 out, then four in every 1000 blocks after that**, out to 30,000 blocks (115 dens). Each band's dens are spread round it, each in a cold forest or plains biome where one is near its spot (`frostbound:has_structure/wolf_den`), and a den shifts up to 96 blocks from its spot to find level ground above sea level, so it's always there (only open sea leaves one out). Spawn is the point vanilla picks it from, so the rings are centred on where you start. `/locate structure frostbound:wolf_den` finds them, or craft a [Bone Compass](#bone-compass). Only new chunks get the new placement: a world started before keeps the dens it already generated.

The pack is **asleep** when you find it: the Alpha curled up on the dais, ten wolves on patches of moss around it, eyes shut, snoring softly. **Walking through doesn't wake them; hitting any of them does**, even a blow that would kill a wolf outright (in phase 1 it goes down instead, see below). The Alpha lifts its head, gets up and howls, and the pack wakes in a ripple out from it (a growl each) and goes for whoever struck first. The boss bar appears and fills as the Alpha rises. The first hit of a sneak attack is free. Den wolves never despawn, and while asleep they slowly heal (0.5 hearts a second).

**Leaving:** the den doesn't hold the pack back: once woken it chases you wherever you go, and if it loses you mid-fight (out of sight for a moment) it picks you back up as soon as it sees you again. To get away, put **48 blocks** between you and the pack (or stay out of sight). After **10 s** with nothing to fight they walk home, each wolf to its own spot, and lie back down. The Alpha gets its reinforcements back for next time. Come back later to try again.

Or: `/summon frostbound:alpha_wolf` or the **Alpha Wolf Spawn Egg** bring an Alpha with a roaming pack, awake and without a den. It despawns when no player is within 128 blocks, unless name-tagged.

| | Alpha Wolf | Pack Wolf |
|---|---|---|
| Health | 200 (100 hearts: phase 1 barely touches it, see below) | 12 (6 hearts) |
| Bite | 5 (about 1¼ hearts through iron) | 3 (under 1 heart through iron) |
| Other | 1.5× size, armour 4, 60% knockback resistance, boss bar | |
| Pack | 11 wolves counting the Alpha, never more than 15 alive | |

Hostile and untameable: bones, food, sitting, breeding, collars, leads and wolf armour do nothing. Pack wolves are the local wolf's coat (never black) and look angry once awake.

The Alpha wears **spiked armour** of blackened iron rimed with frost: a brow plate and muzzle guard with spikes swept back from the cheeks, a riveted collar, spiked pauldrons, a plated saddle strapped round its belly with a ridge of ice-tipped spikes from its shoulders down its spine, and spiked bracers on its forelegs. The frosted ruff stays bare. It's a Blockbench model (`src/main/blockbench/entity/alpha_wolf_armor.bbmodel`) drawn over the wolf, following every pose (looks only: the Alpha's armour value is unchanged).

### Phase 1: the pack

The fight has three phases, split by two **hitches** on the boss bar (at two thirds and one third). In the first, the **Alpha doesn't fight**: it stays on its dais giving orders, and the job is to **bring down every wolf it started with**.

- **Wolves go down, not die.** A pack wolf at 0 health drops onto its side with a whimper, out of the fight: it can't be hurt, and it lies there breathing raggedly until phase 2 starts. Each one down takes its share of the bar to the first hitch (ten wolves: a tenth each); the last one down **starts phase 2**. A wolf one-tapped in its sleep goes down too, and wakes the pack.
- **An assault and a flank.** Five wolves press the attack: the ring close round you (4.5 blocks out), the turn-taking bites, the Pincer, Close the Ring, Hamstring and Shield Rip. The rest hold a **wider ring 8.5 blocks out**, turning the other way, and don't come in, unless you come within **3.5 blocks** of one: then it bites. As assault wolves go down, the nearest flankers step in to keep it at five.
- **The Alpha takes a tenth of the damage.** Hitting it barely moves the bar and never ends the phase. What a hit is for is its **howl**.
- **The howl** (10 s in, then every 22 s): it sits back and howls for **3.5 s**. The pack **doesn't** stop to join in: it keeps biting, so getting to the dais is the hard part. Unless you deal **8 damage** to the Alpha meanwhile (counted before the tenth: a copper sword hit and a bit, one iron axe hit, or an arrow and a hit), every standing wolf heals 0.25 hearts per wolf standing and **2 summoned wolves** arrive (never more than 4 alive). Cut it off and it tries again 12 s later.
- **Summoned wolves** are tinted **frost-pale** and shed snowflakes. They aren't needed to end the phase: they die as usual (no drops, no XP), and they're **gone when phase 2 starts**. Kill them if they're in the way; don't chase them.
- **Rebuff:** stay within 3.5 blocks of the Alpha for 0.75 s (outside a howl) and it drops into a snarl (0.7 s) and **swats you away**: 1 heart and a hard shove. Step back when it snarls. You can't camp on the dais waiting for the next howl.
- **Close the Ring** (12 s in, then every 16 s, with 3 or more of the assault round you): the Alpha **barks three times**, every assault wolf round you **crouches**, and a pale ring on the ground **closes in on you** from where they stand, following you. 0.4 s before they go it **stops** and turns into a **red ring** 1.6 blocks across. Then they **all leap at once**: still inside the red ring, you take **3 hearts** once. Step out once it turns red. They land together and stand **winded side by side** for 1.2 s: hit as many as you can.
- **Hamstring:** a bite from **right behind you** is a Hamstring. The tell is different: **belly to the ground, tail down** and a **deep snarl**, instead of a crouch with the tail high. If it lands, the wolf **latches on** where it bit: you're slowed hard (Slowness III) for 1.5 s, and the next wolf is sent in at once. **Hit it** to make it let go. One at a time across the pack, every 7 s at most. Watch your back, or keep a wall behind you.
- **Pull Down:** standing on a stump, a wall or a block doesn't get you out of reach. A wolf below leaps up to anything up to 4.5 blocks above it, bites, and **drags you off** towards where it jumped from.
- **Shield Rip:** hold a shield up at a wolf in front of you and its bite goes for the **rim**. The tell: crouched with its **head twisted sideways**, jaw thrust out, **teeth glinting** (white sparks at its jaw) and a sharp snarl. It tears the shield down for **5 s** (like an axe), drags you a step in, and the bite lands. One at a time across the pack, every 8 s at most. Lower the shield or step aside when you see it.
- **The last two wolves get desperate:** they bite about twice as often, and **won't be stared down**.
- **Pincer** and the turn-taking bites carry on as below.

When the last wolf goes down, phase 2 begins with an intermission (below). If the fight ends early (you get away), the downed get up and the summoned vanish; den wolves walk home with the rest.

**Who's coming:** any wolf on its way in to bite shows it before it crouches: its **mane bristles up**, its **tail lashes** and **breath puffs** from its jaws (faster once it crouches). A Hamstring's belly-crawl leaves a **low red haze**; a Shield Rip's jaw **glints**.

**Licking its wounds:** any wolf (the Alpha too) that goes **8 s without being hurt** heals (a pack wolf half a heart a second, the Alpha a heart), the Alpha never past the top of its phase. Backing off to wait for your hearts lets theirs come back too.

### Phase 2: the duel

**The intermission (8 s).** Nothing can be hurt. **"The Duel"** comes up on screen ("The pack falls back to hold the ring"), the world goes dark for a moment, and the Alpha **howls** over a **gong**. A **wave of frost** rolls out from the middle to where the ring will be, and the ring is drawn on the ground in pale frost 13 blocks out from the den's middle (inside the wall, outside the pillars). One by one the pack **gets up** (healed), each with a howl and a burst of snow, and walks out to take its place. The Alpha **leaps** from its dais into the **middle** and stands **watching you**, growling. Then it **rears up and roars**, a second gong ("Stay inside the ring!"), and the duel is on. Use the time to get back into the ring. The boss bar turns **blue** and reads "Alpha Wolf · The Duel".

**The ring.**
- The pack holds it, evenly spaced and turning slowly, each wolf **pacing its own stretch** back and forth, heads low and eyes on you. Ring wolves **can't be hurt** ("it isn't part of this fight": a puff of snow and a growl).
- Come within **3 blocks** of one (stepping back, or knocked there) and it **crouches and growls** (0.6 s), then bites.
- **Step outside** the ring and after half a second the Alpha **heals 3 hearts a second** (up to the first hitch), the ring wolves howl, and the edge glows red ("Outside the ring, the Alpha heals!"). Meanwhile it waits in the middle.
- **Arrows glance off** the Alpha (sparks and a clang). Bring a sword.

**The Alpha alone.** Its **hide is up**: from phase 2 on it takes **60%** of each hit (the phase is 66 health, about 110 damage's worth). It's fast: a big move every **2.5 s** (1.8 s once Bloodied), it paces **3.5 blocks** from you between attacks, and barely a second passes between its bites. Every move keeps the tell → action → recovery shape:
- **Bite combo:** the crouch and lunge as before, then straight into a **second bite** (a third once Bloodied), a short crouch and snap each, before it bounds out.
- **Pounce** (a 0.9 s tell in the duel, winded 0.7 s after), now able to **chain**: after landing it may go again at once (40% of the time, 70% once Bloodied) with a shorter tell (0.65 s, the red ring as before); the last one leaves it **winded for 1.2 s**.
- **Prowl** (every 8 s at most): instead of pouncing from where it stands, it **runs the inside of the ring**, low and fast with snow spraying, round to **behind you**, then pounces from there (0.7 s tell). Keep turning to track it.
- **Reach:** standing on something (a stump, a block, a pillar you built) gets you **pounced on from any height**.
- **Maul** (within 5.5 blocks; **breaks shields**; its own cooldown of **3.5 s**, halved if you keep a shield up, so it comes whenever it's ready and you're close): it **rears up on its hind legs**, **frost gathering on its forepaws**, for 0.75 s while a red ring (1.8 blocks) marks where they'll come down; the ring follows you, then **stops** 0.25 s before. It lunges a step and slams down: a **raised shield is torn down** for 5 s and still takes half of the **3½ hearts**; anyone else inside takes all of it and is thrown back. Then it stands **winded for 1 s**. Don't block it: step out of the ring.
- **Charge** (30% of its big moves at range, 60% once Bloodied): as below. It paces close, so the Charge is what you get for backing off. The den's pillars are inside the ring.
- **Bloodied** (below half health, partway through this phase): the roar, faster, more Charges, as below.

Damage stops at the second hitch.

### Phase 3: the Siphon

**The ring breaks.** **"The Last Stand"** comes up on screen ("It calls its pack in to feed: cut them down"), the world goes dark for a moment, a howl and a low gong. The Alpha goes to the middle and plants itself there, head low and jaws open, and the bar reads "Alpha Wolf · Feeding". **Nothing hurts it while it feeds.** Its pack **kneels** where it stood, front legs folded, heads bowed.

**The pack is called in.** One by one (the first after 2 s, then one every 1.6 s) a wolf whines and rises and **walks in** at a steady pace, head hanging, as if pulled (fast enough that some will get through), a **faint crimson thread** crawling from it to the Alpha. At the Alpha it kneels to wait its turn.

**The drain** (2 s each). The wolf at its jaws is held there, rigid and shaking, head thrown back. Two **crimson strands** twist out of its chest into the Alpha's mouth, pale motes of life drifting along them, a **heartbeat** thumping. Its **colour drains out**: its own coat fades to ash grey, ash flakes off it, and it sags and withers smaller. Then it **crumbles** into ash and snow.

**Cut them down.** The pack is **mortal again**. Kill a wolf on its way in, or even at the Alpha's jaws mid-drain, and the Alpha gets **nothing** from it. Every wolf you don't stop is a stack.

**What it feeds on, it becomes.** Each wolf it drains: it **rears back and swells** for a moment (a loud heartbeat, a crimson burst), then it's **bigger**, its coat **darker and redder**, **crimson veins** glow through its fur and pulse with its heartbeat, embers rise off it and red mist hangs on its breath. In numbers, per wolf: **+4% size** (and reach), **+1 bite damage**, **+6%** on its Pounce, Maul and Charge, **+3% speed**, **5% shorter** between big moves, and it takes **3% less** damage (from its duel's 60%, never under 30%).

When the pack's gone (or after 45 s, when any left scatter), it rises from the last of them and **roars**, another gong ("The Alpha fed on N of its pack"), and the **last duel** begins: every move it had in phase 2 (bite combo, chained Pounces, the Prowl, Maul, Charge), no ring to keep you in or wolves to bite you, arrows hit it again, at whatever strength it fed itself to. The bar reads "Alpha Wolf · The Last Stand". When it falls, the fight is won.

### Reading the fight

Every attack has a **tell** (a pose and a sound, and for the big ones a marker on the ground), then the **action**, then a **recovery** that's your opening. Nothing cuts a move off halfway.

- **Bite** (any wolf, up close)
  - *Tell (0.7 s):* it stops and **drops into a crouch** (front down, rear up, quivering), growls and kicks up the ground.
  - *Action:* one lunge and bite, then it **bounds back out**.
  - *Answer:* shield, sidestep, or hit it while it crouches. Or catch it before it gets there: a pack wolf whose gaze you **hold** as it runs in loses its nerve and slinks back with a snarl (see below).
- **Pincer** (the Alpha, with two wolves on opposite sides of you, 2.5–10 blocks out)
  - *Tell (1.3 s):* the Alpha stops, stands tall and **barks twice**; two wolves across from each other **drop into a crouch**, and a **pale line** runs along the ground from each to where it will land beside you. Each line follows you, then **stops** with a growl 0.4 s before its wolf goes.
  - *Action:* the first wolf **leaps**; 0.6 s later the second leaps from the other side. Each bites if you're still where its line ends.
  - *Answer:* step out from between the lines once the second one stops (dodging the first by stepping towards the second gets you bitten by it). Each wolf stands **winded** for 0.8 s after landing, and the Alpha stands and watches meanwhile: both are openings (the rest of the pack keeps biting, though).
- **Pounce** (the Alpha, 4.5–13 blocks away)
  - *Tell (1.2 s):* it crouches low with its rear swaying. A **red ring** (2.5 blocks) on the ground under you **follows you**, then **stops** with a snarl for the last 0.5 s.
  - *Action:* it leaps in an arc and slams down inside the ring: **6 damage** and knockback to everyone there.
  - *Answer:* step out of the ring once it stops, then hit the Alpha while it stands **winded** for 1 s after landing.
- **Bloodied** (the Alpha, once, below half health)
  - *Tell:* it **rears up on its hind legs**.
  - *Action:* it roars, and a ring of snow throws everyone within 5 blocks back. The pack growls, the boss bar turns **red**, embers drift from the Alpha's eyes, and it's **15% faster** from then on.
  - *Answer:* back off and get ready for the Charge.
- **Charge** (the Alpha once Bloodied, 6–16 blocks away, in a clear line)
  - *Tell (1.8 s):* it lowers its head like a bull and **paws the ground three times**. A **pale line** on the ground shows its path and where it would hit something. For the last 0.5 s it stops turning, with a snort.
  - *Action:* it runs the line at full tilt: **8 damage** and a big knockback if it hits you.
  - *Answer:* sidestep once it's locked on. Better still, **stand in front of a pillar or wall**: it runs into it and is **stunned for 3 s** (stars, head lolling), taking **1.5× damage** meanwhile.

The pack fights as one:

- **Together:** when any wolf picks a fight, the Alpha takes it up and every wolf joins in.
- **It surrounds you first:** on new prey nobody bites for about **1.5 s** while the pack fans out round you.
- **In a ring:** wolves without a turn to bite keep an **even ring** about 4.5 blocks out (4–5), spaced round you and turning slowly together, all the same way, **creeping with their heads low** and their eyes on you. Every few seconds a wolf in the ring **darts in** a couple of blocks with a snap and drops back (a feint: no bite, but it keeps you guessing). The Alpha paces just outside the ring, close enough to bite. The ring follows you: there's no gap to run through.
- **In turns (hit and run):** up to **3** pack wolves bite at once, and the Alpha decides who: each bite goes to the wolf **furthest behind you**. Turn round and the next bite comes from the new behind. After its bite a wolf bounds a few blocks back and is ready again in 1.5–3 s. Expect about a bite a second if you stand and take it.
- **Staring one down:** a pack wolf running in at you while you **hold its gaze** (look straight at it, within about 15° of the middle of your view, for 0.3 s; a glance as you turn doesn't count) breaks off, snarls, and slinks back to the ring to try again soon. Once only: the next time it calls your bluff and comes on (a bite resets it). The Alpha never flinches. You can only watch one way at a time, and the Alpha sends the wolf you aren't watching.
- **It gives the Alpha room:** while the Alpha is winding up a big move or carrying it out (the Pounce's crouch and leap, the Charge's windup and run, the roar, the Pincer's and Close the Ring's orders), no pack wolf starts a bite, and any wolf still running in or crouched to bite stands down (one already in the air still lands; the Pincer's two wolves aside). During those, watch the Alpha rather than your back. Once it's winded or stunned the pack is back on you, so the opening has to be taken under pressure.
- **The boss bar** names the phase: "Alpha Wolf · 10 of 10 wolves standing" (white) in phase 1, "Alpha Wolf · The Duel" (blue) in phase 2, "Alpha Wolf · Feeding" then "Alpha Wolf · The Last Stand" (purple) in phase 3. It turns red once the Alpha is Bloodied.
- **Phases:** the fight has three, split by two **hitches** on the boss bar (notches standing proud of it, at two thirds and one third of the Alpha's health; dark once passed). Damage stops at the next hitch, so no single hit skips a phase, and reaching one starts the next phase. Phases 1 to 3 are above. An Alpha that sleeps off a fight picks up in whichever phase its health is in.

The Alpha makes a big move every **4.5 s** of fighting, or every **3 s** once Bloodied (then 60% of them are Charges). Up close it bites instead. On top of those it orders a **Pincer** 8 s into a fight and then every **15 s**, whenever two wolves stand across from each other (at least 120° apart round you).

### Draining Bite

A pack wolf's bite that lands on a player (not blocked by a shield) applies **Drained**: **−2 max hearts for 10 s**. The lost hearts show as hollow, dark, slowly pulsing hearts at the end of the health bar, with a heartbeat and a crimson mist on the bite, and a dark red status effect with its own icon. When it ends (or milk cures it, or you die) the max health comes back; health you lost stays lost.

It can't pile up: a bite while Drained neither stacks nor extends it, so you're never down more than 2 hearts, and never for more than 10 s after the bite that started it. It works with vessel hearts (it's a modifier on top of them) and leaves the Frozen Heart alone.

### Enrage

When a pack wolf dies, every living wolf (reinforcements included) gets **Strength I for 1 s** and may lunge again at once, with angry sparks and a growl. Deaths close together refresh it, never stack or lengthen it. The Alpha's own death isn't an Enrage.

### When the Alpha dies

The den is **cleared**: a [Bone Compass](#bone-compass) bound to it crumbles, and new ones look for another den.

The pack breaks: every wolf stops fighting, whines and **runs from the nearest player**, and vanishes in a puff of snow once no player is within 24 blocks (or after 10 s at most). They can't be drawn back into the fight, even if hit. A pack that loses its Alpha some other way (despawned, or not found for 10 s) scatters the same way.

### Drops

| Drop | From | Chance |
|---|---|---|
| **Alpha Hide** | the Alpha | 8–12, always |
| **Mark of the Pack** | the Alpha (killed by a player) | 10% (+2% per Looting level) |
| **Wolf Tooth** | the Alpha (killed by a player) | 6–10, always |
| **Wolf Tooth** | every pack wolf (killed by a player) | 10%, one tooth |

25 XP from the Alpha, 3 from a pack wolf. The den's chest (`loot_table/chests/wolf_den.json`) holds what the pack dragged home: bones, leather and rabbit hide, iron nuggets and the odd ingot, arrows, berries, sometimes a Wolf Tooth, a name tag or a worn iron sword.

### Alpha Hide armour

| Piece | Armour | Durability | Recipe |
|---|---|---|---|
| Alpha Hide Hood | 2 | 165 | like any helmet, with Alpha Hide |
| Alpha Hide Tunic | 5 | 240 | like any chestplate |
| Alpha Hide Pants | 4 | 225 | like any leggings |
| Alpha Hide Boots | 2 | 195 | like any boots |

It looks the part: black wolf fur with frost-silver tips over dark tanned leather and bone. The **Hood** is the Alpha's head worn as a hood, with upright ears and the upper jaw jutting over your brow, teeth and all; the **Tunic** has a fur mantle that hangs into a short cape at the back, a strap with bone toggles across the chest, fur pauldrons and cuffs; the **Pants** a fur-trimmed belt with a bone buckle and wrapped shins; the **Boots** frost-tipped fur cuffs, laces and claws at the toes.

Beside iron, not above it: **13 armour for a set against iron's 15**, iron's durability, leather's enchantability (15), repaired with Alpha Hide. It can be imbued (Cold/Icy/Frozen stats) but has no material bonus. What it has instead:

- **Insulated** (any piece): you can't freeze (powder snow; a Frozen mob's Frostbite still slows you but can't frost you over), and Tough As Nails counts it as warm clothing (`toughasnails:heating_armor`).
- **Pack Instinct** (set bonus): when your health drops **below 4 hearts**, **2 pieces** give Regeneration II for 5 s, **4 pieces** also Strength I for 5 s. Then it **rests 60 s**, however often your health crosses the line, so it can't be farmed by bobbing around the threshold. The rest is saved on the player (survives relogging and death) and shows as a cooldown sweep on the armour icons; a message above the hotbar says when it fires.

### Life Steal

An enchantment (I–II) you can only craft, from Wolf Teeth:

- **Life Steal I:** a book in the centre, a Wolf Tooth above, below and to each side (corners empty).
- **Life Steal II:** a Life Steal I book in the centre, surrounded by 8 Wolf Teeth.

Goes on swords, axes, bows, crossbows and tridents (anvil, like any book). **The rule, the same for melee and ranged:** a hit heals you **10% per level of the health the target actually lost** (after armour, and capped at what it had left, so overkill heals nothing extra). The level comes from the weapon the hit came from: the sword or axe in your hand (sweeps too), the bow or crossbow that shot the arrow, or the thrown trident. Conductivity arcs, thorns, Diamond Dust and explosions never heal; armour stands don't count.

### Mark of the Pack

The Alpha's fang in a silver cap, on a braided cord with two red beads, worn in Trinkets' **necklace** slot, where it hangs on your chest over any armour. Press **J** (rebind under Controls → Frostbound) to call **2 wolves** that fight for you (like tame wolves) for **30 s**, then vanish in a puff of snow; it recharges for **60 s** (shown on the item; "The pack is resting (Ns)" if you press it early). The recharge is saved on the player. Called wolves can't be fed, sat, bred, leashed or armoured, and drop nothing.

- **Balance:** `alphaWolf` in `config/frostbound.json` (restart): stats, `phaseHitches` (`[0.66, 0.33]`, highest first), pack sizes, `simultaneousAttackers`, `lungeWindupTicks` (14), `bloodiedBelow` (0.5), `bloodiedSpeedBonus`, `moveIntervalSeconds` / `bloodiedMoveIntervalSeconds`, `pounce` (`windupTicks`, `damage`, `radius`, `recoverTicks`), `charge` (`windupTicks`, `lockTicks`, `speed`, `maxDistance`, `damage`, `stunSeconds`, `stunnedDamageMultiplier`), `drainingBite`, `enrage`, `den` (`giveUpSeconds`, `sleepHealPerSecond`), `phaseThree` (`firstReleaseSeconds` 2, `releaseIntervalSeconds` 1.6, `walkSpeed` 0.9, `drainTicks` 40, `queueRadius` 3.6, `maxSeconds` 45, per stack: `stackScale` 0.04 / `stackDamage` 1 / `stackHitShare` 0.06 / `stackSpeed` 0.03 / `stackInterval` 0.05 / `stackToughness` 0.03, `minDamageTaken` 0.3), `regen` (`delaySeconds` 8, `packPerSecond` 1, `alphaPerSecond` 2), `shieldRip` (`cooldownSeconds` 8, `shieldTicks` 100, `blockedWithinTicks` 30), `phaseTwo` (`intermissionSeconds` 8, `duelDamageTaken` 0.6, `moveIntervalSeconds` 2.5 / `bloodiedMoveIntervalSeconds` 1.8, `lungeCooldownTicks` 20, `circleRadius` 3.5, `pounceWindupTicks` 18 / `pounceRecoverTicks` 14, `ringRadius` 13, `guardRange` 3 / `guardPace` 0.35 / `guardWindupTicks` 12 / `guardCooldownTicks` 30, `outsideGraceTicks` 10 / `outsideHealPerSecond` 6, `comboBites` 2 / `bloodiedComboBites` 3 / `comboGapTicks` 6, `pounceChainChance` 0.4 / `bloodiedPounceChainChance` 0.7 / `chainWindupTicks` 13 / `chainRecoverTicks` 24, `prowlCooldownSeconds` 8 / `prowlTicks` 50 / `prowlWindupTicks` 14, `chargeChance` 0.3, `maulRange` 5.5 / `maulWindupTicks` 15 / `maulLockTicks` 5 / `maulRadius` 1.8 / `maulDamage` 7 / `maulBlockedShare` 0.5 / `maulCooldownSeconds` 3.5 / `maulRecoverTicks` 20), `phaseOne` (`assaultSize` 5 / `flankRadius` 8.5 / `flankBiteRange` 3.5, `alphaDamageTaken` 0.1, the howl's `firstHowlSeconds` 10 / `howlIntervalSeconds` 22 / `howlWindupSeconds` 3.5 / `howlInterruptDamage` 8 / `interruptedRetrySeconds` 12 / `healPerWolf` / `wolvesPerHowl` 2 / `maxSummoned` 4 / `summonedHealth` 8, Rebuff's `rebuffRange` 3.5 / `rebuffAfterTicks` 15 / `rebuffWindupTicks` 14 / `rebuffDamage` 2 / `rebuffKnockback` / `rebuffCooldownTicks`, Close the Ring's `ringFirstSeconds` 12 / `ringIntervalSeconds` 16 / `ringWindupTicks` 24 / `ringLockTicks` 8 / `ringDamage` 6 / `ringRadius` 1.6 / `ringRecoverTicks` 24 / `ringMinWolves` 3, `hamstringCooldownSeconds` 7 / `hamstringHoldTicks` 30 / `hamstringSlownessLevel` 3, `pullDownMaxHeight` 4.5 / `pullDownKnockback`, `lastWolves` 2 / `lastWolvesCooldown` 0.5), `hunting` (`encircleSeconds` 1.5, `ringRadius` 4.5, `gazeDegrees` 15 (0 turns staring down off), `gazeHoldsOff` 1), `pincer` (`firstSeconds` 8, `intervalSeconds` 15, `windupTicks` 26, `lockTicks` 8, `staggerTicks` 12, `recoverTicks` 16, `minAngleDegrees` 120). Also `packInstinct`, `lifeSteal`, `markOfThePack`. Tooltips follow the config. `simultaneousAttackers` is now 3 (it was 2). A config file written by an older version keeps its old values and drops the old `spawning` block (delete the `alphaWolf` block to get every new default, such as the 14-tick bite tell).
- **The den:** where and how many in `worldgen/structure_set/wolf_dens.json` (type `frostbound:den_rings`: `inner_min` 500 / `inner_max` 1000 the first band, `ring_width` 1000 each after, `ring_counts` [1, 2, 4] dens a band with the last repeating, `rings` 30, `preferred_biomes`; `alpha/den/DenRingsPlacement`, worked out once per world like strongholds); level ground within `WolfDenStructure.MAX_SHIFT` (96); where in the biome tag `frostbound:has_structure/wolf_den`; the layout in code, `alpha/den/WolfDenLayout.java` (seeded, so every den differs a little); the chest in `loot_table/chests/wolf_den.json`.
- **Data:** loot tables `entities/alpha_wolf.json` and `entities/pack_wolf.json`; `enchantment/life_steal.json`; tags `frostbound:pack_instinct`, `insulated`, `mark_of_the_pack`, `enchantable/life_steal`; Trinkets slot data in `data/trinkets/`.
- **Code:** `com.frostbound.alpha` (`AlphaWolfEntity` (also runs the hunt: the ring, who bites next, the Pincer's state), `PackWolfEntity`, `WolfAction` what each wolf is doing (synced, for the poses), `PackGoals` the pack's AI (bites, the ring, staring down, the Pincer's wolves), `PackTactics` the hunt's geometry, `AlphaGoals` the Alpha's Pounce, Charge, Pincer order, roar and going home, `DrainingBite`, `AlphaHide`, `LifeSteal`, `MarkOfThePack`, `SummonedWolfEntity`); `alpha/den` (the structure); `client/alpha` (`PackWolfModel` the poses, the renderer, `AlphaArmorFeatureRenderer` the Alpha's spiked armour, the Hood's ears and jaw, the necklace on the chest, drained hearts, the J key).
- **The Alpha's armour:** `src/main/blockbench/entity/alpha_wolf_armor.bbmodel`, texture included. Open it in Blockbench: the wolf is there too as grey reference cubes with **Export** off (they never reach the game), in bones named after the wolf model's parts (`head`/`real_head`, `upper_body` the shoulders, `body` the back, the legs, `tail`/`real_tail`). Put new armour cubes inside those bones and they move with that part; leave the bones' names, pivots and rotations alone. The top half of the texture is the Alpha's coat for the reference cubes; the armour is painted in the bottom half.
- **Textures:** generated by `tools/AlphaWolfTextures.java` (see Tweaking): the Alpha's coat and the closed-eye sleeping coats are vanilla 1.21.1 wolf textures, edited; the armour, its icons, the Hood's ears and jaw, the Alpha Hide, the tooth and the necklace are drawn pixel by pixel in one palette. The eyes, drained heart and effect icon are drawn for the mod.

Try it: `/locate structure frostbound:wolf_den` (or `/place structure frostbound:wolf_den` where you stand), `/give @s frostbound:alpha_wolf_spawn_egg`, `/give @s frostbound:mark_of_the_pack`, `/give @s frostbound:wolf_tooth 12`, `/give @s frostbound:alpha_hide 24`.

## Giant Mushrooms

Huge red and brown mushrooms, harvested in two parts: first the cap, with a **hoe**, then the stem, with an **axe**. They grow on the ledges along the walls of the [Dry Forested Caves](#dry-forested-caves); you can also place them with a command:

```
/frostbound mushroom place toadstool      # red fly agaric: round dome, thick stem with a flared foot, 15 tall, 13 across
/frostbound mushroom place flatcap        # brown: broad flat-topped cap with a rounded edge, short fat stem, 11 tall
/frostbound mushroom place leaning        # red: slimmer stem curving a few blocks over, a bell tipped back on top, 15 tall
/frostbound mushroom place <shape> <x y z>
/frostbound mushroom regrow               # put the nearest one back whole (to play it again)
/frostbound mushroom remove               # take the nearest one away
```

Operators only (cheats on). The stem starts at the given spot (your feet by default) and the mushroom is placed over whatever is there. The caps are hollow shells; the stem carries on up inside to hold the cap. Caps let skylight through (they still look solid), so the stem underneath isn't left in the dark.

### The cap: hoe and sprouts

- **Never in one hit.** A cap block takes 30 × `capHardness` / the hoe's speed ticks: an iron hoe 8 ticks (0.4 s), stone 12, wood 24, a bare hand 48. Other tools are no better than a hand. Nothing gets under `capMinBreakTicks` (6, 0.3 s), where diamond, netherite and any Efficiency hoe land.
- **A hoe carves, more with a better hoe.** How many cap blocks one break takes is the hoe's **mushroom break power** (shown with its stats: " 3 Mushroom Break Power"). Each break takes that many cap blocks, the one hit and its nearest neighbours (along the surface first): wood 1, stone, copper and gold 2, iron 3, diamond 4, netherite 5 (`hoeBlocks`; a hoe from another mod goes by the tier its material declares, the "incorrect for" block tag that also decides what it can mine, or by its mining speed if it has a tier of its own). It never takes the block under a sprout (break the sprout) or a block something stands on (so you don't carve away your own floor). Other tools break one block at a time.
- **The cap falls apart.** Once only `capCollapseBelow` (20%) of the cap is left, the rest drops its loot and tumbles down as falling blocks that crumble where they land, and the stem's top layer opens up.
- **Sprouts.** Once you hit the cap, vanilla red or brown mushrooms (matching the cap) start growing on top of it within `sproutRadius` (5) blocks of you: the first after 2 s, then one every 3–4.5 s, at most `maxSprouts` (2) at a time, while you keep at it (until `engagedTicks`, 3 s, after your last hit). Each has a **countdown** over it (2.0 s, yellow turning red, visible through blocks) and hisses half a second before it goes. One hit breaks it.
- **Bursts.** A sprout left alone bursts: everything within `burstRadius` (4 blocks) is thrown **outward, away from the stem**, and up, so if you're on the cap you go off the edge, and the `burstRegrowBlocks` (4) missing cap blocks nearest the sprout **grow back**, blighted: a bruised mauve (red caps) or ashen grey (brown), and worth nothing (no drops, no spores). They still have to be mined. A sprout whose cap block is mined away just goes.

### The stem: axe, top down

- Nothing on the stem mines at a normal pace **while any of the cap is left**.
- Once the cap is gone, the stem's **top layer is the active one** (it shows its pale inside on every face): an iron axe takes 7.5 ticks a block, never under `stemMinBreakTicks` (4), and takes its **mushroom break power** in that layer's blocks with each break, the one hit and the nearest others: `axeBreakPower` (5, the four beside it) for any axe. The [Mushroom Chopper](#the-mushroom-tools) has more. Every **other layer** mines at `inactiveLayerSpeed` (5%) of that, one block at a time, so you work down a layer at a time. The layer below lights up when the last block of the one above goes.

### Drops and balance

- **Every cap and stem block has a 10% chance to drop a Mushroom Sample**, the same whatever breaks it: each block a hoe carves or an axe sweeps, each block of a cap that falls apart, explosions too (no explosion decay, Fortune does nothing). Creative mode drops nothing, as usual. They stack to 64 and are in the Ingredients tab; they make the mushroom tools and pay for [concentrates](#the-distillation-machine-concentrates). Loot tables: `loot_table/blocks/giant_red_mushroom_cap.json`, `giant_brown_mushroom_cap.json` (nothing when `regrown=true`), `giant_mushroom_stem.json`.
- **Spores are a counter, not an item** (`mushrooms/Spores.java`). Each cap or stem block a player harvests (mined, carved, swept, or in a cap that falls apart under them) adds `sporesMin`–`sporesMax` (5–7) to a count saved on the player and kept through death. Blocks a burst grew back give none, and neither does creative. The count shows in the bottom-right corner (the spore icon and the number, once you have any), with a "+n" that rises off it as you gain them. They pay for [concentrates](#the-distillation-machine-concentrates) and [blends](#the-mixing-cauldron). `/frostbound spores` shows yours; `/frostbound spores set <count>` sets it (operators).
- **Textures:** the counter's icon `gui/sprites/hud/spores.png` (a pile of rose-taupe spore dust in the style of vanilla's glowstone dust), `item/mushroom_sample.png` (a torn chunk of spotted red cap with pale flesh and gills), and the blighted `block/regrown_red_mushroom_block.png`, `regrown_brown_mushroom_block.png` and `regrown_mushroom_block_inside.png` (vanilla's mushroom block textures recoloured, read from the 1.21.1 client jar in the Gradle cache) all come from `tools/MushroomTextures.java`: edit it and run `java tools/MushroomTextures.java` from the project root rather than editing the PNGs.
- **Balance:** `giantMushrooms` in `config/frostbound.json` (restart): `capHardness` (1.6), `capMinBreakTicks` (6), `hoeBlocks` (`wood` 1, `gold` 2, `stone` 2, `copper` 2, `iron` 3, `diamond` 4, `netherite` 5), `capCollapseBelow` (0.2; 0 = never), `stemHardness` (1.5), `stemMinBreakTicks` (4), `axeBreakPower` (5; 1 = one block; it replaced `stemSweepRadius`), `inactiveLayerSpeed` (0.05), `sproutFuseTicks` (40), `firstSproutTicks` (40), `sproutIntervalMinTicks` / `sproutIntervalMaxTicks` (60 / 90), `maxSprouts` (2), `sproutRadius` (5 blocks from you), `engagedTicks` (60), `burstRadius` (4.0), `burstPush` (1.4), `burstLift` (0.7), `burstRegrowBlocks` (4), `sporesMin` / `sporesMax` (5 / 7). 20 ticks = 1 second. A config written by an earlier version keeps its old numbers: delete the `giantMushrooms` block to get these. The code reads every option but the two hardnesses from the loaded config each time it's used (nothing caches them), so a config reload would apply them; the hardnesses are fixed when the blocks are registered.
- **Shapes:** `mushrooms/GiantMushroomShape.java`: the stem's curve and radius as functions of height, the cap's size, squareness, thickness, rim cut and tilt. Check them with `./gradlew runScenes -PscenesOnly=mushrooms` (shots `40`–`49` in `build/scenes/screenshots`: the row of them, each close up, a cap's underside, a sprout's countdown, a stem's active layer, the mushroom sample, a cap with blighted blocks grown back, the spore counter). The blocks use vanilla's mushroom block textures, and sprouts vanilla's mushroom models.

Try it (survival, with a hoe and an axe): `/frostbound mushroom place toadstool ~8 ~ ~`, `/give @s minecraft:iron_hoe`, `/give @s minecraft:iron_axe`, `/give @s minecraft:scaffolding 32` (to get up on the cap).

## Living Trees

Giant trees with blue leaves, the heart of the **Wet Forested Caves**: three stand round the middle of every cave (see [Wet Forested Caves](#wet-forested-caves)). Each one is worked out from a seed, so no two are the same, but they share a look: a trunk of two or three strands twisted round each other like a wrung rope, bending in an S as it climbs (18–21 blocks), four to six long limbs arching out from the top with their tips dipping, one or two short limbs climbing out of the middle so the crown domes, and clumps of blue leaves on every tip with strands drooping from their undersides like wisteria. Roots flare out over a low mound of mossy rock (stone, andesite, tuff, cobble, moss and moss carpet on top) with white calcite boulders and pillars. About 31–35 blocks tall over the floor and 45–55 across. They generate in the Wet Forested Caves; you can also place one with a command:

```
/frostbound livingtree place               # a random tree at your feet (the feedback gives its seed and where its nodes are)
/frostbound livingtree place <seed>        # the same seed always builds the same tree
/frostbound livingtree place <seed> <x y z>
/frostbound livingtree wake [x y z]          # mine that block (or the one you look at) and wake something in it, whatever the chance
```

Operators only (cheats on). The trunk's foot goes at the given spot, the mound around it, over whatever is there.

### Bark and the nodes

A living tree has two layers: **Living Bark** on the outside (every face of the wood that touches anything else, a block thick) and the **flesh** inside it: **Living Wood** (see [The flesh](#the-flesh-living-wood) below).

- **Bark wants a pickaxe** (it drops itself; anything else mines it like stone by hand and it drops nothing). Its hardness is `barkHardness` (2.5).
- **It looks like wood, and its look follows the tree, never chance.** The textures are soft and organic in the spirit of pale oak: close, pale greige tones in interlocking patches a few pixels across, no hard lines. The grain runs along the limb (`axis`, like a log's), and the bark ages with the wood's thickness (`growth`): **old** bark at the trunk's foot (darker, rough plates round deeper crevices), **mature** bark up the trunk and on the big limbs (long wavy streaks), **young** bark out on the thin limbs (light, smooth soft patches). So a trunk shades from rough to smooth as it climbs, and the grain turns where a limb turns.
- **Every tree has 3–4 nodes** (Living Nodes), and **each guards only part of the bark**: the bark nearest it along the tree. One is on the trunk's side, 3–10 blocks over the mound, within reach; the others are spread as far from each other along the bark as they go (and at least 10 blocks apart), out on the limbs, so getting to them means climbing the tree or building up to it.
- **A node is a creature of the tree, not a block.** It clings to the bark (on top of a block, on its side, or across the edge between two faces), tendrils gripping the surface round a knot of bark with a glowing blue eye in it, crystal spurs leaning out and three motes of light circling it. The eye breathes and **turns to watch whoever is nearest**; its glow is full-bright, so a node shows from across a dark cave; it lights the air in front of it (a light block, `nodeLight` 10); motes drift off it, and now and then a thread of light runs from it into the bark it guards.
- **Breaking it takes hits.** Each hit adds the pickaxe's mining speed to its cracks (wood 2, stone 4, iron 6, diamond 8, netherite 9, gold 12; anything else 1; explosions their damage) up to `nodeIntegrity` (30: iron 5 hits, diamond 4). Every hit shakes it and chips bark and light off it, and it **cracks visibly in three stages** (splits in the bark, then the eye, then bright fissures through it). Pulling the bark out from under it counts as breaking it.
- **Then it ruptures: the tell.** For `nodeRuptureTicks` (24, 1.2 s) it swells and shudders harder and harder, light spiralling into its eye, with a breeze's inhale; hits do nothing now. Then it **bursts** with a gust, a shower of bark and light, and **1–2 breezes** (`nodeBreezesMin`–`Max`) out in front of it, after whoever broke it.
- **Bark whose node is whole is protected:** it mines at `protectedBarkSpeed` (0.15) of the pickaxe's pace, about 4 s a block with iron. Mining round a node is meant to be a slog. Protected bark has a faint blue light in broken veins along its crevices, a pulse climbing it; hitting it in survival says on the action bar that a node shields it.
- **When a node bursts, its bark softens** outward from where it clung, a block deeper each tick (`softenLayersPerTick`), its veins going dark and the bark greyer, until all of its share is soft (a few seconds); soft bark mines at `softBarkSpeed` (2.5) of the pace, 5 ticks with iron. The other nodes' bark stays protected until they're broken too. The softening follows touching bark of the node's own region, out to `softenReach` (64) from it, and nothing that merely stands near the tree.
- The bark's state is on the block (`protected`, `region` 0-7 for which node guards it, `axis`, `growth`), so the tree needs no saved data and bark a player places is soft; nodes are entities and save themselves (where they cling, which way, which region, their cracks). A softening still under way when the server stops isn't saved (the rest of that node's bark stays protected).
- **Living Leaves** never decay (they're placed persistent) and drop themselves with shears or Silk Touch, otherwise the odd stick.
- **Textures:** `tools/LivingTreeTextures.java` grows the three barks (tileable noise stretched along the grain, lit from the upper left, ranked into five close pale greige tones; each age its own noise and seed, picked by eye; the veins traced along the grain's lowest valleys and lit only where they run deep, a pulse climbing them; the drained soft versions greyer) and recolours vanilla's oak leaves a soft blue. `tools/LivingNodeModel.java` builds the node: its Blockbench project (`src/main/blockbench/entity/living_node.bbmodel`, open it in Blockbench to look; re-run the tool rather than editing it there), its texture, the three cracked textures and the glow mask. Edit them and run `java tools/<name>.java`.
- **Shapes:** `livingtrees/LivingTreeShape.java` (trunk, limbs, clumps, roots, mound, rocks, where the nodes go and which bark each guards, each bark block's axis and growth; every length is scaled by `S`). Check them with `./gradlew runScenes -PscenesOnly=livingtrees` (shots `60`–`65`: the trees, a node up close, on a limb, cracked, rupturing, burst; `66`–`69c` the flesh), or walk round them with `./gradlew runGrove`.
- **Balance:** `livingTrees` in `config/frostbound.json` (restart).

### The flesh: Living Wood

Inside the bark the tree is **Living Wood**, mined with an axe (acacia log hardness; it drops itself, and breaks with a clean, crisp crack: cherry wood's sounds, a touch higher). It's grown like the bark, soft rather than patterned: mossy greens in close tones, interlocking patches stretched along the grain and gently waving, darker than the pale bark so the two layers read apart. Its grain follows the limb (`axis`, like the bark's), and **faint veins of sap** run along it, a pulse of light climbing them. Which blocks carry a vein follows the tree, never chance (`veined`: a few lines of flesh along each limb, about one in six), so veins run unbroken up the trunk and out along the limbs instead of repeating in every block. The ends of the grain are the same greens without a direction. Wood you place is plain. Made by `tools/LivingTreeTextures.java` with the bark (`living_wood`, `living_wood_veined`, `living_wood_top`).

**Mining it can wake something in the tree.** Every block of a tree's own wood (`grown`, from generation; wood you place isn't, and wakes nothing) has a `woodSpawnChance` (7.5%) chance, mined in survival, to wake a mob, picked by weight from **the miner's proficiency pool**: every mob their levels at the [Altar of the Ancients](#the-altar-of-the-ancients) have unlocked (`altar.awakens`), each level's at its weight in `altar.tierWeights` (12, 6, 3, 2: the lower levels always the more common), times their [Lure rite](#rites-ritual-residue) for it; plus any extras in `woodSpawnPool` (empty by default; a data pack or the config can add mobs, entity id → weight; the vanilla zombies, skeletons and spiders older configs had there as placeholders are dropped when the config loads). Set `proficiencyPool` false to use only `woodSpawnPool`. No jockeys. At most `maxAwakePerPlayer` (3) are about for one player; past that, mining wakes nothing more until some are dead.

The mob never appears inside the tree. It **emerges**, tell → action like a boss's move:

1. **Stir** (`stirTicks` 24, 1.2 s): it's in the hole you mined, a third of its size, outlined in teal light, shaking harder and harder as light is drawn into it from the wood round it, with two thumps from inside the tree.
2. **Flight** (`arcMinTicks`–`arcMaxTicks`, 1.8–3.5 s, at `arcSpeed` 0.3 blocks a tick): it flies out of the tree on a long arc, a lob rising `arcRise` (4) blocks over the higher end and half a block more for every block it goes sideways, **growing to full size** as it goes. It passes through blocks and can't be hurt; its outline glows through the wood and bark while it's inside, sap-light trails it, the wood creaks round it, and the bark splinters where it tears out. **A green ring on the ground marks where it'll land**, closing in as it comes.
3. **Landing:** it comes down on the ground with a crash (the wood-breaking and spawner sounds), a ring of dust thrown out along the ground, splinters and light, and starts fighting: a normal mob again, after you.

**Where it lands:** open ground outside the tree (never its bark, wood or leaves, so never in your tunnel or up on a branch) with **room round it**: `landingRoom` (1) block clear on every side of the mob and a block over its head, since the tree's own mobs will be bigger. Within `landingReach` (16) blocks; best `landingDistance` (8) out from where it woke, out in the open rather than against the trunk, and near that height, then near you. With nowhere that roomy it takes anywhere it fits.

**Finding it:** it **glows** for `glowTicks` (4 s) once it's out (its outline, teal, through walls), with a chime from its direction and a light rising over it that you see from any distance. If nobody hurts it for `pingTicks` (15 s), it **pings** you again the same way (and calls out), in case it went into a cave or round a corner; a hit puts the next ping off.

**Kill it to mine at full speed.** While any mob you woke is about (loaded and alive), you have **Unrest** (an effect, its icon a jade pickaxe): the tree's wood mines at `unrestWoodSpeed` (¼) of the pace for you. When the last one dies it lifts ("The tree settles."). Walk away far enough for it to unload and Unrest goes with it, and comes back if you return while it's still there. Who woke a mob, and whether it's still on its way out, is saved on it; one saved mid-flight flies on out when it's loaded again.

- **Code:** `livingtrees/LivingWoodBlock` (grown, the Unrest slowdown), `TreeSpawns` (the roll, the pool, where it lands, pings, Unrest), `Emergence` (the stir, the flight and the landing). Which flesh is veined and its grain: `LivingTreeShape.Builder.flesh`.
- **Look at it** with `./gradlew runScenes -PscenesOnly=livingtrees` (shots `66`–`69c`: a trunk cut open, then a zombie woken two blocks in: stirring, its flight side-on twice, just landed, fighting, pinging from 26 blocks).

Try it: `./gradlew runGrove` (a superflat world with three trees; `/grove kit` for survival with pickaxes, `/grove reset` to put the trees back whole).

### The Altar of the Ancients

The Wet Forested Caves' shrine: one in every wet cave, where you offer living wood to raise your **proficiency level**, and spend the ritual residue each level brings on [rites](#rites-ritual-residue). You can also place one by command:

```
/frostbound altar place                 # a random one with its floor at your feet, facing you (the feedback gives its seed)
/frostbound altar place <seed>          # the same seed always builds the same site
/frostbound altar place <seed> <x y z>
```

- **The pedestal** (Altar of the Ancients) is a Blockbench model, 1.4 blocks tall: a wide base slab and a step, a square column with an inset panel on each face (a living node's eye carved in it), a bracket down the middle of each face under the capital, and a banded top slab. It's old: the top slab's back corner has broken off, the stone is worn and cracked, moss covers the base and the top and creeps up a corner, blue living leaves drape over the top and down one side, a leafy tuft grows at its foot and roots hang off the front. It faces whoever placed it, can't be broken in survival, and gives off a faint light (3). Its faces stop a hair short of the block's edges, so a block placed beside it doesn't darken them, and no two faces share a plane (that flickers).
- **The site** (`AltarSite`, from a seed) is overgrown ruins about 12 blocks across: a ragged round floor of old stone bricks (mossy and cracked ones, moss blocks taking over toward the rim, the odd gap where the ground shows), cleared 7 blocks up; the pedestal on a 3×3 dais with steps up the front and sides and a slab at the back, the way in from the front kept clear; four pillars on the diagonals, one standing tall with a carved top and the rest broken off, blue leaves spilling off some (they never decay), vines or glow lichen on others, moss on the stubs; a fallen pillar, bushes of blue leaves, an azalea or two on the moss, calcite boulders like the trees' mounds, and moss carpet over much of it. Where the floor would hang over a drop, stone fills in under it.
- **Offering.** Over the altar float the items your next level takes, bobbing and slowly turning in a row over the top slab, each with how many more it wants over it: **see-through** until you've laid some, more solid with some laid, solid once it's all there. Aim at one and the line under your crosshair says what it is, how many you've laid of how many ("Living Wood 20 / 48"), and what sneak-use will do. **Sneak + use the altar** holding something it wants to lay that down, and the same item from the rest of your inventory, up to as much as is still wanted (so 128 or 256 living wood goes in with one use; the rest stays with you, and a renamed stack is only taken if it's the one in your hand); **sneak + use while aiming at an icon** to take back all you laid of it. One press is one use: holding use down does nothing more, and uses closer together than `altar.useCooldownTicks` (8 ticks) are ignored, checked on the client and again on the server, so a long press can't lay a stack down and take it straight back. Sneak-use at the altar never places a held block on it. **Use it** (no sneaking, holding anything) to open its screen (below), and **Make the Offering** once it's all there: it's used up, your level rises by one (a beacon's hum, light and blue leaves), and the icons change to the next level's.
- **The screen** is an old stone tablet like the altar's site: stone-brick frame (cracked and mossy here and there), a carved plaque with the name, blue living leaves heaped on the top corners and draping over, vines down the sides, moss creeping up from the bottom left, glow lichen. Blue motes rise through its carvings and leaves drop off the heaps now and then. It rises and fades in when it opens. What proficiency is *for* is the point of it:
  - **The track** (left): a vine climbing past a stone medallion for each level (numbered I, II, III), an eye carved in each, closed until you reach it, then open and glowing blue. Your level's medallion pulses; the next one breathes, and beckons once its offering is all laid. Sap runs up the lit part of the vine. Hover a medallion for what that level wakes in the trees and whether it's reached, next or sealed. At its foot sits **Ritual Residue**: dim until your first level, then glowing; hover it for how much you carry, **click it to turn to the Rites page** (and back).
  - **The offering**: each item the next level takes in a stone socket, its name, how many of how many (grey, amber, green), and a blue vine growing along a groove under it as you lay it down (easing to its new length, a sheen running along it). Laying some down makes its socket flare; once it's all there the socket glows green and a sprout pops up. Hover a row for the item's tooltip and what's still wanted.
  - **What wakes**: the mobs the next level adds to the trees (from `altar.awakens`: level 0 the Overgrown Zombie, Reclaimed Skeleton and Forestling; level 1 adds the Cryptic Husk, Archaic Cryptid and Son of the Forest; level 2 the Ancient Disciple; level 3 the Exalted Cryptid), and a reminder that older kinds still wake more often. At the top level it lists everything the trees can wake instead.
  - **Make the Offering**: a stone slab with a vine across it until everything's laid, then its inlay glows and breathes (brighter under the mouse); click it or press Enter. When the new level comes back, light climbs the vine to the next medallion, which opens with a flash and a burst of motes and leaves, and the offering resets to the next level's.
  - Under the tablet: how to lay things down and take them back. It closes if you walk out of reach. The server sends your level, the highest level, the next offering and what each level wakes (`Proficiency.SyncPayload`), so the screen always agrees with the server's config. What you've laid stays on that altar for you (each player has their own), saved with it; if the altar's ever removed it drops. Your level is saved on you and kept through death.
- **The levels** (`altar.tiers` in the config, one map of item → count per level): level 1 takes **48 living wood**, level 2 **128 living wood and 8 ancient fragments**, level 3 **256 living wood and 24 ancient fragments** (fragments drop from the trees' own mobs). Offering, taking back and making the offering only work within `altar.reach` (6 blocks). What a level *does* is shown on the screen (`altar.awakens`, the mobs each level adds to the trees' pool), and each brings **ritual residue** (`altar.residuePerLevel`: 3, 4, 5) into your inventory.
- **The screen's art:** `tools/AltarGuiTexture.java` paints `textures/gui/altar.png` (the tablet) and `altar_sprites.png` (sockets, vines, medallions, the button, leaves and motes) from vanilla 1.21.1's stone, stone bricks, moss, vines and glow lichen (read from Loom's client jar) and the trees' living leaves: `java tools/AltarGuiTexture.java`. Re-run it rather than editing the PNGs; the animation is in `client/altar/AltarScreen`.
- **Model and textures:** `tools/AncientAltarModel.java` writes the Blockbench project (`src/main/blockbench/block/ancient_altar.bbmodel`) with its stone painted in (soft worn patches, clumps of moss, cracks, the carved panels and offering ring) and a copy of the living leaves; the moss and hanging roots are vanilla's. Re-run it rather than editing the project.
- **Code:** `altar/AncientAltar` (the block, placing, the command), `AncientAltarBlock`, `AltarSite`, `AncientAltarBlockEntity` (what's laid, per player), `AltarOfferings` (laying down, taking back, the offering; the client's requests checked on the server), `Proficiency` (the level, the tiers, the sync), `Rites` (residue, Lure and Bounty, the trees' pool, the `bounty_chance` loot condition), `AltarIcons` (where the icons float, which one you're aiming at); `client/altar/` (`AltarRenderer` the icons, `AltarClient` the hover line and sneak-use, `AltarScreen`), `mixin/altar/client/MinecraftClientAltarMixin` (sneak-use goes to the altar).
- **Look at it** with `./gradlew runScenes -PscenesOnly=livingtrees` (shots `70`–`73`: the site, the pedestal up close, from the side, from above; `74`–`79` the offering: ghosts, some laid, the hover line, all laid, the screen, made), or walk up to the one in `./gradlew runGrove` (between you and the middle tree).

### Rites: ritual residue

Each proficiency level brings **Ritual Residue** (a glowing blue-green ember, 3 at level I, 4 at II, 5 at III: `altar.residuePerLevel`). Spend it at the altar's **Rites** page (click the residue at the foot of the track): a row for every mob you've unlocked, each with two rites, three ranks apiece (`altar.maxRiteRank`), shown as pips with a raise button that glows when you carry the cost:

- **Lure** (blue): the trees wake it more often. Its weight in your pool is ×(1 + `lurePerRank` × rank): ×1.5, ×2, ×2.5.
- **Bounty** (gold): it drops more. Its loot table has an extra pool with the `frostbound:bounty_chance` condition (`{"condition": "frostbound:bounty_chance", "chance": 0, "per_rank": 0.15}`): a 15% chance a rank, for the player who killed it, of a second share of its fragments or vines (and a better chance at its own extra drops, the Duplex Crystal aside).

Rank *r* costs *r* residue (`riteResiduePerRank`), 32 × *r* living wood (`riteWoodPerRank`) and 4 × *r* of the mob's own drop (`riteDropPerRank`: enchanted vines for the Forestling, ancient fragments for the rest; `altar.riteDrops` maps entity → item), taken from your inventory. Hover a button for what it does and what it takes (have/need). Only within reach of an altar, and only for mobs you've unlocked; the server checks it all (`Rites.RaisePayload`). Your ranks are saved on you and kept through death, and sent with your level (`Rites.SyncPayload`).

## Wet Forested Caves

The second forested cave: a vast, humid hall deep under the snow, a sparse forest of dark oak with jungle round its Nether monoliths, three [living trees](#living-trees) at its heart and an [Altar of the Ancients](#the-altar-of-the-ancients) between them. Clouds roll through under the roof and, now and then, it rains.

### Where they are

- **Deep underground, inland, under mild and fairly humid climate** (humidity 0.1–0.7, continentalness 0.3–0.8, erosion over -0.375, depth 0.45+): where forests and jungles would be if it weren't winter. Its climate box never overlaps the Dry Forested Caves' (dry is humidity under -0.15), and a dry cave always wins a tie.
- **One cave a region.** The world is cut into regions 768 blocks square (`wetCaves.regionSize`); each tries a few spots well inside it for a cave's middle and takes the first whose climate is the Wet Caves' at the floor, the middle and the roof with no dry cave near. So a region has one cave or none, and caves never meet. The floor is round y -38, the roof a dome about 50 blocks over the middle.
- **The biome is the cavern**, like the dry caves: the biome only goes where the cavern is carved (from 16 blocks over the roof down into the rock under the floor), whatever vanilla picked there. `/locate biome frostbound:wet_forested_caves` and `/locate structure frostbound:wet_cave` both find one.
- Only new chunks get them; `wetCaves.generate: false` turns them off (restart).

### The cavern

- **The hall:** a great round cave 92–108 blocks in radius, its outline wobbling. The floor is flat-ish (rolling a block or two), climbing the last 14% of the way to the wall in a mossy slope; the roof is a dome coming down to meet the slope, so it closes like a cave. Round each landmark the floor is level.
- **The floor:** moss, mossy cobblestone and rooted dirt on the slopes; mud, moss, rooted dirt and grass in the jungle; podzol, moss, coarse dirt and grass under the dark oaks, three layers deep. Grass, ferns, moss carpet and brown mushrooms over it; large ferns, azaleas and the odd melon in the jungle.
- **The forest:** **dark oak** across most of the floor, **jungle** within 30 blocks of a monolith (jungle trees, the odd mega jungle tree, jungle bushes); sparser than on the surface, and never on a landmark or the slopes.
- **The roof:** a skin of rooted dirt and moss with **shroomlights** set in it, **glow berry vines**, **spore blossoms**, hanging roots and glow lichen. Fluids in the rock round it are sealed off.
- **Light:** the roof is too high for its shroomlights to reach the floor, so the floor has its own: **shroomlights hung under the trees' crowns** like glowing fruit (most dark oaks have one or two, some jungle trees) and soft **patches of glow lichen** over the ground.
- **The air:** green-grey fog, spore blossom motes drifting, lush caves music. **Neutral** with Tough As Nails (`wetCaves.temperature`): the one place underground to be comfortable. Snow never falls.

### Weather

The same in every wet cave of the world, saved with the Overworld: a **clear** spell (5–12 minutes, `clearMinTicks`/`clearMaxTicks`), then **clouds** rolling in under the roof (1.5–3 minutes), drifting with a wind that turns a little with every spell; then 60% of the time (`rainChance`) **rain** falling from the ceiling with its sound (1.3–3.3 minutes), thinning back to cloud before it clears. Players are sent the weather as it changes (`WetCaveWeather.SyncPayload`); the clouds and rain are drawn on the client only while you're in the caves. `/frostbound wetweather <clear|cloudy|rain>` sets it (operators).

### Landmarks

Every cave has **three living trees** round its middle (120° apart, a little over a third of the way out), **one or two monoliths** in the gaps between them (two thirds out, each gate facing the middle) and **one Altar of the Ancients** in a free gap, half way. They're one structure (`frostbound:wet_cave`) started from the chunk with the cave's middle and placed a chunk at a time, so they're whole however the world is explored.

### Monoliths

A bastion-black tower from the floor up into the roof, inside a ring of walls round a courtyard of magma:

- **The tower** (9 across, octagonal): polished blackstone bricks banded with gilded blackstone, basalt pillars at its corners, magma glowing through slit windows, running 3 blocks into the roof. At its foot a **vault** with its door facing the gate: **3–4 gold blocks** on a dais and a chest (`chests/monolith`: gold, iron, golden carrots, gilded blackstone, enchanted vines, crying obsidian, the odd diamond, golden apple or netherite scrap; one roll of golden gear, a book, a piglin banner pattern or, rarely, an enchanted golden apple).
- **The courtyard:** magma out to 8 blocks (don't fight barefoot), a blackstone path from the gate to the vault, a walk of polished blackstone inside the wall.
- **The wall** (radius 12, 6 high, crenellated, crumbling in places) with a gate under a gilded lintel and a soul campfire either side of it outside (what you see of a monolith across the dark); soul lanterns on chains from the roof and on posts.

#### Piglin Commander

Each monolith is held by **one or two Piglin Commanders**, standing in the courtyard and keeping to it. A piglin brute a size bigger and meaner, hunched and heavy: a horned blackstone war helm rimmed in gold, an underbite of tusks, a blackstone breastplate, gold bracers and chain, a fur pauldron and the slanted spiked shoulder plate (its drop).

- **40 health** (twice a zombie's), 6 armour, moving just short of a sprint (`commanderSpeed`). **Arrows glance off it**, and it doesn't burn.
- **A golden axe up close, a crossbow at range**, swapped by how far you are (`commanderCrossbowRange`, 9 blocks).
- **Calls the guard** at 66% and 33% health: *tell* it raises its axe and blows a horn (1.2 s, `commanderRallyTellTicks`); *action* 1–2 piglins with golden swords step out of the smoke round it, angry at you and immune to the Overworld's zombifying; *recovery* it lowers the horn.
- **Drops** its **Commander's Pauldron** every time, 3–8 gold nuggets, and half the time 1–2 gold ingots. Its gear never drops.

#### Spiked Gloves

A pauldron, two iron nuggets and two leather (`N P N` over `L L`) make **Spiked Gloves**, worn in the Trinkets **glove** slot (hand group): **+4 armour** (`glovesArmor`), and anything that hits you **from behind** takes 1–4 thorns damage back (`glovesThornsMin`/`Max`). Their tooltip has the **Spiked Guard** passive.

### The trees' mobs

Mining living wood can wake something (see [The flesh](#the-flesh-living-wood)). What wakes comes from your **proficiency**: each level adds mobs to your pool, and lower tiers always wake more often (weights 12, 6, 3, 2 for tiers 0–3, `altar.tierWeights`, times your [Lure](#rites-ritual-residue) rank). They all have their own Blockbench models, built on the vanilla mob each takes after, with their own animations (an idle, a walk and one per move), fight with **tell → action → recovery** like the bosses, are quicker than the vanilla mobs they're built on (`wetCaves.*Speed`), and **never drop their gear**; each drops **ancient fragments** and a chance of **enchanted vines** (more with Bounty).

| Mob | Tier | Health | How it fights |
|---|---|---|---|
| **Overgrown Zombie** | 0 | 40 | A zombie half swallowed by the forest floor: a moss cap with grass growing from it, moss up its legs and over its shoulders, vines round its limbs and down its back, mushrooms and flowering azalea on its shoulders, a glyph lodged in its torn chest. At half health it claws that glyph out and **throws** it a few blocks to your side; the glyph sets into the ground as a block and, until it's **mined with a pickaxe**, nothing hurts the zombie (hits clang off; a thread of light runs from it to the glyph). |
| **Reclaimed Skeleton** | 0 | 40 | A skeleton taken back by a living tree: dark roots wound round its bones and grown through its ribs, a branch of blue living leaves from its skull, the tree's teal light in its eyes. A bow. **Four shields circle it**, broken **in order**: the one to hit now glows with a gold glyph in a moss frame; the rest ring and spark. While any are left it can't be hurt. |
| **Forestling** | 0 | 20 | A moss-backed frog of the forest floor with a pink bud growing from its back and glowing eyes (it squats before a hop, and its throat swells before it spits). It fights like a lesser breeze: keeps 8 blocks off in long hops (often round you, not just away) and **spits slow seed pods** that give Entrapment. No fall damage. |
| **Cryptic Husk** | 1 | 50 | A husk bound in burial linen, glowing glyphs cut into its skin, a duplex crystal on a cord. At half health it **splits**: it shudders and blurs, then there are three of it round where it stood. Two are visions (same look, same health, no drops); kill the real one and they die with it. **5% Duplex Crystal** ([rare drop](#rare-drops)). |
| **Archaic Cryptid** | 1 | 50 | A gaunt, hunched stalker with a deer's skull and mossy antlers, long arms ending in claws, ribs through slate-grey skin, mint runes, a tattered shroud; iron boots. It **dashes** through you (crouch and flaring eyes first) and goes invisible for a second when it hits. At half health it's **veiled** for good (only its boots show) and **ambushes**: a shimmer over your head, then it hangs there drawing a bow and looses an **arrow of entrapment**. Hit it in the air: it takes 1.2× and drops without shooting. |
| **Son of the Forest** | 1 | 60 | An oak knight: a carved face with amber eyes and a beard of leaves, great antlers through its helm hung with moss, leaf pauldrons and a cape of leaves over its armour; iron armour with Thorns, an axe close and a crossbow at range, a shield raised whenever you face it close (an axe puts it down for 5 s). At half health its iron **breaks into Protection IV copper** and it takes up a copper shield with **Rush**: a pale line on the ground shows where it'll charge; a hit throws you back and slows you, a miss leaves it stunned with its shield down. |
| **Ancient Disciple** | 2 | 80 | An evoker's shape in hooded ivory robes, a porcelain mask with glowing eyes, prayer beads and a gold halo; a golden sword with **Entrapping III**; it turns arrows from the front aside. At a third of its health it **ascends** and stays up: a glyph is carved dimly into the ground round it (tell), the lines blaze and hurt anyone on them, then it sinks and kneels **drained** (the time to hit it), and rises again. |
| **Exalted Cryptid** | 3 | 100 | The cryptid made king: an obsidian skull, gilded antlers through a gold crown, an ermine-collared purple mantle and a long gold-hemmed cape, gold runes. Its **echo dash**: it splits into 3 echoes standing round you, all of them run at you at once, and partway through the real one swaps bodies with one. Echoes fall to one hit. At 66% it sends out an **anchor**: an echo that runs from you sprint-jumping, trailing soul fire; while it lasts echoes don't fade and each dash makes 5. Break it and every echo goes. |

Health is a multiple of a zombie's (a skeleton's for the Reclaimed Skeleton): ×2, ×2, ×1, ×2.5, ×2.5, ×3, ×4, ×5.

#### Entrapment

Vines bind you: 30% slower (`entrapmentSlowness`), and moving strains against them: every 3 blocks you move (`entrapmentStrainPerHurt`) they bite for 1 damage (more a level, `entrapmentDamage`), through armour. Standing still costs nothing, and vines creep in round the edge of your screen as the strain builds. Forestlings' seed pods, the Archaic Cryptid's arrows and the **Entrapping** enchantment (swords, up to III: 5% a level a hit, `entrappingChancePerLevel`) give it. Entrapping and **Rush** (the copper shield's charge) are mob enchantments: they're on mob gear that never drops and in no enchanting table or loot.

### Items

- **Ancient Fragment**: from every tree mob; the altar's levels 2 and 3 take them, and so do most rites.
- **Enchanted Vines**: a chance from every tree mob (the Forestling's main drop) and in monolith chests; the Forestling's rites take them.
- **Ritual Residue**: from each proficiency level, spent on [rites](#rites-ritual-residue).
- **Duplex Crystal**: 5% from a Cryptic Husk (retextured: a double-ended crystal grown in two halves, teal and violet, a seam of light between them and a glint sweeping along it).
- **Commander's Pauldron** and **Spiked Gloves** (above).

Art: the items, the glyph blocks and the effect icon come from `tools/WetCaveArt.java`; the mobs (models, textures and animations) from `tools/WetCaveMobModels.java`, which writes the Blockbench projects in `src/main/blockbench/entity/` (built on the vanilla mobs' own textures, read from the 1.21.1 client jar in Loom's cache); `java tools/WetCaveMobModels.java --preview <dir>` also renders every model and animation there. Re-run them rather than editing the PNGs or projects.

### Advancements

A **Wet Forested Caves** branch of the Frostbound tab: enter the caves, mine living wood, wake something, reach a proficiency level, perform a rite, take a Duplex Crystal, kill an Exalted Cryptid (challenge), kill a Piglin Commander and make Spiked Gloves.

### Balance and data

- **Config** (`wetCaves`): `generate`, `temperature` (NEUTRAL), `regionSize` (768); the weather (`clear*`, `cloud*`, `rain*Ticks`, `rainChance`); Entrapment (`entrapment*`, `entrapping*`); each mob's moves (`glyph*`, `forestling*`, `husk*`, `cryptid*`, `son*`, `disciple*`, `exalted*`), the Commander (`commander*`) and the gloves (`gloves*`). The pool and rites are under `altar` (`tierWeights`, `residuePerLevel`, `maxRiteRank`, `rite*`, `lurePerRank`) and `livingTrees` (`proficiencyPool`, `woodSpawnPool` for extra mobs a data pack wants in every pool). 20 ticks = 1 second.
- **Biome:** `worldgen/biome/wet_forested_caves.json`; where it generates: `mixin/drycaves/VanillaBiomeParametersMixin` (its box beside the dry caves'), trimmed to the cavern by `MultiNoiseBiomeSourceMixin` (dry first, then wet). **The cave's shape**, where caves are and where each landmark stands: `wetcaves/gen/WetCavernShape`, read by everything else. Carving `WetCavernFeature`, the forest `WetCaveForestFeature`, the landmarks `WetCaveStructure` and `WetCavePiece` (`worldgen/structure/wet_cave.json`, `structure_set/wet_caves.json`).
- **Monoliths:** the shape in `wetcaves/monolith/MonolithShape` (from a seed, like a tree), loot `loot_table/chests/monolith.json`, the Commander `PiglinCommanderEntity`, the gloves `SpikedGloves`.
- **Mobs:** `wetcaves/mobs/` (the base `TreeMobEntity`: the synced move, gear that never drops), their loot in `loot_table/entities/<mob>.json`, models and renderers in `client/wetcaves/`.
- **Look at it:** `./gradlew runScenes -PscenesOnly=wetmobs` (shots `100`–`102` the nine in a row, `103`–`105` each in its big move's tell, `106` at night, `107` from behind) and `-PscenesOnly=wetcaves` (a real world: shots `110`–`117`, the hall, a living tree, a monolith's gate and its courtyard, the altar, the jungle, the clouds and the rain; it logs where the cave is, its trees, monoliths and gold).

Try it: `/locate biome frostbound:wet_forested_caves`, `/summon frostbound:piglin_commander`, spawn eggs in the Spawn Eggs tab, `/frostbound wetweather rain`, `/frostbound livingtree wake`.

## Dry Forested Caves

A hot refuge deep under the frozen Overworld: a huge cavern of sand and acacias, lit by froglights and lanterns, with Nether fortress ruins burning on its floor.

### Where they are

- **Deep underground, inland, under hot and dry climate:** where deserts and badlands would be if it weren't winter (on the surface it's snowy plains and sparse forest like everywhere else). The cavern runs from about y -36 (the floor) to y -4 (the roof). At y -24, 4.8% of the underground is inside one (2.4% with Tectonic's terrain), against Lush Caves' 7–8%. Every cave grows out of a core deep in the biome, so there are no stray pockets: each one is a proper cave with a main floor.
- **The biome is the cavern.** Wherever F3 says Dry Forested Caves you're in (or in the rock just round) a carved cavern, and every cavern is the biome: the biome only goes in columns the cavern opens, from 16 blocks over the roof down 70 blocks (into the rock under the floor), and it's there whatever vanilla would have picked (`drycaves/CavesBiomeFilter`, applied to the Overworld's biome source). `/locate biome frostbound:dry_forested_caves` sends you standing on the cavern's floor (the band is taller than the search's 64-block steps, so it finds the caves from any height).
- **From above:** like azaleas over Lush Caves, an **acacia** grows out of a patch of **sand and red sand breaking through the snow** over the cavern, the snow and grass cleared off it (about one chunk in three over it; never on water, so a cave under a lake shows none). The acacia comes first, tried at a few spots for room among the spruces, and the patch is laid round it, so every patch has its tree.
- **Finding one:** craft the [Wayward Spores](#wayward-spores): they grow as a cave nears, and used on podzol they grow a tendril pointing the way.
- Only new chunks get them; `dryCaves.generate: false` turns them off (restart). Chunks generated by an earlier build keep what they had, so check them in a new world.

### The cavern

- **Floor:** soft patches of **sand and red sand** over sandstone (so it never drops into a cave below), gentle dunes, a savanna of **acacias** (2–5 tries a chunk, each needing open air 8 blocks up for its canopy: about two trees per cave chunk, more on the ledges), dead bushes, and **froglight veins**: thin winding lines of froglight set flush into the floor (ledges too), each stretch mostly one colour, that light it. Acacias grow before anything else on the floor, so they get the room first, and each leaves dirt under its trunk, so a sapling can be planted back where you cut one (it needs light 9 to grow: by a vein, a lantern or a torch). Water and lava in the rock round it are sealed off.
- **Slopes and walls:** towards the walls the ground climbs, 5 to 15 blocks by the wall depending on the stretch. It isn't a staircase: the climb steepens towards the wall like scree, rocky lumps stand out of it there, and in places it breaks into **terraces** of uneven height (flat shelves with short risers), eroded mesa rather than steps. Inside, the slopes are **layered rock**, bands of terracotta in savanna colours (orange, red, brown, yellow, white, grey) that undulate a few blocks; gentle slopes and shelves are topped with podzol and coarse dirt, steep risers show the bare bands. The **roof curves down** over the outer 40% of the slopes to meet the ground (3 blocks of room at the very wall), so the cavern closes like a cave instead of ending in a sheer wall, and the rock round the cavern and the roof where it comes down wear the same bands two blocks deep. The raised ground is called the **ledges** (low ledge 3–7 blocks up, high ledge 8 and up) for what grows there: **[giant mushrooms](#giant-mushrooms)** (harvested like any other; dozens round one cavern, their flared feet rooted into the slope or terrace beside them) and small brown mushrooms.
- **Roof:** about 32 blocks up, a crust of **rooted dirt** with **hanging roots**, **froglights** set into it (mostly ochre) and **chains** of 1–8 links hanging down with a **lantern** on the end.
- **Warm:** with Tough As Nails, anywhere in the biome is **Hot** (`dryCaves.temperature`; TAN otherwise treats everything underground as neutral). Hot all the time gives you hyperthermia, so come down to thaw out, not to live. Snow never falls, the fog is a dusty orange and ash drifts in the air.

### Nether fortress ruins

Ruins stand on the cavern floor, snapshots of the Nether, each ringed by **netherrack with fire burning on it**. They come in **pairs**, and **every cave has at least two**: the best spot in each cave always gets a ruin, and every ruin brings a compact partner (a room or a spawner platform) 20–50 blocks away. Big caves get a pair every few chunks. A ruin stands on the main floor or a broad flat stretch of ledge.

- **Ruined bridge:** a stretch of fortress bridge on three arched piers, one end broken off and a gap fallen out of the middle, rubble underneath and a chest under an arch.
- **Ruined room:** a nether brick chamber with one corner caved in and most of its roof down, fence windows, nether wart on soul sand and a chest.
- **Blaze spawner platform:** steps up to a platform with a **blaze spawner**, broken fencing and stumps of corner pillars; sometimes a chest.

Chests (`loot_table/chests/nether_ruin.json`) hold mostly **blaze powder**, **gold** (nuggets, ingots, the odd block, golden gear, golden apples, golden horse armour) and **iron**, plus blaze rods, Compressed Coal, nether wart and fire charges. **Never diamonds** (those belong to Purgatory).

### With Tectonic

The pack's terrain mod. Tectonic replaces the noise behind biome placement (depth, climate, continents) and the terrain, and the caves place themselves from that same noise, so they follow it: they still come out deep, inland and under dry land, just a little rarer. Its lava tunnels run below the cavern's sandstone floor and its underground rivers near sea level, well above the roof. The whole GameTest suite runs with it too (`gradlew runGametest -Ptectonic`, also on every push), and `gradlew runScenes -PscenesOnly=drycaves -Ptectonic` shows the caves on its terrain. Checked with Tectonic 3.0.28 and Lithostitched 1.8.1, the pack's.

### Mobs

- **Blazes** come from the ruins' spawners and act like any blaze, but in the caves they only notice you from **20 blocks** (`blazeFollowRange`; vanilla 48).
- **Wither skeletons** spawn **only round the ruins**, and only as **warbands** (below): nothing hostile spawns in the caves themselves, and the ruins have their own spawn list covering each ruin, its fire ring and 8 blocks past it. Like a Nether fortress they spawn whatever the light (`maxSpawnBlockLight`, 15), since the ruins burn. They're wither skeletons in every way (Wither on hit, flaming arrows, the wither skeleton's drops) in four kits:

| Mob | Kit | In the band |
|---|---|---|
| **Wither Minion** | unarmed | summoned by the Mage mid-fight |
| **Wither Skeleton Soldier** | iron chestplate, stone axe, a black shield | 2, the shield line |
| **Wither Skeleton Archer** | chainmail leggings and boots, bow | 2, behind the line, volleys |
| **Wither Mage** | gold chestplate and leggings, the **Wither Staff** (mob-only: it never drops and is in no loot table) | the leader, at the back |

- **All four drop Compressed Coal** on top of a wither skeleton's loot: 25% one, 10% two.

#### Warbands

What spawns round a ruin is a **Wither Mage with 2 Soldiers and 2 Archers** (`bandSoldiers`, `bandArchers`), never within 48 blocks of another Mage (`bandSpacing`), so each stretch of ruin has one band, kept until it's beaten. They fight as a unit:

- **The shield line.** The Soldiers stand side by side **3 blocks in front of the Mage, between it and you** (`lineDistance`), shields up, and hold there; they only break off to charge someone who comes within **4.5 blocks** (`engageRange`). While their Mage lives, **arrows do 40%** to them (`soldierProjectileDamage`; you hear the shield take it).
- **The Mage keeps back** 10 blocks from you while it has Soldiers (`mageKeepBack`), healing and summoning (below). Once its line is gone it fights like the rest.
- **Volleys.** Every 8 s (`volleyCooldownTicks`) the Mage **sounds a horn**: its Archers stop, draw together with flames at their bows (the tell, 1.2 s, `volleyTellTicks`), then **loose 3 flaming arrows each at once** in a fan (`volleyArrows`), and stand with their bows down for 1.5 s (`volleyRecoveryTicks`): the moment to close in.
- **One target.** What one of them fights, the whole band fights.
- **Kill the Mage first.** The band breaks: its summoned minions crumble to soul dust, the rest are **staggered** (Slowness II and Weakness for 6 s, `leaderlessTicks`), the Soldiers' shields stop covering them and nobody calls volleys any more.
- **Spoils.** Players near the band see a **boss bar**, "Wither Warband" (red, "leaderless", once the Mage is down), with the band's health. When the **last member falls** (all of them killed, a player among the killers) the spoils drop where it fell, with a burst of experience (60) and a chime: **4–8 gold ingots, 3–6 Compressed Coal, 4–10 nether bricks**, a 25% chance of a **Fungal Harvest** book and a 10% chance of a **wither skeleton skull** ([rare drop](#rare-drops)). Players near get **Broken Ranks**. Data: `loot_table/gameplay/warband_spoils.json`.
- **The Wither Mage** casts when another wither skeleton near it (any kind, within `mageRange`, 10 blocks) **falls below half health**, at most every 15 s (`mageCooldownTicks`). **Tell:** it stops, raises its arms and soul fire spirals up round it (1.25 s, `mageTellTicks`). **Cast:** it heals the **2** most hurt wither skeletons near it by **5 hearts** each (`mageHealTargets`, `mageHealAmount`) and **summons a Wither Minion** beside itself (unless 3 summoned minions are already round it, `mageMaxMinions`). **Recovery:** it stands still for 1 s (`mageRecoveryTicks`), an opening. It never heals itself: kill it first. Summoned minions drop nothing, so the mage can't be farmed.

### Compressed Coal

Four coal in a square make one **Compressed Coal**, which burns for **8000 ticks** in a furnace (40 items; the four coal it took burn 32). `compressedCoalBurnTicks` sets it (restart). Wither skeletons in the caves and the ruins' chests drop it too.

### Balance and data

- **Config** (`dryCaves`): `generate` (true), `temperature` ("HOT"; ICY, COLD, NEUTRAL, WARM or HOT), `compressedCoalBurnTicks` (8000), `blazeFollowRange` (20), `maxSpawnBlockLight` (15: any light), `mageCooldownTicks` (300), `mageRange` (10), `mageHealTargets` (2), `mageHealAmount` (10.0), `mageTellTicks` (25), `mageRecoveryTicks` (20), `mageMaxMinions` (3). 20 ticks = 1 second.
- **Biome:** `worldgen/biome/dry_forested_caves.json` (spawns, colours, music, features). Where it generates: `mixin/drycaves/VanillaBiomeParametersMixin` (temperature, humidity, continentalness, erosion and depth ranges; they stop just short of Dripstone Caves' and the Deep Dark's, since overlapping ranges make vanilla's lookup depend on what it looked up last). Trimmed to the cavern by `mixin/drycaves/MultiNoiseBiomeSourceMixin`; `/locate` lands on the floor through `ServerWorldLocateMixin`. **The cavern's shape** (floor height, the slopes, terraces and ledges, the roof meeting them, the rock's bands: `stratum`, the froglight veins: `vein`): `drycaves/CavernShape.java`; the bands' colours and thicknesses are `STRATA` in `DryCavernFeature`; every decoration and the ruins read it, so they always find the floor.
- **Decorations:** `worldgen/placed_feature/dry_caves_*.json`: acacias (`dry_caves_acacias` on the main floor, `dry_caves_ledge_acacias` on the ledges, before anything else), dead bushes, giant mushrooms (14 tries a chunk on the ledges; a shape only goes where its stem is clear above its foot, whose bottom 4 layers may root into the slope, and three quarters of its cap) and small mushrooms (on the ledges), placed with the `frostbound:cavern_floor` placement modifier (`"on": "floor" | "ledge" | "high_ledge" | "any"`), which a data pack can use for more.
- **Ruins:** `worldgen/structure/nether_ruin.json` (the wither skeletons' spawn list), `worldgen/structure_set/nether_ruins.json` (every chunk a candidate; which ones get ruins, and the partners, is `drycaves/ruins/NetherRuinStructure`), the biome tag `frostbound:has_structure/nether_ruin`, the layouts in `drycaves/ruins/NetherRuinLayout.java`.
- **Mob loot:** `loot_table/entities/wither_{minion,soldier,archer,mage}.json` (copies of the 1.21.1 wither skeleton's with the Compressed Coal pool added).
- **Textures:** `item/compressed_coal.png` and `item/wither_staff.png` come from `tools/DryCavesTextures.java` (pixel grids): edit it and run `java tools/DryCavesTextures.java` rather than editing the PNGs. The mobs use the wither skeleton's model and texture; their kit tells them apart.
- **Check it in a real world:** `./gradlew runScenes -PscenesOnly=drycaves` makes a normal world (seed 12345), finds a cavern and a ruin, and takes shots `50`–`58` (the floor, the roof, the slopes, a ruin from both sides, a warband in formation, a sand patch on the surface). It logs where it found them and how long the chunks took.

Try it: `/locate biome frostbound:dry_forested_caves`, `/locate structure frostbound:nether_ruin`, `/summon frostbound:wither_mage`, spawn eggs in the Spawn Eggs tab after the wither skeleton's, `/give @s frostbound:compressed_coal`.

## Cave progression

What the [Dry Forested Caves](#dry-forested-caves) are for: one armour set, two tools, two weapons, an enchanted book, an ability scroll and an alchemy station, all from what you find down there (acacia, Mushroom Samples and spores, Luminescence, the ruins' loot). Each has its advancement in the **Frostbound** tab.

### Materials

- **Silk:** a [rare drop](#rare-drops) from spiders a player kills (5%).
- **Duplex Crystal:** a rare drop (5%) from [Cryptic Husks](#the-trees-mobs) in the Wet Forested Caves.
- **Hallucinogenic Condensation:** a Duplex Crystal in the middle, 12 Mushroom Samples in each other slot.
- **Ancient Tome:** a book in the middle, a Living Wood above, below and to each side (the other four slots empty). The base of the scrolls and books; it will do more with the Wet Caves.
- **Ancient Fragment:** a fairly common drop from the Wet Caves' Overgrown, Cryptic and Devout mobs; unobtainable until then.
- **Heart of the Safari:** 64 Living Wood in the middle, 64 acacia logs above, below and to each side.
- **Living Wood:** the flesh of the living trees, under their bark (see [Living Trees](#the-flesh-living-wood)). No world generation yet, so only from a tree placed with the command.

### Recipes

Slots are counted in stacks where a number is given: "64 acacia logs" is 64 in that one slot, and a craft takes them all (any acacia log, stripped or not, will do). Recipes can sit anywhere the pattern fits (a two-row one can shift down one) and work mirrored.

| Makes | Top row | Middle row | Bottom row |
|---|---|---|---|
| Hallucinogenic Condensation | 12 samples ×3 | 12 samples, Duplex Crystal, 12 samples | 12 samples ×3 |
| Ancient Tome | –, Living Wood, – | Living Wood, book, Living Wood | –, Living Wood, – |
| Heart of the Safari | –, 64 acacia logs, – | 64 acacia logs, 64 Living Wood, 64 acacia logs | –, 64 acacia logs, – |
| Savanna Bow | 32 samples, 64 acacia logs, Silk | 64 acacia logs, Heart of the Safari, Silk | 32 samples, 64 acacia logs, Silk |
| Fireglade Headband | 4 gold ingots, redstone block, 4 gold ingots | 8 compressed coal, –, 8 compressed coal | (or one row lower) |
| Fireglade Robes | 8 compressed coal, redstone block, 8 compressed coal | 4 gold ingots, 8 compressed coal, 4 gold ingots | –, gold block, – |
| Fireglade Sandals | 8 compressed coal, –, 8 compressed coal | 4 gold ingots, –, 4 gold ingots | (or one row lower) |
| Fungal Harvest I / II / III | 4 / 10 / 16 samples ×3 | samples, Ancient Tome, samples | samples ×3 |
| Vision Dash scroll | –, Hallucinogenic Condensation, – | –, Ancient Tome, – | –, Hallucinogenic Condensation, – |
| Nether Blade (64 charges) | –, lava bucket, – | 8 compressed coal, gold block, 8 compressed coal | –, 12 gold ingots, – |
| Mushroom Scythe | 64 samples, 64 samples, – | –, iron hoe, 64 samples | –, stick, – |
| Mushroom Chopper | 64 samples, 64 samples, – | 64 samples, iron axe, – | –, stick, – |

("Samples" are Mushroom Samples; the lava bucket leaves its bucket.) When more than one fits, the recipe that takes the most wins: 10 samples a slot make Fungal Harvest II, 9 still make I. These recipes (type `frostbound:crafting_counted`, see [How it's put together](#how-its-put-together)) aren't in the recipe book and a crafter can't make them. The Ancient Tome and the Vision Dash scroll are ordinary shaped recipes.

**Still a placeholder:** the alchemy station (a brewing stand, a cauldron, a copper ingot, a spruce slab and two spruce stairs, shapeless). Files in `data/frostbound/recipe/`.

### Temperature

The cave gear reads your temperature in five steps: **Freezing, Cold, Neutral, Hot, Burning**. With Tough As Nails these are its Icy, Cold, Neutral, Warm and Hot (so standing in the caves, Hot for TAN, is Burning). Without TAN it goes by where you stand: the caves are `dryCaves.temperature`, elsewhere the biome's °C (`compat/BodyTemperature`).

### Fireglade armour

Light acacia-and-ember clothing, three pieces and no leggings: the **Headband** (1 armour, 110 durability), the **Robes** (2, 160) and the **Sandals** (1, 130). Leather's enchantability, repaired with acacia logs. On you the headband is a band round your head with a gold stripe, the robes a tunic with a gold sash, the sandals soles with a strap.

- **Cooling** (each piece): a third of a step cooler for Tough As Nails (`firegladePiecesPerCoolingStep`, 3). The full set is one step: standing in the caves you get **Hot**, never **Burning**. Like TAN's own cooling armour it never makes you Icy.
- **Fireglade** (set bonus, all three, while Hot or Burning): **+12 armour, +0.3 attack speed and +5 mining speed on giant mushrooms** (added to the tool's speed). It's the Fireglade effect, shown with the other effects, which comes and goes with the conditions.

### The mushroom tools

**Mushroom break power** is how many giant mushroom blocks one break takes ([Giant Mushrooms](#giant-mushrooms)): a hoe's on caps (wood 1 to netherite 5), an axe's on the stem's active layer (5). Hoes and axes show it with their stats.

| Tool | Is a | Break power | Attack damage | Attack speed |
|---|---|---|---|---|
| **Mushroom Scythe** | hoe (only) | 6 | 7 | 0.7 |
| **Mushroom Chopper** | axe (only) | 6 | 6 | 0.9 |

Both are iron tier for what they can mine, 1000 durability, repaired with Mushroom Samples.

- **Fungi Milestone** (both): **+1 break power for every 250 mushroom blocks the tool has mined, up to +4** (every block of a break counts, the carved and swept ones too; not in creative). The tooltip shows the count; a message says when it passes a milestone. **The tool grows with it:** white spots on the cap at the first milestone, mycelium wrapping the handle at the second, little brown mushrooms sprouting at the third, and at the last the spots, threads and sprouts glow teal with spores drifting up (animated). (The item model's `frostbound:milestone` predicate, 0.25 a milestone.)
- **Fungal Harvest** (enchanted book, I–III): **+1 break power a level** on any hoe or axe. It isn't on the enchanting table: it's crafted from an Ancient Tome and Mushroom Samples ([Recipes](#recipes)), and a quarter of the Nether ruins' chests have a book (a random level).

### Nether Blade

A sword whose base is **unbreakable**, fed with lava. **Right-click a lava source** (it's used up) or **craft it with a lava bucket** (anywhere in a 2×2 or 3×3 grid; the bucket comes back) for **64 charges**, 128 at most; a newly crafted blade starts with 64 (its recipe takes a lava bucket). The bar under it shows the charges, the tooltip the count.

- Mobs that aren't Frozen: **4 attack damage**, and each hit has a **50%** chance to use a charge.
- **Frozen mobs**: **8 attack damage** and they burn as with **Fire Aspect III** (12 s; Frozen mobs take double fire damage); each hit uses **2 charges**, **4** on a Frozen boss (the entity tag `frostbound:bosses`: the Ender Dragon, the Wither, the Warden, the Elder Guardian, the Alpha Wolf and `#c:bosses`).
- **No charges:** 1 attack damage.

**Its look follows the charges:** empty, it's only the hilt (a nether brick guard, a blaze-rod grip and a cold, soot-black mouth); fuelled, the mouth glows and a flickering flame burns out of it in the shape of a blade (animated; the item model's `frostbound:fueled` predicate).

Its tooltip, the **Molten Edge** passive, one short line each:

> <span style="color:#FF5555">Molten Edge</span>
> Frozen mobs take 8 damage and burn.
> Costs 2 charges a hit (4 on bosses).
> Other hits: 50% chance to cost 1.
> Lava refuels it: +64, up to 128.
> Empty, it's only a hilt: 1 damage.

### Savanna Bow

A little more damage than a bow (2.5 an arrow before speed, a bow's are 2), and the rest depends on your temperature when you let go:

| Temperature | Draw | Arrows | On hit |
|---|---|---|---|
| Freezing | slower (×0.6) | 3 | freezes (below) |
| Cold | a little slower (×0.8) | 2 | Slowness II for 3 s |
| Neutral | normal | 1 | pierces 1 enemy |
| Hot | faster (×1.3) | 1 | burns for 2 s |
| Burning | fastest (×1.6) | 1 | burns for 4 s |

A shot uses one arrow; the extra ones fan out 8° apart and can't be picked up (like Multishot). The draw animation goes at the same speed. It takes the bow's enchantments.

**It looks like your temperature:** icy blue wood and a frosted string when Freezing, frost-dusted acacia when Cold, plain acacia when Neutral, sun-baked red when Hot, and glowing coals that pulse when Burning (all with their own drawing frames; the item model's `frostbound:temperature` predicate, 0 to 1 from Freezing to Burning, goes by whoever holds it, yours for a bow on the ground).

The tooltip says what it does right now, then gives its stats like vanilla's (dark green, under the enchantments):

> Savanna Bow
>
> <span style="color:#FFAA00">Savanna Winds</span>
> Changes with your temperature.
> Right now: <b><span style="color:#55FFFF">Freezing</span></b>
> Fires 3 arrows that freeze.
>
> <span style="color:#00AA00">&nbsp;8-13 Damage</span>
> <span style="color:#00AA00">&nbsp;1.67s Draw Time</span>

The temperature is bold in its colour (Freezing aqua, Cold dark aqua, Neutral green, Hot gold, Burning red). The damage is a full draw's (always a critical: 3 × 2.5 rounded up, plus up to half again and one), without enchantments, like vanilla's stat lines; the draw time is at your temperature now (a bow's 1 s divided by the draw speed).

**Freezing** comes in two steps (the Ice Bound effect):
1. The first hit **roots** the mob in ice up to its middle: it can't move or act for 1.25 s.
2. A second hit while it's rooted, or within 6 s of the first, **encases** it in a block of ice for 4 s. The **next hit on it does 150% damage** and breaks it out (in a shower of ice).

The arrows of one volley only count once. The ice is a block display that follows the mob (left-over ones are cleared when they load).

### Vision Dash (ability scroll)

Ability scrolls go in their own Trinkets slot, **Ability Scroll** (a group of its own beside your inventory). The **Vision Dash** scroll: **sneak + jump in mid-air** to dash **4 blocks** the way you're looking (less if something's in the way), **invulnerable for 8 ticks**, leaving a **vision** where you were: a see-through copy of you with **1 health** that draws hostile mobs within 16 blocks off you (bosses ignore it). It lasts 10 s or until hit; one vision at a time (a new dash takes the old one away). It recharges in **6 s**, shown next to the hotbar like the attack indicator: a scroll filling up from the bottom (past the attack indicator's spot, on the side away from the off-hand).

### Luminescence

Mining a **froglight** with an **iron pickaxe or better** (`frostbound:mines_luminescence`) drops **0–2 Luminescence** instead of the block; **Silk Touch** keeps the froglight; anything else gets nothing. That's every froglight (`data/minecraft/loot_table/blocks/*_froglight.json`), the caves' veins and roof included.

### The alchemy station

One item that sets up a little workshop. **Hold it** and the station shows where it would go (white if it fits, red if not); **right-click** to place it, facing you. With the centre block at 0,0,0, x to the right, y up and z away from you:

| Where | Block |
|---|---|
| 0, 0, 0 | spruce slab (upper half) |
| −1, 0, 0 and 1, 0, 0 | spruce stairs, upside down, facing the slab: a table three wide with legs at the ends |
| −1, 1, 0 | brewing stand |
| 1, 1, 0 | Distillation Machine (its window to the front) |
| −2, 0, −1 | Mixing Cauldron |

**Breaking any block of it takes the whole station down and gives the item back** (the brewing stand spills what's in it, the cauldron its unblended potions). A station an explosion has taken a block from gives no item back. Which blocks belong to a station is saved per world.

#### The Distillation Machine (concentrates)

Turns a brewing ingredient into a **concentrate** that brews a longer, stronger potion. Right-click it:

- **Centre:** one brewing ingredient (sugar, blaze powder, a golden carrot, glistering melon...), the concentrate's base.
- **The 8 slots round it:** modifiers. **12 redstone** in a slot: **+30 s**. **6 Luminescence** in a slot: **+12.5% strength**. A slot with anything else, or too little, makes nothing.
- **The side slot:** Mushroom Samples, by the slots used: 1 → 3, 2 → 6, 3 → 9, 4 → 12, 5 → 18, 6 → 24, 7 → 30, 8 → 42.
- **Spores:** 50 × 1.2ⁿ (rounded up) for n slots used: 60 for one slot up to 215 for eight. The screen shows your spores and the cost (red if short) and the samples needed under their slot.

Take the concentrate from the result slot and it all gets used. It's named after its slots: 2 redstone slots make it **Lengthy**, 4 **Very Lengthy**, 6 **Ultra Lengthy**, and Luminescence likewise **Strong**, **Very Strong**, **Ultra Strong**: "Lengthy Strong Blaze Powder Concentrate". Its tooltip shows exactly what it brews (the effect, its level and duration) in an Awkward Potion, or what it adds when used like its base (redstone, glowstone, a fermented spider eye...).

**In a brewing stand** (any, by hand or hopper) a concentrate does what its base does, and the potion comes out boosted: every effect +30 s per redstone slot (not instant ones), and its **level scaled by the strength bonus and rounded to the nearest level** (+50% turns I into II; +25% leaves I but makes III of II), never lower. It's named for it ("Lengthy Very Strong Potion of Swiftness"). Potions only have whole levels, so the strength bonus works in steps.

#### The Mixing Cauldron

Blends 2 to 5 potions into one bottle:
1. **Pour** drinkable potions in (right-click with each; you get the bottle back). Sneak-right-click with a glass bottle to take the last one back.
2. **Add spores:** right-click with an empty hand, **20 spores a potion** (`blendSporesPerPotion`).
3. **Bottle it:** right-click with a glass bottle for a **Blended Potion** with every effect, each lasting **40%** of what it did for 2 potions, **45%** for 3, **50%** for 4, **55%** for 5 (an effect in more than one keeps its strongest, then longest). Instant effects stay instant.

The liquid rises with each potion and takes their colours.

### The Frostbound advancements

A tab of its own, **Frostbound** (on packed ice). It holds the Dry Forested Caves line: Follow Your Nose (craft Wayward Spores), A Warm Refuge (find the caves) → Fungal Specimen (a Mushroom Sample) → Mushroom Reaper (a Scythe or Chopper) → Spore Lord (the last Fungi Milestone), Now You See Me (a Vision Dash); Fortress in the Sand (a ruin) → Staff Meeting (kill a Wither Mage) → Broken Ranks (defeat a whole warband), Ruins' Secret (a Fungal Harvest book), Lava-Fed (fuel a Nether Blade); Cold Light (Luminescence) → Station Ready → Distilled, Cocktail Hour → Five-Way Blend; Dressed for the Heat (the Fireglade bonus); Sun and Frost (a Savanna Bow) → Shatter (break a mob out of its ice). And the Wet Forested Caves line: Under the Canopy (find the caves) → Heartwood (living wood) → Something Stirs (wake something in a tree) → The Ancients Listen (an offering) → Rites of the Grove (a rite), Two of a Kind (a Duplex Crystal), Exalted No More (a challenge: kill an Exalted Cryptid); Storm the Monolith (a Piglin Commander) → Watch Your Back (Spiked Gloves). Later parts of the mod's progression will join it. Frostbound-only events use the trigger `frostbound:event` (`"conditions": {"event": "vision_dash"}`; the events are listed in `advancement/FrostboundEvents`).

### Balance and data

- **Config:** `caveGear` (`firegladePiecesPerCoolingStep` 3, `firegladeArmor` 12, `firegladeAttackSpeed` 0.3, `firegladeMushroomSpeed` 5, `scytheBreakPower` / `chopperBreakPower` 6, `milestoneBlocks` 250, `milestoneMaxBonus` 4, `fungalHarvestPerLevel` 1; `netherBlade`: `damage` 4, `frozenDamage` 8, `emptyDamage` 1, `chargeChance` 0.5, `frozenCharges` 2, `frozenBossCharges` 4, `frozenFireSeconds` 12, `lavaCharges` 64, `maxCharges` 128; `savannaBow`: the five `...Draw` speeds, `freezingArrows` 3, `coldArrows` 2, `spreadDegrees` 8, `slownessSeconds` 3, `slownessLevel` 2, `neutralPierce` 1, `hotBurnTicks` 2, `burningBurnTicks` 4, `arrowDamage` 2.5; `iceBound`: `rootTicks` 25, `chillTicks` 120, `encaseTicks` 80, `shatterMultiplier` 1.5), `visionDash` (`distance` 4, `invulnerableTicks` 8, `cooldownSeconds` 6, `visionSeconds` 10, `lureRadius` 16), `alchemy` (`redstonePerSlot` 12, `luminescencePerSlot` 6, `secondsPerRedstoneSlot` 30, `potencyPerLuminescenceSlot` 0.125, `sampleCosts`, `sporeBase` 50, `sporeGrowth` 1.2, `blendKeeps` [0.4, 0.45, 0.5, 0.55], `blendSporesPerPotion` 20). The Fireglade bonus's armour and attack speed are fixed when the effect is registered (restart); the rest is read when used.
- **Tags:** `frostbound:fireglade`, `fungi_milestone`, `mushroom_tool_materials`, `nether_blade`, `savanna_bow`, `vision_dash`, `ability_scrolls`, `mines_luminescence`, `enchantable/fungal_harvest`, entity `frostbound:bosses`; Trinkets' `ability/scroll`. **Enchantment:** `enchantment/fungal_harvest.json`. **Loot:** the Fungal Harvest pool in `loot_table/chests/nether_ruin.json`, the froglights, silk in `data/minecraft/loot_table/entities/spider.json` (a copy of 1.21.1's with the pool added). **Advancements:** `advancement/frostbound/`.
- **Textures:** the hand-drawn items (Fireglade's icons, the Scythe and Chopper and their milestone looks, Luminescence, the concentrate's test tube, Compressed Coal, Silk, the condensation, the Ancient Tome and Fragment, the Heart of the Safari, the Nether Blade's hilt and flame) are pixel grids in `tools/CaveItemArt.java`; the recoloured ones (the armour layer, the Savanna Bow's five temperatures, the station's icon, the Distillation Machine and its screen, the scroll, the effects) come from `tools/CaveGearTextures.java`. Edit them and run `java tools/CaveItemArt.java` / `java tools/CaveGearTextures.java` rather than editing the PNGs. **Animated:** the Heart of the Safari beats twice and the pulse climbs its acacia to the canopy, the condensation swirls, Luminescence twinkles, the tome's rune and the fragment's glyph breathe, a fuelled Nether Blade's flame blade flickers, a Burning Savanna Bow's coals pulse, the Vision Dash scroll's sigil wakes now and then, the concentrate bubbles, and a Scythe or Chopper at its last milestone drifts spores. The Mixing Cauldron uses vanilla's cauldron models; the vision is drawn with its player's skin.

Try it: `/give @s frostbound:fireglade_robes`, `/give @s frostbound:mushroom_scythe`, `/give @s frostbound:nether_blade`, `/give @s minecraft:lava_bucket`, `/give @s frostbound:savanna_bow`, `/give @s frostbound:vision_dash_scroll`, `/give @s frostbound:alchemy_station`, `/give @s frostbound:luminescence 32`, `/give @s frostbound:mushroom_sample 64`, `/frostbound spores set 1000`, `/summon zombie ~ ~ ~ {Frostbound:1b}`.

## Locators

Items that lead you to a place, so getting there is a short journey rather than wandering about hoping to stumble on it. Every boss and mini boss will get one. Code: `com.frostbound.locators` (`Locators` registers them), `client/locators` (their models), art from `tools/LocatorItemArt.java` (`java tools/LocatorItemArt.java`; it writes the textures and the item models). Balance in `locators` in the config.

### Wayward Spores

A clump of mushrooms bound in copper wire round a spider eye, for finding the [Dry Forested Caves](#dry-forested-caves).

- **Recipe:** a mushroom (red or brown, any mix) in the middle of each side, a **spider eye** in the centre, **copper ingots** in the corners. Unlocks in the recipe book when you pick up a mushroom or a spider eye.
- **They grow as a cave nears** and shrink again as you go away, six stages (Dormant, Stirring, Budding, Swelling, Ripening, Bursting; the tooltip says which): within 6000 blocks of a cave they stir, then 3000, 1200, 400, and **fully grown within 48 blocks** (spores drifting off them). Only x and z count, so standing over a cave is like standing in it. They sense caves in a **12,000 × 12,000 square** round you (`sporeRange`: 6000 each way; `sporeStageDistances`).
- **Use them on podzol** and the ground heaves, then a **tendril** of mushroom stem (brown warts on it) bursts out, rears up and bends over to reach along the ground towards the nearest cave, its swollen red cap gliding a block ahead of the stalk, squelching and spattering as it goes. It's 12 blocks long (`tendrilLength`), a block every 3 ticks, stops against anything solid, and stays: real blocks, a signpost. Mushrooms push up out of the podzol round its foot. With no cave in reach the ground only stirs ("The spores find nothing to reach for."). 5 s before they'll do it again (`tendrilCooldownTicks`).
- How they find caves (`DryCaveFinder`): the world in 512-block tiles, each looked over once on a background thread (biome at a 32-block grid, then the cavern itself at hits, the same `CavernShape` the carving uses) and remembered while the server runs. So the first look over a fresh area takes a moment (a few seconds for the whole square when there's nothing near), and the spores keep their stage meanwhile.

### Bone Compass

A compass cased in bone that points to an [Alpha Wolf](#alpha-wolf)'s den.

- **Recipe:** a **compass** in the centre, **bone blocks** above and below, **bones** either side. Unlocks when you pick up a bone block or a compass.
- **Its den is set once, when it's crafted:** the nearest den whose Alpha still lives, from where you crafted it (one got another way finds its den the first time it's in a player's inventory). It goes down the world's dens ([they're in rings round spawn](#alpha-wolf)) nearest first, out to 128,640 blocks (`compassRange`: 201 spacings of the old 640-block den grid; dens stop at 30,000 anyway), skipping cleared dens and pointing at where the den really is (shifted to level ground), a few milliseconds each server tick so a long search never stalls the server; the needle spins until it's found. With none in reach it says "No den in reach" and looks again every 30 s (`compassRetryTicks`). The needle swings and settles like a lodestone compass, and spins in another dimension.
- **It gnaws at you:** held in either hand it bites for **half a heart every 3 s**, through armour (`compassDamage`, `compassDamageIntervalTicks`; damage type `frostbound:bone_compass`). In a pocket it's quiet.
- **It crumbles once its den is cleared**, that is once that den's Alpha is killed (`alpha/den/ClearedDens`, saved per world): in a puff of bone dust, with a message.

Look at them with `./gradlew runScenes -PscenesOnly=locators` (shots `90`–`93`: the tendril growing, grown, from the side, and every spore stage and two compasses in frames). Try them in game: `/give @s frostbound:wayward_spores`, `/give @s frostbound:bone_compass`.

## Rare drops

A rare drop is announced to the player who gets it, with a ding (a bell; very rare ones add a level-up chime):

- **Rare** (5–10%): "**▓Rare drop!▓**" in bold gold, then "You found **Silk**! (5% chance)": the item's name in green, the drop's own chance in grey.
- **Very rare** (2–5%): "**▓ Very rare drop!▓**" in bold red, then "You found **Wither Skeleton Skull**! (2.5% chance)": the name in aqua.

The ▓ are vanilla's scrambled (obfuscated) letters, and hovering over the item's name shows it. Only that player sees it.

| Drop | From | Chance | Tier |
|---|---|---|---|
| Silk | spiders | 5% | rare |
| Wolf Tooth | pack wolves | 10% | rare |
| Mark of the Pack | the Alpha Wolf | 10% (more with Looting) | rare |
| Wither Skeleton Skull | the caves' wither skeletons and Wither Mage | 2.5% (more with Looting) | very rare |
| Duplex Crystal | Cryptic Husks (Wet Caves) | 5% | rare |
| Wither Skeleton Skull | a warband's spoils | 10% | rare |

A loot entry opts in with the loot function `{"function": "frostbound:rare_drop", "chance": 0.05}`, giving its chance (keep it the same as the entry's `random_chance`; the base chance is shown, before Looting). The chance picks the tier: 5% and up is rare, under 5% very rare. A data pack can add it to any table. The player is the killer (`last_damage_player`, or the attacker), or the one who broke the block or opened the chest; loot nobody got stays quiet. The tier sets the title and colours (`drop.frostbound.<tier>` in the lang file, the chance `drop.frostbound.chance`); code can listen with `RareDrops.FOUND`.

## Development workflow

You need **JDK 21** (Temurin 21 from adoptium.net). If Gradle picks up the wrong Java on a machine, point it at JDK 21 in that machine's **own** `~/.gradle/gradle.properties` (not the project's, which is shared through git):

```
org.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-21.0.13.10002-hotspot
```

The Windows PC already has this set up.

**Setting up on the Mac (once):** *(done on the MacBook: repo at `~/Developer/Frostbound`)*
1. Install Temurin 21. Without Homebrew, extract the macOS aarch64 `.tar.gz` from adoptium.net into `~/Library/Java/JavaVirtualMachines/` (no admin password needed). With Homebrew: `brew install --cask temurin@21`.
2. Pin it: put `org.gradle.java.home=<output of /usr/libexec/java_home -v 21>` in `~/.gradle/gradle.properties`, and `export JAVA_HOME="$(/usr/libexec/java_home -v 21)"` in `~/.zshrc`.
3. `git clone <repo url> ~/Developer/Frostbound` and open the folder in IntelliJ IDEA (the free edition is enough). It imports the Gradle project and makes the run configs.
4. In IntelliJ: *Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JVM* → pick 21 (Temurin). Also set *File → Project Structure → SDK* to 21.
5. Check it works: `./gradlew runGametest`.

**Switching machines:** `git pull` before you start, then commit and `git push` when you stop. Every push to GitHub also runs the build and the GameTests there (the **Actions** tab), so you can see if something broke on the other machine before you pull.

| What | Terminal (Windows) | IntelliJ run config |
|---|---|---|
| Run the automated tests (~20s, headless) | `.\gradlew.bat runGametest` | **Game Test** |
| Play-test in a dev client | `.\gradlew.bat runClient` | **Minecraft Client** |
| Dev server | `.\gradlew.bat runServer` | **Minecraft Server** |
| Build the shippable jar | `.\gradlew.bat build` | Gradle tool window → build |
| Screenshot the Alpha Wolf content and the campfire ring (opens a client for about a minute, then quits) | `.\gradlew.bat runScenes` | **Scenes** |
| Look at the Alpha fight on its own: a fresh superflat world with just the den and its sleeping pack (`/arena reset` rebuilds it, `/arena phase 1-3` moves the Alpha to a phase, `/arena kit` gives what the fight is balanced for: survival, 7 hearts, iron armour, shield, copper sword, iron axe, bow and 8 arrows, cooked mutton; `/arena look` goes back to the den's edge) | `.\gradlew.bat runArena` | **Arena** |
| Try the living trees: a fresh superflat world with three of them (`/grove kit` gives survival with wooden, iron and diamond pickaxes, an iron axe and sword, a shield, iron armour, a bow, scaffolding, food and 64 living wood for the altar; `/grove reset` rebuilds the trees whole; `/grove look` goes back in front of them in creative) | `.\gradlew.bat runGrove` | |
| Screenshot the living trees and the altar (shots `60`–`79`) | `.\gradlew.bat runScenes -PscenesOnly=livingtrees` | |
| Screenshot the Dry Forested Caves in a real world (a few minutes) | `.\gradlew.bat runScenes -PscenesOnly=drycaves` | |
| Screenshot the Wayward Spores' tendril and the locator items (shots `90`–`93`) | `.\gradlew.bat runScenes -PscenesOnly=locators` | |
| Check where wolf dens are in a real world: logs every den within 4000 blocks of spawn and `/locate`'s answer, shoots the nearest (shots `94`, `95`) | `.\gradlew.bat runScenes -PscenesOnly=dens` | |
| Any of these with Tectonic (the pack's terrain mod) | add `-Ptectonic`, e.g. `.\gradlew.bat runGametest -Ptectonic` | |

On the Mac, use `./gradlew` instead of `.\gradlew.bat`.

The jar ends up at `build/libs/frostbound-1.0.0.jar` (ignore the `-sources` jar). Drop it into the modpack's `mods/` folder next to Fabric API. Tests are never included in it.

**Typical loop:** change code → `runGametest` → if green, `runClient` and look at it in-game.

**Faster iteration in IntelliJ:** start **Minecraft Client** with *Debug* (the bug icon) instead of Run. When you edit the inside of a method, press **Ctrl+Shift+F9** (Mac: **⌘⇧F9**, Recompile) to hot-swap it into the running game. Adding methods/fields or changing a mixin's annotations still needs a restart. For data files (tags, loot tables, functions), use *Build → Build Project* and then `/reload` in-game. Biome changes (temperature, colours) need a restart.

If you edit `build.gradle`, click the Gradle **Reload** (elephant) icon in IntelliJ.

### Automated tests

They live in `src/gametest/java/com/frostbound/test/`:
- `WinterEnvironmentTests`: every vanilla biome has a winter profile; temperatures and snowfall match the table; water freezes except in open-water biomes; the Nether and caves are untouched; the temperature-mod tags are filled; colours and strays are applied.
- `WildlifeTests`: horses and donkeys spawn only in Sparse Forest; the forests have sheep, cows and chickens and no goats; snowy plains, slopes, peaks, grove and the windswept hills have goats; the windswept hills lost their food animals but kept their llamas; grove has sheep but no cows, chickens or pigs; ice spikes only has vanilla's rabbits and polar bears; goats drop mutton (cooked if burning); a goat hit by a mob doesn't panic, backs off and rams it.
- `WinterEnvironmentTests` also checks cold biomes only: removed biomes never generate (it samples real Overworld noise and logs the biome share), every replacement is a cold biome, and Sparse Forest has its oaks, horses and donkeys.
- `SnowyPlantTests`: which plants get the snowy state; snowfall and world generation make plants snowy (including tall plants' bottom half) and turn the grass under them snowy.
- `ChristmasTests`: the structure only loads with DecorationX; every tree style has the tree, the snow floor and five gift presents; the templates place (directly and through `/place structure`, landing on the surface); gifts are one decent stack (never coal); snow can't settle on the tree, presents or lanterns but still lands on the floor; each present outcome works (gift, one coal, 1–3 Frozen mobs, explosion after the fuse) and the chances match the config. A chest with the present loot table stands in for the Supplementaries present, which can't run in dev.
- `FrozenMobTests`: Frozen stats, damage, frostbite, fire weakness, NBT saving, ice drops, spawn tag.
- `CopperTests`: copper tool and armour stats match 1.21.9; the pickaxe harvests like stone plus iron; wooden, stone and golden pickaxes can't harvest iron ore, deepslate iron ore or raw iron blocks, and stone still harvests copper, coal and lapis; recipes (tools, armour, nuggets, smelting to nuggets) work; copper horse armour turns up in dungeon chests; Conductivity defaults to 10% / 90% / 5% less per link; an arc hits a nearby mob for 90% but not a far one; the chain runs down a whole line of mobs when every roll passes (each shocked once, 90%, 85%, 80%... of the hit, never under 5%) and stops after the first link when they fail, the attacker, its wolf or other players; nothing arcs at 0% or from a non-copper weapon; the tooltip text and colours.
- `ImbuementTests`: the table's recipe (smithing table, ice on the sides, iron in the corners) and block; each upgrade step needs its exact ring (8 ice, then 8 × 4 packed ice, then 8 blue ice) and only works on gear of the tier before; frost tiers are armour only: weapons still go in the centre (for add-ons, not tools or bows) but no step makes them Cold, Icy or Frozen, and one frosted before keeps nothing from it (no damage, durability, passive or slowing hits) while armour still takes every step; the tooltip shows "+8 Armor (+1)" and "+2 Armor Toughness (+0.5)" with the (+x) in the tier's colour, and the durability line with its (+x), added or appended; Cold/Icy/Frozen armour, toughness and durability (worn and after smithing into netherite); the menu's centre slot only takes armour, taking the result uses up 4 packed ice per slot and closing hands the rest back; the title ("Frozen Leather Tunic ★★★", the tier name in its star's colour), the stars (soft blues, each darker) and the bonus tooltips (none below Icy, Frozen numbers when Frozen, one bonus per material, each coloured after what it does); Cold Iron, Frostmail, Quenched, Diamond Dust, Superconductor, Snowstride, Hearthgold and Tidefrost each do what they say.
- `AlphaWolfTests`: the Alpha's stats and size, untameable wolves; damage stops at each phase hitch (huge hits leave it at two thirds, then one third, moving it to phases 2 and 3; nothing holds back in phase 3; `/kill` ignores the hitches); a new Alpha brings 11 (black Alpha, no black wolves); never more than `simultaneousAttackers` (3) wolves lunging at once in a real fight; Enrage is Strength I for 1 s, refreshed not stacked; the Alpha's death scatters the pack and they vanish; Draining Bite takes 2 max hearts for 10 s, doesn't stack or extend, comes back when it ends, and only from a landed pack bite; drops (8–12 hides, ~10% Mark, always 6–10 teeth from the Alpha, ~10% one tooth from a pack wolf); Alpha Hide stats, insulation tags and recipes; Pack Instinct (2 vs 4 pieces, rests after triggering); the Life Steal recipes (cardinals only, I → II) and healing (melee and ranged the same, overkill capped, no heal from arcs or plain weapons); the Mark of the Pack in the necklace slot calls 2 wolves, recharges, and the wolves vanish; the tooltips.
- `PhaseOneTests`: a sleeping wolf one-tapped goes down and wakes the Alpha; the pack attacks in a group of 5 while the flank holds further out and doesn't bite until the prey walks up to it; in phase 1 a pack wolf goes down instead of dying, can't be hurt while down, and each one down takes its share of the bar; hitting the Alpha does a tenth and never ends the phase; the last wolf down starts phase 2 at the hitch, with the downed up and healed (and mortal again); a phase 1 howl summons frost-pale wolves that don't count, die normally, never pass 4 alive and vanish at phase 2, and doesn't heal the Alpha; the pack fights on through the howl, which breaks on 8 damage before the tenth; crowding the Alpha gets you snarled at and swatted away; Close the Ring catches prey that stays inside and misses prey that steps out once it locks, leaving the wolves winded together; a bite from behind latches on, slows, and lets go when the wolf is hit; a wolf leaps up 3 blocks to bite prey on a stump.
- `PhaseTwoTests`: the last wolf down opens phase 2 with the intermission (the Alpha can't be hurt, the bar turns blue, the pack gets up during it), then the pack holds its spots on the ring and can't be hurt; outside the ring the Alpha heals, never past the first hitch; arrows glance off it in the duel but a sword doesn't; a ring wolf bites prey standing next to it; the Alpha's bite is a two-bite combo; it pounces on prey 4 blocks up a pillar; its Maul tears down a raised shield; a pack wolf in front of a raised shield goes for it (Shield Rip) and tears it down.
- `WolfDenTests`: den layouts (24 seeds) are fair arenas (a spot for every wolf with floor under it, the Alpha on the dais with nothing over it, at least 3 tall pillars, a wall with gaps, an open ring between the pillars and the wall, lanterns, a chest); a built den holds a sleeping Alpha and 10 wolves that know their den and never despawn; walking through wakes nobody, one hit wakes the Alpha first and then the whole pack, which goes for the attacker; a woken pack chases you out past its den, and picks you back up if it loses you and you come back into sight; with the attacker gone they walk home and lie back down; the Pounce hits a target who stays in the ring and misses one who steps out once it stops; a Bloodied Alpha roars before its first Charge, runs into a wall and is stunned, taking 1.5x damage.
- `PhaseThreeTests`: phase 3 opens with the Siphon (the Alpha can't be hurt meanwhile); the pack kneels, is called in one by one and drained a bit at a time at the Alpha's jaws until it crumbles; two wolves drained give two stacks, a bigger Alpha with a harder bite and harder-hitting big moves, and it can be hurt again for the last duel; a wolf cut down on its way in gives it nothing.
- `PackHuntingTests`: the ring spreads wolves evenly, keeps their order, moves them as little as it can and turns as one; the Pincer picks the pair most across from each other (and none from two side by side); the next bite goes to the wolf behind the prey, and to another once it turns round; new prey gets no bite for the encircle time and the pack spreads round it; a watched wolf breaks off and then bites, after the unwatched one; the Pincer's order (the Alpha barks, both crouch, the first leaps while the second waits, the Alpha watches) bites twice if you stay put and not at all if you step aside once both lines stop; and the pack keeps up the pressure (20 s against a player walking a circle and turning to face the nearest wolf: at least 10 bites land, some wolf is attacking at least half the time, and the Alpha holds the pack back no more than 40% of it).
- `BlockbenchTests`: the importer's output for the fixtures in `src/gametest/blockbench`, checked against values worked out by hand from Blockbench's own exporters:
  - **Block (Blockbench 5 file):** textures embedded or vanilla, the particle, UVs scaled to 0–16, inflate, shade, rotation with rescale, cullface, tint, display slots, the default blockstate and item model.
  - **Item (Blockbench 4 file):** inline groups, faces pointing at textures by index.
  - **Entity:** bones, pivots (Y flipped, +24 at the root), negated rotations, rotated cubes split into `_r1` parts, cube corners, box UV and mirror, the same bones from a Blockbench 4 copy.
  - **Animations:** Blockbench 5's flipped axes (and not for 4), step and before/after keyframes, catmull-rom, arithmetic in values, looping.
  - Turning them into model parts and animations needs client classes, so `runScenes` checks that (`dev/BlockbenchClientCheck`).
  - **The Alpha's armour** fits the wolf: every bone pivots and turns where vanilla's wolf part does, the reference wolf isn't exported, and it's spiked.
  - The importer's error messages are unit tests in `buildSrc/src/test`, run by any build that changes the importer (`./gradlew -p buildSrc test` on their own).
- `NoThirstTests` (with Tough As Nails, which runs in dev): TAN's thirst is off and stays off after its config reloads; every removed item is a real TAN item and nothing makes one (no water purifier recipes either), while the temperature items keep their recipes; no creative tab or search lists them or a Water Cleansing book; Water Cleansing is out of the loot and trade tags but Thermal Tuning stays; TAN does give the wandering trader juice trades, yet 40 traders never offer one and none is short of trades.
- `CampfireTests`: the fire starter and campfire base recipes, the lighting minigame's server side (three hits light it, a miss costs durability and resets, relighting a put-out campfire); warmth is a circle 7 blocks round (7 straight out and 5 + 5 on the diagonal warm, 8 out and 6 + 5 don't, 3 up or down but not 4), only lit campfires, never soul campfires; the nearest lit campfire is the one found; and with Tough As Nails its temperature agrees (warmed inside the circle, not outside it or 5 blocks overhead, where TAN alone would warm you).
- `HabaneroTests` (with Farmer's Delight, which runs in dev): wild habaneros are added to stony peaks, snowy plains, slopes, frozen peaks, grove, taiga and the windswept hills, and not to ice spikes, forests, plains, birch forest, meadow, desert, frozen rivers and oceans or the deep dark; the bush grows on stone, grass, dirt, gravel, snow and calcite but not sand, ice or planks, and drops peppers; the crop plants from seeds on farmland, ripe drops peppers, unripe only its seed, and is in `minecraft:crops`; both cooking recipes load as Farmer's Delight cooking recipes (flame extract is three peppers); a real cooking pot on a magma block cooks two peppers and a bottle into hot sauce; right-clicking a pot with a lava bucket (through the real interaction) pours the lava in without opening the menu and hands back an empty bucket, a second bucket isn't taken, an empty bucket scoops it back out, and the lava is saved, sent to clients and loaded back; three peppers in a lava pot cook into flame extract and use the lava up, while without lava they don't, and a lava pot doesn't make hot sauce (and keeps its lava); hot sauce makes cooked beef, stews and FD's meals spicy anywhere in the grid and gives the bottle back, but not cookies, a dish that's already spicy, two dishes or two sauces; eating a spicy dish (not a plain one) gives Spicy for the config's time, which thaws frost; the Spicy tooltip text and colour.
- `GearAddonTests`: armour and weapons have two add-on slots, tools and food none; flame extract fills one slot or both, never a third, only on armour, and smithing keeps it; the slots line reads "[ ] [ ]" with grey brackets, gold round a filled slot with the icon in the add-on font, and goes under the stats (before the item id in advanced tooltips); at the table one flame extract next to an Icy helmet adds it and keeps the tier, two filled outer slots make nothing, taking the result uses one extract and hands the bottle back, a second fills the second slot, a full piece and a sword take no more, and 8 ice still makes Cold; insulation is a quarter per extract (worn only), three isn't full, four across a set or two pairs is, and then the mob can't freeze; in real powder snow half insulation freezes a pig about half as fast and full not at all; the Flame Lined and flame extract tooltips; the warmth steps (Spicy one, full insulation another, never into Hot) and that they're hooked into Tough As Nails.
- `IceBallTests`: real throws (a ball dropped onto the target): damage, Slowness and frost; double damage to blazes; Frozen mobs aren't slowed; burning targets go out; water freezes into a frosted-ice disc; fire and campfires go out; dispensers shoot them; the recipe and tag load.
- `CaveGearTests`: Fireglade's three pieces and armour, the full set one step cooler for TAN (Hot is only Warm, never Icy, not with two pieces), the set bonus only with all three while Hot or Burning (+12 armour, +0.3 attack speed, +5 mushroom speed) and gone when you cool down; the Scythe a hoe and the Chopper an axe with their attack numbers, break powers (6, an iron hoe's 3, an axe's 5, 1 on the wrong part), Fungal Harvest III adding 3 and only on hoes and axes, the Fungi Milestone (+1 at 250, never past +4) and what counts; a real break with the Scythe carving 6 cap blocks and counting them, and the Chopper taking 6 of the active layer; the Nether Blade unbreakable, 1 empty / 4 / 8 against Frozen mobs, 2 charges and fire on a Frozen mob, 4 on a Frozen boss, about half the other hits a charge, drinking a lava source (64, never past 128, a full blade leaves it) and the lava bucket recipe (bucket back, not with water or a full blade); the Savanna Bow's draw speeds and arrow counts, real shots (3 freezing, 2 cold, 1 piercing neutral arrow, one arrow used, each remembering the temperature and hitting for 2.5), Cold slowing and Hot and Burning burning, freezing (rooted, one step per volley, encased, then 150% and out, the ice following and going); the tooltip texts word for word, every description line short enough not to wrap (38 characters), the tooltip splitting at the line breaks and keeping the bow's bold, coloured temperature; the bow's stat lines (8-13 damage, 1 / 1.67 / 0.63 s draw, dark green, before the durability line); the bow's model and texture for every temperature and drawing frame, and the blade's fuelled model with its animated flame.
- `VisionDashTests`: players have the ability scroll slot and the scroll goes in it (a necklace doesn't); no dash without the scroll or from the ground; a dash goes 4 blocks the way you look, leaves a 1-health vision that draws a zombie off you, keeps you from harm for a moment, recharges, and a new one takes the old vision away; a wall stops it short; a vision dies in one hit and bosses ignore it; the Frostbound tab's root (with a background) and its whole Dry Forested Caves line load, and `frostbound:event` grants one.
- `MaterialsTests`: the rare and very rare lines word for word with each drop's own chance ("5% chance", "8%", "2.5%"), 5–10% rare and 2–5% very rare, and their colours (scrambled gold lead, bold gold or red title, green or aqua hoverable name, grey chance); spiders a player kills drop silk about 5% of the time (4000 rolls), each one announced as rare, and none without a player; a wither mob's skull announced as very rare, the Mark of the Pack and a pack wolf's tooth as rare; Living Wood cut with an axe and dropping itself; every new recipe loads; the Heart of the Safari takes exactly 64 of each slot (6 of 70 left, nothing more to make), not with 63, takes stripped acacia, and a crafter won't make it though it makes the Ancient Tome; the Savanna Bow recipe mirrored, still taking 32 samples a side; the Fireglade pieces (the headband and sandals one row lower too, 7 compressed coal too few); the Nether Blade crafted with 64 charges and its bucket left; the Ancient Tome, Fungal Harvest I–III from 4/10/16 samples a slot (9 still I, 3 in one slot nothing), the Vision Dash scroll and the condensation; the Scythe's and Chopper's recipes (64 samples a slot, all used, mirrored too, 63 too few) and their look stepping with each milestone up to the fourth.
- `WarbandTests`: a Mage raises its band (2 Soldiers with black shields, 2 Archers, all one band and kept) and no second band spawns near; arrows do 40% to a Soldier while its Mage lives; killing the Mage crumbles its summoned minions, staggers the rest and leaves them leaderless (arrows hurt fully); the line's geometry; a Soldier takes its place in the line and holds it while the Mage keeps back; the Mage's horn orders a volley, the Archer draws during the tell and looses 3 arrows at once; the band shares its target; the last kill drops the spoils (4–8 gold), not before.
- `LocatorTests`: the Wayward Spores' recipe (any mix of mushrooms, not without the spider eye) and stages by distance (each threshold, dormant out of range, fully grown over a cave); in real Overworld noise the finder finds a cave from over it (within 24 blocks, fully grown, an open column) and from 1000 blocks off (no further than that); the tendril's path in 16 directions (12 blocks, starting on the podzol, every block touching the last by a face, never through itself, rearing 3+ up, its tip within 30° of the way to the cave and 1-5 above the ground); in a pocket 300 blocks from a cave the spores reach stage 4, and used on podzol they rest and grow the tendril, mushroom all the way to a red cap, reaching east to the cave; the Bone Compass recipe; both tooltips word for word; the den search (the nearest den wins, at its shifted middle; a cleared one, or a spot with no den, is passed over for the next nearest; none in reach ends with none); dens in rings round spawn for three seeds (one 500–1000 blocks out even after shifting to level ground, two 1000–2000, four in every band after, spread round each band, the same each time) and drawn towards den biomes; in real Overworld terrain (seed 12345) the first seven dens round vanilla's spawn point each find level ground in a den biome, the first 500–1000 blocks out; killing a den's Alpha clears the den; held, the compass bites for its damage through armour, only every 3 s and not in a pocket, and crumbles once its den is cleared.
- `AlchemyTests`: the station's six blocks land where they should facing each way (slab, upside-down stairs facing it, brewing stand, the machine's window to the front, the cauldron front left) and a second doesn't fit; breaking the brewing stand takes it all down and drops only the station item; the sample and spore costs (3–42, 50 × 1.2ⁿ, 215 for eight), what makes a plan and what doesn't, the names ("Lengthy Strong Sugar Concentrate"); the menu needs the samples and the spores and uses exactly 1 base, 12 redstone or 6 Luminescence a slot, the samples and the spores; a concentrate brews boosted Swiftness (+60 s, +50% rounds I to II, the name) while +12.5% leaves the level, and a potion without effects comes out as it would; the cauldron takes only potions with effects, blends 2–5 with 20 spores each into a Blended Potion keeping the strongest of each effect at 40–55% of its time, refuses a sixth, and gives the last one back; froglights give 0–2 Luminescence to an iron pickaxe, keep themselves with Silk Touch, and give nothing to a stone pickaxe or a hand.
- `LivingTreeTests`: six seeds make whole trees (3-8 nodes, each clinging to bark of its own region on top, on a side or across an edge and never underneath, over open faces with air in front, 8+ blocks from the others, the first on the trunk's side 3-10 blocks over the mound, and between the seeds more than one way of sitting; every bark block in one node's region, each region one piece of 100+ blocks including its node's own block; old bark low on the trunk and young up on the limbs, 100+ of each growth, the limbs' grain sideways and the trunk's up; the flesh sealed in bark on every face, its grain turning with the limbs and 6-30% of it veined in unbroken lines along the grain; the wood one piece; flesh in the trunk halfway up; protected bark and persistent leaves; 2500+ leaves; 30-44 tall and 34-66 across; a trunk that bends; moss and calcite on the mound), the same seed gives the same tree and different seeds different ones; the place command builds it block for block and puts every node where the shape says, facing its way, guarding its region; bark with an iron pickaxe mines at exactly the protected and soft rates (60+ ticks and 8 or fewer), an axe is no good on it; a node lights the air in front of it, holds through 4 iron pickaxe hits (well cracked by then), the 5th starts its rupture and further hits do nothing, nothing bursts during the tell, then it's gone with its light, 1-2 breezes near it and not stuck in the tree, and every bark block of its region softens over time (not at once) but none of the other nodes' and not a protected block that doesn't touch the tree; a node whose bark is pulled away ruptures and bursts and its bark softens, and a node saves and loads whole; the block names.
- `LivingWoodTests`: a tree's flesh is grown living wood and placed wood isn't, it's an axe block, the names; a mob woken in the middle of a box tree lands on the ground outside it about `landingDistance` out with `landingRoom` round it, past pillars cluttering the ground close in, and with a tunnel dug to the middle still out on the ground; mining grown wood in survival wakes one from the pool, small, glowing, untouchable and passing through blocks in its hole, the miner gets Unrest and grown wood (not placed) mines at exactly `unrestWoodSpeed`, it lands after its flight outside the tree, not stuck, full size, a normal mob, glowing, knowing who woke it, the glow lasts `glowTicks`, Unrest lasts while it's about and lifts once it's gone; left alone for `pingTicks` it glows again, and a player's hit puts the ping off; placed wood and creative wake nothing, and no more than `maxAwakePerPlayer`.
- `AncientAltarTests`: one sneak-use lays the held wood and the rest of the inventory's, up to the 128 level 2 wants from three stacks, the hand first, never a renamed stack not in hand; a second use from the client within the cooldown is ignored (so the wood isn't taken straight back), and after it works again; each level wakes its planned mobs (3, 3, 1, 1), every one named in the lang file; the pedestal's name, unbreakable, 1.2-1.5 blocks tall, facing each way; five seeds in all four facings give the same site from the same seed (and different floors between seeds), the pedestal in the middle facing its way on the chiseled dais with room over it, steps up the front and the way in open, a floor of 55+ blocks, 6+ blue leaves that never decay, moss, mossy stone and a pillar still standing; placed in the world, every block where the site says and able to stay there (nothing floating or unsupported), facing east as asked; level 1 wants 48 living wood, sneak-using lays down what's in hand up to what's still wanted (30, then 18 of 64 leaving 46), then it has enough, dirt isn't wanted, aiming at the icon takes all 48 back into the inventory, what's laid is saved with the altar, nothing from 12 blocks off, no offering until it's all there, then level 1 with the wood used up, level 2 wanting more wood and ancient fragments, and nothing more at the top level; the icons centred over the top, the first on your left as you face it, aimed at by looking at them, not when looking away or from out of reach.
- `DryCavesTests`: the biome is hot, dry, a cave (not turned to winter), spawns nothing hostile while the ruins' spawn list has the Wither Mage (each bringing its warband), and they spawn in firelight; froglight veins run flush through the floor in lines; over three 3200-block areas of real noise every cave gets at least two ruins; the biome has its decorations and no diamond ore; in real Overworld noise the biome is exactly the cavern (from the bottom of the world to y 160 it's only in an open column's band, and every carved spot is the biome), the band is taller than /locate's steps and /locate lands on the floor, it fills a few percent of the deep underground, lies inland (not under the sea, mostly under dry land) and never comes up just under the ground; a made-up patch of biome gives a tall main floor with ledges before nearly every wall, its edges climb in several small steps (none over 7) and the roof comes down to meet them at the walls, a giant mushroom fits at most of the ledge spots the placement tries once it's carved, and carved out it has a sand and red sand floor on sandstone, podzol ledges over layered terracotta (bare on steep risers, and the walls banded too), rooted dirt and hanging roots in the roof, froglights, and chains ending in hanging lanterns well clear of the floor; working out a chunk's cavern stays cheap; the surface marker grows an acacia and bares sand round it through the snow; a giant mushroom only fits where the stem is clear and a generated one joins the world's list; all three ruins (16 seeds each) are nether brick, cracked, ringed by netherrack with fire that never runs under them, the spawner one has a blaze spawner and sometimes a chest, the others always do; a built ruin has its spawner, netherrack and fire on the sand (dead bushes burnt away) and its loot table; ruin loot is blaze powder, gold and iron, never diamonds; Compressed Coal's recipe and burn time; no loot table hands out the Wither Staff; each wither skeleton's kit; all four drop Compressed Coal 25% / 10% and their bones, summoned minions nothing; the mage casts only once an ally (not itself) is below half, heals the two most hurt, summons one minion and waits out its cooldown; a blaze in the caves notices you from 20 blocks; the caves are Hot for Tough As Nails and nothing changes outside them.

A failing check fails the build with a clear message. To add a test, copy a method, rename it and change the body. The snow-in-plants tests skip themselves when Snow! Real Magic is installed. Results are also written to `build/gametest/junit.xml`. The test server's own config is at `build/gametest/config/frostbound.json`.

## Testing commands

Environment (make a **new world** to see generated snow and ice):
```
/locate biome minecraft:desert           # then /tp to the coordinates
/locate biome minecraft:ocean            # ice floes
/locate biome minecraft:warm_ocean       # open water with snowfall
/weather rain                            # = snowfall everywhere
/time set night
/setblock ~ ~ ~ minecraft:poppy[snowy=true]   # stand on grass; a snowy flower
```

Frozen Mobs:
```
/function frostbound:test
```
This spawns a lineup with a frozen row in front and a normal row behind, so you can compare them side by side.

Single summons:
```
/summon minecraft:zombie ~ ~ ~ {Frostbound:1b}
/summon minecraft:skeleton ~ ~ ~ {Frostbound:1b,HandItems:[{id:"minecraft:bow",count:1},{}]}
/summon minecraft:creeper ~ ~ ~ {Frostbound:1b}
/summon minecraft:slime ~ ~ ~ {Frostbound:1b,Size:2}
```
`{Frostbound:1b}` works on any mob, even ones outside the list (try a cow).

Check the stats:
```
/attribute @e[type=zombie,limit=1,sort=nearest] minecraft:generic.max_health get
/data get entity @e[type=zombie,limit=1,sort=nearest] Frostbound
```

Test natural spawning:
```
/gamerule frostboundSpawnChance 100       # every eligible mob spawns frozen (use spawn eggs)
/gamerule frostboundColdBiomeChance 100
/gamerule frostboundSpawnChance 8         # back to default
```

## Tweaking

- **Models (Blockbench):** blocks, items and entities are modelled in [Blockbench](https://www.blockbench.net/) and saved as `.bbmodel` in `src/main/blockbench/{block,item,entity}/`. The build imports them on its own (models, textures, blockstates, entity geometry and animations), with no export step. See [`src/main/blockbench/README.md`](src/main/blockbench/README.md) for the workflow and the Java side (`BlockbenchEntityModel`, `BlockbenchModels.registerLayer`).
- **Imbuement table screen:** edit `tools/ImbuementGuiTexture.java` (layout constants at the top must match `ImbuementScreenHandler` and `ImbuementScreen`), run `java tools/ImbuementGuiTexture.java`, then `runScenes` (the menu empty, mid-glow and with the ladder, and frosty tooltips).
- **Habanero art:** edit `tools/HabaneroTextures.java` (pixel grids, one character per pixel, and the recoloured bottles) and run `java tools/HabaneroTextures.java ~/.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar`; `runScenes` shows the crop, the wild bush, the add-on, spicy and flame extract tooltips, and a lava pot's menu. **Where wild habaneros grow:** `habanero.wildMaxCelsius` and the biome tag `frostbound:no_wild_habaneros`; how many in `worldgen/placed_feature/patch_wild_habaneros.json` (`rarity_filter`) and its configured feature (`tries`). **Which dishes take hot sauce:** `frostbound:savory_dishes`. **Cooking:** `data/frostbound/recipe/cooking/`.
- **Alpha Wolf art:** edit `tools/AlphaWolfTextures.java` (the icons are pixel grids, one character per pixel; the armour layers and the Siphon's glowing veins are painted in code; a drained wolf's ash coat is made at runtime from its own coat, `client/alpha/DrainedTextures`) and run `java tools/AlphaWolfTextures.java ~/.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar` from the project root. Then `.\gradlew.bat runScenes` and look in `build/scenes/screenshots/` (the den by day and night, every pose (phase 1's, phase 2's and the Siphon's), the Alpha, the armour and the necklace, the Alpha's spiked armour in each of its poses, a live hunt: the ring from above, then a Pincer, and a live Siphon: wolves called in, drained and crumbling, shots `06d`–`06h`).

- **Christmas tree layout:** edit `ChristmasStructureBuilder` in `src/gametest` and run `./gradlew runGametest -PbuildStructures`. It rebuilds the four `.nbt` templates in `resourcepacks/christmas/data/frostbound/structure/christmas_tree/` (run the tests again afterwards so they see the new files). Or design one by hand in the dev client with a structure block, and save it over one of those files. **How rare:** `spacing`/`separation` in `worldgen/structure_set/christmas_trees.json`. **Where:** the tag `frostbound:has_structure/christmas_tree`. **Gifts:** `loot_table/chests/christmas_present.json`. **Present outcomes:** `christmas.presents` in the config, code in `christmas/ChristmasPresents.java`.

- **Which animals spawn where:** `environment/WinterWildlife.java` (horses' biome, goat herds, which biomes lose their food animals). **Goat drops:** `resourcepacks/winter_environment/data/minecraft/loot_table/entities/goat.json`. **Goat rams:** `environment/GoatGrudges.java`.
- **Which biomes generate:** `REPLACEMENTS` in `environment/WinterBiomePool.java` (removed biome → what generates instead). **Sparse Forest:** `data/frostbound/worldgen/biome/sparse_forest.json` (spawns, features) and `worldgen/placed_feature/sparse_forest_trees.json` (how many oaks).
- **Biome temperatures, water, bands:** one line per biome in `environment/WinterClimate.java` (`TABLE`). Colour palettes are on the `Zone` enum in the same file.
- **Open water biomes:** the tag `frostbound:open_water` (keep it in step with `WaterMode.OPEN` in the table; a test checks this).
- **Frozen mob spawn chances:** use the game rules above. They're saved per world.
- **Which mobs can be Frozen:** `data/frostbound/tags/entity_type/can_be_frozen.json`. A modpack datapack can add mobs from other mods to `frostbound:can_be_frozen`.
- **Frozen mob drops:** `data/frostbound/loot_table/entities/frozen_mob.json`.
- **Ice balls:** numbers in the config (`iceBalls`); which mobs take extra damage in `data/frostbound/tags/entity_type/weak_to_ice.json`; the recipe in `data/frostbound/recipe/ice_ball.json`; the texture is `assets/frostbound/textures/item/ice_ball.png` (16×16).
- **Frozen mob balance:** `mobs/FrostStats.java`. **Tint colour:** `ICE_TINT` in `LivingEntityRendererMixin.java`.

## How it's put together

```
com.frostbound
├── Frostbound              entrypoint; starts the enabled modules
├── config/FrostboundConfig config/frostbound.json
├── campfire/               fire starting: Campfires (fire starter, campfire base, the minigame's server side),
│                           CampfireWarmth (the circle a lit campfire warms); client/campfire has the
│                           minigame bar and WarmthRing (the ring on the ground, its Video Settings button)
├── client/blockbench/      entity models made in Blockbench: BlockbenchModels (layers, animations, texture),
│                           BlockbenchEntityModel, BlockbenchEntityRenderer (see src/main/blockbench/README.md)
├── environment/            winter environment module
│   ├── WinterClimate             the climate table (single source of truth)
│   ├── WinterBiomePool           which biomes new terrain uses (cold only + Sparse Forest)
│   ├── WinterBiomeModifications  applies it with Fabric's biome modification API
│   ├── WinterWildlife            which animals spawn where (horses, food animals, goats)
│   ├── GoatGrudges               goats ram whatever hurts them
│   ├── WinterEnvironment         module entry; registers the built-in data pack
│   ├── SnowyPlants               which plants can hold snow, and the snowy property
│   └── FrostboundClimate         public API (°C per biome)
├── client/                 client entrypoint; SnowyPlantModel draws snow on snowy plants
├── mobs/                   frozen mobs module (FrozenMobs, FrozenMob, FrostStats)
├── items/                  always-on items: FrostboundItems (registers items, entities, dispenser and
│                           creative tab), IceBallItem (throwing), IceBallEntity (what a hit does)
├── copper/                 copper gear backported from 1.21.9: CopperGear (materials, items, creative tabs),
│                           Conductivity (the copper passive)
├── imbuement/              the imbuement table: Imbuement (registers it), ImbuementScreenHandler (the grid),
│                           ImbuementTableBlock (the block), FrostTiers (Cold/Icy/Frozen, recipes, stats,
│                           the (+x)), FrostBonuses (the material bonuses);
│                           client/imbuement has the screen, stars, frost overlay and snowflakes
├── alpha/                  the Alpha Wolf boss: AlphaWolfEntity, PackWolfEntity, WolfAction (synced, for poses),
│                           PackGoals (the pack AI), PackTactics (the hunt's ring, blind side, Pincer pair),
│                           AlphaGoals (Pounce, Charge, Pincer, roar, going home), DrainingBite,
│                           and its rewards: AlphaHide (armour, Pack Instinct), LifeSteal, MarkOfThePack
│                           (Trinkets necklace) with SummonedWolfEntity; den/ has the Wolf Den structure
│                           (WolfDens, WolfDenStructure, WolfDenPiece, WolfDenLayout); client/alpha has
│                           PackWolfModel (the poses), the renderer, AlphaArmorFeatureRenderer (its spiked
│                           armour, from Blockbench), the Hood's ears and jaw, the necklace on
│                           the chest, drained hearts and the J key
├── addons/                 add-on slots on gear: GearAddons (the two slots, frostbound:addons, the table match,
│                           the "[🔥] [ ]" line), GearAddon, FlameExtract (insulation); client/addons draws the line
├── habanero/               habanero peppers: Habaneros (blocks, items, Spicy, the biomes), HabaneroCropBlock,
│                           WildHabaneroBlock, SpicyDishRecipe (hot sauce + a savory dish), SpicyEffect
├── compat/TanTemperature   Spicy and full insulation as Tough As Nails warmth, a full Fireglade set as cooling, the Dry Forested Caves as Hot
│                           (its API, by reflection)
├── drycaves/               Dry Forested Caves: DryCaves (registers it all), DryCavesBiome (the key, for early code),
│                           CavernShape (where the cavern is, column by column), CavesBiomeFilter (the biome is
│                           exactly the cavern; where /locate sends you), DryCavernFeature (carves and
│                           dresses it), CavernFloorPlacement (frostbound:cavern_floor), SurfaceMarkerFeature,
│                           CavernMushroomFeature, CaveWitherSkeleton (Minion, Soldier, Archer), WitherMageEntity;
│                           ruins/ has the Nether fortress ruins (NetherRuinStructure, NetherRuinPiece, NetherRuinLayout)
├── cavegear/              the gear made from the caves: CaveGear (registers it, components, the fuel recipe),
│                           Fireglade (armour, cooling, the set bonus effect), MushroomTools (Scythe, Chopper,
│                           Fungi Milestone, Fungal Harvest), NetherBlade (charges, damage, lava, the recipe),
│                           SavannaBow (the shot by temperature, arrow effects), IceBound (rooting, encasing,
│                           shattering, the ice displays); client/cavegear has the bow's draw and the
│                           break power line
├── materials/Materials     the progression's materials (Silk, Duplex Crystal, Hallucinogenic Condensation,
│                           Ancient Tome, Ancient Fragment, Heart of the Safari, Living Wood)
├── drops/RareDrops         the frostbound:rare_drop loot function, the chat line and ding, the FOUND event
├── crafting/               CountedShapedRecipe (frostbound:crafting_counted: shaped recipes that take stacks);
│                           mixin/crafting takes the rest of each stack and keeps crafters from making them
├── compat/BodyTemperature  Freezing/Cold/Neutral/Hot/Burning (Tough As Nails' levels, or the biome without it)
├── scrolls/                ability scrolls: VisionDash (the scroll, the dash, the slot), VisionEntity (the vision);
│                           client/scrolls has the keys, the recharge by the hotbar and VisionRenderer
├── alchemy/                Alchemy (registers it, Luminescence), AlchemyStation (the multiblock, its saved data,
│                           taking it down), AlchemyStationItem, DistillationMachineBlock + DistillationScreenHandler,
│                           Concentrate (the component, boosting, names, tooltip), MixingCauldronBlock(+Entity);
│                           client/alchemy has the screen, the placement preview and the liquid colours
├── advancement/            FrostboundEvents (the frostbound:event trigger for the Frostbound tab)
├── passives/               Passive (a named item bonus + its tooltip text), Passives (all of them);
│                           client/PassiveTooltips draws them at the top of tooltips
├── nothirst/NoThirst       Tough As Nails without thirst: the removed items, and hides them from creative tabs;
│                           mixin/nothirst does the rest (ThirstConfig, recipes, trades, enchantment tags)
├── mushrooms/              giant mushrooms: GiantMushrooms (blocks, placing/removing, events), Mushroom (one
│                           placed mushroom), MushroomStore (saved data, chunk index, which ones tick),
│                           MushroomMining (hoe carving, axe sweeping, active layer, collapse, hoe tiers),
│                           MushroomSprouts (sprouts, bursts, regrowth), MushroomCommands, Spores (the
│                           counter), GiantMushroomShape (the three shapes), GiantCapBlock, GiantStemBlock,
│                           MushroomSproutBlock(+Entity); client/mushrooms/SproutCountdownRenderer draws the
│                           countdown, SporeCounterHud the spore counter
├── altar/                  the Altar of the Ancients: AncientAltar (the block, placing, the command),
│                           AncientAltarBlock (the pedestal), AltarSite (its overgrown site from a seed),
│                           AncientAltarBlockEntity, AltarOfferings, Proficiency, AltarIcons (the offering),
│                           Rites (residue, Lure and Bounty, the trees' pool); client/altar draws the icons,
│                           the hover line, the screen
├── wetcaves/               Wet Forested Caves: WetCaves (mobs, items, blocks, Entrapment), WetCaveWeather;
│                           gen/ (WetCavernShape: where caves are, their shape and landmarks; the carving,
│                           forest, structure and pieces), mobs/ (TreeMobEntity and the eight tree mobs, their
│                           projectiles, glyphs and shields), monolith/ (MonolithShape, PiglinCommanderEntity,
│                           SpikedGloves); client/wetcaves draws the mobs, clouds, rain and Entrapment
├── livingtrees/            living trees: LivingTrees (blocks, placing, events), LivingTreeShape (a tree from a
│                           seed: trunk, limbs, leaves, roots, mound, nodes and their regions),
│                           LivingBarkBlock (protected or soft, which node's region, axis, growth),
│                           LivingNodeEntity (a node: clinging, hits, cracks, rupture, light), NodeRelease
│                           (the breezes and the bark softening), LivingWoodBlock (the flesh), TreeSpawns
│                           (what mining it wakes, where it comes out, pings, Unrest), Emergence (its way
│                           out); client/livingtrees draws the nodes, LivingTreeCommands
├── christmas/              christmas module: Christmas (registers resourcepacks/christmas when DecorationX is
│                           installed), ChristmasPresents (what opening a tree present does)
└── mixin/
    ├── environment/              BiomeMixin (open water, snow into plants), BlockMixin (adds
    │                             the snowy property), FreezeTopLayerFeature/ServerWorld (place
    │                             snowy plants instead of snow), SnowyBlockMixin (snowy grass)
    │                             MultiNoiseBiomeSourceParameterList (cold biomes only)
    │                             GoatEntity, PrepareRamTask, FleeTask (goats ram their attacker)
    ├── campfire/                 TemperatureHelperImplMixin (TAN's campfire warmth as a circle; @Pseudo, only with TAN);
    │                             client/VideoOptionsScreenMixin (the Campfire Warmth Ring button)
    ├── nothirst/                 ThirstConfigMixin (forces TAN's thirst off; @Pseudo, only with TAN), RecipeManagerMixin,
    │                             MerchantEntityMixin + WanderingTraderEntityMixin (no thirst trades), TagGroupLoaderMixin
    ├── drycaves/                 VanillaBiomeParametersMixin (adds Dry Forested Caves to the Overworld's cave biomes),
    │                             MultiNoiseBiomeSourceMixin (the biome exactly the cavern), ServerWorldLocateMixin
    ├── cavegear/                 MobEntityIceBoundMixin (frozen mobs do nothing), IceBoundDamageMixin (the 150% hit),
    │                             PersistentProjectileEntityAccessor (Neutral arrows pierce)
    ├── alchemy/                  BrewingRecipeRegistryMixin (concentrates brew like their base, boosted)
    ├── addons/                   InsulationMixin (flame extract: no freezing when fully insulated, slower when partly)
    ├── habanero/                 LivingEntityEatMixin (eating a spicy dish makes you Spicy), CookingPotBlockEntityMixin
    │                             (a pot holds lava; @Pseudo, only with Farmer's Delight), BlockEntityLavaMixin (saves it);
    │                             client/CookingPotScreenMixin (the lava bucket by the fire icon)
    ├── imbuement/                ItemStackMixin (tier stats, the (+x) on attribute lines), FrostBonusDamageMixin (Cold Iron, Frostmail, Quenched);
    │                             client/ItemRendererMixin, ArmorFeatureRendererMixin (the frost overlay)
    └── mobs/                     frozen flag, combat, loot, visuals
```

- The `snowy` plant property is always added (even with the environment module off), so client and server always agree on block states. With the module off, snow simply stops settling into plants.

- The environment module's data (biome tags, the Tough As Nails tag and the goat loot table) is a built-in data pack at `resources/resourcepacks/winter_environment`. It's only registered while the module is on.
- `mixin/FrostboundMixinPlugin` leaves out the snow-in-plants mixins when Snow! Real Magic is installed, the Tough As Nails mixins (thirst config, campfire warmth) when TAN isn't, and the cooking pot mixins (lava pots) without Farmer's Delight.
- `src/gametest` is a dev-only test mod (`frostbound-gametest`) and never ships.
- **Trinkets** is a normal (required) dependency from the TerraformersMC maven; Cardinal Components comes with it from the Ladysnake maven. In GameTests, the vanilla mock server player gets kicked when Cardinal Components syncs to its fake connection, so tests that need a server player build an unlisted one (`ImbuementTests.serverPlayer`).
- **Tectonic in dev:** with `-Ptectonic`, Gradle also copies Tectonic and Lithostitched (the pack's builds, `tectonic_version` and `lithostitched_version` in `gradle.properties`) into the run's mods folder, and runs on Fabric Loader 0.20.1 (`tectonic_loader_version`, the pack's), since Tectonic needs 0.17+ and its class tweakers need newer than that. Without it, runs stay on `loader_version` and vanilla terrain. CI runs the GameTests both ways.
- **Other mods in dev:** DecorationX: Christmas, Tough As Nails (with its library GlitchCore) and Farmer's Delight Refabricated run in the dev client, game tests and scenes. Farmer's Delight is held at 1.21.1-3.2.8 in dev: 3.3.0 and later need Fabric Loader 0.19+ and extend vanilla enums with a class tweaker, which Loader can't remap in a dev run ("Failed to remap mods"). Players can use any 1.21.1 build, since Frostbound only ships JSON recipes and tags for it. Gradle downloads it from Modrinth and copies it into `run/mods`, `build/gametest/mods` and `build/scenes/mods` (`devMods` in `build.gradle`); Fabric Loader remaps it on start. Supplementaries can't run in dev (its library Moonlight crashes Fabric's dev environment), so the presents are only checked for real in a pack.
