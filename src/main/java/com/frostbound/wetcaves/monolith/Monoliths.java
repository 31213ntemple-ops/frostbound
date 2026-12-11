package com.frostbound.wetcaves.monolith;

import com.frostbound.Frostbound;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

/**
 * The monoliths of the Wet Forested Caves: bastion-black towers from floor to roof inside a ring of walls round a magma
 * courtyard ({@link MonolithShape}, placed by {@code wetcaves.gen.WetCavePiece}), held by one or two Piglin Commanders
 * ({@link PiglinCommanderEntity}), whose pauldron makes the Spiked Gloves ({@link SpikedGloves}). The vault at the
 * tower's foot has a chest ({@code chests/monolith}) and 3–4 blocks of gold.
 */
public final class Monoliths {
	public static final RegistryKey<LootTable> CHEST_LOOT = RegistryKey.of(RegistryKeys.LOOT_TABLE, Frostbound.id("chests/monolith"));

	private Monoliths() {}

	public static void init() {
		SpikedGloves.init();
	}
}
