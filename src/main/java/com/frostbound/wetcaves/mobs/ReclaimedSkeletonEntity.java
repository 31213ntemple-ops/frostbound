package com.frostbound.wetcaves.mobs;

import com.frostbound.livingtrees.TreeSpawns;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.SkeletonEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Reclaimed Skeleton (proficiency 0): twice a skeleton's health, its bones bound in roots, a bow. Four
 * {@link WardShieldEntity shields} circle it. They must be broken <b>in order</b>, one at a time: the one that can be
 * broken now glows and has its rune lit ({@link #nextShield}); the others shrug hits off. While any shield is left the
 * skeleton itself can't be hurt.
 */
public class ReclaimedSkeletonEntity extends SkeletonEntity {
	public static final int SHIELDS = 4;
	/** The shield that can be broken next (0-3); 4 once they're all gone. */
	private static final TrackedData<Byte> NEXT_SHIELD = DataTracker.registerData(ReclaimedSkeletonEntity.class, TrackedDataHandlerRegistry.BYTE);
	private boolean shieldsRaised;

	public ReclaimedSkeletonEntity(EntityType<? extends SkeletonEntity> type, World world) {
		super(type, world);
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			this.setEquipmentDropChance(slot, 0.0f);
		}
		this.setCanPickUpLoot(false);
		this.experiencePoints = 5;
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return AbstractSkeletonEntity.createAbstractSkeletonAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, com.frostbound.wetcaves.WetCaves.options().skeletonSpeed)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(NEXT_SHIELD, (byte) 0);
	}

	public int nextShield() {
		return this.dataTracker.get(NEXT_SHIELD);
	}

	public boolean hasShields() {
		return this.nextShield() < SHIELDS;
	}

	/** The marked shield broke: the next one lights up. */
	void shieldBroken(int index) {
		if (index == this.nextShield()) {
			this.dataTracker.set(NEXT_SHIELD, (byte) (index + 1));
		}
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
	}

	@Override
	public boolean isAffectedByDaylight() {
		return false;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.hasShields() && !source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)
				&& source.getAttacker() != this) {
			if (!this.getWorld().isClient) {
				this.getWorld().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_SHIELD_BLOCK, this.getSoundCategory(), 1.0f, 1.2f);
				if (source.getAttacker() instanceof PlayerEntity player) {
					player.sendMessage(net.minecraft.text.Text.translatable("frostbound.wet_caves.shields_up")
							.formatted(net.minecraft.util.Formatting.DARK_AQUA), true);
				}
			}
			return false;
		}
		return super.damage(source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		// The shields go up once it's out of the tree (not while it's still flying out).
		if (!this.getWorld().isClient && !this.shieldsRaised && this.isAlive() && TreeSpawns.landingOf(this) == null) {
			this.shieldsRaised = true;
			for (int i = this.nextShield(); i < SHIELDS; i++) {
				this.getWorld().spawnEntity(new WardShieldEntity(this.getWorld(), this, i));
			}
		}
	}

	@Override
	protected PersistentProjectileEntity createArrowProjectile(ItemStack arrow, float damageModifier, @Nullable ItemStack shotFrom) {
		// Its own arrows pass its shields.
		ArrowEntity shot = new ArrowEntity(this.getWorld(), this, arrow.copyWithCount(1), shotFrom) {
			@Override
			protected boolean canHit(Entity entity) {
				return !(entity instanceof WardShieldEntity) && super.canHit(entity);
			}
		};
		shot.applyDamageModifier(damageModifier);
		return shot;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_SKELETON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_SKELETON_DEATH;
	}

	/** Never turns into a stray in powder snow (the winter world has plenty). */
	@Override
	protected void convertToStray() {}

	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	protected void dropEquipment(net.minecraft.server.world.ServerWorld world, DamageSource source, boolean causedByPlayer) {}

	@Override
	public float getSoundPitch() {
		return 0.8f + this.random.nextFloat() * 0.1f;
	}

	@Override
	public boolean canImmediatelyDespawn(double distanceSquared) {
		return false;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putByte("NextShield", (byte) this.nextShield());
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.dataTracker.set(NEXT_SHIELD, nbt.getByte("NextShield"));
		// The shields aren't saved: they're raised again round it when it's loaded.
	}

	/** Its tier in the trees' pool. */
	public int tier() {
		return 0;
	}
}
