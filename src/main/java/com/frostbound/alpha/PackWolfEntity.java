package com.frostbound.alpha;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.passive.WolfVariant;
import net.minecraft.entity.passive.WolfVariants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * A wolf in an Alpha's pack: hostile, untameable, and organised. It never acts alone:
 *
 *  - It takes its target from the Alpha (and the Alpha from it), so the whole pack turns on whoever
 *    one wolf picks a fight with.
 *  - It hunts as one: on new prey the pack spreads out round it first, the wolves keep an even ring
 *    that turns round it together, creeping with their heads low (STALKING), and only a few lunge at a
 *    time ({@link AlphaWolfEntity#tryClaimLunge}), sent in by the Alpha from wherever the prey isn't
 *    looking. Stare one down as it runs in and it breaks off (twice; then it calls the bluff). After
 *    a bite it falls back (hit and run). While the Alpha makes a big move the pack gives it room, when
 *    it barks two wolves leap from opposite sides (the Pincer).
 *  - When it dies, the rest of the pack is enraged ({@link AlphaWolfEntity#enrage}).
 *  - In phase 1 of the fight it doesn't die: it {@link #goDown goes down} (DOWNED, lying on its side,
 *    out of the fight and unhurtable) and gets back up when phase 2 starts. Wolves the Alpha's howl
 *    summons ({@link #isSummoned}) are frost-pale, die as usual, drop nothing, and are gone by phase 2.
 *  - In phase 2 it holds the ring round the duel ({@link PackGoals.RingGuardGoal}) and can't be hurt.
 *  - In phase 3 it kneels, is called in to its Alpha and drained ({@link #drain}: its colour fades to
 *    ash), then crumbles ({@link PhaseThreeGoals.CalledGoal}). It's mortal again.
 *  - Untouched for a while it licks its wounds ({@code regen}).
 *  - Whoever is about to attack shows it ({@link #hasIntent}): mane bristling, breath puffing, and
 *    particles for what's coming (client tick and PackWolfModel).
 *  - Without its Alpha (killed, or gone for {@link #ALPHA_GRACE_TICKS}) it {@link #scatter scatters}:
 *    runs from the nearest player and vanishes once it has got away.
 *  - A den pack ({@link #getDen}) sleeps in its den until something attacks one of them, then the
 *    whole pack wakes ({@link AlphaWolfEntity#wake}). After a fight it walks back to its own spot
 *    ({@link #getBed}) and lies down again.
 *
 * What it's doing ({@link WolfAction}) is synced, so the client can pose it for every tell.
 * Extends the vanilla wolf for its model, animations and sounds; everything tame (bones, sitting,
 * breeding, collars, leads, wolf armour) is switched off.
 */
public class PackWolfEntity extends WolfEntity {
	/** How long a wolf waits for an Alpha it can't find (e.g. not loaded yet) before it scatters. */
	public static final int ALPHA_GRACE_TICKS = 200;
	/** A scattering wolf vanishes once no player is this close (after a short head start), or after {@link #MAX_SCATTER_TICKS}. */
	public static final double ESCAPED_DISTANCE = 24.0;
	public static final int MAX_SCATTER_TICKS = 200;
	/** Ticks a pack wolf takes to get up; the Alpha takes {@link AlphaWolfEntity#WAKE_TICKS}. */
	public static final int WAKE_TICKS = 12;

	private static final TrackedData<Byte> ACTION = DataTracker.registerData(PackWolfEntity.class, TrackedDataHandlerRegistry.BYTE);
	private static final TrackedData<Boolean> SUMMONED = DataTracker.registerData(PackWolfEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	private static final TrackedData<Boolean> INTENT = DataTracker.registerData(PackWolfEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	private static final TrackedData<Float> DRAIN = DataTracker.registerData(PackWolfEntity.class, TrackedDataHandlerRegistry.FLOAT);
	private static final Identifier SUMMONED_HEALTH = Frostbound.id("summoned_health");

	@Nullable
	private UUID alphaUuid;
	@Nullable
	private AlphaWolfEntity alphaCache;
	private int alphaMissingTicks;
	private boolean scattering;
	int scatterTicks;
	/** Ticks before this wolf may lunge again. */
	int lungeCooldown;
	/** True while its lunge runs; the Alpha counts these against simultaneousAttackers. */
	boolean lunging;
	/** True while it circles its prey (it then has a spot in the Alpha's ring). */
	boolean circling;
	/** Times in a row a player has stared it down mid-run (see PackGoals.LungeGoal); reset by a bite. */
	int gazeChecks;
	/** Set when it's hit while latched on (Hamstring), so it lets go. */
	boolean hitWhileLatched;
	/** Phase 3: called in by the Alpha to be drained (see PhaseThreeGoals.CalledGoal). */
	boolean called;
	/** When it was last hurt (age), for licking its wounds. */
	private int lastHurtAge = -100000;

	/** The den this pack sleeps in (its centre), or null for a roaming pack. */
	@Nullable
	private BlockPos den;
	/** Where in the den this wolf lies down. */
	@Nullable
	private BlockPos bed;
	/** Ticks spent in the current action (server). */
	int actionTicks;
	/** Ticks until a sleeping wolf starts to get up (the pack wakes in a ripple), or -1. */
	private int pendingWake = -1;
	@Nullable
	private LivingEntity wakeTarget;
	/** Ticks awake with nothing to fight. */
	int calmTicks;

	/** Client: when the action last changed (in age ticks) and what it was before, for blending poses. */
	private int actionStartAge;
	private WolfAction previousAction = WolfAction.NONE;

	public PackWolfEntity(EntityType<? extends PackWolfEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createPackWolfAttributes() {
		FrostboundConfig.AlphaWolfOptions c = FrostboundConfig.get().alphaWolf;
		return WolfEntity.createWolfAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, c.packWolfHealth)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, c.packWolfDamage)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(ACTION, (byte) WolfAction.NONE.ordinal());
		builder.add(SUMMONED, false);
		builder.add(INTENT, false);
		builder.add(DRAIN, 0.0f);
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new PackGoals.RestGoal(this));
		this.goalSelector.add(1, new PackGoals.ScatterGoal(this));
		this.goalSelector.add(2, new PackGoals.PincerGoal(this));
		this.goalSelector.add(2, new PackGoals.RingRushGoal(this));
		this.goalSelector.add(2, new PackGoals.RingGuardGoal(this));
		this.goalSelector.add(1, new PhaseThreeGoals.CalledGoal(this));
		this.goalSelector.add(3, new PackGoals.LungeGoal(this));
		this.goalSelector.add(4, new PackGoals.CircleGoal(this));
		this.goalSelector.add(5, new PackGoals.GoToBedGoal(this));
		this.goalSelector.add(6, new PackGoals.FollowAlphaGoal(this));
		this.goalSelector.add(8, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(10, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(10, new LookAroundGoal(this));
		this.addTargetGoals();
	}

	protected void addTargetGoals() {
		this.targetSelector.add(1, new PackGoals.PackRevengeGoal(this));
		this.targetSelector.add(2, new PackGoals.AlphaTargetGoal(this));
		// A roaming pack goes for any player it sees. A den pack sleeps until attacked, but once up it
		// finds you again if it loses you mid-fight, until it gives up and heads back to bed.
		this.targetSelector.add(3, new PackGoals.PackTargetGoal(this, target -> this.isUpForAFight()));
	}

	/** Awake and not scattering, and for a den pack, not on its way back to bed (or already there). */
	public boolean isUpForAFight() {
		if (this.getAction().isResting() || this.isDowned() || this.scattering) {
			return false;
		}
		if (this.den == null) {
			return true;
		}
		AlphaWolfEntity alpha = this.getAlpha();
		return alpha != null && !alpha.isGoingHome() && !alpha.isSleeping();
	}

	// --- What it's doing ---

	public WolfAction getAction() {
		return WolfAction.byId(this.dataTracker.get(ACTION));
	}

	public void setAction(WolfAction action) {
		if (this.getAction() != action) {
			this.dataTracker.set(ACTION, (byte) action.ordinal());
			this.actionTicks = 0;
		}
	}

	@Override
	public void onTrackedDataSet(TrackedData<?> data) {
		super.onTrackedDataSet(data);
		if (ACTION.equals(data)) {
			this.actionStartAge = this.age;
		}
	}

	/** Server: ticks spent in the current action. */
	public int actionTicks() {
		return this.actionTicks;
	}

	/** Client: ticks (with partial tick) since the current action started, for animating it. */
	public float actionProgress(float tickDelta) {
		return this.age - this.actionStartAge + tickDelta;
	}

	/** Client: the action before this one (so getting up can blend out of lying down). */
	public WolfAction previousAction() {
		return this.previousAction;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.getWorld().isClient) {
			WolfAction now = this.getAction();
			if (now != this.lastSeenAction) {
				this.previousAction = this.lastSeenAction;
				this.lastSeenAction = now;
			}
			// A summoned wolf sheds frost.
			if (this.isSummoned() && this.random.nextFloat() < 0.15f) {
				this.getWorld().addParticle(ParticleTypes.SNOWFLAKE, this.getParticleX(0.6), this.getRandomBodyY(), this.getParticleZ(0.6), 0.0, 0.01, 0.0);
			}
			this.showIntent(now);
		}
	}

	private WolfAction lastSeenAction = WolfAction.NONE;
	private static final DustParticleEffect HAMSTRING_DUST = new DustParticleEffect(new Vector3f(0.55f, 0.05f, 0.08f), 0.8f);

	/**
	 * Client: what it's about to do, shown on the wolf itself (with the poses in PackWolfModel): breath
	 * puffing from its jaws on its way in and faster in the crouch, a low red haze under a Hamstring's
	 * belly-crawl, teeth glinting before a Shield Rip, frost on the Alpha's forepaws as it rears to Maul.
	 */
	private void showIntent(WolfAction action) {
		World world = this.getWorld();
		boolean windup = action == WolfAction.CROUCH || action == WolfAction.LOW_CROUCH || action == WolfAction.RIP_WINDUP;
		float yaw = this.headYaw * MathHelper.RADIANS_PER_DEGREE;
		double fx = -MathHelper.sin(yaw);
		double fz = MathHelper.cos(yaw);
		double scale = this.getScale();
		double mx = this.getX() + fx * 0.6 * scale;
		double mz = this.getZ() + fz * 0.6 * scale;
		double my = this.getEyeY() - 0.12 * scale;
		if ((this.hasIntent() || windup) && this.age % (windup ? 2 : 5) == 0) {
			world.addParticle(ParticleTypes.WHITE_SMOKE, mx, my, mz, fx * 0.04, 0.01, fz * 0.04);
		}
		if (action == WolfAction.LOW_CROUCH && this.age % 2 == 0) {
			world.addParticle(HAMSTRING_DUST, this.getParticleX(0.5), this.getY() + 0.1, this.getParticleZ(0.5), 0.0, 0.0, 0.0);
		}
		if (action == WolfAction.RIP_WINDUP && this.age % 2 == 0) {
			world.addParticle(ParticleTypes.CRIT, mx, my - 0.05, mz, fx * 0.1, 0.05, fz * 0.1);
		}
		if (action == WolfAction.REARING) {
			for (int side = -1; side <= 1; side += 2) {
				double px = this.getX() + fx * 0.45 * scale + fz * side * 0.2 * scale;
				double pz = this.getZ() + fz * 0.45 * scale - fx * side * 0.2 * scale;
				world.addParticle(ParticleTypes.SNOWFLAKE, px, this.getY() + 1.1 * scale, pz, 0.0, -0.02, 0.0);
			}
		}
	}

	// --- The pack ---

	/** This wolf's Alpha (itself for the Alpha), or null if it's dead, gone or not loaded. */
	@Nullable
	public AlphaWolfEntity getAlpha() {
		if (this instanceof AlphaWolfEntity self) {
			return self;
		}
		if (this.alphaCache != null && this.alphaCache.isAlive() && !this.alphaCache.isRemoved()) {
			return this.alphaCache;
		}
		this.alphaCache = null;
		if (this.alphaUuid != null && this.getWorld() instanceof ServerWorld world
				&& world.getEntity(this.alphaUuid) instanceof AlphaWolfEntity alpha && alpha.isAlive()) {
			this.alphaCache = alpha;
		}
		return this.alphaCache;
	}

	public void setAlpha(AlphaWolfEntity alpha) {
		this.alphaUuid = alpha.getUuid();
		this.alphaCache = alpha;
	}

	public boolean isInPackOf(AlphaWolfEntity alpha) {
		return this == alpha || alpha.getUuid().equals(this.alphaUuid);
	}

	public boolean isScattering() {
		return this.scattering;
	}

	public boolean isLunging() {
		return this.lunging;
	}

	/** Ticks before this wolf may lunge again. */
	public int lungeCooldown() {
		return this.lungeCooldown;
	}

	public void setLungeCooldown(int ticks) {
		this.lungeCooldown = ticks;
	}

	/** Times in a row a player has stared it down as it ran in. */
	public int gazeChecks() {
		return this.gazeChecks;
	}

	// --- Phase 1: going down; summoned wolves ---

	/** Brought down in phase 1: lying on its side, out of the fight, until phase 2 starts. */
	public boolean isDowned() {
		return this.getAction() == WolfAction.DOWNED;
	}

	/** On its way in to attack (holding a bite's turn): the client shows it before the crouch. */
	public boolean hasIntent() {
		return this.dataTracker.get(INTENT);
	}

	public void setIntent(boolean intent) {
		this.dataTracker.set(INTENT, intent);
	}

	/** How far it has been drained by the Siphon, 0 to 1 (synced: the client fades its colour to ash by it). */
	public float drain() {
		return this.dataTracker.get(DRAIN);
	}

	public void setDrain(float drain) {
		this.dataTracker.set(DRAIN, MathHelper.clamp(drain, 0.0f, 1.0f));
	}

	/** Phase 3: called in by its Alpha. */
	public boolean isCalled() {
		return this.called;
	}

	/** Phase 3, with the Siphon under way: one of the pack its Alpha will feed on (it kneels, then comes when called). */
	public boolean isAtTheSiphon() {
		if (this instanceof AlphaWolfEntity || this.isSummoned() || this.scattering) {
			return false;
		}
		AlphaWolfEntity alpha = this.getAlpha();
		return alpha != null && alpha.phase() == 3 && alpha.isSiphoning();
	}

	/** One of the pack holding the ring in phase 2 (unhurtable meanwhile). */
	public boolean isGuardingRing() {
		if (this instanceof AlphaWolfEntity || this.isSummoned() || this.scattering) {
			return false;
		}
		AlphaWolfEntity alpha = this.getAlpha();
		return alpha != null && alpha.phase() == 2 && alpha.ringCenter() != null;
	}

	/** The most licking its wounds can heal it to. */
	protected float regenCap() {
		return this.getMaxHealth();
	}

	protected float regenPerSecond() {
		return (float) FrostboundConfig.get().alphaWolf.regen.packPerSecond;
	}

	/** Summoned by the Alpha's howl: not needed to end phase 1, gone when phase 2 starts. */
	public boolean isSummoned() {
		return this.dataTracker.get(SUMMONED);
	}

	/** Makes it a summoned wolf, with phase 1's summoned health. */
	public void setSummoned() {
		this.dataTracker.set(SUMMONED, true);
		EntityAttributeInstance health = this.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
		if (health != null) {
			double extra = FrostboundConfig.get().alphaWolf.phaseOne.summonedHealth - health.getBaseValue();
			health.removeModifier(SUMMONED_HEALTH);
			health.addPersistentModifier(new EntityAttributeModifier(SUMMONED_HEALTH, extra, EntityAttributeModifier.Operation.ADD_VALUE));
		}
		this.setHealth(this.getMaxHealth());
	}

	/** One of the wolves phase 1 has to bring down: its Alpha is fighting in phase 1, and it isn't summoned. */
	public boolean goesDownInsteadOfDying() {
		if (this instanceof AlphaWolfEntity || this.isSummoned() || this.scattering) {
			return false;
		}
		// In phase 1 whether or not the fight has started: a wolf one-tapped in its sleep goes down too (and wakes the pack).
		AlphaWolfEntity alpha = this.getAlpha();
		return alpha != null && alpha.phase() == 1;
	}

	/**
	 * Out of the fight: it drops onto its side with a whimper, lets go of its target and turn, and can't
	 * be hurt until it gets up ({@link #getUp}). Its Alpha takes note ({@link AlphaWolfEntity#onWolfDowned}).
	 */
	public void goDown() {
		this.setHealth(1.0f);
		this.getNavigation().stop();
		super.setTarget(null);
		this.setAttacker(null);
		this.setInSittingPose(false);
		this.lunging = false;
		this.circling = false;
		this.setAction(WolfAction.DOWNED);
		this.playSound(SoundEvents.ENTITY_WOLF_WHINE, 1.2f, 0.8f);
		this.playSound(SoundEvents.ENTITY_WOLF_HURT, 1.0f, 0.7f);
		if (this.getWorld() instanceof ServerWorld world) {
			world.spawnParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getBodyY(0.5), this.getZ(), 14, 0.4, 0.2, 0.4, 0.03);
			world.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, this.getX(), this.getBodyY(0.8), this.getZ(), 4, 0.2, 0.1, 0.2, 0.1);
		}
		AlphaWolfEntity alpha = this.getAlpha();
		if (alpha != null) {
			alpha.onWolfDowned(this);
		}
	}

	/** Back on its feet, healed: gets up (WAKING) and goes for {@code target}, if any. */
	public void getUp(@Nullable LivingEntity target) {
		if (!this.isDowned()) {
			return;
		}
		this.setHealth(this.getMaxHealth());
		this.wakeTarget = target;
		this.pendingWake = -1;
		this.setAction(WolfAction.WAKING);
		this.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.0f, this.getSoundPitch());
	}

	@Override
	protected void applyDamage(DamageSource source, float amount) {
		super.applyDamage(source, amount);
		if (!this.getWorld().isClient && this.getHealth() <= 0.0f && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& this.goesDownInsteadOfDying()) {
			this.goDown();
		}
	}

	/** Summoned wolves drop nothing. */
	@Override
	protected void dropLoot(DamageSource source, boolean causedByPlayer) {
		if (!this.isSummoned()) {
			super.dropLoot(source, causedByPlayer);
		}
	}

	// --- The den: sleeping and waking ---

	@Nullable
	public BlockPos getDen() {
		return this.den;
	}

	@Nullable
	public BlockPos getBed() {
		return this.bed;
	}

	/** Makes this a den wolf: it lies down at {@code bed} and won't wander off for good (or despawn). */
	public void setDen(BlockPos den, @Nullable BlockPos bed) {
		this.den = den.toImmutable();
		this.bed = bed == null ? null : bed.toImmutable();
		this.setPersistent();
	}

	public boolean isSleeping() {
		return this.getAction() == WolfAction.SLEEPING;
	}

	/** Lies down where it stands and goes to sleep. */
	public void fallAsleep() {
		this.getNavigation().stop();
		super.setTarget(null);
		this.setAttacker(null);
		this.setInSittingPose(false);
		this.setBegging(false);
		this.lunging = false;
		this.calmTicks = 0;
		this.pendingWake = -1;
		this.setAction(WolfAction.SLEEPING);
	}

	/** Starts getting up in {@code delay} ticks; once up it goes for {@code target} (if any). */
	void wakeLater(int delay, @Nullable LivingEntity target) {
		if (!this.isSleeping()) {
			if (target != null && this.getTarget() == null && !this.getAction().isResting()) {
				this.setTarget(target);
			}
			return;
		}
		this.wakeTarget = target;
		if (this.pendingWake < 0 || delay < this.pendingWake) {
			this.pendingWake = delay;
		}
	}

	protected int wakeTicks() {
		return WAKE_TICKS;
	}

	/** Gets up now (the start of WAKING): a growl and a stretch. */
	protected void startWaking() {
		this.pendingWake = -1;
		this.setAction(WolfAction.WAKING);
		this.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.0f, this.getSoundPitch());
	}

	/** Up and ready: takes up the fight that woke it. */
	protected void finishWaking() {
		this.setAction(WolfAction.NONE);
		this.calmTicks = 0;
		LivingEntity target = this.wakeTarget;
		this.wakeTarget = null;
		if (target != null && PackGoals.isValidTarget(this, target)) {
			this.setTarget(target);
		}
	}

	/** The pack is broken: stop fighting, run from the player, and vanish once away (see {@link PackGoals.ScatterGoal}). */
	public void scatter() {
		if (this.scattering) {
			return;
		}
		this.scattering = true;
		this.scatterTicks = 0;
		this.setAction(WolfAction.NONE);
		super.setTarget(null);
		this.setAttacker(null);
		this.getNavigation().stop();
		this.playSound(SoundEvents.ENTITY_WOLF_WHINE, 1.0f, 0.9f + this.random.nextFloat() * 0.2f);
	}

	/** Gone in a puff of snow, without drops. */
	public void vanish() {
		if (this.getWorld() instanceof ServerWorld world) {
			world.spawnParticles(ParticleTypes.POOF, this.getX(), this.getBodyY(0.5), this.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
			world.spawnParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getBodyY(0.5), this.getZ(), 10, 0.4, 0.3, 0.4, 0.02);
		}
		this.discard();
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		// A scattering wolf won't be drawn back into the fight, even when hit, and a resting or downed one isn't up.
		if (target != null && (this.scattering || this.getAction().isResting() || this.isDowned())) {
			return;
		}
		super.setTarget(target);
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.isDowned() && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false; // down and out of the fight: nothing more to do to it
		}
		if (this.isGuardingRing() && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			if (this.getWorld() instanceof ServerWorld world && source.getAttacker() != null) {
				world.spawnParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getBodyY(0.6), this.getZ(), 6, 0.3, 0.2, 0.3, 0.02);
				this.playSound(SoundEvents.ENTITY_WOLF_GROWL, 0.8f, 1.4f);
			}
			return false; // holding the ring: it isn't part of this fight
		}
		boolean wasResting = this.getAction().isResting();
		boolean hurt = super.damage(source, amount);
		if (hurt) {
			this.lastHurtAge = this.age;
		}
		if (hurt && this.getAction() == WolfAction.LATCHED) {
			this.hitWhileLatched = true;
		}
		if (!this.getWorld().isClient && source.getAttacker() instanceof LivingEntity attacker && !(attacker instanceof PackWolfEntity)) {
			// Hit in its sleep (even brought down by the one blow, or killed outright): the whole pack wakes.
			if (wasResting || this.isDowned() || (!this.isAlive() && this.getAlpha() != null && !this.getAlpha().isFighting())) {
				AlphaWolfEntity alpha = this.getAlpha();
				if (alpha != null) {
					alpha.wake(attacker);
				} else {
					this.wakeLater(0, attacker);
				}
			}
		}
		return hurt;
	}

	@Override
	protected void mobTick() {
		super.mobTick();
		this.actionTicks++;
		if (this.lungeCooldown > 0) {
			this.lungeCooldown--;
		}
		WolfAction action = this.getAction();
		if (action == WolfAction.SLEEPING) {
			if (this.pendingWake >= 0 && this.pendingWake-- == 0) {
				this.startWaking();
			} else if (this.age % 20 == 0 && this.getHealth() < this.getMaxHealth()) {
				this.heal((float) FrostboundConfig.get().alphaWolf.den.sleepHealPerSecond);
			}
			return;
		}
		if (action == WolfAction.WAKING) {
			if (this.actionTicks >= this.wakeTicks()) {
				this.finishWaking();
			}
			return;
		}
		if (action == WolfAction.DOWNED) {
			// Its Alpha gone or the fight over without it: it gets up (and runs or goes home like the rest).
			AlphaWolfEntity alpha = this.getAlpha();
			// (The intermission gets the pack up one by one: see AlphaWolfEntity.tickIntermission.)
			if (alpha == null || alpha.phase() > 1 && !alpha.inIntermission() || !alpha.isFighting() && alpha.calmTicks > 40) {
				this.getUp(null);
			}
			return;
		}
		// Licking its wounds.
		if (this.age % 20 == 0 && this.age - this.lastHurtAge > AlphaWolfEntity.ticks(FrostboundConfig.get().alphaWolf.regen.delaySeconds)
				&& this.getHealth() < this.regenCap()) {
			this.setHealth(Math.min(this.regenCap(), this.getHealth() + this.regenPerSecond()));
		}

		LivingEntity target = this.getTarget();
		if (target != null && !PackGoals.isValidTarget(this, target)) {
			super.setTarget(null);
			target = null;
		}
		this.calmTicks = target == null ? this.calmTicks + 1 : 0;
		if (!(this instanceof AlphaWolfEntity) && !this.scattering && this.age % 20 == 0) {
			if (this.getAlpha() == null) {
				this.alphaMissingTicks += 20;
				if (this.alphaMissingTicks >= ALPHA_GRACE_TICKS) {
					this.scatter();
				}
			} else {
				this.alphaMissingTicks = 0;
			}
		}
	}

	@Override
	public void onDeath(DamageSource source) {
		super.onDeath(source);
		if (this.getWorld().isClient || this.scattering || this instanceof AlphaWolfEntity) {
			return;
		}
		AlphaWolfEntity alpha = this.getAlpha();
		if (alpha != null) {
			alpha.enrage(this);
		}
	}

	/** A pack wolf's coat: the local wolf, but never black (the Alpha's colour). */
	static RegistryEntry<WolfVariant> memberVariant(WorldAccess world, BlockPos pos) {
		RegistryEntry<WolfVariant> variant = WolfVariants.fromBiome(world.getRegistryManager(), world.getBiome(pos));
		return variant.matchesKey(WolfVariants.BLACK) ? variant(world, WolfVariants.ASHEN) : variant;
	}

	static RegistryEntry<WolfVariant> variant(WorldAccess world, RegistryKey<WolfVariant> key) {
		return world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(key)
				.<RegistryEntry<WolfVariant>>map(entry -> entry)
				.orElseGet(() -> WolfVariants.fromBiome(world.getRegistryManager(), world.getBiome(BlockPos.ORIGIN)));
	}

	// --- Not a pet: no taming, breeding, sitting, collars, leads or armour ---

	@Override
	public ActionResult interactMob(PlayerEntity player, Hand hand) {
		return ActionResult.PASS;
	}

	@Override
	public boolean isBreedingItem(ItemStack stack) {
		return false;
	}

	@Override
	public boolean canBreedWith(AnimalEntity other) {
		return false;
	}

	@Nullable
	@Override
	public WolfEntity createChild(ServerWorld world, PassiveEntity entity) {
		return null;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	/** Vanilla wolves calm down after a while; a pack wolf's anger is the pack's, handled by its goals. */
	@Override
	public void tickAngerLogic(ServerWorld world, boolean angerPersistent) {
	}

	@Override
	protected int getXpToDrop() {
		return this.isSummoned() ? 0 : 3;
	}

	/** Hostile monsters, gone in Peaceful. */
	@Override
	protected boolean isDisallowedInPeaceful() {
		return true;
	}

	/** A sleeping or downed wolf can't be shoved around the den. */
	@Override
	public boolean isPushable() {
		return !this.getAction().isResting() && !this.isDowned() && super.isPushable();
	}

	/** The raised, bristling tail of an angry wolf, except asleep (the model lays it down). */
	@Override
	public float getTailAngle() {
		return 1.5393804f;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		if (this.isSleeping()) {
			return SoundEvents.ENTITY_FOX_SLEEP;
		}
		return this.scattering || this.isDowned() ? SoundEvents.ENTITY_WOLF_WHINE : SoundEvents.ENTITY_WOLF_GROWL;
	}

	@Override
	protected float getSoundVolume() {
		return this.isSleeping() || this.isDowned() ? 0.5f : super.getSoundVolume();
	}

	@Override
	public SoundCategory getSoundCategory() {
		return SoundCategory.HOSTILE;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (this.alphaUuid != null) {
			nbt.putUuid("FrostboundAlpha", this.alphaUuid);
		}
		nbt.putBoolean("FrostboundScattering", this.scattering);
		if (this.den != null) {
			nbt.put("FrostboundDen", NbtHelper.fromBlockPos(this.den));
		}
		if (this.bed != null) {
			nbt.put("FrostboundBed", NbtHelper.fromBlockPos(this.bed));
		}
		// Asleep stays asleep, down stays down; anything mid-move comes back standing.
		nbt.putBoolean("FrostboundSleeping", this.isSleeping());
		nbt.putBoolean("FrostboundDowned", this.isDowned());
		nbt.putBoolean("FrostboundSummoned", this.isSummoned());
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.alphaUuid = nbt.containsUuid("FrostboundAlpha") ? nbt.getUuid("FrostboundAlpha") : null;
		this.scattering = nbt.getBoolean("FrostboundScattering");
		this.den = NbtHelper.toBlockPos(nbt, "FrostboundDen").orElse(null);
		this.bed = NbtHelper.toBlockPos(nbt, "FrostboundBed").orElse(null);
		this.setAction(nbt.getBoolean("FrostboundSleeping") ? WolfAction.SLEEPING
				: nbt.getBoolean("FrostboundDowned") ? WolfAction.DOWNED : WolfAction.NONE);
		this.dataTracker.set(SUMMONED, nbt.getBoolean("FrostboundSummoned"));
	}
}
