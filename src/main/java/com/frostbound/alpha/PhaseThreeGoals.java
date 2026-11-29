package com.frostbound.alpha;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.EnumSet;

/**
 * Phase 3, the Siphon: the Alpha's side ({@link SiphonGoal}) and the pack's ({@link CalledGoal}). The
 * clock (who's called, the drain, the stacks) is AlphaWolfEntity.tickSiphon; after it, the last duel
 * uses the duel's moves ({@link AlphaGoals}, {@link PhaseTwoGoals}).
 */
public final class PhaseThreeGoals {
	private PhaseThreeGoals() {}

	/** Faint crimson dots from a called wolf to its Alpha: what draws it in (and where to cut it off). */
	static final DustParticleEffect TETHER = new DustParticleEffect(new Vector3f(0.55f, 0.04f, 0.09f), 0.6f);

	/**
	 * The Alpha feeds: it goes to the middle of the arena and plants itself there, head low and jaws
	 * open (SIPHONING), facing whichever wolf is coming or being drained, while the pack is called in and
	 * drained (AlphaWolfEntity.tickSiphon). When it's done it rises and roars, and the last duel begins.
	 */
	public static final class SiphonGoal extends Goal {
		public static final int ROAR_TICKS = 30;

		private final AlphaWolfEntity alpha;

		public SiphonGoal(AlphaWolfEntity alpha) {
			this.alpha = alpha;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return this.alpha.phase() == 3 && this.alpha.isFeeding() && !this.alpha.getAction().isResting();
		}

		@Override
		public boolean shouldContinue() {
			return this.canStart() && this.alpha.isAlive();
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
			this.alpha.setInSittingPose(false);
		}

		@Override
		public void stop() {
			WolfAction action = this.alpha.getAction();
			if (action == WolfAction.SIPHONING || action == WolfAction.ROARING) {
				this.alpha.setAction(WolfAction.NONE);
			}
			this.alpha.feedingRoar = 0;
		}

		@Override
		public void tick() {
			if (this.alpha.isSiphoning()) {
				Vec3d center = this.alpha.ringCenter();
				double away = center == null ? 0.0 : PackTactics.horizontalSquaredDistance(this.alpha.getPos(), center);
				if (away > 2.5 * 2.5) {
					if (this.alpha.getAction() == WolfAction.SIPHONING) {
						this.alpha.setAction(WolfAction.NONE);
					}
					if (this.alpha.age % 10 == 0 || this.alpha.getNavigation().isIdle()) {
						this.alpha.getNavigation().startMovingTo(center.x, center.y, center.z, 1.2);
					}
					return;
				}
				this.alpha.getNavigation().stop();
				this.alpha.setAction(WolfAction.SIPHONING);
				LivingEntity facing = this.alpha.drainTarget();
				if (facing == null) {
					facing = this.alpha.requiredWolves().stream().filter(PackWolfEntity::isCalled)
							.min(java.util.Comparator.comparingDouble(w -> w.squaredDistanceTo(this.alpha))).orElse(null);
				}
				if (facing != null) {
					PackGoals.face(this.alpha, facing.getPos());
				}
				return;
			}
			// Fed: up from the last of them, and a roar.
			int roar = ROAR_TICKS - this.alpha.feedingRoar;
			this.alpha.getNavigation().stop();
			if (roar == 0) {
				this.alpha.setAction(WolfAction.ROARING);
				this.alpha.playSound(SoundEvents.ENTITY_WOLF_GROWL, 2.5f, 0.35f);
			}
			if (roar == AlphaGoals.RoarGoal.SHOCKWAVE_AT && this.alpha.getWorld() instanceof ServerWorld world) {
				world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 2.0f, 0.8f);
				world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.ENTITY_WOLF_HOWL, SoundCategory.HOSTILE, 4.0f, 0.4f);
				world.playSound(null, this.alpha.getX(), this.alpha.getY(), this.alpha.getZ(), SoundEvents.BLOCK_BELL_USE, SoundCategory.HOSTILE, 3.0f, 0.4f);
			}
			if (roar >= AlphaGoals.RoarGoal.SHOCKWAVE_AT && roar <= AlphaGoals.RoarGoal.SHOCKWAVE_AT + 8 && this.alpha.getWorld() instanceof ServerWorld world) {
				double r = 0.8 + (roar - AlphaGoals.RoarGoal.SHOCKWAVE_AT) * 0.7;
				AlphaGoals.ring(world, PhaseThreeGoals.TETHER, this.alpha.getPos(), r, 32, roar);
				AlphaGoals.ring(world, ParticleTypes.SNOWFLAKE, this.alpha.getPos(), r, 20, -roar);
			}
			if (--this.alpha.feedingRoar <= 0) {
				this.alpha.feedingRoar = 0;
			}
		}
	}

	/**
	 * A pack wolf at the Siphon. Until called it kneels where it stands, facing its Alpha (KNEELING). Called,
	 * it walks in, head low, as if pulled (CALLED), a faint crimson thread running from it to the Alpha;
	 * at the Alpha's jaws it kneels again to wait its turn, and when its turn comes it's held there,
	 * rigid and shaking, while it's drained (SIPHONED) until it crumbles. It's mortal throughout: kill it
	 * before it's drained and the Alpha gets nothing.
	 */
	public static final class CalledGoal extends Goal {
		private final PackWolfEntity wolf;

		public CalledGoal(PackWolfEntity wolf) {
			this.wolf = wolf;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return this.wolf.isAtTheSiphon() && !this.wolf.getAction().isResting() && !this.wolf.isDowned();
		}

		@Override
		public boolean shouldContinue() {
			return this.canStart() && this.wolf.isAlive();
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
			this.wolf.getNavigation().stop();
			this.wolf.lunging = false;
			this.wolf.setIntent(false);
			this.wolf.setInSittingPose(false);
		}

		@Override
		public void stop() {
			WolfAction action = this.wolf.getAction();
			if (action == WolfAction.KNEELING || action == WolfAction.CALLED || action == WolfAction.SIPHONED) {
				this.wolf.setAction(WolfAction.NONE);
			}
			this.wolf.getNavigation().stop();
		}

		@Override
		public void tick() {
			AlphaWolfEntity alpha = this.wolf.getAlpha();
			if (alpha == null) {
				return;
			}
			if (alpha.drainTarget() == this.wolf) {
				// Held at its jaws.
				this.wolf.getNavigation().stop();
				this.wolf.setVelocity(Vec3d.ZERO);
				this.wolf.setAction(WolfAction.SIPHONED);
				PackGoals.face(this.wolf, alpha.getPos());
				return;
			}
			if (!this.wolf.isCalled()) {
				this.wolf.getNavigation().stop();
				this.wolf.setAction(WolfAction.KNEELING);
				PackGoals.face(this.wolf, alpha.getPos());
				return;
			}
			FrostboundConfig.PhaseThree config = FrostboundConfig.get().alphaWolf.phaseThree;
			Vec3d from = alpha.getPos().subtract(this.wolf.getPos()).multiply(1.0, 0.0, 1.0);
			// Pathfinding stops a block or two short of a point, so it aims inside where it'll kneel: close
			// enough to the Alpha is what counts.
			double kneel = config.queueRadius * alpha.getScale() / 1.5;
			Vec3d spot = from.lengthSquared() < 1.0E-4 ? this.wolf.getPos()
					: alpha.getPos().subtract(from.normalize().multiply(Math.max(1.5, kneel - 1.0)));
			double reach = kneel + 0.8;
			if (PackTactics.horizontalSquaredDistance(this.wolf.getPos(), alpha.getPos()) > reach * reach) {
				this.wolf.setAction(WolfAction.CALLED);
				if (this.wolf.age % 5 == 0 || this.wolf.getNavigation().isIdle()) {
					this.wolf.getNavigation().startMovingTo(spot.x, spot.y, spot.z, config.walkSpeed);
				}
				if (this.wolf.age % 3 == 0 && this.wolf.getWorld() instanceof ServerWorld world) {
					Vec3d a = this.wolf.getPos().add(0.0, this.wolf.getHeight() * 0.6, 0.0);
					Vec3d b = alpha.getPos().add(0.0, alpha.getHeight() * 0.6, 0.0);
					int dots = Math.max(3, (int) (a.distanceTo(b) / 0.7));
					double crawl = (this.wolf.age % 9) / 9.0;
					for (int i = 0; i < dots; i++) {
						Vec3d p = a.lerp(b, (i + crawl) / dots);
						world.spawnParticles(TETHER, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
					}
				}
			} else {
				this.wolf.getNavigation().stop();
				PackGoals.face(this.wolf, alpha.getPos());
				if (!alpha.tryDrain(this.wolf)) {
					this.wolf.setAction(WolfAction.KNEELING);
				}
			}
		}
	}
}
