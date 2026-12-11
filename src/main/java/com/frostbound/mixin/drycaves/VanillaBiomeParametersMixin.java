package com.frostbound.mixin.drycaves;

import com.frostbound.drycaves.DryCavesBiome;
import com.mojang.datafixers.util.Pair;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.biome.source.util.VanillaBiomeParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * Adds Dry Forested Caves to vanilla's cave biomes in the Overworld's biome parameters, next to Dripstone Caves,
 * Lush Caves and the Deep Dark: inland under hot and dry climate (the warmest and driest bands, where deserts and
 * badlands would be on the surface; a winter world swaps those for snowy plains), deep down. Depth runs past 1
 * (vanilla's cave biomes stop at 0.9) so the biome goes on down to the bottom of the world and takes in the whole
 * cavern (floor about y -36): at depth 1 the surface biomes' underground copies would take over otherwise.
 * Continentalness and erosion stop just short of Dripstone Caves' and the Deep Dark's ranges: where two biomes'
 * ranges overlap, vanilla's lookup breaks the tie by whatever it looked up last, so the same spot could come out
 * either way and the cavern (which reads the biome) wouldn't match the biome chunks store. Only for new chunks, and
 * only with {@code dryCaves.generate}.
 */
@Mixin(VanillaBiomeParameters.class)
abstract class VanillaBiomeParametersMixin {
	@Inject(method = "writeCaveBiomes", at = @At("TAIL"))
	private void frostbound$dryForestedCaves(Consumer<Pair<MultiNoiseUtil.NoiseHypercube, RegistryKey<Biome>>> parameters, CallbackInfo ci) {
		MultiNoiseUtil.ParameterRange any = MultiNoiseUtil.ParameterRange.of(-1.0f, 1.0f);
		if (com.frostbound.wetcaves.gen.WetCavesBiome.generates()) {
			// Wet Forested Caves: the same deep, inland band under damp climate, short of Lush Caves (humidity 0.7 up) and
			// clear of the Dry Caves (humidity -0.15 down). Where the cave actually opens is up to WetCavernShape.
			parameters.accept(Pair.of(MultiNoiseUtil.createNoiseHypercube(
					any,                                              // temperature: any
					MultiNoiseUtil.ParameterRange.of(0.1f, 0.6999f),  // humidity: damp, short of Lush Caves
					MultiNoiseUtil.ParameterRange.of(0.3f, 0.7999f),  // continentalness: as the Dry Caves
					MultiNoiseUtil.ParameterRange.of(-0.3749f, 1.0f), // erosion: as the Dry Caves
					MultiNoiseUtil.ParameterRange.of(0.45f, 1.5f),    // depth: as the Dry Caves
					any,
					0.0f), com.frostbound.wetcaves.gen.WetCavesBiome.KEY));
		}
		if (!DryCavesBiome.generates()) {
			return;
		}
		parameters.accept(Pair.of(MultiNoiseUtil.createNoiseHypercube(
				MultiNoiseUtil.ParameterRange.of(0.35f, 1.0f),    // temperature: hot
				MultiNoiseUtil.ParameterRange.of(-1.0f, -0.15f),  // humidity: dry
				MultiNoiseUtil.ParameterRange.of(0.3f, 0.7999f),  // continentalness: well inland, short of Dripstone Caves (0.8 up)
				MultiNoiseUtil.ParameterRange.of(-0.3749f, 1.0f), // erosion: short of the Deep Dark (-0.375 down)
				MultiNoiseUtil.ParameterRange.of(0.45f, 1.5f),    // depth: deep underground, down to the bottom of the world
				any,                                              // weirdness
				0.0f), DryCavesBiome.KEY));
	}
}
