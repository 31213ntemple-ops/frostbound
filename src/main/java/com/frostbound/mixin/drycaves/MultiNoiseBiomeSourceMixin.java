package com.frostbound.mixin.drycaves;

import com.frostbound.drycaves.CavesBiomeFilter;
import com.frostbound.drycaves.DryCavesBiome;
import com.frostbound.wetcaves.gen.WetCavesBiome;
import com.mojang.datafixers.util.Pair;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.MultiNoiseBiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The Forested Caves exactly where their caverns are: a spot in the Dry Caves' cavern band ({@link CavesBiomeFilter})
 * is the Dry Caves, else a spot in a Wet Cave's ({@link WetCavesBiome}) the Wet Caves, whatever vanilla picked; a spot
 * vanilla picked either for that isn't gets what vanilla would have picked without them (the same parameter list
 * minus both). {@code getBiomeAtPoint} is left alone: it's vanilla's raw pick, which the caverns' own shapes read.
 * Elsewhere it costs a cached look per column, and nothing at all in a source without the caves (the Nether).
 */
@Mixin(MultiNoiseBiomeSource.class)
abstract class MultiNoiseBiomeSourceMixin {
	@Unique
	private volatile MultiNoiseUtil.Entries<RegistryEntry<Biome>> frostbound$withoutCaves;
	@Unique
	private volatile RegistryEntry<Biome> frostbound$caves;
	@Unique
	private volatile RegistryEntry<Biome> frostbound$wetCaves;
	/** 1 if this source has the caves at all (the Overworld's), 0 if not (the Nether's); -1 before looking. */
	@Unique
	private volatile int frostbound$hasCaves = -1;

	@Shadow
	private MultiNoiseUtil.Entries<RegistryEntry<Biome>> getBiomeEntries() {
		throw new AssertionError();
	}

	@Inject(method = "getBiome", at = @At("RETURN"), cancellable = true)
	private void frostbound$cavesExactlyTheCavern(int x, int y, int z, MultiNoiseUtil.MultiNoiseSampler noise,
			CallbackInfoReturnable<RegistryEntry<Biome>> cir) {
		if (!this.frostbound$hasCaves()) {
			return;
		}
		MultiNoiseBiomeSource self = (MultiNoiseBiomeSource) (Object) this;
		RegistryEntry<Biome> biome = cir.getReturnValue();
		boolean dryPicked = biome.matchesKey(DryCavesBiome.KEY);
		boolean wetPicked = biome.matchesKey(WetCavesBiome.KEY);
		if (this.frostbound$caves != null && (dryPicked || CavesBiomeFilter.couldOpen(self, noise, x, z))
				&& CavesBiomeFilter.keeps(self, noise, x, y, z)) {
			if (!dryPicked) {
				cir.setReturnValue(this.frostbound$caves);
			}
			return;
		}
		if (this.frostbound$wetCaves != null && (wetPicked || WetCavesBiome.couldOpen(self, noise, x, z))
				&& WetCavesBiome.keeps(self, noise, x, y, z)) {
			if (!wetPicked) {
				cir.setReturnValue(this.frostbound$wetCaves);
			}
			return;
		}
		if (dryPicked || wetPicked) {
			cir.setReturnValue(this.frostbound$withoutCaves().get(noise.sample(x, y, z)));
		}
	}

	@Unique
	private boolean frostbound$hasCaves() {
		int has = this.frostbound$hasCaves;
		if (has < 0) {
			this.frostbound$caves = this.getBiomeEntries().getEntries().stream().map(Pair::getSecond)
					.filter(biome -> biome.matchesKey(DryCavesBiome.KEY)).findFirst().orElse(null);
			this.frostbound$wetCaves = this.getBiomeEntries().getEntries().stream().map(Pair::getSecond)
					.filter(biome -> biome.matchesKey(WetCavesBiome.KEY)).findFirst().orElse(null);
			has = this.frostbound$caves != null || this.frostbound$wetCaves != null ? 1 : 0;
			this.frostbound$hasCaves = has;
		}
		return has == 1;
	}

	@Unique
	private MultiNoiseUtil.Entries<RegistryEntry<Biome>> frostbound$withoutCaves() {
		MultiNoiseUtil.Entries<RegistryEntry<Biome>> without = this.frostbound$withoutCaves;
		if (without == null) {
			List<Pair<MultiNoiseUtil.NoiseHypercube, RegistryEntry<Biome>>> rest = this.getBiomeEntries().getEntries().stream()
					.filter(entry -> !entry.getSecond().matchesKey(DryCavesBiome.KEY) && !entry.getSecond().matchesKey(WetCavesBiome.KEY)).toList();
			without = new MultiNoiseUtil.Entries<>(rest);
			this.frostbound$withoutCaves = without;
		}
		return without;
	}
}
