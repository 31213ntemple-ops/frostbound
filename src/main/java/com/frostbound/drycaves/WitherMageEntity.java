package com.frostbound.drycaves;

import net.minecraft.entity.EntityData;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.EntityView;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * The Wither Mage: a wither skeleton in a gold chestplate and leggings, holding the Wither Staff (a mob-only
 * item; it never drops). When another wither skeleton near it (any kind) falls below half health, it casts:
 *
 * <ol>
 *   <li><b>Tell</b> ({@code mageTellTicks}): it stops, raises its arms and soul fire spirals round it, with
 *   the evoker's "preparing" sound.</li>
 *   <li><b>Cast:</b> heals the {@code mageHealTargets} most hurt wither skeletons in {@code mageRange} by
 *   {@code mageHealAmount} each, and summons one Wither Minion beside itself (unless {@code mageMaxMinions}
 *   summoned minions are already round it). Summoned minions drop nothing.</li>
 *   <li><b>Recovery</b> ({@code mageRecoveryTicks}): it stands still, an opening. Then {@code mageCooldownTicks}
 *   before it can cast again.</li>
 * </ol>
 * It never heals itself: kill it first.
 *
 * <p>It leads a warband ({@link Warbands}): a natural spawn (or a spawn egg) brings {@code bandSoldiers} Soldiers
 * and {@code bandArchers} Archers with it, and never within {@code bandSpacing} of another Mage. While it has
 * Soldiers it keeps {@code mageKeepBack} from its target behind their line ({@link KeepBackGoal}) instead of
 * fighting, and every {@code volleyCooldownTicks} it sounds a horn and its Archers loose a volley. When it dies the
 * band breaks.
 */
public class WitherMageEntity extends CaveWitherSkeleton {
	private int cooldown;
	private int volleyCooldown;

	public WitherMageEntity(EntityType<? extends WitherMageEntity> type, World world) {
		super(type, world);
	}

	@Override
	protected void initGoals() {
		super.initGoals();
		this.goalSelector.add(1, new CastGoal(this));
		this.goalSelector.add(3, new KeepBackGoal(this));
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		this.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
		this.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
		this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(DryCaves.WITHER_STAFF));
		this.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
	}

	@Nullable
	@Override
	public EntityData initialize(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason spawnReason,
			@Nullable EntityData entityData) {
		EntityData data = super.initialize(world, difficulty, spawnReason, entityData);
		// It would drop the staff for a better weapon it picked up.
		this.setCanPickUpLoot(false);
		if (spawnReason == SpawnReason.NATURAL || spawnReason == SpawnReason.STRUCTURE || spawnReason == SpawnReason.CHUNK_GENERATION
				|| spawnReason == SpawnReason.SPAWN_EGG) {
			this.raiseBand(world, spawnReason);
		}
		return data;
	}

	/** Its Soldiers and Archers, round it, and the band they make (all kept: a band doesn't despawn piecemeal). */
	public List<CaveWitherSkeleton> raiseBand(ServerWorldAccess world, SpawnReason reason) {
		List<CaveWitherSkeleton> members = new java.util.ArrayList<>();
		members.add(this);
		this.setPersistent();
		for (int i = 0; i < options().bandSoldiers + options().bandArchers; i++) {
			EntityType<? extends CaveWitherSkeleton> type = i < options().bandSoldiers ? DryCaves.WITHER_SOLDIER : DryCaves.WITHER_ARCHER;
			CaveWitherSkeleton escort = type.create(world.toServerWorld());
			if (escort == null) {
				continue;
			}
			BlockPos at = this.freeSpot(world, escort, i < options().bandSoldiers ? 2 : 3);
			escort.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, this.getYaw(), 0.0f);
			escort.initialize(world, world.getLocalDifficulty(at), reason, null);
			escort.setPersistent();
			world.spawnEntityAndPassengers(escort);
			members.add(escort);
		}
		Warbands.form(this, members);
		return members;
	}

	/** Natural spawns: as any of them, and never within bandSpacing of another Mage (one band to a stretch of ruin). */
	public static boolean canSpawnMage(EntityType<WitherMageEntity> type, ServerWorldAccess world, SpawnReason reason, BlockPos pos,
			Random random) {
		if (!canSpawn(type, world, reason, pos, random)) {
			return false;
		}
		double r = options().bandSpacing;
		return world.getEntitiesByClass(WitherMageEntity.class, new Box(pos).expand(r), LivingEntity::isAlive).isEmpty();
	}

	@Override
	public void tick() {
		super.tick();
		if (this.cooldown > 0) {
			this.cooldown--;
		}
		if (this.getWorld() instanceof ServerWorld world && --this.volleyCooldown <= 0 && (this.age + this.getId()) % 5 == 0) {
			this.callVolley(world);
		}
	}

	/** Sounds the horn and orders its Archers' volley, if it has a target they can shoot at. Returns how many draw. */
	public int callVolley(ServerWorld world) {
		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive() || this.warband() == null) {
			return 0;
		}
		int ordered = 0;
		for (CaveWitherSkeleton m : Warbands.members(world, this.warband(), this.getPos())) {
			if (m instanceof CaveWitherSkeleton.Archer archer && archer.isHolding(Items.BOW) && archer.squaredDistanceTo(target) < 24 * 24
					&& archer.canSee(target)) {
				if (archer.getTarget() == null) {
					archer.setTarget(target);
				}
				archer.orderVolley();
				ordered++;
			}
		}
		if (ordered > 0) {
			world.playSound(null, this.getBlockPos(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.5f, 1.3f);
			world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getBodyY(1.2), this.getZ(), 10, 0.2, 0.3, 0.2, 0.03);
			this.volleyCooldown = options().volleyCooldownTicks;
		}
		return ordered;
	}

	/** Whether any Soldier of its band still stands (while one does it keeps back). */
	public boolean hasSoldiers() {
		return this.getWorld() instanceof ServerWorld world && this.warband() != null
				&& Warbands.members(world, this.warband(), this.getPos()).stream().anyMatch(m -> m instanceof CaveWitherSkeleton.Soldier);
	}

	public int cooldown() {
		return this.cooldown;
	}

	public void setCooldown(int ticks) {
		this.cooldown = ticks;
	}

	/** Other wither skeletons in reach, most hurt (by share of health) first. */
	public List<WitherSkeletonEntity> allies() {
		double r = options().mageRange;
		List<WitherSkeletonEntity> allies = this.getWorld().getEntitiesByClass(WitherSkeletonEntity.class, this.getBoundingBox().expand(r),
				e -> e != this && e.isAlive() && e.squaredDistanceTo(this) <= r * r);
		allies.sort(Comparator.comparingDouble(e -> e.getHealth() / e.getMaxHealth()));
		return allies;
	}

	/** Whether an ally has fallen below half health: the only time it casts. */
	public boolean allyBelowHalf() {
		return this.allies().stream().anyMatch(e -> e.getHealth() < e.getMaxHealth() * 0.5f);
	}

	/** The cast itself: heals the most hurt allies and summons a minion. Returns the minion, if one came. */
	@Nullable
	public CaveWitherSkeleton.Minion cast(ServerWorld world) {
		int healed = 0;
		for (WitherSkeletonEntity ally : this.allies()) {
			if (healed >= options().mageHealTargets || ally.getHealth() >= ally.getMaxHealth()) {
				break;
			}
			ally.heal(options().mageHealAmount);
			world.spawnParticles(ParticleTypes.SOUL, ally.getX(), ally.getBodyY(0.6), ally.getZ(), 12, 0.3, 0.5, 0.3, 0.03);
			world.spawnParticles(ParticleTypes.HEART, ally.getX(), ally.getBodyY(1.0), ally.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
			healed++;
		}
		world.playSound(null, this.getBlockPos(), SoundEvents.ENTITY_EVOKER_CAST_SPELL, SoundCategory.HOSTILE, 1.0f, 0.7f);
		if (summonedNearby(world, this) >= options().mageMaxMinions) {
			return null;
		}
		CaveWitherSkeleton.Minion minion = DryCaves.WITHER_MINION.create(world);
		if (minion == null) {
			return null;
		}
		BlockPos at = this.summonSpot(world, minion);
		minion.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, this.getYaw(), 0.0f);
		minion.initialize(world, world.getLocalDifficulty(at), SpawnReason.MOB_SUMMONED, null);
		minion.setSummoned(true);
		LivingEntity target = this.getTarget();
		if (target != null) {
			minion.setTarget(target);
		}
		world.spawnEntityAndPassengers(minion);
		world.spawnParticles(ParticleTypes.LARGE_SMOKE, minion.getX(), minion.getBodyY(0.5), minion.getZ(), 20, 0.3, 0.8, 0.3, 0.02);
		world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, minion.getX(), minion.getY() + 0.1, minion.getZ(), 16, 0.4, 0.05, 0.4, 0.02);
		return minion;
	}

	/** Summoned minions within 24 blocks (the cap is on these, so a fight never fills up with them). */
	static int summonedNearby(EntityView world, WitherMageEntity mage) {
		return world.getEntitiesByClass(CaveWitherSkeleton.Minion.class, mage.getBoundingBox().expand(24),
				m -> m.isAlive() && m.isSummoned()).size();
	}

	/** A free spot one or two blocks from the mage, or its own spot. */
	private BlockPos summonSpot(ServerWorld world, CaveWitherSkeleton.Minion minion) {
		return this.freeSpot(world, minion, 2);
	}

	/** A free spot within {@code reach} blocks with solid ground under it, or its own spot. */
	private BlockPos freeSpot(ServerWorldAccess world, CaveWitherSkeleton other, int reach) {
		Random random = this.getRandom();
		for (int i = 0; i < 12; i++) {
			BlockPos p = this.getBlockPos().add(random.nextInt(2 * reach + 1) - reach, 0, random.nextInt(2 * reach + 1) - reach);
			Box box = other.getType().getDimensions().getBoxAt(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
			if (!p.equals(this.getBlockPos()) && world.isSpaceEmpty(box) && world.getBlockState(p.down()).isSolidBlock(world, p.down())) {
				return p;
			}
		}
		return this.getBlockPos();
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putInt("CastCooldown", this.cooldown);
		nbt.putInt("VolleyCooldown", this.volleyCooldown);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.cooldown = nbt.getInt("CastCooldown");
		this.volleyCooldown = nbt.getInt("VolleyCooldown");
	}

	/**
	 * While a Soldier of its band stands, the Mage keeps {@code mageKeepBack} from its target (stepping back if it
	 * comes on, following if it falls behind) instead of fighting. Once its line is gone it fights like the rest.
	 */
	static class KeepBackGoal extends Goal {
		private final WitherMageEntity mage;
		private int repath;

		KeepBackGoal(WitherMageEntity mage) {
			this.mage = mage;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = this.mage.getTarget();
			return target != null && target.isAlive() && (this.mage.age + this.mage.getId()) % 4 == 0 && this.mage.hasSoldiers();
		}

		@Override
		public boolean shouldContinue() {
			LivingEntity target = this.mage.getTarget();
			return target != null && target.isAlive() && ((this.mage.age + this.mage.getId()) % 20 != 0 || this.mage.hasSoldiers());
		}

		@Override
		public void tick() {
			LivingEntity target = this.mage.getTarget();
			if (target == null) {
				return;
			}
			this.mage.getLookControl().lookAt(target, 30.0f, 30.0f);
			double keep = options().mageKeepBack;
			double d = Math.sqrt(this.mage.squaredDistanceTo(target));
			if (Math.abs(d - keep) < 1.5) {
				this.mage.getNavigation().stop();
				return;
			}
			if (--this.repath <= 0) {
				net.minecraft.util.math.Vec3d away = this.mage.getPos().subtract(target.getPos());
				away = away.lengthSquared() < 1.0e-4 ? new net.minecraft.util.math.Vec3d(1, 0, 0) : away.normalize();
				net.minecraft.util.math.Vec3d spot = target.getPos().add(away.multiply(keep));
				this.mage.getNavigation().startMovingTo(spot.x, spot.y, spot.z, 1.15);
				this.repath = 10;
			}
		}

		@Override
		public void stop() {
			this.mage.getNavigation().stop();
		}
	}

	/** Tell, cast, recovery. Can't be cut off once started. */
	static class CastGoal extends Goal {
		private final WitherMageEntity mage;
		private int ticks;

		CastGoal(WitherMageEntity mage) {
			this.mage = mage;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			// Looked for every half second, not every tick (on a tick the mob picks goals: (age + id) even).
			return this.mage.cooldown <= 0 && (this.mage.age + this.mage.getId()) % 10 == 0 && this.mage.allyBelowHalf();
		}

		@Override
		public boolean shouldContinue() {
			return this.mage.isAlive() && this.ticks < Math.max(1, options().mageTellTicks) + options().mageRecoveryTicks;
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
			this.mage.getNavigation().stop();
			this.mage.setAttacking(true);
			this.mage.playSound(SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 1.0f, 0.6f);
		}

		@Override
		public void tick() {
			this.ticks++;
			this.mage.getNavigation().stop();
			if (!(this.mage.getWorld() instanceof ServerWorld world)) {
				return;
			}
			int tell = Math.max(1, options().mageTellTicks);
			if (this.ticks < tell) {
				List<WitherSkeletonEntity> allies = this.mage.allies();
				if (!allies.isEmpty()) {
					this.mage.getLookControl().lookAt(allies.get(0), 30.0f, 30.0f);
				}
				// Soul fire spiralling up round the mage.
				double angle = this.ticks * 0.6;
				double rise = (double) this.ticks / tell * 2.2;
				for (int i = 0; i < 2; i++) {
					double a = angle + i * Math.PI;
					world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, this.mage.getX() + MathHelper.cos((float) a) * 0.8,
							this.mage.getY() + rise, this.mage.getZ() + MathHelper.sin((float) a) * 0.8, 1, 0, 0, 0, 0);
				}
			} else if (this.ticks == tell) {
				this.mage.cast(world);
				this.mage.setAttacking(false);
			} else if (this.ticks % 5 == 0) {
				world.spawnParticles(ParticleTypes.SMOKE, this.mage.getX(), this.mage.getBodyY(0.9), this.mage.getZ(), 2, 0.2, 0.2, 0.2, 0.01);
			}
		}

		@Override
		public void stop() {
			this.mage.setAttacking(false);
			this.mage.cooldown = options().mageCooldownTicks;
		}
	}
}
