package com.frostbound.mixin.drycaves;

import com.frostbound.drycaves.CavesBiomeFilter;
import com.frostbound.drycaves.DryCavesBiome;
import com.mojang.datafixers.util.Pair;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/**
 * {@code /locate biome frostbound:dry_forested_caves} (and anything else using {@code ServerWorld.locateBiome}) gives
 * a spot standing on the cavern's floor, not wherever on its 64-block grid the search hit the biome (often the rock
 * over the roof). See {@link CavesBiomeFilter#standingSpot}.
 */
@Mixin(ServerWorld.class)
abstract class ServerWorldLocateMixin {
	@Inject(method = "locateBiome", at = @At("RETURN"), cancellable = true)
	private void frostbound$standOnTheCavernFloor(Predicate<RegistryEntry<Biome>> predicate, BlockPos pos, int radius,
			int horizontalBlockCheckInterval, int verticalBlockCheckInterval,
			CallbackInfoReturnable<Pair<BlockPos, RegistryEntry<Biome>>> cir) {
		Pair<BlockPos, RegistryEntry<Biome>> found = cir.getReturnValue();
		if (found == null) {
			return;
		}
		ServerWorld world = (ServerWorld) (Object) this;
		if (found.getSecond().matchesKey(com.frostbound.wetcaves.gen.WetCavesBiome.KEY)) {
			cir.setReturnValue(Pair.of(com.frostbound.wetcaves.gen.WetCavesBiome.standingSpot(world.getChunkManager().getChunkGenerator().getBiomeSource(),
					world.getChunkManager().getNoiseConfig().getMultiNoiseSampler(), found.getFirst()), found.getSecond()));
			return;
		}
		if (!found.getSecond().matchesKey(DryCavesBiome.KEY)) {
			return;
		}
		BlockPos spot = CavesBiomeFilter.standingSpot(world.getChunkManager().getChunkGenerator().getBiomeSource(),
				world.getChunkManager().getNoiseConfig().getMultiNoiseSampler(), found.getFirst());
		cir.setReturnValue(Pair.of(spot, found.getSecond()));
	}
}
