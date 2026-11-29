# Frostbound: notes for Claude

Fabric 1.21.1 mod (yarn mappings). Requires Trinkets (accessory slots; the necklace slot is used). `README.md` is the full player- and developer-facing doc; keep it up to date with every feature. Run `./gradlew runGametest` after changes; every feature gets GameTests in `src/gametest/java/com/frostbound/test/` (register new classes in `src/gametest/resources/fabric.mod.json`).

## Item passives (tooltip framework)

Items can have **passives**: named bonuses such as copper's Conductivity. Every new passive uses this tooltip layout, drawn right under the item name and above all the vanilla lines:

```
Copper Sword                                 ← item name (vanilla)
                                             ← one blank line
Conductivity                                 ← name: in the passive's colour, not bold, not all caps
5% chance to deal 150% damage to any         ← description: light grey (Formatting.GRAY),
mobs within 1.5 blocks of the targeted mob.     wrapped at ~220px (PassiveTooltips.WRAP_WIDTH)
Can chain endlessly.
                                             ← one blank line
When in Main Hand: ...                       ← vanilla (enchantments, attributes, durability)
```

- **Colour of the name:** pick one that fits the material (copper: `Formatting.GOLD`, orange; green, `Formatting.GREEN`, is the other suggested colour).
- **Description:** no run-on lines. One short statement a line (about 38 characters at most, so it fits without wrapping), lines separated by `\n` in the lang string; the wrapper is only a fallback. Numbers come from the config so the tooltip never disagrees with the balance. A number or word can carry a style (pass a styled `Text` as the arg, e.g. the Savanna Bow's bold, coloured "Right now: **Freezing**"); the rest is grey. Example (the Savanna Bow):

```
Savanna Winds
Changes with your temperature.
Right now: Freezing                          ← BodyTemperature.Level.displayName(): bold, in the level's colour
Fires 3 arrows that freeze.
```

  Stats that vanilla would show if it could (a bow's damage and draw time) go under the enchantments as vanilla-style dark green lines with a space in front (" 8-13 Damage", see `client/cavegear/BowStats`), not in the description.

How to add one:
1. Make an item tag `frostbound:<name>` listing the items that have it (a data pack can add more).
2. Register it: `Passives.register(new Passive("<name>", Formatting.<COLOUR>, TAG, () -> new Object[] {args...}))`, as a constant on the class that implements the effect (see `copper/Conductivity.PASSIVE`). Use `Passive.number(...)` for the numbers (5, 1.5, not 5.0).
3. Lang keys in `en_us.json`: `passive.frostbound.<name>` (the name, in title case: "Cold Iron") and `passive.frostbound.<name>.desc` (the description, `%s` for the args, `%%` for a percent sign, `\n` between its lines).
4. Implement the effect itself in the feature's own package; balance numbers go in `FrostboundConfig` (with a null check in `load`).
5. GameTests: the effect, plus the title/description text (see `CopperTests.conductivityTooltipText`).

`passives/Passive` and `passives/Passives` hold the data (common code); `client/PassiveTooltips` draws them (client only), so nothing else is needed for the tooltip.

**Stat bonuses** (numbers added to a vanilla line, like the imbuement table's armour, toughness, attack damage and durability) are never merged silently: vanilla's line stays as it is and the bonus follows it as a little "(+x)" in the tier's colour, "+8 Armor (+1)" (`FrostTiers.forTooltip` / `bonusText`; durability in `client/imbuement/FrostStars`).

## Gear add-ons

Armour and weapons (whatever the imbuement table's centre takes) have **two add-on slots** (`addons/GearAddons`, component `frostbound:addons`). An add-on goes in at the table: the gear in the centre and one add-on item in a single outer slot. Tooltip, under the stats: `[🔥] [ ]`, gold brackets round a filled slot's icon (a glyph in the `frostbound:addons` font), grey round an empty one. A new add-on is a `GearAddon` constant registered with `GearAddons.register` on the class that implements it (see `addons/FlameExtract`), plus its glyph in `assets/frostbound/font/addons.json`, its `addon.frostbound.<id>` lang key, a passive on the gear that has it (so the tooltip says what it does) and GameTests (`GearAddonTests`).

## Farmer's Delight

Habaneros (`habanero/`) are cooked in Farmer's Delight's cooking pot, which can hold lava for flame extract (`habanero/LavaPots`). Frostbound never compiles against FD (Loom refuses its jar, built with a newer Loom): its recipes are JSON with `fabric:load_conditions` on `farmersdelight`, the pot mixins are `@Pseudo` with string targets and hook only FD's own method names (`getMatchingRecipe`, `processCooking`, `writeItems`, `animationTick`, `renderHeatIndicatorTooltip`; never vanilla methods FD overrides, whose names differ between dev and a real pack), anything else of FD's is reached by reflection, and they're left out without FD (`FrostboundMixinPlugin`). Check a new hook exists in both the dev build and the latest one (`javap` on both jars). Tests reach the pot by reflection (`HabaneroTests.pot`). FD runs in dev as a `devMods` entry pinned to 3.2.8 (later builds need Loader 0.19+ and can't be remapped in a dev run).

## Models: Blockbench

New models (blocks, items, entities) are Blockbench projects in `src/main/blockbench/{block,item,entity}/<name>.bbmodel`; the build imports them (buildSrc `BlockbenchImport`, task `importBlockbench`) into `build/generated/blockbench`, so never hand-write or commit the generated JSON/PNGs. Block/item projects use the "Java Block/Item" format, entities "Modded Entity"; entity code extends `client/blockbench/BlockbenchEntityModel` and registers with `BlockbenchModels.registerLayer`. Full workflow and limits: `src/main/blockbench/README.md`. When the user adds a `.bbmodel`, wire up the registration/renderer, add a `runScenes` shot to check it in-game, and keep the importer's checks in step with any new mistake found (unit tests in `buildSrc/src/test`).

## Backported vanilla content

Content from later Minecraft versions (e.g. copper gear from 1.21.9) is registered under the `frostbound` namespace with the later version's stats, recipes and loot weights. Textures and sounds are taken from the official Mojang client jar / asset index of that version, not redrawn. Vanilla files that get a new entry (chest loot tables) are copies of the **1.21.1** files with the entry added.

## Boss fights: choreography

The Alpha Wolf fight follows a rule every new move should keep: **tell → action → recovery**. The tell is long enough to react to (0.7–1.8 s) and has a pose (a `WolfAction`, synced to the client and drawn by `client/alpha/PackWolfModel`), a sound, and for big moves a marker on the ground (dust particles: red ring = where it lands, pale line = where it runs). A move can't be cut off by another goal halfway (`canStop() == false`), the recovery is an opening for the player, and the pack holds back during the tell and action (`AlphaWolfEntity.holdsPackBack`), not the recovery: the pack has to keep fighting, so most of the time some wolf should be attacking (`PackHuntingTests.packKeepsUpThePressure` measures it). Balance numbers go in `FrostboundConfig.alphaWolf`. Check how it looks with `gradlew runScenes` (screenshots in `build/scenes/screenshots`; add a step in `src/gametest/.../dev/SceneShots.java`).

The fight has three phases split by two hitches on the boss bar (`phaseHitches`; damage stops at a hitch, `AlphaWolfEntity.applyDamage`). It's balanced for 7 hearts, iron armour, a copper sword, an iron axe, a bow with 8 arrows and no golden apples (`/arena kit`). Phase 1 (`phaseOne`): the Alpha holds its post and doesn't bite; required wolves go down instead of dying (`PackWolfEntity.goDown`), and the last one down starts phase 2; moves there must not hand out free damage (no pack-wide pause during the howl). Phase 2 (`phaseTwo`, `PhaseTwoGoals`): an intermission (nothing hurt, the pack takes the ring), then a duel inside a ring of unhurtable wolves; outside the ring the Alpha heals, arrows glance off. The kit has a shield, so each side needs a shield breaker (`ShieldBreak`: the pack's Shield Rip, the Alpha's Maul). Every attack shows on the wolf before its crouch (`PackWolfEntity.hasIntent`, `showIntent`, the bristle in `PackWolfModel`), never as text. Phase 3 (`phaseThree`, `PhaseThreeGoals`, `AlphaWolfEntity.tickSiphon`): the Siphon (the pack kneels, is called in and drained, mortal again; the Alpha untouchable while it feeds and changes look per stack: veins layer, tint, size), then the last duel with phase 2's moves (gated `phase() >= 2`). The old Call of the Pack (heal + reinforcements, the chorus) is gone: phase 1's howl is the only one. Check fights in isolation with `gradlew runArena` (`/arena phase`, `/arena kit`).

The pack should feel like it hunts on purpose, not like mobs chasing you: it surrounds new prey before biting, keeps an even turning ring (`AlphaWolfEntity.ringPoint`), and the Alpha decides who acts (`nextBiter`, the Pincer). New pack behaviour goes through the Alpha the same way, with its geometry in `PackTactics` so GameTests can check it directly.

Models drawn over a vanilla model (the Alpha's armour, `client/alpha/AlphaArmorFeatureRenderer`) are Blockbench entity projects whose bones are named after the vanilla parts, pivot where they do, and copy their pose each frame (`PackWolfModel.copyPoseTo`). Keep the vanilla model in the project as reference cubes with Export off, and a GameTest that the pivots still match (`BlockbenchTests.alphaArmorFitsTheWolfModel`).

The imbuement table's screen texture comes from `tools/ImbuementGuiTexture.java` (same idea: edit the painter and re-run it).

Textures for the Alpha, its armour and drops come from `tools/AlphaWolfTextures.java` (pixel grids and painted layers in one palette); edit it and re-run it rather than editing the PNGs. The giant mushrooms' textures (the spore counter icon, Mushroom Sample, the blighted regrown cap blocks) work the same way from `tools/MushroomTextures.java`.

GameTest pitfalls met here: keep a test inside its own 8 blocks (neighbouring tests clear theirs, entities included); pigs and zombies get taken away or turned Frozen by the winter code, so use an armour stand as a still target; mock players (`createMockPlayer`) aren't in the world, so area attacks can't find them (use a still mob as the target); never schedule `runAtTick` from inside a scheduled step (it crashes the runner); an arena built far from the test needs `setChunkForced`, a few ticks before entities show up in lookups, and `setPersistent()` on mobs that would otherwise despawn. The test world is kept between runs, so clear the space a test builds in (last run's blocks are still there), and load a far chunk before reading its heightmap (an unloaded one reads as the bottom of the world). Goal selection only runs on ticks where `(age + id)` is even, so throttle a goal's `canStart` with `(age + getId()) % n`, not `age % n`.

## Dry Forested Caves (world generation)

Everything placed in the caves (the carving, decorations through the `frostbound:cavern_floor` placement modifier, the surface marker, the ruins) works out the floor from `drycaves/CavernShape`, which depends only on the seed and the biome source, so chunks generated in any order agree; new cave content should read it too rather than scanning for the floor. Features only write in their own chunk (plus one block beside it), worldgen runs on worker threads (hand anything for saved data to the server thread, like `GiantMushrooms.placeGenerated`), and deep-down biome edges aren't vertical (a biome reaches past its climate where nothing else is closer), which is why the mask checks three heights. The biome is trimmed to the cavern and added to every carved spot (`CavesBiomeFilter`, hooked into the multi-noise biome source), so "in the biome" always means "in the cavern"; the cavern's own mask reads vanilla's raw pick (`getBiomeAtPoint`) to avoid going in circles. Never let the caves' parameter box overlap another biome's: vanilla breaks exact ties by whatever it looked up last, so overlaps make lookups order-dependent (that's what made the cavern and biome disagree once). The edges are a continuous climb (scree curve, crags, terraces where a noise says so) with the roof curving down to meet it, not fixed steps: keep it that way (no sheer cuts; `DryCavesTests.cavernEdgesSlopeAndClose`), keep the slope's foot level so small caves still have a floor for ruins, and leave the ledges room for giant mushrooms (they're the biome's main feature: the roof only closes over the outer 40%, a mushroom's foot may root 4 layers into the slope; `DryCavesTests.giantMushroomsFitOnTheSlopes`, and the scene logs how many grew). The slopes and the walls' skin are banded terracotta (`DryCavernFeature.STRATA`). Caves only open near a core (`CavernShape.CORE`), and ruins are chosen per cave (`NetherRuinStructure`: the best chunk in reach wins and brings a partner), so every cave gets two; `DryCavesTests.everyCaveHasAtLeastTwoRuins` measures that in real noise, keep it passing when touching the shape or the ruins. Config files in `build/gametest` and `build/scenes` keep old values when a default changes: delete them then. The GameTest world is flat, so tests carve and build in its sky with a made-up biome mask; check the real thing with `gradlew runScenes -PscenesOnly=drycaves` (a normal world with structures on, shots `50`–`58`). The pack uses Tectonic, which replaces the noise the caves place themselves by: run the tests and that scene with `-Ptectonic` too (it adds Tectonic and Lithostitched to the dev mods and uses the pack's newer Fabric Loader; CI runs both).

## Wither warbands

The caves' wither skeletons come as warbands (`drycaves/Warbands`): a Mage leads Soldiers (shield line, `HoldLineGoal`) and Archers (volleys on the Mage's horn, `VolleyGoal`), the Mage keeps back (`KeepBackGoal`), its death breaks the band, a boss bar shows the band and its full defeat drops spoils. New wither content should join a band's roles rather than spawn alone, and new moves keep tell → action → recovery like the Alpha's. Balance in `FrostboundConfig.dryCaves` (`band*`, `volley*`, `line*`...).

## Trinkets accessories

Accessories (necklaces, rings, ...) are Trinkets items: a `TrinketItem`, the slot's item tag (`data/trinkets/tags/item/<group>/<slot>.json`, e.g. `chest/necklace`) and the slot assigned to players in `data/trinkets/entities/frostbound.json`. Abilities on a key go through a C2S payload and are checked on the server, with the cooldown saved in a player attachment (see `alpha/MarkOfThePack`). In GameTests don't use `createMockCreativeServerPlayerInWorld` (Cardinal Components gets it kicked); use `ImbuementTests.serverPlayer`.

## Rare drops

A drop the player should hear about gets the loot function `{"function": "frostbound:rare_drop", "chance": 0.05}` on its loot entry (its real chance, shown in the message; the tier follows from it: 5–10% rare, 2–5% very rare) (`drops/RareDrops`: chat line, ding, `FOUND` event). Vanilla tables that get one are copies of the 1.21.1 file with the entry added, like `entities/spider.json`. Add it to the README's rare drop table, and a GameTest that rolls the table with a player (`MaterialsTests`).

## Cave progression (gear, scrolls, alchemy, advancements)

- **Temperature** for gear goes through `compat/BodyTemperature` (Freezing/Cold/Neutral/Hot/Burning = TAN's Icy/Cold/Neutral/Warm/Hot; by biome without TAN). Frostbound's own warmth and cooling on TAN's level are both in `TanTemperature.modify` (warmth first, then cooling such as Fireglade's). Tests set a player's TAN level by reflection (`CaveGearTests.setTemperature`).
- **The Frostbound advancement tab** is `data/frostbound/advancement/frostbound/` (root on packed ice, then a folder per area: `dry_caves/`). New progression joins it; anything vanilla's triggers can't see fires `FrostboundEvents.trigger(player, FrostboundEvents.X)` (add the constant, use `{"trigger": "frostbound:event", "conditions": {"event": "x"}}`), and `VisionDashTests.frostboundAdvancementTab` lists the line.
- **Ability scrolls** are Trinkets items in Frostbound's own slot group (`data/trinkets/slots/ability/scroll.json`, item tag `frostbound:ability_scrolls`); activation like the Mark of the Pack (C2S payload, checked on the server, saved cooldown, the item cooldown synced for the HUD).
- **Multiblocks** follow `alchemy/AlchemyStation`: one item that places the parts (with a held preview, `client/alchemy/StationPreview`), the parts as local offsets (x right, y up, z away from the player), a per-world saved index of which blocks belong to which station, and breaking any part (`PlayerBlockBreakEvents.BEFORE`) takes it all down and gives the item back.
- **Recipes** that take more than one item a slot ("64 acacia logs") are `frostbound:crafting_counted` (`crafting/CountedShapedRecipe`); anything with one a slot stays a vanilla shaped recipe. Only the alchemy station's recipe is still a placeholder until the user sets it.
- Textures: hand-drawn items are pixel grids in `tools/CaveItemArt.java` (a palette per sprite; animated ones as frame strips with an `.mcmeta`), recolours in `tools/CaveGearTextures.java`; edit and re-run. An item whose state matters shows it (the Nether Blade's flame only while fuelled, the Savanna Bow's wood by temperature): an item model override on a predicate registered in `client/cavegear/CaveGearClient`, the variants drawn by the same tools. Art should be sharp, detailed and interesting to hold: an outline, three or four shades lit from the upper left, and an animation for the important items (a beat, a glint, a flow), the rest still.
