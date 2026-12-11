package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.UUID;

/**
 * An echo of an {@link ExaltedCryptidEntity}: looks just like it, falls to one hit, strikes for less, drops nothing.
 * Dash echoes fade {@code exaltedEchoLingerTicks} after their dash, unless the cryptid's anchor stands, when they stay
 * and fight. The <b>anchor</b> ({@link #isAnchor}) runs from players, sprint-jumping, trailing soul fire; breaking it
 * breaks every echo. An echo whose cryptid is gone fades.
 */
public class CryptidEchoEntity extends TreeMobEntity {
	private @Nullable UUID master;
	private static final net.minecraft.entity.data.TrackedData<Boolean> ANCHOR = net.minecraft.entity.data.DataTracker.registerData(
			CryptidEchoEntity.class, net.minecraft.entity.data.TrackedDataHandlerRegistry.BOOLEAN);
	private boolean anchor;
	/** World time it fades at (0 = it stays). */
	private long fadeAt;

	public CryptidEchoEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
		this.experiencePoints = 0;
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 1.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().exaltedSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40.0);
	}

	/** Spawns an echo of {@code master} at {@code at}: a dash echo, or the anchor. */
	public static CryptidEchoEntity spawn(ServerWorld world, ExaltedCryptidEntity master, Vec3d at, boolean anchor) {
		CryptidEchoEntity echo = new CryptidEchoEntity(WetCaves.CRYPTID_ECHO, world);
		echo.master = master.getUuid();
		echo.anchor = anchor;
		echo.dataTracker.set(ANCHOR, anchor);
		echo.refreshPositionAndAngles(at.x, at.y, at.z, master.getYaw(), 0);
		echo.headYaw = master.headYaw;
		echo.bodyYaw = master.bodyYaw;
		echo.equipStack(EquipmentSlot.FEET, Gear.enchanted(world, Items.GOLDEN_BOOTS, Enchantments.PROTECTION, 4));
		echo.setTarget(master.getTarget());
		echo.setPersistent();
		if (master.hasStatusEffect(StatusEffects.GLOWING)) {
			echo.addStatusEffect(new StatusEffectInstance(master.getStatusEffect(StatusEffects.GLOWING)));
		}
		world.spawnEntity(echo);
		net.minecraft.scoreboard.Team team = world.getScoreboard().getScoreHolderTeam(master.getNameForScoreboard());
		if (team != null) {
			world.getScoreboard().addScoreHolderToTeam(echo.getNameForScoreboard(), team);
		}
		world.spawnParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 8, 0.25, 0.5, 0.25, 0.02);
		master.echoes.add(echo);
		return echo;
	}

	@Override
	public int tier() {
		return 3;
	}

	public boolean isAnchor() {
		return this.getWorld().isClient ? this.dataTracker.get(ANCHOR) : this.anchor;
	}

	@Override
	protected void initDataTracker(net.minecraft.entity.data.DataTracker.Builder builder) {
		super.initDataTracker(builder);
		builder.add(ANCHOR, false);
	}

	public @Nullable ExaltedCryptidEntity master() {
		return this.master != null && this.getWorld() instanceof ServerWorld world && world.getEntity(this.master) instanceof ExaltedCryptidEntity m
				? m : null;
	}

	/** Its dash is over: fade soon, or stay and fight while the anchor stands. */
	void dashDone(boolean anchored) {
		this.setAction(IDLE);
		this.fadeAt = anchored ? 0 : this.getWorld().getTime() + WetCaves.options().exaltedEchoLingerTicks;
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new RunGoal());
		this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false) {
			@Override
			public boolean canStart() {
				return !anchor && action() == IDLE && super.canStart();
			}

			@Override
			public boolean shouldContinue() {
				return !anchor && action() == IDLE && super.shouldContinue();
			}
		});
		this.targetSelector.add(1, new ActiveTargetGoal<>(this, PlayerEntity.class, false));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.getWorld() instanceof ServerWorld world)) {
			return;
		}
		ExaltedCryptidEntity master = this.master();
		if (this.age > 5 && (master == null || !master.isAlive())) {
			this.fade(world);
			return;
		}
		if (master != null && !master.echoes.contains(this) && !this.anchor) {
			master.echoes.add(this);
		}
		if (master != null && this.anchor && master.anchor == null) {
			master.anchor = this;
		}
		if (this.fadeAt > 0 && world.getTime() >= this.fadeAt && !(master != null && master.anchorStands())) {
			this.fade(world);
			return;
		}
		if (this.anchor && this.age % 3 == 0) {
			world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.2, this.getZ(), 1, 0.15, 0.05, 0.15, 0.0);
		}
	}

	@Override
	public void onDeath(DamageSource source) {
		super.onDeath(source);
		if (this.anchor && this.getWorld() instanceof ServerWorld world) {
			ExaltedCryptidEntity master = this.master();
			if (master != null) {
				master.anchorBroken(world);
			}
		}
	}

	/** Gone in a puff, no drops. */
	public void fade(ServerWorld world) {
		if (this.isRemoved()) {
			return;
		}
		world.spawnParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getBodyY(0.5), this.getZ(), 8, 0.25, 0.5, 0.25, 0.02);
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, this.getSoundCategory(), 0.6f, 1.4f);
		this.discard();
	}

	@Override
	protected void dropLoot(DamageSource damageSource, boolean causedByPlayer) {}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.BLOCK_GLASS_BREAK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		if (this.master != null) {
			nbt.putUuid("Master", this.master);
		}
		nbt.putBoolean("Anchor", this.anchor);
		nbt.putLong("FadeAt", this.fadeAt);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.master = nbt.containsUuid("Master") ? nbt.getUuid("Master") : null;
		this.anchor = nbt.getBoolean("Anchor");
		this.dataTracker.set(ANCHOR, this.anchor);
		this.fadeAt = nbt.getLong("FadeAt");
	}

	/** The anchor runs from the nearest player, sprinting, jumping as it goes. */
	class RunGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		RunGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.JUMP, Control.LOOK));
		}

		@Override
		public boolean canStart() {
			return anchor;
		}

		@Override
		public void tick() {
			PlayerEntity player = getWorld().getClosestPlayer(CryptidEchoEntity.this, 32);
			if (player == null || player.isCreative() || player.isSpectator()) {
				getNavigation().stop();
				return;
			}
			Vec3d away = getPos().subtract(player.getPos()).multiply(1, 0, 1);
			if (away.lengthSquared() < 1.0e-4) {
				away = new Vec3d(1, 0, 0);
			}
			if (getNavigation().isIdle() || age % 20 == 0) {
				Vec3d goal = net.minecraft.entity.ai.NoPenaltyTargeting.findFrom(CryptidEchoEntity.this, 16, 7, player.getPos());
				if (goal == null) {
					goal = getPos().add(away.normalize().multiply(10));
				}
				getNavigation().startMovingTo(goal.x, goal.y, goal.z, WetCaves.options().exaltedAnchorSpeed);
			}
			setSprinting(true);
			// The sprint jump: a hop with a shove forward every so often.
			if (isOnGround() && age % 9 == 0 && getVelocity().horizontalLengthSquared() > 0.005) {
				Vec3d v = getVelocity();
				Vec3d forward = new Vec3d(v.x, 0, v.z).normalize().multiply(0.35);
				setVelocity(v.x + forward.x, 0.42, v.z + forward.z);
				velocityDirty = true;
			}
		}

		@Override
		public void stop() {
			setSprinting(false);
		}
	}
}
