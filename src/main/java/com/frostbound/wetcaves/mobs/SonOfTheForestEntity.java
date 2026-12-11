package com.frostbound.wetcaves.mobs;

import com.frostbound.copper.CopperGear;
import com.frostbound.wetcaves.WetCaves;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ChargedProjectilesComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.EnumSet;

/**
 * Son of the Forest (proficiency 1): three times a zombie's health, big and slow, in iron armour with Thorns. An axe
 * up close and a crossbow at range: it swaps between them by how far you are ({@code sonCrossbowRange}). It carries a
 * shield and raises it whenever you're close and facing it, lowering it only to swing, like a player in a duel; hit
 * the raised shield with an axe and it's down for {@code sonShieldDisabledTicks}.
 *
 * <p>At half health its armour <b>breaks</b> (<i>tell</i>: it staggers, iron flaking off it) into Protection IV copper,
 * and it takes up an enchanted copper shield with <b>Rush</b>: <i>tell</i> it plants itself behind the shield, a pale
 * line on the ground showing where it'll run ({@code sonRushTellTicks}); <i>action</i> it charges along that line. If it
 * connects you're thrown back, slowed and hurt; if it misses (runs its length or into a wall) it's left
 * <i>stunned</i> ({@code sonRushStunTicks}, the recovery) and its shield is down for a while.
 */
public class SonOfTheForestEntity extends TreeMobEntity {
	public static final int SWAP = 1, CHARGE = 2, AIM = 3, SHED = 4, RUSH_TELL = 5, RUSH = 6, STUNNED = 7, SWING = 8;
	private boolean shed;
	private int shieldDisabled, shieldDown, attackCooldown, rushCooldown = 60, shotCooldown;

	public SonOfTheForestEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 60.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().sonSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 35.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6)
				.add(EntityAttributes.GENERIC_SCALE, 1.15)
				.add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.0);
	}

	@Override
	public int tier() {
		return 1;
	}

	public boolean hasShed() {
		return this.shed;
	}

	public boolean shieldDisabled() {
		return this.shieldDisabled > 0;
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		World world = this.getWorld();
		this.equipStack(EquipmentSlot.HEAD, Gear.enchanted(world, Items.IRON_HELMET, Enchantments.THORNS, 2));
		this.equipStack(EquipmentSlot.CHEST, Gear.enchanted(world, Items.IRON_CHESTPLATE, Enchantments.THORNS, 2));
		this.equipStack(EquipmentSlot.LEGS, Gear.enchanted(world, Items.IRON_LEGGINGS, Enchantments.THORNS, 2));
		this.equipStack(EquipmentSlot.FEET, Gear.enchanted(world, Items.IRON_BOOTS, Enchantments.THORNS, 2));
		this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		this.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new ShedGoal());
		this.goalSelector.add(2, new RushGoal());
		this.goalSelector.add(3, new FightGoal());
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	private boolean holdingCrossbow() {
		return this.getMainHandStack().isOf(Items.CROSSBOW);
	}

	@Override
	protected void takeShieldHit(LivingEntity attacker) {
		super.takeShieldHit(attacker);
		if (attacker.disablesShield()) {
			this.disableShield(options().sonShieldDisabledTicks);
		}
	}

	/** Lowers the shield and keeps it down for {@code ticks}. */
	public void disableShield(int ticks) {
		this.shieldDisabled = ticks;
		this.stopUsingItem();
		this.playSound(SoundEvents.ITEM_SHIELD_BREAK, 1.0f, 0.8f + this.random.nextFloat() * 0.4f);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.getWorld().isClient) {
			return;
		}
		if (this.shieldDisabled > 0) {
			this.shieldDisabled--;
		}
		if (this.shieldDown > 0) {
			this.shieldDown--;
		}
		if (this.attackCooldown > 0) {
			this.attackCooldown--;
		}
		if (this.rushCooldown > 0) {
			this.rushCooldown--;
		}
		if (this.shotCooldown > 0) {
			this.shotCooldown--;
		}
		this.updateShield();
	}

	/** Up whenever a target close by faces it and nothing else is going on; down to swing, shoot or move. */
	private void updateShield() {
		LivingEntity target = this.liveTarget();
		boolean want = target != null && this.shieldDisabled <= 0 && this.shieldDown <= 0 && !this.holdingCrossbow()
				&& (this.action() == IDLE || this.action() == RUSH_TELL)
				&& this.getOffHandStack().getItem() instanceof net.minecraft.item.ShieldItem
				&& this.squaredDistanceTo(target) < options().sonShieldRange * options().sonShieldRange && facing(target, this);
		if (this.action() == RUSH_TELL && this.shieldDisabled <= 0) {
			want = true;
		}
		if (want && !this.isUsingItem()) {
			this.setCurrentHand(Hand.OFF_HAND);
		} else if (!want && this.isUsingItem()) {
			this.stopUsingItem();
		}
	}

	/** Whether {@code who} is looking roughly at {@code at}. */
	static boolean facing(LivingEntity who, LivingEntity at) {
		Vec3d look = who.getRotationVec(1.0f).multiply(1, 0, 1);
		Vec3d to = at.getPos().subtract(who.getPos()).multiply(1, 0, 1);
		if (look.lengthSquared() < 1.0e-6 || to.lengthSquared() < 1.0e-6) {
			return true;
		}
		return look.normalize().dotProduct(to.normalize()) > 0.5;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_RAVAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_IRON_GOLEM_DEATH;
	}

	@Override
	public float getSoundPitch() {
		return 0.6f + this.random.nextFloat() * 0.1f;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("Shed", this.shed);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.shed = nbt.getBoolean("Shed");
	}

	/** Swaps to the copper gear of its second half (the iron flakes off). */
	void shed(ServerWorld world) {
		this.shed = true;
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack old = this.getEquippedStack(slot);
			if (!old.isEmpty()) {
				world.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, old), this.getX(), this.getBodyY(0.5), this.getZ(),
						12, 0.4, 0.6, 0.4, 0.15);
			}
		}
		this.playSound(SoundEvents.ENTITY_ITEM_BREAK, 1.5f, 0.6f);
		this.playSound(SoundEvents.ENTITY_IRON_GOLEM_DAMAGE, 1.2f, 0.7f);
		this.equipStack(EquipmentSlot.HEAD, Gear.enchanted(world, CopperGear.COPPER_HELMET, Enchantments.PROTECTION, 4));
		this.equipStack(EquipmentSlot.CHEST, Gear.enchanted(world, CopperGear.COPPER_CHESTPLATE, Enchantments.PROTECTION, 4));
		this.equipStack(EquipmentSlot.LEGS, Gear.enchanted(world, CopperGear.COPPER_LEGGINGS, Enchantments.PROTECTION, 4));
		this.equipStack(EquipmentSlot.FEET, Gear.enchanted(world, CopperGear.COPPER_BOOTS, Enchantments.PROTECTION, 4));
		this.equipStack(EquipmentSlot.OFFHAND, Gear.enchanted(world, WetCaves.COPPER_SHIELD, WetCaves.RUSH, 1));
		this.shieldDisabled = 0;
	}

	class ShedGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		ShedGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return !shed && below(0.5f) && (action() == IDLE || action() == SWING);
		}

		@Override
		public boolean shouldContinue() {
			return action() == SHED;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			stopUsingItem();
			setAction(SHED);
			getNavigation().stop();
			playSound(SoundEvents.ENTITY_IRON_GOLEM_REPAIR, 1.2f, 0.5f);
		}

		@Override
		public void tick() {
			ServerWorld world = (ServerWorld) getWorld();
			if (actionAge % 4 == 0) {
				world.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.IRON_NUGGET)), getX(), getBodyY(0.6),
						getZ(), 4, 0.4, 0.5, 0.4, 0.08);
			}
			if (actionAge == options().sonShedTellTicks) {
				shed(world);
			}
			if (actionAge >= options().sonShedTellTicks + 16) {
				setAction(IDLE);
			}
		}
	}

	/** Axe up close, crossbow at range, swapping by distance. */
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
			return liveTarget() != null && (action() == IDLE || action() == SWAP || action() == CHARGE || action() == AIM || action() == SWING);
		}

		@Override
		public void stop() {
			getNavigation().stop();
			if (action() == SWAP || action() == CHARGE || action() == AIM || action() == SWING) {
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
			boolean wantBow = d > options().sonCrossbowRange && canSee(target);
			boolean wantAxe = d < options().sonCrossbowRange - 2;
			switch (action()) {
				case SWAP -> {
					if (actionAge == 6) {
						equipStack(EquipmentSlot.MAINHAND, new ItemStack(holdingCrossbow() ? Items.IRON_AXE : Items.CROSSBOW));
						playSound(SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), 1.0f, 0.8f);
					}
					if (actionAge >= 12) {
						setAction(IDLE);
					}
				}
				case CHARGE -> {
					getNavigation().stop();
					if (actionAge == 1) {
						playSound(SoundEvents.ITEM_CROSSBOW_LOADING_START.value(), 1.0f, 0.8f);
					}
					if (actionAge >= options().sonCrossbowChargeTicks) {
						getMainHandStack().set(DataComponentTypes.CHARGED_PROJECTILES, ChargedProjectilesComponent.of(new ItemStack(Items.ARROW)));
						playSound(SoundEvents.ITEM_CROSSBOW_LOADING_END.value(), 1.0f, 0.8f);
						setAction(AIM);
					}
				}
				case AIM -> {
					getNavigation().stop();
					if (actionAge >= 12) {
						shoot(target);
						shotCooldown = 30;
						setAction(IDLE);
					}
				}
				case SWING -> {
					if (actionAge >= 8) {
						setAction(IDLE);
					}
				}
				default -> {
					// Swap to what this range wants.
					if (holdingCrossbow() ? wantAxe : wantBow) {
						stopUsingItem();
						setAction(SWAP);
						getNavigation().stop();
						return;
					}
					if (holdingCrossbow()) {
						if (shotCooldown <= 0 && canSee(target)) {
							setAction(CHARGE);
						} else if (!canSee(target)) {
							getNavigation().startMovingTo(target, 1.0);
						}
						return;
					}
					getNavigation().startMovingTo(target, 1.0);
					if (attackCooldown <= 0 && isInAttackRange(target)) {
						// Down goes the shield, in goes the axe.
						stopUsingItem();
						shieldDown = 10;
						swingHand(Hand.MAIN_HAND);
						tryAttack(target);
						attackCooldown = 26;
						setAction(SWING);
					}
				}
			}
		}

		private void shoot(LivingEntity target) {
			ItemStack crossbow = getMainHandStack();
			PersistentProjectileEntity arrow = ProjectileUtil.createArrowProjectile(SonOfTheForestEntity.this, new ItemStack(Items.ARROW), 1.0f,
					crossbow.isOf(Items.CROSSBOW) ? crossbow : null);
			double dx = target.getX() - getX(), dz = target.getZ() - getZ();
			double dy = target.getBodyY(0.33) - arrow.getY();
			double flat = Math.sqrt(dx * dx + dz * dz);
			arrow.setVelocity(dx, dy + flat * 0.12, dz, 3.0f, 4.0f);
			arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
			getWorld().spawnEntity(arrow);
			crossbow.remove(DataComponentTypes.CHARGED_PROJECTILES);
			playSound(SoundEvents.ITEM_CROSSBOW_SHOOT, 1.0f, 0.8f);
		}
	}

	/** Phase 2: tell (shield up, line on the ground) → rush → hit or stun. */
	class RushGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private Vec3d direction, start;
		private int travelled;
		private boolean hit;

		RushGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = liveTarget();
			if (!shed || rushCooldown > 0 || target == null || !isOnGround() || (action() != IDLE && action() != SWING) || holdingCrossbow()) {
				return false;
			}
			double d = distanceTo(target);
			return d >= options().sonRushMinRange && d <= options().sonRushRange && canSee(target);
		}

		@Override
		public boolean shouldContinue() {
			return action() == RUSH_TELL || action() == RUSH || action() == STUNNED;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			setAction(RUSH_TELL);
			getNavigation().stop();
			this.hit = false;
			this.travelled = 0;
			playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.0f, 1.1f);
		}

		@Override
		public void tick() {
			LivingEntity target = liveTarget();
			ServerWorld world = (ServerWorld) getWorld();
			switch (action()) {
				case RUSH_TELL -> {
					getNavigation().stop();
					if (target != null) {
						getLookControl().lookAt(target, 60, 60);
						Vec3d to = target.getPos().subtract(getPos()).multiply(1, 0, 1);
						this.direction = to.lengthSquared() < 1.0e-6 ? getRotationVec(1).multiply(1, 0, 1).normalize() : to.normalize();
						bodyYaw = (float) (MathHelper.atan2(this.direction.z, this.direction.x) * MathHelper.DEGREES_PER_RADIAN) - 90;
						setYaw(bodyYaw);
					}
					// The pale line where it'll run.
					if (this.direction != null && actionAge % 3 == 0) {
						DustParticleEffect line = new DustParticleEffect(new Vector3f(0.9f, 0.85f, 0.7f), 1.0f);
						for (double s = 1; s <= options().sonRushDistance; s += 0.8) {
							Vec3d p = getPos().add(this.direction.multiply(s));
							world.spawnParticles(line, p.x, p.y + 0.1, p.z, 1, 0.05, 0, 0.05, 0);
						}
					}
					if (actionAge >= options().sonRushTellTicks) {
						if (this.direction == null) {
							setAction(IDLE);
							return;
						}
						this.start = getPos();
						setAction(RUSH);
						stopUsingItem();
						setCurrentHand(Hand.OFF_HAND);
						playSound(SoundEvents.ENTITY_RAVAGER_STEP, 1.5f, 0.6f);
					}
				}
				case RUSH -> {
					double speed = options().sonRushSpeed;
					setVelocity(this.direction.x * speed, getVelocity().y, this.direction.z * speed);
					velocityDirty = true;
					if (actionAge % 2 == 0) {
						world.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 0.1, getZ(), 2, 0.3, 0.05, 0.3, 0.01);
					}
					if (target != null && getBoundingBox().expand(0.35).intersects(target.getBoundingBox())) {
						this.connect(world, target);
						return;
					}
					boolean far = this.start != null && getPos().squaredDistanceTo(this.start) >= options().sonRushDistance * options().sonRushDistance;
					if ((horizontalCollision && actionAge > 2) || far || actionAge > 60) {
						this.miss(world);
					}
				}
				case STUNNED -> {
					getNavigation().stop();
					if (actionAge % 6 == 0) {
						world.spawnParticles(ParticleTypes.CRIT, getX(), getY() + getHeight() + 0.2, getZ(), 3, 0.3, 0.1, 0.3, 0.0);
					}
					if (actionAge >= (this.hit ? 16 : options().sonRushStunTicks)) {
						setAction(IDLE);
					}
				}
				default -> setAction(IDLE);
			}
		}

		private void connect(ServerWorld world, LivingEntity target) {
			this.hit = true;
			target.damage(world.getDamageSources().mobAttack(SonOfTheForestEntity.this), options().sonRushDamage);
			target.takeKnockback(options().sonRushKnockback, -this.direction.x, -this.direction.z);
			target.velocityModified = true;
			target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, options().sonRushSlowTicks, 1));
			world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ITEM_SHIELD_BLOCK, getSoundCategory(), 1.5f, 0.5f);
			world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, getSoundCategory(), 1.5f, 0.7f);
			Dash.halt(SonOfTheForestEntity.this);
			stopUsingItem();
			setAction(STUNNED);
		}

		private void miss(ServerWorld world) {
			Dash.halt(SonOfTheForestEntity.this);
			disableShield(options().sonRushMissShieldTicks);
			addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, options().sonRushStunTicks, 3, false, false));
			world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_RAVAGER_STUNNED, getSoundCategory(), 1.2f, 0.9f);
			setAction(STUNNED);
		}

		@Override
		public void stop() {
			rushCooldown = options().sonRushCooldownTicks + random.nextInt(40);
			if (action() == RUSH_TELL || action() == RUSH || action() == STUNNED) {
				setAction(IDLE);
			}
		}
	}
}
