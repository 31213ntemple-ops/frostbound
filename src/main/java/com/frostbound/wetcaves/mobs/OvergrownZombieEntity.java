package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;

/**
 * Overgrown Zombie (proficiency 0): twice a zombie's health, moss and vines grown through it. At half health it
 * throws an <b>Ancient Glyph</b> ({@link ThrownGlyphEntity}): <i>tell</i> it rears back with the glyph glowing in its
 * hand ({@code glyphTellTicks}), <i>action</i> the glyph arcs a few blocks off to the side of you and sets into the
 * ground as a block, <i>recovery</i> it stands a moment. Until that block is mined (pickaxe), nothing hurts the
 * zombie: hits clang off, and a thread of light runs from it to the glyph so you can see what to break.
 */
public class OvergrownZombieEntity extends TreeMobEntity {
	public static final int THROW_TELL = 1, THROW = 2;
	private boolean thrown;
	/** Warded while the glyph flies or stands; where it stands once set (null while it flies). */
	private boolean warded;
	private @Nullable BlockPos glyph;
	private int wardFlightTicks;

	public OvergrownZombieEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().zombieSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0)
				.add(EntityAttributes.GENERIC_ARMOR, 2.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 35.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.15);
	}

	@Override
	public int tier() {
		return 0;
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new ThrowGlyphGoal());
		this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	public boolean isWarded() {
		return this.warded;
	}

	public @Nullable BlockPos glyph() {
		return this.glyph;
	}

	/** Thrown glyph landed: it stands here now. */
	void glyphSet(BlockPos pos) {
		this.glyph = pos.toImmutable();
		this.warded = true;
	}

	/** The thrown glyph found nowhere to set: the ward fails. */
	void glyphLost() {
		this.warded = false;
		this.glyph = null;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.warded && !unstoppable(source)) {
			if (source.getAttacker() instanceof PlayerEntity player && !this.getWorld().isClient) {
				player.sendMessage(net.minecraft.text.Text.translatable("frostbound.wet_caves.glyph_ward")
						.formatted(net.minecraft.util.Formatting.DARK_AQUA), true);
			}
			return this.ward(source);
		}
		return super.damage(source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.getWorld() instanceof ServerWorld world) || !this.warded) {
			return;
		}
		if (this.glyph == null) {
			// Still in the air: if it never lands (fell out of the world), the ward lapses.
			if (++this.wardFlightTicks > 200) {
				this.glyphLost();
			}
			return;
		}
		if (!world.getBlockState(this.glyph).isOf(WetCaves.ANCIENT_GLYPH)) {
			this.warded = false;
			world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(),
					this.getSoundCategory(), 1.0f, 1.4f);
			world.spawnParticles(ParticleTypes.GLOW, this.getX(), this.getBodyY(0.5), this.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
			return;
		}
		// The thread of light from the zombie to its glyph.
		if (this.age % 3 == 0) {
			Vec3d from = this.getPos().add(0, this.getHeight() * 0.6, 0), to = Vec3d.ofCenter(this.glyph);
			double length = from.distanceTo(to);
			DustParticleEffect dust = new DustParticleEffect(new Vector3f(0.35f, 0.95f, 0.8f), 0.8f);
			for (double d = 0; d < length; d += 0.6) {
				Vec3d p = from.lerp(to, d / length);
				world.spawnParticles(dust, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_ZOMBIE_AMBIENT;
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
		return 0.75f + this.random.nextFloat() * 0.1f;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("GlyphThrown", this.thrown);
		nbt.putBoolean("Warded", this.warded);
		if (this.glyph != null) {
			nbt.put("Glyph", NbtHelper.fromBlockPos(this.glyph));
		}
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.thrown = nbt.getBoolean("GlyphThrown");
		this.warded = nbt.getBoolean("Warded");
		this.glyph = NbtHelper.toBlockPos(nbt, "Glyph").orElse(null);
		if (this.warded && this.glyph == null) {
			this.warded = false;
		}
	}

	/** Where the glyph should land: a few blocks off to one side of the line between zombie and target. */
	Vec3d glyphLanding(LivingEntity target) {
		Vec3d toTarget = target.getPos().subtract(this.getPos()).multiply(1, 0, 1);
		if (toTarget.lengthSquared() < 1.0e-4) {
			toTarget = new Vec3d(1, 0, 0);
		}
		Vec3d dir = toTarget.normalize();
		Vec3d side = new Vec3d(-dir.z, 0, dir.x).multiply(this.random.nextBoolean() ? 1 : -1);
		double out = options().glyphThrowDistance;
		return this.getPos().add(side.multiply(out)).add(dir.multiply(-1.5));
	}

	/** Tell → throw → recovery, once, at half health. */
	class ThrowGlyphGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private int ticks;

		ThrowGlyphGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return !thrown && below(0.5f) && liveTarget() != null && isOnGround();
		}

		@Override
		public boolean shouldContinue() {
			return this.ticks < options().glyphTellTicks + options().glyphRecoveryTicks;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			thrown = true;
			this.ticks = 0;
			setAction(THROW_TELL);
			getNavigation().stop();
			playSound(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 0.6f);
			// Warded from the moment it rears back: no free damage during the tell.
			warded = true;
			wardFlightTicks = 0;
		}

		@Override
		public void tick() {
			this.ticks++;
			LivingEntity target = liveTarget();
			if (target != null) {
				getLookControl().lookAt(target, 30, 30);
			}
			ServerWorld world = (ServerWorld) getWorld();
			int tell = options().glyphTellTicks;
			if (this.ticks < tell && this.ticks % 2 == 0) {
				// The glyph glowing in its raised hand.
				float yaw = bodyYaw * MathHelper.RADIANS_PER_DEGREE;
				double hx = getX() - Math.cos(yaw) * 0.45, hz = getZ() - Math.sin(yaw) * 0.45;
				world.spawnParticles(ParticleTypes.GLOW, hx, getY() + 2.3, hz, 2, 0.1, 0.1, 0.1, 0.01);
			}
			if (this.ticks == tell) {
				setAction(THROW);
				Vec3d landing = glyphLanding(target != null ? target : OvergrownZombieEntity.this);
				ThrownGlyphEntity glyphEntity = new ThrownGlyphEntity(world, OvergrownZombieEntity.this, landing);
				world.spawnEntity(glyphEntity);
				playSound(SoundEvents.ENTITY_SNOWBALL_THROW, 1.0f, 0.5f);
				swingHand(net.minecraft.util.Hand.MAIN_HAND);
			}
		}

		@Override
		public void stop() {
			setAction(IDLE);
		}
	}
}
