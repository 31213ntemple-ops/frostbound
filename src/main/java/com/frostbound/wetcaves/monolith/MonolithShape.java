package com.frostbound.wetcaves.monolith;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChainBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;

/**
 * A monolith of the Wet Forested Caves, worked out from a seed (deterministic, so world generation can place it a
 * chunk at a time): a bastion-black tower from the floor up into the roof, inside a ring of outer walls round a
 * courtyard of magma. Relative to its middle at floor level (y 0 is the floor's top block), facing the cave's middle:
 *
 * <ul>
 *   <li><b>The tower</b> ({@link #TOWER} across, octagonal): polished blackstone bricks banded with gilded blackstone and
 *   basalt pillars at its corners, running {@code height} blocks up and {@link #INTO_ROOF} into the roof. At its foot a
 *   vault ({@link #VAULT} high) with a door facing the gate: the chest ({@code chests/monolith}) and the hoard, 3 or 4
 *   gold blocks on a dais. Slit windows glow with magma higher up.</li>
 *   <li><b>The courtyard</b>: magma round the tower out to {@link #COURTYARD}, a blackstone path from the gate to the
 *   vault's door, a walk of polished blackstone inside the wall.</li>
 *   <li><b>The outer wall</b> (radius {@link #WALL}, {@link #WALL_HEIGHT} high, crenellated, some of it crumbled), with a
 *   gate towards the cave's middle, soul campfires either side of it outside; soul lanterns on chains from the roof and
 *   on posts.</li>
 * </ul>
 * The Piglin Commanders who hold it stand in the courtyard ({@link #guardSpots}).
 */
public final class MonolithShape {
	public static final int TOWER = 9, COURTYARD = 8, WALL = 12, WALL_HEIGHT = 6, VAULT = 5, INTO_ROOF = 3, FOUNDATION = 4;
	/** Room cleared over the courtyard. */
	public static final int HEADROOM = 9;

	public final long seed;
	public final Direction facing;
	public final int height;
	/** The chest (relative). */
	public final BlockPos chest;
	private final Long2ObjectLinkedOpenHashMap<BlockState> blocks;

	private MonolithShape(long seed, Direction facing, int height, BlockPos chest, Long2ObjectLinkedOpenHashMap<BlockState> blocks) {
		this.seed = seed;
		this.facing = facing;
		this.height = height;
		this.chest = chest;
		this.blocks = blocks;
	}

	/** Every block, in placing order (air first, where it clears). */
	public void forEach(BiConsumer<BlockPos, BlockState> action) {
		this.blocks.long2ObjectEntrySet().forEach(e -> action.accept(BlockPos.fromLong(e.getLongKey()), e.getValue()));
	}

	public BlockState get(BlockPos rel) {
		return this.blocks.get(rel.asLong());
	}

	/** Where its commanders stand (relative): in the courtyard either side of the path. */
	public List<BlockPos> guardSpots() {
		Direction side = this.facing.rotateYClockwise();
		BlockPos front = BlockPos.ORIGIN.offset(this.facing, 6).up();
		return List.of(front.offset(side, 3), front.offset(side, -3));
	}

	/** The spots the gold blocks are on (relative). */
	public List<BlockPos> hoard() {
		List<BlockPos> out = new ArrayList<>();
		this.forEach((pos, state) -> {
			if (state.isOf(Blocks.GOLD_BLOCK)) {
				out.add(pos.toImmutable());
			}
		});
		return out;
	}

	/** {@code height}: from the floor to the roof over its middle. */
	public static MonolithShape generate(long seed, Direction facing, int height) {
		return new Builder(seed, facing, Math.max(12, height)).build();
	}

	private static final class Builder {
		private final long seed;
		private final Random random;
		private final Direction facing;
		private final int height;
		private final Long2ObjectLinkedOpenHashMap<BlockState> blocks = new Long2ObjectLinkedOpenHashMap<>();
		private BlockPos chest = BlockPos.ORIGIN;

		Builder(long seed, Direction facing, int height) {
			this.seed = seed;
			this.random = new Random(seed);
			this.facing = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
			this.height = height;
		}

		private void set(int x, int y, int z, BlockState state) {
			this.blocks.put(BlockPos.asLong(x, y, z), state);
		}

		/** Local (right, up, forward: towards the gate) to relative x, y, z. */
		private BlockPos local(int right, int up, int forward) {
			Direction r = this.facing.rotateYClockwise();
			return new BlockPos(r.getOffsetX() * right + this.facing.getOffsetX() * forward, up,
					r.getOffsetZ() * right + this.facing.getOffsetZ() * forward);
		}

		private void setLocal(int right, int up, int forward, BlockState state) {
			BlockPos p = local(right, up, forward);
			set(p.getX(), p.getY(), p.getZ(), state);
		}

		/** Octagon "radius" of the tower at (x, z): the larger of the box and the cut corners. */
		private static double towerDistance(int x, int z) {
			return Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) * 0.72);
		}

		MonolithShape build() {
			int half = TOWER / 2;
			BlockState bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
			BlockState cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.getDefaultState();
			BlockState gilded = Blocks.GILDED_BLACKSTONE.getDefaultState();
			BlockState blackstone = Blocks.BLACKSTONE.getDefaultState();
			BlockState polished = Blocks.POLISHED_BLACKSTONE.getDefaultState();
			BlockState basalt = Blocks.POLISHED_BASALT.getDefaultState();
			BlockState air = Blocks.AIR.getDefaultState();

			// Clear the space inside the wall first.
			for (int x = -WALL; x <= WALL; x++) {
				for (int z = -WALL; z <= WALL; z++) {
					if (x * x + z * z <= WALL * WALL) {
						for (int y = 1; y <= HEADROOM; y++) {
							set(x, y, z, air);
						}
					}
				}
			}
			// Foundation and floor: magma in the courtyard, polished walk inside the wall.
			for (int x = -WALL - 1; x <= WALL + 1; x++) {
				for (int z = -WALL - 1; z <= WALL + 1; z++) {
					double d = Math.sqrt(x * x + z * z);
					if (d > WALL + 0.9) {
						continue;
					}
					for (int y = -FOUNDATION; y < 0; y++) {
						set(x, y, z, blackstone);
					}
					BlockState floor = d <= COURTYARD ? Blocks.MAGMA_BLOCK.getDefaultState() : polished;
					if (d > COURTYARD && d <= COURTYARD + 0.9) {
						floor = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
					}
					set(x, 0, z, floor);
				}
			}
			// The path from the gate to the vault's door.
			for (int f = half; f <= WALL + 1; f++) {
				for (int r = -1; r <= 1; r++) {
					setLocal(r, 0, f, r == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState() : blackstone);
				}
			}

			// The outer wall: crenellated, crumbled here and there, a gate.
			for (int x = -WALL - 1; x <= WALL + 1; x++) {
				for (int z = -WALL - 1; z <= WALL + 1; z++) {
					double d = Math.sqrt(x * x + z * z);
					if (d < WALL - 0.5 || d > WALL + 0.9) {
						continue;
					}
					int top = WALL_HEIGHT;
					// A crumbled stretch: lower, by a slow wave round the ring.
					double angle = Math.atan2(z, x);
					double crumble = Math.sin(angle * 3 + (this.seed & 15)) + Math.sin(angle * 7 + ((this.seed >> 4) & 15)) * 0.5;
					if (crumble > 1.05) {
						top -= 2 + (int) ((crumble - 1.05) * 4);
					}
					for (int y = 1; y <= top; y++) {
						int h = (x * 31 + y * 17 + z * 7) & 15;
						set(x, y, z, y == 3 ? gilded : h < 3 ? cracked : h == 3 ? blackstone : bricks);
					}
					if (top == WALL_HEIGHT && ((x + z) & 1) == 0) {
						set(x, top + 1, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL.getDefaultState());
					}
				}
			}
			// The gate: three wide, four high, a gilded lintel.
			for (int w = WALL - 1; w <= WALL + 1; w++) {
				for (int r = -1; r <= 1; r++) {
					for (int y = 1; y <= 4; y++) {
						setLocal(r, y, w, air);
					}
					setLocal(r, 5, w, gilded);
				}
				setLocal(-2, 5, w, Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
				setLocal(2, 5, w, Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
			}

			// The tower: octagonal, banded, basalt at its corners, up into the roof.
			int top = this.height + INTO_ROOF;
			for (int x = -half; x <= half; x++) {
				for (int z = -half; z <= half; z++) {
					double d = towerDistance(x, z);
					if (d > half + 0.01) {
						continue;
					}
					boolean shell = d > half - 1.01;
					boolean corner = Math.abs(x) == Math.abs(z) || (Math.abs(x) + Math.abs(z)) * 0.72 >= half - 0.3 && Math.abs(Math.abs(x) - Math.abs(z)) <= 1;
					for (int y = 1; y <= top; y++) {
						BlockState state;
						if (y <= VAULT && !shell) {
							state = air;
						} else if (y == VAULT + 1 && !shell) {
							state = polished;
						} else if (shell && corner && y > 1) {
							state = basalt;
						} else if (y % 9 == 0) {
							state = gilded;
						} else {
							int h = (x * 13 + y * 7 + z * 29) & 31;
							state = h == 0 ? cracked : h == 1 ? gilded : h < 5 ? Blocks.BLACKSTONE.getDefaultState() : bricks;
						}
						set(x, y, z, state);
					}
				}
			}
			// Slit windows glowing with magma, on each side, every so often up the tower.
			for (Direction side : Direction.Type.HORIZONTAL) {
				for (int y = VAULT + 6; y < this.height - 3; y += 7) {
					BlockPos p = BlockPos.ORIGIN.offset(side, half);
					set(p.getX(), y, p.getZ(), Blocks.MAGMA_BLOCK.getDefaultState());
					set(p.getX(), y + 1, p.getZ(), Blocks.MAGMA_BLOCK.getDefaultState());
				}
			}
			// The vault's door facing the gate, its floor, the dais with the hoard, the chest.
			for (int y = 1; y <= 3; y++) {
				setLocal(0, y, half, air);
			}
			setLocal(0, 4, half, gilded);
			for (int x = -half + 1; x <= half - 1; x++) {
				for (int z = -half + 1; z <= half - 1; z++) {
					if (towerDistance(x, z) <= half - 1.01) {
						set(x, 0, z, Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
					}
				}
			}
			int gold = 3 + this.random.nextInt(2);
			int[][] hoard = {{-1, -2}, {1, -2}, {0, -2}, {0, -3}};
			for (int i = 0; i < hoard.length; i++) {
				setLocal(hoard[i][0], 1, hoard[i][1], i < gold ? Blocks.GOLD_BLOCK.getDefaultState() : gilded);
			}
			setLocal(-2, 1, -1, Blocks.POLISHED_BLACKSTONE_STAIRS.getDefaultState().with(StairsBlock.FACING, this.facing.rotateYCounterclockwise())
					.with(StairsBlock.HALF, BlockHalf.BOTTOM));
			setLocal(2, 1, -1, Blocks.POLISHED_BLACKSTONE_STAIRS.getDefaultState().with(StairsBlock.FACING, this.facing.rotateYClockwise())
					.with(StairsBlock.HALF, BlockHalf.BOTTOM));
			this.chest = local(2, 1, 1);
			setLocal(2, 1, 1, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, this.facing.rotateYCounterclockwise()));
			setLocal(0, VAULT, 0, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));

			// Soul lanterns on posts in the courtyard, and on chains hanging off the tower.
			Direction right = this.facing.rotateYClockwise();
			for (int sign = -1; sign <= 1; sign += 2) {
				BlockPos post = BlockPos.ORIGIN.offset(this.facing, WALL - 3).offset(right, 3 * sign);
				set(post.getX(), 0, post.getZ(), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
				set(post.getX(), 1, post.getZ(), Blocks.POLISHED_BLACKSTONE_WALL.getDefaultState());
				set(post.getX(), 2, post.getZ(), Blocks.POLISHED_BLACKSTONE_WALL.getDefaultState());
				set(post.getX(), 3, post.getZ(), Blocks.SOUL_LANTERN.getDefaultState());
			}
			// Soul fire either side of the gate, outside: what you see of a monolith from across the dark.
			for (int sign = -1; sign <= 1; sign += 2) {
				for (int y = -2; y <= 0; y++) {
					setLocal(3 * sign, y, WALL + 2, y == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState() : blackstone);
				}
				setLocal(3 * sign, 1, WALL + 2, Blocks.SOUL_CAMPFIRE.getDefaultState()
						.with(net.minecraft.block.CampfireBlock.FACING, this.facing).with(net.minecraft.block.CampfireBlock.SIGNAL_FIRE, false));
				for (int y = 2; y <= 4; y++) {
					setLocal(3 * sign, y, WALL + 2, air);
				}
			}
			for (Direction side : Direction.Type.HORIZONTAL) {
				BlockPos p = BlockPos.ORIGIN.offset(side, half + 1).offset(side.rotateYClockwise(), 2);
				int bottom = WALL_HEIGHT + 3 + this.random.nextInt(4);
				for (int y = bottom + 1; y <= bottom + 3; y++) {
					set(p.getX(), y, p.getZ(), Blocks.CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.Y));
				}
				set(p.getX(), bottom, p.getZ(), Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
				set(p.getX(), bottom + 4, p.getZ(), gilded);
			}
			return new MonolithShape(this.seed, this.facing, this.height, this.chest, this.blocks);
		}
	}
}
