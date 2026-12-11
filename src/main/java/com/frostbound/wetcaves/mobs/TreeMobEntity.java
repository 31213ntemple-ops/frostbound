package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The base of the living trees' own mobs (woken from living wood, {@code TreeSpawns}). They share:
 *
 * <ul>
 *   <li>An <b>action</b> (a byte synced to clients, {@link #action()}): which move it's in, so the model can pose the
 *   tell, the action and the recovery. {@link #actionAge} counts ticks since it changed, on both sides.</li>
 *   <li>Gear that <b>never drops</b>: every equipment slot's drop chance is 0, so a mob's boots, axe or shield are
 *   never loot (their loot tables say what they drop).</li>
 *   <li>A <b>tier</b>, the proficiency level it joins the trees' pool at.</li>
 *   <li>{@link #ward}: clanging attacks off while something protects it (a glyph, shields), without hurting it.</li>
 * </ul>
 */
public abstract class TreeMobEntity extends HostileEntity {
	private static final TrackedData<Byte> ACTION = DataTracker.registerData(TreeMobEntity.class, TrackedDataHandlerRegistry.BYTE);
	public static final int IDLE = 0;

	/** Ticks since the action last changed (counted on both sides). */
	public int actionAge;

	protected TreeMobEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			this.setEquipmentDropChance(slot, 0.0f);
		}
		this.setCanPickUpLoot(false);
		this.experiencePoints = 5 + 5 * this.tier();
	}

	/** The proficiency level it joins the trees' pool at (0 to 3). */
	public abstract int tier();

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(ACTION, (byte) IDLE);
	}

	public int action() {
		return this.dataTracker.get(ACTION);
	}

	public void setAction(int action) {
		this.dataTracker.set(ACTION, (byte) action);
		this.actionAge = 0;
	}

	@Override
	public void onTrackedDataSet(TrackedData<?> data) {
		super.onTrackedDataSet(data);
		if (ACTION.equals(data)) {
			this.actionAge = 0;
		}
	}

	@Override
	public void tick() {
		super.tick();
		this.actionAge++;
	}

	/** At or under this share of its health (0.5 = half). */
	public boolean below(float share) {
		return this.getHealth() <= this.getMaxHealth() * share;
	}

	/** Whether a hit is one that nothing stops (/kill, the void). */
	protected static boolean unstoppable(DamageSource source) {
		return source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	/** A hit glances off: a clang and sparks where it struck. Returns false, for {@code damage} to return. */
	protected boolean ward(DamageSource source) {
		if (this.getWorld() instanceof ServerWorld world) {
			Vec3d at = source.getPosition() != null ? this.getPos().add(source.getPosition().subtract(this.getPos()).normalize().multiply(0.4))
					.add(0, this.getHeight() * 0.6, 0) : this.getPos().add(0, this.getHeight() * 0.6, 0);
			world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 8, 0.15, 0.15, 0.15, 0.15);
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_SHIELD_BLOCK, this.getSoundCategory(), 0.9f,
					0.8f + this.random.nextFloat() * 0.3f);
		}
		return false;
	}

	/** The target, if it's a living thing still about. */
	protected LivingEntity liveTarget() {
		LivingEntity target = this.getTarget();
		return target != null && target.isAlive() && !(target instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())) ? target : null;
	}

	@Override
	public net.minecraft.entity.EntityData initialize(net.minecraft.world.ServerWorldAccess world, net.minecraft.world.LocalDifficulty difficulty,
			net.minecraft.entity.SpawnReason spawnReason, net.minecraft.entity.EntityData entityData) {
		net.minecraft.entity.EntityData data = super.initialize(world, difficulty, spawnReason, entityData);
		this.initEquipment(world.getRandom(), difficulty);
		return data;
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putByte("Action", (byte) this.action());
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		// Halfway through a move when saved: it starts over standing.
		this.setAction(IDLE);
	}

	/** The wet caves' options. */
	protected static com.frostbound.config.FrostboundConfig.WetCavesOptions options() {
		return WetCaves.options();
	}
}
