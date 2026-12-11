package com.frostbound.wetcaves.mobs;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * A cryptid's dash: a straight run along a direction fixed at the end of the tell, fast, through whoever is in the
 * way (it strikes them once, as it passes). Shared by the Archaic and Exalted Cryptids and the Exalted's echoes.
 */
public final class Dash {
	private final Vec3d direction;
	private final double speed;
	private final int ticks;
	private int done;
	private boolean struck;

	public Dash(Vec3d direction, double speed, int ticks) {
		Vec3d flat = new Vec3d(direction.x, 0, direction.z);
		this.direction = flat.lengthSquared() < 1.0e-6 ? new Vec3d(1, 0, 0) : flat.normalize();
		this.speed = speed;
		this.ticks = ticks;
	}

	/** A dash from {@code from} through {@code target}, long enough to carry {@code past} blocks beyond it. */
	public static Dash through(MobEntity from, LivingEntity target, double speed, double past) {
		Vec3d to = target.getPos().subtract(from.getPos());
		double length = Math.sqrt(to.x * to.x + to.z * to.z) + past;
		return new Dash(to, speed, (int) Math.ceil(length / speed));
	}

	public Vec3d direction() {
		return this.direction;
	}

	public boolean struck() {
		return this.struck;
	}

	public boolean finished() {
		return this.done >= this.ticks;
	}

	/**
	 * One tick of the dash: pushes {@code mob} along and, the first time its box meets {@code target}'s, calls
	 * {@code strike}. Returns true while it's still going; it stops early against a wall.
	 */
	public boolean tick(MobEntity mob, LivingEntity target, java.util.function.Predicate<LivingEntity> strike) {
		if (this.finished()) {
			return false;
		}
		this.done++;
		mob.setVelocity(this.direction.x * this.speed, Math.min(mob.getVelocity().y, 0.0), this.direction.z * this.speed);
		mob.velocityDirty = true;
		mob.setYaw((float) (MathHelper.atan2(this.direction.z, this.direction.x) * MathHelper.DEGREES_PER_RADIAN) - 90);
		mob.bodyYaw = mob.getYaw();
		mob.headYaw = mob.getYaw();
		if (mob.getWorld() instanceof ServerWorld world) {
			world.spawnParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + 0.6, mob.getZ(), 2, 0.2, 0.3, 0.2, 0.0);
		}
		if (!this.struck && target != null && target.isAlive()) {
			// Its box swept a little ahead, so a fast dash doesn't skip over a player between ticks.
			Box swept = mob.getBoundingBox().stretch(this.direction.multiply(this.speed)).expand(0.2);
			if (swept.intersects(target.getBoundingBox())) {
				this.struck = strike.test(target);
			}
		}
		if (mob.horizontalCollision && this.done > 2) {
			this.done = this.ticks;
		}
		return !this.finished();
	}

	/** Stops it dead (it skids). */
	public static void halt(MobEntity mob) {
		mob.setVelocity(mob.getVelocity().multiply(0.2, 1, 0.2));
		mob.velocityDirty = true;
	}
}
