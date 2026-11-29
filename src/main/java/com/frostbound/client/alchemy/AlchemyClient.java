package com.frostbound.client.alchemy;

import com.frostbound.alchemy.Alchemy;
import com.frostbound.alchemy.Concentrate;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.util.math.ColorHelper;

import java.util.HashMap;
import java.util.Map;

/**
 * Client side of alchemy: the Distillation Machine's screen, the station's preview while you hold it, the Mixing
 * Cauldron's liquid in the colour of its potions, and each concentrate's liquid in the colour of what it brews.
 */
public final class AlchemyClient {
	private static final int WATER = 0x3F76E4;
	/** Concentrate colours, worked out once each (they need a brew). */
	private static final Map<Concentrate, Integer> COLORS = new HashMap<>();

	private AlchemyClient() {}

	public static void init() {
		HandledScreens.register(Alchemy.DISTILLATION_SCREEN, DistillationScreen::new);
		WorldRenderEvents.AFTER_ENTITIES.register(StationPreview::render);
		ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) -> {
			if (tintIndex != 0) {
				return -1;
			}
			return world != null && pos != null && world.getBlockEntityRenderData(pos) instanceof Integer color ? color : WATER;
		}, Alchemy.MIXING_CAULDRON);
		ColorProviderRegistry.ITEM.register((stack, tintIndex) -> {
			Concentrate concentrate = Concentrate.of(stack);
			if (tintIndex != 0 || concentrate == null) {
				return -1;
			}
			return ColorHelper.Argb.fullAlpha(COLORS.computeIfAbsent(concentrate, Concentrate::color));
		}, Alchemy.CONCENTRATE_ITEM);
	}
}
