package com.frostbound.drycaves;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.DyeColor;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LightType;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;

/**
 * The Dry Forested Caves' wither skeletons: vanilla wither skeletons (model, Wither on hit, flaming arrows) with
 * their own kit instead of a stone sword. They come in {@link Warbands} (a Mage with its Soldiers and Archers) round
 * the Nether ruins. Their loot tables are the wither skeleton's plus a chance of Compressed Coal (25% one, 10% two).
 *
 * <ul>
 *   <li>{@link Minion}: unarmed. The Wither Mage summons these (those drop nothing, and crumble when it dies).</li>
 *   <li>{@link Soldier}: iron chestplate, stone axe and a black shield. Holds the line in front of its Mage
 *   ({@link HoldLineGoal}); arrows barely hurt it while the Mage lives.</li>
 *   <li>{@link Archer}: chainmail leggings and boots, and a bow. Looses volleys when its Mage calls them
 *   ({@link VolleyGoal}).</li>
 *   <li>{@link WitherMageEntity}: gold chestplate and leggings and the Wither Staff; leads, heals and summons.</li>
 * </ul>
 */
public abstract class CaveWitherSkeleton extends WitherSkeletonEntity {
	/** The warband it belongs to (its Mage's UUID), if any. */
	@Nullable
	private UUID warband;

	protected CaveWitherSkeleton(EntityType<? extends CaveWitherSkeleton> type, World world) {
		super(type, world);
	}

	@Nullable
	public UUID warband() {
		return this.warband;
	}

	public void setWarband(@Nullable UUID warband) {
		this.warband = warband;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.getWorld().isClient && this.warband != null && (this.age + this.getId()) % 20 == 0) {
			Warbands.seen(this);
		}
	}

	@Override
	public void onDeath(DamageSource source) {
		super.onDeath(source);
		if (!this.getWorld().isClient) {
			Warbands.died(this, source);
		}
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (this.warband != null) {
			nbt.putUuid("Warband", this.warband);
		}
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.warband = nbt.containsUuid("Warband") ? nbt.getUuid("Warband") : null;
	}

	static FrostboundConfig.DryCavesOptions options() {
		return DryCaves.options();
	}

	@Override
	protected abstract void initEquipment(Random random, LocalDifficulty localDifficulty);

	/**
	 * Natural spawns: they're only in the Nether ruins' spawn lists (structure/nether_ruin.json, the ruin and a margin
	 * round it), not the biome's, so this is round the ruins only. Any light by default ({@code maxSpawnBlockLight} 15),
	 * like a Nether fortress: the ruins burn. Spawners and eggs ignore light.
	 */
	public static boolean canSpawn(EntityType<? extends CaveWitherSkeleton> type, ServerWorldAccess world, SpawnReason reason,
			BlockPos pos, Random random) {
		if (!HostileEntity.canSpawnIgnoreLightLevel(type, world, reason, pos, random)) {
			return false;
		}
		boolean natural = reason == SpawnReason.NATURAL || reason == SpawnReason.CHUNK_GENERATION || reason == SpawnReason.STRUCTURE;
		return !natural || world.getLightLevel(LightType.BLOCK, pos) <= DryCaves.options().maxSpawnBlockLight;
	}

	/** Unarmed. */
	public static class Minion extends CaveWitherSkeleton {
		private boolean summoned;

		public Minion(EntityType<? extends Minion> type, World world) {
			super(type, world);
		}

		@Override
		protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
			this.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}

		/** Called up by a Wither Mage: drops no loot and no experience (no farming the mage). */
		public boolean isSummoned() {
			return this.summoned;
		}

		public void setSummoned(boolean summoned) {
			this.summoned = summoned;
		}

		@Override
		protected boolean shouldDropLoot() {
			return !this.summoned && super.shouldDropLoot();
		}

		@Override
		protected int getXpToDrop() {
			return this.summoned ? 0 : super.getXpToDrop();
		}

		@Override
		protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
			if (!this.summoned) {
				super.dropEquipment(world, source, causedByPlayer);
			}
		}

		@Override
		public void writeCustomDataToNbt(NbtCompound nbt) {
			super.writeCustomDataToNbt(nbt);
			nbt.putBoolean("Summoned", this.summoned);
		}

		@Override
		public void readCustomDataFromNbt(NbtCompound nbt) {
			super.readCustomDataFromNbt(nbt);
			this.summoned = nbt.getBoolean("Summoned");
		}
	}

	/** Iron chestplate, stone axe, a black shield; holds the line. */
	public static class Soldier extends CaveWitherSkeleton {
		public Soldier(EntityType<? extends Soldier> type, World world) {
			super(type, world);
		}

		@Override
		protected void initGoals() {
			super.initGoals();
			this.goalSelector.add(3, new HoldLineGoal(this));
		}

		@Override
		protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
			this.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_AXE));
			ItemStack shield = new ItemStack(Items.SHIELD);
			shield.set(DataComponentTypes.BASE_COLOR, DyeColor.BLACK);
			this.equipStack(EquipmentSlot.OFFHAND, shield);
		}

		/** Arrows mostly glance off its shield while its Mage lives. */
		@Override
		public boolean damage(DamageSource source, float amount) {
			if (source.isIn(DamageTypeTags.IS_PROJECTILE) && !this.getWorld().isClient && Warbands.ledBy(this)) {
				amount *= options().soldierProjectileDamage;
				this.playSound(SoundEvents.ITEM_SHIELD_BLOCK, 1.0f, 0.8f + this.random.nextFloat() * 0.4f);
			}
			return super.damage(source, amount);
		}
	}

	/**
	 * A Soldier holds its place in the line between its Mage and their target ({@link Warbands#guardSpot}), facing
	 * the target, until the target comes within {@code engageRange} of it (or nearly that of the Mage): then it
	 * breaks off and charges (the melee goal). Only while its Mage lives.
	 */
	static class HoldLineGoal extends Goal {
		private final Soldier soldier;
		private int slot, count = 1, recount, repath;

		HoldLineGoal(Soldier soldier) {
			this.soldier = soldier;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = this.soldier.getTarget();
			WitherMageEntity mage = target == null ? null : Warbands.leader(this.soldier);
			return mage != null && target.isAlive() && !engaged(target, mage);
		}

		private boolean engaged(LivingEntity target, WitherMageEntity mage) {
			double engage = options().engageRange;
			double nearMage = engage + options().lineDistance;
			return this.soldier.squaredDistanceTo(target) < engage * engage || mage.squaredDistanceTo(target) < nearMage * nearMage;
		}

		@Override
		public boolean shouldContinue() {
			return this.canStart();
		}

		@Override
		public void start() {
			this.recount = 0;
			this.repath = 0;
		}

		@Override
		public void tick() {
			LivingEntity target = this.soldier.getTarget();
			WitherMageEntity mage = Warbands.leader(this.soldier);
			if (target == null || mage == null || !(this.soldier.getWorld() instanceof ServerWorld world)) {
				return;
			}
			if (--this.recount <= 0) {
				// Its place in the line: soldiers of the band in a fixed order.
				List<CaveWitherSkeleton> line = Warbands.members(world, this.soldier.warband(), mage.getPos()).stream()
						.filter(m -> m instanceof Soldier).sorted(java.util.Comparator.comparing(m -> m.getUuid())).toList();
				this.slot = Math.max(0, line.indexOf(this.soldier));
				this.count = Math.max(1, line.size());
				this.recount = 20;
			}
			Vec3d spot = Warbands.guardSpot(mage.getPos(), target.getPos(), this.slot, this.count);
			if (this.soldier.squaredDistanceTo(spot) > 1.5 * 1.5) {
				if (--this.repath <= 0) {
					this.soldier.getNavigation().startMovingTo(spot.x, spot.y, spot.z, 1.15);
					this.repath = 10;
				}
			} else {
				this.soldier.getNavigation().stop();
			}
			this.soldier.getLookControl().lookAt(target, 30.0f, 30.0f);
		}

		@Override
		public void stop() {
			this.soldier.getNavigation().stop();
		}
	}

	/** Chainmail leggings and boots, a bow (so it shoots, with the wither skeleton's flaming arrows); volleys on order. */
	public static class Archer extends CaveWitherSkeleton {
		private boolean volleyOrdered;

		public Archer(EntityType<? extends Archer> type, World world) {
			super(type, world);
		}

		@Override
		protected void initGoals() {
			super.initGoals();
			this.goalSelector.add(3, new VolleyGoal(this));
		}

		/** Its Mage calls a volley: it draws with the others and looses together. */
		public void orderVolley() {
			this.volleyOrdered = true;
		}

		public boolean isVolleyOrdered() {
			return this.volleyOrdered;
		}

		/** A volley: {@code volleyArrows} flaming arrows fanned at the target, at full draw. */
		void loose(LivingEntity target) {
			ItemStack bow = this.getStackInHand(ProjectileUtil.getHandPossiblyHolding(this, Items.BOW));
			if (!bow.isOf(Items.BOW)) {
				return;
			}
			int arrows = Math.max(1, options().volleyArrows);
			for (int i = 0; i < arrows; i++) {
				PersistentProjectileEntity arrow = this.createArrowProjectile(this.getProjectileType(bow), 1.0f, bow);
				double dx = target.getX() - this.getX(), dz = target.getZ() - this.getZ();
				double dy = target.getBodyY(0.3333) - arrow.getY();
				double spread = Math.toRadians((i - (arrows - 1) / 2.0) * 6.0);
				double rx = dx * Math.cos(spread) - dz * Math.sin(spread), rz = dx * Math.sin(spread) + dz * Math.cos(spread);
				arrow.setVelocity(rx, dy + Math.sqrt(dx * dx + dz * dz) * 0.2, rz, 1.6f, 2.0f);
				this.getWorld().spawnEntity(arrow);
			}
			this.playSound(SoundEvents.ENTITY_SKELETON_SHOOT, 1.2f, 0.8f);
		}

		@Override
		protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
			this.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
			this.equipStack(EquipmentSlot.FEET, new ItemStack(Items.CHAINMAIL_BOOTS));
			this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		}
	}

	/**
	 * A volley, when the Archer's Mage calls one: tell (it stops and draws with the rest, {@code volleyTellTicks}),
	 * action (all loose together), recovery ({@code volleyRecoveryTicks} standing, bow down: an opening). Not cut off.
	 */
	static class VolleyGoal extends Goal {
		private final Archer archer;
		private int ticks;

		VolleyGoal(Archer archer) {
			this.archer = archer;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			if (this.archer.volleyOrdered && !this.archer.isHolding(Items.BOW)) {
				this.archer.volleyOrdered = false;
			}
			return this.archer.volleyOrdered && this.archer.getTarget() != null && this.archer.getTarget().isAlive();
		}

		@Override
		public boolean shouldContinue() {
			return this.archer.isAlive() && this.ticks < options().volleyTellTicks + options().volleyRecoveryTicks;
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
			this.archer.volleyOrdered = false;
			this.archer.getNavigation().stop();
			this.archer.setCurrentHand(ProjectileUtil.getHandPossiblyHolding(this.archer, Items.BOW));
		}

		@Override
		public void tick() {
			this.ticks++;
			this.archer.getNavigation().stop();
			LivingEntity target = this.archer.getTarget();
			if (target != null) {
				this.archer.getLookControl().lookAt(target, 30.0f, 30.0f);
			}
			if (this.ticks == options().volleyTellTicks) {
				this.archer.clearActiveItem();
				if (target != null && target.isAlive()) {
					this.archer.loose(target);
				}
			} else if (this.ticks < options().volleyTellTicks && this.ticks % 4 == 0 && this.archer.getWorld() instanceof ServerWorld world) {
				world.spawnParticles(ParticleTypes.FLAME, this.archer.getX(), this.archer.getBodyY(1.1), this.archer.getZ(), 1, 0.15, 0.1, 0.15, 0.0);
			}
		}

		@Override
		public void stop() {
			this.archer.clearActiveItem();
		}
	}
}
