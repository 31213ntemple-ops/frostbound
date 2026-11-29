package com.frostbound.drycaves;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;

/**
 * Makes the Dry Forested Caves biome exactly the cavern. Deep underground a biome reaches past its climate wherever
 * nothing else is closer, so vanilla's pick alone would put the biome in plenty of places with no cavern (and
 * {@code /locate biome} would lead there), and miss a few the cavern opens. {@code mixin.drycaves.MultiNoiseBiomeSourceMixin}
 * asks this about every spot vanilla picked the caves for and every spot in a column the cavern could open, gives
 * the caves where this says so and anywhere else the biome it would have had without them.
 *
 * The caves: columns {@link CavernShape} opens, in their band ({@link #ABOVE}, {@link #BAND}). That's what world generation stores in chunks, so F3, {@code /locate},
 * spawning, Tough As Nails and the structures all see it.
 */
public final class CavesBiomeFilter {
	/**
	 * The biome's band in each open column: from {@link #ABOVE} blocks over the roof down {@link #BAND} blocks (past
	 * the floor, into the rock under it). Taller than {@code /locate biome}'s 64-block vertical steps, so the search
	 * never steps over the caves.
	 */
	public static final int ABOVE = 16, BAND = 70;

	private CavesBiomeFilter() {}

	/** Whether this biome cell (biome coordinates) is the caves. */
	public static boolean keeps(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, int biomeX, int biomeY, int biomeZ) {
		CavernShape.Column column = CavernShape.of(source, sampler).cellColumn(biomeX, biomeZ);
		return column.isOpen() && inBand(column, biomeY * 4 + 2);
	}

	/** Whether block height y is in an open column's band. */
	public static boolean inBand(CavernShape.Column column, int y) {
		int top = column.ceiling() + ABOVE;
		return y <= top && y > top - BAND;
	}

	/** Cheap first look: whether the cavern could open anywhere in this biome cell's column (cached per thread). */
	public static boolean couldOpen(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, int biomeX, int biomeZ) {
		return CavernShape.of(source, sampler).isCavesCell(biomeX, biomeZ);
	}

	/**
	 * Where {@code /locate biome} should send you for the caves found at this spot: standing on the cavern's floor in
	 * the middle of that biome cell (the search itself reports a spot on its 64-block grid, often in the rock).
	 */
	public static BlockPos standingSpot(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, BlockPos found) {
		int bx = BiomeCoords.fromBlock(found.getX()), bz = BiomeCoords.fromBlock(found.getZ());
		CavernShape.Column column = CavernShape.of(source, sampler).cellColumn(bx, bz);
		return column.isOpen() ? new BlockPos(bx * 4 + 2, column.floor() + 1, bz * 4 + 2) : found;
	}
}
