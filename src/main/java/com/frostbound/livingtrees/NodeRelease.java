package com.frostbound.livingtrees;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.BreezeEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What happens when a {@link LivingNodeEntity node} bursts: a gust, one or two breezes out of its eye
 * ({@code livingTrees.nodeBreezesMin}–{@code Max}), and the bark it guarded softening outward from it, a
 * layer every tick ({@code softenLayersPerTick}), its veins going dark as it goes.
 *
 * The softening follows protected bark of the node's own {@link LivingBarkBlock#REGION region} that touches
 * (edges and corners too), out to {@code softenReach} from the node, so it covers that node's part of the tree
 * and nothing else: the other nodes' bark stays protected.
 * A ripple in progress isn't saved: a server stopping in the second or two it takes leaves the rest of
 * that tree protected.
 */
public final class NodeRelease {
	private static final List<Ripple> RIPPLES = new ArrayList<>();

	/** One tree's bark softening: the blocks it reached last tick, which it spreads from next. */
	private static final class Ripple {
		final ServerWorld world;
		final BlockPos node;
		final int region;
		List<BlockPos> front = new ArrayList<>();

		Ripple(ServerWorld world, BlockPos node, int region) {
			this.world = world;
			this.node = node;
			this.region = region;
		}
	}

	private NodeRelease() {}

	/** {@code node} burst ({@code player} broke it, or null): gust, breezes out of its eye, its bark starts softening. */
	public static void release(ServerWorld world, LivingNodeEntity node, @Nullable PlayerEntity player) {
		FrostboundConfig.LivingTreeOptions options = FrostboundConfig.get().livingTrees;
		Vec3d eye = node.centre();
		world.playSound(null, eye.x, eye.y, eye.z, SoundEvents.ENTITY_BREEZE_WIND_BURST.value(), SoundCategory.BLOCKS, 1.4f, 0.8f);
		world.playSound(null, eye.x, eye.y, eye.z, SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE.value(), SoundCategory.BLOCKS, 1.0f, 1.3f);
		world.playSound(null, eye.x, eye.y, eye.z, SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, SoundCategory.BLOCKS, 1.2f, 0.6f);
		world.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, eye.x, eye.y, eye.z, 1, 0, 0, 0, 0);
		world.spawnParticles(LivingNodeEntity.DUST, eye.x, eye.y, eye.z, 40, 0.5, 0.5, 0.5, 0.0);
		world.spawnParticles(ParticleTypes.END_ROD, eye.x, eye.y, eye.z, 16, 0.2, 0.2, 0.2, 0.12);
		world.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, LivingTrees.LIVING_BARK.getDefaultState()),
				eye.x, eye.y, eye.z, 30, 0.35, 0.35, 0.35, 0.2);

		int min = Math.max(0, options.nodeBreezesMin);
		int count = min + world.random.nextInt(Math.max(0, options.nodeBreezesMax - min) + 1);
		for (int i = 0; i < count; i++) {
			spawnBreeze(world, node, i, player);
		}

		// The softening starts at the bark it clung to.
		BlockPos anchor = node.anchor();
		Ripple ripple = new Ripple(world, anchor, node.region());
		BlockState state = world.getBlockState(anchor);
		if (state.getBlock() instanceof LivingBarkBlock && state.get(LivingBarkBlock.PROTECTED) && state.get(LivingBarkBlock.REGION) == ripple.region) {
			world.setBlockState(anchor, state.with(LivingBarkBlock.PROTECTED, false), Block.NOTIFY_LISTENERS);
		}
		ripple.front.add(anchor);
		RIPPLES.add(ripple);
	}

	/** Bark ripples still spreading (in any world). */
	public static int ripplesInProgress() {
		return RIPPLES.size();
	}

	/** Spreads every ripple in this world by {@code softenLayersPerTick} layers. */
	static void tick(ServerWorld world) {
		if (RIPPLES.isEmpty()) {
			return;
		}
		FrostboundConfig.LivingTreeOptions options = FrostboundConfig.get().livingTrees;
		for (Iterator<Ripple> it = RIPPLES.iterator(); it.hasNext(); ) {
			Ripple ripple = it.next();
			if (ripple.world != world) {
				continue;
			}
			for (int layer = 0; layer < Math.max(1, options.softenLayersPerTick) && !ripple.front.isEmpty(); layer++) {
				ripple.front = spread(ripple, options.softenReach);
			}
			if (ripple.front.isEmpty()) {
				it.remove();
			}
		}
	}

	/** Softens the protected bark touching the front and returns it as the new front. */
	private static List<BlockPos> spread(Ripple ripple, int reach) {
		ServerWorld world = ripple.world;
		List<BlockPos> next = new ArrayList<>();
		BlockPos.Mutable p = new BlockPos.Mutable();
		long reachSq = (long) reach * reach;
		for (BlockPos from : ripple.front) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						p.set(from.getX() + dx, from.getY() + dy, from.getZ() + dz);
						if (p.getSquaredDistance(ripple.node) > reachSq || !world.isChunkLoaded(p)) {
							continue;
						}
						BlockState state = world.getBlockState(p);
						if (state.getBlock() instanceof LivingBarkBlock && state.get(LivingBarkBlock.PROTECTED) && state.get(LivingBarkBlock.REGION) == ripple.region) {
							world.setBlockState(p, state.with(LivingBarkBlock.PROTECTED, false), Block.NOTIFY_LISTENERS);
							next.add(p.toImmutable());
							if (world.random.nextInt(12) == 0) {
								world.spawnParticles(ParticleTypes.SCRAPE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 2, 0.4, 0.4, 0.4, 0.0);
							}
						}
					}
				}
			}
		}
		return next;
	}

	/** The {@code index}th breeze out of a node's eye: in the open in front of it, the breaker its target. */
	private static void spawnBreeze(ServerWorld world, LivingNodeEntity node, int index, @Nullable PlayerEntity player) {
		BreezeEntity breeze = EntityType.BREEZE.create(world);
		if (breeze == null) {
			return;
		}
		net.minecraft.util.math.Vec3i n = node.normal();
		BlockPos eye = node.eyeBlock();
		// Out from the eye along its normal, the second one a little to the side; else beside the player.
		Direction side = Math.abs(n.getX()) >= Math.abs(n.getZ()) ? Direction.SOUTH : Direction.EAST;
		int sideways = index == 0 ? 0 : (index % 2 == 1 ? 1 : -1) * ((index + 1) / 2);
		Vec3d spot = null;
		for (int out = 0; out <= 3 && spot == null; out++) {
			for (int dy : new int[] {0, -1, 1}) {
				BlockPos at = eye.add(n.getX() * out, n.getY() * out, n.getZ() * out).offset(side, sideways).up(dy);
				breeze.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
				if (world.isSpaceEmpty(breeze)) {
					spot = breeze.getPos();
					break;
				}
			}
		}
		if (spot == null) {
			Vec3d fallback = player != null ? player.getPos() : eye.toBottomCenterPos();
			breeze.refreshPositionAndAngles(fallback.x, fallback.y, fallback.z, 0, 0);
		}
		breeze.initialize(world, world.getLocalDifficulty(breeze.getBlockPos()), SpawnReason.TRIGGERED, null);
		if (player != null && !player.isCreative() && !player.isSpectator()) {
			breeze.setTarget(player);
		}
		world.spawnEntity(breeze);
		world.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, breeze.getX(), breeze.getY() + 0.8, breeze.getZ(), 1, 0, 0, 0, 0);
	}
}
