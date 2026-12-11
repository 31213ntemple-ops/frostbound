package com.frostbound.mixin.alpha;

import com.frostbound.alpha.den.DenRingsPlacement;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.structure.StructureSet;
import net.minecraft.util.Util;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.gen.chunk.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.noise.NoiseConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Wolf dens' rings ({@link DenRingsPlacement}) are a kind of concentric-rings placement: where vanilla works out a
 * concentric placement's positions (once per world, in the background), hand it the dens' own instead of strongholds'.
 */
@Mixin(StructurePlacementCalculator.class)
public abstract class StructurePlacementCalculatorMixin {
	@Shadow
	@Final
	private NoiseConfig noiseConfig;
	@Shadow
	@Final
	private BiomeSource biomeSource;
	@Shadow
	@Final
	private long concentricRingSeed;

	@Inject(method = "calculateConcentricsRingPlacementPos", at = @At("HEAD"), cancellable = true)
	private void frostbound$denRings(RegistryEntry<StructureSet> set, ConcentricRingsStructurePlacement placement,
			CallbackInfoReturnable<CompletableFuture<List<ChunkPos>>> cir) {
		if (placement instanceof DenRingsPlacement rings) {
			NoiseConfig noise = this.noiseConfig;
			BiomeSource biomes = this.biomeSource;
			long seed = this.concentricRingSeed;
			cir.setReturnValue(CompletableFuture.supplyAsync(() -> rings.positions(noise, biomes, seed), Util.getMainWorkerExecutor()));
		}
	}
}
