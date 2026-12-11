package com.frostbound.wetcaves.mobs;

import com.frostbound.livingtrees.TreeSpawns;
import com.frostbound.wetcaves.WetCaves;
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
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Exalted Cryptid (proficiency 3): five times a zombie's health, golden boots with Protection IV. Its attack is the
 * <b>echo dash</b>: <i>tell</i> it splits into {@code exaltedEchoes} (3) {@link CryptidEchoEntity echoes}, all of
 * them standing round you an equal way apart (one on each side), crouched; <i>action</i> every one of them runs at you at
 * once, and partway through the real one swaps bodies with an echo; <i>recovery</i> it straightens up, and the echoes
 * fade a moment later. Disorienting on purpose. Echoes fall to one hit and strike for less.
 *
 * <p>At {@code exaltedAnchorHealth} (66%) it sends out an <b>anchor</b>: an echo that runs from you, sprint-jumping,
 * one hit to break. While the anchor lasts, echoes don't fade (they fight on) and each dash makes 5. Break the
 * anchor and every echo goes.
 */
public class ExaltedCryptidEntity extends TreeMobEntity {
	public static final int DASH_TELL = 1, DASH = 2, DASH_RECOVER = 3;
	private int dashCooldown = 40;
	private boolean anchorSent;
	/** The echoes it has out now (this world session; echoes find their way back by UUID). */
	final List<CryptidEchoEntity> echoes = new ArrayList<>();
	CryptidEchoEntity anchor;

	public ExaltedCryptidEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 100.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().exaltedSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6.0)
				.add(EntityAttributes.GENERIC_ARMOR, 4.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.3);
	}

	@Override
	public int tier() {
		return 3;
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		this.equipStack(EquipmentSlot.FEET, Gear.enchanted(this.getWorld(), Items.GOLDEN_BOOTS, Enchantments.PROTECTION, 4));
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new EchoDashGoal());
		this.goalSelector.add(3, new ArchaicCryptidEntity.StalkGoal(this));
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	public boolean anchorSent() {
		return this.anchorSent;
	}

	/** Whether its anchor is out and unbroken. */
	public boolean anchorStands() {
		return this.anchor != null && this.anchor.isAlive() && !this.anchor.isRemoved();
	}

	public List<CryptidEchoEntity> echoes() {
		this.echoes.removeIf(e -> !e.isAlive() || e.isRemoved());
		return List.copyOf(this.echoes);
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
		this.echoes.removeIf(e -> !e.isAlive() || e.isRemoved());
		if (!this.anchorSent && this.below(options().exaltedAnchorHealth) && this.isAlive() && TreeSpawns.landingOf(this) == null) {
			this.anchorSent = true;
			this.anchor = CryptidEchoEntity.spawn(world, this, this.getPos(), true);
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, this.getSoundCategory(), 1.6f, 0.5f);
			world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getBodyY(0.5), this.getZ(), 30, 0.4, 0.7, 0.4, 0.05);
		}
	}

	/** The anchor broke: every echo goes with it. */
	void anchorBroken(ServerWorld world) {
		this.anchor = null;
		for (CryptidEchoEntity echo : this.echoes()) {
			echo.fade(world);
		}
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_GLASS_BREAK, this.getSoundCategory(), 1.5f, 0.6f);
	}

	@Override
	public void onDeath(DamageSource source) {
		super.onDeath(source);
		if (this.getWorld() instanceof ServerWorld world) {
			for (CryptidEchoEntity echo : this.echoes()) {
				echo.fade(world);
			}
			if (this.anchor != null && this.anchor.isAlive()) {
				this.anchor.fade(world);
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_ENDERMAN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_ENDERMAN_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_ENDERMAN_DEATH;
	}

	@Override
	public float getSoundPitch() {
		return 0.5f + this.random.nextFloat() * 0.1f;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("AnchorSent", this.anchorSent);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.anchorSent = nbt.getBoolean("AnchorSent");
	}

	/** Where the bodies stand for a dash: {@code count} spots an equal way round the target. */
	static List<Vec3d> ring(ServerWorld world, LivingEntity target, int count, double radius, double start) {
		List<Vec3d> spots = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			double a = start + i * Math.PI * 2 / count;
			Vec3d p = target.getPos().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
			BlockPos base = BlockPos.ofFloored(p);
			Vec3d spot = null;
			for (int dy = 2; dy >= -3 && spot == null; dy--) {
				BlockPos q = base.up(dy);
				if (world.isSpaceEmpty(WetCaves.EXALTED_CRYPTID.getDimensions().getBoxAt(Vec3d.ofBottomCenter(q)))
						&& world.getBlockState(q.down()).isSolidBlock(world, q.down())) {
					spot = new Vec3d(p.x, q.getY(), p.z);
				}
			}
			spots.add(spot != null ? spot : target.getPos());
		}
		return spots;
	}

	class EchoDashGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private final List<CryptidEchoEntity> dashing = new ArrayList<>();
		private final List<Dash> dashes = new ArrayList<>();
		private Dash own;
		private boolean swapped;

		EchoDashGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			LivingEntity target = liveTarget();
			if (dashCooldown > 0 || target == null || !isOnGround() || action() != IDLE || TreeSpawns.landingOf(ExaltedCryptidEntity.this) != null) {
				return false;
			}
			double d = distanceTo(target);
			return d <= options().exaltedDashRange && canSee(target);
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
			ServerWorld world = (ServerWorld) getWorld();
			LivingEntity target = liveTarget();
			setAction(DASH_TELL);
			getNavigation().stop();
			this.dashing.clear();
			this.dashes.clear();
			this.own = null;
			this.swapped = false;
			int count = anchorStands() ? options().exaltedAnchoredEchoes : options().exaltedEchoes;
			List<Vec3d> spots = ring(world, target, count + 1, options().exaltedDashRadius, random.nextDouble() * Math.PI * 2);
			int mine = random.nextInt(spots.size());
			world.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getBodyY(0.5), getZ(), 10, 0.3, 0.6, 0.3, 0.02);
			Vec3d me = spots.get(mine);
			requestTeleport(me.x, me.y, me.z);
			for (int i = 0; i < spots.size(); i++) {
				if (i != mine) {
					CryptidEchoEntity echo = CryptidEchoEntity.spawn(world, ExaltedCryptidEntity.this, spots.get(i), false);
					echo.setAction(DASH_TELL);
					this.dashing.add(echo);
				}
			}
			// Too many lingering (the anchor keeps them): the oldest go.
			List<CryptidEchoEntity> all = echoes();
			int cap = options().exaltedMaxEchoes;
			for (int i = 0; i < all.size() - cap; i++) {
				if (!this.dashing.contains(all.get(i))) {
					all.get(i).fade(world);
				}
			}
			playSound(SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.5f, 0.7f);
		}

		@Override
		public void tick() {
			ServerWorld world = (ServerWorld) getWorld();
			LivingEntity target = liveTarget();
			switch (action()) {
				case DASH_TELL -> {
					if (target != null) {
						getLookControl().lookAt(target, 90, 90);
						for (CryptidEchoEntity echo : this.dashing) {
							echo.getLookControl().lookAt(target, 90, 90);
							echo.getNavigation().stop();
						}
					}
					if (actionAge >= options().exaltedDashTellTicks) {
						if (target == null) {
							setAction(IDLE);
							return;
						}
						this.own = Dash.through(ExaltedCryptidEntity.this, target, options().exaltedDashSpeed, 3.0);
						for (CryptidEchoEntity echo : this.dashing) {
							this.dashes.add(Dash.through(echo, target, options().exaltedDashSpeed, 3.0));
							echo.setAction(DASH);
						}
						setAction(DASH);
						playSound(SoundEvents.ENTITY_BREEZE_WHIRL, 1.4f, 0.5f);
					}
				}
				case DASH -> {
					// Partway through: the real body trades places with one of its echoes.
					if (!this.swapped && actionAge == options().exaltedSwapTick && !this.dashing.isEmpty()) {
						this.swapped = true;
						int pick = random.nextInt(this.dashing.size());
						CryptidEchoEntity echo = this.dashing.get(pick);
						if (echo.isAlive()) {
							Vec3d mine = getPos(), theirs = echo.getPos();
							refreshPositionAfterTeleport(theirs);
							echo.refreshPositionAfterTeleport(mine);
							Dash swap = this.own;
							this.own = this.dashes.get(pick);
							this.dashes.set(pick, swap);
							world.spawnParticles(ParticleTypes.REVERSE_PORTAL, theirs.x, theirs.y + 1, theirs.z, 10, 0.2, 0.5, 0.2, 0.05);
						}
					}
					boolean going = this.own.tick(ExaltedCryptidEntity.this, target, hit -> tryAttack(hit));
					for (int i = 0; i < this.dashing.size(); i++) {
						CryptidEchoEntity echo = this.dashing.get(i);
						if (echo.isAlive() && !this.dashes.get(i).finished()) {
							Dash d = this.dashes.get(i);
							going |= d.tick(echo, target, hit -> echo.tryAttack(hit));
						}
					}
					if (!going) {
						Dash.halt(ExaltedCryptidEntity.this);
						for (CryptidEchoEntity echo : this.dashing) {
							Dash.halt(echo);
							echo.dashDone(anchorStands());
						}
						setAction(DASH_RECOVER);
					}
				}
				case DASH_RECOVER -> {
					if (actionAge >= options().exaltedDashRecoveryTicks) {
						setAction(IDLE);
					}
				}
				default -> setAction(IDLE);
			}
		}

		@Override
		public void stop() {
			dashCooldown = options().exaltedDashCooldownTicks + random.nextInt(20);
			for (CryptidEchoEntity echo : this.dashing) {
				if (echo.isAlive() && echo.action() != IDLE) {
					echo.dashDone(anchorStands());
				}
			}
			if (action() != IDLE) {
				setAction(IDLE);
			}
		}
	}
}
