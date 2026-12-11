package com.frostbound.wetcaves.gen;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;

/**
 * The Wet Forested Caves biome's key and its filter, apart from {@code WetCaves} so code that runs early (the biome
 * parameter mixin, the winter climate table) can name it without registering everything.
 */
public final class WetCavesBiome {
	public static final RegistryKey<Biome> KEY = RegistryKey.of(RegistryKeys.BIOME, Frostbound.id("wet_forested_caves"));

	private WetCavesBiome() {}

	/** Whether new chunks get the caves: {@code wetCaves.generate}. */
	public static boolean generates() {
		return FrostboundConfig.get().wetCaves.generate;
	}

	public static int regionSize() {
		return FrostboundConfig.get().wetCaves.regionSize;
	}

	/** Whether this biome cell (biome coordinates) is the caves: an open column of a wet cavern, in its band. */
	public static boolean keeps(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, int biomeX, int biomeY, int biomeZ) {
		return WetCavernShape.of(source, sampler).keeps(biomeX, biomeY, biomeZ);
	}

	/** Cheap first look: whether a wet cavern could reach this biome cell's column. */
	public static boolean couldOpen(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, int biomeX, int biomeZ) {
		return WetCavernShape.of(source, sampler).couldOpen(biomeX, biomeZ);
	}

	/** Where {@code /locate biome} should send you: on the cavern's floor in that biome cell. */
	public static BlockPos standingSpot(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, BlockPos found) {
		int bx = BiomeCoords.fromBlock(found.getX()), bz = BiomeCoords.fromBlock(found.getZ());
		WetCavernShape.Column column = WetCavernShape.of(source, sampler).column(bx * 4 + 2, bz * 4 + 2);
		return column.open() ? new BlockPos(bx * 4 + 2, column.floor() + 1, bz * 4 + 2) : found;
	}
}
