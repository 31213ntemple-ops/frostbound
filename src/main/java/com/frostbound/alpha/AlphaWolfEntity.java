package com.frostbound.alpha;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import org.joml.Vector3f;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.WolfVariants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Difficulty;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Alpha Wolf: a big black wolf with burning eyes that leads a pack (see {@link PackWolfEntity}).
 * It lives in a den (see den.WolfDenStructure) where the pack sleeps until one of them is attacked.
 * Spawned from its egg or with /summon it brings a roaming pack instead.
 *
 * Every move reads as tell → action → recovery (see {@link WolfAction} and {@link AlphaGoals}):
 *
 *  - <b>Bite</b> ({@link PackGoals.LungeGoal}): up close, a crouch and a growl, then a lunge.
 *  - <b>Pounce</b>: crouches with its rear up while a red ring marks where it will land (the ring
 *    follows you, then stops); leaps and slams down there, then stands winded.
 *  - <b>Call of the Pack</b>: sits back and howls with the whole pack joining in; hit it hard enough
 *    to cut it off, or the pack heals and reinforcements arrive.
 *  - <b>Bloodied</b> (below half health): it roars, throwing back anyone close, its eyes flare, it
 *    gets faster, and it starts to <b>Charge</b>: paws the ground while a pale line shows its path,
 *    then runs it. If the line ends at a wall or pillar, it runs into it and is stunned (and takes
 *    extra damage), so the den's pillars are cover worth using.
 *  - <b>Pincer</b>: barks an order, and two wolves on opposite sides of you crouch while pale lines
 *    show where each will land, then leap one after the other (see {@link AlphaGoals.PincerGoal}).
 *  - <b>Draining Bite</b> (any pack wolf; see {@link DrainingBite}) and <b>Enrage</b> ({@link #enrage}).
 *  - While it winds up or carries out a big move the pack gives it room ({@link #holdsPackBack}).
 *
 * It runs the hunt ({@link PackTactics}): on new prey the pack first spreads out round it
 * ({@link #beginHunt}), its wolves keep an even ring that turns round the prey together
 * ({@link #ringPoint}), and each bite goes to the wolf furthest behind where the prey is looking
 * ({@link #nextBiter}).
 *  - When it dies, the pack breaks: the rest scatter and vanish ({@link #breakUp}).
 *
 * A boss bar (white, red once Bloodied) shows its health and how many wolves it leads, to players
 * within {@link #BAR_RANGE} blocks while it's awake. It fills up as the Alpha wakes.
 *
 * The fight has three phases ({@link #phase}), split by two hitches on the bar ({@code phaseHitches},
 * drawn by the client, see {@link AlphaBar}). Damage stops at the next hitch, so no single hit skips a
 * phase, and reaching it starts the next phase.
 *
 * <b>Phase 1, the pack</b> ({@code phaseOne}): the Alpha keeps to its dais ({@link #post}) and fights
 * through its pack. It howls (heal the standing wolves, summon frost-pale ones that don't count; hit
 * it hard enough to cut it off), orders the Pincer and Close the Ring, and swats away anyone who
 * crowds it (Rebuff). It takes a tenth of the damage. Every wolf it started with has to be brought
 * down ({@link PackWolfEntity#goDown}); each one down takes its share of the bar to the first hitch
 * ({@link #phaseOneCeiling}), and the last one starts phase 2: the downed get up, the summoned vanish.
 *
 * <b>Phase 2, the duel</b> ({@code phaseTwo}): first an intermission ({@link #inIntermission}): the
 * Alpha howls, the pack gets up one by one and takes the ring, the Alpha walks out to the middle and
 * roars, and nothing can be hurt meanwhile. Then the pack holds a ring round the den ({@link #ringCenter},
 * {@link #ringGuardPoint}) and the Alpha fights alone: a two-bite combo, chained Pounces, the Prowl,
 * the Maul (breaks shields), and the Charge. Outside the ring it heals; arrows glance off it.
 *
 * <b>Phase 3, the Siphon</b> ({@code phaseThree}): the ring breaks and the pack kneels. One by one the
 * Alpha calls them in and drains them ({@link #tickSiphon}): their colour fades to ash while a crimson
 * stream pours into its jaws, and they crumble. The pack is mortal again, so the player can cut them
 * down on the way in. Nothing hurts the Alpha while it feeds. Each wolf it drains is a stack
 * ({@link #siphonStacks}): bigger, darker, crimson veins glowing through its coat, faster, harder-hitting
 * and tougher. Then the last duel, with every move it has.
 */
public class AlphaWolfEntity extends PackWolfEntity {
	/** How far the pack ranges from its Alpha, for counting it. */
	public static final double PACK_RANGE = 48.0;
	public static final double BAR_RANGE = 40.0;
	/** Distance at which a roaming Alpha nobody is near despawns (like any monster), taking its pack with it. */
	public static final double DESPAWN_RANGE = 128.0;
	/** Ticks the Alpha takes to get up: it lifts its head, stands and howls the pack awake. */
	public static final int WAKE_TICKS = 30;
	private static final Identifier BLOODIED_SPEED = Frostbound.id("alpha_bloodied_speed");
	private static final TrackedData<Boolean> BLOODIED = DataTracker.registerData(AlphaWolfEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	/** Phase 3: how many of its pack it has drained, and when it last fed (age), for the client's look and pulse. */
	private static final TrackedData<Integer> STACKS = DataTracker.registerData(AlphaWolfEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Integer> FED_AGE = DataTracker.registerData(AlphaWolfEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final Identifier STACK_SCALE = Frostbound.id("alpha_siphon_scale");
	private static final Identifier STACK_DAMAGE = Frostbound.id("alpha_siphon_damage");
	private static final Identifier STACK_SPEED = Frostbound.id("alpha_siphon_speed");
	// Small dust lives short: the strands stay thin threads rather than piling up into a cloud.
	private static final DustParticleEffect STREAM = new DustParticleEffect(new Vector3f(0.85f, 0.06f, 0.12f), 0.5f);
	private static final DustParticleEffect STREAM_DARK = new DustParticleEffect(new Vector3f(0.45f, 0.02f, 0.06f), 0.55f);
	private static final DustParticleEffect LIFE = new DustParticleEffect(new Vector3f(0.88f, 0.93f, 1.0f), 0.6f);

	private final ServerBossBar bossBar = new ServerBossBar(Text.translatable("entity.frostbound.alpha_wolf"),
			BossBar.Color.WHITE, BossBar.Style.PROGRESS);
	private final Set<PackWolfEntity> attackers = new HashSet<>();
	@Nullable
	private List<PackWolfEntity> packCache;
	private long packCacheTime = Long.MIN_VALUE;

	/** The fight's phase: 1, 2 or 3 ({@link #PHASES}), moved on by reaching a hitch on the bar. */
	private int phase = 1;
	/** Ticks of fighting before the next howl. */
	int callCooldown;
	boolean calling;
	boolean callInterrupted;
	private float callDamage;
	/** Ticks of fighting before the next big move (Pounce or Charge). */
	int moveCooldown;
	/** Whether its next big move is a Charge (only once Bloodied) rather than a Pounce. */
	boolean nextMoveIsCharge;
	/** It has just become Bloodied and will roar as soon as it's free to. */
	boolean pendingRoar;
	/** Walking back to its den to sleep. */
	boolean goingHome;
	/** The boss bar's shown fill (0–1); it fills up as the Alpha wakes rather than appearing full. */
	private float barFill = 1.0f;

	/** The hunt: each circling wolf's spot round the prey, recomputed every {@link #RING_UPDATE_TICKS}. */
	private final RingSlots assaultRing = new RingSlots();
	private final RingSlots flankRing = new RingSlots();
	/** Phase 1: the wolves pressing the attack (the rest hold the flank), and when that was last worked out. */
	private final Set<PackWolfEntity> assault = new HashSet<>();
	private long assaultTime = -1000L;

	/** One ring's spots round its prey, recomputed every {@link #RING_UPDATE_TICKS}. */
	private static final class RingSlots {
		final Map<PackWolfEntity, Double> slots = new HashMap<>();
		@Nullable
		LivingEntity prey;
		long time = -1000L;
	}
	/** Which way the ring turns this hunt (1 or -1). */
	private int ringDirection = 1;
	/** Whose turn to bite is next, worked out once a tick; and how long the same wolf has been offered it. */
	@Nullable
	private PackWolfEntity nextBiter;
	@Nullable
	private LivingEntity nextBiterPrey;
	private long nextBiterTime = Long.MIN_VALUE;
	private int offeredTicks;
	/** The Pincer under way, if any, and ticks of fighting before the next. */
	@Nullable
	Pincer pincer;
	int pincerCooldown;
	/** Close the Ring under way, if any, and ticks of fighting before the next. */
	@Nullable
	RingRush rush;
	int ringCooldown;
	/** Hamstring: ticks before the next, and whether a wolf is latched on now. */
	int hamstringCooldown;
	private boolean hamstringActive;
	/** Rebuff: ticks in a row its target has been crowding it, and ticks before the next. */
	int crowdedTicks;
	int rebuffCooldown;
	/** Where it holds in phase 1: its bed in a den, or wherever it was when the fight started. */
	@Nullable
	private BlockPos post;
	/** Phase 2: the ring's centre (null outside the duel), how far round it has turned, and the intermission. */
	@Nullable
	private Vec3d ringCenter;
	private double ringTurn;
	int intermission;
	private int intermissionTotal;
	/** Ticks in a row the target has been outside the ring. */
	int outsideTicks;
	/** Phase 3, the Siphon: under way, its clock, wolves called so far, the one being drained and for how long, and the roar after. */
	boolean siphoning;
	int siphonTicks;
	private int released;
	@Nullable
	private PackWolfEntity drainTarget;
	private int drainTicks;
	int feedingRoar;
	/** Cooldowns for the Maul, the Prowl and the pack's Shield Rip. */
	int maulCooldown;
	int prowlCooldown;
	int shieldRipCooldown;
	/** When its target last held a shield up (age). */
	int targetBlockedAge = -100000;
	@Nullable
	private List<PackWolfEntity> requiredCache;
	private long requiredCacheTime = Long.MIN_VALUE;

	public static final int PHASES = 3;
	static final int RING_UPDATE_TICKS = 10;
	/** How far round (radians) the ring turns at each update: a slow prowl. */
	static final double RING_TURN = 0.18;

	public AlphaWolfEntity(EntityType<? extends AlphaWolfEntity> type, World world) {
		super(type, world);
		this.callCooldown = ticks(FrostboundConfig.get().alphaWolf.phaseOne.firstHowlSeconds);
		this.moveCooldown = 40;
		this.pincerCooldown = ticks(FrostboundConfig.get().alphaWolf.pincer.firstSeconds);
		// The scale attribute's default doesn't resize the hitbox by itself.
		this.calculateDimensions();
	}

	public static DefaultAttributeContainer.Builder createAlphaAttributes() {
		FrostboundConfig.AlphaWolfOptions c = FrostboundConfig.get().alphaWolf;
		return createPackWolfAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, c.health)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, c.damage)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.33)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
				.add(EntityAttributes.GENERIC_ARMOR, 4.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6)
				.add(EntityAttributes.GENERIC_SCALE, c.scale);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(BLOODIED, false);
		builder.add(STACKS, 0);
		builder.add(FED_AGE, -1000);
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new PackGoals.RestGoal(this));
		this.goalSelector.add(1, new PhaseTwoGoals.IntermissionGoal(this));
		this.goalSelector.add(1, new PhaseThreeGoals.SiphonGoal(this));
		this.goalSelector.add(3, new PhaseTwoGoals.MaulGoal(this));
		this.goalSelector.add(2, new AlphaGoals.RoarGoal(this));
		this.goalSelector.add(2, new PackGoals.CallOfThePackGoal(this));
		this.goalSelector.add(3, new AlphaGoals.ChargeGoal(this));
		this.goalSelector.add(3, new AlphaGoals.PounceGoal(this));
		this.goalSelector.add(3, new AlphaGoals.PincerGoal(this));
		this.goalSelector.add(4, new PackGoals.LungeGoal(this));
		this.goalSelector.add(5, new PackGoals.CircleGoal(this));
		this.goalSelector.add(6, new AlphaGoals.ReturnHomeGoal(this));
		this.goalSelector.add(8, new WanderAroundFarGoal(this, 0.7));
		this.goalSelector.add(10, new LookAtEntityGoal(this, PlayerEntity.class, 12.0f));
		this.goalSelector.add(10, new LookAroundGoal(this));
		this.goalSelector.add(3, new AlphaGoals.CloseTheRingGoal(this));
		this.goalSelector.add(3, new AlphaGoals.RebuffGoal(this));
		this.goalSelector.add(4, new AlphaGoals.HoldPostGoal(this));
		this.addTargetGoals();
	}

	static int ticks(double seconds) {
		return (int) Math.round(seconds * 20.0);
	}

	@Override
	public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason reason, @Nullable EntityData data) {
		EntityData result = super.initialize(world, difficulty, reason, new PassiveEntity.PassiveData(false));
		this.setVariant(variant(world, WolfVariants.BLACK));
		// A den brings its own pack (populateDen); anything else brings a roaming one.
		if (reason != SpawnReason.STRUCTURE) {
			this.spawnPack(FrostboundConfig.get().alphaWolf.initialPackSize - 1);
		}
		return result;
	}

	/**
	 * Fills a den: the Alpha asleep at {@code alphaBed} and a pack wolf asleep at each of {@code beds}
	 * (up to the starting pack size), all remembering the den. Works during world generation
	 * ({@code world} may be a chunk region). Returns the Alpha.
	 */
	@Nullable
	public static AlphaWolfEntity populateDen(ServerWorldAccess world, BlockPos den, BlockPos alphaBed, List<BlockPos> beds, Random random) {
		AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world.toServerWorld());
		if (alpha == null) {
			return null;
		}
		float facing = random.nextFloat() * 360.0f;
		alpha.refreshPositionAndAngles(alphaBed.getX() + 0.5, alphaBed.getY(), alphaBed.getZ() + 0.5, facing, 0.0f);
		alpha.setHeadYaw(facing);
		alpha.setBodyYaw(facing);
		alpha.initialize(world, world.getLocalDifficulty(alphaBed), SpawnReason.STRUCTURE, null);
		alpha.setDen(den, alphaBed);
		alpha.fallAsleep();
		world.spawnEntityAndPassengers(alpha);

		int wolves = Math.min(beds.size(), FrostboundConfig.get().alphaWolf.initialPackSize - 1);
		for (int i = 0; i < wolves; i++) {
			BlockPos bed = beds.get(i);
			PackWolfEntity wolf = AlphaWolves.PACK_WOLF.create(world.toServerWorld());
			if (wolf == null) {
				continue;
			}
			// Curled up facing the Alpha, give or take.
			float yaw = (float) (MathHelper.atan2(den.getZ() - bed.getZ(), den.getX() - bed.getX()) * MathHelper.DEGREES_PER_RADIAN) - 90.0f
					+ (random.nextFloat() - 0.5f) * 70.0f;
			wolf.refreshPositionAndAngles(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, yaw, 0.0f);
			wolf.setHeadYaw(yaw);
			wolf.setBodyYaw(yaw);
			wolf.setAlpha(alpha);
			wolf.setVariant(memberVariant(world, bed));
			wolf.setDen(den, bed);
			wolf.fallAsleep();
			world.spawnEntityAndPassengers(wolf);
		}
		return alpha;
	}

	// --- The pack ---

	/** Every living wolf in the pack, the Alpha included. */
	public List<PackWolfEntity> getPack() {
		long time = this.getWorld().getTime();
		if (this.packCache == null || this.packCacheTime != time) {
			this.packCache = this.getWorld().getEntitiesByClass(PackWolfEntity.class, this.getBoundingBox().expand(PACK_RANGE),
					wolf -> wolf.isAlive() && !wolf.isScattering() && !wolf.isDowned() && wolf.isInPackOf(this));
			this.packCacheTime = time;
		}
		return this.packCache;
	}

	/** Wolves alive in the pack, the Alpha included. */
	public int packSize() {
		return (int) this.getPack().stream().filter(LivingEntity::isAlive).count();
	}

	/** Spawns {@code count} pack wolves close around the Alpha (a new pack). */
	public List<PackWolfEntity> spawnPack(int count) {
		List<PackWolfEntity> spawned = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			PackWolfEntity wolf = this.spawnMember(false);
			if (wolf != null) {
				spawned.add(wolf);
			}
		}
		return spawned;
	}

	/** One more pack wolf: next to the Alpha for a new pack, or out at the edge of the fight for reinforcements. */
	@Nullable
	PackWolfEntity spawnMember(boolean reinforcement) {
		return this.spawnMember(reinforcement, false);
	}

	/** As {@link #spawnMember(boolean)}; {@code summoned} makes it a frost-pale summoned wolf. */
	@Nullable
	PackWolfEntity spawnMember(boolean reinforcement, boolean summoned) {
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return null;
		}
		PackWolfEntity wolf = AlphaWolves.PACK_WOLF.create(world);
		if (wolf == null) {
			return null;
		}
		Vec3d pos = null;
		for (int i = 0; i < 10 && pos == null; i++) {
			Vec3d found = reinforcement ? NoPenaltyTargeting.find(this, 12, 4) : NoPenaltyTargeting.find(this, 4, 2);
			if (found != null && (!reinforcement || found.squaredDistanceTo(this.getPos()) >= 36.0)) {
				pos = found;
			}
		}
		if (pos == null) {
			pos = this.getPos();
		}
		wolf.refreshPositionAndAngles(pos.x, pos.y, pos.z, this.random.nextFloat() * 360.0f, 0.0f);
		wolf.setAlpha(this);
		wolf.setVariant(memberVariant(world, wolf.getBlockPos()));
		if (this.getDen() != null) {
			wolf.setDen(this.getDen(), null);
		}
		if (summoned) {
			wolf.setSummoned();
		}
		if (this.getTarget() != null) {
			wolf.setTarget(this.getTarget());
		}
		world.spawnEntity(wolf);
		this.packCache = null;
		if (reinforcement) {
			world.spawnParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 0.5, pos.z, 20, 0.4, 0.4, 0.4, 0.05);
			world.spawnParticles(ParticleTypes.POOF, pos.x, pos.y + 0.3, pos.z, 8, 0.3, 0.2, 0.3, 0.02);
			world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENTITY_WOLF_HOWL, SoundCategory.HOSTILE, 1.2f, 1.3f);
		}
		return wolf;
	}

	/**
	 * Whether {@code wolf} could take a turn to lunge now. The Alpha always can; a pack wolf only while a
	 * turn is free, the Alpha isn't in the middle of a big move (they give it room), and it's the wolf the
	 * Alpha sends next ({@link #nextBiter}: the one its prey can least see).
	 */
	public boolean canClaimLunge(PackWolfEntity wolf) {
		if (wolf == this) {
			return true;
		}
		this.attackers.removeIf(w -> !w.isAlive() || w.isRemoved() || !w.lunging);
		if (this.attackers.contains(wolf)) {
			return true;
		}
		FrostboundConfig.AlphaWolfOptions config = FrostboundConfig.get().alphaWolf;
		LivingEntity prey = wolf.getTarget();
		if (prey != null && !this.isAssault(wolf)) {
			// A flanker holds back, unless the prey comes to it.
			double range = config.phaseOne.flankBiteRange;
			return !this.holdsPackBack() && this.attackers.size() < config.simultaneousAttackers
					&& PackTactics.horizontalSquaredDistance(wolf.getPos(), prey.getPos()) <= range * range;
		}
		if (this.holdsPackBack() || this.attackers.size() >= config.simultaneousAttackers) {
			return false;
		}
		return prey != null && this.nextBiter(prey) == wolf;
	}

	/**
	 * Phase 1: whether {@code wolf} is one of the group pressing the attack (up to {@code assaultSize}:
	 * whoever was in it and still stands, topped up with the wolves nearest the prey), rather than holding
	 * the flank. Every wolf is outside phase 1.
	 */
	public boolean isAssault(PackWolfEntity wolf) {
		if (this.phase != 1 || wolf == this) {
			return true;
		}
		LivingEntity prey = this.getTarget();
		if (prey == null) {
			return true;
		}
		long time = this.getWorld().getTime();
		int size = FrostboundConfig.get().alphaWolf.phaseOne.assaultSize;
		// Topped up at once when short (a wolf went down), otherwise looked over every RING_UPDATE_TICKS.
		if (time != this.assaultTime && (this.assault.size() < size || time - this.assaultTime >= RING_UPDATE_TICKS || time < this.assaultTime)) {
			this.assaultTime = time;
			List<PackWolfEntity> pack = this.getPack();
			this.assault.removeIf(w -> !pack.contains(w));
			if (this.assault.size() < size) {
				List<PackWolfEntity> others = new ArrayList<>(pack.stream()
						.filter(w -> w != this && !this.assault.contains(w)).toList());
				others.sort(java.util.Comparator.comparingDouble(w -> w.squaredDistanceTo(prey)));
				for (int i = 0; i < others.size() && this.assault.size() < size; i++) {
					this.assault.add(others.get(i));
				}
			}
		}
		return this.assault.contains(wolf);
	}

	/**
	 * Whose turn to bite {@code prey} is next: of the pack wolves ready to (not on cooldown, not busy),
	 * the one furthest behind where the prey is looking ({@link PackTactics#behindness}), so the bite
	 * comes from where you aren't watching. Worked out once a tick. A wolf that's been offered the turn
	 * for 2 seconds without taking it (stuck, say) is passed over for a while.
	 */
	@Nullable
	public PackWolfEntity nextBiter(LivingEntity prey) {
		long time = this.getWorld().getTime();
		if (time == this.nextBiterTime && prey == this.nextBiterPrey) {
			return this.nextBiter;
		}
		this.nextBiterTime = time;
		this.nextBiterPrey = prey;
		PackWolfEntity best = null;
		double behind = -1.0;
		for (PackWolfEntity wolf : this.getPack()) {
			if (this.readyToBite(wolf, prey)) {
				double b = PackTactics.behindness(prey, wolf.getPos());
				if (b > behind) {
					behind = b;
					best = wolf;
				}
			}
		}
		if (best != null && best == this.nextBiter) {
			if (++this.offeredTicks > 40) {
				best.lungeCooldown = 30;
				best = null;
			}
		} else {
			this.offeredTicks = 0;
		}
		this.nextBiter = best;
		return best;
	}

	private boolean readyToBite(PackWolfEntity wolf, LivingEntity prey) {
		WolfAction action = wolf.getAction();
		return wolf != this && wolf.isAlive() && !wolf.isScattering() && !wolf.lunging && wolf.lungeCooldown <= 0 && wolf.getTarget() == prey
				&& !action.isResting() && action != WolfAction.LATCHED && this.pincerRole(wolf) < 0
				&& this.rushRole(wolf) < 0 && this.isAssault(wolf);
	}

	/**
	 * Where pack wolf {@code wolf} should be in the ring round {@code prey}: the pack's circling wolves
	 * spread evenly round it, keeping their order, about {@code hunting.ringRadius} out, and the whole
	 * ring turns slowly one way (see {@link PackTactics#ringSlots}).
	 */
	public Vec3d ringPoint(PackWolfEntity wolf, LivingEntity prey) {
		long time = this.getWorld().getTime();
		// Phase 1 has two rings: the assault close in, the flank further out.
		boolean assault = this.isAssault(wolf);
		RingSlots ring = assault ? this.assaultRing : this.flankRing;
		if (prey != ring.prey || time - ring.time >= RING_UPDATE_TICKS || !ring.slots.containsKey(wolf)) {
			ring.prey = prey;
			ring.time = time;
			ring.slots.clear();
			List<PackWolfEntity> circling = new ArrayList<>();
			for (PackWolfEntity member : this.getPack()) {
				if (member != this && (member == wolf || (member.circling && member.getTarget() == prey && this.isAssault(member) == assault))) {
					circling.add(member);
				}
			}
			if (!circling.contains(wolf)) {
				circling.add(wolf);
			}
			double[] angles = new double[circling.size()];
			for (int i = 0; i < angles.length; i++) {
				angles[i] = PackTactics.angleAround(prey.getPos(), circling.get(i).getPos());
			}
			// The flank turns the other way round, so the two rings never line up for long.
			double[] slots = PackTactics.ringSlots(angles, (assault ? 1 : -1) * this.ringDirection * RING_TURN);
			for (int i = 0; i < slots.length; i++) {
				ring.slots.put(circling.get(i), slots[i]);
			}
		}
		double angle = ring.slots.get(wolf);
		// A little give in the ring, so it doesn't look drawn with a compass.
		FrostboundConfig.AlphaWolfOptions config = FrostboundConfig.get().alphaWolf;
		double radius = (assault ? config.hunting.ringRadius : config.phaseOne.flankRadius) + (Math.floorMod(wolf.getId(), 3) - 1) * 0.5;
		return prey.getPos().add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
	}

	/**
	 * New prey: the pack spreads out round it before anyone bites (every wolf waits
	 * {@code hunting.encircleSeconds}, give or take), the ring picks a way to turn, and the Pincer
	 * waits its first {@code pincer.firstSeconds}.
	 */
	public void beginHunt() {
		FrostboundConfig.AlphaWolfOptions config = FrostboundConfig.get().alphaWolf;
		int encircle = ticks(config.hunting.encircleSeconds);
		for (PackWolfEntity wolf : this.getPack()) {
			wolf.lungeCooldown = Math.max(wolf.lungeCooldown, encircle + this.random.nextInt(20));
			wolf.gazeChecks = 0;
		}
		this.ringDirection = this.random.nextBoolean() ? 1 : -1;
		this.pincerCooldown = Math.max(this.pincerCooldown, ticks(config.pincer.firstSeconds));
		if (this.phase >= 2 && this.ringCenter == null) {
			// Back for more after phase 1 was won (it slept on it, or you got away): straight into the duel.
			this.ringCenter = this.defaultRingCenter();
		}
		if (this.phase == 1) {
			this.ringCooldown = Math.max(this.ringCooldown, ticks(config.phaseOne.ringFirstSeconds));
			if (!this.calling) {
				this.callCooldown = ticks(config.phaseOne.firstHowlSeconds);
			}
			this.post = this.getBed() != null ? this.getBed() : this.getBlockPos();
		}
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		LivingEntity before = this.getTarget();
		super.setTarget(target);
		if (target != null && before == null && this.getTarget() == target && !this.getWorld().isClient) {
			this.beginHunt();
		}
	}

	// --- Pincer ---

	/** A Pincer under way: the prey, the two wolves sent in, where each will land, and ticks since the order. */
	public static final class Pincer {
		public final LivingEntity prey;
		public final PackWolfEntity[] wolves;
		public final Vec3d[] landing;
		public final boolean[] done = new boolean[2];
		int ticks;

		Pincer(LivingEntity prey, PackWolfEntity[] wolves) {
			this.prey = prey;
			this.wolves = wolves;
			this.landing = new Vec3d[] {landingFor(prey, wolves[0]), landingFor(prey, wolves[1])};
		}

		/** Just short of the prey on the wolf's own side, so the two don't land on top of each other. */
		static Vec3d landingFor(LivingEntity prey, PackWolfEntity wolf) {
			Vec3d side = new Vec3d(wolf.getX() - prey.getX(), 0.0, wolf.getZ() - prey.getZ());
			return side.lengthSquared() < 1.0E-6 ? prey.getPos() : prey.getPos().add(side.normalize().multiply(0.6));
		}

		/** Ticks since the Alpha's order. */
		public int ticks() {
			return this.ticks;
		}

		/** When wolf {@code role} (0 or 1) leaps: the second goes {@code staggerTicks} after the first. */
		public static int leapAt(int role) {
			FrostboundConfig.Pincer config = FrostboundConfig.get().alphaWolf.pincer;
			return config.windupTicks + role * config.staggerTicks;
		}
	}

	/** The Pincer under way, or null. */
	@Nullable
	public Pincer pincer() {
		return this.pincer;
	}

	/** Which of the Pincer's two wolves {@code wolf} is (0 leaps first, 1 second), or -1. */
	public int pincerRole(PackWolfEntity wolf) {
		if (this.pincer != null) {
			for (int i = 0; i < 2; i++) {
				if (this.pincer.wolves[i] == wolf) {
					return i;
				}
			}
		}
		return -1;
	}

	/**
	 * The two wolves to send at {@code prey}: of those free (not mid-bite, on the ground, 2.5–10 blocks
	 * away, about level, in sight), the pair most nearly opposite each other round it, at least
	 * {@code pincer.minAngleDegrees} apart. Null if there's no such pair.
	 */
	@Nullable
	PackWolfEntity[] pincerPair(LivingEntity prey) {
		List<PackWolfEntity> free = new ArrayList<>();
		for (PackWolfEntity wolf : this.getPack()) {
			WolfAction action = wolf.getAction();
			double distance = Math.sqrt(PackTactics.horizontalSquaredDistance(wolf.getPos(), prey.getPos()));
			if (wolf != this && wolf.isAlive() && !wolf.lunging && !wolf.isScattering() && wolf.isOnGround() && wolf.getTarget() == prey
					&& !action.isResting() && action != WolfAction.LATCHED && this.rushRole(wolf) < 0
					&& this.isAssault(wolf) && distance >= 2.5 && distance <= 10.0
					&& Math.abs(wolf.getY() - prey.getY()) < 2.5 && wolf.canSee(prey)) {
				free.add(wolf);
			}
		}
		return PackTactics.pincerPair(free, prey.getPos(), FrostboundConfig.get().alphaWolf.pincer.minAngleDegrees);
	}

	void beginPincer(LivingEntity prey, PackWolfEntity[] wolves) {
		this.pincer = new Pincer(prey, wolves);
	}

	void endPincer() {
		this.pincer = null;
		this.pincerCooldown = ticks(FrostboundConfig.get().alphaWolf.pincer.intervalSeconds) + this.random.nextInt(20);
	}

	/** Ticks of fighting left before the next Pincer. */
	public int pincerCooldown() {
		return this.pincerCooldown;
	}

	public void setPincerCooldown(int ticks) {
		this.pincerCooldown = ticks;
	}

	/** Takes a lunge turn for {@code wolf}; false if the pack's turns are all taken. Release it with {@link #releaseLunge}. */
	public boolean tryClaimLunge(PackWolfEntity wolf) {
		if (!this.canClaimLunge(wolf)) {
			return false;
		}
		if (wolf != this) {
			this.attackers.add(wolf);
		}
		return true;
	}

	public void releaseLunge(PackWolfEntity wolf) {
		this.attackers.remove(wolf);
	}

	/** Pack wolves (not the Alpha) holding a lunge turn right now. */
	public int lungingCount() {
		this.attackers.removeIf(w -> !w.isAlive() || w.isRemoved() || !w.lunging);
		return this.attackers.size();
	}

	/**
	 * Winding up or carrying out something big (a howl, the Pounce's crouch and leap, the Charge's windup
	 * and run, the roar, the Pincer's order, waking): no pack wolf starts a bite, and any still running in
	 * peels off, so the move can be read. Not while it's winded or stunned afterwards, or while a Pincer's
	 * two wolves are in the air: the pack keeps up the pressure through those.
	 */
	public boolean holdsPackBack() {
		return switch (this.getAction()) {
			case POUNCE_WINDUP, CHARGE_WINDUP, CHARGING, ROARING, WAKING, COMMANDING -> true;
			// In phase 1 the howl is the moment to go for the Alpha, so the pack fights on through it.
			case HOWLING -> this.phase >= 2;
			case LEAPING -> !this.lunging; // the Pounce's leap, not a bite
			default -> this.calling && this.phase >= 2;
		};
	}

	/**
	 * In the middle of something big (a howl, Pounce, Charge, Pincer, the roar, a stun, waking), recovery
	 * included: it won't start another. (What holds the pack back is {@link #holdsPackBack}.)
	 */
	public boolean isPerformingMove() {
		return switch (this.getAction()) {
			case POUNCE_WINDUP, CHARGE_WINDUP, CHARGING, STUNNED, ROARING, HOWLING, WAKING, RECOVERING, COMMANDING, REARING, PROWLING, SIPHONING -> true;
			case LEAPING -> !this.lunging; // the Pounce's leap, not a bite
			default -> this.calling || this.pincer != null || this.rush != null;
		};
	}

	/**
	 * Enrage: a pack wolf died, so every other living wolf (reinforcements too) gets a short burst of
	 * Strength and may lunge again straight away. Strength is refreshed, never stacked, so deaths close
	 * together don't pile it up.
	 */
	public void enrage(PackWolfEntity fallen) {
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return;
		}
		this.packCache = null;
		FrostboundConfig.Enrage config = FrostboundConfig.get().alphaWolf.enrage;
		int duration = ticks(config.seconds);
		if (duration <= 0 || config.strengthLevel <= 0) {
			return;
		}
		for (PackWolfEntity wolf : this.getPack()) {
			if (wolf == fallen || !wolf.isAlive()) {
				continue;
			}
			wolf.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, duration, config.strengthLevel - 1, false, true, true));
			wolf.lungeCooldown = 0;
			world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, wolf.getX(), wolf.getBodyY(1.0) + 0.3, wolf.getZ(), 2, 0.25, 0.1, 0.25, 0.0);
		}
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_GROWL, SoundCategory.HOSTILE, 2.0f, 0.6f);
	}

	// --- The den: waking and going back to sleep ---

	/**
	 * Something attacked the pack: the Alpha gets up (lifting its head, standing, howling), and the
	 * rest wake in a ripple out from it. Everyone goes for {@code attacker} once up.
	 */
	public void wake(@Nullable LivingEntity attacker) {
		if (!this.getAction().isResting()) {
			if (attacker != null && this.getTarget() == null) {
				this.setTarget(attacker);
			}
			return;
		}
		this.wakeLater(0, attacker);
		int delay = 6;
		for (PackWolfEntity wolf : this.getPack()) {
			if (wolf != this) {
				wolf.wakeLater(delay, attacker);
				delay += 2 + this.random.nextInt(3);
			}
		}
	}

	@Override
	protected int wakeTicks() {
		return WAKE_TICKS;
	}

	@Override
	protected void startWaking() {
		super.startWaking();
		this.goingHome = false;
		this.barFill = 0.0f;
		if (this.getWorld() instanceof ServerWorld world) {
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_GROWL, SoundCategory.HOSTILE, 2.5f, 0.45f);
			world.spawnParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getBodyY(0.4), this.getZ(), 30, 0.9, 0.3, 0.9, 0.04);
		}
	}

	/** The waking animation's beat: halfway up (see {@link #WAKE_TICKS}), it throws its head back and howls the pack awake. */
	private void mobTickWaking() {
		// Halfway up, it throws its head back and howls the pack awake.
		if (this.actionTicks == WAKE_TICKS / 2 && this.getWorld() instanceof ServerWorld world) {
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_HOWL, SoundCategory.HOSTILE, 3.0f, 0.55f);
		}
	}

	@Override
	protected void finishWaking() {
		super.finishWaking();
		// Slept it off: a fresh fight starts unbloodied.
		if (this.isBloodied() && this.getHealth() > this.getMaxHealth() * FrostboundConfig.get().alphaWolf.bloodiedBelow) {
			this.setBloodied(false);
		}
		this.moveCooldown = 30;
		this.callCooldown = ticks(FrostboundConfig.get().alphaWolf.phaseOne.firstHowlSeconds);
		// Whatever it slept back up to decides where the fight picks up.
		this.phase = this.phaseFor(this.getHealth());
	}

	public boolean isGoingHome() {
		return this.goingHome;
	}

	/** Back in the den after a fight: lies down, ready to start over next time. */
	public void goToSleep() {
		this.goingHome = false;
		this.fallAsleep();
		this.callCooldown = ticks(FrostboundConfig.get().alphaWolf.phaseOne.firstHowlSeconds);
		this.calling = false;
		this.pendingRoar = false;
		this.pincer = null;
		this.rush = null;
		this.post = null;
		this.ringCenter = null;
		this.intermission = 0;
		this.hamstringActive = false;
		this.siphoning = false;
		this.drainTarget = null;
		this.feedingRoar = 0;
		this.setSiphonStacks(0);
		this.bossBar.clearPlayers();
	}

	@Override
	public void fallAsleep() {
		super.fallAsleep();
		this.calling = false;
	}

	// --- Phases ---

	/** The fight's phase, 1 to {@link #PHASES}. */
	public int phase() {
		return this.phase;
	}

	/** The health at which phase {@code phase} ends (its lower hitch), or 0 for the last phase. */
	public float hitchHealth(int phase) {
		double[] hitches = FrostboundConfig.get().alphaWolf.phaseHitches;
		return phase >= 1 && phase <= hitches.length ? (float) (this.getMaxHealth() * hitches[phase - 1]) : 0.0f;
	}

	/** The phase that health {@code health} falls in: above the first hitch is phase 1, and so on (a hitch itself is the phase below). */
	public int phaseFor(float health) {
		int phase = 1;
		while (phase < PHASES && health <= this.hitchHealth(phase)) {
			phase++;
		}
		return phase;
	}

	/**
	 * Sets the phase (1 to {@link #PHASES}); with {@code atTop}, health too, to the top of that phase
	 * (full for phase 1, the hitch above it otherwise). For dev commands and tests.
	 */
	public void setPhase(int phase, boolean atTop) {
		this.phase = MathHelper.clamp(phase, 1, PHASES);
		if (atTop) {
			this.setHealth(this.phase == 1 ? this.getMaxHealth() : this.hitchHealth(this.phase - 1));
		}
	}

	/**
	 * A hit never takes the Alpha past the next hitch: health stops there and the next phase starts.
	 * Damage that ignores invulnerability (/kill, the void) isn't held back.
	 */
	@Override
	protected void applyDamage(DamageSource source, float amount) {
		super.applyDamage(source, amount);
		if (this.getWorld().isClient || this.phase >= PHASES) {
			return;
		}
		if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			if (this.getHealth() > 0.0f) {
				this.phase = Math.max(this.phase, this.phaseFor(this.getHealth()));
			}
			return;
		}
		float hitch = this.hitchHealth(this.phase);
		if (this.phase == 1 && this.standingRequired() > 0) {
			// Phase 1 ends when the pack is down, never from hitting the Alpha.
			if (this.getHealth() < hitch + 0.5f) {
				this.setHealth(hitch + 0.5f);
			}
			return;
		}
		if (this.getHealth() <= hitch) {
			this.setHealth(hitch);
			this.reachHitch();
		}
	}

	/** The bar reached a hitch: the next phase starts. */
	private void reachHitch() {
		this.phase++;
		if (this.getWorld() instanceof ServerWorld world) {
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_GROWL, SoundCategory.HOSTILE, 2.5f, 0.5f);
			world.spawnParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getBodyY(0.5), this.getZ(), 40, 0.8, 0.5, 0.8, 0.08);
		}
		if (this.phase == 2) {
			this.endPhaseOne();
		} else if (this.phase == 3) {
			this.endPhaseTwo();
		}
	}

	// --- Phase 1: the pack ---

	/** Awake and after someone. */
	public boolean isFighting() {
		return this.getTarget() != null && !this.getAction().isResting();
	}

	/** Where it holds in phase 1 (its bed, or where the fight started), or null outside a fight. */
	@Nullable
	public BlockPos post() {
		return this.post;
	}

	/**
	 * The wolves phase 1 has to bring down: every pack wolf it leads that isn't summoned, standing or
	 * downed (the Alpha itself not included). Worked out once a tick.
	 */
	public List<PackWolfEntity> requiredWolves() {
		long time = this.getWorld().getTime();
		if (this.requiredCache == null || this.requiredCacheTime != time) {
			this.requiredCache = this.getWorld().getEntitiesByClass(PackWolfEntity.class, this.getBoundingBox().expand(PACK_RANGE),
					wolf -> wolf != this && wolf.isAlive() && !wolf.isScattering() && !wolf.isSummoned() && wolf.isInPackOf(this));
			this.requiredCacheTime = time;
		}
		return this.requiredCache;
	}

	/** Required wolves still on their feet. */
	public int standingRequired() {
		return (int) this.requiredWolves().stream().filter(wolf -> !wolf.isDowned()).count();
	}

	/**
	 * The most health the Alpha can have in phase 1: full with the whole pack standing, down to the first
	 * hitch with all of it down, in even steps (each wolf down takes its share of the bar).
	 */
	public float phaseOneCeiling() {
		List<PackWolfEntity> required = this.requiredWolves();
		float hitch = this.hitchHealth(1);
		if (required.isEmpty()) {
			return hitch;
		}
		return hitch + (this.getMaxHealth() - hitch) * this.standingRequired() / required.size();
	}

	/** The pack's last few: they bite sooner and won't be stared down. */
	public boolean isDesperate() {
		int standing = this.phase == 1 ? this.standingRequired() : 0;
		return standing > 0 && standing <= FrostboundConfig.get().alphaWolf.phaseOne.lastWolves;
	}

	/** One of its wolves went down: the pack is enraged, and it takes its turn, Pincer or Close the Ring role with it. */
	void onWolfDowned(PackWolfEntity wolf) {
		this.packCache = null;
		this.requiredCache = null;
		this.attackers.remove(wolf);
		this.enrage(wolf);
	}

	/**
	 * Phase 1 is over (the pack's down): the summoned vanish, and the intermission starts (the downed get
	 * up one by one and take the ring; see {@link #tickIntermission} and PhaseTwoGoals.IntermissionGoal).
	 */
	private void endPhaseOne() {
		this.rush = null;
		this.vanishSummoned();
		this.ringCenter = this.defaultRingCenter();
		this.intermissionTotal = this.intermission = Math.max(1, ticks(FrostboundConfig.get().alphaWolf.phaseTwo.intermissionSeconds));
		this.calling = false;
		this.packCache = null;
		this.requiredCache = null;
		this.post = null;
		this.moveCooldown = 40;
		this.pincerCooldown = ticks(FrostboundConfig.get().alphaWolf.pincer.firstSeconds);
		if (this.getWorld() instanceof ServerWorld world) {
			// A long howl and a gong: the ring is being made.
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_HOWL, SoundCategory.HOSTILE, 4.0f, 0.45f);
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_BELL_USE, SoundCategory.HOSTILE, 3.0f, 0.5f);
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 1.2f, 0.6f);
		}
		this.announce("entity.frostbound.alpha_wolf.duel.title", "entity.frostbound.alpha_wolf.duel.subtitle", Formatting.AQUA);
		for (ServerPlayerEntity player : this.bossBar.getPlayers()) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false, false));
		}
	}

	/** A title and subtitle on the screen of everyone shown the boss bar, for a new phase. */
	void announce(String title, String subtitle, Formatting color) {
		for (ServerPlayerEntity player : this.bossBar.getPlayers()) {
			if (player.networkHandler == null) {
				continue;
			}
			player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 60, 20));
			player.networkHandler.sendPacket(new SubtitleS2CPacket(Text.translatable(subtitle).formatted(Formatting.GRAY)));
			player.networkHandler.sendPacket(new TitleS2CPacket(Text.translatable(title).formatted(color, Formatting.BOLD)));
		}
	}

	// --- Phase 2: the duel ---

	/** The ring's centre in phase 2 (null otherwise). */
	@Nullable
	public Vec3d ringCenter() {
		return this.ringCenter;
	}

	/** The den's middle for a den Alpha, else where it held in phase 1, else where it stands. */
	private Vec3d defaultRingCenter() {
		if (this.getDen() != null) {
			return Vec3d.ofBottomCenter(this.getDen().up());
		}
		return this.post != null ? Vec3d.ofBottomCenter(this.post) : this.getPos();
	}

	public double ringRadius() {
		return FrostboundConfig.get().alphaWolf.phaseTwo.ringRadius;
	}

	/** Getting the duel ready: nothing can be hurt, and nobody attacks. */
	public boolean inIntermission() {
		return this.phase == 2 && this.intermission > 0;
	}

	/** Ticks since the intermission started. */
	public int intermissionElapsed() {
		return this.intermissionTotal - this.intermission;
	}

	public int intermissionTotal() {
		return this.intermissionTotal;
	}

	/** Phase 2: whether {@code entity} is inside the ring (always true outside phase 2). */
	public boolean insideRing(LivingEntity entity) {
		if (this.phase != 2 || this.ringCenter == null || entity == null) {
			return true;
		}
		return PackTactics.horizontalSquaredDistance(entity.getPos(), this.ringCenter) <= Math.pow(this.ringRadius() + 0.5, 2);
	}

	/** In the duel and its target in the ring: the Alpha's moves are on. */
	public boolean duelOn() {
		return this.phase != 2 || (!this.inIntermission() && this.insideRing(this.getTarget()));
	}

	/**
	 * Where ring wolf {@code wolf} stands: the ring's wolves spread evenly round it (in a fixed order), the
	 * whole ring turning slowly, each wolf pacing its own stretch ({@code guardPace}).
	 */
	public Vec3d ringGuardPoint(PackWolfEntity wolf) {
		Vec3d center = this.ringCenter != null ? this.ringCenter : this.getPos();
		List<PackWolfEntity> guards = new ArrayList<>(this.requiredWolves().stream().filter(w -> !w.isDowned()).toList());
		guards.sort(java.util.Comparator.comparingInt(PackWolfEntity::getId));
		int index = Math.max(0, guards.indexOf(wolf));
		double gap = Math.PI * 2.0 / Math.max(1, guards.size());
		// Pacing its stretch of the ring, back and forth, out of step with its neighbours.
		double swing = Math.min(FrostboundConfig.get().alphaWolf.phaseTwo.guardPace * gap, 2.5 / this.ringRadius());
		double pace = Math.sin(this.getWorld().getTime() * (Math.PI * 2.0 / 200.0) + index * 1.7) * swing;
		double angle = this.ringTurn + index * gap + pace;
		return center.add(Math.cos(angle) * this.ringRadius(), 0.0, Math.sin(angle) * this.ringRadius());
	}

	/** Where it holds when it isn't attacking: its post in phase 1, the ring's middle in phase 2. */
	@Nullable
	public BlockPos holdPoint() {
		if (this.phase == 2 && this.ringCenter != null) {
			return BlockPos.ofFloored(this.ringCenter);
		}
		return this.post;
	}

	/** The top of its current phase: health can't climb past it (phase 1 follows the pack, see {@link #phaseOneCeiling}). */
	public float phaseTop() {
		return switch (this.phase) {
			case 1 -> this.phaseOneCeiling();
			case 2 -> this.hitchHealth(1);
			default -> this.hitchHealth(2);
		};
	}

	@Override
	protected float regenCap() {
		return Math.min(this.getMaxHealth(), this.phaseTop());
	}

	@Override
	protected float regenPerSecond() {
		return (float) FrostboundConfig.get().alphaWolf.regen.alphaPerSecond;
	}

	/** Whether its target has held a shield up in the last {@code ticks}. */
	public boolean targetBlockedWithin(int ticks) {
		return this.age - this.targetBlockedAge <= ticks;
	}

	/** Takes the pack's Shield Rip for one bite; false if it's not ready. */
	public boolean claimShieldRip() {
		if (this.shieldRipCooldown > 0) {
			return false;
		}
		this.shieldRipCooldown = ticks(FrostboundConfig.get().alphaWolf.shieldRip.cooldownSeconds);
		return true;
	}

	public int maulCooldown() {
		return this.maulCooldown;
	}

	public void setMaulCooldown(int ticks) {
		this.maulCooldown = ticks;
	}

	public int prowlCooldown() {
		return this.prowlCooldown;
	}

	public void setProwlCooldown(int ticks) {
		this.prowlCooldown = ticks;
	}

	public void setShieldRipCooldown(int ticks) {
		this.shieldRipCooldown = ticks;
	}

	/**
	 * Jumps to the start of phase {@code phase} (health at its top), the way the fight would get there:
	 * phase 2 forms the ring (with the intermission if {@code intermission}, the pack getting up during it;
	 * without, everyone up at once), phase 3 breaks it. For tests and the dev arena.
	 */
	public void jumpToPhase(int phase, boolean intermission) {
		this.setPhase(phase, true);
		this.rush = null;
		this.calling = false;
		if (this.phase >= 2) {
			this.vanishSummoned();
		}
		this.siphoning = false;
		this.drainTarget = null;
		this.feedingRoar = 0;
		if (this.phase >= 2) {
			this.ringCenter = this.defaultRingCenter();
			this.intermissionTotal = this.intermission = this.phase == 2 && intermission
					? Math.max(1, ticks(FrostboundConfig.get().alphaWolf.phaseTwo.intermissionSeconds)) : 0;
		} else {
			this.ringCenter = null;
			this.intermission = 0;
		}
		if (this.phase != 2 || !intermission) {
			for (PackWolfEntity wolf : List.copyOf(this.requiredWolves())) {
				wolf.getUp(this.getTarget());
			}
		}
		this.packCache = null;
		this.requiredCache = null;
		if (this.phase == 3 && intermission) {
			this.beginSiphon();
		}
	}

	/** Ends the intermission now (tests and the dev arena). */
	public void skipIntermission() {
		if (this.intermission > 0) {
			this.intermission = 1;
		}
	}

	/**
	 * The intermission's clock: the downed get up one by one from a second in, and the ring is drawn on
	 * the ground so you can see where to stand. (The Alpha's own part is PhaseTwoGoals.IntermissionGoal.)
	 */
	private void tickIntermission() {
		int elapsed = this.intermissionElapsed();
		List<PackWolfEntity> downed = this.requiredWolves().stream().filter(PackWolfEntity::isDowned)
				.sorted(java.util.Comparator.comparingInt(PackWolfEntity::getId)).toList();
		if (!downed.isEmpty() && (this.intermission <= 1 || (elapsed >= 20 && (elapsed - 20) % 6 == 0))) {
			for (PackWolfEntity wolf : this.intermission <= 1 ? downed : downed.subList(0, 1)) {
				wolf.getUp(this.getTarget());
				// Each one up with a howl and a burst of snow.
				wolf.playSound(SoundEvents.ENTITY_WOLF_HOWL, 1.6f, 0.9f + this.random.nextFloat() * 0.3f);
				if (this.getWorld() instanceof ServerWorld world) {
					world.spawnParticles(ParticleTypes.SNOWFLAKE, wolf.getX(), wolf.getBodyY(0.5), wolf.getZ(), 24, 0.4, 0.4, 0.4, 0.08);
					world.spawnParticles(ParticleTypes.CLOUD, wolf.getX(), wolf.getY() + 0.2, wolf.getZ(), 6, 0.3, 0.1, 0.3, 0.02);
				}
			}
		}
		if (elapsed <= 30 && elapsed % 2 == 0 && this.ringCenter != null && this.getWorld() instanceof ServerWorld world) {
			// A wave of frost rolls out from the middle to where the ring will be.
			double r = this.ringRadius() * elapsed / 30.0;
			int points = Math.max(12, (int) (r * 5));
			for (int i = 0; i < points; i++) {
				double a = i * Math.PI * 2.0 / points;
				world.spawnParticles(ParticleTypes.SNOWFLAKE, this.ringCenter.x + Math.cos(a) * r, this.ringCenter.y + 0.3,
						this.ringCenter.z + Math.sin(a) * r, 1, 0.0, 0.05, 0.0, 0.01);
			}
		}
		if (elapsed % 6 == 0) {
			this.drawRing(RING_MARK, 72);
		}
		this.intermission--;
	}

	/** The duel: the ring turns, its edge shows now and then, and anyone outside it lets the Alpha heal. */
	private void tickDuel(LivingEntity target) {
		this.ringTurn += 0.004;
		FrostboundConfig.PhaseTwo config = FrostboundConfig.get().alphaWolf.phaseTwo;
		boolean outside = !this.insideRing(target);
		this.outsideTicks = outside ? this.outsideTicks + 1 : 0;
		if (this.outsideTicks > config.outsideGraceTicks) {
			float top = this.hitchHealth(1);
			if (this.getHealth() < top) {
				this.setHealth(Math.min(top, this.getHealth() + (float) config.outsideHealPerSecond / 20.0f));
			}
			if (this.outsideTicks == config.outsideGraceTicks + 1) {
				this.playSound(SoundEvents.ENTITY_WOLF_HOWL, 2.0f, 0.8f);
				this.tellBarPlayers("entity.frostbound.alpha_wolf.outside_ring");
			}
			if (this.age % 10 == 0) {
				this.drawRing(RING_OUTSIDE, 48);
				if (this.getWorld() instanceof ServerWorld world) {
					world.spawnParticles(ParticleTypes.HEART, this.getX(), this.getBodyY(1.0) + 0.3, this.getZ(), 1, 0.3, 0.1, 0.3, 0.0);
				}
			}
		} else if (this.age % 20 == 0) {
			this.drawRing(RING_MARK, 40);
		}
	}

	private static final DustParticleEffect RING_MARK = new DustParticleEffect(new Vector3f(0.82f, 0.9f, 1.0f), 1.0f);
	private static final DustParticleEffect RING_OUTSIDE = new DustParticleEffect(new Vector3f(0.85f, 0.1f, 0.08f), 1.3f);

	/** Dots of {@code particle} round the ring's edge, on the ground. */
	private void drawRing(DustParticleEffect particle, int points) {
		if (this.ringCenter == null || !(this.getWorld() instanceof ServerWorld world)) {
			return;
		}
		double r = this.ringRadius();
		for (int i = 0; i < points; i++) {
			double a = this.ringTurn + i * Math.PI * 2.0 / points;
			double x = this.ringCenter.x + Math.cos(a) * r;
			double z = this.ringCenter.z + Math.sin(a) * r;
			int y = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
			world.spawnParticles(particle, x, Math.min(y, this.ringCenter.y + 3) + 0.15, z, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	/** Phase 2 is over: the ring breaks and the pack fights again. */
	private void endPhaseTwo() {
		// (The ring's centre stays: the middle of the arena, for the Siphon and the Prowl.)
		this.intermission = 0;
		this.packCache = null;
		this.requiredCache = null;
		if (this.getWorld() instanceof ServerWorld world) {
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_HOWL, SoundCategory.HOSTILE, 4.0f, 0.4f);
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_BELL_USE, SoundCategory.HOSTILE, 3.0f, 0.4f);
		}
		this.announce("entity.frostbound.alpha_wolf.last_stand.title", "entity.frostbound.alpha_wolf.last_stand.subtitle", Formatting.DARK_RED);
		for (ServerPlayerEntity player : this.bossBar.getPlayers()) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false, false));
		}
		this.beginSiphon();
	}

	// --- Phase 3: the Siphon ---

	/** Feeding on its pack right now (nothing hurts it meanwhile). */
	public boolean isSiphoning() {
		return this.siphoning;
	}

	/** Feeding, or roaring after it: still untouchable. */
	public boolean isFeeding() {
		return this.siphoning || this.feedingRoar > 0;
	}

	/** How many of its pack it has drained this fight. */
	public int siphonStacks() {
		return this.dataTracker.get(STACKS);
	}

	/** When it last fed (age), for the client's pulse. */
	public int fedAge() {
		return this.dataTracker.get(FED_AGE);
	}

	/** The wolf being drained right now, or null. */
	@Nullable
	public PackWolfEntity drainTarget() {
		return this.drainTarget;
	}

	/** The pack kneels where it stands, ready to be called in. (With no pack left to feed on, straight into the last duel.) */
	void beginSiphon() {
		if (this.requiredWolves().isEmpty()) {
			return;
		}
		this.siphoning = true;
		this.siphonTicks = 0;
		this.released = 0;
		this.drainTarget = null;
		this.drainTicks = 0;
		this.feedingRoar = 0;
		for (PackWolfEntity wolf : this.requiredWolves()) {
			wolf.called = false;
			wolf.setDrain(0.0f);
			wolf.getNavigation().stop();
		}
	}

	/**
	 * The Siphon's clock: a wolf called in every {@code releaseIntervalSeconds} (it walks in and kneels,
	 * see PhaseThreeGoals.CalledGoal); the one at its jaws drained over {@code drainTicks}, with a crimson
	 * stream pouring from it and a heartbeat, until it crumbles; then the next. Over when the pack's all
	 * gone (drained or killed), or after {@code maxSeconds} (any left scatter).
	 */
	private void tickSiphon() {
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return;
		}
		FrostboundConfig.PhaseThree config = FrostboundConfig.get().alphaWolf.phaseThree;
		this.siphonTicks++;
		List<PackWolfEntity> pack = this.requiredWolves().stream().filter(w -> w.isAlive() && !w.isRemoved()).toList();
		int due = ticks(config.firstReleaseSeconds) + this.released * ticks(config.releaseIntervalSeconds);
		if (this.siphonTicks >= due) {
			PackWolfEntity next = pack.stream().filter(w -> !w.called).min(java.util.Comparator.comparingInt(PackWolfEntity::getId)).orElse(null);
			if (next != null) {
				next.called = true;
				this.released++;
				next.playSound(SoundEvents.ENTITY_WOLF_WHINE, 1.2f, 0.7f);
				this.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.0f, 0.4f);
			}
		}
		if (this.drainTarget != null) {
			PackWolfEntity wolf = this.drainTarget;
			if (!wolf.isAlive() || wolf.isRemoved()) {
				// Cut down at its jaws: the Alpha gets nothing from it.
				world.spawnParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getEyeY(), this.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
				this.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.0f, 0.8f);
				this.drainTarget = null;
			} else {
				this.drainTicks++;
				float drained = this.drainTicks / (float) Math.max(1, config.drainTicks);
				wolf.setDrain(drained);
				this.stream(world, wolf, drained);
				if (this.drainTicks % 10 == 1) {
					world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 2.5f, 0.8f + drained * 0.3f);
				}
				if (this.drainTicks >= config.drainTicks) {
					this.crumble(world, wolf);
					this.gainStack(world);
					this.drainTarget = null;
				}
			}
		}
		if ((pack.isEmpty() && this.drainTarget == null) || this.siphonTicks > ticks(config.maxSeconds)) {
			this.endSiphon(pack);
		}
	}

	/** Called in, at its jaws, with nothing being drained: this one is next. */
	boolean tryDrain(PackWolfEntity wolf) {
		if (!this.siphoning || this.drainTarget != null) {
			return false;
		}
		this.drainTarget = wolf;
		this.drainTicks = 0;
		wolf.setAction(WolfAction.SIPHONED);
		wolf.playSound(SoundEvents.ENTITY_WOLF_WHINE, 1.4f, 0.6f);
		this.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.4f, 0.35f);
		return true;
	}

	/**
	 * The drain itself, drawn on the server: two crimson strands twisting round each other from the wolf's
	 * chest into the Alpha's jaws, narrowing as they go and crawling towards it; pale motes of life
	 * drifting along them (fewer as it empties); and ash flaking off the wolf as its colour goes.
	 */
	private void stream(ServerWorld world, PackWolfEntity wolf, float drained) {
		Vec3d from = wolf.getPos().add(0.0, wolf.getHeight() * 0.6, 0.0);
		float yaw = this.headYaw * MathHelper.RADIANS_PER_DEGREE;
		double scale = this.getScale();
		Vec3d mouth = new Vec3d(this.getX() - MathHelper.sin(yaw) * 0.55 * scale, this.getEyeY() - 0.12 * scale,
				this.getZ() + MathHelper.cos(yaw) * 0.55 * scale);
		Vec3d axis = mouth.subtract(from);
		if (axis.lengthSquared() < 1.0E-4) {
			return;
		}
		Vec3d side = axis.crossProduct(new Vec3d(0.0, 1.0, 0.0));
		side = side.lengthSquared() < 1.0E-4 ? new Vec3d(1.0, 0.0, 0.0) : side.normalize();
		Vec3d up = side.crossProduct(axis).normalize();
		int points = 9;
		for (int strand = 0; strand < 2; strand++) {
			for (int k = 0; k < points; k++) {
				double u = (k / (double) points + this.siphonTicks * 0.045) % 1.0;
				// Wide where it leaves the wolf, tightening into the jaws.
				double radius = 0.26 * (1.0 - u) * (0.6 + 0.4 * Math.sin(u * Math.PI));
				double turn = u * Math.PI * 4.0 + this.siphonTicks * 0.3 + strand * Math.PI;
				Vec3d p = from.lerp(mouth, u).add(side.multiply(Math.cos(turn) * radius)).add(up.multiply(Math.sin(turn) * radius))
						.add(0.0, Math.sin(u * Math.PI) * 0.3, 0.0);
				world.spawnParticles(strand == 0 ? STREAM : STREAM_DARK, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
		if (this.siphonTicks % 2 == 0 && this.random.nextFloat() < 1.0f - drained) {
			double u = this.random.nextDouble();
			Vec3d p = from.lerp(mouth, u).add(0.0, Math.sin(u * Math.PI) * 0.3, 0.0);
			world.spawnParticles(LIFE, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
		}
		if (this.random.nextFloat() < drained * 0.8f) {
			world.spawnParticles(ParticleTypes.WHITE_ASH, wolf.getX(), wolf.getBodyY(0.6), wolf.getZ(), 2, 0.3, 0.3, 0.3, 0.01);
		}
		if (this.siphonTicks % 6 == 0) {
			world.spawnParticles(STREAM, mouth.x, mouth.y, mouth.z, 2, 0.08, 0.08, 0.08, 0.0);
		}
	}

	/** Drained to nothing: the wolf crumbles into ash and snow. */
	private void crumble(ServerWorld world, PackWolfEntity wolf) {
		double x = wolf.getX();
		double y = wolf.getBodyY(0.5);
		double z = wolf.getZ();
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, net.minecraft.block.Blocks.SNOW_BLOCK.getDefaultState()),
				x, y, z, 40, 0.35, 0.3, 0.35, 0.1);
		world.spawnParticles(ParticleTypes.WHITE_ASH, x, y, z, 60, 0.45, 0.4, 0.45, 0.03);
		world.spawnParticles(ParticleTypes.ASH, x, y, z, 30, 0.4, 0.3, 0.4, 0.02);
		world.spawnParticles(ParticleTypes.SNOWFLAKE, x, y, z, 20, 0.3, 0.3, 0.3, 0.05);
		world.playSound(null, x, y, z, SoundEvents.BLOCK_POWDER_SNOW_BREAK, SoundCategory.HOSTILE, 1.6f, 0.6f);
		world.playSound(null, x, y, z, SoundEvents.BLOCK_SOUL_SAND_BREAK, SoundCategory.HOSTILE, 1.2f, 0.5f);
		world.playSound(null, x, y, z, SoundEvents.ENTITY_WOLF_WHINE, SoundCategory.HOSTILE, 1.0f, 0.5f);
		wolf.discard();
		this.requiredCache = null;
		this.packCache = null;
	}

	/** Fed: one more stack. It rears back and swells, its heart thumping, and the crimson in it burns brighter. */
	private void gainStack(ServerWorld world) {
		this.dataTracker.set(STACKS, this.siphonStacks() + 1);
		this.dataTracker.set(FED_AGE, this.age);
		this.applyStacks();
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 4.0f, 0.6f);
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_GROWL, SoundCategory.HOSTILE, 3.0f, 0.35f);
		world.spawnParticles(STREAM, this.getX(), this.getBodyY(0.6), this.getZ(), 30, 0.6, 0.5, 0.6, 0.0);
		AlphaGoals.ring(world, STREAM_DARK, this.getPos(), 1.6, 24, this.age * 0.1);
	}

	/** Its stacks' size, bite and speed (attribute modifiers), redone whenever they change. */
	private void applyStacks() {
		FrostboundConfig.PhaseThree config = FrostboundConfig.get().alphaWolf.phaseThree;
		int stacks = this.siphonStacks();
		this.stackModifier(EntityAttributes.GENERIC_SCALE, STACK_SCALE, config.stackScale * stacks, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		this.stackModifier(EntityAttributes.GENERIC_ATTACK_DAMAGE, STACK_DAMAGE, config.stackDamage * stacks, EntityAttributeModifier.Operation.ADD_VALUE);
		this.stackModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, STACK_SPEED, config.stackSpeed * stacks, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
	}

	private void stackModifier(net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> attribute, Identifier id,
			double amount, EntityAttributeModifier.Operation operation) {
		EntityAttributeInstance instance = this.getAttributeInstance(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(id);
		if (amount != 0.0) {
			instance.addPersistentModifier(new EntityAttributeModifier(id, amount, operation));
		}
	}

	/** How much harder its big moves hit for what it has fed on (1 with no stacks). */
	public float hitMultiplier() {
		return (float) (1.0 + FrostboundConfig.get().alphaWolf.phaseThree.stackHitShare * this.siphonStacks());
	}

	/** Sets its stacks directly (tests and the dev arena). */
	public void setSiphonStacks(int stacks) {
		this.dataTracker.set(STACKS, Math.max(0, stacks));
		this.applyStacks();
	}

	/** The pack's all gone (or time's up: the rest scatter). It rises from the last of them and roars. */
	private void endSiphon(List<PackWolfEntity> left) {
		this.siphoning = false;
		this.drainTarget = null;
		this.feedingRoar = PhaseThreeGoals.SiphonGoal.ROAR_TICKS;
		for (PackWolfEntity wolf : left) {
			if (wolf.isAlive() && !wolf.isRemoved()) {
				wolf.setDrain(0.0f);
				wolf.scatter();
			}
		}
		this.requiredCache = null;
		this.packCache = null;
		this.moveCooldown = Math.max(this.moveCooldown, 20);
		this.maulCooldown = Math.max(this.maulCooldown, 30);
		for (ServerPlayerEntity player : this.bossBar.getPlayers()) {
			player.sendMessage(Text.translatable("entity.frostbound.alpha_wolf.fed", this.siphonStacks()).formatted(Formatting.DARK_RED), true);
		}
	}

	/** Every summoned wolf in the pack goes, in a puff of snow. */
	void vanishSummoned() {
		for (PackWolfEntity wolf : List.copyOf(this.getPack())) {
			if (wolf.isSummoned()) {
				wolf.vanish();
			}
		}
		this.packCache = null;
	}

	/** Sends {@code key} (translated, grey) to the action bar of everyone shown the boss bar. */
	void tellBarPlayers(String key) {
		for (ServerPlayerEntity player : this.bossBar.getPlayers()) {
			player.sendMessage(Text.translatable(key).formatted(Formatting.GRAY), true);
		}
	}

	/** Takes the pack's Hamstring for one wolf; false while one is latched on or it's not ready (phase 1 only). */
	public boolean claimHamstring() {
		if (this.phase != 1 || this.hamstringActive || this.hamstringCooldown > 0) {
			return false;
		}
		this.hamstringActive = true;
		this.hamstringCooldown = ticks(FrostboundConfig.get().alphaWolf.phaseOne.hamstringCooldownSeconds);
		return true;
	}

	/** The latched wolf let go (or never caught hold). */
	public void releaseHamstring() {
		this.hamstringActive = false;
	}

	/** A wolf caught hold: the next wolf is sent in straight away. */
	void onHamstring(PackWolfEntity holder) {
		LivingEntity prey = holder.getTarget();
		for (PackWolfEntity wolf : this.getPack()) {
			if (wolf != this && wolf != holder && wolf.getTarget() == prey) {
				wolf.lungeCooldown = Math.min(wolf.lungeCooldown, 6);
			}
		}
	}

	public int hamstringCooldown() {
		return this.hamstringCooldown;
	}

	public void setHamstringCooldown(int ticks) {
		this.hamstringCooldown = ticks;
	}

	// --- Close the Ring ---

	/** Close the Ring under way: the prey, the wolves sent in, where the ring is closing (locked near the end), and ticks since the order. */
	public static final class RingRush {
		public final LivingEntity prey;
		public final List<PackWolfEntity> wolves;
		public Vec3d center;
		/** How far out the ring started (the wolves' average distance). */
		public final double startRadius;
		int ticks;
		/** Whether the leap has landed yet, and whether it caught the prey. */
		public boolean landed;
		public boolean hit;

		RingRush(LivingEntity prey, List<PackWolfEntity> wolves) {
			this.prey = prey;
			this.wolves = List.copyOf(wolves);
			this.center = prey.getPos();
			this.startRadius = wolves.stream().mapToDouble(w -> Math.sqrt(PackTactics.horizontalSquaredDistance(w.getPos(), prey.getPos())))
					.average().orElse(5.0);
		}

		public int ticks() {
			return this.ticks;
		}

		/** Where wolf {@code wolf} lands: just short of the centre on its own side. */
		public Vec3d landingFor(PackWolfEntity wolf) {
			Vec3d side = new Vec3d(wolf.getX() - this.center.x, 0.0, wolf.getZ() - this.center.z);
			return side.lengthSquared() < 1.0E-6 ? this.center : this.center.add(side.normalize().multiply(0.7));
		}

		/** Ticks in the air: every wolf takes the same, so they land together. */
		public static final int AIR_TICKS = 10;
	}

	@Nullable
	public RingRush rush() {
		return this.rush;
	}

	/** Which of Close the Ring's wolves {@code wolf} is, or -1. */
	public int rushRole(PackWolfEntity wolf) {
		return this.rush == null ? -1 : this.rush.wolves.indexOf(wolf);
	}

	/**
	 * The wolves to send at {@code prey}: every standing wolf round it (2.5–9 blocks, about level, on the
	 * ground, in sight, not mid-bite or in a Pincer); null if fewer than {@code ringMinWolves}.
	 */
	@Nullable
	List<PackWolfEntity> ringWolves(LivingEntity prey) {
		List<PackWolfEntity> wolves = new ArrayList<>();
		for (PackWolfEntity wolf : this.getPack()) {
			WolfAction action = wolf.getAction();
			double distance = Math.sqrt(PackTactics.horizontalSquaredDistance(wolf.getPos(), prey.getPos()));
			if (wolf != this && !wolf.lunging && wolf.isOnGround() && wolf.getTarget() == prey && this.pincerRole(wolf) < 0 && this.isAssault(wolf)
					&& action != WolfAction.LATCHED && !action.isResting()
					&& distance >= 2.5 && distance <= 9.0 && Math.abs(wolf.getY() - prey.getY()) < 2.5 && wolf.canSee(prey)) {
				wolves.add(wolf);
			}
		}
		return wolves.size() >= FrostboundConfig.get().alphaWolf.phaseOne.ringMinWolves ? wolves : null;
	}

	void beginRush(LivingEntity prey, List<PackWolfEntity> wolves) {
		this.rush = new RingRush(prey, wolves);
	}

	void endRush() {
		this.rush = null;
		this.ringCooldown = ticks(FrostboundConfig.get().alphaWolf.phaseOne.ringIntervalSeconds) + this.random.nextInt(30);
	}

	public int ringCooldown() {
		return this.ringCooldown;
	}

	public void setRingCooldown(int ticks) {
		this.ringCooldown = ticks;
	}

	public int rebuffCooldown() {
		return this.rebuffCooldown;
	}

	// --- Bloodied ---

	public boolean isBloodied() {
		return this.dataTracker.get(BLOODIED);
	}

	void setBloodied(boolean bloodied) {
		this.dataTracker.set(BLOODIED, bloodied);
		EntityAttributeInstance speed = this.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
		if (speed != null) {
			speed.removeModifier(BLOODIED_SPEED);
			if (bloodied) {
				speed.addTemporaryModifier(new EntityAttributeModifier(BLOODIED_SPEED,
						FrostboundConfig.get().alphaWolf.bloodiedSpeedBonus, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
		}
		this.bossBar.setColor(bloodied ? BossBar.Color.RED : BossBar.Color.WHITE);
	}

	/** Ticks until the next big move, and picks it: once Bloodied, a Charge 60% of the time. */
	int moveInterval() {
		FrostboundConfig.AlphaWolfOptions c = FrostboundConfig.get().alphaWolf;
		float charge = this.isBloodied() ? 0.6f : this.phase >= 2 ? (float) c.phaseTwo.chargeChance : 0.0f;
		this.nextMoveIsCharge = this.random.nextFloat() < charge;
		if (this.phase >= 2) {
			double fed = Math.max(0.6, 1.0 - c.phaseThree.stackInterval * this.siphonStacks());
			return (int) (ticks(this.isBloodied() ? c.phaseTwo.bloodiedMoveIntervalSeconds : c.phaseTwo.moveIntervalSeconds) * fed) + this.random.nextInt(10);
		}
		return ticks(this.isBloodied() ? c.bloodiedMoveIntervalSeconds : c.moveIntervalSeconds) + this.random.nextInt(20);
	}

	// --- Call of the Pack ---

	void beginCall() {
		this.calling = true;
		this.callInterrupted = false;
		this.callDamage = 0.0f;
		this.getNavigation().stop();
		this.setInSittingPose(true);
		this.setAction(WolfAction.HOWLING);
		// Loud enough to carry across the fight (16 blocks per unit of volume).
		this.getWorld().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_HOWL, SoundCategory.HOSTILE, 3.0f, 0.7f);
	}

	void endCall(boolean answered) {
		this.calling = false;
		this.setInSittingPose(false);
		if (this.getAction() == WolfAction.HOWLING) {
			this.setAction(WolfAction.NONE);
		}
		FrostboundConfig.PhaseOne options = FrostboundConfig.get().alphaWolf.phaseOne;
		this.callCooldown = ticks(answered ? options.howlIntervalSeconds : options.interruptedRetrySeconds);
		if (!answered && this.callInterrupted && this.getWorld() instanceof ServerWorld world) {
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_HURT, SoundCategory.HOSTILE, 2.0f, 1.5f);
			world.spawnParticles(ParticleTypes.CRIT, this.getX(), this.getBodyY(0.8), this.getZ(), 20, 0.5, 0.4, 0.5, 0.3);
			for (ServerPlayerEntity player : this.bossBar.getPlayers()) {
				player.sendMessage(Text.translatable("entity.frostbound.alpha_wolf.interrupted").formatted(Formatting.GRAY), true);
			}
		}
	}

	public boolean isCalling() {
		return this.calling;
	}

	/** Ticks the howl takes before the pack answers (long enough to get to the dais). */
	int howlWindupTicks() {
		return Math.max(1, ticks(FrostboundConfig.get().alphaWolf.phaseOne.howlWindupSeconds));
	}

	/** The pack answers the howl (phase 1; see {@link #answerHowl}). Returns how many summoned wolves joined. */
	public int answerCall() {
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return 0;
		}
		this.packCache = null;
		return this.answerHowl(world, List.copyOf(this.getPack()), FrostboundConfig.get().alphaWolf.phaseOne);
	}

	/**
	 * Phase 1's answer: every standing wolf but the Alpha heals {@code healPerWolf} for each wolf standing,
	 * and up to {@code wolvesPerHowl} summoned wolves join (never more than {@code maxSummoned} alive).
	 */
	private int answerHowl(ServerWorld world, List<PackWolfEntity> pack, FrostboundConfig.PhaseOne config) {
		float heal = (float) (config.healPerWolf * pack.size());
		int summoned = 0;
		for (PackWolfEntity wolf : pack) {
			if (wolf == this) {
				continue;
			}
			if (wolf.isSummoned()) {
				summoned++;
			}
			wolf.heal(heal);
			world.spawnParticles(ParticleTypes.HEART, wolf.getX(), wolf.getBodyY(1.0) + 0.2, wolf.getZ(), 2, 0.3, 0.1, 0.3, 0.0);
		}
		int count = Math.max(0, Math.min(config.wolvesPerHowl, config.maxSummoned - summoned));
		int joined = 0;
		for (int i = 0; i < count; i++) {
			if (this.spawnMember(true, true) != null) {
				joined++;
			}
		}
		return joined;
	}

	/** Ticks of fighting left before the next howl. */
	public int callCooldown() {
		return this.callCooldown;
	}

	public void setCallCooldown(int ticks) {
		this.callCooldown = ticks;
	}

	/** Ticks of fighting left before the next Pounce or Charge. */
	public int moveCooldown() {
		return this.moveCooldown;
	}

	public void setMoveCooldown(int ticks) {
		this.moveCooldown = ticks;
	}

	/** Makes its next big move come now: a Charge if {@code charge} (once Bloodied), else a Pounce. */
	public void forceNextMove(boolean charge) {
		this.nextMoveIsCharge = charge;
		this.moveCooldown = 0;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		FrostboundConfig.AlphaWolfOptions config = FrostboundConfig.get().alphaWolf;
		if (!this.getWorld().isClient && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& (this.inIntermission() || this.isFeeding() || (this.phase == 2 && source.isIn(DamageTypeTags.IS_PROJECTILE)))) {
			// Not yet (the duel hasn't started), feeding on its pack, or an arrow in the duel: it glances off.
			if (this.getWorld() instanceof ServerWorld world && source.getAttacker() != null) {
				world.spawnParticles(ParticleTypes.CRIT, this.getX(), this.getBodyY(0.6), this.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
				world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.HOSTILE, 1.0f, 0.8f);
			}
			return false;
		}
		if (this.getAction() == WolfAction.STUNNED && !this.getWorld().isClient) {
			amount *= (float) config.charge.stunnedDamageMultiplier;
		}
		// What the hit was worth before phase 1's cut: that's what breaks off a howl.
		float raw = amount;
		if (!this.getWorld().isClient && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// Phase 1: barely scratched (the pack is the fight). From phase 2: its hide is up.
			amount *= (float) (this.phase == 1 ? config.phaseOne.alphaDamageTaken
					: this.phase == 2 ? config.phaseTwo.duelDamageTaken
					: Math.max(config.phaseThree.minDamageTaken, config.phaseTwo.duelDamageTaken - config.phaseThree.stackToughness * this.siphonStacks()));
		}
		boolean hurt = super.damage(source, amount);
		if (hurt && !this.getWorld().isClient) {
			if (this.calling) {
				this.callDamage += raw;
				if (this.callDamage >= config.phaseOne.howlInterruptDamage) {
					this.callInterrupted = true;
				}
			}
			if (this.isAlive() && !this.isBloodied()
					&& this.getHealth() <= this.getMaxHealth() * FrostboundConfig.get().alphaWolf.bloodiedBelow) {
				this.setBloodied(true);
				this.pendingRoar = true;
			}
		}
		return hurt;
	}

	// --- Ticking, boss bar, death and despawning ---

	@Override
	public void tickMovement() {
		super.tickMovement();
		// Fed on its pack: crimson embers rising off it, and red mist on its breath.
		int stacks = this.siphonStacks();
		if (this.getWorld().isClient && stacks > 0 && !this.getAction().isResting()) {
			if (this.random.nextFloat() < 0.08f * Math.min(stacks, 8)) {
				this.getWorld().addParticle(STREAM, this.getParticleX(0.7), this.getRandomBodyY(), this.getParticleZ(0.7), 0.0, 0.0, 0.0);
			}
			if (this.age % 7 == 0) {
				float yaw = this.headYaw * MathHelper.RADIANS_PER_DEGREE;
				double f = 0.6 * this.getScale();
				this.getWorld().addParticle(STREAM_DARK, this.getX() - MathHelper.sin(yaw) * f, this.getEyeY() - 0.15 * this.getScale(),
						this.getZ() + MathHelper.cos(yaw) * f, 0.0, 0.0, 0.0);
			}
		}
		// Bloodied: embers drift up from its burning eyes.
		if (this.getWorld().isClient && this.isBloodied() && !this.getAction().isResting() && this.random.nextFloat() < 0.45f) {
			float yaw = this.headYaw * MathHelper.RADIANS_PER_DEGREE;
			double forward = 0.42 * this.getScale();
			double side = (this.random.nextBoolean() ? 1 : -1) * 0.12 * this.getScale();
			double x = this.getX() - MathHelper.sin(yaw) * forward + MathHelper.cos(yaw) * side;
			double z = this.getZ() + MathHelper.cos(yaw) * forward + MathHelper.sin(yaw) * side;
			this.getWorld().addParticle(ParticleTypes.SMALL_FLAME, x, this.getEyeY() + 0.05, z, 0.0, 0.015, 0.0);
		}
	}

	@Override
	protected void mobTick() {
		super.mobTick();
		WolfAction action = this.getAction();
		if (action == WolfAction.WAKING) {
			this.mobTickWaking();
		}
		LivingEntity target = this.getTarget();
		if (!action.isResting()) {
			if (target == null) {
				// Take up any fight a pack wolf has started.
				for (PackWolfEntity wolf : this.getPack()) {
					LivingEntity theirs = wolf.getTarget();
					if (wolf != this && theirs != null && PackGoals.isValidTarget(this, theirs)) {
						this.setTarget(theirs);
						break;
					}
				}
			} else {
				if (!this.calling && this.callCooldown > 0) {
					this.callCooldown--;
				}
				if (this.moveCooldown > 0 && !this.isPerformingMove()) {
					this.moveCooldown--;
				}
				if (this.pincerCooldown > 0 && !this.isPerformingMove()) {
					this.pincerCooldown--;
				}
				if (this.ringCooldown > 0 && !this.isPerformingMove()) {
					this.ringCooldown--;
				}
				if (this.hamstringCooldown > 0) {
					this.hamstringCooldown--;
				}
				if (this.rebuffCooldown > 0) {
					this.rebuffCooldown--;
				}
				if (this.maulCooldown > 0) {
					this.maulCooldown--;
				}
				if (this.prowlCooldown > 0 && !this.isPerformingMove()) {
					this.prowlCooldown--;
				}
				if (this.shieldRipCooldown > 0) {
					this.shieldRipCooldown--;
				}
				if (target instanceof PlayerEntity player && player.isBlocking()) {
					this.targetBlockedAge = this.age;
				}
				if (this.phase == 2 && this.ringCenter != null && !this.inIntermission()) {
					this.tickDuel(target);
				}
				double range = FrostboundConfig.get().alphaWolf.phaseOne.rebuffRange;
				this.crowdedTicks = this.phase == 1 && this.squaredDistanceTo(target) <= range * range ? this.crowdedTicks + 1 : 0;
				if (this.phase == 1) {
					this.tickPhaseOne();
				}
			}
			if (target == null && this.calmTicks == 40 && this.phase == 1) {
				// The fight's over: the summoned go (the downed get up by themselves).
				this.vanishSummoned();
				this.hamstringActive = false;
			}
			if (target == null && this.calmTicks == 40 && this.phase == 2) {
				// The duel's over without a winner: the ring breaks up (a new fight forms it again).
				this.ringCenter = null;
				this.intermission = 0;
			}
			if (this.inIntermission()) {
				this.tickIntermission();
			}
			if (this.phase == 3 && this.siphoning) {
				this.tickSiphon();
			}
		}
		this.tickBossBar(action);
	}

	/** Phase 1: the bar follows the pack (see {@link #phaseOneCeiling}), and the last wolf down starts phase 2. */
	private void tickPhaseOne() {
		if (this.standingRequired() == 0) {
			this.setHealth(this.hitchHealth(1));
			this.reachHitch();
			return;
		}
		float ceiling = this.phaseOneCeiling();
		if (this.getHealth() > ceiling) {
			this.setHealth(ceiling);
		}
	}

	private void tickBossBar(WolfAction action) {
		float health = this.getHealth() / this.getMaxHealth();
		// Fill up as it wakes, then follow its health.
		this.barFill = this.barFill < health ? Math.min(health, this.barFill + 0.05f) : health;
		this.bossBar.setPercent(this.barFill);
		if (this.age % 10 == 0) {
			// The bar says which phase it is: the pack still standing, the duel, then the pack again.
			Text name = switch (this.phase) {
				case 1 -> Text.translatable("entity.frostbound.alpha_wolf.bar.pack", this.getDisplayName(), this.standingRequired(),
						this.requiredWolves().size());
				case 2 -> Text.translatable("entity.frostbound.alpha_wolf.bar.duel", this.getDisplayName());
				default -> this.siphoning ? Text.translatable("entity.frostbound.alpha_wolf.bar.feeding", this.getDisplayName())
						: Text.translatable("entity.frostbound.alpha_wolf.bar.last_stand", this.getDisplayName());
			};
			this.bossBar.setName(name);
			this.bossBar.setColor(this.isBloodied() ? BossBar.Color.RED
					: this.phase == 2 ? BossBar.Color.BLUE : this.phase == 3 ? BossBar.Color.PURPLE : BossBar.Color.WHITE);
			if (action == WolfAction.SLEEPING) {
				this.bossBar.clearPlayers();
			} else {
				this.updateBarPlayers();
			}
		}
	}

	private void updateBarPlayers() {
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return;
		}
		double range = BAR_RANGE * BAR_RANGE;
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (player.isAlive() && !player.isSpectator() && player.squaredDistanceTo(this) <= range) {
				if (!this.bossBar.getPlayers().contains(player)) {
					this.bossBar.addPlayer(player);
					AlphaBar.sendHitches(player, this.bossBar.getUuid(), FrostboundConfig.get().alphaWolf.phaseHitches);
				}
			} else {
				this.bossBar.removePlayer(player);
			}
		}
		for (ServerPlayerEntity player : List.copyOf(this.bossBar.getPlayers())) {
			if (player.getWorld() != world) {
				this.bossBar.removePlayer(player);
			}
		}
	}

	/** Players shown the boss bar (for tests). */
	public boolean isBarShownTo(ServerPlayerEntity player) {
		return this.bossBar.getPlayers().contains(player);
	}

	public BossBar.Color barColor() {
		return this.bossBar.getColor();
	}

	@Override
	public void onStoppedTrackingBy(ServerPlayerEntity player) {
		super.onStoppedTrackingBy(player);
		this.bossBar.removePlayer(player);
	}

	@Override
	public void onDeath(DamageSource source) {
		super.onDeath(source);
		if (!this.getWorld().isClient) {
			this.bossBar.clearPlayers();
			this.getWorld().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WOLF_WHINE, SoundCategory.HOSTILE, 3.0f, 0.6f);
			this.breakUp(false);
			// Its den is cleared: Bone Compasses bound to it crumble and new ones look elsewhere.
			if (this.getDen() != null && this.getWorld() instanceof net.minecraft.server.world.ServerWorld world) {
				com.frostbound.alpha.den.ClearedDens.get(world).clear(this.getDen());
			}
		}
	}

	/** The pack breaks: every wolf scatters (or, if {@code now}, vanishes on the spot). */
	public void breakUp(boolean now) {
		this.packCache = null;
		for (PackWolfEntity wolf : List.copyOf(this.getPack())) {
			if (wolf == this) {
				continue;
			}
			if (now) {
				wolf.vanish();
			} else {
				wolf.scatter();
			}
		}
		this.attackers.clear();
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		this.bossBar.clearPlayers();
	}

	/**
	 * A den Alpha never despawns. A roaming one despawns like a monster when no player is within
	 * {@link #DESPAWN_RANGE} blocks (never at random just for being out of sight, so a pack waits for
	 * you), and its pack goes with it. Named Alphas stay.
	 */
	@Override
	public void checkDespawn() {
		if (this.getWorld().getDifficulty() == Difficulty.PEACEFUL && this.isDisallowedInPeaceful()) {
			this.breakUp(true);
			this.discard();
			return;
		}
		if (this.getDen() != null || this.isPersistent() || this.cannotDespawn()) {
			return;
		}
		// Like any mob: with no (non-spectator) player around at all, it stays put.
		PlayerEntity player = this.getWorld().getClosestPlayer(this, -1.0);
		if (player != null && player.squaredDistanceTo(this) > DESPAWN_RANGE * DESPAWN_RANGE) {
			this.breakUp(true);
			this.discard();
		}
	}

	/** Lower, rougher voice than a pack wolf. */
	@Override
	public float getSoundPitch() {
		return 0.65f + (this.random.nextFloat() - this.random.nextFloat()) * 0.1f;
	}

	@Override
	protected float getSoundVolume() {
		return this.isSleeping() ? 0.8f : 1.4f;
	}

	@Override
	protected int getXpToDrop() {
		return 25;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putInt("FrostboundCallCooldown", this.callCooldown);
		nbt.putBoolean("FrostboundBloodied", this.isBloodied());
		nbt.putInt("FrostboundPhase", this.phase);
		nbt.putInt("FrostboundSiphonStacks", this.siphonStacks());
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		if (nbt.contains("FrostboundCallCooldown")) {
			this.callCooldown = nbt.getInt("FrostboundCallCooldown");
		}
		if (nbt.contains("FrostboundPhase")) {
			this.phase = MathHelper.clamp(nbt.getInt("FrostboundPhase"), 1, PHASES);
		}
		if (nbt.contains("FrostboundSiphonStacks")) {
			this.setSiphonStacks(nbt.getInt("FrostboundSiphonStacks"));
		}
		if (nbt.getBoolean("FrostboundBloodied")) {
			this.setBloodied(true);
		}
		if (this.isSleeping()) {
			this.barFill = 0.0f;
		}
	}
}
