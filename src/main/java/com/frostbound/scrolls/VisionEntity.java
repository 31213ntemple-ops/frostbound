package com.frostbound.scrolls;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Arm;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * The vision a Vision Dash leaves where it started: a see-through copy of the player with 1 health that draws
 * hostile mobs (not bosses) within {@code lureRadius} to it. It lasts {@code visionSeconds}, or until hit; each player
 * has one at a time ({@link VisionDash}). Never saved with the chunk, never drops anything.
 */
public class VisionEntity extends LivingEntity {
	private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(VisionEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
	/** Ticks between looking for mobs to draw. */
	private static final int LURE_INTERVAL = 10;

	private final DefaultedList<ItemStack> armor = DefaultedList.ofSize(4, ItemStack.EMPTY);

	public VisionEntity(EntityType<? extends VisionEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createVisionAttributes() {
		return LivingEntity.createLivingAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 1.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(OWNER, Optional.empty());
	}

	public Optional<UUID> getOwnerUuid() {
		return dataTracker.get(OWNER);
	}

	public void setOwner(PlayerEntity owner) {
		dataTracker.set(OWNER, Optional.of(owner.getUuid()));
		setYaw(owner.getYaw());
		setBodyYaw(owner.getBodyYaw());
		setHeadYaw(owner.getHeadYaw());
		setPitch(owner.getPitch());
	}

	@Override
	public void tick() {
		super.tick();
		if (!(getWorld() instanceof ServerWorld world)) {
			return;
		}
		FrostboundConfig.VisionDashOptions c = FrostboundConfig.get().visionDash;
		if (age >= (int) Math.round(c.visionSeconds * 20)) {
			vanish(world);
			return;
		}
		if ((age + getId()) % LURE_INTERVAL == 0) {
			lure(world, c.lureRadius);
		}
	}

	/**
	 * Hostile mobs near it that aren't bosses and are after a player (or nothing) turn on the vision. Returns how many.
	 */
	public int lure(ServerWorld world, double radius) {
		int lured = 0;
		for (MobEntity mob : world.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(radius),
				m -> m instanceof Monster && m.isAlive() && !m.getType().isIn(com.frostbound.cavegear.CaveGear.BOSSES))) {
			LivingEntity target = mob.getTarget();
			if (target == this) {
				lured++;
			} else if ((target == null || target instanceof PlayerEntity) && mob.squaredDistanceTo(this) <= radius * radius) {
				mob.setTarget(this);
				lured++;
			}
		}
		return lured;
	}

	/** Goes in a puff (and lets go of the mobs after it). */
	public void vanish(ServerWorld world) {
		world.spawnParticles(ParticleTypes.POOF, getX(), getBodyY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
		discard();
	}

	@Override
	public void onDeath(DamageSource damageSource) {
		super.onDeath(damageSource);
		if (getWorld() instanceof ServerWorld world) {
			world.spawnParticles(ParticleTypes.POOF, getX(), getBodyY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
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
	protected void pushAway(net.minecraft.entity.Entity entity) {
	}

	@Override
	protected boolean shouldDropLoot() {
		return false;
	}

	@Override
	public boolean canTakeDamage() {
		return true;
	}

	@Override
	public Iterable<ItemStack> getArmorItems() {
		return armor;
	}

	@Override
	public ItemStack getEquippedStack(EquipmentSlot slot) {
		return ItemStack.EMPTY;
	}

	@Override
	public void equipStack(EquipmentSlot slot, ItemStack stack) {
	}

	@Override
	public Arm getMainArm() {
		return Arm.RIGHT;
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
	}

	@Override
	@Nullable
	public net.minecraft.sound.SoundEvent getHurtSound(DamageSource source) {
		return net.minecraft.sound.SoundEvents.ENTITY_ILLUSIONER_HURT;
	}

	@Override
	@Nullable
	public net.minecraft.sound.SoundEvent getDeathSound() {
		return net.minecraft.sound.SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE;
	}
}
