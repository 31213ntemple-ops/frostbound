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
		/** Chance per melee hit that it arcs, and per shocked mob that it arcs on (0.1 = 10%; 0 turns it off). */
		public float chance = 0.1f;
		/** The first arc's damage as a multiple of the hit's damage (0.9 = 90%)... */
		public float damageMultiplier = 0.9f;
		/** ...less this much for every link further down the chain (0.05: 90%, 85%, 80%...), never under 5%. */
		public float chainFalloff = 0.05f;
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
		/** The Alpha's health (200 = 100 hearts; phase 1 hardly touches it, the duel and after are what it's for), bite damage (2 = one heart, before armour) and size. */
		public double health = 200.0;
		public double damage = 5.0;
		public double scale = 1.5;
		/** Each pack wolf's health and bite damage. */
		public double packWolfHealth = 12.0;
		public double packWolfDamage = 3.0;
		/** Wolves in a new pack, counting the Alpha, and the most the Alpha can ever lead at once. */
		public int initialPackSize = 11;
		public int maxPackSize = 15;
		/** How many pack wolves may lunge at once; the rest circle and wait their turn (the Alpha lunges on its own). */
		public int simultaneousAttackers = 3;
		/** Ticks (20 = 1 s) a wolf crouches and growls before it lunges, so the bite can be seen coming. */
		public int lungeWindupTicks = 14;
		/**
		 * The fight's three phases: the two hitches on the boss bar, as shares of the Alpha's health,
		 * highest first (0.66 = two thirds). Damage stops at a hitch, so no hit skips a phase; reaching
		 * one starts the next phase.
		 */
		public double[] phaseHitches = {0.66, 0.33};
		/** Below this share of its health (0.5 = half) the Alpha is Bloodied: it roars, speeds up and starts to Charge. */
		public double bloodiedBelow = 0.5;
		/** Movement speed bonus while Bloodied (0.15 = 15% faster). */
		public double bloodiedSpeedBonus = 0.15;
		/** Seconds between the Alpha's big moves (Pounce, Charge), before and after it's Bloodied. */
		public double moveIntervalSeconds = 4.5;
		public double bloodiedMoveIntervalSeconds = 3.0;
		public Pounce pounce = new Pounce();
		public Charge charge = new Charge();
		public DrainingBite drainingBite = new DrainingBite();
		public Enrage enrage = new Enrage();
		public Den den = new Den();
		public Hunting hunting = new Hunting();
		public Pincer pincer = new Pincer();
		public PhaseOne phaseOne = new PhaseOne();
		public PhaseTwo phaseTwo = new PhaseTwo();
		public PhaseThree phaseThree = new PhaseThree();
		public Regen regen = new Regen();
		public ShieldRip shieldRip = new ShieldRip();
	}

	/**
	 * Phase 3, the Siphon. The ring breaks and the pack kneels; one by one the Alpha calls them in (a
	 * wolf every releaseIntervalSeconds, walking at walkSpeed), and each that reaches it is drained over
	 * drainTicks (its colour fades to ash, a crimson stream pours into the Alpha's jaws) and crumbles. The
	 * pack is mortal now: kill a wolf on its way in, or even mid-drain, and the Alpha gets nothing from it.
	 * Nothing hurts the Alpha while it feeds (at most maxSeconds). Each wolf it drains makes it bigger
	 * and stronger for the final duel (per wolf: stackScale more size, stackDamage more bite damage and
	 * stackHitShare more from its big moves, stackSpeed more speed, stackInterval shorter between big
	 * moves, stackToughness less damage taken, never under minDamageTaken).
	 */
	public static final class PhaseThree {
		public double firstReleaseSeconds = 2.0;
		public double releaseIntervalSeconds = 1.6;
		public double walkSpeed = 0.9;
		public int drainTicks = 40;
		public double queueRadius = 3.6;
		public double maxSeconds = 45.0;
		public double stackScale = 0.04;
		public double stackDamage = 1.0;
		public double stackHitShare = 0.06;
		public double stackSpeed = 0.03;
		public double stackInterval = 0.05;
		public double stackToughness = 0.03;
		public double minDamageTaken = 0.3;
	}

	/**
	 * Untouched for a while, a wolf licks its wounds: no damage for delaySeconds and it heals this much a
	 * second (the Alpha never past the top of its phase). Downed and sleeping wolves don't.
	 */
	public static final class Regen {
		public double delaySeconds = 8.0;
		public double packPerSecond = 1.0;
		public double alphaPerSecond = 2.0;
	}

	/**
	 * Shield Rip: hold a shield up at a pack wolf in front of you and its bite comes for the rim instead
	 * (head twisted, jaw wide, teeth glinting): it tears the guard down for shieldTicks and the bite
	 * lands. One at a time across the pack, every cooldownSeconds at most.
	 */
	public static final class ShieldRip {
		public double cooldownSeconds = 8.0;
		public int shieldTicks = 100;
		/** How recently (ticks) the prey must have been blocking for the bite to go for the shield. */
		public int blockedWithinTicks = 30;
	}

	/**
	 * Phase 2, the duel. After an intermission (the pack gets up and takes the ring, the Alpha walks out
	 * and roars) the pack holds a ring round the den and the Alpha fights alone. The ring wolves can't be
	 * hurt and bite anyone who comes within guardRange; step outside the ring and the Alpha heals; arrows
	 * glance off it.
	 */
	public static final class PhaseTwo {
		public double intermissionSeconds = 8.0;
		/** Share of damage the Alpha takes from phase 2 on (0.6 = 60%): its hide is up. */
		public double duelDamageTaken = 0.6;
		/** Seconds between its big moves in the duel, before and after it's Bloodied; ticks between its bites. */
		public double moveIntervalSeconds = 2.5;
		public double bloodiedMoveIntervalSeconds = 1.8;
		public int lungeCooldownTicks = 20;
		/** How close it paces round you between attacks (blocks). */
		public double circleRadius = 3.5;
		/** The duel's Pounce: its tell, and how long it stands winded after a single one. */
		public int pounceWindupTicks = 18;
		public int pounceRecoverTicks = 14;
		/** How far out the ring is from the den's centre (inside the wall, outside the pillars). */
		public double ringRadius = 13.0;
		public double guardRange = 3.0;
		/** Each ring wolf paces this share of the gap to its neighbours, back and forth, so the ring never stands still. */
		public double guardPace = 0.35;
		public int guardWindupTicks = 12;
		public int guardCooldownTicks = 30;
		/** Outside the ring for outsideGraceTicks, the Alpha heals outsideHealPerSecond (never past the first hitch). */
		public int outsideGraceTicks = 10;
		public double outsideHealPerSecond = 6.0;
		/** Its bite comes as a combo of comboBites, comboGapTicks apart. */
		public int comboBites = 2;
		public int bloodiedComboBites = 3;
		public int comboGapTicks = 6;
		/** After a Pounce lands it may go again at once (shorter tell); the last one leaves it winded for longer. */
		public double pounceChainChance = 0.4;
		public double bloodiedPounceChainChance = 0.7;
		public int chainWindupTicks = 13;
		public int chainRecoverTicks = 24;
		/** Prowl: it runs the inside of the ring for up to prowlTicks, then pounces from there (a shorter tell). */
		public double prowlCooldownSeconds = 8.0;
		public int prowlTicks = 50;
		public int prowlWindupTicks = 14;
		/** Charge before it's Bloodied, this share of its big moves at range. */
		public double chargeChance = 0.3;
		/**
		 * Maul, up close: it rears up (frost on its forepaws, a red ring where it will land, which stops
		 * maulLockTicks before) and slams both paws down. A raised shield is broken (shieldRip.shieldTicks)
		 * and takes maulBlockedShare of the damage; anyone else in the ring takes it all. It has its own
		 * cooldown (not the other big moves'), and comes at once at someone hiding behind a shield.
		 */
		public double maulRange = 5.5;
		public int maulWindupTicks = 15;
		public int maulLockTicks = 5;
		public double maulRadius = 1.8;
		public double maulDamage = 7.0;
		public double maulBlockedShare = 0.5;
		public double maulCooldownSeconds = 3.5;
		public int maulRecoverTicks = 20;
	}

	/**
	 * Phase 1, the pack: the Alpha stays on its dais giving orders and howling, and the fight is about
	 * bringing down every wolf it started with. They don't die: they go down, hurt, and get back up when
	 * phase 2 starts. Each one down takes its share of the bar to the first hitch.
	 */
	public static final class PhaseOne {
		/** Share of damage the Alpha takes in phase 1 (0.1 = a tenth): enough to break off a howl, never the way through. */
		public double alphaDamageTaken = 0.1;
		/** The howl: seconds into the fight before the first, between them, and how long it sits and howls before the pack answers. */
		public double firstHowlSeconds = 10.0;
		public double howlIntervalSeconds = 22.0;
		public double howlWindupSeconds = 3.5;
		/** Damage (before alphaDamageTaken) the Alpha has to take during the howl to cut it off, and the wait before it tries again. */
		public double howlInterruptDamage = 8.0;
		public double interruptedRetrySeconds = 12.0;
		/** An answered howl heals every standing wolf this much for each wolf standing, and summons this many (never more than maxSummoned alive at once). */
		public double healPerWolf = 0.5;
		public int wolvesPerHowl = 2;
		public int maxSummoned = 4;
		/** Summoned wolves: frost-pale, not needed to end the phase, and gone when phase 2 starts. */
		public double summonedHealth = 8.0;
		/** Rebuff: stand within rebuffRange of the Alpha for rebuffAfterTicks and it snarls (rebuffWindupTicks) and swats you away. */
		public double rebuffRange = 3.5;
		public int rebuffAfterTicks = 15;
		public int rebuffWindupTicks = 14;
		public double rebuffDamage = 2.0;
		public double rebuffKnockback = 1.6;
		public int rebuffCooldownTicks = 50;
		/**
		 * Close the Ring: the Alpha barks and every wolf round you crouches while a ring on the ground
		 * closes in on you; it stops following you lockTicks before they all leap at once. Anyone still
		 * within radius of its centre takes damage once; then the wolves stand winded for recoverTicks.
		 */
		public double ringFirstSeconds = 12.0;
		public double ringIntervalSeconds = 16.0;
		public int ringWindupTicks = 24;
		public int ringLockTicks = 8;
		public double ringDamage = 6.0;
		public double ringRadius = 1.6;
		public int ringRecoverTicks = 24;
		public int ringMinWolves = 3;
		/**
		 * Hamstring: a bite from right behind you (a belly-low crouch and a deep snarl first) latches on:
		 * Slowness (slownessLevel) for holdTicks or until you hit the wolf, and the next wolf is sent at
		 * once. One at a time across the pack, every cooldownSeconds at most.
		 */
		public double hamstringCooldownSeconds = 7.0;
		public int hamstringHoldTicks = 30;
		public int hamstringSlownessLevel = 3;
		/** Pull Down: a wolf leaps up to prey standing up to this many blocks above it, knocking it off. */
		public double pullDownMaxHeight = 4.5;
		public double pullDownKnockback = 1.0;
		/**
		 * The pack attacks as a group of assaultSize (the wolves nearest you, topped up from the rest as
		 * they go down); the others hold a wider flank, flankRadius out, and only bite someone who comes
		 * within flankBiteRange of them.
		 */
		public int assaultSize = 5;
		public double flankRadius = 8.5;
		public double flankBiteRange = 3.5;
		/** With this many required wolves left standing they get desperate: bites come this much sooner and they won't be stared down. */
		public int lastWolves = 2;
		public double lastWolvesCooldown = 0.5;
	}

	/** How the pack hunts as one: surrounding you first, then biting from where you aren't looking. */
	public static final class Hunting {
		/** Seconds a pack spends spreading out round new prey before the first bite. */
		public double encircleSeconds = 1.5;
		/** Pack wolves circle this far out (blocks), evenly spaced; the Alpha paces outside the ring. */
		public double ringRadius = 4.5;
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

	public WetCavesOptions wetCaves = new WetCavesOptions();

	/**
	 * Wet Forested Caves: the cavern itself (living trees, monoliths, the altar, its weather), the living trees' own
	 * mobs, Entrapment, the Piglin Commander and the Spiked Gloves. 20 ticks = 1 second.
	 */
	public static final class WetCavesOptions {
		/** The biome and its caverns generate in new chunks (needs a restart; generated chunks keep what they have). */
		public boolean generate = true;
		/** Tough As Nails temperature anywhere in the caves: ICY, COLD, NEUTRAL, WARM or HOT. */
		public String temperature = "NEUTRAL";
		/** Cave centres are looked for one per square region this many blocks across (fewer, bigger gaps: raise it). */
		public int regionSize = 768;
		/** Weather: how long the clear spells last (a random length between the two), then cloud, then rain. */
		public int clearMinTicks = 6000;
		public int clearMaxTicks = 14000;
		public int cloudMinTicks = 1800;
		public int cloudMaxTicks = 3600;
		public int rainMinTicks = 1600;
		public int rainMaxTicks = 4000;
		/** The chance a cloudy spell turns to rain (else it clears). */
		public double rainChance = 0.6;

		/** Entrapment: how much slower you are (0.3 = 30%), blocks moved per bite, and each bite's damage (more a level). */
		public double entrapmentSlowness = 0.3;
		public double entrapmentStrainPerHurt = 3.0;
		public float entrapmentDamage = 1.0f;
		/** Entrapping (the enchantment): chance a hit entraps, per level (0.05: 5/10/15%), and for how long. */
		public double entrappingChancePerLevel = 0.05;
		public int entrappingTicks = 30;

		/**
		 * How fast each of the trees' mobs walks (a zombie is 0.23, a skeleton 0.25, a sprinting player about 0.13 × 2.5).
		 * They're all a little quicker than the vanilla mob they're built on.
		 */
		public double zombieSpeed = 0.27;
		public double skeletonSpeed = 0.29;
		public double forestlingSpeed = 0.25;
		public double huskSpeed = 0.28;
		public double cryptidSpeed = 0.32;
		public double sonSpeed = 0.23;
		public double discipleSpeed = 0.29;
		public double exaltedSpeed = 0.33;

		/** Overgrown Zombie: the glyph throw's tell, recovery, how far off to the side it lands, how long it lasts. */
		public int glyphTellTicks = 20;
		public int glyphRecoveryTicks = 16;
		public double glyphThrowDistance = 5.0;
		public int glyphLifetimeTicks = 3600;

		/** Forestling: the distance it keeps, its hops (speed sideways, lift, time between), its spit and the seed pod. */
		public double forestlingKeepAway = 8.0;
		public double forestlingHopSpeed = 0.62;
		public double forestlingHopLift = 0.62;
		public int forestlingHopCooldownTicks = 30;
		public int forestlingSpitTellTicks = 14;
		public int forestlingSpitCooldownTicks = 50;
		public double forestlingSeedSpeed = 0.42;
		public int forestlingSeedEntrapTicks = 80;

		/** Cryptic Husk: the split's tell and how far apart the three stand. */
		public int huskSplitTellTicks = 24;
		public double huskSplitRadius = 2.5;

		/** Archaic Cryptid: the dash (range, tell, speed, recovery, time between) and the invisibility a hit gives it. */
		public double cryptidDashRange = 10.0;
		public int cryptidDashTellTicks = 16;
		public double cryptidDashSpeed = 1.15;
		public int cryptidDashRecoveryTicks = 16;
		public int cryptidDashCooldownTicks = 40;
		public int cryptidHitInvisibleTicks = 20;
		/** Archaic Cryptid's ambush (once veiled): its tell, how high over you, how long it hangs, the recovery, time between. */
		public int cryptidAmbushTellTicks = 16;
		public double cryptidAmbushHeight = 5.0;
		public int cryptidHangTicks = 24;
		public int cryptidAmbushRecoveryTicks = 20;
		public int cryptidAmbushCooldownTicks = 120;
		/** Damage taken while it hangs in the air (1.2 = 20% more), and how long its arrow entraps. */
		public float cryptidAirborneDamage = 1.2f;
		public int cryptidArrowEntrapTicks = 60;

		/** Son of the Forest: shield (how close you must be for it to raise it, how long an axe puts it down). */
		public double sonShieldRange = 5.0;
		public int sonShieldDisabledTicks = 100;
		/** Son of the Forest: further than this, it takes up its crossbow (and the axe back within this less 2). */
		public double sonCrossbowRange = 7.0;
		public int sonCrossbowChargeTicks = 24;
		/** Son of the Forest: the armour breaking (the tell before its second half). */
		public int sonShedTellTicks = 24;
		/** Son of the Forest's Rush: ranges it starts from, tell, speed, how far, what a hit does, the stun and shield after a miss. */
		public double sonRushMinRange = 4.0;
		public double sonRushRange = 14.0;
		public int sonRushTellTicks = 24;
		public double sonRushSpeed = 0.65;
		public double sonRushDistance = 12.0;
		public float sonRushDamage = 7.0f;
		public double sonRushKnockback = 1.8;
		public int sonRushSlowTicks = 60;
		public int sonRushStunTicks = 40;
		public int sonRushMissShieldTicks = 100;
		public int sonRushCooldownTicks = 120;

		/** Ancient Disciple: how high it hovers, the glyph's tell, size and damage, then the drained and recharge times. */
		public double discipleHoverHeight = 3.5;
		public int discipleGlyphTellTicks = 30;
		public int discipleGlyphRadius = 8;
		public float discipleGlyphDamage = 10.0f;
		public int discipleDrainedTicks = 60;
		public int discipleRechargeTicks = 20;

		/** Exalted Cryptid: echoes a dash makes (and with the anchor up), the most about at once. */
		public int exaltedEchoes = 3;
		public int exaltedAnchoredEchoes = 5;
		public int exaltedMaxEchoes = 5;
		/** Exalted Cryptid's dash: range, how far round you the bodies stand, tell, speed, the tick the bodies swap, recovery, time between. */
		public double exaltedDashRange = 14.0;
		public double exaltedDashRadius = 5.5;
		public int exaltedDashTellTicks = 20;
		public double exaltedDashSpeed = 1.25;
		public int exaltedSwapTick = 3;
		public int exaltedDashRecoveryTicks = 16;
		public int exaltedDashCooldownTicks = 70;
		/** Echoes fade this long after a dash (unless the anchor stands). */
		public int exaltedEchoLingerTicks = 20;
		/** The anchor: sent out at this share of health, its running speed (a multiplier). */
		public float exaltedAnchorHealth = 0.66f;
		public double exaltedAnchorSpeed = 1.45;

		/** Piglin Commander: speed (a sprinting player is about 0.13 × 2.5), the call's tell, crossbow range. */
		public double commanderSpeed = 0.33;
		public int commanderRallyTellTicks = 24;
		public double commanderCrossbowRange = 9.0;

		/** Spiked Gloves: armour, and the thorns damage (a random whole number between the two) on whatever hits you from behind. */
		public double glovesArmor = 4.0;
		public int glovesThornsMin = 1;
		public int glovesThornsMax = 4;
	}

	/** Items that lead the way to places: the Wayward Spores (Dry Forested Caves) and the Bone Compass (an Alpha's den). */
	public LocatorOptions locators = new LocatorOptions();

	public static final class LocatorOptions {
		/**
		 * Wayward Spores: how far they sense a cave, in blocks each way along x and z (6000 = a 12,000 × 12,000 square
		 * round you). Height doesn't count: standing over a cave is like standing in it.
		 */
		public int sporeRange = 6000;
		/**
		 * Distances (blocks, nearest point of a cave) for growth stages 1 to 5: within the first the spores wake (stage 1),
		 * within the last they're fully grown (you're over the cave, or right by it). Beyond the first, or no cave: stage 0.
		 */
		public int[] sporeStageDistances = {6000, 3000, 1200, 400, 48};
		/** The tendril grown from podzol: how many blocks long, and ticks between one block and the next. */
		public int tendrilLength = 12;
		public int tendrilTicksPerBlock = 3;
		/** Ticks before the spores can grow another tendril. */
		public int tendrilCooldownTicks = 100;
		/**
		 * Bone Compass: how far it looks for a den, in blocks (128640 = 201 spacings of the old 640-block den grid). Dens
		 * only go out as far as their last ring (worldgen/structure_set/wolf_dens.json), so this rarely matters.
		 */
		public double compassRange = 128640;
		/** Bone Compass: damage it deals while held in either hand (1 = half a heart), and how often. Ignores armour. */
		public float compassDamage = 1.0f;
		public int compassDamageIntervalTicks = 60;
		/** Bone Compass: time it spends searching per server tick (milliseconds), and how long before it searches again after finding nothing. */
		public double compassSearchMillisPerTick = 4.0;
		public int compassRetryTicks = 600;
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

	public LivingTreeOptions livingTrees = new LivingTreeOptions();

	public AltarOptions altar = new AltarOptions();

	/** The Altar of the Ancients: what each proficiency level takes. */
	public static final class AltarOptions {
		/**
		 * The offering for each level, in order (the first is level 1): item id → how many. Sharp but manageable: 48 living
		 * wood to start. Ancient fragments drop from the trees' own mobs (to come).
		 */
		public java.util.List<java.util.Map<String, Integer>> tiers = defaultTiers();
		/** How far from the altar (blocks, eyes to its middle) you can offer, take back, or make the offering. */
		public double reach = 6.0;
		/**
		 * Sneak-uses closer together than this (ticks) are ignored, and holding use does nothing more after the first:
		 * otherwise a held click laid a stack down and took it straight back.
		 */
		public int useCooldownTicks = 8;
		/**
		 * What the trees can wake at each proficiency level, in order (the first from the start, level 0; then what
		 * each level adds): entity ids. The altar's screen shows them; the pool joins them as the mobs arrive.
		 */
		public java.util.List<java.util.List<String>> awakens = defaultAwakens();
		/**
		 * How often the trees wake each level's mobs, by the level that unlocks them (the first is level 0): every mob of
		 * that level gets this weight in the pool, so the lower levels stay the more common.
		 */
		public java.util.List<Integer> tierWeights = new java.util.ArrayList<>(java.util.List.of(12, 6, 3, 2));
		/** Ritual residue each level brings (the first is level 1; the last goes on for any past the list). */
		public java.util.List<Integer> residuePerLevel = new java.util.ArrayList<>(java.util.List.of(3, 4, 5));
		/** The rites: the highest rank of Lure or Bounty a mob can have. */
		public int maxRiteRank = 3;
		/** Rank r of a rite costs r × this residue, r × riteWoodPerRank living wood and r × riteDropPerRank of the mob's own drop. */
		public int riteResiduePerRank = 1;
		public int riteWoodPerRank = 32;
		public int riteDropPerRank = 4;
		/** The mob's own drop the rites ask for (entity id → item id); anything not listed asks for ancient fragments. */
		public java.util.Map<String, String> riteDrops = new java.util.LinkedHashMap<>(java.util.Map.of(
				"frostbound:forestling", "frostbound:enchanted_vines"));
		/** Lure: a mob's weight in the trees' pool is multiplied by 1 + this × its rank. */
		public double lurePerRank = 0.5;

		private static java.util.List<java.util.List<String>> defaultAwakens() {
			return new java.util.ArrayList<>(java.util.List.of(
					new java.util.ArrayList<>(java.util.List.of("frostbound:overgrown_zombie", "frostbound:reclaimed_skeleton", "frostbound:forestling")),
					new java.util.ArrayList<>(java.util.List.of("frostbound:cryptic_husk", "frostbound:archaic_cryptid", "frostbound:son_of_the_forest")),
					new java.util.ArrayList<>(java.util.List.of("frostbound:ancient_disciple")),
					new java.util.ArrayList<>(java.util.List.of("frostbound:exalted_cryptid"))));
		}

		private static java.util.List<java.util.Map<String, Integer>> defaultTiers() {
			java.util.List<java.util.Map<String, Integer>> tiers = new java.util.ArrayList<>();
			java.util.Map<String, Integer> one = new java.util.LinkedHashMap<>();
			one.put("frostbound:living_wood", 48);
			java.util.Map<String, Integer> two = new java.util.LinkedHashMap<>();
			two.put("frostbound:living_wood", 128);
			two.put("frostbound:ancient_fragment", 8);
			java.util.Map<String, Integer> three = new java.util.LinkedHashMap<>();
			three.put("frostbound:living_wood", 256);
			three.put("frostbound:ancient_fragment", 24);
			tiers.add(one);
			tiers.add(two);
			tiers.add(three);
			return tiers;
		}
	}

	/**
	 * Living trees (the Wet Forested Caves' giant blue trees): their bark, mined with a pickaxe, and the node that guards it.
	 * 20 ticks = 1 second.
	 */
	public static final class LivingTreeOptions {
		/**
		 * Bark: vanilla hardness (needs a restart). A pickaxe takes 30 × hardness / its speed ticks, before the multipliers
		 * below: iron 12.5, diamond 9.4, wood 37.5.
		 */
		public float barkHardness = 2.5f;
		/** How fast bark mines while the node guarding it is whole (iron: about 83 ticks, 4 s). */
		public double protectedBarkSpeed = 0.15;
		/** How fast bark mines once its node is broken (iron: 5 ticks). */
		public double softBarkSpeed = 2.5;
		/**
		 * A node's toughness: each hit adds a pickaxe's mining speed (wood 2, stone 4, iron 6, diamond 8, netherite 9,
		 * gold 12; anything else 1; explosions their damage) until it reaches this. 30: iron 5 hits, diamond and netherite 4.
		 */
		public float nodeIntegrity = 30.0f;
		/** How long a node ruptures (swells, shudders, light spiralling in) before it bursts. The tell. */
		public int nodeRuptureTicks = 24;
		/** The light level a whole node casts on the block in front of it (0 for none). */
		public int nodeLight = 10;
		/** Breezes each broken node lets out (a random number from min to max). */
		public int nodeBreezesMin = 1;
		public int nodeBreezesMax = 2;
		/** Once the node breaks, the bark softens outward from it: this many blocks deeper every tick. */
		public int softenLayersPerTick = 1;
		/** The softening stops this far from the node (blocks), a backstop on top of following only its own region's bark. */
		public int softenReach = 64;

		/** The chance (0-1) that mining a block of a tree's living wood (its flesh) wakes something in the tree. */
		public double woodSpawnChance = 0.075;
		/**
		 * Whether what wakes is the miner's proficiency pool: every mob the Altar of the Ancients' levels they've reached
		 * unlock ({@code altar.awakens}, weighted by {@code altar.tierWeights} and their Lure rites).
		 */
		public boolean proficiencyPool = true;
		/** Extra mobs that can wake on top of the proficiency pool, entity id → weight (a data pack's, say). Mobs only. */
		public java.util.Map<String, Integer> woodSpawnPool = defaultWoodSpawnPool();
		/** At most this many woken mobs about per player; past it, mining wakes nothing more until some are killed. */
		public int maxAwakePerPlayer = 3;
		/** How long a woken mob stirs in the hole it was mined out of (the tell) before it dives into the wood. */
		public int stirTicks = 24;
		/** Then it flies out on an arc this many blocks over the higher end (plus half a block a block it goes sideways)... */
		public double arcRise = 4.0;
		/** ...at this speed along it (blocks a tick), the flight taking arcMinTicks to arcMaxTicks. */
		public double arcSpeed = 0.3;
		public int arcMinTicks = 36;
		public int arcMaxTicks = 70;
		/** It lands on open ground outside the tree within this many blocks (sideways) of where it woke... */
		public int landingReach = 16;
		/** ...best this far out (out in the open, not against the trunk)... */
		public double landingDistance = 8.0;
		/** ...with this much room on every side of it (blocks) and a block over its head. */
		public double landingRoom = 1.0;
		/** How long it glows once it's out, and every time it's pinged. */
		public int glowTicks = 80;
		/** Not hurt for this long, it pings its miner again (a glow, a call from its direction, a light over it). */
		public int pingTicks = 300;
		/** How fast grown living wood mines while you have Unrest (a woken mob of yours is still about). */
		public double unrestWoodSpeed = 0.25;

		/** Empty: the trees' own mobs come through the proficiency pool. */
		private static java.util.Map<String, Integer> defaultWoodSpawnPool() {
			return new java.util.LinkedHashMap<>();
		}

		/**
		 * The pool's placeholders from before the trees had mobs of their own (zombies, skeletons and spiders, at exactly
		 * these weights). Config files written back then still list them, which woke vanilla mobs from the wood: they're
		 * taken out on load. Anything else in the pool (a data pack's or a player's own) stays.
		 */
		static final java.util.Map<String, Integer> OLD_PLACEHOLDERS = java.util.Map.of(
				"minecraft:zombie", 4, "minecraft:skeleton", 3, "minecraft:spider", 2);

		public static void dropOldPlaceholders(java.util.Map<String, Integer> pool) {
			OLD_PLACEHOLDERS.forEach((id, weight) -> pool.remove(id, weight));
		}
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
				double[] hitches = config.alphaWolf.phaseHitches;
				if (hitches == null || hitches.length != 2 || !(hitches[0] < 1.0 && hitches[0] > hitches[1] && hitches[1] > 0.0)) {
					config.alphaWolf.phaseHitches = new AlphaWolfOptions().phaseHitches;
				}
				if (config.alphaWolf.phaseOne == null) {
					config.alphaWolf.phaseOne = new PhaseOne();
				}
				if (config.alphaWolf.phaseThree == null) {
					config.alphaWolf.phaseThree = new PhaseThree();
				}
				if (config.alphaWolf.phaseTwo == null) {
					config.alphaWolf.phaseTwo = new PhaseTwo();
				}
				if (config.alphaWolf.regen == null) {
					config.alphaWolf.regen = new Regen();
				}
				if (config.alphaWolf.shieldRip == null) {
					config.alphaWolf.shieldRip = new ShieldRip();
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
				if (config.livingTrees == null) {
					config.livingTrees = new LivingTreeOptions();
				}
				if (config.altar == null) {
					config.altar = new AltarOptions();
				}
				if (config.altar.tiers == null) {
					config.altar.tiers = AltarOptions.defaultTiers();
				}
				if (config.altar.awakens == null) {
					config.altar.awakens = AltarOptions.defaultAwakens();
				}
				AltarOptions altarDefaults = new AltarOptions();
				if (config.altar.tierWeights == null) {
					config.altar.tierWeights = altarDefaults.tierWeights;
				}
				if (config.altar.residuePerLevel == null) {
					config.altar.residuePerLevel = altarDefaults.residuePerLevel;
				}
				if (config.altar.riteDrops == null) {
					config.altar.riteDrops = altarDefaults.riteDrops;
				}
				if (config.livingTrees.woodSpawnPool == null) {
					config.livingTrees.woodSpawnPool = new java.util.LinkedHashMap<>();
				}
				LivingTreeOptions.dropOldPlaceholders(config.livingTrees.woodSpawnPool);
				if (config.wetCaves == null) {
					config.wetCaves = new WetCavesOptions();
				}
				if (config.dryCaves == null) {
					config.dryCaves = new DryCavesOptions();
				}
				if (config.locators == null) {
					config.locators = new LocatorOptions();
				}
				if (config.locators.sporeStageDistances == null || config.locators.sporeStageDistances.length < 5) {
					config.locators.sporeStageDistances = new LocatorOptions().sporeStageDistances;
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
