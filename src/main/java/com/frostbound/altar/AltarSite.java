package com.frostbound.altar;

import com.frostbound.livingtrees.LivingTrees;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.MultifaceGrowthBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.VineBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * The Altar of the Ancients' site, worked out from a seed (the same seed and facing always give the same blocks), as
 * blocks relative to its middle at floor level (y = 0, the floor replaces the ground there):
 *
 * <ul>
 *   <li>A ragged, roughly round floor of old stone bricks (some mossy, some cracked, moss blocks taking over toward
 *   the edge, the odd gap at the rim), about {@link #RADIUS} across; everything over it is cleared.</li>
 *   <li>A 3×3 dais in the middle with the {@link AncientAltarBlock pedestal} on it, facing {@link #facing}; steps up on
 *   the front and both sides, a slab at the back. The way in from the front is kept clear.</li>
 *   <li>Four pillars on the diagonals, one standing tall with a carved top, the rest broken off; blue living leaves
 *   spilling off some of their tops and hanging down their sides, vines and glow lichen on others, moss on the
 *   stubs.</li>
 *   <li>A fallen pillar lying at the edge, blue leaf bushes, azaleas on the moss, calcite boulders like the living
 *   trees' mounds, and moss carpet over much of the floor.</li>
 * </ul>
 */
public final class AltarSite {
	/** The floor's rough radius (blocks). */
	public static final int RADIUS = 6;
	/** The pedestal, relative to the site's middle. */
	public static final BlockPos ALTAR = new BlockPos(0, 2, 0);
	/** How high over the floor the site clears. */
	public static final int HEADROOM = 7;

	public final long seed;
	public final Direction facing;
	private final Long2ObjectLinkedOpenHashMap<BlockState> blocks;

	private AltarSite(long seed, Direction facing, Long2ObjectLinkedOpenHashMap<BlockState> blocks) {
		this.seed = seed;
		this.facing = facing;
		this.blocks = blocks;
	}

	public static AltarSite generate(long seed, Direction facing) {
		return new Builder(seed, facing).build();
	}

	/** The block at {@code rel} (null where the site leaves the world as it is). */
	public BlockState get(BlockPos rel) {
		return this.blocks.get(rel.asLong());
	}

	/** Every block, in the order it's placed (air first, where the site clears). */
	public void forEach(BiConsumer<BlockPos, BlockState> action) {
		this.blocks.long2ObjectEntrySet().forEach(e -> action.accept(BlockPos.fromLong(e.getLongKey()), e.getValue()));
	}

	public List<BlockPos> positions(Predicate<BlockState> which) {
		List<BlockPos> out = new ArrayList<>();
		this.forEach((pos, state) -> {
			if (which.test(state)) {
				out.add(pos);
			}
		});
		return out;
	}

	/** The floor's cells (y = 0). */
	public List<BlockPos> floor() {
		List<BlockPos> out = new ArrayList<>();
		this.forEach((pos, state) -> {
			if (pos.getY() == 0 && !state.isAir()) {
				out.add(pos);
			}
		});
		return out;
	}

	private static final class Builder {
		final Random rng;
		final long seed;
		final Direction facing, right;
		final Long2ObjectLinkedOpenHashMap<BlockState> out = new Long2ObjectLinkedOpenHashMap<>();
		final List<BlockPos> floor = new ArrayList<>();
		final double lobe1, lobe2;

		Builder(long seed, Direction facing) {
			this.seed = seed;
			this.rng = Random.create(seed);
			this.facing = facing;
			this.right = facing.rotateYClockwise();
			this.lobe1 = this.rng.nextDouble() * Math.PI * 2;
			this.lobe2 = this.rng.nextDouble() * Math.PI * 2;
		}

		AltarSite build() {
			this.floor();
			this.dais();
			this.pillars();
			this.fallenPillar();
			this.bushes();
			this.boulders();
			this.azaleas();
			this.mossCarpet();
			return new AltarSite(this.seed, this.facing, this.out);
		}

		/** How far out the floor reaches at this angle: round, with a couple of soft lobes. */
		double edge(double angle) {
			return RADIUS - 0.6 + 0.7 * Math.sin(2 * angle + this.lobe1) + 0.4 * Math.sin(5 * angle + this.lobe2);
		}

		/** How far out (0 at the middle, 1 at the rim) a column is. */
		double out(int x, int z) {
			return Math.hypot(x, z) / this.edge(Math.atan2(z, x));
		}

		void floor() {
			for (int x = -RADIUS - 2; x <= RADIUS + 2; x++) {
				for (int z = -RADIUS - 2; z <= RADIUS + 2; z++) {
					double out = this.out(x, z);
					if (out > 1) {
						continue;
					}
					for (int y = 1; y <= HEADROOM; y++) {
						this.put(x, y, z, Blocks.AIR.getDefaultState());
					}
					// The odd gap at the rim, where the ground shows through.
					if (out > 0.85 && this.rng.nextDouble() < 0.18) {
						continue;
					}
					double roll = this.rng.nextDouble();
					BlockState state = roll < 0.08 + 0.4 * out ? Blocks.MOSS_BLOCK.getDefaultState()
							: roll < 0.55 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState()
							: roll < 0.72 ? Blocks.CRACKED_STONE_BRICKS.getDefaultState()
							: Blocks.STONE_BRICKS.getDefaultState();
					this.put(x, 0, z, state);
					this.floor.add(new BlockPos(x, 0, z));
				}
			}
			// No stray tiles: a floor cell with at most one floor neighbour goes (the ground shows there instead).
			this.floor.removeIf(p -> {
				int neighbours = 0;
				for (Direction d : Direction.Type.HORIZONTAL) {
					BlockState n = this.get(p.getX() + d.getOffsetX(), 0, p.getZ() + d.getOffsetZ());
					neighbours += n != null && !n.isAir() ? 1 : 0;
				}
				if (neighbours <= 1) {
					this.out.remove(BlockPos.asLong(p.getX(), 0, p.getZ()));
					return true;
				}
				return false;
			});
		}

		void dais() {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					this.put(x, 0, z, Blocks.STONE_BRICKS.getDefaultState());
					this.put(x, 1, z, x == 0 && z == 0 ? Blocks.CHISELED_STONE_BRICKS.getDefaultState()
							: this.rng.nextDouble() < 0.45 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState());
				}
			}
			this.put(ALTAR.getX(), ALTAR.getY(), ALTAR.getZ(), AncientAltar.ANCIENT_ALTAR.getDefaultState().with(AncientAltarBlock.FACING, this.facing));
			// Steps up from the front and the sides (their tall side to the dais), a slab at the back.
			for (Direction side : List.of(this.facing, this.right, this.right.getOpposite())) {
				BlockPos at = BlockPos.ORIGIN.offset(side, 2).up();
				BlockState step = (this.rng.nextDouble() < 0.5 ? Blocks.MOSSY_STONE_BRICK_STAIRS : Blocks.STONE_BRICK_STAIRS).getDefaultState()
						.with(StairsBlock.FACING, side.getOpposite());
				this.put(at, step);
			}
			BlockPos back = BlockPos.ORIGIN.offset(this.facing.getOpposite(), 2).up();
			this.put(back, Blocks.MOSSY_STONE_BRICK_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
		}

		/** On the way in: in front of the dais, within a block of the line through its middle. */
		boolean onPath(int x, int z) {
			int along = x * this.facing.getOffsetX() + z * this.facing.getOffsetZ();
			int across = x * this.right.getOffsetX() + z * this.right.getOffsetZ();
			return along >= 1 && Math.abs(across) <= 1;
		}

		void pillars() {
			int tall = this.rng.nextInt(4);
			for (int k = 0; k < 4; k++) {
				double angle = Math.PI / 4 + k * Math.PI / 2 + (this.rng.nextDouble() - 0.5) * 0.4;
				double distance = 4.2 + this.rng.nextDouble() * 0.7;
				int px = (int) Math.round(Math.cos(angle) * distance), pz = (int) Math.round(Math.sin(angle) * distance);
				int height = k == tall ? 4 : 1 + this.rng.nextInt(3);
				this.put(px, 0, pz, Blocks.STONE_BRICKS.getDefaultState());
				for (int y = 1; y <= height; y++) {
					BlockState block = y == height && k == tall ? Blocks.CHISELED_STONE_BRICKS.getDefaultState()
							: y == height ? Blocks.CRACKED_STONE_BRICKS.getDefaultState()
							: this.rng.nextDouble() < 0.6 - 0.12 * y ? Blocks.MOSSY_STONE_BRICKS.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState();
					this.put(px, y, pz, block);
				}
				// What's grown over it: leaves on the tall one and one more, vines or lichen on the rest, moss on a stub.
				if (k == tall || k == (tall + 2) % 4) {
					this.leavesOver(px, height, pz);
				} else if (this.rng.nextBoolean()) {
					this.vines(px, height, pz);
				} else {
					this.lichen(px, height, pz);
				}
				if (k != tall && height <= 2 && this.free(px, height + 1, pz)) {
					this.put(px, height + 1, pz, Blocks.MOSS_CARPET.getDefaultState());
				}
			}
		}

		/** Blue leaves on top of a pillar, spilling over the sides and hanging down them. */
		void leavesOver(int px, int top, int pz) {
			BlockState leaf = leaf();
			this.put(px, top + 1, pz, leaf);
			for (Direction d : Direction.Type.HORIZONTAL) {
				if (this.rng.nextDouble() < 0.7) {
					int x = px + d.getOffsetX(), z = pz + d.getOffsetZ();
					if (this.free(x, top + 1, z) && !this.onPath(x, z)) {
						this.put(x, top + 1, z, leaf);
						// Drooping a block down that side, now and then.
						if (top >= 2 && this.rng.nextDouble() < 0.4 && this.free(x, top, z)) {
							this.put(x, top, z, leaf);
						}
					}
				}
			}
			if (this.rng.nextBoolean()) {
				this.put(px, top + 2, pz, leaf);
			}
		}

		/** Vines down one side of a pillar from its top. */
		void vines(int px, int top, int pz) {
			Direction side = Direction.Type.HORIZONTAL.random(this.rng);
			int x = px + side.getOffsetX(), z = pz + side.getOffsetZ();
			BlockState vine = Blocks.VINE.getDefaultState().with(VineBlock.getFacingProperty(side.getOpposite()), true);
			for (int y = top; y >= Math.max(1, top - 2); y--) {
				if (this.free(x, y, z)) {
					this.put(x, y, z, vine);
				}
			}
		}

		/** Glow lichen on one side of a pillar: a faint light at the site. */
		void lichen(int px, int top, int pz) {
			Direction side = Direction.Type.HORIZONTAL.random(this.rng);
			int x = px + side.getOffsetX(), z = pz + side.getOffsetZ();
			BlockState lichen = Blocks.GLOW_LICHEN.getDefaultState().with(MultifaceGrowthBlock.getProperty(side.getOpposite()), true);
			for (int y = 1; y <= top; y++) {
				if (this.free(x, y, z) && this.rng.nextDouble() < 0.75) {
					this.put(x, y, z, lichen);
				}
			}
		}

		/** A pillar lying where it fell: three blocks along the rim, moss on it. */
		void fallenPillar() {
			for (int tries = 0; tries < 20; tries++) {
				double angle = this.rng.nextDouble() * Math.PI * 2;
				int x = (int) Math.round(Math.cos(angle) * (RADIUS - 2.5)), z = (int) Math.round(Math.sin(angle) * (RADIUS - 2.5));
				Direction along = Math.abs(Math.cos(angle)) > Math.abs(Math.sin(angle)) ? Direction.SOUTH : Direction.EAST;
				List<BlockPos> line = List.of(new BlockPos(x, 1, z), new BlockPos(x, 1, z).offset(along), new BlockPos(x, 1, z).offset(along, 2));
				if (line.stream().allMatch(p -> this.free(p.getX(), 1, p.getZ()) && this.isFloor(p.getX(), p.getZ()) && !this.onPath(p.getX(), p.getZ()))) {
					for (int i = 0; i < 3; i++) {
						BlockPos p = line.get(i);
						this.put(p, i == 0 ? Blocks.CHISELED_STONE_BRICKS.getDefaultState()
								: i == 1 ? Blocks.CRACKED_STONE_BRICKS.getDefaultState() : Blocks.MOSSY_STONE_BRICKS.getDefaultState());
						if (this.rng.nextBoolean()) {
							this.put(p.up(), Blocks.MOSS_CARPET.getDefaultState());
						}
					}
					return;
				}
			}
		}

		/** Bushes of blue leaves out toward the rim. */
		void bushes() {
			int count = 3 + this.rng.nextInt(3);
			for (int i = 0; i < count; i++) {
				BlockPos at = this.freeFloor(0.55);
				if (at == null) {
					return;
				}
				BlockState leaf = leaf();
				this.put(at.up(), leaf);
				Direction d = Direction.Type.HORIZONTAL.random(this.rng);
				if (this.free(at.getX() + d.getOffsetX(), 1, at.getZ() + d.getOffsetZ()) && this.isFloor(at.getX() + d.getOffsetX(), at.getZ() + d.getOffsetZ())
						&& !this.onPath(at.getX() + d.getOffsetX(), at.getZ() + d.getOffsetZ())) {
					this.put(at.up().offset(d), leaf);
				}
				if (this.rng.nextBoolean()) {
					this.put(at.up(2), leaf);
				}
			}
		}

		/** Calcite boulders, like the living trees' mounds, at the rim. */
		void boulders() {
			for (int i = 0; i < 2; i++) {
				BlockPos at = this.freeFloor(0.7);
				if (at == null) {
					return;
				}
				this.put(at.up(), Blocks.CALCITE.getDefaultState());
				if (this.rng.nextBoolean()) {
					this.put(at.up(2), Blocks.CALCITE.getDefaultState());
				}
			}
		}

		/** An azalea or two, on the moss. */
		void azaleas() {
			int count = 1 + this.rng.nextInt(2);
			for (int tries = 0; tries < 40 && count > 0; tries++) {
				BlockPos at = this.freeFloor(0.3);
				if (at != null && this.get(at.getX(), 0, at.getZ()).isOf(Blocks.MOSS_BLOCK)) {
					this.put(at.up(), (this.rng.nextBoolean() ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA).getDefaultState());
					count--;
				}
			}
		}

		/** Moss carpet over much of the floor, more of it toward the rim, and on the dais' corners. */
		void mossCarpet() {
			for (BlockPos p : this.floor) {
				if (this.free(p.getX(), 1, p.getZ()) && this.isFloor(p.getX(), p.getZ())
						&& this.rng.nextDouble() < 0.15 + 0.35 * this.out(p.getX(), p.getZ())) {
					this.put(p.up(), Blocks.MOSS_CARPET.getDefaultState());
				}
			}
			for (int x = -1; x <= 1; x += 2) {
				for (int z = -1; z <= 1; z += 2) {
					if (this.rng.nextDouble() < 0.5) {
						this.put(x, 2, z, Blocks.MOSS_CARPET.getDefaultState());
					}
				}
			}
		}

		/** A floor cell at least {@code out} of the way to the rim with nothing on it, off the path; null if none turns up. */
		BlockPos freeFloor(double out) {
			for (int tries = 0; tries < 40; tries++) {
				BlockPos p = this.floor.get(this.rng.nextInt(this.floor.size()));
				if (this.out(p.getX(), p.getZ()) >= out && this.free(p.getX(), 1, p.getZ()) && this.isFloor(p.getX(), p.getZ())
						&& !this.onPath(p.getX(), p.getZ()) && Math.max(Math.abs(p.getX()), Math.abs(p.getZ())) > 2) {
					return p;
				}
			}
			return null;
		}

		boolean isFloor(int x, int z) {
			BlockState state = this.get(x, 0, z);
			return state != null && !state.isAir();
		}

		boolean free(int x, int y, int z) {
			BlockState state = this.get(x, y, z);
			return state == null || state.isAir();
		}

		BlockState get(int x, int y, int z) {
			return this.out.get(BlockPos.asLong(x, y, z));
		}

		void put(int x, int y, int z, BlockState state) {
			this.out.put(BlockPos.asLong(x, y, z), state);
		}

		void put(BlockPos p, BlockState state) {
			this.put(p.getX(), p.getY(), p.getZ(), state);
		}

		static BlockState leaf() {
			return LivingTrees.LIVING_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
		}
	}
}
