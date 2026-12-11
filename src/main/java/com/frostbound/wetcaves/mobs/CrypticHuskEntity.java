package com.frostbound.wetcaves.mobs;

import com.frostbound.livingtrees.TreeSpawns;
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
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Cryptic Husk (proficiency 1): two and a half times a zombie's health. At half health it <b>splits</b>:
 * <i>tell</i> it shudders and blurs, soul light peeling off it ({@code huskSplitTellTicks}); <i>action</i> there are
 * three of it, standing round where it stood, in an order you can't follow. Two are <b>visions</b> (the same mob, the
 * same health, the same look): killing one drops nothing. Kill the real one and the visions die with it.
 * Drops 1-2 ancient fragments and, 5% of the time, a Duplex Crystal.
 */
public class CrypticHuskEntity extends TreeMobEntity {
	public static final int SPLIT_TELL = 1, SPLIT = 2;
	private boolean split;
	private boolean vision;
	private @Nullable UUID master;
	private final List<UUID> visions = new ArrayList<>();

	public CrypticHuskEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 50.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().huskSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
				.add(EntityAttributes.GENERIC_ARMOR, 3.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 35.0);
	}

	@Override
	public int tier() {
		return 1;
	}

	public boolean isVision() {
		return this.vision;
	}

	public List<UUID> visions() {
		return Collections.unmodifiableList(this.visions);
	}

	public boolean hasSplit() {
		return this.split;
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new SplitGoal());
		this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.vision && this.getWorld() instanceof ServerWorld world && this.age % 20 == 0) {
			// A vision whose husk is gone goes with it.
			if (this.master == null || !(world.getEntity(this.master) instanceof CrypticHuskEntity real) || !real.isAlive()) {
				this.vanish(world);
			}
		}
	}

	@Override
	public void onDeath(DamageSource source) {
		super.onDeath(source);
		if (!this.vision && this.getWorld() instanceof ServerWorld world) {
			for (UUID id : this.visions) {
				if (world.getEntity(id) instanceof CrypticHuskEntity v && v.isAlive()) {
					v.vanish(world);
				}
			}
		}
	}

	/** A vision fading out (its husk died): it falls with no drops. */
	void vanish(ServerWorld world) {
		world.spawnParticles(ParticleTypes.SOUL, this.getX(), this.getBodyY(0.5), this.getZ(), 14, 0.3, 0.5, 0.3, 0.03);
		this.setHealth(0);
		this.onDeath(world.getDamageSources().magic());
	}

	@Override
	protected void dropLoot(DamageSource damageSource, boolean causedByPlayer) {
		if (!this.vision) {
			super.dropLoot(damageSource, causedByPlayer);
		}
	}

	@Override
	protected int getXpToDrop() {
		return this.vision ? 0 : super.getXpToDrop();
	}

	@Override
	protected void playStepSound(BlockPos pos, net.minecraft.block.BlockState state) {
		if (!this.vision) {
			super.playStepSound(pos, state);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_HUSK_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_HUSK_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_HUSK_DEATH;
	}

	@Override
	public float getSoundPitch() {
		return 0.7f + this.random.nextFloat() * 0.1f;
	}

	/** The split: two visions, and the three of them shuffled round where it stood. */
	void split(ServerWorld world) {
		this.split = true;
		Vec3d centre = this.getPos();
		List<CrypticHuskEntity> three = new ArrayList<>();
		three.add(this);
		for (int i = 0; i < 2; i++) {
			CrypticHuskEntity v = new CrypticHuskEntity(com.frostbound.wetcaves.WetCaves.CRYPTIC_HUSK, world);
			v.vision = true;
			v.split = true;
			v.master = this.getUuid();
			v.setPersistent();
			v.setHealth(this.getHealth());
			v.setTarget(this.getTarget());
			v.refreshPositionAndAngles(centre.x, centre.y, centre.z, this.getYaw(), this.getPitch());
			if (this.hasStatusEffect(StatusEffects.GLOWING)) {
				v.addStatusEffect(new StatusEffectInstance(this.getStatusEffect(StatusEffects.GLOWING)));
			}
			// Woken mobs glow in the woken's team colour: the visions do too.
			net.minecraft.scoreboard.Team team = world.getScoreboard().getScoreHolderTeam(this.getNameForScoreboard());
			world.spawnEntity(v);
			if (team != null) {
				world.getScoreboard().addScoreHolderToTeam(v.getNameForScoreboard(), team);
			}
			this.visions.add(v.getUuid());
			three.add(v);
		}
		Collections.shuffle(three, new java.util.Random(this.random.nextLong()));
		double start = this.random.nextDouble() * Math.PI * 2, r = com.frostbound.wetcaves.WetCaves.options().huskSplitRadius;
		for (int i = 0; i < three.size(); i++) {
			double a = start + i * Math.PI * 2 / 3;
			Vec3d p = centre.add(Math.cos(a) * r, 0, Math.sin(a) * r);
			BlockPos ground = BlockPos.ofFloored(p);
			// Onto the ground there (up or down a little), else where it stood.
			Vec3d spot = centre;
			for (int dy = 2; dy >= -3; dy--) {
				BlockPos q = ground.up(dy);
				if (world.isSpaceEmpty(three.get(i), three.get(i).getType().getDimensions().getBoxAt(Vec3d.ofBottomCenter(q)))
						&& world.getBlockState(q.down()).isSolidBlock(world, q.down())) {
					spot = Vec3d.ofBottomCenter(q);
					break;
				}
			}
			three.get(i).refreshPositionAndAngles(spot.x, spot.y, spot.z, three.get(i).getYaw(), 0);
			world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, spot.x, spot.y + 1.0, spot.z, 10, 0.25, 0.6, 0.25, 0.02);
		}
		world.playSound(null, centre.x, centre.y, centre.z, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, this.getSoundCategory(), 1.4f, 0.8f);
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("Split", this.split);
		nbt.putBoolean("Vision", this.vision);
		if (this.master != null) {
			nbt.putUuid("Master", this.master);
		}
		NbtList list = new NbtList();
		for (UUID id : this.visions) {
			list.add(NbtHelper.fromUuid(id));
		}
		nbt.put("Visions", list);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.split = nbt.getBoolean("Split");
		this.vision = nbt.getBoolean("Vision");
		this.master = nbt.containsUuid("Master") ? nbt.getUuid("Master") : null;
		this.visions.clear();
		for (NbtElement e : nbt.getList("Visions", NbtElement.INT_ARRAY_TYPE)) {
			this.visions.add(NbtHelper.toUuid(e));
		}
	}

	class SplitGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private int ticks;

		SplitGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return !split && !vision && below(0.5f) && liveTarget() != null && TreeSpawns.landingOf(CrypticHuskEntity.this) == null;
		}

		@Override
		public boolean shouldContinue() {
			return this.ticks < options().huskSplitTellTicks + 10;
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			this.ticks = 0;
			setAction(SPLIT_TELL);
			getNavigation().stop();
			playSound(SoundEvents.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.2f, 0.7f);
		}

		@Override
		public void tick() {
			this.ticks++;
			ServerWorld world = (ServerWorld) getWorld();
			LivingEntity target = liveTarget();
			if (target != null) {
				getLookControl().lookAt(target, 30, 30);
			}
			if (this.ticks < options().huskSplitTellTicks && this.ticks % 2 == 0) {
				world.spawnParticles(ParticleTypes.SOUL, getX(), getBodyY(0.6), getZ(), 2, 0.4, 0.6, 0.4, 0.02);
			}
			if (this.ticks == options().huskSplitTellTicks) {
				setAction(SPLIT);
				split(world);
			}
		}

		@Override
		public void stop() {
			setAction(IDLE);
		}
	}
}
