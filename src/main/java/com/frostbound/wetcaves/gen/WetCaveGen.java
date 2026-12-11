package com.frostbound.wetcaves.gen;

import com.frostbound.Frostbound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.StructurePieceType;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.structure.StructureType;

/**
 * World generation for the Wet Forested Caves: where they are ({@link WetCavernShape}), the carving
 * ({@link WetCavernFeature}), the forest ({@link WetCaveForestFeature}) and the landmarks ({@link WetCaveStructure}).
 * The biome and its features are data ({@code worldgen/biome/wet_forested_caves.json}); the biome goes into the
 * Overworld's parameters through {@code mixin.drycaves.VanillaBiomeParametersMixin} and is trimmed to the caverns by
 * {@code mixin.drycaves.MultiNoiseBiomeSourceMixin}, like the Dry Caves.
 */
public final class WetCaveGen {
	public static final Feature<DefaultFeatureConfig> CAVERN = Registry.register(Registries.FEATURE, Frostbound.id("wet_cavern"),
			new WetCavernFeature(DefaultFeatureConfig.CODEC));
	public static final Feature<DefaultFeatureConfig> FOREST = Registry.register(Registries.FEATURE, Frostbound.id("wet_cave_forest"),
			new WetCaveForestFeature(DefaultFeatureConfig.CODEC));
	public static final StructureType<WetCaveStructure> STRUCTURE = Registry.register(Registries.STRUCTURE_TYPE, Frostbound.id("wet_cave"),
			() -> WetCaveStructure.CODEC);
	public static final StructurePieceType PIECE = Registry.register(Registries.STRUCTURE_PIECE, Frostbound.id("wet_cave_landmark"),
			(StructurePieceType) WetCavePiece::new);

	private WetCaveGen() {}

	public static void init() {}
}
