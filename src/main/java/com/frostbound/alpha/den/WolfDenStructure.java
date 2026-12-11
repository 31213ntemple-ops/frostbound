package com.frostbound.alpha.den;

import com.mojang.serialization.MapCodec;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The den's structure type ({@code frostbound:wolf_den}): one {@link WolfDenPiece}, its floor at the ground's average
 * height. Dens are placed in rings round spawn ({@link DenRingsPlacement}), so each one counts: rather than give up on
 * steep ground or water, it looks round its chunk (up to {@link #MAX_SHIFT} blocks, nearest first) for a spot level
 * enough ({@link #MAX_SLOPE}), above sea level and in one of its biomes, so the den always has an arena to fight in.
 * Only where there's none at all (open sea) is it left out.
 */
public class WolfDenStructure extends Structure {
	public static final MapCodec<WolfDenStructure> CODEC = createCodec(WolfDenStructure::new);
	/** Most the ground may rise or fall across the den before it isn't built there. */
	private static final int MAX_SLOPE = 8;
	/**
	 * How far from its chunk's middle a den may move to find level ground: in 8-block steps out to {@link #NEAR_SHIFT},
	 * 16-block ones beyond (rough terrain, Tectonic's mountains). The den (radius 19) stays well inside the 8 chunks a
	 * structure may reach from its start.
	 */
	public static final int MAX_SHIFT = 96;
	static final int NEAR_SHIFT = 48;

	public WolfDenStructure(Config config) {
		super(config);
	}

	@Override
	protected Optional<StructurePosition> getStructurePosition(Context context) {
		ChunkPos chunk = context.chunkPos();
		Optional<BlockPos> spot = findSpot(context, chunk.getCenterX(), chunk.getCenterZ());
		if (spot.isEmpty()) {
			return Optional.empty();
		}
		BlockPos center = spot.get();
		long seed = context.random().nextLong();
		return Optional.of(new StructurePosition(center, collector -> collector.addPiece(new WolfDenPiece(center, seed))));
	}

	/** The nearest spot to (x, z), within {@link #MAX_SHIFT}, where a den fits; its floor's height as y. */
	public static Optional<BlockPos> findSpot(Context context, int x, int z) {
		Map<Long, Integer> heights = new HashMap<>();
		List<int[]> offsets = new ArrayList<>();
		for (int dx = -MAX_SHIFT; dx <= MAX_SHIFT; dx += 8) {
			for (int dz = -MAX_SHIFT; dz <= MAX_SHIFT; dz += 8) {
				int sq = dx * dx + dz * dz;
				boolean near = sq <= NEAR_SHIFT * NEAR_SHIFT;
				if (sq <= MAX_SHIFT * MAX_SHIFT && (near || (dx % 16 == 0 && dz % 16 == 0))) {
					offsets.add(new int[] {dx, dz});
				}
			}
		}
		offsets.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
		for (int[] o : offsets) {
			BlockPos spot = fits(context, x + o[0], z + o[1], heights);
			if (spot != null) {
				return Optional.of(spot);
			}
		}
		return Optional.empty();
	}

	/** The den's centre at (x, z) if the ground there is level enough, above sea level and a den biome; else null. */
	private static BlockPos fits(Context context, int x, int z, Map<Long, Integer> heights) {
		// The centre and eight points round the wall.
		int r = (int) WolfDenLayout.EDGE - 2;
		int d = (int) Math.round(r * 0.7);
		int[][] points = {{0, 0}, {-r, 0}, {r, 0}, {0, -r}, {0, r}, {-d, -d}, {d, -d}, {-d, d}, {d, d}};
		int min = Integer.MAX_VALUE;
		int max = Integer.MIN_VALUE;
		int sum = 0;
		for (int[] p : points) {
			int px = x + p[0], pz = z + p[1];
			int h = heights.computeIfAbsent(((long) px << 32) | (pz & 0xFFFFFFFFL), k -> height(context, px, pz));
			min = Math.min(min, h);
			max = Math.max(max, h);
			sum += h;
			if (max - min > MAX_SLOPE) {
				return null;
			}
		}
		int floor = Math.round(sum / (float) points.length);
		if (floor < context.chunkGenerator().getSeaLevel()) {
			return null;
		}
		BlockPos center = new BlockPos(x, floor, z);
		RegistryEntry<Biome> biome = context.biomeSource().getBiome(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(floor),
				BiomeCoords.fromBlock(z), context.noiseConfig().getMultiNoiseSampler());
		return context.biomePredicate().test(biome) ? center : null;
	}

	private static int height(Context context, int x, int z) {
		return context.chunkGenerator().getHeightInGround(x, z, Heightmap.Type.WORLD_SURFACE_WG, context.world(), context.noiseConfig());
	}

	@Override
	public StructureType<?> getType() {
		return WolfDens.STRUCTURE_TYPE;
	}
}
