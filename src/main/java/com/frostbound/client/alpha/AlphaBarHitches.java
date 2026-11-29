package com.frostbound.client.alpha;

import com.frostbound.alpha.AlphaBar;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.boss.BossBar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Draws the Alpha's phase hitches on its boss bar (see {@link AlphaBar}): a pale notch standing a pixel
 * proud of the bar at each one still ahead, a dark one at each the fight has passed. Hooked in after
 * vanilla draws a bar (mixin.alpha.client.BossBarHudMixin).
 */
public final class AlphaBarHitches {
	/** The bar is 182 × 5 (BossBarHud.WIDTH / HEIGHT). */
	public static final int WIDTH = 182;
	public static final int HEIGHT = 5;
	private static final int AHEAD = 0xFFF2F6FF;
	private static final int PASSED = 0xFF3A2A2E;
	private static final int OUTLINE = 0xFF101014;

	private static final Map<UUID, List<Float>> HITCHES = new HashMap<>();

	private AlphaBarHitches() {}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(AlphaBar.HitchesPayload.ID,
				(payload, context) -> HITCHES.put(payload.bar(), List.copyOf(payload.hitches())));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HITCHES.clear());
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> HITCHES.clear());
	}

	/** The hitches on bar {@code id}, or an empty list for any bar that isn't an Alpha's. */
	public static List<Float> hitches(UUID id) {
		return HITCHES.getOrDefault(id, List.of());
	}

	/** Called after vanilla draws {@code bar} with its top left corner at ({@code x}, {@code y}). */
	public static void draw(DrawContext context, int x, int y, BossBar bar) {
		List<Float> hitches = HITCHES.get(bar.getUuid());
		if (hitches == null) {
			return;
		}
		for (float share : hitches) {
			int at = x + Math.round(share * WIDTH);
			boolean passed = bar.getPercent() <= share + 1.0E-4f;
			// An outlined notch: 1 wide through the bar, a pixel proud of it above and below.
			context.fill(at - 1, y - 2, at + 2, y + HEIGHT + 2, OUTLINE);
			context.fill(at, y - 1, at + 1, y + HEIGHT + 1, passed ? PASSED : AHEAD);
		}
	}
}
