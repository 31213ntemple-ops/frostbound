package com.frostbound.drycaves;

import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LanternBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Carves the Dry Forested Caves' cavern out of one chunk and dresses it ({@code frostbound:dry_cavern}, the
 * biome's first feature, so everything after it finds the cavern already there). Only writes inside its own
 * chunk, plus the rock right beside it where it seals off water and lava.
 *
 * <ul>
 *   <li><b>Floor:</b> sand and red sand in soft patches, two deep, on three of sandstone (so it never falls
 *   into a cave below). Froglight veins wind through it and the slopes, set flush into the floor
 *   ({@link CavernShape#vein}).</li>
 *   <li><b>Slopes and walls:</b> layered rock, bands of terracotta in savanna colours ({@link #STRATA}, undulating
 *   with {@link CavernShape#stratum}) like an eroded mesa. Gentle slopes and terrace shelves are topped with podzol
 *   and coarse dirt; steep risers show the bare bands. The rock round the cavern gets a skin of the same bands two
 *   blocks deep, and so does the roof where it curves down to meet the slopes.</li>
 *   <li><b>Roof:</b> a crust of rooted dirt (in patches, the rest stone) with hanging roots under it,
 *   froglights set into it, and chains hanging down at different lengths with a lantern on the end.</li>
 * </ul>
 */
public class DryCavernFeature extends Feature<DefaultFeatureConfig> {
	public static final double ROOT_CHANCE = 0.35, FROGLIGHT_CHANCE = 0.02, CHAIN_CHANCE = 0.022;
	public static final int MAX_CHAIN = 8;
	/** The layered rock, bottom to top of one repeat (thick and thin bands, like the badlands). */
	public static final BlockState[] STRATA = strata(
			Blocks.TERRACOTTA, 2, Blocks.ORANGE_TERRACOTTA, 3, Blocks.BROWN_TERRACOTTA, 1, Blocks.ORANGE_TERRACOTTA, 1,
			Blocks.YELLOW_TERRACOTTA, 2, Blocks.TERRACOTTA, 1, Blocks.RED_TERRACOTTA, 2, Blocks.WHITE_TERRACOTTA, 1,
			Blocks.ORANGE_TERRACOTTA, 2, Blocks.LIGHT_GRAY_TERRACOTTA, 1, Blocks.BROWN_TERRACOTTA, 2, Blocks.TERRACOTTA, 2,
			Blocks.RED_TERRACOTTA, 1);
	/** How far into the rock round the cavern its skin of bands goes. */
	static final int SKIN = 2;
	/** Where the roof is this far across the slopes (curving down), it's banded too. */
	static final double BANDED_ROOF = 0.6;

	public DryCavernFeature(Codec<DefaultFeatureConfig> codec) {
		super(codec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		if (!DryCaves.generates()) {
			return false;
		}
		StructureWorldAccess world = context.getWorld();
		return carve(world, new ChunkPos(context.getOrigin()), CavernShape.of(world, context.getGenerator()), context.getRandom()) > 0;
	}

	/** Carves and dresses the cavern in one chunk. Returns how many columns were opened. */
	public static int carve(StructureWorldAccess world, ChunkPos chunk, CavernShape shape, Random random) {
		int x0 = chunk.getStartX(), z0 = chunk.getStartZ();
		if (nowhereNear(shape, x0, z0)) {
			return 0;
		}
		// The chunk's columns and, once it has any open, a border of SKIN round it (for slopes and the walls' skin).
		Grid grid = new Grid(shape, x0, z0);
		BlockPos.Mutable pos = new BlockPos.Mutable();
		int opened = 0;
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				opened += grid.get(dx, dz).isOpen() ? 1 : 0;
			}
		}
		if (opened == 0) {
			return 0;
		}
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				CavernShape.Column c = grid.get(dx, dz);
				if (c.isOpen()) {
					hollow(world, shape, x0 + dx, z0 + dz, c, grid.drop(dx, dz), pos);
				} else {
					skin(world, shape, grid, x0 + dx, z0 + dz, dx, dz, pos);
				}
			}
		}
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				CavernShape.Column c = grid.get(dx, dz);
				if (c.isOpen()) {
					seal(world, grid, x0, z0, dx, dz, c, pos);
					decorate(world, shape, x0 + dx, z0 + dz, c, random, pos);
				}
			}
		}
		return opened;
	}

	/** The columns of a chunk and SKIN blocks round it, worked out as they're asked for. */
	static final class Grid {
		private final CavernShape shape;
		private final int x0, z0;
		private final CavernShape.Column[] columns = new CavernShape.Column[(16 + 2 * SKIN) * (16 + 2 * SKIN)];

		Grid(CavernShape shape, int x0, int z0) {
			this.shape = shape;
			this.x0 = x0;
			this.z0 = z0;
		}

		/** The column at ({@code dx}, {@code dz}) from the chunk's corner, -SKIN to 15 + SKIN. */
		CavernShape.Column get(int dx, int dz) {
			int i = (dx + SKIN) * (16 + 2 * SKIN) + dz + SKIN;
			CavernShape.Column c = this.columns[i];
			if (c == null) {
				c = this.shape.column(this.x0 + dx, this.z0 + dz);
				this.columns[i] = c;
			}
			return c;
		}

		/** How far the floor drops to its lowest open neighbour (0 if none is lower): a steep riser at 2 or more. */
		int drop(int dx, int dz) {
			CavernShape.Column c = get(dx, dz);
			int drop = 0;
			for (int[] side : SIDES) {
				CavernShape.Column n = get(dx + side[0], dz + side[1]);
				if (n.isOpen()) {
					drop = Math.max(drop, c.floor() - n.floor());
				}
			}
			return drop;
		}
	}

	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/**
	 * Openness never jumps: if none of nine spots across the chunk has any of the biome within reach, no column
	 * in it can be open (each column is within 6 blocks of one of them).
	 */
	private static boolean nowhereNear(CavernShape shape, int x0, int z0) {
		for (int dx = 0; dx <= 15; dx += 7) {
			for (int dz = 0; dz <= 15; dz += 7) {
				if (shape.openness(x0 + Math.min(dx, 15), z0 + Math.min(dz, 15)) > 0) {
					return false;
				}
			}
		}
		return true;
	}

	private static void hollow(StructureWorldAccess world, CavernShape shape, int x, int z, CavernShape.Column c, int drop,
			BlockPos.Mutable pos) {
		int floor = c.floor(), ceiling = c.ceiling();
		int ground = floor - c.rise();
		boolean red = shape.isRedSand(x, z);
		// The ground under the floor.
		if (c.tier() == CavernShape.Tier.FLOOR) {
			BlockState sand = red ? Blocks.RED_SAND.getDefaultState() : Blocks.SAND.getDefaultState();
			BlockState stone = red ? Blocks.RED_SANDSTONE.getDefaultState() : Blocks.SANDSTONE.getDefaultState();
			set(world, pos.set(x, floor, z), sand);
			set(world, pos.set(x, floor - 1, z), sand);
			for (int y = floor - 2; y >= floor - 4; y--) {
				set(world, pos.set(x, y, z), stone);
			}
		} else {
			// Slopes: layered rock all the way down (so their sides show the bands), topped with soil unless steep.
			boolean steep = drop >= 2;
			int y = floor;
			if (!steep) {
				set(world, pos.set(x, y--, z), red ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.PODZOL.getDefaultState());
				set(world, pos.set(x, y--, z), Blocks.DIRT.getDefaultState());
			}
			for (; y >= ground - 3; y--) {
				set(world, pos.set(x, y, z), band(shape, x, y, z));
			}
		}
		// Froglight veins, set into the floor's top (main floor and slopes alike).
		CavernShape.Vein vein = shape.vein(x, z);
		if (vein != CavernShape.Vein.NONE) {
			set(world, pos.set(x, floor, z), (switch (vein) {
				case OCHRE -> Blocks.OCHRE_FROGLIGHT;
				case PEARLESCENT -> Blocks.PEARLESCENT_FROGLIGHT;
				default -> Blocks.VERDANT_FROGLIGHT;
			}).getDefaultState());
		}
		// The room.
		BlockState air = Blocks.AIR.getDefaultState();
		for (int y = floor + 1; y <= ceiling; y++) {
			if (!world.getBlockState(pos.set(x, y, z)).isAir()) {
				set(world, pos, air);
			}
		}
		// The roof: rooted dirt where roots come through; banded where it curves down to the slopes; else solid rock
		// above whatever cave was there.
		boolean roots = shape.hasRoots(x, z);
		boolean banded = c.edge() >= BANDED_ROOF;
		for (int y = ceiling + 1; y <= ceiling + 3; y++) {
			if (roots && y <= ceiling + 2) {
				set(world, pos.set(x, y, z), Blocks.ROOTED_DIRT.getDefaultState());
			} else if (banded) {
				set(world, pos.set(x, y, z), band(shape, x, y, z));
			} else {
				fillIfOpen(world, pos.set(x, y, z), rock(y));
			}
		}
	}

	/**
	 * A rock column within SKIN of the cavern: its stone, from under the nearby floors to over the nearby roofs,
	 * becomes the layered rock, so the walls show the same bands as the slopes.
	 */
	private static void skin(StructureWorldAccess world, CavernShape shape, Grid grid, int x, int z, int dx, int dz, BlockPos.Mutable pos) {
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
		for (int ox = -SKIN; ox <= SKIN; ox++) {
			for (int oz = -SKIN; oz <= SKIN; oz++) {
				CavernShape.Column n = grid.get(dx + ox, dz + oz);
				if (n.isOpen()) {
					low = Math.min(low, n.floor() - n.rise() - 3);
					high = Math.max(high, n.ceiling() + 3);
				}
			}
		}
		for (int y = low; y <= high; y++) {
			if (world.getBlockState(pos.set(x, y, z)).isIn(BlockTags.BASE_STONE_OVERWORLD)) {
				set(world, pos, band(shape, x, y, z));
			}
		}
	}

	/** The layered rock at a spot. */
	public static BlockState band(CavernShape shape, int x, int y, int z) {
		return STRATA[Math.floorMod(shape.stratum(x, y, z), STRATA.length)];
	}

	private static BlockState[] strata(Object... blocksAndThickness) {
		java.util.List<BlockState> list = new java.util.ArrayList<>();
		for (int i = 0; i < blocksAndThickness.length; i += 2) {
			for (int n = 0; n < (Integer) blocksAndThickness[i + 1]; n++) {
				list.add(((Block) blocksAndThickness[i]).getDefaultState());
			}
		}
		return list.toArray(BlockState[]::new);
	}

	/** Water or lava in the rock right beside the room would pour in: turned to stone. */
	private static void seal(StructureWorldAccess world, Grid grid, int x0, int z0, int dx, int dz,
			CavernShape.Column c, BlockPos.Mutable pos) {
		for (int[] side : SIDES) {
			int nx = dx + side[0], nz = dz + side[1];
			if (nx >= 0 && nx < 16 && nz >= 0 && nz < 16 && grid.get(nx, nz).isOpen()) {
				continue;
			}
			for (int y = c.floor() - 1; y <= c.ceiling() + 1; y++) {
				pos.set(x0 + nx, y, z0 + nz);
				if (!world.getFluidState(pos).isEmpty()) {
					set(world, pos, rock(y));
				}
			}
		}
	}

	private static void decorate(StructureWorldAccess world, CavernShape shape, int x, int z, CavernShape.Column c, Random random,
			BlockPos.Mutable pos) {
		int ceiling = c.ceiling();
		if (!world.getBlockState(pos.set(x, ceiling + 1, z)).isOpaqueFullCube(world, pos)) {
			return;
		}
		double roll = random.nextDouble();
		if (roll < FROGLIGHT_CHANCE) {
			double kind = random.nextDouble();
			set(world, pos.set(x, ceiling + 1, z), (kind < 0.6 ? Blocks.OCHRE_FROGLIGHT : kind < 0.85 ? Blocks.PEARLESCENT_FROGLIGHT
					: Blocks.VERDANT_FROGLIGHT).getDefaultState());
			return;
		}
		roll -= FROGLIGHT_CHANCE;
		if (roll < CHAIN_CHANCE && c.tier() == CavernShape.Tier.FLOOR && c.room() >= 10) {
			int length = 1 + random.nextInt(Math.min(MAX_CHAIN, c.room() - 6));
			for (int i = 0; i < length; i++) {
				set(world, pos.set(x, ceiling - i, z), Blocks.CHAIN.getDefaultState());
			}
			set(world, pos.set(x, ceiling - length, z), Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
			return;
		}
		if (shape.hasRoots(x, z) && random.nextDouble() < ROOT_CHANCE) {
			set(world, pos.set(x, ceiling, z), Blocks.HANGING_ROOTS.getDefaultState());
		}
	}

	/** The rock round it: deepslate below y 0 (where the cavern is), stone above, like the world's own. */
	static BlockState rock(int y) {
		return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).getDefaultState();
	}

	private static void fillIfOpen(StructureWorldAccess world, BlockPos pos, BlockState state) {
		BlockState there = world.getBlockState(pos);
		if (there.isAir() || !there.getFluidState().isEmpty()) {
			set(world, pos, state);
		}
	}

	private static void set(StructureWorldAccess world, BlockPos pos, BlockState state) {
		world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
	}
}
