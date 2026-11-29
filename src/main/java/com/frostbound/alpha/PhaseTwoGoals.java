package com.frostbound.alpha;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.EnumSet;

/**
 * The Alpha's side of phase 2, the duel (the ring's side is {@link PackGoals.RingGuardGoal}; its Pounce,
 * Prowl, combo bite and Charge are in {@link AlphaGoals} and {@link PackGoals.LungeGoal}).
 */
public final class PhaseTwoGoals {
	private PhaseTwoGoals() {}

	/**
	 * The intermission between the phases, so the duel doesn't start the moment the pack goes down and
	 * there's time to get back into the ring: "The Duel" on screen, a moment of darkness, a howl and a
	 * gong; a wave of frost rolls out to where the ring will be; the Alpha sits back and howls while its
	 * pack gets up one by one (a howl and a burst of snow each) and takes the ring; it leaps from its
	 * dais into the middle and stands watching you, growling; then it rears up and roars, a second gong,
	 * and the duel is on. Nothing can be hurt meanwhile.
	 */
	public static final class IntermissionGoal extends Goal {
		/** The howl at the start, and the roar that ends it. */
		static final int HOWL_TICKS = 40;
		static final int ROAR_TICKS = 30;

		/** Ticks in the air for the leap into the middle. */
		static final int LEAP_TICKS = 16;

		private final AlphaWolfEntity alpha;
		/** The leap into the middle: when it started (-1: not yet; -2: landed or not needed), and from where. */
		private int leapAt = -1;
		private Vec3d leapFrom = Vec3d.ZERO;

		public IntermissionGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return this.alpha.inIntermission() && !this.alpha.getAction().isResting();
		}

		@Override
		public boolean shouldContinue() {
			return this.alpha.inIntermission() && this.alpha.isAlive();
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
			this.alpha.getNavigation().stop();
			this.leapAt = -1;
		}

		@Override
		public void stop() {
			this.alpha.setInSittingPose(false);
			WolfAction action = this.alpha.getAction();
			if (action == WolfAction.HOWLING || action == WolfAction.ROARING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.setMoveCooldown(30);
			this.alpha.maulCooldown = 40;
			this.alpha.prowlCooldown = AlphaWolfEntity.ticks(5.0);
			this.alpha.setLungeCooldown(20);
		}

		@Override
		public void tick() {
			int elapsed = this.alpha.intermissionElapsed();
			int roarAt = Math.max(HOWL_TICKS, this.alpha.intermissionTotal() - ROAR_TICKS);
			LivingEntity target = this.alpha.getTarget();
			Vec3d center = this.alpha.ringCenter();
			if (elapsed < HOWL_TICKS) {
				// Sits back and howls the pack up.
				this.alpha.getNavigation().stop();
				this.alpha.setInSittingPose(true);
				this.alpha.setAction(WolfAction.HOWLING);
				if (elapsed == 2) {
					this.alpha.playSound(SoundEvents.ENTITY_WOLF_HOWL, 3.0f, 0.5f);
				}
				this.alpha.getLookControl().lookAt(this.alpha.getX() + this.alpha.getRotationVector().x, this.alpha.getEyeY() + 4.0,
						this.alpha.getZ() + this.alpha.getRotationVector().z);
			} else if (elapsed < roarAt) {
				// Down off the dais and out to the middle, then it stands and watches you.
				this.alpha.setInSittingPose(false);
				if (this.alpha.getAction() == WolfAction.HOWLING) {
					this.alpha.setAction(WolfAction.NONE);
				}
				double away = center == null ? 0.0 : PackTactics.horizontalSquaredDistance(this.alpha.getPos(), center);
				if (this.leapAt == -1 && away > 3.0 * 3.0) {
					// One great leap from the dais into the middle.
					this.leapAt = elapsed;
					this.leapFrom = this.alpha.getPos();
					this.alpha.setAction(WolfAction.LEAPING);
					this.alpha.playSound(SoundEvents.ENTITY_GOAT_LONG_JUMP, 2.5f, 0.6f);
					this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.5f, 0.45f);
				}
				if (this.leapAt >= 0 && center != null) {
					double t = Math.min(1.0, (double) (elapsed - this.leapAt) / LEAP_TICKS);
					double height = 2.5 + Math.sqrt(PackTactics.horizontalSquaredDistance(this.leapFrom, center)) * 0.15;
					Vec3d desired = this.leapFrom.lerp(center, t).add(0.0, 4.0 * height * t * (1.0 - t), 0.0);
					this.alpha.setVelocity(desired.subtract(this.alpha.getPos()));
					this.alpha.velocityDirty = true;
					this.alpha.fallDistance = 0.0f;
					PackGoals.face(this.alpha, center.add(center.subtract(this.leapFrom)));
					if (t >= 1.0 || (this.alpha.isOnGround() && elapsed - this.leapAt > LEAP_TICKS / 2)) {
						this.leapAt = -2;
						this.alpha.setVelocity(Vec3d.ZERO);
						this.alpha.setAction(WolfAction.NONE);
						if (this.alpha.getWorld() instanceof ServerWorld world) {
							AlphaGoals.ring(world, ParticleTypes.CLOUD, this.alpha.getPos(), 2.0, 16, 0.0);
							world.spawnParticles(ParticleTypes.SNOWFLAKE, this.alpha.getX(), this.alpha.getY() + 0.3, this.alpha.getZ(), 40, 1.2, 0.2, 1.2, 0.08);
							world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_HOSTILE_BIG_FALL,
									SoundCategory.HOSTILE, 2.0f, 0.6f);
						}
					}
					return;
				}
				if (away > 2.0 * 2.0) {
					if (elapsed % 10 == 0 || this.alpha.getNavigation().isIdle()) {
						this.alpha.getNavigation().startMovingTo(center.x, center.y, center.z, 0.9);
					}
				} else {
					this.alpha.getNavigation().stop();
					if (target != null) {
						this.alpha.getLookControl().lookAt(target, 20.0f, 20.0f);
						PackGoals.face(this.alpha, target.getPos());
					}
					if (elapsed % 25 == 0) {
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 1.8f, 0.5f);
					}
				}
			} else {
				// Rears up and roars: the duel begins.
				this.alpha.getNavigation().stop();
				if (this.alpha.getAction() != WolfAction.ROARING) {
					this.alpha.setAction(WolfAction.ROARING);
					this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.5f, 0.4f);
				}
				if (target != null) {
					PackGoals.face(this.alpha, target.getPos());
				}
				int roar = elapsed - roarAt;
				if (roar == AlphaGoals.RoarGoal.SHOCKWAVE_AT && this.alpha.getWorld() instanceof ServerWorld world) {
					world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.BLOCK_BELL_USE,
							SoundCategory.HOSTILE, 3.0f, 0.6f);
					this.alpha.tellBarPlayers("entity.frostbound.alpha_wolf.duel.begin");
					world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_WOLF_HOWL,
							SoundCategory.HOSTILE, 4.0f, 0.55f);
					world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_RAVAGER_ROAR,
							SoundCategory.HOSTILE, 1.5f, 1.2f);
				}
				if (roar >= AlphaGoals.RoarGoal.SHOCKWAVE_AT && roar <= AlphaGoals.RoarGoal.SHOCKWAVE_AT + 8
						&& this.alpha.getWorld() instanceof ServerWorld world) {
					double r = 0.8 + (roar - AlphaGoals.RoarGoal.SHOCKWAVE_AT) * 0.6;
					AlphaGoals.ring(world, ParticleTypes.SNOWFLAKE, this.alpha.getPos(), r, 28, roar);
					AlphaGoals.ring(world, ParticleTypes.CLOUD, this.alpha.getPos(), r, 12, -roar);
				}
			}
		}
	}

	/**
	 * Maul, phase 2 on, up close: the Alpha rears up on its hind legs with frost gathering on its forepaws
	 * (REARING) while a red ring marks where they'll come down; it follows you, then stops
	 * {@code maulLockTicks} before. Then it lunges a step and slams both paws down: a raised shield is torn
	 * down ({@code shieldRip.shieldTicks}) and takes {@code maulBlockedShare} of the damage, anyone else
	 * inside takes all of it and is thrown back. Then it stands winded ({@code maulRecoverTicks}). It has
	 * its own short cooldown (halved for someone who keeps a shield up): don't block it, step out.
	 */
	public static final class MaulGoal extends Goal {
		private enum Phase { REAR, SLAM, RECOVER, DONE }

		/** Ticks from leaving the ground to the paws coming down. */
		public static final int SLAM_TICKS = 5;

		private final AlphaWolfEntity alpha;
		private Phase phase = Phase.DONE;
		private int ticks;
		private Vec3d landing = Vec3d.ZERO;

		public MaulGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			FrostboundConfig.PhaseTwo config = FrostboundConfig.get().alphaWolf.phaseTwo;
			LivingEntity target = this.alpha.getTarget();
			if (target == null || this.alpha.phase() < 2 || this.alpha.isFeeding() || !this.alpha.duelOn() || this.alpha.maulCooldown > 0 || !this.alpha.isOnGround()
					|| this.alpha.isScattering() || this.alpha.isCalling() || this.alpha.isPerformingMove() || this.alpha.pendingRoar
					|| this.alpha.getAction().isResting() || !PackGoals.isValidTarget(this.alpha, target)) {
				return false;
			}
			// Its own cooldown, not the other big moves': whenever it's ready and you're close, it comes.
			double distance = Math.sqrt(PackTactics.horizontalSquaredDistance(this.alpha.getPos(), target.getPos()));
			return distance <= config.maulRange && Math.abs(target.getY() - this.alpha.getY()) < 2.5;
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
			this.phase = Phase.REAR;
			this.ticks = 0;
			this.landing = this.alpha.getTarget().getPos();
			this.alpha.getNavigation().stop();
			this.alpha.setAction(WolfAction.REARING);
			this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.2f, 0.4f);
		}

		@Override
		public void stop() {
			WolfAction action = this.alpha.getAction();
			if (action == WolfAction.REARING || action == WolfAction.RECOVERING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.fallDistance = 0.0f;
			this.alpha.maulCooldown = AlphaWolfEntity.ticks(FrostboundConfig.get().alphaWolf.phaseTwo.maulCooldownSeconds);
			// A shield raised again soon brings the next one sooner.
			if (this.alpha.targetBlockedWithin(FrostboundConfig.get().alphaWolf.shieldRip.blockedWithinTicks)) {
				this.alpha.maulCooldown /= 2;
			}
			this.alpha.setMoveCooldown(Math.max(this.alpha.moveCooldown, 15));
			this.phase = Phase.DONE;
		}

		@Override
		public void tick() {
			this.ticks++;
			if (!(this.alpha.getWorld() instanceof ServerWorld world)) {
				return;
			}
			FrostboundConfig.PhaseTwo config = FrostboundConfig.get().alphaWolf.phaseTwo;
			switch (this.phase) {
				case REAR -> {
					this.alpha.getNavigation().stop();
					int lockAt = Math.max(1, config.maulWindupTicks - config.maulLockTicks);
					LivingEntity target = this.alpha.getTarget();
					if (this.ticks < lockAt && target != null && target.isAlive()) {
						// Never further than it can reach in one step.
						Vec3d to = target.getPos().subtract(this.alpha.getPos());
						double reach = config.maulRange;
						this.landing = to.horizontalLengthSquared() > reach * reach
								? this.alpha.getPos().add(to.multiply(1.0, 0.0, 1.0).normalize().multiply(reach)).add(0.0, to.y, 0.0)
								: target.getPos();
					} else if (this.ticks == lockAt) {
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.4f, 0.7f);
						AlphaGoals.ring(world, ParticleTypes.CRIT, this.landing, config.maulRadius, 16, 0.0);
					}
					PackGoals.face(this.alpha, this.landing);
					if (this.ticks % 2 == 0) {
						boolean locked = this.ticks >= lockAt;
						AlphaGoals.ring(world, locked ? AlphaGoals.POUNCE_LOCKED : AlphaGoals.POUNCE_MARK, this.landing, config.maulRadius,
								locked ? 18 : 12, this.ticks * 0.1);
					}
					if (this.ticks >= config.maulWindupTicks) {
						this.phase = Phase.SLAM;
						this.ticks = 0;
						Vec3d step = this.landing.subtract(this.alpha.getPos()).multiply(1.0, 0.0, 1.0);
						// Most of the way there in the slam's few ticks (it stops short of whoever is under it).
						Vec3d hop = step.lengthSquared() > 1.0 ? step.multiply(0.75 / SLAM_TICKS) : Vec3d.ZERO;
						this.alpha.setVelocity(hop.x, 0.25, hop.z);
						this.alpha.velocityDirty = true;
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.0f, 0.5f);
					}
				}
				case SLAM -> {
					this.alpha.fallDistance = 0.0f;
					if (this.ticks >= SLAM_TICKS) {
						this.slam(world, config);
					}
				}
				case RECOVER -> {
					this.alpha.getNavigation().stop();
					if (this.ticks % 10 == 1) {
						this.alpha.playSound(SoundEvents.ENTITY_WOLF_PANT, 1.0f, 0.6f);
					}
					if (this.ticks >= config.maulRecoverTicks) {
						this.phase = Phase.DONE;
					}
				}
				case DONE -> {
				}
			}
		}

		private void slam(ServerWorld world, FrostboundConfig.PhaseTwo config) {
			this.phase = Phase.RECOVER;
			this.ticks = 0;
			this.alpha.setVelocity(Vec3d.ZERO);
			this.alpha.velocityDirty = true;
			this.alpha.setAction(WolfAction.RECOVERING);
			int shieldTicks = FrostboundConfig.get().alphaWolf.shieldRip.shieldTicks;
			for (LivingEntity victim : AlphaGoals.victimsWithTarget(this.alpha, this.landing, config.maulRadius)) {
				boolean blocked = ShieldBreak.breakShield(victim, shieldTicks);
				float damage = (float) (config.maulDamage * (blocked ? config.maulBlockedShare : 1.0)) * this.alpha.hitMultiplier();
				if (victim.damage(world.getDamageSources().mobAttack(this.alpha), damage) && !blocked) {
					victim.takeKnockback(1.0, this.alpha.getX() - victim.getX(), this.alpha.getZ() - victim.getZ());
				}
			}
			BlockState ground = world.getBlockState(net.minecraft.util.math.BlockPos.ofFloored(this.landing).down());
			if (!ground.isAir()) {
				AlphaGoals.ring(world, new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), this.landing, config.maulRadius, 20, 0.0);
			}
			world.spawnParticles(ParticleTypes.SNOWFLAKE, this.landing.x, this.landing.y + 0.3, this.landing.z, 30,
					config.maulRadius * 0.5, 0.2, config.maulRadius * 0.5, 0.08);
			world.playSound(null, this.landing.x, this.landing.y, this.landing.z, SoundEvents.ENTITY_HOSTILE_BIG_FALL, SoundCategory.HOSTILE, 1.6f, 0.6f);
			world.playSound(null, this.landing.x, this.landing.y, this.landing.z, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.HOSTILE, 1.4f, 0.5f);
		}

		/** Test hook: whether the Maul is under way. */
		public boolean active() {
			return this.phase != Phase.DONE;
		}
	}
}
