package com.frostbound.wetcaves.gen;

import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CaveVines;
import net.minecraft.block.CaveVinesHeadBlock;
import net.minecraft.block.GlowLichenBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Carves a Wet Forested Cave out of one chunk and dresses it ({@code frostbound:wet_cavern}, the biome's first
 * feature). Only writes in its own chunk, plus the rock right beside it where it seals off water and lava.
 *
 * <ul>
 *   <li><b>Floor:</b> soil three deep over the rock. Round the monoliths (the jungle) grass with moss, mud and rooted
 *   dirt in soft patches; elsewhere (the dark oak wood) grass with podzol, moss and coarse dirt. The slopes up to the
 *   wall are moss over mossy stone.</li>
 *   <li><b>Roof:</b> a skin of rooted dirt and moss in patches, the rest the cave's rock: hanging roots, glow berry
 *   vines, glow lichen and shroomlights set in it, and the odd spore blossom.</li>
 * </ul>
 * Everything is read from {@link WetCavernShape}, so it lines up across chunks.
 */
public class WetCavernFeature extends Feature<DefaultFeatureConfig> {
	public static final double SHROOMLIGHT_CHANCE = 0.012, VINE_CHANCE = 0.02, BLOSSOM_CHANCE = 0.002, ROOT_CHANCE = 0.3, LICHEN_CHANCE = 0.04;
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	public WetCavernFeature(Codec<DefaultFeatureConfig> codec) {
		super(codec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		if (!WetCavesBiome.generates()) {
			return false;
		}
		StructureWorldAccess world = context.getWorld();
		WetCavernShape shape = WetCavernShape.of(context.getGenerator().getBiomeSource(),
				world.toServerWorld().getChunkManager().getNoiseConfig().getMultiNoiseSampler());
		return carve(world, new ChunkPos(context.getOrigin()), shape, context.getRandom()) > 0;
	}

	/** Carves and dresses the cave in one chunk; returns how many columns were opened. */
	public static int carve(StructureWorldAccess world, ChunkPos chunk, WetCavernShape shape, Random random) {
		int x0 = chunk.getStartX(), z0 = chunk.getStartZ();
		WetCavernShape.Cave cave = shape.caveAt(x0 + 8, z0 + 8);
		if (cave == null || Math.hypot(x0 + 8 - cave.x(), z0 + 8 - cave.z()) > cave.radius() * 1.15 + 12) {
			return 0;
		}
		return carve(world, chunk, cave, random);
	}

	/** Carves {@code cave} where it reaches into {@code chunk}. */
	public static int carve(StructureWorldAccess world, ChunkPos chunk, WetCavernShape.Cave cave, Random random) {
		int x0 = chunk.getStartX(), z0 = chunk.getStartZ();
		WetCavernShape.Column[] columns = new WetCavernShape.Column[18 * 18];
		int opened = 0;
		for (int dx = -1; dx <= 16; dx++) {
			for (int dz = -1; dz <= 16; dz++) {
				WetCavernShape.Column c = WetCavernShape.column(cave, x0 + dx, z0 + dz);
				columns[(dx + 1) * 18 + dz + 1] = c;
				if (c.open() && dx >= 0 && dx < 16 && dz >= 0 && dz < 16) {
					opened++;
				}
			}
		}
		if (opened == 0) {
			return 0;
		}
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				WetCavernShape.Column c = columns[(dx + 1) * 18 + dz + 1];
				if (c.open()) {
					hollow(world, cave, x0 + dx, z0 + dz, c, pos);
				}
			}
		}
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				WetCavernShape.Column c = columns[(dx + 1) * 18 + dz + 1];
				if (!c.open()) {
					continue;
				}
				for (int[] side : SIDES) {
					int nx = dx + side[0], nz = dz + side[1];
					if (columns[(nx + 1) * 18 + nz + 1].open() && nx >= 0 && nx < 16 && nz >= 0 && nz < 16) {
						continue;
					}
					for (int y = c.floor() - 3; y <= c.ceiling() + 1; y++) {
						pos.set(x0 + nx, y, z0 + nz);
						if (!world.getFluidState(pos).isEmpty()) {
							set(world, pos, rock(y));
						}
					}
				}
				decorate(world, cave, x0 + dx, z0 + dz, c, random, pos);
			}
		}
		return opened;
	}

	private static void hollow(StructureWorldAccess world, WetCavernShape.Cave cave, int x, int z, WetCavernShape.Column c, BlockPos.Mutable pos) {
		int floor = c.floor(), ceiling = c.ceiling();
		BlockState top = ground(cave, x, z, c);
		boolean slope = c.edge() > WetCavernShape.SLOPE_START;
		set(world, pos.set(x, floor, z), top);
		for (int y = floor - 1; y >= floor - 3; y--) {
			set(world, pos.set(x, y, z), slope ? (y == floor - 1 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE).getDefaultState()
					: top.isOf(Blocks.MUD) ? Blocks.MUD.getDefaultState() : Blocks.DIRT.getDefaultState());
		}
		BlockState air = Blocks.AIR.getDefaultState();
		for (int y = floor + 1; y <= ceiling; y++) {
			if (!world.getBlockState(pos.set(x, y, z)).isAir()) {
				set(world, pos, air);
			}
		}
		// The roof: a skin of rooted dirt and moss in patches, else whatever rock, made whole.
		double skin = patch(cave.seed() ^ 0x5C1A, x, z, 11);
		for (int y = ceiling + 1; y <= ceiling + 3; y++) {
			pos.set(x, y, z);
			if (skin > 0.62 && y <= ceiling + 2) {
				set(world, pos, Blocks.ROOTED_DIRT.getDefaultState());
			} else if (skin < 0.3 && y == ceiling + 1) {
				set(world, pos, Blocks.MOSS_BLOCK.getDefaultState());
			} else {
				BlockState there = world.getBlockState(pos);
				if (there.isAir() || !there.getFluidState().isEmpty()) {
					set(world, pos, rock(y));
				}
			}
		}
	}

	/** The floor's top block at a spot. */
	public static BlockState ground(WetCavernShape.Cave cave, int x, int z, WetCavernShape.Column c) {
		if (c.edge() > WetCavernShape.SLOPE_START) {
			return patch(cave.seed() ^ 0x510E, x, z, 6) < 0.3 ? Blocks.MOSSY_COBBLESTONE.getDefaultState() : Blocks.MOSS_BLOCK.getDefaultState();
		}
		double a = patch(cave.seed() ^ 0xA11, x, z, 9), b = patch(cave.seed() ^ 0xB22, x, z, 5);
		if (WetCavernShape.isJungle(cave, x, z)) {
			if (a > 0.72) {
				return Blocks.MUD.getDefaultState();
			}
			if (b > 0.7) {
				return Blocks.MOSS_BLOCK.getDefaultState();
			}
			return a < 0.18 ? Blocks.ROOTED_DIRT.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState();
		}
		if (a > 0.7) {
			return Blocks.PODZOL.getDefaultState();
		}
		if (b > 0.74) {
			return Blocks.MOSS_BLOCK.getDefaultState();
		}
		return a < 0.15 ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState();
	}

	private static void decorate(StructureWorldAccess world, WetCavernShape.Cave cave, int x, int z, WetCavernShape.Column c, Random random,
			BlockPos.Mutable pos) {
		int ceiling = c.ceiling();
		BlockState roof = world.getBlockState(pos.set(x, ceiling + 1, z));
		if (!roof.isOpaqueFullCube(world, pos)) {
			return;
		}
		double roll = random.nextDouble();
		if ((roll -= SHROOMLIGHT_CHANCE) < 0) {
			set(world, pos, Blocks.SHROOMLIGHT.getDefaultState());
		} else if ((roll -= VINE_CHANCE) < 0 && c.room() > 8) {
			int length = 2 + random.nextInt(Math.min(10, c.room() - 6));
			for (int i = 0; i < length; i++) {
				boolean end = i == length - 1;
				BlockState vine = (end ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).getDefaultState()
						.with(CaveVines.BERRIES, random.nextFloat() < 0.35f);
				if (end) {
					vine = vine.with(CaveVinesHeadBlock.AGE, 25);
				}
				set(world, pos.set(x, ceiling - i, z), vine);
			}
		} else if ((roll -= BLOSSOM_CHANCE) < 0 && c.room() > 12) {
			set(world, pos.set(x, ceiling, z), Blocks.SPORE_BLOSSOM.getDefaultState());
		} else if (roof.isOf(Blocks.ROOTED_DIRT) && random.nextDouble() < ROOT_CHANCE) {
			set(world, pos.set(x, ceiling, z), Blocks.HANGING_ROOTS.getDefaultState());
		} else if (random.nextDouble() < LICHEN_CHANCE) {
			set(world, pos.set(x, ceiling, z), Blocks.GLOW_LICHEN.getDefaultState().with(GlowLichenBlock.getProperty(net.minecraft.util.math.Direction.UP), true));
		}
	}

	/** A soft 0..1 value noise, {@code scale} blocks across its blobs. */
	public static double patch(long seed, int x, int z, double scale) {
		double fx = x / scale, fz = z / scale;
		int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
		double tx = smooth(fx - ix), tz = smooth(fz - iz);
		double a = hash(seed, ix, iz), b = hash(seed, ix + 1, iz), c = hash(seed, ix, iz + 1), d = hash(seed, ix + 1, iz + 1);
		return (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * tz;
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}

	static double hash(long seed, int x, int z) {
		long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
		h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		return ((h ^ (h >>> 33)) >>> 11) / (double) (1L << 53);
	}

	static BlockState rock(int y) {
		return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).getDefaultState();
	}

	private static void set(StructureWorldAccess world, BlockPos pos, BlockState state) {
		world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
	}
}
