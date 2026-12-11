package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * One of the four shields circling a {@link ReclaimedSkeletonEntity}. Its place on the orbit is worked out the same
 * way on both sides from its owner and the owner's age, so it never lags. Only the owner's marked shield
 * ({@link ReclaimedSkeletonEntity#nextShield}) breaks when hit; the rest ring and spark. Not saved: the skeleton
 * raises its remaining shields again when it's loaded.
 */
public class WardShieldEntity extends Entity {
	private static final TrackedData<Integer> OWNER = DataTracker.registerData(WardShieldEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Byte> INDEX = DataTracker.registerData(WardShieldEntity.class, TrackedDataHandlerRegistry.BYTE);
	public static final double RADIUS = 1.15;
	/** Radians a tick the shields turn. */
	public static final double SPIN = 0.07;
	/** The last time a wrong shield was hit, for its shudder (client). */
	public int wrongHitAge = -100;

	public WardShieldEntity(EntityType<? extends WardShieldEntity> type, World world) {
		super(type, world);
		this.noClip = true;
	}

	public WardShieldEntity(World world, ReclaimedSkeletonEntity owner, int index) {
		this(WetCaves.WARD_SHIELD, world);
		this.dataTracker.set(OWNER, owner.getId());
		this.dataTracker.set(INDEX, (byte) index);
		this.setPosition(orbit(owner, index, 0));
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		builder.add(OWNER, -1);
		builder.add(INDEX, (byte) 0);
	}

	public int index() {
		return this.dataTracker.get(INDEX);
	}

	public @Nullable ReclaimedSkeletonEntity owner() {
		return this.getWorld().getEntityById(this.dataTracker.get(OWNER)) instanceof ReclaimedSkeletonEntity s ? s : null;
	}

	/** Whether this is the shield that can be broken now. */
	public boolean isMarked() {
		ReclaimedSkeletonEntity owner = this.owner();
		return owner != null && owner.nextShield() == this.index();
	}

	/** Where shield {@code index} of {@code owner} is, {@code delta} of a tick after the owner's last tick. */
	public static Vec3d orbit(Entity owner, int index, float delta) {
		double t = owner.age + delta;
		double angle = t * SPIN + index * Math.PI / 2;
		Vec3d centre = owner.getLerpedPos(delta);
		double bob = 0.08 * Math.sin(t * 0.15 + index * 1.3);
		return new Vec3d(centre.x + Math.cos(angle) * RADIUS, centre.y + owner.getHeight() * 0.42 + bob, centre.z + Math.sin(angle) * RADIUS);
	}

	/** Which way the shield faces (degrees): out from the middle of the orbit. */
	public static float facing(Entity owner, int index, float delta) {
		double angle = (owner.age + delta) * SPIN + index * Math.PI / 2;
		return (float) (Math.toDegrees(angle) - 90);
	}

	@Override
	public void tick() {
		super.tick();
		ReclaimedSkeletonEntity owner = this.owner();
		if (owner == null || !owner.isAlive() || owner.nextShield() > this.index()) {
			if (!this.getWorld().isClient && (owner == null || !owner.isAlive() || owner.nextShield() > this.index())) {
				this.discard();
			}
			return;
		}
		Vec3d at = orbit(owner, this.index(), 0);
		this.setPosition(at);
		this.setYaw(facing(owner, this.index(), 0));
		if (this.getWorld().isClient && this.isMarked() && this.age % 4 == 0) {
			this.getWorld().addParticle(ParticleTypes.GLOW, at.x, at.y + 0.2, at.z, 0, 0.01, 0);
		}
	}

	@Override
	public boolean canHit() {
		return !this.isRemoved();
	}

	@Override
	public boolean isAttackable() {
		return true;
	}

	@Override
	public boolean handleAttack(Entity attacker) {
		return false;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.getWorld().isClient || this.isRemoved()) {
			return false;
		}
		ReclaimedSkeletonEntity owner = this.owner();
		if (owner == null || source.getAttacker() == owner) {
			return false;
		}
		ServerWorld world = (ServerWorld) this.getWorld();
		if (!this.isMarked() && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.35, this.getZ(), 6, 0.15, 0.15, 0.15, 0.1);
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.35f, 1.8f);
			world.sendEntityStatus(this, (byte) 60);
			return false;
		}
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.getDefaultState()),
				this.getX(), this.getY() + 0.35, this.getZ(), 30, 0.25, 0.25, 0.25, 0.1);
		world.spawnParticles(ParticleTypes.GLOW, this.getX(), this.getY() + 0.35, this.getZ(), 10, 0.25, 0.25, 0.25, 0.05);
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.HOSTILE, 1.0f, 0.8f);
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_MUD_BRICKS_BREAK, SoundCategory.HOSTILE, 1.0f, 0.8f);
		owner.shieldBroken(this.index());
		this.discard();
		return true;
	}

	@Override
	public void handleStatus(byte status) {
		if (status == 60) {
			this.wrongHitAge = this.age;
		} else {
			super.handleStatus(status);
		}
	}

	@Override
	public boolean shouldSave() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {}

	/** The yaw the renderer should draw at: its facing, smoothed. */
	public float renderYaw(float delta) {
		ReclaimedSkeletonEntity owner = this.owner();
		return owner == null ? this.getYaw() : facing(owner, this.index(), delta);
	}

	public static float spinDegrees(float age) {
		return MathHelper.wrapDegrees(age * 3.0f);
	}
}
