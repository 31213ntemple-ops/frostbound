package com.frostbound.wetcaves.monolith;

import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.mobs.TreeMobEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ChargedProjectilesComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.GoToWalkTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.World;

import java.util.EnumSet;

/**
 * Piglin Commander: holds a monolith's magma courtyard. Twice a zombie's health, moving just short of a sprint,
 * a slanted shoulder plate over one arm (it drops it: {@link WetCaves#COMMANDER_PAULDRON}). Arrows glance off it.
 * A golden axe up close and a crossbow at range, swapped by how far you are. At 66% and 33% health it <b>calls the
 * guard</b>: <i>tell</i> it raises its axe and blows a horn; <i>action</i> 1-2 sword piglins step out of the smoke round it
 * (angry at you, immune to the Overworld's zombifying); <i>recovery</i> it lowers the horn. It keeps to its courtyard.
 * Extends {@link TreeMobEntity} only for its action sync and gear that never drops (it isn't one of the trees' mobs).
 */
public class PiglinCommanderEntity extends TreeMobEntity {
	public static final int SWAP = 1, CHARGE = 2, AIM = 3, RALLY = 4, SWING = 5;
	private int calls;
	private int attackCooldown, shotCooldown;

	public PiglinCommanderEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 20;
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, WetCaves.options().commanderSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0)
				.add(EntityAttributes.GENERIC_ARMOR, 6.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.3);
	}

	@Override
	public int tier() {
		return 0;
	}

	/** How many times it has called the guard (0 to 2). */
	public int calls() {
		return this.calls;
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_AXE));
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new RallyGoal());
		this.goalSelector.add(2, new FightGoal());
		this.goalSelector.add(5, new GoToWalkTargetGoal(this, 1.0));
		this.goalSelector.add(6, new WanderAroundGoal(this, 0.7));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 10.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (source.getSource() instanceof PersistentProjectileEntity && !unstoppable(source)) {
			return this.ward(source);
		}
		return super.damage(source, amount);
	}

	@Override
	public boolean isImmuneToExplosion(net.minecraft.world.explosion.Explosion explosion) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.getWorld().isClient) {
			if (this.attackCooldown > 0) {
				this.attackCooldown--;
			}
			if (this.shotCooldown > 0) {
				this.shotCooldown--;
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return this.getTarget() != null ? SoundEvents.ENTITY_PIGLIN_BRUTE_ANGRY : SoundEvents.ENTITY_PIGLIN_BRUTE_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_PIGLIN_BRUTE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_PIGLIN_BRUTE_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, net.minecraft.block.BlockState state) {
		this.playSound(SoundEvents.ENTITY_PIGLIN_BRUTE_STEP, 0.15f, 1.0f);
	}

	@Override
	public boolean isFireImmune() {
		return true;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putInt("Calls", this.calls);
		if (this.hasPositionTarget()) {
			nbt.putLong("Home", this.getPositionTarget().asLong());
			nbt.putInt("HomeRange", (int) this.getPositionTargetRange());
		}
	}

	/** Keeps it to its monolith: it wanders within {@code range} of {@code home} and walks back there between fights. */
	public void setHome(BlockPos home, int range) {
		this.setPositionTarget(home, range);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.calls = nbt.getInt("Calls");
		if (nbt.contains("Home")) {
			this.setPositionTarget(BlockPos.fromLong(nbt.getLong("Home")), nbt.getInt("HomeRange"));
		}
	}

	/** Calls out 1-2 sword piglins round it, angry at {@code target}. */
	void callGuard(ServerWorld world, LivingEntity target) {
		int count = 1 + this.random.nextInt(2);
		for (int i = 0; i < count; i++) {
			PiglinEntity piglin = EntityType.PIGLIN.create(world);
			if (piglin == null) {
				continue;
			}
			double a = this.random.nextDouble() * Math.PI * 2;
			Vec3d at = this.getPos().add(Math.cos(a) * 2.0, 0, Math.sin(a) * 2.0);
			BlockPos spot = BlockPos.ofFloored(at);
			for (int dy = 2; dy >= -2; dy--) {
				if (world.isSpaceEmpty(EntityType.PIGLIN.getDimensions().getBoxAt(Vec3d.ofBottomCenter(spot.up(dy))))
						&& world.getBlockState(spot.up(dy - 1)).isSolidBlock(world, spot.up(dy - 1))) {
					at = Vec3d.ofBottomCenter(spot.up(dy));
					break;
				}
			}
			piglin.refreshPositionAndAngles(at.x, at.y, at.z, this.getYaw(), 0);
			piglin.initialize(world, world.getLocalDifficulty(spot), SpawnReason.MOB_SUMMONED, null);
			piglin.setBaby(false);
			piglin.setImmuneToZombification(true);
			piglin.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				piglin.setEquipmentDropChance(slot, 0.0f);
			}
			if (target != null) {
				piglin.getBrain().remember(MemoryModuleType.ANGRY_AT, target.getUuid(), 600L);
				piglin.getBrain().remember(MemoryModuleType.ATTACK_TARGET, target);
			}
			world.spawnEntity(piglin);
			world.spawnParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.8, at.z, 12, 0.3, 0.5, 0.3, 0.02);
			world.spawnParticles(ParticleTypes.FLAME, at.x, at.y + 0.2, at.z, 8, 0.4, 0.1, 0.4, 0.02);
		}
	}

	private boolean holdingCrossbow() {
		return this.getMainHandStack().isOf(Items.CROSSBOW);
	}

	class RallyGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		RallyGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			float[] at = {0.66f, 0.33f};
			return calls < at.length && below(at[calls]) && liveTarget() != null && action() != RALLY;
		}

		@Override
		public boolean shouldContinue() {
			return action() == RALLY;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			calls++;
			setAction(RALLY);
			getNavigation().stop();
			if (holdingCrossbow()) {
				equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_AXE));
			}
			playSound(SoundEvents.ENTITY_PIGLIN_BRUTE_ANGRY, 2.0f, 0.7f);
			playSound(SoundEvents.GOAT_HORN_SOUNDS.get(7).value(), 2.0f, 0.6f);
		}

		@Override
		public void tick() {
			LivingEntity target = liveTarget();
			if (target != null) {
				getLookControl().lookAt(target, 30, 30);
			}
			if (actionAge == options().commanderRallyTellTicks) {
				callGuard((ServerWorld) getWorld(), target);
			}
			if (actionAge >= options().commanderRallyTellTicks + 14) {
				setAction(IDLE);
			}
		}
	}

	/** Axe up close, crossbow at range. */
	class FightGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		FightGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			return liveTarget() != null && (action() == IDLE || action() == SWING);
		}

		@Override
		public boolean shouldContinue() {
			return liveTarget() != null && action() != RALLY;
		}

		@Override
		public void stop() {
			getNavigation().stop();
			if (action() != RALLY) {
				setAction(IDLE);
			}
		}

		@Override
		public void tick() {
			LivingEntity target = liveTarget();
			if (target == null) {
				return;
			}
			getLookControl().lookAt(target, 30, 30);
			double d = distanceTo(target);
			double range = options().commanderCrossbowRange;
			boolean wantBow = d > range && canSee(target), wantAxe = d < range - 2;
			switch (action()) {
				case SWAP -> {
					if (actionAge == 5) {
						equipStack(EquipmentSlot.MAINHAND, new ItemStack(holdingCrossbow() ? Items.GOLDEN_AXE : Items.CROSSBOW));
						playSound(SoundEvents.ITEM_ARMOR_EQUIP_GOLD.value(), 1.0f, 0.9f);
					}
					if (actionAge >= 10) {
						setAction(IDLE);
					}
				}
				case CHARGE -> {
					getNavigation().stop();
					if (actionAge == 1) {
						playSound(SoundEvents.ITEM_CROSSBOW_LOADING_START.value(), 1.0f, 1.0f);
					}
					if (actionAge >= 20) {
						getMainHandStack().set(DataComponentTypes.CHARGED_PROJECTILES, ChargedProjectilesComponent.of(new ItemStack(Items.ARROW)));
						playSound(SoundEvents.ITEM_CROSSBOW_LOADING_END.value(), 1.0f, 1.0f);
						setAction(AIM);
					}
				}
				case AIM -> {
					getNavigation().stop();
					if (actionAge >= 10) {
						ItemStack crossbow = getMainHandStack();
						PersistentProjectileEntity arrow = ProjectileUtil.createArrowProjectile(PiglinCommanderEntity.this, new ItemStack(Items.ARROW),
								1.0f, crossbow.isOf(Items.CROSSBOW) ? crossbow : null);
						double dx = target.getX() - getX(), dz = target.getZ() - getZ();
						double dy = target.getBodyY(0.33) - arrow.getY();
						arrow.setVelocity(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.12, dz, 3.0f, 4.0f);
						arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
						getWorld().spawnEntity(arrow);
						crossbow.remove(DataComponentTypes.CHARGED_PROJECTILES);
						playSound(SoundEvents.ITEM_CROSSBOW_SHOOT, 1.0f, 1.0f);
						shotCooldown = 25;
						setAction(IDLE);
					}
				}
				case SWING -> {
					getNavigation().startMovingTo(target, 1.0);
					if (actionAge >= 8) {
						setAction(IDLE);
					}
				}
				default -> {
					if (holdingCrossbow() ? wantAxe : wantBow) {
						setAction(SWAP);
						getNavigation().stop();
						return;
					}
					if (holdingCrossbow()) {
						if (shotCooldown <= 0 && canSee(target)) {
							setAction(CHARGE);
						} else {
							getNavigation().startMovingTo(target, 1.0);
						}
						return;
					}
					getNavigation().startMovingTo(target, 1.0);
					if (attackCooldown <= 0 && isInAttackRange(target)) {
						swingHand(Hand.MAIN_HAND);
						tryAttack(target);
						attackCooldown = 22;
						setAction(SWING);
					}
				}
			}
		}
	}
}
