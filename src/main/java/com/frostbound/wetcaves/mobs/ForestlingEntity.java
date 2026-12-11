package com.frostbound.wetcaves.mobs;

import net.minecraft.entity.EntityType;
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
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.EnumSet;

/**
 * Forestling (proficiency 0): a little leafy sprite that fights like a lesser breeze. It keeps its distance in long
 * hops (<i>tell</i>: it crouches; <i>action</i>: the leap, sideways round you as often as away) and spits slow
 * {@link EntrapSeedEntity seed pods} that give Entrapment (<i>tell</i>: it puffs up, leaves swirling; <i>action</i>:
 * the pod; <i>recovery</i>: it shakes itself out). It takes no fall damage.
 */
public class ForestlingEntity extends TreeMobEntity {
	public static final int HOP_TELL = 1, HOP = 2, SPIT_TELL = 3, SPIT = 4;
	private int hopCooldown = 20, spitCooldown = 30;

	public ForestlingEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().forestlingSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 2.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
				.add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 64.0);
	}

	@Override
	public int tier() {
		return 0;
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new SpitGoal());
		this.goalSelector.add(2, new HopGoal());
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 10.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.getWorld().isClient) {
			if (this.hopCooldown > 0) {
				this.hopCooldown--;
			}
			if (this.spitCooldown > 0) {
				this.spitCooldown--;
			}
		} else if (this.age % 10 == 0 && this.random.nextInt(3) == 0) {
			this.getWorld().addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, this.getParticleX(0.4), this.getBodyY(0.7), this.getParticleZ(0.4), 0, 0, 0);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.BLOCK_AZALEA_LEAVES_HIT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.BLOCK_AZALEA_LEAVES_BREAK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.BLOCK_BIG_DRIPLEAF_BREAK;
	}

	/** Where to hop: round the target, staying {@code forestlingKeepAway} off, a long leap at a time. */
	Vec3d hopVelocity(LivingEntity target) {
		Vec3d away = this.getPos().subtract(target.getPos()).multiply(1, 0, 1);
		double distance = away.length();
		Vec3d dir = distance < 1.0e-3 ? new Vec3d(1, 0, 0) : away.multiply(1 / distance);
		Vec3d side = new Vec3d(-dir.z, 0, dir.x).multiply(this.random.nextBoolean() ? 1 : -1);
		double keep = options().forestlingKeepAway;
		// Too close: away and to the side. Too far: in and to the side. Else round.
		Vec3d heading = distance < keep - 2 ? dir.add(side.multiply(0.6)) : distance > keep + 4 ? dir.multiply(-1).add(side.multiply(0.6)) : side;
		heading = heading.normalize().multiply(options().forestlingHopSpeed);
		return new Vec3d(heading.x, options().forestlingHopLift, heading.z);
	}

	class HopGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private int ticks;

		HopGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return hopCooldown <= 0 && isOnGround() && liveTarget() != null && action() == IDLE;
		}

		@Override
		public boolean shouldContinue() {
			return this.ticks < 8 + 4 || !isOnGround();
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			this.ticks = 0;
			setAction(HOP_TELL);
			getNavigation().stop();
		}

		@Override
		public void tick() {
			this.ticks++;
			LivingEntity target = liveTarget();
			if (target != null) {
				getLookControl().lookAt(target, 30, 30);
			}
			if (this.ticks == 8) {
				setAction(HOP);
				setVelocity(target != null ? hopVelocity(target) : new Vec3d(0, options().forestlingHopLift, 0));
				velocityDirty = true;
				playSound(SoundEvents.ENTITY_BREEZE_JUMP, 0.8f, 1.5f);
				((ServerWorld) getWorld()).spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.getDefaultState()),
						getX(), getY(), getZ(), 10, 0.3, 0.05, 0.3, 0.05);
			}
			if (this.ticks > 8 && getVelocity().y > -0.1) {
				// Face where it's flying.
				Vec3d v = getVelocity();
				if (v.horizontalLengthSquared() > 1.0e-3) {
					setYaw((float) (MathHelper.atan2(v.z, v.x) * MathHelper.DEGREES_PER_RADIAN) - 90);
					bodyYaw = getYaw();
				}
			}
		}

		@Override
		public void stop() {
			setAction(IDLE);
			hopCooldown = options().forestlingHopCooldownTicks + random.nextInt(20);
		}
	}

	class SpitGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private int ticks;

		SpitGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = liveTarget();
			return spitCooldown <= 0 && isOnGround() && target != null && squaredDistanceTo(target) < 18 * 18 && canSee(target) && action() == IDLE;
		}

		@Override
		public boolean shouldContinue() {
			return this.ticks < options().forestlingSpitTellTicks + 12;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			this.ticks = 0;
			setAction(SPIT_TELL);
			getNavigation().stop();
			playSound(SoundEvents.BLOCK_AZALEA_LEAVES_PLACE, 1.0f, 0.6f);
		}

		@Override
		public void tick() {
			this.ticks++;
			LivingEntity target = liveTarget();
			if (target != null) {
				getLookControl().lookAt(target, 60, 60);
			}
			ServerWorld world = (ServerWorld) getWorld();
			int tell = options().forestlingSpitTellTicks;
			if (this.ticks < tell && this.ticks % 3 == 0) {
				world.spawnParticles(ParticleTypes.COMPOSTER, getX(), getBodyY(0.6), getZ(), 3, 0.35, 0.3, 0.35, 0.02);
			}
			if (this.ticks == tell && target != null) {
				setAction(SPIT);
				EntrapSeedEntity seed = new EntrapSeedEntity(world, ForestlingEntity.this);
				Vec3d from = new Vec3d(getX(), getEyeY() - 0.1, getZ());
				Vec3d aim = target.getEyePos().add(0, -0.3, 0).subtract(from).normalize().multiply(options().forestlingSeedSpeed);
				seed.setPosition(from.add(aim.normalize().multiply(0.4)));
				seed.setVelocity(aim);
				world.spawnEntity(seed);
				playSound(SoundEvents.ENTITY_LLAMA_SPIT, 1.0f, 1.3f);
			}
		}

		@Override
		public void stop() {
			setAction(IDLE);
			spitCooldown = options().forestlingSpitCooldownTicks + random.nextInt(20);
		}
	}
}
