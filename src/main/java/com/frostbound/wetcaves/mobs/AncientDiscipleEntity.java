package com.frostbound.wetcaves.mobs;

import com.frostbound.Frostbound;
import com.frostbound.wetcaves.WetCaves;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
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
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Ancient Disciple (proficiency 2): four times a zombie's health, robed, a golden sword with Entrapping III (15% a
 * hit to entrap you for 1.5 s). It turns arrows from the front aside with the blade.
 *
 * <p>At a third of its health it <b>ascends</b> and won't come down to fight again. Over and over:
 * <ol>
 *   <li><b>Ascend:</b> it rises over the ground, glowing.</li>
 *   <li><b>Glyph (tell):</b> one of its {@link DiscipleGlyphs three glyphs} is carved dimly into the ground round
 *   where it rose, the surface blocks swapped for glyph lines ({@code discipleGlyphTellTicks}).</li>
 *   <li><b>Strike:</b> the lines blaze, and anyone standing on one takes {@code discipleGlyphDamage}. The ground
 *   comes back a moment later.</li>
 *   <li><b>Drained (recovery):</b> it sinks to the ground and kneels, spent, for {@code discipleDrainedTicks}: the time
 *   to hit it (it doesn't parry then).</li>
 *   <li><b>Recharge:</b> it gathers itself and rises again, with the next glyph.</li>
 * </ol>
 */
public class AncientDiscipleEntity extends TreeMobEntity {
	public static final RegistryKey<DamageType> GLYPH_DAMAGE = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Frostbound.id("ancient_glyph"));
	public static final int PARRY = 1, ASCEND = 2, GLYPH_TELL = 3, STRIKE = 4, DRAINED = 5, RECHARGE = 6;
	private boolean ascended;
	private int nextGlyph;

	public AncientDiscipleEntity(EntityType<? extends HostileEntity> type, World world) {
		super(type, world);
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return HostileEntity.createHostileAttributes()
				.add(EntityAttributes.GENERIC_MAX_HEALTH, 80.0)
				.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, options().discipleSpeed)
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0)
				.add(EntityAttributes.GENERIC_ARMOR, 6.0)
				.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 35.0)
				.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.4);
	}

	@Override
	public int tier() {
		return 2;
	}

	public boolean isAscended() {
		return this.ascended;
	}

	public int nextGlyph() {
		return this.nextGlyph;
	}

	@Override
	protected void initEquipment(Random random, LocalDifficulty localDifficulty) {
		this.equipStack(EquipmentSlot.MAINHAND, Gear.enchanted(this.getWorld(), Items.GOLDEN_SWORD, WetCaves.ENTRAPPING, 3));
	}

	@Override
	protected void initGoals() {
		this.goalSelector.add(0, new SwimGoal(this));
		this.goalSelector.add(1, new AscendedGoal());
		this.goalSelector.add(2, new MeleeAttackGoal(this, 1.1, false) {
			@Override
			public boolean canStart() {
				return !ascended && super.canStart();
			}

			@Override
			public boolean shouldContinue() {
				return !ascended && super.shouldContinue();
			}
		});
		this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
		this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
		this.goalSelector.add(8, new LookAroundGoal(this));
		this.targetSelector.add(1, new RevengeGoal(this));
		this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		// Turns arrows from the front aside with its sword, unless it's up in the air or spent.
		if (source.isIn(DamageTypeTags.IS_PROJECTILE) && !this.ascended && source.getSource() instanceof ProjectileEntity shot
				&& this.inFront(shot.getPos()) && !unstoppable(source)) {
			if (this.getWorld() instanceof ServerWorld world) {
				this.swingHand(Hand.MAIN_HAND);
				this.setAction(PARRY);
				world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_TRIDENT_HIT_GROUND, this.getSoundCategory(), 1.0f, 1.6f);
				world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, shot.getX(), shot.getY(), shot.getZ(), 6, 0.1, 0.1, 0.1, 0.2);
			}
			return false;
		}
		return super.damage(source, amount);
	}

	/** Whether {@code at} is in the half in front of it. */
	boolean inFront(Vec3d at) {
		Vec3d facing = Vec3d.fromPolar(0, this.bodyYaw);
		Vec3d to = at.subtract(this.getPos()).multiply(1, 0, 1);
		return to.lengthSquared() < 1.0e-6 || facing.dotProduct(to.normalize()) > 0.0;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.getWorld().isClient && this.action() == PARRY && this.actionAge > 8) {
			this.setAction(IDLE);
		}
	}

	@Override
	public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) {
		return !this.ascended && super.handleFallDamage(fallDistance, damageMultiplier, damageSource);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENTITY_EVOKER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENTITY_EVOKER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENTITY_EVOKER_DEATH;
	}

	@Override
	public float getSoundPitch() {
		return 0.7f;
	}

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) {
		super.writeCustomDataToNbt(nbt);
		nbt.putBoolean("Ascended", this.ascended);
		nbt.putInt("NextGlyph", this.nextGlyph);
	}

	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) {
		super.readCustomDataFromNbt(nbt);
		this.ascended = nbt.getBoolean("Ascended");
		this.nextGlyph = nbt.getInt("NextGlyph");
		this.setNoGravity(false);
	}

	/**
	 * Everything the glyph strikes: living things (not the tree's own mobs) standing on one of its lines (their feet
	 * within two blocks over a line block they're above).
	 */
	static List<LivingEntity> struck(ServerWorld world, List<BlockPos> lines, Box area) {
		java.util.Set<Long> lineColumns = new java.util.HashSet<>();
		java.util.Map<Long, Integer> heights = new java.util.HashMap<>();
		for (BlockPos p : lines) {
			long key = net.minecraft.util.math.ChunkPos.toLong(p.getX(), p.getZ());
			lineColumns.add(key);
			heights.merge(key, p.getY(), Math::max);
		}
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, area, e -> e.isAlive() && !(e instanceof TreeMobEntity)
				&& !(e instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())))) {
			Box box = e.getBoundingBox();
			boolean on = false;
			for (int x = MathHelper.floor(box.minX); x <= MathHelper.floor(box.maxX - 1.0e-4) && !on; x++) {
				for (int z = MathHelper.floor(box.minZ); z <= MathHelper.floor(box.maxZ - 1.0e-4) && !on; z++) {
					Integer y = heights.get(net.minecraft.util.math.ChunkPos.toLong(x, z));
					on = y != null && e.getY() >= y + 0.5 && e.getY() <= y + 3.0;
				}
			}
			if (on) {
				out.add(e);
			}
		}
		return out;
	}

	/** The loop after it ascends: rise → glyph (tell) → strike → drained → recharge → rise... */
	class AscendedGoal extends Goal {
		// Every tick, not every other: the moves time their tells and hits to the tick.
		@Override
		public boolean shouldRunEveryTick() {
			return true;
		}

		private BlockPos centre;
		private final List<BlockPos> lines = new ArrayList<>();

		AscendedGoal() {
			this.setControls(EnumSet.of(Control.MOVE, Control.LOOK, Control.JUMP));
		}

		@Override
		public boolean canStart() {
			return (ascended || below(1.0f / 3.0f)) && liveTarget() != null && isOnGround();
		}

		@Override
		public boolean shouldContinue() {
			return isAlive() && (action() >= ASCEND && action() <= RECHARGE);
		}

		@Override
		public boolean canStop() {
			return false;
		}

		@Override
		public void start() {
			if (!ascended) {
				ascended = true;
				playSound(SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 0.6f);
			}
			this.rise();
		}

		private void rise() {
			this.centre = getBlockPos();
			setAction(ASCEND);
			getNavigation().stop();
			setNoGravity(true);
			playSound(SoundEvents.BLOCK_BEACON_ACTIVATE, 1.0f, 1.4f);
		}

		@Override
		public void tick() {
			ServerWorld world = (ServerWorld) getWorld();
			LivingEntity target = liveTarget();
			if (target != null) {
				getLookControl().lookAt(target, 30, 30);
			}
			switch (action()) {
				case ASCEND -> {
					double top = this.centre.getY() + options().discipleHoverHeight;
					setVelocity(0, getY() < top ? 0.18 : 0, 0);
					if (actionAge % 2 == 0) {
						world.spawnParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 2, 0.3, 0.1, 0.3, 0.01);
					}
					if (actionAge >= 20) {
						setVelocity(Vec3d.ZERO);
						this.carve(world);
						setAction(GLYPH_TELL);
					}
				}
				case GLYPH_TELL -> {
					setVelocity(Vec3d.ZERO);
					if (actionAge % 4 == 0) {
						world.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_BEACON_AMBIENT, getSoundCategory(), 1.2f,
								0.6f + actionAge / (float) options().discipleGlyphTellTicks);
						for (int i = 0; i < 6 && !this.lines.isEmpty(); i++) {
							BlockPos p = this.lines.get(random.nextInt(this.lines.size()));
							world.spawnParticles(ParticleTypes.ENCHANT, p.getX() + 0.5, p.getY() + 1.2, p.getZ() + 0.5, 2, 0.3, 0.2, 0.3, 0.3);
						}
					}
					if (actionAge >= options().discipleGlyphTellTicks) {
						this.strike(world);
						setAction(STRIKE);
					}
				}
				case STRIKE -> {
					setVelocity(Vec3d.ZERO);
					if (actionAge >= 12) {
						setNoGravity(false);
						setAction(DRAINED);
						playSound(SoundEvents.BLOCK_BEACON_DEACTIVATE, 1.2f, 0.7f);
					}
				}
				case DRAINED -> {
					getNavigation().stop();
					if (isOnGround() && actionAge % 10 == 0) {
						world.spawnParticles(ParticleTypes.ASH, getX(), getY() + 1.2, getZ(), 6, 0.3, 0.4, 0.3, 0.0);
					}
					if (actionAge >= options().discipleDrainedTicks) {
						setAction(RECHARGE);
						playSound(SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK, 1.2f, 0.8f);
					}
				}
				case RECHARGE -> {
					if (actionAge % 2 == 0) {
						world.spawnParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.0, getZ(), 6, 0.6, 0.8, 0.6, 0.4);
					}
					if (actionAge >= options().discipleRechargeTicks) {
						this.rise();
					}
				}
				default -> {}
			}
		}

		/** The next glyph, dim, into the ground round where it rose. */
		private void carve(ServerWorld world) {
			this.lines.clear();
			int radius = options().discipleGlyphRadius;
			double turn = random.nextDouble() * Math.PI * 2;
			LongSet columns = DiscipleGlyphs.columns(nextGlyph, radius, turn);
			long revertAt = world.getTime() + options().discipleGlyphTellTicks + 30;
			for (long column : columns) {
				BlockPos ground = DiscipleGlyphs.ground(world, this.centre, column);
				if (ground != null && GlyphLineBlock.carve(world, ground, revertAt)) {
					this.lines.add(ground);
				}
			}
			nextGlyph = (nextGlyph + 1) % DiscipleGlyphs.COUNT;
		}

		private void strike(ServerWorld world) {
			for (BlockPos p : this.lines) {
				GlyphLineBlock.activate(world, p);
			}
			int radius = options().discipleGlyphRadius;
			Box area = new Box(this.centre).expand(radius + 1, 4, radius + 1);
			DamageSource source = world.getDamageSources().create(GLYPH_DAMAGE, AncientDiscipleEntity.this);
			for (Entity hit : struck(world, this.lines, area)) {
				hit.damage(source, options().discipleGlyphDamage);
				world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, hit.getX(), hit.getY() + 0.2, hit.getZ(), 12, 0.2, 0.4, 0.2, 0.05);
			}
			world.playSound(null, this.centre, SoundEvents.ENTITY_EVOKER_CAST_SPELL, getSoundCategory(), 2.0f, 0.6f);
			world.playSound(null, this.centre, SoundEvents.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, getSoundCategory(), 1.5f, 1.2f);
		}

		@Override
		public void stop() {
			setNoGravity(false);
			if (action() >= ASCEND) {
				setAction(IDLE);
			}
		}
	}
}
