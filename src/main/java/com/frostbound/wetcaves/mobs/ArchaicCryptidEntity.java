package com.frostbound.wetcaves.mobs;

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
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.EnumSet;

/**
 * Archaic Cryptid (proficiency 1): two and a half times a zombie's health, iron boots, long arms. It doesn't swing:
 * it <b>dashes</b>. <i>Tell</i>: it drops into a crouch, eyes flaring ({@code cryptidDashTellTicks}); <i>action</i>: it
 * runs straight through you, striking as it passes, and if it hit, it's invisible for a second; <i>recovery</i>: it
 * skids to a stop and straightens up.
 *
 * <p>At half health it goes <b>invisible for good</b> (its iron boots still show) and starts its <b>ambush</b>: a
 * shimmer over your head (<i>tell</i>), then it's there, hanging in the air drawing a bow; if it isn't hit in that
 * moment it looses an arrow of entrapment down at you. Hit it while it hangs and it takes {@code cryptidAirborneDamage}
 * (1.2×) and drops without shooting.
 */
public class ArchaicCryptidEntity extends TreeMobEntity {
	public static final int DASH_TELL = 1, DASH = 2, DASH_RECOVER = 3, AMBUSH_TELL = 4, HANG = 5, FALL = 6;
	private int dashCooldown = 30, ambushCooldown = 60;
	private boolean veiled;

	public ArchaicCryptidEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 50.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().cryptidSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 35.0);
	}

	@Override
	public int tier() {
		return 1;
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		this.equipStack(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new AmbushGoal());
		this.goalSelector.add(2, new DashGoal());
		this.goalSelector.add(3, new StalkGoal(this));
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	public boolean isVeiled() {
		return this.veiled;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.action() == HANG && !unstoppable(source) && source.getAttacker() != null) {
			amount *= options().cryptidAirborneDamage;
			// Knocked out of the air: no shot.
			this.setAction(FALL);
			this.setNoGravity(false);
			this.playSound(SoundEvents.ENTITY_PHANTOM_HURT, 1.0f, 0.6f);
		}
		return super.damage(source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return;
		}
		if (this.dashCooldown > 0) {
			this.dashCooldown--;
		}
		if (this.ambushCooldown > 0) {
			this.ambushCooldown--;
		}
		if (!this.veiled && this.below(0.5f) && this.isAlive()) {
			this.veiled = true;
			world.spawnParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getBodyY(0.5), this.getZ(), 30, 0.3, 0.6, 0.3, 0.02);
			this.playSound(SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.4f, 0.6f);
		}
		if (this.veiled) {
			StatusEffectInstance invisible = this.getStatusEffect(StatusEffects.INVISIBILITY);
			if (invisible == null || !invisible.isInfinite()) {
				this.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, StatusEffectInstance.INFINITE, 0, false, false));
			}
			// A faint shimmer where it stands, now and then.
			if (this.age % 12 == 0) {
				world.spawnParticles(new DustParticleEffect(new Vector3f(0.55f, 0.75f, 0.6f), 0.6f), this.getX(), this.getBodyY(0.5), this.getZ(),
						2, 0.25, 0.5, 0.25, 0);
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_ENDERMAN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_ZOMBIE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_ZOMBIE_DEATH;
	}

	@Override
	public float getSoundPitch() {
		return 0.55f + this.random.nextFloat() * 0.1f;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("Veiled", this.veiled);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.veiled = nbt.getBoolean("Veiled");
		this.setNoGravity(false);
	}

	/** Gets within dashing range, then waits for the dash. */
	static class StalkGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private final TreeMobEntity mob;

		StalkGoal(TreeMobEntity mob) {
			this.mob = mob;
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			return this.mob.liveTarget() != null && this.mob.action() == IDLE;
		}

		@Override
		public void tick() {
			LivingEntity target = this.mob.liveTarget();
			if (target == null) {
				return;
			}
			this.mob.getLookControl().lookAt(target, 30, 30);
			double d = this.mob.distanceTo(target);
			if (d > 6 || !this.mob.canSee(target)) {
				this.mob.getNavigation().startMovingTo(target, 1.0);
			} else if (d < 3) {
				// Too close to run at: back off a few steps.
				Vec3d away = this.mob.getPos().subtract(target.getPos()).normalize().multiply(4).add(this.mob.getPos());
				this.mob.getNavigation().startMovingTo(away.x, away.y, away.z, 1.1);
			} else {
				this.mob.getNavigation().stop();
			}
		}
	}

	class DashGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private int ticks;
		private Dash dash;

		DashGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = liveTarget();
			if (dashCooldown > 0 || target == null || !isOnGround() || action() != IDLE) {
				return false;
			}
			double d = distanceTo(target);
			return d >= 2.5 && d <= options().cryptidDashRange && canSee(target);
		}

		@Override
		public boolean shouldContinue() {
			return action() != IDLE;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			this.ticks = 0;
			this.dash = null;
			setAction(DASH_TELL);
			getNavigation().stop();
			playSound(SoundEvents.ENTITY_WARDEN_SNIFF, 1.0f, 1.6f);
		}

		@Override
		public void tick() {
			this.ticks++;
			LivingEntity target = liveTarget();
			ServerWorld world = (ServerWorld) getWorld();
			switch (action()) {
				case DASH_TELL -> {
					if (target != null) {
						getLookControl().lookAt(target, 60, 60);
					}
					if (this.ticks % 3 == 0) {
						world.spawnParticles(ParticleTypes.SMOKE, getX(), getY() + 0.2, getZ(), 3, 0.3, 0.05, 0.3, 0.01);
					}
					if (this.ticks >= options().cryptidDashTellTicks) {
						if (target == null) {
							setAction(IDLE);
							return;
						}
						this.dash = Dash.through(ArchaicCryptidEntity.this, target, options().cryptidDashSpeed, 3.0);
						setAction(DASH);
						playSound(SoundEvents.ENTITY_BREEZE_WHIRL, 1.0f, 0.7f);
					}
				}
				case DASH -> {
					boolean going = this.dash.tick(ArchaicCryptidEntity.this, target, hit -> {
						boolean landed = tryAttack(hit);
						if (landed) {
							addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, options().cryptidHitInvisibleTicks, 0, false, false));
						}
						return landed;
					});
					if (!going) {
						Dash.halt(ArchaicCryptidEntity.this);
						setAction(DASH_RECOVER);
					}
				}
				case DASH_RECOVER -> {
					if (actionAge >= options().cryptidDashRecoveryTicks) {
						setAction(IDLE);
					}
				}
				default -> setAction(IDLE);
			}
		}

		@Override
		public void stop() {
			dashCooldown = options().cryptidDashCooldownTicks + random.nextInt(20);
			if (action() != IDLE && action() != HANG && action() != AMBUSH_TELL) {
				setAction(IDLE);
			}
		}
	}

	class AmbushGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private Vec3d spot;

		AmbushGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = liveTarget();
			return veiled && ambushCooldown <= 0 && target != null && isOnGround() && action() == IDLE && distanceTo(target) < 20;
		}

		@Override
		public boolean shouldContinue() {
			return action() != IDLE;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			setAction(AMBUSH_TELL);
			getNavigation().stop();
			LivingEntity target = liveTarget();
			this.spot = overhead(target);
			playSound(SoundEvents.ENTITY_ILLUSIONER_PREPARE_BLINDNESS, 1.2f, 1.4f);
		}

		/** Where it'll appear: {@code cryptidAmbushHeight} over the target, lower if a roof's in the way. */
		Vec3d overhead(LivingEntity target) {
			ServerWorld world = (ServerWorld) getWorld();
			int up = (int) options().cryptidAmbushHeight;
			BlockPos feet = target.getBlockPos();
			int clear = 0;
			for (int dy = 1; dy <= up + 2; dy++) {
				if (!world.getBlockState(feet.up(dy)).getCollisionShape(world, feet.up(dy)).isEmpty()) {
					break;
				}
				clear = dy;
			}
			double height = Math.max(2.5, Math.min(up, clear - 2.0));
			return target.getPos().add(0, height, 0);
		}

		@Override
		public void tick() {
			ServerWorld world = (ServerWorld) getWorld();
			LivingEntity target = liveTarget();
			switch (action()) {
				case AMBUSH_TELL -> {
					if (target != null && actionAge % 2 == 0) {
						this.spot = overhead(target);
						world.spawnParticles(new DustParticleEffect(new Vector3f(0.5f, 0.85f, 0.6f), 1.0f), this.spot.x, this.spot.y + 1.0,
								this.spot.z, 4, 0.3, 0.5, 0.3, 0);
					}
					if (actionAge >= options().cryptidAmbushTellTicks) {
						if (target == null) {
							setAction(IDLE);
							return;
						}
						world.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getBodyY(0.5), getZ(), 12, 0.3, 0.6, 0.3, 0.02);
						requestTeleport(this.spot.x, this.spot.y, this.spot.z);
						setNoGravity(true);
						setVelocity(Vec3d.ZERO);
						equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
						setAction(HANG);
						playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.7f);
					}
				}
				case HANG -> {
					setVelocity(Vec3d.ZERO);
					if (target != null) {
						getLookControl().lookAt(target, 90, 90);
						lookAtEntity(target, 90, 90);
					}
					if (actionAge >= options().cryptidHangTicks) {
						if (target != null) {
							EntrapArrowEntity arrow = new EntrapArrowEntity(world, ArchaicCryptidEntity.this);
							Vec3d aim = target.getPos().add(0, target.getHeight() * 0.4, 0).subtract(arrow.getPos());
							arrow.setVelocity(aim.x, aim.y, aim.z, 1.8f, 2.0f);
							world.spawnEntity(arrow);
							playSound(SoundEvents.ENTITY_SKELETON_SHOOT, 1.0f, 0.7f);
						}
						setNoGravity(false);
						setAction(FALL);
					}
				}
				case FALL -> {
					setNoGravity(false);
					if (isOnGround() && actionAge > 4) {
						equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
						if (actionAge > 4 + options().cryptidAmbushRecoveryTicks) {
							setAction(IDLE);
						}
					} else if (actionAge > 100) {
						setAction(IDLE);
					}
				}
				default -> setAction(IDLE);
			}
		}

		@Override
		public void stop() {
			setNoGravity(false);
			equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			ambushCooldown = options().cryptidAmbushCooldownTicks + random.nextInt(40);
		}
	}
}
