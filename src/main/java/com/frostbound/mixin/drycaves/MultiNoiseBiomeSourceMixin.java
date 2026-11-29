package com.frostbound.mixin.drycaves;

import com.frostbound.drycaves.CavesBiomeFilter;
import com.frostbound.drycaves.DryCavesBiome;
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
 * Dry Forested Caves exactly where the cavern is ({@link CavesBiomeFilter}): a spot in the cavern's band is the caves
 * whatever vanilla picked, and a spot vanilla picked the caves for that isn't gets what vanilla would have picked
 * without them (the same parameter list minus the caves). {@code getBiomeAtPoint} is left alone: it's vanilla's raw
 * pick, which the cavern's own shape reads. Elsewhere it costs a cached look at the 4×4 column (three raw lookups
 * per column per thread), and nothing at all in a source without the caves (the Nether).
 */
@Mixin(MultiNoiseBiomeSource.class)
abstract class MultiNoiseBiomeSourceMixin {
	@Unique
	private volatile MultiNoiseUtil.Entries<RegistryEntry<Biome>> frostbound$withoutCaves;
	@Unique
	private volatile RegistryEntry<Biome> frostbound$caves;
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
		boolean caves = biome.matchesKey(DryCavesBiome.KEY);
		// Most of the world: not the caves, and no cavern could open in this column (cached per cell).
		if (!caves && !CavesBiomeFilter.couldOpen(self, noise, x, z)) {
			return;
		}
		boolean cavern = CavesBiomeFilter.keeps(self, noise, x, y, z);
		if (cavern && !caves) {
			cir.setReturnValue(this.frostbound$caves);
		} else if (!cavern && caves) {
			cir.setReturnValue(this.frostbound$withoutCaves().get(noise.sample(x, y, z)));
		}
	}

	@Unique
	private boolean frostbound$hasCaves() {
		int has = this.frostbound$hasCaves;
		if (has < 0) {
			this.frostbound$caves = this.getBiomeEntries().getEntries().stream().map(Pair::getSecond)
					.filter(biome -> biome.matchesKey(DryCavesBiome.KEY)).findFirst().orElse(null);
			has = this.frostbound$caves != null ? 1 : 0;
			this.frostbound$hasCaves = has;
		}
		return has == 1;
	}

	@Unique
	private MultiNoiseUtil.Entries<RegistryEntry<Biome>> frostbound$withoutCaves() {
		MultiNoiseUtil.Entries<RegistryEntry<Biome>> without = this.frostbound$withoutCaves;
		if (without == null) {
			List<Pair<MultiNoiseUtil.NoiseHypercube, RegistryEntry<Biome>>> rest = this.getBiomeEntries().getEntries().stream()
					.filter(entry -> !entry.getSecond().matchesKey(DryCavesBiome.KEY)).toList();
			without = new MultiNoiseUtil.Entries<>(rest);
			this.frostbound$withoutCaves = without;
		}
		return without;
	}
}
