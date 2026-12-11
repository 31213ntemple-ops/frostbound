package com.frostbound.client.locators;

import com.frostbound.Frostbound;
import com.frostbound.locators.Locators;
import com.frostbound.locators.WaywardSporesItem;
import net.minecraft.client.item.CompassAnglePredicateProvider;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.util.Identifier;

/**
 * Client side of the locators: the Wayward Spores' model follows their growth ({@code frostbound:growth}, 0 to 1 over
 * the stages) and the Bone Compass's needle points at its den like a lodestone compass (vanilla's {@code angle}, so it
 * swings and settles the same way, and spins while it has no den or the den is in another dimension).
 */
public final class LocatorsClient {
	private LocatorsClient() {}

	public static void init() {
		ModelPredicateProviderRegistry.register(Locators.WAYWARD_SPORES, Frostbound.id("growth"),
				(stack, world, entity, seed) -> WaywardSporesItem.growth(stack) / (float) WaywardSporesItem.MAX_STAGE);
		ModelPredicateProviderRegistry.register(Locators.BONE_COMPASS, Identifier.ofVanilla("angle"),
				new CompassAnglePredicateProvider((world, stack, entity) -> stack.get(Locators.DEN_TARGET)));
	}
}
