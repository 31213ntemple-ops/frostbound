package com.frostbound.livingtrees;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.materials.Materials;
import net.minecraft.block.BlockState;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A woken mob's way out of its tree ({@link TreeSpawns}), tell → action → landing:
 *
 * <ol>
 *   <li><b>Stir</b> ({@code stirTicks}): small (a third of its size) and glowing in the hole you mined, shaking harder
 *   and harder, light drawn into it from the wood around, two thumps from inside the tree.</li>
 *   <li><b>Flight</b> ({@code arcMinTicks}-{@code arcMaxTicks}): it flies out of the tree on a long arc (a lob, rising
 *   {@code arcRise} over the higher end, and half a block more for every block it goes sideways), growing to full size as it goes. It passes through blocks and can't be
 *   hurt; its outline glows through the wood and bark, sap-light trails it, the wood creaks while it's inside, and the
 *   bark splinters where it tears out. A green ring on the ground marks where it'll land, closing in as it comes.</li>
 *   <li><b>Landing</b> at its {@link TreeSpawns.Landing spot}: a crash (the wood-breaking sound and the spawner's),
 *   dust from the ground in a ring, splinters and light, and it's a normal mob (AI, gravity, hurtable) going for its
 *   miner; it {@link TreeSpawns#ping pings} them.</li>
 * </ol>
 *
 * Nothing of this is saved but the {@code emerging} flag on the mob: unloaded halfway, it flies again from where it
 * was when it's loaded.
 */
final class Emergence {
	private static final List<Emergence> RUNNING = new ArrayList<>();
	/** Woken mobs loaded while still emerging: resumed on the next tick, once their chunk is in. */
	private static final List<MobEntity> PENDING = new ArrayList<>();
	private static final Identifier SHRINK = Frostbound.id("emerging");
	/** Its size in the hole it's mined out of; it grows to full size on the way out. */
	private static final double SMALL = 0.3;
	/** The landing marker's green. */
	private static final DustParticleEffect MARK = new DustParticleEffect(new Vector3f(0.45f, 0.85f, 0.5f), 1.0f);

	private final MobEntity mob;
	private final TreeSpawns.Landing landing;
	private final Vec3d start, end;
	/** How far over the straight line from start to end the arc rises at its middle. */
	private final double rise;
	private final int stir, flight;
	private int age;
	/** Whether it was inside the tree last tick (to splinter the bark where it tears out). */
	private BlockState inside;

	private Emergence(MobEntity mob, Vec3d start, TreeSpawns.Landing landing, boolean resumed) {
		FrostboundConfig.LivingTreeOptions options = TreeSpawns.options();
		this.mob = mob;
		this.landing = landing;
		this.start = start;
		this.end = Vec3d.ofBottomCenter(landing.pos());
		double across = this.start.subtract(this.end).horizontalLength();
		double peak = Math.max(start.y, this.end.y) + options.arcRise + 0.5 * across;
		this.rise = peak - (start.y + this.end.y) / 2;
		double length = across + (peak - start.y) + (peak - this.end.y);
		this.stir = resumed ? 0 : Math.max(1, options.stirTicks);
		this.flight = MathHelper.clamp((int) Math.ceil(length / Math.max(0.05, options.arcSpeed)), options.arcMinTicks,
				Math.max(options.arcMinTicks, options.arcMaxTicks));

		mob.noClip = true;
		mob.setNoGravity(true);
		mob.setAiDisabled(true);
		mob.setInvulnerable(true);
		mob.setVelocity(Vec3d.ZERO);
		this.scale(resumed ? 0.6 : SMALL);
		TreeSpawns.glow(mob, this.stir + this.flight + options.glowTicks);
	}

	/** Starts a mob woken in the mined block {@code from} on its way to {@code landing}. */
	static void start(MobEntity mob, BlockPos from, TreeSpawns.Landing landing) {
		RUNNING.add(new Emergence(mob, Vec3d.ofBottomCenter(from), landing, false));
	}

	/** A mob loaded while still emerging: it flies on out from where it is (next tick). */
	static void resume(MobEntity mob) {
		PENDING.add(mob);
	}

	/** Where {@code mob} is flying to, if it's on its way out. */
	static TreeSpawns.Landing landingOf(MobEntity mob) {
		return RUNNING.stream().filter(e -> e.mob == mob).map(e -> e.landing).findFirst().orElse(null);
	}

	static boolean isRunning(MobEntity mob) {
		return PENDING.contains(mob) || RUNNING.stream().anyMatch(e -> e.mob == mob);
	}

	static void clear() {
		RUNNING.clear();
		PENDING.clear();
	}

	static void tickAll() {
		if (!PENDING.isEmpty()) {
			for (MobEntity mob : List.copyOf(PENDING)) {
				if (!mob.isRemoved() && mob.getWorld() instanceof ServerWorld world) {
					TreeSpawns.Woken woken = mob.getAttached(TreeSpawns.WOKEN);
					ServerPlayerEntity owner = woken == null ? null : TreeSpawns.owner(world.getServer(), woken.owner());
					RUNNING.add(new Emergence(mob, mob.getPos(), TreeSpawns.landing(world, mob.getBlockPos(), mob.getType(), owner), true));
				}
			}
			PENDING.clear();
		}
		for (int i = 0; i < RUNNING.size(); i++) {
			if (!RUNNING.get(i).tick()) {
				RUNNING.remove(i--);
			}
		}
	}

	/** False once it's done (landed, or the mob is gone: unloaded, it resumes when it's loaded). */
	private boolean tick() {
		if (this.mob.isRemoved() || !(this.mob.getWorld() instanceof ServerWorld world)) {
			return false;
		}
		this.age++;
		if (this.age <= this.stir) {
			this.stirring(world, this.age / (double) this.stir);
			return true;
		}
		int t = this.age - this.stir;
		if (t < this.flight) {
			this.flying(world, t, t / (double) this.flight);
			return true;
		}
		this.land(world);
		return false;
	}

	// ---- Stir: the tell ----

	private void stirring(ServerWorld world, double f) {
		Random random = this.mob.getRandom();
		double shake = 0.04 + 0.1 * f;
		this.mob.setPosition(this.start.x + (random.nextDouble() - 0.5) * shake, this.start.y, this.start.z + (random.nextDouble() - 0.5) * shake);
		this.mob.setVelocity(Vec3d.ZERO);
		this.scale(SMALL + 0.1 * f);
		Vec3d centre = this.start.add(0, 0.5, 0);
		// Light drawn into it from the wood all round.
		if (this.age % 2 == 1) {
			for (int i = 0; i < 6; i++) {
				double a = random.nextDouble() * Math.PI * 2, b = (random.nextDouble() - 0.5) * Math.PI;
				Vec3d dir = new Vec3d(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b));
				Vec3d from = centre.add(dir.multiply(1.1));
				world.spawnParticles(ParticleTypes.GLOW, from.x, from.y, from.z, 0, -dir.x, -dir.y, -dir.z, 0.14);
			}
		}
		BlockStateParticleEffect wood = new BlockStateParticleEffect(ParticleTypes.BLOCK, Materials.LIVING_WOOD.getDefaultState());
		if (this.age == 1 || this.age == Math.max(2, this.stir / 2)) {
			sound(world, centre, SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.7f, this.age == 1 ? 0.55f : 0.7f);
			world.spawnParticles(wood, centre.x, centre.y, centre.z, 10, 0.4, 0.4, 0.4, 0.1);
		}
		if (this.age == 1) {
			sound(world, centre, SoundEvents.BLOCK_SCULK_CATALYST_BLOOM, 1.2f, 0.8f);
		}
		if (this.age == this.stir) {
			// It's off.
			sound(world, centre, SoundEvents.BLOCK_SCULK_SPREAD, 1.3f, 0.7f);
			sound(world, centre, SoundEvents.BLOCK_ROOTS_BREAK, 1.0f, 0.6f);
			world.spawnParticles(wood, centre.x, centre.y, centre.z, 18, 0.3, 0.3, 0.3, 0.15);
			world.spawnParticles(ParticleTypes.GLOW, centre.x, centre.y, centre.z, 10, 0.2, 0.2, 0.2, 0.1);
		}
	}

	// ---- Flight: out on an arc ----

	/** Where it is {@code s} (0-1) of the way along: straight across, a parabola up and down (like a thrown thing). */
	private Vec3d at(double s) {
		return this.start.lerp(this.end, s).add(0, 4 * this.rise * s * (1 - s), 0);
	}

	private void flying(ServerWorld world, int t, double s) {
		Vec3d pos = this.at(s);
		Vec3d step = pos.subtract(this.mob.getPos());
		this.mob.setPosition(pos);
		this.mob.setVelocity(Vec3d.ZERO);
		if (step.horizontalLengthSquared() > 1e-6) {
			float yaw = (float) (MathHelper.atan2(step.z, step.x) * MathHelper.DEGREES_PER_RADIAN) - 90.0f;
			this.mob.setYaw(yaw);
			this.mob.setBodyYaw(yaw);
			this.mob.setHeadYaw(yaw);
		}
		double grown = s * s * (3 - 2 * s);
		this.scale(SMALL + 0.1 + (0.9 - SMALL) * grown);

		Vec3d middle = pos.add(0, this.mob.getHeight() / 2, 0);
		world.spawnParticles(ParticleTypes.GLOW, middle.x, middle.y, middle.z, 2, 0.2, 0.25, 0.2, 0.01);

		// Inside the tree: it creaks, and the bark splinters where it passes close under it; tearing out, a shower.
		BlockPos block = BlockPos.ofFloored(middle);
		BlockState here = world.getBlockState(block);
		BlockState tree = TreeSpawns.isTree(here) ? here : null;
		if (tree != null) {
			if (t % 2 == 0) {
				this.splinters(world, block);
			}
			if (t % 5 == 0) {
				sound(world, middle, SoundEvents.BLOCK_SCULK_SPREAD, 1.0f, 0.7f);
			}
			if (t % 8 == 4) {
				sound(world, middle, SoundEvents.BLOCK_WOOD_HIT, 1.3f, 0.5f);
			}
		} else if (this.inside != null) {
			world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, this.inside), middle.x, middle.y, middle.z, 30, 0.35, 0.45, 0.35, 0.2);
			world.spawnParticles(ParticleTypes.GLOW, middle.x, middle.y, middle.z, 12, 0.3, 0.3, 0.3, 0.12);
			sound(world, middle, Materials.LIVING_WOOD.getDefaultState().getSoundGroup().getBreakSound(), 1.0f, 0.75f);
		}
		this.inside = tree;

		// Where it'll land: a green ring on the ground closing in as it comes, and a little light rising in the middle.
		if (t % 2 == 0) {
			double radius = (this.mob.getType().getDimensions().width() / 2 + 0.5) * (1 + 0.8 * (1 - s));
			for (int i = 0; i < 16; i++) {
				double a = Math.PI * 2 * i / 16 + t * 0.08;
				world.spawnParticles(MARK, this.end.x + Math.cos(a) * radius, this.end.y + 0.1, this.end.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
			}
		}
		if (t % 6 == 0) {
			world.spawnParticles(ParticleTypes.GLOW, this.end.x, this.end.y + 0.2, this.end.z, 1, 0.1, 0.05, 0.1, 0.02);
		}
	}

	/** Where it passes close under the bark (or the face of a tunnel), the wood splinters and light comes through. */
	private void splinters(ServerWorld world, BlockPos centre) {
		int budget = 5;
		BlockPos.Mutable q = new BlockPos.Mutable();
		for (int dx = -1; dx <= 1 && budget > 0; dx++) {
			for (int dy = -1; dy <= 1 && budget > 0; dy++) {
				for (int dz = -1; dz <= 1 && budget > 0; dz++) {
					q.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
					BlockState state = world.getBlockState(q);
					if (!state.isOf(LivingTrees.LIVING_BARK) && !state.isOf(Materials.LIVING_WOOD)) {
						continue;
					}
					for (Direction d : Direction.values()) {
						if (world.getBlockState(q.offset(d)).isAir()) {
							double x = q.getX() + 0.5 + d.getOffsetX() * 0.55, y = q.getY() + 0.5 + d.getOffsetY() * 0.55, z = q.getZ() + 0.5 + d.getOffsetZ() * 0.55;
							world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state), x, y, z, 2, 0.2, 0.2, 0.2, 0.02);
							world.spawnParticles(ParticleTypes.GLOW, x, y, z, 1, 0.15, 0.15, 0.15, 0.01);
							budget--;
							break;
						}
					}
				}
			}
		}
	}

	// ---- Landing ----

	private void land(ServerWorld world) {
		this.mob.setPosition(this.end);
		this.scale(1);
		this.mob.noClip = false;
		this.mob.setNoGravity(false);
		this.mob.setAiDisabled(false);
		this.mob.setInvulnerable(false);
		this.mob.setVelocity(Vec3d.ZERO);
		this.mob.velocityModified = true;

		Vec3d foot = this.end.add(0, 0.1, 0);
		BlockStateParticleEffect ground = new BlockStateParticleEffect(ParticleTypes.BLOCK, this.landing.ground());
		world.spawnParticles(ground, foot.x, foot.y, foot.z, 40, 0.6, 0.1, 0.6, 0.25);
		// A ring of dust thrown out along the ground.
		for (int i = 0; i < 20; i++) {
			double a = Math.PI * 2 * i / 20;
			world.spawnParticles(ParticleTypes.POOF, foot.x, foot.y + 0.1, foot.z, 0, Math.cos(a), 0.05, Math.sin(a), 0.25);
		}
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Materials.LIVING_WOOD.getDefaultState()),
				foot.x, foot.y + 1, foot.z, 16, 0.3, 0.5, 0.3, 0.2);
		world.spawnParticles(ParticleTypes.GLOW, foot.x, foot.y + 0.8, foot.z, 24, 0.4, 0.5, 0.4, 0.2);
		sound(world, foot, SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 1.0f, 0.9f);
		sound(world, foot, SoundEvents.BLOCK_TRIAL_SPAWNER_SPAWN_MOB, 1.0f, 0.8f);

		TreeSpawns.Woken woken = this.mob.getAttached(TreeSpawns.WOKEN);
		if (woken != null) {
			this.mob.setAttached(TreeSpawns.WOKEN, new TreeSpawns.Woken(woken.owner(), world.getTime(), false));
			ServerPlayerEntity owner = TreeSpawns.owner(world.getServer(), woken.owner());
			if (owner != null && owner.getWorld() == world && !owner.isCreative() && !owner.isSpectator()) {
				this.mob.setTarget(owner);
			}
		}
		TreeSpawns.ping(this.mob);
	}

	private void scale(double size) {
		EntityAttributeInstance attribute = this.mob.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
		if (attribute == null) {
			return;
		}
		attribute.removeModifier(SHRINK);
		if (size < 0.999) {
			attribute.addTemporaryModifier(new EntityAttributeModifier(SHRINK, size - 1, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private static void sound(ServerWorld world, Vec3d at, SoundEvent sound, float volume, float pitch) {
		world.playSound(null, at.x, at.y, at.z, sound, SoundCategory.HOSTILE, volume, pitch);
	}
}
