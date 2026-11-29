package com.frostbound.alpha;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.List;

/**
 * The Alpha's big moves. Each one is choreographed the same way, so a player can learn to read it:
 * a <b>tell</b> long enough to react to (a pose, a sound, and a marker on the ground), the
 * <b>action</b>, then a <b>recovery</b> where the Alpha is open to a counter-attack. None of them
 * can be cut off halfway by another goal, and while one runs the pack holds back
 * ({@link AlphaWolfEntity#canClaimLunge}).
 *
 * <pre>
 *  Pounce   POUNCE_WINDUP (24 t: red ring follows you, then stops)   → LEAPING (arc) → slam → RECOVERING (20 t)
 *  Charge   CHARGE_WINDUP (36 t: paws the ground; pale line shows the path, locked for the last 10 t)
 *                                                                     → CHARGING → hit you → RECOVERING
 *                                                                                → hit a wall → STUNNED (3 s, takes 1.5× damage)
 *  Roar     ROARING (30 t, once, on becoming Bloodied: rears, howls, shockwave at t 12)
 *  Pincer   COMMANDING (26 t: barks; two wolves crouch, pale lines to where each lands, each locked 8 t before it goes)
 *                                                                     → wolf 1 leaps (t 26), wolf 2 (t 38) → each RECOVERING (16 t)
 * </pre>
 */
public final class AlphaGoals {
	/** Ground marker colours: the Pounce's landing ring (red) and the Charge's path (pale frost). */
	static final DustParticleEffect POUNCE_MARK = new DustParticleEffect(new Vector3f(0.85f, 0.1f, 0.08f), 1.1f);
	static final DustParticleEffect POUNCE_LOCKED = new DustParticleEffect(new Vector3f(1.0f, 0.25f, 0.15f), 1.5f);
	private static final DustParticleEffect CHARGE_PATH = new DustParticleEffect(new Vector3f(0.82f, 0.9f, 1.0f), 1.3f);

	private AlphaGoals() {}

	/** Common checks for starting a big move. */
	private static boolean ready(AlphaWolfEntity alpha) {
		LivingEntity target = alpha.getTarget();
		return target != null && alpha.phase() >= 2 && alpha.duelOn() && alpha.moveCooldown <= 0 && alpha.isOnGround() && !alpha.isScattering() && !alpha.isCalling()
				&& !alpha.pendingRoar && !alpha.getAction().isResting() && !alpha.isPerformingMove()
				&& PackGoals.isValidTarget(alpha, target);
	}

	static double horizontalDistance(LivingEntity a, Vec3d b) {
		double dx = a.getX() - b.x;
		double dz = a.getZ() - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static void face(LivingEntity entity, Vec3d point) {
		float yaw = (float) (MathHelper.atan2(point.z - entity.getZ(), point.x - entity.getX()) * MathHelper.DEGREES_PER_RADIAN) - 90.0f;
		entity.setYaw(yaw);
		entity.setBodyYaw(yaw);
		entity.setHeadYaw(yaw);
	}

	/** A ring of {@code particle} on the ground around {@code center}. */
	static void ring(ServerWorld world, ParticleEffect particle, Vec3d center, double radius, int points, double phase) {
		for (int i = 0; i < points; i++) {
			double a = phase + i * Math.PI * 2.0 / points;
			world.spawnParticles(particle, center.x + Math.cos(a) * radius, center.y + 0.15, center.z + Math.sin(a) * radius, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	/** Hits every non-pack living thing within {@code radius} of {@code center} (and 2 blocks up or down). */
	private static List<LivingEntity> victims(AlphaWolfEntity alpha, Vec3d center, double radius) {
		Box box = new Box(center.x - radius, center.y - 1.0, center.z - radius, center.x + radius, center.y + 2.5, center.z + radius);
		return alpha.getWorld().getEntitiesByClass(LivingEntity.class, box, e -> e != alpha && e.isAlive() && !(e instanceof PackWolfEntity)
				&& !e.isSpectator() && horizontalDistance(e, center) <= radius);
	}

	/** {@link #victims}, plus its target if that's in range (a mock player in tests isn't in the world's entity lists). */
	static List<LivingEntity> victimsWithTarget(AlphaWolfEntity alpha, Vec3d center, double radius) {
		List<LivingEntity> victims = new java.util.ArrayList<>(victims(alpha, center, radius));
		LivingEntity target = alpha.getTarget();
		if (target != null && target.isAlive() && !victims.contains(target) && horizontalDistance(target, center) <= radius
				&& target.getY() > center.y - 1.0 && target.getY() < center.y + 2.5) {
			victims.add(target);
		}
		return victims;
	}

	private static void tellBarPlayers(AlphaWolfEntity alpha, String key) {
		if (alpha.getWorld() instanceof ServerWorld world) {
			for (ServerPlayerEntity player : world.getPlayers()) {
				if (alpha.isBarShownTo(player)) {
					player.sendMessage(Text.translatable(key).formatted(Formatting.GRAY), true);
				}
			}
		}
	}

	/**
	 * Pounce, for closing a gap of 4.5–13 blocks: the Alpha crouches low with its rear up and a red ring
	 * marks where it will land. For most of the windup the ring follows the target; for the last
	 * {@link #LOCK_TICKS} it stops (brighter, with a snarl), and stepping out of it dodges the slam.
	 *
	 * In phase 2 it can also: <b>chain</b> (land and go again at once, a shorter tell; the last one leaves
	 * it winded for longer), <b>Prowl</b> first (run the inside of the ring round behind you, low and fast,
	 * then pounce from there) and <b>reach</b> (anyone standing up on something, any height, gets leapt at
	 * from wherever it is).
	 */
	public static final class PounceGoal extends Goal {
		private enum Phase { PROWL, WINDUP, AIR, RECOVER, DONE }

		public static final double MIN_RANGE = 4.5;
		public static final double MAX_RANGE = 13.0;
		public static final int LOCK_TICKS = 10;

		private final AlphaWolfEntity alpha;
		private Phase phase = Phase.DONE;
		private int ticks;
		private Vec3d landing = Vec3d.ZERO;
		private Vec3d start = Vec3d.ZERO;
		private int airTicks;
		private double height;
		/** This windup's length, chained Pounces left, whether one has chained, and how long this recovery lasts. */
		private int windupTicks;
		private int chainsLeft;
		private boolean chained;
		private int recoverTicks;
		/** Reaching up at prey on a perch; how far round the ring it has prowled. */
		private boolean reach;
		private double prowlAngle;

		public PounceGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			if (!ready(this.alpha)) {
				return false;
			}
			LivingEntity target = this.alpha.getTarget();
			double distance = this.alpha.distanceTo(target);
			if (elevated(this.alpha, target)) {
				return true; // up on something: nowhere is out of reach
			}
			// When the pick is a Charge and one is possible, leave it to the Charge.
			if (this.alpha.nextMoveIsCharge && ChargeGoal.possible(this.alpha, target)) {
				return false;
			}
			return distance >= MIN_RANGE && distance <= MAX_RANGE && Math.abs(target.getY() - this.alpha.getY()) < 4.0;
		}

		/** Phase 2 on: prey standing well above the Alpha, within a Pounce across. */
		static boolean elevated(AlphaWolfEntity alpha, LivingEntity target) {
			return alpha.phase() >= 2 && target.getY() - alpha.getY() > 1.5
					&& PackTactics.horizontalSquaredDistance(alpha.getPos(), target.getPos()) <= MAX_RANGE * MAX_RANGE;
		}

		@Override
		public boolean shouldContinue() {
			return this.phase != Phase.DONE && this.alpha.isAlive();
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void start() {
			FrostboundConfig.AlphaWolfOptions config = FrostboundConfig.get().alphaWolf;
			LivingEntity target = this.alpha.getTarget();
			this.reach = elevated(this.alpha, target);
			this.chained = false;
			boolean duel = this.alpha.phase() >= 2;
			double chance = this.alpha.isBloodied() ? config.phaseTwo.bloodiedPounceChainChance : config.phaseTwo.pounceChainChance;
			this.chainsLeft = duel && !this.reach && this.alpha.getRandom().nextFloat() < chance ? 1 : 0;
			if (duel && !this.reach && this.alpha.ringCenter() != null && this.alpha.prowlCooldown <= 0 && this.alpha.getRandom().nextFloat() < 0.6f) {
				this.phase = Phase.PROWL;
				this.ticks = 0;
				Vec3d from = this.alpha.getPos().subtract(this.alpha.ringCenter());
				this.prowlAngle = Math.atan2(from.z, from.x);
				this.alpha.setAction(WolfAction.PROWLING);
				this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.8f, 0.7f);
				this.alpha.prowlCooldown = AlphaWolfEntity.ticks(config.phaseTwo.prowlCooldownSeconds);
				return;
			}
			this.windUp(duel ? config.phaseTwo.pounceWindupTicks : config.pounce.windupTicks);
		}

		private void windUp(int ticks) {
			this.phase = Phase.WINDUP;
			this.ticks = 0;
			this.windupTicks = ticks;
			this.landing = this.alpha.getTarget() != null ? this.alpha.getTarget().getPos() : this.alpha.getPos();
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.POUNCE_WINDUP);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.0f, this.chained ? 0.65f : 0.5f);
		}

		/**
		 * The Prowl: round the inside of the ring, low and fast, towards the side behind its prey (where the
		 * prey isn't looking), then the Pounce from there.
		 */
		private void prowl(ServerWorld world) {
			FrostboundConfig.PhaseTwo config = FrostboundConfig.get().alphaWolf.phaseTwo;
			LivingEntity target = this.alpha.getTarget();
			Vec3d center = this.alpha.ringCenter();
			if (target == null || center == null || !target.isAlive()) {
				this.phase = Phase.DONE;
				return;
			}
			Vec3d behind = target.getPos().subtract(Vec3d.fromPolar(0.0f, target.getHeadYaw()).multiply(6.0)).subtract(center);
			double want = Math.atan2(behind.z, behind.x);
			double gap = MathHelper.wrapDegrees((want - this.prowlAngle) * MathHelper.DEGREES_PER_RADIAN) * MathHelper.RADIANS_PER_DEGREE;
			if (Math.abs(gap) < 0.35 || this.ticks >= config.prowlTicks) {
				this.windUp(config.prowlWindupTicks);
				return;
			}
			this.prowlAngle += Math.signum(gap) * 0.07;
			double r = this.alpha.ringRadius() - 2.5;
			Vec3d point = center.add(Math.cos(this.prowlAngle) * r, 0.0, Math.sin(this.prowlAngle) * r);
			if (this.ticks % 3 == 0 || this.alpha.getNavigation().isIdle()) {
				this.alpha.getNavigation().startMovingTo(point.x, point.y, point.z, 1.7);
			}
			if (this.ticks % 2 == 0) {
				BlockState ground = world.getBlockState(this.alpha.getSteppingPos());
				if (!ground.isAir()) {
					world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), this.alpha.getX(), this.alpha.getY() + 0.1,
							this.alpha.getZ(), 4, 0.3, 0.05, 0.3, 0.1);
				}
			}
			if (this.ticks % 12 == 0) {
				this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.2f, 0.8f);
			}
		}

		@Override
		public void stop() {
			WolfAction action = this.alpha.getAction();
			if (action == WolfAction.POUNCE_WINDUP || action == WolfAction.LEAPING || action == WolfAction.RECOVERING || action == WolfAction.PROWLING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.getNavigation().stop();
			this.alpha.fallDistance = 0.0f;
			this.alpha.setMoveCooldown(this.alpha.moveInterval());
			this.phase = Phase.DONE;
		}

		@Override
		public void tick() {
			this.ticks++;
			if (!(this.alpha.getWorld() instanceof ServerWorld world)) {
				return;
			}
			FrostboundConfig.Pounce config = FrostboundConfig.get().alphaWolf.pounce;
			switch (this.phase) {
				case PROWL -> this.prowl(world);
				case WINDUP -> {
					this.alpha.getNavigation().stop();
					int lockAt = Math.max(1, this.windupTicks - Math.min(LOCK_TICKS, this.windupTicks / 2));
					LivingEntity target = this.alpha.getTarget();
					if (this.ticks < lockAt && target != null && target.isAlive()) {
						this.landing = target.getPos();
					} else if (this.ticks == lockAt) {
						// The ring stops: this is the moment to move.
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.2f, 0.75f);
						ring(world, ParticleTypes.CRIT, this.landing, config.radius, 20, 0.0);
					}
					face(this.alpha, this.landing);
					if (this.ticks % 2 == 0) {
						boolean locked = this.ticks >= lockAt;
						ring(world, locked ? POUNCE_LOCKED : POUNCE_MARK, this.landing, config.radius, locked ? 22 : 14, this.ticks * 0.08);
						if (locked) {
							ring(world, POUNCE_MARK, this.landing, config.radius * 0.5, 9, -this.ticks * 0.1);
						}
					}
					if (this.ticks >= this.windupTicks) {
						this.leap();
					}
				}
				case AIR -> {
					this.alpha.fallDistance = 0.0f;
					double t = Math.min(1.0, (double) this.ticks / this.airTicks);
					Vec3d along = this.start.lerp(this.landing, t);
					Vec3d desired = along.add(0.0, 4.0 * this.height * t * (1.0 - t), 0.0);
					this.alpha.setVelocity(desired.subtract(this.alpha.getPos()));
					this.alpha.velocityDirty = true;
					face(this.alpha, this.landing.add(this.landing.subtract(this.start)));
					if (this.ticks % 2 == 0) {
						world.spawnParticles(ParticleTypes.SNOWFLAKE, this.alpha.getX(), this.alpha.getBodyY(0.5), this.alpha.getZ(), 2, 0.3, 0.2, 0.3, 0.0);
					}
					boolean blocked = this.alpha.horizontalCollision && this.ticks > 3;
					if (this.ticks > this.airTicks || blocked || (this.alpha.isOnGround() && this.ticks > this.airTicks / 2)) {
						this.slam(world, config);
					}
				}
				case RECOVER -> {
					this.alpha.getNavigation().stop();
					if (this.ticks % 10 == 1) {
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_PANT, 1.0f, 0.6f);
					}
					if (this.ticks >= this.recoverTicks) {
						LivingEntity target = this.alpha.getTarget();
						if (this.chainsLeft > 0 && target != null && PackGoals.isValidTarget(this.alpha, target) && this.alpha.duelOn()
								&& this.alpha.distanceTo(target) <= MAX_RANGE) {
							// Straight into another.
							this.chainsLeft--;
							this.chained = true;
							this.windUp(FrostboundConfig.get().alphaWolf.phaseTwo.chainWindupTicks);
						} else {
							this.phase = Phase.DONE;
						}
					}
				}
				case DONE -> {
				}
			}
		}

		private void leap() {
			this.phase = Phase.AIR;
			this.ticks = 0;
			this.start = this.alpha.getPos();
			double distance = horizontalDistance(this.alpha, this.landing);
			this.airTicks = MathHelper.clamp((int) Math.round(distance * 1.2), 10, 18);
			this.height = Math.max(1.6 + distance * 0.12, this.landing.y - this.start.y + 1.8);
			this.alpha.setAction(WolfAction.LEAPING);
			this.alpha.playSound(SoundEvents.ENTITY_GOAT_LONG_JUMP, 2.0f, 0.7f);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.0f, 0.55f);
		}

		private void slam(ServerWorld world, FrostboundConfig.Pounce config) {
			this.phase = Phase.RECOVER;
			this.ticks = 0;
			// Going again: barely a pause. Done: winded (longer after a chain).
			FrostboundConfig.PhaseTwo duel = FrostboundConfig.get().alphaWolf.phaseTwo;
			this.recoverTicks = this.chainsLeft > 0 ? 6 : this.chained ? duel.chainRecoverTicks
					: this.alpha.phase() >= 2 ? duel.pounceRecoverTicks : config.recoverTicks;
			this.alpha.setVelocity(Vec3d.ZERO);
			this.alpha.velocityDirty = true;
			this.alpha.fallDistance = 0.0f;
			this.alpha.setAction(WolfAction.RECOVERING);
			Vec3d center = this.alpha.getPos();
			for (LivingEntity victim : victimsWithTarget(this.alpha, center, config.radius)) {
				if (victim.damage(world.getDamageSources().mobAttack(this.alpha), (float) config.damage * this.alpha.hitMultiplier())) {
					victim.takeKnockback(0.9, center.x - victim.getX(), center.z - victim.getZ());
				}
			}
			BlockState ground = world.getBlockState(this.alpha.getSteppingPos());
			if (!ground.isAir()) {
				BlockStateParticleEffect dust = new BlockStateParticleEffect(ParticleTypes.BLOCK, ground);
				ring(world, dust, center, config.radius * 0.6, 16, 0.0);
				ring(world, dust, center, config.radius, 24, 0.1);
			}
			ring(world, ParticleTypes.POOF, center, config.radius, 16, 0.0);
			world.spawnParticles(ParticleTypes.SNOWFLAKE, center.x, center.y + 0.3, center.z, 40, config.radius * 0.5, 0.2, config.radius * 0.5, 0.08);
			world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_HOSTILE_BIG_FALL, SoundCategory.HOSTILE, 1.6f, 0.7f);
			world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.HOSTILE, 1.4f, 0.6f);
		}
	}

	/**
	 * Charge, once Bloodied, at 6–18 blocks with a clear line: the Alpha lowers its head and paws the
	 * ground three times while a pale line on the ground shows its path. For the last
	 * {@code lockTicks} it stops turning (a snort), then runs the line at full tilt. A hit is heavy and
	 * throws you back. If the line ends at a wall or pillar, it runs into it and is stunned.
	 */
	public static final class ChargeGoal extends Goal {
		private enum Phase { WINDUP, RUN, STUNNED, RECOVER, DONE }

		public static final double MIN_RANGE = 6.0;
		private static final int RECOVER_TICKS = 16;

		private final AlphaWolfEntity alpha;
		private Phase phase = Phase.DONE;
		private int ticks;
		private Vec3d direction = Vec3d.ZERO;
		private Vec3d runStart = Vec3d.ZERO;

		public ChargeGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return this.alpha.nextMoveIsCharge && ready(this.alpha) && possible(this.alpha, this.alpha.getTarget());
		}

		/** Bloodied, 6 to (maxDistance − 2) blocks away, about level, and in sight. */
		public static boolean possible(AlphaWolfEntity alpha, LivingEntity target) {
			double distance = alpha.distanceTo(target);
			return (alpha.isBloodied() || alpha.phase() >= 2) && distance >= MIN_RANGE && distance <= FrostboundConfig.get().alphaWolf.charge.maxDistance - 2.0
					&& Math.abs(target.getY() - alpha.getY()) < 2.0 && alpha.canSee(target);
		}

		@Override
		public boolean shouldContinue() {
			return this.phase != Phase.DONE && this.alpha.isAlive();
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void start() {
			this.phase = Phase.WINDUP;
			this.ticks = 0;
			this.aimAt(this.alpha.getTarget());
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.CHARGE_WINDUP);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.5f, 0.4f);
		}

		@Override
		public void stop() {
			WolfAction action = this.alpha.getAction();
			if (action == WolfAction.CHARGE_WINDUP || action == WolfAction.CHARGING || action == WolfAction.STUNNED
					|| action == WolfAction.RECOVERING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.setInSittingPose(false);
			this.alpha.setMoveCooldown(this.alpha.moveInterval());
			this.phase = Phase.DONE;
		}

		private void aimAt(LivingEntity target) {
			Vec3d toward = new Vec3d(target.getX() - this.alpha.getX(), 0.0, target.getZ() - this.alpha.getZ());
			if (toward.lengthSquared() > 1.0E-6) {
				this.direction = toward.normalize();
			}
		}

		/** Where the charge would stop: the first block in its way at chest height, or its full distance. */
		public Vec3d pathEnd() {
			double max = FrostboundConfig.get().alphaWolf.charge.maxDistance;
			Vec3d from = this.alpha.getPos().add(0.0, 0.6, 0.0);
			Vec3d to = from.add(this.direction.multiply(max));
			BlockHitResult hit = this.alpha.getWorld().raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
					RaycastContext.FluidHandling.NONE, this.alpha));
			return hit.getType() == HitResult.Type.MISS ? to : hit.getPos();
		}

		@Override
		public void tick() {
			this.ticks++;
			if (!(this.alpha.getWorld() instanceof ServerWorld world)) {
				return;
			}
			FrostboundConfig.Charge config = FrostboundConfig.get().alphaWolf.charge;
			switch (this.phase) {
				case WINDUP -> {
					this.alpha.getNavigation().stop();
					int lockAt = Math.max(1, config.windupTicks - config.lockTicks);
					LivingEntity target = this.alpha.getTarget();
					if (this.ticks < lockAt && target != null && target.isAlive()) {
						this.aimAt(target);
					} else if (this.ticks == lockAt) {
						this.alpha.playSound(SoundEvents.ENTITY_HORSE_BREATHE, 2.0f, 0.5f);
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.5f, 0.35f);
					}
					face(this.alpha, this.alpha.getPos().add(this.direction));
					if (this.ticks == 6 || this.ticks == 16 || this.ticks == 26) {
						this.pawTheGround(world);
					}
					// The path, from a little before it locks: you can see where it'll go, and where it'll stop.
					if (this.ticks >= lockAt - 8 && this.ticks % 2 == 0) {
						this.drawPath(world, this.ticks >= lockAt);
					}
					if (this.ticks >= config.windupTicks) {
						this.phase = Phase.RUN;
						this.ticks = 0;
						this.runStart = this.alpha.getPos();
						this.alpha.setAction(WolfAction.CHARGING);
						world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_RAVAGER_ROAR,
								SoundCategory.HOSTILE, 1.4f, 1.5f);
					}
				}
				case RUN -> this.run(world, config);
				case STUNNED -> {
					this.alpha.getNavigation().stop();
					if (this.ticks % 3 == 0) {
						// Stars circling its head.
						double a = this.ticks * 0.35;
						for (int i = 0; i < 3; i++) {
							double b = a + i * Math.PI * 2.0 / 3.0;
							world.spawnParticles(ParticleTypes.CRIT, this.alpha.getX() + Math.cos(b) * 0.6, this.alpha.getEyeY() + 0.55,
									this.alpha.getZ() + Math.sin(b) * 0.6, 1, 0.0, 0.0, 0.0, 0.0);
						}
					}
					if (this.ticks >= AlphaWolfEntity.ticks(config.stunSeconds)) {
						this.alpha.setInSittingPose(false);
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_SHAKE, 1.2f, 0.7f);
						this.recover();
					}
				}
				case RECOVER -> {
					this.alpha.getNavigation().stop();
					if (this.ticks >= RECOVER_TICKS) {
						this.phase = Phase.DONE;
					}
				}
				case DONE -> {
				}
			}
		}

		private void pawTheGround(ServerWorld world) {
			BlockState ground = world.getBlockState(this.alpha.getSteppingPos());
			Vec3d paw = this.alpha.getPos().add(this.direction.multiply(0.5));
			if (!ground.isAir()) {
				world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), paw.x, paw.y + 0.1, paw.z, 10,
						0.25, 0.05, 0.25, 0.15);
				world.playSound(null, paw.x, paw.y, paw.z, ground.getSoundGroup().getHitSound(), SoundCategory.HOSTILE, 1.5f, 0.6f);
			}
			world.spawnParticles(ParticleTypes.CLOUD, paw.x, paw.y + 0.6, paw.z, 2, 0.1, 0.05, 0.1, 0.01);
		}

		private void drawPath(ServerWorld world, boolean locked) {
			Vec3d from = this.alpha.getPos();
			Vec3d end = this.pathEnd();
			double length = horizontalDistance(this.alpha, end);
			for (double d = 1.0; d < length; d += 0.7) {
				Vec3d p = from.add(this.direction.multiply(d));
				world.spawnParticles(CHARGE_PATH, p.x, p.y + 0.12, p.z, 1, 0.05, 0.0, 0.05, 0.0);
			}
			if (locked && length < FrostboundConfig.get().alphaWolf.charge.maxDistance - 0.5) {
				// It will hit something there: mark the impact.
				world.spawnParticles(ParticleTypes.CRIT, end.x, end.y, end.z, 3, 0.2, 0.3, 0.2, 0.05);
			}
		}

		private void run(ServerWorld world, FrostboundConfig.Charge config) {
			// It ran into something solid last tick: stunned.
			if (this.alpha.horizontalCollision && this.ticks > 1) {
				this.stun(world);
				return;
			}
			for (LivingEntity victim : victims(this.alpha, this.alpha.getPos(), this.alpha.getWidth() * 0.5 + 0.9)) {
				if (victim.damage(world.getDamageSources().mobAttack(this.alpha), (float) config.damage * this.alpha.hitMultiplier())) {
					victim.takeKnockback(1.6, -this.direction.x, -this.direction.z);
					victim.addVelocity(0.0, 0.3, 0.0);
					victim.velocityModified = true;
					world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK,
							SoundCategory.HOSTILE, 1.5f, 0.6f);
				}
				this.skidToAStop();
				return;
			}
			double travelled = horizontalDistance(this.alpha, this.runStart);
			if (travelled >= config.maxDistance || this.ticks > config.maxDistance / config.speed + 10) {
				this.skidToAStop();
				return;
			}
			face(this.alpha, this.alpha.getPos().add(this.direction));
			Vec3d velocity = this.alpha.getVelocity();
			this.alpha.setVelocity(this.direction.x * config.speed, velocity.y, this.direction.z * config.speed);
			this.alpha.velocityDirty = true;
			BlockState ground = world.getBlockState(this.alpha.getSteppingPos());
			if (!ground.isAir()) {
				world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), this.alpha.getX(), this.alpha.getY() + 0.1,
						this.alpha.getZ(), 4, 0.4, 0.05, 0.4, 0.1);
			}
			world.spawnParticles(ParticleTypes.SNOWFLAKE, this.alpha.getX(), this.alpha.getBodyY(0.4), this.alpha.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
		}

		private void skidToAStop() {
			this.alpha.setVelocity(this.alpha.getVelocity().multiply(0.2, 1.0, 0.2));
			this.alpha.velocityDirty = true;
			this.recover();
		}

		private void recover() {
			this.phase = Phase.RECOVER;
			this.ticks = 0;
			this.alpha.setAction(WolfAction.RECOVERING);
		}

		/** Ran into a wall: knocked silly, sitting with its head swaying, and easier to hurt. */
		private void stun(ServerWorld world) {
			this.phase = Phase.STUNNED;
			this.ticks = 0;
			this.alpha.setVelocity(this.direction.multiply(-0.25).add(0.0, 0.2, 0.0));
			this.alpha.velocityDirty = true;
			this.alpha.setAction(WolfAction.STUNNED);
			this.alpha.setInSittingPose(true);
			Vec3d front = this.alpha.getPos().add(this.direction.multiply(this.alpha.getWidth() * 0.5 + 0.3)).add(0.0, 0.6, 0.0);
			BlockState wall = world.getBlockState(BlockPos.ofFloored(front));
			if (!wall.isAir()) {
				world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, wall), front.x, front.y, front.z, 30, 0.3, 0.4, 0.3, 0.2);
				world.playSound(null, front.x, front.y, front.z, wall.getSoundGroup().getBreakSound(), SoundCategory.HOSTILE, 2.0f, 0.5f);
			}
			world.spawnParticles(ParticleTypes.CRIT, front.x, front.y, front.z, 15, 0.3, 0.3, 0.3, 0.3);
			world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(),
					SoundCategory.HOSTILE, 0.5f, 1.7f);
			world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_WOLF_HURT, SoundCategory.HOSTILE,
					2.0f, 0.6f);
			tellBarPlayers(this.alpha, "entity.frostbound.alpha_wolf.stunned");
		}

		/** Test hook: whether it's stunned right now. */
		public boolean isStunned() {
			return this.phase == Phase.STUNNED;
		}
	}

	/**
	 * Pincer, with two or more wolves near its prey: the Alpha stops, stands tall and barks an order
	 * (COMMANDING), and the two wolves most nearly opposite each other round the prey drop into a crouch.
	 * A pale line on the ground runs from each to where it will land, following the prey until
	 * {@code lockTicks} before that wolf goes. The first leaps at {@code windupTicks}, the second
	 * {@code staggerTicks} later from the other side (so dodging one can put you under the other); each
	 * stands winded after landing. Meanwhile the Alpha stands and watches (an opening) and the rest of
	 * the pack holds back. The wolves' side is {@link PackGoals.PincerGoal}.
	 */
	public static final class PincerGoal extends Goal {
		private enum Phase { COMMAND, WATCH, DONE }

		private final AlphaWolfEntity alpha;
		private Phase phase = Phase.DONE;
		private PackWolfEntity[] pair;

		public PincerGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = this.alpha.getTarget();
			if (target == null || this.alpha.phase() >= 2 || this.alpha.pincerCooldown > 0 || !this.alpha.isOnGround() || this.alpha.isScattering() || this.alpha.isCalling()
					|| this.alpha.pendingRoar || this.alpha.getAction().isResting() || this.alpha.isPerformingMove()
					|| !PackGoals.isValidTarget(this.alpha, target)) {
				return false;
			}
			this.pair = this.alpha.pincerPair(target);
			return this.pair != null;
		}

		@Override
		public boolean shouldContinue() {
			return this.phase != Phase.DONE && this.alpha.isAlive();
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void start() {
			this.phase = Phase.COMMAND;
			this.alpha.beginPincer(this.alpha.getTarget(), this.pair);
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.COMMANDING);
			this.bark(0.55f);
		}

		@Override
		public void stop() {
			if (this.alpha.getAction() == WolfAction.COMMANDING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.endPincer();
			this.phase = Phase.DONE;
			this.pair = null;
		}

		private void bark(float pitch) {
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_AMBIENT, 2.5f, pitch);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.5f, 0.5f);
		}

		@Override
		public void tick() {
			AlphaWolfEntity.Pincer pincer = this.alpha.pincer();
			if (pincer == null || !(this.alpha.getWorld() instanceof ServerWorld world)) {
				this.phase = Phase.DONE;
				return;
			}
			pincer.ticks++;
			int ticks = pincer.ticks();
			FrostboundConfig.Pincer config = FrostboundConfig.get().alphaWolf.pincer;
			LivingEntity prey = pincer.prey;
			this.alpha.getNavigation().stop();
			if (prey.isAlive()) {
				face(this.alpha, prey.getPos());
			}
			boolean preyGone = !PackGoals.isValidTarget(this.alpha, prey);
			if (this.phase == Phase.COMMAND) {
				if (ticks == 7) {
					this.bark(0.6f); // the second bark of the order
				}
				// Each wolf's line follows the prey until shortly before that wolf leaps, then stops.
				boolean anyLeft = false;
				for (int i = 0; i < 2; i++) {
					PackWolfEntity wolf = pincer.wolves[i];
					int leapAt = AlphaWolfEntity.Pincer.leapAt(i);
					if (!wolf.isAlive() || wolf.isDowned() || ticks >= leapAt) {
						continue;
					}
					anyLeft = true;
					int lockAt = leapAt - config.lockTicks;
					if (ticks < lockAt && !preyGone) {
						pincer.landing[i] = AlphaWolfEntity.Pincer.landingFor(prey, wolf);
					} else if (ticks == lockAt) {
						wolf.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.4f, 1.2f);
						world.spawnParticles(ParticleTypes.CRIT, pincer.landing[i].x, pincer.landing[i].y + 0.2, pincer.landing[i].z, 6, 0.2, 0.05, 0.2, 0.1);
					}
					if (ticks % 2 == 0) {
						line(world, ticks >= lockAt ? PackGoals.PINCER_LOCKED : PackGoals.PINCER_LINE, wolf.getPos(), pincer.landing[i], ticks);
					}
				}
				if (ticks >= config.windupTicks) {
					// The order's given: stand and watch.
					this.alpha.setAction(WolfAction.NONE);
					if (!anyLeft) {
						this.phase = Phase.WATCH;
					}
				}
				if (preyGone && ticks < config.windupTicks) {
					this.phase = Phase.DONE; // nothing left to send them at: called off
				}
			} else if (this.phase == Phase.WATCH) {
				boolean finished = (pincer.done[0] || !pincer.wolves[0].isAlive() || pincer.wolves[0].isDowned())
						&& (pincer.done[1] || !pincer.wolves[1].isAlive() || pincer.wolves[1].isDowned());
				if (finished || ticks > AlphaWolfEntity.Pincer.leapAt(1) + 50) {
					this.phase = Phase.DONE;
				}
			}
		}

		/** A dotted line of {@code particle} along the ground from {@code from} to {@code to}, crawling towards the end. */
		private static void line(ServerWorld world, ParticleEffect particle, Vec3d from, Vec3d to, int ticks) {
			Vec3d along = to.subtract(from);
			double length = Math.sqrt(along.x * along.x + along.z * along.z);
			int points = Math.max(2, (int) (length / 0.5));
			double crawl = (ticks % 6) / 6.0;
			for (int i = 0; i < points; i++) {
				double t = (i + crawl) / points;
				world.spawnParticles(particle, from.x + along.x * t, MathHelper.lerp(t, from.y, to.y) + 0.15, from.z + along.z * t, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
	}

	/**
	 * Close the Ring, phase 1, with three or more wolves round its prey. The Alpha stands tall and barks
	 * three times (COMMANDING) and every wolf round the prey drops into a crouch. A pale ring on the ground
	 * closes in on the prey from where the wolves are, following it; {@code ringLockTicks} before they go it
	 * stops, and turns into a red ring the size of the landing ({@code ringRadius}). At {@code ringWindupTicks}
	 * they all leap at once and land together: anyone still inside the red ring takes {@code ringDamage}
	 * once. Then they stand winded side by side ({@code ringRecoverTicks}): the opening for dodging it.
	 * The wolves' side is {@link PackGoals.RingRushGoal}.
	 */
	public static final class CloseTheRingGoal extends Goal {
		private enum Phase { COMMAND, WATCH, DONE }

		private final AlphaWolfEntity alpha;
		private Phase phase = Phase.DONE;
		private List<PackWolfEntity> wolves;

		public CloseTheRingGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = this.alpha.getTarget();
			if (target == null || this.alpha.phase() != 1 || this.alpha.ringCooldown > 0 || !this.alpha.isOnGround() || this.alpha.isScattering()
					|| this.alpha.isCalling() || this.alpha.getAction().isResting() || this.alpha.isPerformingMove()
					|| !PackGoals.isValidTarget(this.alpha, target)) {
				return false;
			}
			this.wolves = this.alpha.ringWolves(target);
			return this.wolves != null;
		}

		@Override
		public boolean shouldContinue() {
			return this.phase != Phase.DONE && this.alpha.isAlive() && this.alpha.rush() != null;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void start() {
			this.phase = Phase.COMMAND;
			this.alpha.beginRush(this.alpha.getTarget(), this.wolves);
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.COMMANDING);
			this.bark(0.5f);
		}

		@Override
		public void stop() {
			if (this.alpha.getAction() == WolfAction.COMMANDING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.endRush();
			this.phase = Phase.DONE;
			this.wolves = null;
		}

		private void bark(float pitch) {
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_AMBIENT, 2.5f, pitch);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.2f, 0.45f);
		}

		@Override
		public void tick() {
			AlphaWolfEntity.RingRush rush = this.alpha.rush();
			if (rush == null || !(this.alpha.getWorld() instanceof ServerWorld world)) {
				this.phase = Phase.DONE;
				return;
			}
			rush.ticks++;
			int ticks = rush.ticks();
			FrostboundConfig.PhaseOne config = FrostboundConfig.get().alphaWolf.phaseOne;
			LivingEntity prey = rush.prey;
			this.alpha.getNavigation().stop();
			if (prey.isAlive()) {
				face(this.alpha, prey.getPos());
			}
			boolean preyGone = !PackGoals.isValidTarget(this.alpha, prey);
			int lockAt = config.ringWindupTicks - config.ringLockTicks;
			int landAt = config.ringWindupTicks + AlphaWolfEntity.RingRush.AIR_TICKS;
			if (this.phase == Phase.COMMAND) {
				if (ticks == 5) {
					this.bark(0.55f);
				} else if (ticks == 10) {
					this.bark(0.6f);
				}
				if (ticks < lockAt && !preyGone) {
					rush.center = prey.getPos();
				} else if (ticks == lockAt) {
					// The ring stops: get out now.
					for (PackWolfEntity wolf : rush.wolves) {
						wolf.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.2f, 1.25f);
					}
					ring(world, ParticleTypes.CRIT, rush.center, config.ringRadius, 18, 0.0);
				}
				if (ticks % 2 == 0) {
					if (ticks < lockAt) {
						// Closing in from the wolves to the landing.
						double t = (double) ticks / lockAt;
						double r = MathHelper.lerp(t * t, rush.startRadius, config.ringRadius);
						ring(world, PackGoals.PINCER_LINE, rush.center, r, Math.max(12, (int) (r * 6)), ticks * 0.05);
					} else {
						ring(world, POUNCE_LOCKED, rush.center, config.ringRadius, 20, ticks * 0.08);
						ring(world, POUNCE_MARK, rush.center, config.ringRadius * 0.5, 9, -ticks * 0.1);
					}
				}
				if (preyGone && ticks < config.ringWindupTicks) {
					this.phase = Phase.DONE; // called off
					return;
				}
				if (ticks >= config.ringWindupTicks) {
					this.alpha.setAction(WolfAction.NONE);
					world.playSound(null, rush.center.x, rush.center.y, rush.center.z, SoundEvents.ENTITY_GOAT_LONG_JUMP, SoundCategory.HOSTILE, 1.5f, 1.1f);
					this.phase = Phase.WATCH;
				}
			} else if (this.phase == Phase.WATCH) {
				if (ticks == landAt) {
					this.land(world, rush, config);
				}
				if (ticks >= landAt + config.ringRecoverTicks) {
					this.phase = Phase.DONE;
				}
			}
		}

		/** They land together: anyone still inside the ring is caught, once. */
		private void land(ServerWorld world, AlphaWolfEntity.RingRush rush, FrostboundConfig.PhaseOne config) {
			rush.landed = true;
			Vec3d center = rush.center;
			PackWolfEntity biter = rush.wolves.stream().filter(w -> w.isAlive() && !w.isDowned()).findFirst().orElse(null);
			LivingEntity prey = rush.prey;
			if (biter != null && prey.isAlive() && horizontalDistance(prey, center) <= config.ringRadius && Math.abs(prey.getY() - center.y) < 2.0
					&& prey.damage(world.getDamageSources().mobAttack(biter), (float) config.ringDamage)) {
				rush.hit = true;
				prey.addVelocity(0.0, 0.3, 0.0);
				prey.velocityModified = true;
			}
			BlockState ground = world.getBlockState(BlockPos.ofFloored(center).down());
			if (!ground.isAir()) {
				ring(world, new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), center, config.ringRadius, 20, 0.0);
			}
			world.spawnParticles(ParticleTypes.SNOWFLAKE, center.x, center.y + 0.3, center.z, 30, config.ringRadius * 0.5, 0.2, config.ringRadius * 0.5, 0.06);
			world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_WOLF_GROWL, SoundCategory.HOSTILE, 1.8f, 1.1f);
			world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.HOSTILE, 1.2f, 0.8f);
		}
	}

	/**
	 * Rebuff, phase 1: crowd the Alpha (stay within {@code rebuffRange} for {@code rebuffAfterTicks}) and it
	 * drops into a snarl ({@code rebuffWindupTicks}, CROUCH), then swats you away: damage and a hard shove
	 * if you're still close. Never while it howls (that's when you're meant to be close).
	 */
	public static final class RebuffGoal extends Goal {
		private final AlphaWolfEntity alpha;
		private int ticks;

		public RebuffGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			FrostboundConfig.PhaseOne config = FrostboundConfig.get().alphaWolf.phaseOne;
			LivingEntity target = this.alpha.getTarget();
			return target != null && this.alpha.phase() == 1 && this.alpha.crowdedTicks >= config.rebuffAfterTicks && this.alpha.rebuffCooldown <= 0
					&& !this.alpha.isCalling() && !this.alpha.isPerformingMove() && this.alpha.isOnGround() && PackGoals.isValidTarget(this.alpha, target);
		}

		@Override
		public boolean shouldContinue() {
			return this.ticks <= FrostboundConfig.get().alphaWolf.phaseOne.rebuffWindupTicks + 6 && this.alpha.isAlive();
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void start() {
			this.ticks = 0;
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.CROUCH);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.2f, 0.45f);
		}

		@Override
		public void stop() {
			if (this.alpha.getAction() == WolfAction.CROUCH) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.rebuffCooldown = FrostboundConfig.get().alphaWolf.phaseOne.rebuffCooldownTicks;
			this.alpha.crowdedTicks = 0;
		}

		@Override
		public void tick() {
			this.ticks++;
			FrostboundConfig.PhaseOne config = FrostboundConfig.get().alphaWolf.phaseOne;
			LivingEntity target = this.alpha.getTarget();
			this.alpha.getNavigation().stop();
			if (target != null) {
				face(this.alpha, target.getPos());
			}
			if (this.ticks == config.rebuffWindupTicks && this.alpha.getWorld() instanceof ServerWorld world) {
				this.alpha.setAction(WolfAction.NONE);
				this.alpha.swingHand(net.minecraft.util.Hand.MAIN_HAND);
				this.alpha.playSound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.5f, 0.6f);
				world.spawnParticles(ParticleTypes.SNOWFLAKE, this.alpha.getX(), this.alpha.getBodyY(0.5), this.alpha.getZ(), 16, 0.6, 0.3, 0.6, 0.06);
				double reach = config.rebuffRange + 0.75;
				if (target != null && target.isAlive() && this.alpha.squaredDistanceTo(target) <= reach * reach) {
					target.damage(world.getDamageSources().mobAttack(this.alpha), (float) config.rebuffDamage);
					target.takeKnockback(config.rebuffKnockback, this.alpha.getX() - target.getX(), this.alpha.getZ() - target.getZ());
					target.addVelocity(0.0, 0.3, 0.0);
					target.velocityModified = true;
				}
			}
		}
	}

	/**
	 * Phase 1: the Alpha keeps to its post (its bed on the dais, or where the fight started), facing its
	 * prey and leaving the biting to the pack. It still howls, orders and rebuffs from there.
	 */
	public static final class HoldPostGoal extends Goal {
		private final AlphaWolfEntity alpha;

		public HoldPostGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			if (!this.alpha.isFighting() || this.alpha.isScattering()) {
				return false;
			}
			// Phase 1: always. Phase 2: while its target is outside the ring (it waits in the middle, healing).
			return (this.alpha.phase() == 1 && this.alpha.post() != null)
					|| (this.alpha.phase() == 2 && this.alpha.ringCenter() != null && !this.alpha.inIntermission() && !this.alpha.duelOn());
		}

		@Override
		public boolean shouldContinue() {
			return this.canStart();
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			this.alpha.getNavigation().stop();
		}

		@Override
		public void tick() {
			BlockPos post = this.alpha.holdPoint();
			LivingEntity target = this.alpha.getTarget();
			if (post == null || target == null) {
				return;
			}
			double away = this.alpha.squaredDistanceTo(Vec3d.ofBottomCenter(post));
			if (away > 1.5 * 1.5) {
				if (this.alpha.age % 10 == 0 || this.alpha.getNavigation().isIdle()) {
					this.alpha.getNavigation().startMovingTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 1.0);
				}
			} else {
				this.alpha.getNavigation().stop();
				this.alpha.getLookControl().lookAt(target, 20.0f, 20.0f);
				float yaw = (float) (MathHelper.atan2(target.getZ() - this.alpha.getZ(), target.getX() - this.alpha.getX()) * MathHelper.DEGREES_PER_RADIAN) - 90.0f;
				this.alpha.setBodyYaw(MathHelper.stepUnwrappedAngleTowards(this.alpha.bodyYaw, yaw, 8.0f));
			}
		}
	}

	/**
	 * Bloodied: the first time the Alpha drops below half health it rears back and roars. The pack
	 * answers with a growl, anyone within {@link #SHOCKWAVE_RADIUS} blocks is thrown back by a ring of
	 * snow, and from then on its eyes flare, it's faster, and it can Charge.
	 */
	public static final class RoarGoal extends Goal {
		public static final int TICKS = 30;
		public static final int SHOCKWAVE_AT = 12;
		public static final double SHOCKWAVE_RADIUS = 5.0;

		private final AlphaWolfEntity alpha;
		private int ticks;

		public RoarGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return this.alpha.pendingRoar && this.alpha.isOnGround() && !this.alpha.getAction().isResting() && !this.alpha.isPerformingMove();
		}

		@Override
		public boolean shouldContinue() {
			return this.ticks < TICKS && this.alpha.isAlive();
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void start() {
			this.ticks = 0;
			this.alpha.pendingRoar = false;
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.ROARING);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.5f, 0.4f);
		}

		@Override
		public void stop() {
			if (this.alpha.getAction() == WolfAction.ROARING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			// Straight into its first Charge.
			this.alpha.setMoveCooldown(10);
			this.alpha.nextMoveIsCharge = true;
		}

		@Override
		public void tick() {
			this.ticks++;
			this.alpha.getNavigation().stop();
			if (!(this.alpha.getWorld() instanceof ServerWorld world)) {
				return;
			}
			if (this.ticks == SHOCKWAVE_AT) {
				world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_WOLF_HOWL,
						SoundCategory.HOSTILE, 4.0f, 0.5f);
				world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_RAVAGER_ROAR,
						SoundCategory.HOSTILE, 1.5f, 1.1f);
				Vec3d center = this.alpha.getPos();
				for (LivingEntity victim : victims(this.alpha, center, SHOCKWAVE_RADIUS)) {
					victim.takeKnockback(1.2, center.x - victim.getX(), center.z - victim.getZ());
					victim.addVelocity(0.0, 0.25, 0.0);
					victim.velocityModified = true;
				}
				for (PackWolfEntity wolf : this.alpha.getPack()) {
					if (wolf != this.alpha) {
						world.spawnParticles(ParticleTypes.ANGRY_VILLAGER, wolf.getX(), wolf.getBodyY(1.0) + 0.3, wolf.getZ(), 2, 0.25, 0.1, 0.25, 0.0);
						wolf.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.0f, wolf.getSoundPitch());
					}
				}
				tellBarPlayers(this.alpha, "entity.frostbound.alpha_wolf.bloodied");
			}
			if (this.ticks >= SHOCKWAVE_AT && this.ticks <= SHOCKWAVE_AT + 8) {
				// The shockwave: a ring of snow rolling outwards.
				double r = 0.8 + (this.ticks - SHOCKWAVE_AT) * (SHOCKWAVE_RADIUS / 8.0);
				ring(world, ParticleTypes.SNOWFLAKE, this.alpha.getPos(), r, 28, this.ticks);
				ring(world, ParticleTypes.CLOUD, this.alpha.getPos(), r, 12, -this.ticks);
			}
		}
	}

	/**
	 * After a fight (nothing to fight for {@code giveUpSeconds}), a den Alpha walks home and lies back
	 * down, and its pack follows it to bed ({@link PackGoals.GoToBedGoal}).
	 */
	public static final class ReturnHomeGoal extends Goal {
		private static final int MAX_TICKS = 600;

		private final AlphaWolfEntity alpha;
		private int ticks;

		public ReturnHomeGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		private BlockPos home() {
			return this.alpha.getBed() != null ? this.alpha.getBed() : this.alpha.getDen();
		}

		@Override
		public boolean canStart() {
			return this.alpha.getDen() != null && this.alpha.getTarget() == null && !this.alpha.getAction().isResting()
					&& !this.alpha.isScattering() && !this.alpha.isPerformingMove()
					&& this.alpha.calmTicks > AlphaWolfEntity.ticks(FrostboundConfig.get().alphaWolf.den.giveUpSeconds);
		}

		@Override
		public boolean shouldContinue() {
			return this.alpha.getTarget() == null && !this.alpha.getAction().isResting() && !this.alpha.isScattering();
		}

		@Override
		public void start() {
			this.ticks = 0;
			this.alpha.goingHome = true;
			BlockPos home = this.home();
			this.alpha.getNavigation().startMovingTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.8);
		}

		@Override
		public void stop() {
			if (!this.alpha.isSleeping()) {
				this.alpha.goingHome = false;
			}
		}

		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			this.ticks++;
			BlockPos home = this.home();
			double distance = this.alpha.squaredDistanceTo(Vec3d.ofBottomCenter(home));
			boolean arrived = distance < 1.0 || (distance < 2.5 * 2.5 && this.alpha.getNavigation().isIdle());
			if ((arrived || this.ticks > MAX_TICKS) && this.alpha.isOnGround()) {
				this.alpha.goToSleep();
				return;
			}
			if (this.ticks % 20 == 0 && this.alpha.getNavigation().isIdle()) {
				this.alpha.getNavigation().startMovingTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.8);
			}
		}
	}
}
