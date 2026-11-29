package com.frostbound.config;

import com.frostbound.Frostbound;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/frostbound.json. Read once (lazily, on first use) and needs a restart to change.
 * Missing fields keep their defaults, and the file is rewritten so new options appear in it.
 */
public final class FrostboundConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static volatile FrostboundConfig instance;

	/** Turn whole features of the mod on or off. */
	public Modules modules = new Modules();

	public static final class Modules {
		/** Winter Overworld: every biome becomes a cold, snowy variant. */
		public boolean environment = true;
		/** Some hostile mobs spawn Frozen (tougher, slower, icy). */
		public boolean frozenMobs = true;
		/** Ice drops without Silk Touch, packed and blue ice can't be crafted, no blue ice worldgen, new textures. */
		public boolean ice = true;
		/** Christmas structures (needs DecorationX: Christmas; presents need Supplementaries). */
		public boolean christmas = true;
		/**
		 * With Tough As Nails: turns its thirst off and removes the canteens, water bottles, juices,
		 * water purifier, rain collector and Water Cleansing enchantment. Temperature is untouched.
		 */
		public boolean noThirst = true;
	}

	/** Options for the environment module. */
	public Environment environment = new Environment();

	public static final class Environment {
		/** New terrain only uses cold biomes (plus Sparse Forest); other biomes are swapped out. */
		public boolean coldBiomesOnly = true;
	}

	/** Goats in the winter environment (they drop mutton and ram whatever hurts them). */
	public Goats goats = new Goats();

	public static final class Goats {
		/** A hurt goat rams its attacker instead of running away. */
		public boolean retaliate = true;
		/** How long after a hit the goat still wants to ram its attacker, in seconds. */
		public int grudgeSeconds = 10;
	}

	/** Lit campfires warming you (with Tough As Nails, which does the temperature). */
	public CampfireOptions campfire = new CampfireOptions();

	public static final class CampfireOptions {
		/** How far from a lit campfire you're warmed, in blocks (a circle round it, not Tough As Nails' own diamond). */
		public double warmthRadius = 7.0;
		/** How far above or below the campfire your feet can be and still be warmed, in blocks. */
		public int warmthHeight = 3;
		/** Draw a ring round lit campfires marking where they warm you. Also in Options → Video Settings; changes apply at once. */
		public boolean showWarmthRing = true;
	}

	/** Options for the christmas module. */
	public ChristmasOptions christmas = new ChristmasOptions();

	public static final class ChristmasOptions {
		/** What happens when you open a present under a Christmas tree. */
		public Presents presents = new Presents();
	}

	public static final class Presents {
		/** Chance weights of the outcomes (relative to each other; 0 turns one off). */
		public int frozenMobsWeight = 30;
		public int giftWeight = 35;
		public int coalWeight = 20;
		public int explodeWeight = 15;
		/** Frozen mobs: how many, and which kinds (picked at random for each). */
		public int minMobs = 1;
		public int maxMobs = 3;
		public java.util.List<String> frozenMobs = new java.util.ArrayList<>(java.util.List.of(
				"minecraft:zombie", "minecraft:skeleton", "minecraft:spider", "minecraft:stray"));
		/** Explosion: fuse in ticks (20 = 1 second) and strength (creeper 3, TNT 4). */
		public int fuseTicks = 40;
		public float explosionPower = 2.0f;
	}

	/** Ice balls (always available; these are balance numbers). */
	public IceBalls iceBalls = new IceBalls();

	public static final class IceBalls {
		/** Damage per hit (2 = one heart). */
		public float damage = 3.0f;
		/** Damage multiplier against frostbound:weak_to_ice mobs (blaze, magma cube, strider). */
		public float weakToIceMultiplier = 2.0f;
		/** Slowness on hit: how long and how strong (1 = Slowness I). 0 seconds turns it off. */
		public int slownessSeconds = 4;
		public int slownessLevel = 2;
		/** Radius of the frosted ice disc when one lands in water (0 turns it off). */
		public int freezeWaterRadius = 2;
		/** Ticks before you can throw another (20 = 1 second). */
		public int cooldownTicks = 10;
	}

	/** Conductivity, the copper tools' passive (always on; these are balance numbers). */
	public ConductivityOptions conductivity = new ConductivityOptions();

	public static final class ConductivityOptions {
		/** Chance per melee hit that it arcs (0.05 = 5%; 0 turns it off). */
		public float chance = 0.05f;
		/** Arc damage as a multiple of the hit's damage (1.5 = 150%). */
		public float damageMultiplier = 1.5f;
		/** How far from the struck mob the arc reaches, in blocks. */
		public double radius = 1.5;
	}

	/** Habanero peppers, their hot sauce and the Spicy effect. */
	public HabaneroOptions habanero = new HabaneroOptions();

	public static final class HabaneroOptions {
		/**
		 * Wild habaneros grow in biomes whose winter temperature (environment/WinterClimate) is at or below this, in °C:
		 * the arctic and boreal biomes such as stony peaks (-18) and taigas (-15), not forests (-9). Never in the biome
		 * tag frostbound:no_wild_habaneros (ice spikes). Needs a restart and only affects new chunks.
		 */
		public double wildMaxCelsius = -13.0;
		/** How long a spicy dish warms you, in seconds. */
		public int spicySeconds = 120;
	}

	/** Insulation from flame extract, the armour add-on. */
	public InsulationOptions insulation = new InsulationOptions();

	public static final class InsulationOptions {
		/** Flame extracts on worn armour for full insulation (two on one piece count as two). */
		public int flameExtractsForFull = 4;
	}

	/** Cold, Icy and Frozen armour and weapons from the imbuement table: the stat boosts of each tier. */
	public FrostTierOptions frostTiers = new FrostTierOptions();

	public static final class FrostTierOptions {
		/** Extra armour points per piece once Cold (kept at Icy and Frozen). */
		public double coldArmor = 0.5;
		/** Further armour points per piece, and armour toughness, once Frozen. */
		public double frozenArmor = 0.5;
		public double frozenToughness = 0.5;
		/** Extra durability as a share of the piece's normal durability: Cold adds this (0.25 = +25%), Icy adds icyDurability on top. */
		public double coldDurability = 0.25;
		public double icyDurability = 0.15;
		/** Extra attack damage on a weapon once Cold, and further once Frozen. */
		public double coldAttackDamage = 0.5;
		public double frozenAttackDamage = 0.5;
	}

	/**
	 * The material bonuses of Icy and Frozen armour. Each is per piece worn and adds up: a full Icy set
	 * of leather gives 4 × the Icy number. Each pair is {icy, frozen}.
	 */
	public FrostBonusOptions frostBonuses = new FrostBonusOptions();

	public static final class FrostBonusOptions {
		/** Leather, Snowstride: movement speed on snow and ice (0.04 = +4%). */
		public Tiered snowstride = new Tiered(0.04, 0.08);
		/** Copper, Superconductor: chance for any melee hit to arc like Conductivity (0.015 = 1.5%). */
		public Tiered superconductor = new Tiered(0.015, 0.03);
		/** Chainmail, Frostmail: less damage from projectiles (0.05 = 5%). */
		public Tiered frostmail = new Tiered(0.05, 0.10);
		/** Iron, Cold Iron: more melee damage to undead (0.04 = 4%). */
		public Tiered coldIron = new Tiered(0.04, 0.08);
		/** Gold, Hearthgold: seconds to heal half a heart (one piece; two pieces heal twice as fast). */
		public Tiered hearthgold = new Tiered(20, 10);
		/** Diamond, Diamond Dust: share of melee damage taken that the attacker takes back (0.05 = 5%). */
		public Tiered diamondDust = new Tiered(0.05, 0.10);
		/** Netherite, Quenched: less fire and lava damage (0.06 = 6%). */
		public Tiered quenched = new Tiered(0.06, 0.12);
		/** Turtle shell, Tidefrost: extra seconds of the helmet's Water Breathing. */
		public Tiered tidefrost = new Tiered(10, 20);
		/** Weapons, Frostbite: seconds of Slowness a melee hit gives the target. */
		public Tiered frostbite = new Tiered(2, 4);

		/** Puts back the default of any pair missing from the file. */
		void fillMissing() {
			FrostBonusOptions defaults = new FrostBonusOptions();
			for (java.lang.reflect.Field field : FrostBonusOptions.class.getFields()) {
				try {
					if (field.get(this) == null) {
						field.set(this, field.get(defaults));
					}
				} catch (IllegalAccessException e) {
					throw new IllegalStateException(e);
				}
			}
		}
	}

	/** The Alpha Wolf boss and its pack (always registered; these are balance numbers). */
	public AlphaWolfOptions alphaWolf = new AlphaWolfOptions();

	public static final class AlphaWolfOptions {
		/** The Alpha's health (90 = 45 hearts), bite damage (2 = one heart, before armour) and size. */
		public double health = 90.0;
		public double damage = 5.0;
		public double scale = 1.5;
		/** Each pack wolf's health and bite damage. */
		public double packWolfHealth = 12.0;
		public double packWolfDamage = 3.0;
		/** Wolves in a new pack, counting the Alpha, and the most the Alpha can ever lead at once. */
		public int initialPackSize = 7;
		public int maxPackSize = 9;
		/** How many pack wolves may lunge at once; the rest circle and wait their turn (the Alpha lunges on its own). */
		public int simultaneousAttackers = 3;
		/** Ticks (20 = 1 s) a wolf crouches and growls before it lunges, so the bite can be seen coming. */
		public int lungeWindupTicks = 14;
		/** Below this share of its health (0.5 = half) the Alpha is Bloodied: it roars, speeds up and starts to Charge. */
		public double bloodiedBelow = 0.5;
		/** Movement speed bonus while Bloodied (0.15 = 15% faster). */
		public double bloodiedSpeedBonus = 0.15;
		/** Seconds between the Alpha's big moves (Pounce, Charge), before and after it's Bloodied. */
		public double moveIntervalSeconds = 4.5;
		public double bloodiedMoveIntervalSeconds = 3.0;
		public CallOfThePack callOfThePack = new CallOfThePack();
		public Pounce pounce = new Pounce();
		public Charge charge = new Charge();
		public DrainingBite drainingBite = new DrainingBite();
		public Enrage enrage = new Enrage();
		public Den den = new Den();
		public Hunting hunting = new Hunting();
		public Pincer pincer = new Pincer();
	}

	/** How the pack hunts as one: surrounding you first, then biting from where you aren't looking. */
	public static final class Hunting {
		/** Seconds a pack spends spreading out round new prey before the first bite. */
		public double encircleSeconds = 1.5;
		/** Pack wolves circle this far out (blocks), evenly spaced; the Alpha paces outside the ring. */
		public double ringRadius = 5.0;
		/**
		 * A wolf running in while a player looks straight at it (within this many degrees; 0 = off) breaks
		 * off and slinks back, up to gazeHoldsOff times in a row; after that it calls the bluff.
		 */
		public double gazeDegrees = 15.0;
		public int gazeHoldsOff = 1;
	}

	public static final class Pincer {
		/** The Alpha barks an order and two wolves on opposite sides of you leap at once. Seconds into a fight before the first, and between them. */
		public double firstSeconds = 8.0;
		public double intervalSeconds = 15.0;
		/** Ticks the two crouch before the first leaps (pale lines on the ground show where each will land); each line stops following you lockTicks before its wolf leaps. */
		public int windupTicks = 26;
		public int lockTicks = 8;
		/** The second wolf leaps this many ticks after the first (more than 10, so both bites count). */
		public int staggerTicks = 12;
		/** Ticks each wolf stands winded after landing (hit them). */
		public int recoverTicks = 16;
		/** The two must be at least this many degrees apart round you. */
		public double minAngleDegrees = 120.0;
	}

	public static final class CallOfThePack {
		/** Seconds into a fight before the first howl, and between howls. */
		public double firstCallSeconds = 12.0;
		public double intervalSeconds = 30.0;
		/** Seconds the Alpha sits and howls before the pack answers. */
		public double windupSeconds = 2.0;
		/** Damage the Alpha has to take during the howl to cut it off (no wolves, no healing), and the wait before it tries again. */
		public double interruptDamage = 8.0;
		public double interruptedRetrySeconds = 10.0;
		/** Wolves each howl summons (never past maxPackSize), and the most it can summon in one fight. */
		public int wolvesPerCall = 2;
		public int maxReinforcements = 12;
		/** Health each living wolf heals for each wolf alive (0.5 = a quarter heart; 3 alive heal 1.5 each). */
		public double healPerWolf = 0.5;
	}

	public static final class Pounce {
		/** The Alpha crouches for windupTicks with the landing spot marked, leaps, and slams down: damage within radius blocks. */
		public int windupTicks = 24;
		public double damage = 6.0;
		public double radius = 2.5;
		/** Ticks it stands winded after landing (a window to hit it). */
		public int recoverTicks = 20;
	}

	public static final class Charge {
		/** Only once Bloodied. The Alpha paws the ground for windupTicks (it stops turning for the last lockTicks), then charges. */
		public int windupTicks = 36;
		public int lockTicks = 10;
		/** Blocks per tick, and how far it can go. */
		public double speed = 0.85;
		public double maxDistance = 18.0;
		public double damage = 8.0;
		/** Running into a wall or pillar stuns it for stunSeconds, taking stunnedDamageMultiplier times damage meanwhile. */
		public double stunSeconds = 3.0;
		public double stunnedDamageMultiplier = 1.5;
	}

	public static final class DrainingBite {
		/** Max health a bite takes away (in hearts) and for how long. A bite never stacks or extends it. */
		public double hearts = 2.0;
		public double seconds = 10.0;
	}

	public static final class Enrage {
		/** When a pack wolf dies, the rest get Strength (1 = Strength I) for this long. Refreshed, never stacked. */
		public double seconds = 1.0;
		public int strengthLevel = 1;
	}

	public static final class Den {
		/** Seconds without a fight (you got more than 48 blocks away, or out of sight) before a den pack walks home and lies back down. */
		public double giveUpSeconds = 10.0;
		/** Health a sleeping wolf (the Alpha too) gets back each second. */
		public double sleepHealPerSecond = 1.0;
	}

	/** Alpha Hide armour's Pack Instinct set bonus. */
	public PackInstinctOptions packInstinct = new PackInstinctOptions();

	public static final class PackInstinctOptions {
		/** Triggers when health drops below this (8 = 4 hearts) with 2 or more pieces worn. */
		public double belowHealth = 8.0;
		/** 2 pieces: Regeneration (2 = Regeneration II) for this long. 4 pieces: Strength as well. */
		public int regenerationLevel = 2;
		public double regenerationSeconds = 5.0;
		public int strengthLevel = 1;
		public double strengthSeconds = 5.0;
		/** Seconds before it can trigger again, however often health crosses the line. */
		public double cooldownSeconds = 60.0;
	}

	/** The Life Steal enchantment (crafted from wolf teeth). */
	public LifeStealOptions lifeSteal = new LifeStealOptions();

	public static final class LifeStealOptions {
		/** Share of the health a hit takes from its target that the attacker heals, per level (0.1 = 10%). */
		public double healPerLevel = 0.10;
	}

	/** The Mark of the Pack necklace. */
	public MarkOfThePackOptions markOfThePack = new MarkOfThePackOptions();

	public static final class MarkOfThePackOptions {
		public int wolves = 2;
		public double lifetimeSeconds = 30.0;
		public double cooldownSeconds = 60.0;
	}

	public DryCavesOptions dryCaves = new DryCavesOptions();

	/**
	 * Dry Forested Caves: the hot cavern biome deep under the snow, its Nether fortress ruins, the wither skeleton
	 * variants and the Wither Mage. 20 ticks = 1 second.
	 */
	public static final class DryCavesOptions {
		/** The biome generates in new chunks (needs a restart; already generated chunks keep what they have). */
		public boolean generate = true;
		/**
		 * Tough As Nails temperature anywhere in the biome: ICY, COLD, NEUTRAL, WARM or HOT. TAN ignores biomes
		 * underground, so without this the caves would feel like any other cave.
		 */
		public String temperature = "HOT";
		/** Compressed Coal's furnace burn time (coal is 1600, 8 items; a coal block 16000). */
		public int compressedCoalBurnTicks = 8000;
		/** How far a blaze in the caves notices players, in blocks (vanilla blazes: 48). */
		public double blazeFollowRange = 20.0;
		/**
		 * Wither skeleton variants spawn round the Nether ruins (nowhere else in the caves) where block light is at most
		 * this. 15 = whatever the light, like a Nether fortress (the ruins' fire lights them up).
		 */
		public int maxSpawnBlockLight = 15;
		/** Wither Mage: time between casts, and how close an ally must be to count (hurt below half health) and be healed. */
		public int mageCooldownTicks = 300;
		public double mageRange = 10.0;
		/** Wither Mage: allies healed per cast, and how much each (2 = one heart). */
		public int mageHealTargets = 2;
		public float mageHealAmount = 10.0f;
		/** Wither Mage: the tell (staff raised, it stands still) and the recovery after the cast (an opening). */
		public int mageTellTicks = 25;
		public int mageRecoveryTicks = 20;
		/** Wither Mage: most Wither Minions one mage keeps alive at once (it still heals once it has this many). */
		public int mageMaxMinions = 3;
		/** Warbands (a Mage, its Soldiers and Archers): how many of each come with a Mage, how far apart bands spawn. */
		public int bandSoldiers = 2;
		public int bandArchers = 2;
		public double bandSpacing = 48.0;
		/** Soldiers: damage taken from arrows while their Mage lives (0.4 = 40%, their shields take the rest). */
		public float soldierProjectileDamage = 0.4f;
		/** Soldiers hold a line this far in front of the Mage, and break it to charge anyone this close. */
		public double lineDistance = 3.0;
		public double engageRange = 4.5;
		/** The Mage keeps this far from its target while it has Soldiers. */
		public double mageKeepBack = 10.0;
		/** Volleys: time between them, the draw (the tell, after the Mage's horn), arrows each Archer looses, the recovery. */
		public int volleyCooldownTicks = 160;
		public int volleyTellTicks = 24;
		public int volleyArrows = 3;
		public int volleyRecoveryTicks = 30;
		/** When the Mage falls: how long the rest are staggered (Slowness II, Weakness). */
		public int leaderlessTicks = 120;
	}

	/** The gear made from the Dry Forested Caves: Fireglade armour, the mushroom tools, the Nether Blade, the Savanna Bow. */
	public CaveGearOptions caveGear = new CaveGearOptions();

	public static final class CaveGearOptions {
		/** Fireglade pieces that make one step cooler for Tough As Nails (the set is 3: all three, one step). */
		public int firegladePiecesPerCoolingStep = 3;
		/** The Fireglade set bonus (all pieces, while Hot or Burning): armour, attack speed and mushroom mining speed added. */
		public double firegladeArmor = 12.0;
		public double firegladeAttackSpeed = 0.3;
		/** Added to the tool's mining speed on giant mushroom blocks (an iron tool is 6). */
		public double firegladeMushroomSpeed = 5.0;

		/** Mushroom break power (giant mushroom blocks one break takes) of the Mushroom Scythe and Mushroom Chopper. */
		public int scytheBreakPower = 6;
		public int chopperBreakPower = 6;
		/** Fungi Milestone: +1 break power for every this many mushroom blocks the tool has mined, up to milestoneMaxBonus. */
		public int milestoneBlocks = 250;
		public int milestoneMaxBonus = 4;
		/** Fungal Harvest: break power per level, on any hoe or axe. */
		public int fungalHarvestPerLevel = 1;

		public NetherBladeOptions netherBlade = new NetherBladeOptions();
		public SavannaBowOptions savannaBow = new SavannaBowOptions();
		public IceBoundOptions iceBound = new IceBoundOptions();
	}

	/** The Nether Blade: unbreakable, fed lava for charges. */
	public static final class NetherBladeOptions {
		/** Attack damage against mobs that aren't Frozen, and against Frozen mobs. */
		public double damage = 4.0;
		public double frozenDamage = 8.0;
		/** Attack damage with no charges left. */
		public double emptyDamage = 1.0;
		/** Chance a hit on a mob that isn't Frozen uses one charge. */
		public double chargeChance = 0.5;
		/** Charges a hit on a Frozen mob uses, and on a Frozen boss (the tag frostbound:bosses). */
		public int frozenCharges = 2;
		public int frozenBossCharges = 4;
		/** How long a Frozen mob burns when hit (Fire Aspect III: 12). */
		public int frozenFireSeconds = 12;
		/** Charges a lava source block or a lava bucket adds, and the most it holds. */
		public int lavaCharges = 64;
		public int maxCharges = 128;
	}

	/** The Savanna Bow: what it does at each Tough As Nails temperature. */
	public static final class SavannaBowOptions {
		/** Draw speed (1 = a normal bow; under 1 slower). */
		public double freezingDraw = 0.6;
		public double coldDraw = 0.8;
		public double neutralDraw = 1.0;
		public double hotDraw = 1.3;
		public double burningDraw = 1.6;
		/** Arrows each shot, Freezing and Cold (one arrow used; the others can't be picked up). */
		public int freezingArrows = 3;
		public int coldArrows = 2;
		/** Degrees between the arrows of one shot. */
		public double spreadDegrees = 8.0;
		/** Cold: Slowness on hit. */
		public int slownessSeconds = 3;
		public int slownessLevel = 2;
		/** Neutral: enemies an arrow passes through. */
		public int neutralPierce = 1;
		/** Hot and Burning: ticks of burn damage on hit (one a second). */
		public int hotBurnTicks = 2;
		public int burningBurnTicks = 4;
		/** Damage of its arrows before speed (a normal bow's are 2). */
		public double arrowDamage = 2.5;
	}

	/** Freezing (the Savanna Bow while Freezing): first a mob is rooted in ice, then a second hit encases it. */
	public static final class IceBoundOptions {
		/** The first hit: rooted, can't move or act. */
		public int rootTicks = 25;
		/** How long after the first hit a second one still encases the mob. */
		public int chillTicks = 120;
		/** The second hit: encased in a block of ice. */
		public int encaseTicks = 80;
		/** The next hit on an encased mob does this much and breaks it out. */
		public double shatterMultiplier = 1.5;
	}

	/** The Vision Dash ability scroll. */
	public VisionDashOptions visionDash = new VisionDashOptions();

	public static final class VisionDashOptions {
		/** How far the dash goes, in blocks (less if a wall is in the way). */
		public double distance = 4.0;
		/** Invulnerable for this long from the dash. */
		public int invulnerableTicks = 8;
		public double cooldownSeconds = 6.0;
		/** The vision left behind: how long it lasts and how far it draws mobs from. */
		public double visionSeconds = 10.0;
		public double lureRadius = 16.0;
	}

	/** The alchemy station: the Distillation Machine and the Mixing Cauldron. */
	public AlchemyOptions alchemy = new AlchemyOptions();

	public static final class AlchemyOptions {
		/** A Distillation Machine modifier slot counts with this much redstone (duration) or Luminescence (potency) in it. */
		public int redstonePerSlot = 12;
		public int luminescencePerSlot = 6;
		/** Each redstone slot adds this many seconds; each Luminescence slot this much strength (0.125 = 12.5%). */
		public int secondsPerRedstoneSlot = 30;
		public double potencyPerLuminescenceSlot = 0.125;
		/** Mushroom Samples needed for 1 to 8 modifier slots. */
		public int[] sampleCosts = {3, 6, 9, 12, 18, 24, 30, 42};
		/** Spores a concentrate costs: sporeBase × sporeGrowth ^ slots used, rounded up. */
		public double sporeBase = 50.0;
		public double sporeGrowth = 1.2;
		/** Mixing Cauldron: share of each effect's duration a blend keeps, for 2, 3, 4 and 5 potions. */
		public double[] blendKeeps = {0.40, 0.45, 0.50, 0.55};
		/** Spores per potion to blend them. */
		public int blendSporesPerPotion = 20;
	}

	public GiantMushroomOptions giantMushrooms = new GiantMushroomOptions();

	/** Giant mushrooms: the cap (hoe, sprouts) and stem (axe, layer by layer) minigames. 20 ticks = 1 second. */
	public static final class GiantMushroomOptions {
		/**
		 * Cap blocks: vanilla hardness. A hoe takes 30 × hardness / hoe speed ticks per break: iron 8,
		 * diamond and better 6 (the floor below), stone 12, wood 24, a bare hand 48.
		 */
		public float capHardness = 1.6f;
		/** No hoe, enchantment or effect breaks a cap block faster than this. */
		public int capMinBreakTicks = 6;
		/** A hoe carves: each break takes this many cap blocks (the one hit and its nearest neighbours), by hoe. */
		public HoeBlocks hoeBlocks = new HoeBlocks();
		/** Once only this share of the cap is left, the rest falls apart. 0 = never. */
		public double capCollapseBelow = 0.2;
		/** Stem blocks in the active (top) layer: an axe takes 30 × hardness / axe speed ticks (iron 7.5, wood 22.5). */
		public float stemHardness = 1.5f;
		public int stemMinBreakTicks = 4;
		/**
		 * Mushroom break power of an axe (any but the Mushroom Chopper): a break on the active layer takes this many of
		 * that layer's blocks, the one hit and the nearest others (5 = the four beside it). 1 = one at a time.
		 */
		public int axeBreakPower = 5;
		/** How fast the stem's other layers (and all of it while any cap is left) mine, next to the active layer. */
		public double inactiveLayerSpeed = 0.05;
		/** How long a sprout waits before it bursts. */
		public int sproutFuseTicks = 40;
		/** Once you start on the cap, the first sprout comes after this long, then one every min–max ticks. */
		public int firstSproutTicks = 40;
		public int sproutIntervalMinTicks = 60;
		public int sproutIntervalMaxTicks = 90;
		/** Most sprouts on one cap at a time. */
		public int maxSprouts = 2;
		/** Sprouts grow on top of the cap within this many blocks of the player mining. */
		public double sproutRadius = 5.0;
		/** Sprouts keep coming this long after the last hit on the cap. */
		public int engagedTicks = 60;
		/** A burst throws everything within this radius outward, away from the stem. */
		public double burstRadius = 4.0;
		public double burstPush = 1.4;
		public double burstLift = 0.7;
		/** Cap blocks a burst grows back (the missing ones nearest the sprout). They're blighted: no drops, no spores. */
		public int burstRegrowBlocks = 4;
		/** Spores a player gets for each cap or stem block they harvest (a count on the player, not an item). */
		public int sporesMin = 5;
		public int sporesMax = 7;
	}

	/**
	 * Cap blocks one hoe break takes, by the hoe's material. A hoe from another mod goes by its mining
	 * speed: under 4 → wood, under 6 → stone, under 8 → iron, under 9 → diamond, else netherite.
	 */
	public static final class HoeBlocks {
		public int wood = 1;
		public int gold = 2;
		public int stone = 2;
		public int copper = 2;
		public int iron = 3;
		public int diamond = 4;
		public int netherite = 5;
	}

	/** A number with one value for Icy armour and a stronger one for Frozen. */
	public static final class Tiered {
		public double icy;
		public double frozen;

		public Tiered() {}

		public Tiered(double icy, double frozen) {
			this.icy = icy;
			this.frozen = frozen;
		}
	}

	/** The config, loaded on first use. Lock-free once loaded, so hot paths can read options live instead of caching them. */
	public static FrostboundConfig get() {
		FrostboundConfig config = instance;
		if (config != null) {
			return config;
		}
		synchronized (FrostboundConfig.class) {
			if (instance == null) {
				instance = load(FabricLoader.getInstance().getConfigDir().resolve(Frostbound.MOD_ID + ".json"));
			}
			return instance;
		}
	}

	/** Writes the config back to its file, for the options that can be changed in game (the campfire ring). */
	public static synchronized void save() {
		write(get(), FabricLoader.getInstance().getConfigDir().resolve(Frostbound.MOD_ID + ".json"));
	}

	private static void write(FrostboundConfig config, Path file) {
		try (Writer writer = Files.newBufferedWriter(file)) {
			GSON.toJson(config, writer);
		} catch (IOException e) {
			Frostbound.LOGGER.warn("Could not write {}", file, e);
		}
	}

	private static FrostboundConfig load(Path file) {
		FrostboundConfig config = new FrostboundConfig();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				FrostboundConfig read = GSON.fromJson(reader, FrostboundConfig.class);
				if (read != null) {
					config = read;
				}
				if (config.modules == null) {
					config.modules = new Modules();
				}
				if (config.environment == null) {
					config.environment = new Environment();
				}
				if (config.goats == null) {
					config.goats = new Goats();
				}
				if (config.campfire == null) {
					config.campfire = new CampfireOptions();
				}
				if (config.christmas == null) {
					config.christmas = new ChristmasOptions();
				}
				if (config.christmas.presents == null) {
					config.christmas.presents = new Presents();
				}
				if (config.iceBalls == null) {
					config.iceBalls = new IceBalls();
				}
				if (config.conductivity == null) {
					config.conductivity = new ConductivityOptions();
				}
				if (config.habanero == null) {
					config.habanero = new HabaneroOptions();
				}
				if (config.insulation == null) {
					config.insulation = new InsulationOptions();
				}
				if (config.frostTiers == null) {
					config.frostTiers = new FrostTierOptions();
				}
				if (config.frostBonuses == null) {
					config.frostBonuses = new FrostBonusOptions();
				}
				config.frostBonuses.fillMissing();
				if (config.alphaWolf == null) {
					config.alphaWolf = new AlphaWolfOptions();
				}
				if (config.alphaWolf.callOfThePack == null) {
					config.alphaWolf.callOfThePack = new CallOfThePack();
				}
				if (config.alphaWolf.drainingBite == null) {
					config.alphaWolf.drainingBite = new DrainingBite();
				}
				if (config.alphaWolf.enrage == null) {
					config.alphaWolf.enrage = new Enrage();
				}
				if (config.alphaWolf.pounce == null) {
					config.alphaWolf.pounce = new Pounce();
				}
				if (config.alphaWolf.charge == null) {
					config.alphaWolf.charge = new Charge();
				}
				if (config.alphaWolf.den == null) {
					config.alphaWolf.den = new Den();
				}
				if (config.alphaWolf.hunting == null) {
					config.alphaWolf.hunting = new Hunting();
				}
				if (config.alphaWolf.pincer == null) {
					config.alphaWolf.pincer = new Pincer();
				}
				if (config.packInstinct == null) {
					config.packInstinct = new PackInstinctOptions();
				}
				if (config.lifeSteal == null) {
					config.lifeSteal = new LifeStealOptions();
				}
				if (config.markOfThePack == null) {
					config.markOfThePack = new MarkOfThePackOptions();
				}
				if (config.giantMushrooms == null) {
					config.giantMushrooms = new GiantMushroomOptions();
				}
				if (config.giantMushrooms.hoeBlocks == null) {
					config.giantMushrooms.hoeBlocks = new HoeBlocks();
				}
				if (config.dryCaves == null) {
					config.dryCaves = new DryCavesOptions();
				}
				if (config.caveGear == null) {
					config.caveGear = new CaveGearOptions();
				}
				if (config.caveGear.netherBlade == null) {
					config.caveGear.netherBlade = new NetherBladeOptions();
				}
				if (config.caveGear.savannaBow == null) {
					config.caveGear.savannaBow = new SavannaBowOptions();
				}
				if (config.caveGear.iceBound == null) {
					config.caveGear.iceBound = new IceBoundOptions();
				}
				if (config.visionDash == null) {
					config.visionDash = new VisionDashOptions();
				}
				if (config.alchemy == null) {
					config.alchemy = new AlchemyOptions();
				}
				AlchemyOptions fresh = new AlchemyOptions();
				if (config.alchemy.sampleCosts == null || config.alchemy.sampleCosts.length < 8) {
					config.alchemy.sampleCosts = fresh.sampleCosts;
				}
				if (config.alchemy.blendKeeps == null || config.alchemy.blendKeeps.length < 4) {
					config.alchemy.blendKeeps = fresh.blendKeeps;
				}
			} catch (IOException | JsonParseException e) {
				Frostbound.LOGGER.error("Could not read {}, using defaults", file, e);
				return config;
			}
		}
		write(config, file);
		return config;
	}
}
