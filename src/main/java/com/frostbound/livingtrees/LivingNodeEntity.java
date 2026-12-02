package com.frostbound.livingtrees;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A living tree's node: a glowing knot clinging to the bark, on top of a block, on its side or across an edge
 * between two faces ({@link #normal()}, the way it faces out). It guards the bark of its
 * {@link LivingBarkBlock#REGION region}; while it's there, that bark is protected.
 *
 * Breaking it takes hits: each adds to its cracks, a pickaxe by its mining speed (iron 6, diamond 8, netherite 9,
 * gold 12, anything else 1) against {@code livingTrees.nodeIntegrity}, explosions by their damage. Every hit shakes
 * it and chips bark and light off it, and it cracks visibly in three stages. At full cracks it ruptures: the tell,
 * {@code nodeRuptureTicks} long (it swells and shudders, light spiralling into its eye, a breeze's inhale), then it
 * bursts, letting out its breezes and softening its bark ({@link NodeRelease}). Pulling the bark from under it does
 * the same. While whole it lights the air in front of it (a light block) and watches whoever is nearest.
 */
public class LivingNodeEntity extends Entity {
	private static final TrackedData<BlockPos> ANCHOR = DataTracker.registerData(LivingNodeEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
	private static final TrackedData<Integer> NORMAL = DataTracker.registerData(LivingNodeEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Integer> REGION = DataTracker.registerData(LivingNodeEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Float> CRACKS = DataTracker.registerData(LivingNodeEntity.class, TrackedDataHandlerRegistry.FLOAT);
	private static final TrackedData<Integer> HITS = DataTracker.registerData(LivingNodeEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final TrackedData<Integer> RUPTURE = DataTracker.registerData(LivingNodeEntity.class, TrackedDataHandlerRegistry.INTEGER);
	/** Half the node's size: its box is centred this far out from the bark. */
	public static final float HALF = 0.4f;
	/** The node's light as dust: a muted blue, like its eye. */
	public static final net.minecraft.particle.DustParticleEffect DUST = new net.minecraft.particle.DustParticleEffect(
			new org.joml.Vector3f(0.56f, 0.67f, 0.88f), 0.8f);

	@Nullable
	private UUID breaker;
	/** Client: the hit count last seen, and the age it changed at (for the shake). */
	private int seenHits;
	private int hitAge = -100;

	public LivingNodeEntity(EntityType<? extends LivingNodeEntity> type, World world) {
		super(type, world);
		this.noClip = true;
		this.setNoGravity(true);
	}

	/** A node on {@code anchor}, facing out along {@code normal} (a face or an edge), guarding {@code region}. */
	public static LivingNodeEntity create(World world, BlockPos anchor, Vec3i normal, int region) {
		LivingNodeEntity node = new LivingNodeEntity(LivingTrees.LIVING_NODE, world);
		node.setAnchor(anchor, normal);
		node.dataTracker.set(REGION, region);
		return node;
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		builder.add(ANCHOR, BlockPos.ORIGIN);
		builder.add(NORMAL, pack(new Vec3i(0, 1, 0)));
		builder.add(REGION, 0);
		builder.add(CRACKS, 0.0f);
		builder.add(HITS, 0);
		builder.add(RUPTURE, -1);
	}

	// ---- Where it sits ----

	private void setAnchor(BlockPos anchor, Vec3i normal) {
		this.dataTracker.set(ANCHOR, anchor.toImmutable());
		this.dataTracker.set(NORMAL, pack(normal));
		Vec3d centre = this.centre();
		this.refreshPositionAndAngles(centre.x, centre.y - HALF, centre.z, 0, 0);
	}

	/** The bark block it clings to. */
	public BlockPos anchor() {
		return this.dataTracker.get(ANCHOR);
	}

	/** The way it faces out from the bark: a face (one axis) or an edge (two). */
	public Vec3i normal() {
		return unpack(this.dataTracker.get(NORMAL));
	}

	/** Which region of bark it guards. */
	public int region() {
		return this.dataTracker.get(REGION);
	}

	/** Where it touches the bark: the middle of the face, or of the edge. */
	public Vec3d surface() {
		Vec3i n = this.normal();
		return Vec3d.ofCenter(this.anchor()).add(n.getX() * 0.5, n.getY() * 0.5, n.getZ() * 0.5);
	}

	/** The middle of the node. */
	public Vec3d centre() {
		return this.surface().add(unit(this.normal()).multiply(HALF));
	}

	/** The open block in front of it (lit while it's whole, where its breezes come out). */
	public BlockPos eyeBlock() {
		return this.anchor().add(this.normal());
	}

	public static Vec3d unit(Vec3i n) {
		return new Vec3d(n.getX(), n.getY(), n.getZ()).normalize();
	}

	private static int pack(Vec3i n) {
		return (n.getX() + 1) * 9 + (n.getY() + 1) * 3 + (n.getZ() + 1);
	}

	private static Vec3i unpack(int v) {
		return new Vec3i(v / 9 - 1, v / 3 % 3 - 1, v % 3 - 1);
	}

	// ---- Cracks and rupture ----

	/** How cracked it is, 0 (whole) to 1 (about to go). */
	public float cracks() {
		return MathHelper.clamp(this.dataTracker.get(CRACKS) / Math.max(1, options().nodeIntegrity), 0, 1);
	}

	/** Ticks since it began to rupture, or -1 if it hasn't. */
	public int rupture() {
		return this.dataTracker.get(RUPTURE);
	}

	/** Client: how far through the shake from the last hit (1 just hit, 0 settled). */
	public float shake(float tickDelta) {
		return MathHelper.clamp(1 - (this.age + tickDelta - this.hitAge) / 8.0f, 0, 1);
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.getWorld().isClient || this.isRemoved() || this.rupture() >= 0 || this.isInvulnerableTo(source)) {
			return false;
		}
		FrostboundConfig.LivingTreeOptions options = options();
		float power;
		PlayerEntity player = source.getAttacker() instanceof PlayerEntity p ? p : null;
		if (player != null) {
			if (player.isSpectator()) {
				return false;
			}
			ItemStack tool = player.getMainHandStack();
			power = player.isCreative() ? options.nodeIntegrity
					: tool.isIn(ItemTags.PICKAXES) ? tool.getMiningSpeedMultiplier(Blocks.STONE.getDefaultState()) : 1.0f;
			this.breaker = player.getUuid();
		} else if (source.isIn(DamageTypeTags.IS_EXPLOSION)) {
			power = amount;
		} else {
			power = Math.min(amount, 1.0f);
		}
		int stageBefore = (int) (this.cracks() * 3.999f);
		this.dataTracker.set(CRACKS, this.dataTracker.get(CRACKS) + power);
		this.dataTracker.set(HITS, this.dataTracker.get(HITS) + 1);
		int stageAfter = (int) (this.cracks() * 3.999f);

		ServerWorld world = (ServerWorld) this.getWorld();
		Vec3d at = this.centre();
		world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_TRIAL_SPAWNER_HIT, SoundCategory.BLOCKS, 1.0f, 0.7f + this.random.nextFloat() * 0.2f);
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, LivingTrees.LIVING_BARK.getDefaultState()), at.x, at.y, at.z,
				8, 0.2, 0.2, 0.2, 0.05);
		world.spawnParticles(DUST, at.x, at.y, at.z, 5, 0.2, 0.2, 0.2, 0.0);
		if (stageAfter > stageBefore) {
			world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.BLOCKS, 1.0f, 0.6f + stageAfter * 0.1f);
		}
		if (this.dataTracker.get(CRACKS) >= options.nodeIntegrity) {
			this.beginRupture();
		}
		return true;
	}

	/** The tell: it swells and shudders, then bursts {@code nodeRuptureTicks} later. */
	public void beginRupture() {
		if (this.rupture() >= 0 || this.getWorld().isClient) {
			return;
		}
		this.dataTracker.set(RUPTURE, 0);
		Vec3d at = this.centre();
		this.getWorld().playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_BREEZE_INHALE, SoundCategory.HOSTILE, 1.4f, 0.7f);
		this.getWorld().playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.BLOCKS, 0.8f, 1.4f);
	}

	@Override
	public void tick() {
		super.tick();
		this.setVelocity(Vec3d.ZERO);
		if (this.getWorld().isClient) {
			this.clientTick();
			return;
		}
		ServerWorld world = (ServerWorld) this.getWorld();
		int rupture = this.rupture();
		if (rupture >= 0) {
			this.dataTracker.set(RUPTURE, rupture + 1);
			if (rupture + 1 >= options().nodeRuptureTicks) {
				this.burst(world);
			}
			return;
		}
		if (this.age % 10 == 0) {
			if (!world.getBlockState(this.anchor()).isOf(LivingTrees.LIVING_BARK)) {
				// The bark under it is gone: nothing to hold on to.
				this.beginRupture();
				return;
			}
			this.light(world);
		}
		if (this.random.nextInt(160) == 0) {
			Vec3d at = this.centre();
			world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_TRIAL_SPAWNER_AMBIENT, SoundCategory.BLOCKS, 0.5f, 1.4f);
		}
	}

	private void burst(ServerWorld world) {
		PlayerEntity player = this.breaker != null ? world.getPlayerByUuid(this.breaker) : null;
		NodeRelease.release(world, this, player);
		this.discard();
	}

	/** Particles on the client: motes drifting off it, light spiralling into its eye while it ruptures. */
	private void clientTick() {
		int hits = this.dataTracker.get(HITS);
		if (hits != this.seenHits) {
			this.seenHits = hits;
			this.hitAge = this.age;
		}
		Vec3d c = this.centre(), n = unit(this.normal());
		int rupture = this.rupture();
		if (rupture >= 0) {
			int count = 1 + rupture / 6;
			for (int i = 0; i < count; i++) {
				double angle = (this.age * 0.6 + i * 2.1) % (Math.PI * 2);
				double r = 1.4 - Math.min(1.0, rupture / (double) options().nodeRuptureTicks);
				Vec3d side = n.crossProduct(Math.abs(n.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0)).normalize();
				Vec3d up = n.crossProduct(side);
				Vec3d from = c.add(side.multiply(Math.cos(angle) * (r + 0.4))).add(up.multiply(Math.sin(angle) * (r + 0.4))).add(n.multiply(0.3));
				Vec3d v = c.subtract(from).multiply(0.15);
				this.getWorld().addParticle(i % 2 == 0 ? DUST : ParticleTypes.END_ROD, from.x, from.y, from.z, v.x * 0.4, v.y * 0.4, v.z * 0.4);
			}
			if (this.random.nextInt(3) == 0) {
				this.getWorld().addParticle(ParticleTypes.SMALL_GUST, c.x, c.y, c.z, 0, 0, 0);
			}
			return;
		}
		if (this.random.nextInt(4) == 0) {
			double x = c.x + (this.random.nextDouble() - 0.5) * 0.5, y = c.y + (this.random.nextDouble() - 0.5) * 0.5,
					z = c.z + (this.random.nextDouble() - 0.5) * 0.5;
			this.getWorld().addParticle(DUST, x, y, z, n.x * 0.03, n.y * 0.03 + 0.01, n.z * 0.03);
		}
		// Now and then a thread of light runs from it into the bark it guards.
		if (this.random.nextInt(25) == 0) {
			Vec3d s = this.surface();
			this.getWorld().addParticle(ParticleTypes.SCRAPE, s.x + (this.random.nextDouble() - 0.5) * 1.2, s.y + (this.random.nextDouble() - 0.5) * 1.2,
					s.z + (this.random.nextDouble() - 0.5) * 1.2, 0, 0, 0);
		}
	}

	// ---- Its light ----

	/** Lights the open block in front of it (a light block, only ever in air). */
	private void light(ServerWorld world) {
		BlockPos eye = this.eyeBlock();
		BlockState there = world.getBlockState(eye);
		int level = MathHelper.clamp(options().nodeLight, 0, 15);
		if (level > 0 && there.isAir()) {
			world.setBlockState(eye, Blocks.LIGHT.getDefaultState().with(LightBlock.LEVEL_15, level));
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (reason.shouldDestroy() && !this.getWorld().isClient && this.getWorld().getBlockState(this.eyeBlock()).isOf(Blocks.LIGHT)) {
			this.getWorld().setBlockState(this.eyeBlock(), Blocks.AIR.getDefaultState());
		}
		super.remove(reason);
	}

	// ---- An entity that never moves ----

	@Override
	public boolean canHit() {
		return !this.isRemoved();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void move(MovementType type, Vec3d movement) {
	}

	@Override
	public void addVelocity(double x, double y, double z) {
	}

	@Override
	public float getTargetingMargin() {
		return 0.1f;
	}

	@Override
	public boolean shouldRender(double distance) {
		return distance < 128 * 128;
	}

	// ---- Saving ----

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		Vec3i normal = new Vec3i(nbt.getInt("NormalX"), nbt.getInt("NormalY"), nbt.getInt("NormalZ"));
		if (normal.equals(Vec3i.ZERO)) {
			normal = new Vec3i(0, 1, 0);
		}
		this.setAnchor(new BlockPos(nbt.getInt("AnchorX"), nbt.getInt("AnchorY"), nbt.getInt("AnchorZ")), normal);
		this.dataTracker.set(REGION, nbt.getInt("Region"));
		this.dataTracker.set(CRACKS, nbt.getFloat("Cracks"));
		this.dataTracker.set(RUPTURE, nbt.contains("Rupture") ? nbt.getInt("Rupture") : -1);
		this.breaker = nbt.containsUuid("Breaker") ? nbt.getUuid("Breaker") : null;
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		nbt.putInt("AnchorX", this.anchor().getX());
		nbt.putInt("AnchorY", this.anchor().getY());
		nbt.putInt("AnchorZ", this.anchor().getZ());
		Vec3i n = this.normal();
		nbt.putInt("NormalX", n.getX());
		nbt.putInt("NormalY", n.getY());
		nbt.putInt("NormalZ", n.getZ());
		nbt.putInt("Region", this.region());
		nbt.putFloat("Cracks", this.dataTracker.get(CRACKS));
		nbt.putInt("Rupture", this.rupture());
		if (this.breaker != null) {
			nbt.putUuid("Breaker", this.breaker);
		}
	}

	private static FrostboundConfig.LivingTreeOptions options() {
		return FrostboundConfig.get().livingTrees;
	}
}
