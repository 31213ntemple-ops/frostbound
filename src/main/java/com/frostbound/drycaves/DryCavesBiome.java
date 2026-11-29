package com.frostbound.drycaves;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.biome.Biome;

/**
 * The Dry Forested Caves biome's key, apart from {@link DryCaves} so code that runs early (the biome parameter
 * mixin, the winter climate table) can name it without registering everything in {@link DryCaves}.
 */
public final class DryCavesBiome {
	public static final RegistryKey<Biome> KEY = RegistryKey.of(RegistryKeys.BIOME, Frostbound.id("dry_forested_caves"));

	private DryCavesBiome() {}

	/** Whether new chunks get the caves (the biome, its cavern and ruins): {@code dryCaves.generate}. */
	public static boolean generates() {
		return FrostboundConfig.get().dryCaves.generate;
	}
}
