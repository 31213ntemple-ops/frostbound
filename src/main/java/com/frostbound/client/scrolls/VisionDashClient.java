package com.frostbound.client.scrolls;

import com.frostbound.Frostbound;
import com.frostbound.scrolls.VisionDash;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

/**
 * Client side of the Vision Dash: sneak + jump in mid-air asks the server to dash, the scroll's recharge shows next to
 * the hotbar like the attack indicator (a scroll that fills from the bottom; past the attack indicator's spot, on the
 * side away from the off-hand slot), and the vision is drawn as a see-through copy of its player ({@link VisionRenderer}).
 * Sprites: textures/gui/sprites/hud/vision_dash_{background,progress}.png (from tools/CaveGearTextures.java).
 */
public final class VisionDashClient {
	private static final Identifier BACKGROUND = Frostbound.id("hud/vision_dash_background");
	private static final Identifier PROGRESS = Frostbound.id("hud/vision_dash_progress");

	private static boolean jumpWasDown;

	private VisionDashClient() {}

	public static void init() {
		EntityRendererRegistry.register(VisionDash.VISION, VisionRenderer::new);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean jumpDown = client.options.jumpKey.isPressed();
			ClientPlayerEntity player = client.player;
			if (jumpDown && !jumpWasDown && player != null && client.currentScreen == null && client.options.sneakKey.isPressed()
					&& VisionDash.canDashFrom(player) && VisionDash.isWorn(player)
					&& !player.getItemCooldownManager().isCoolingDown(VisionDash.SCROLL)
					&& ClientPlayNetworking.canSend(VisionDash.DashPayload.ID)) {
				ClientPlayNetworking.send(new VisionDash.DashPayload());
			}
			jumpWasDown = jumpDown;
		});
		HudRenderCallback.EVENT.register((context, tickCounter) -> render(context, tickCounter.getTickDelta(false)));
	}

	private static void render(DrawContext context, float tickDelta) {
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = client.player;
		if (player == null || client.options.hudHidden || player.isSpectator() || !VisionDash.isWorn(player)) {
			return;
		}
		float cooling = player.getItemCooldownManager().getCooldownProgress(VisionDash.SCROLL, tickDelta);
		int center = context.getScaledWindowWidth() / 2;
		int y = context.getScaledWindowHeight() - 20;
		// The attack indicator's hotbar spot is on the side away from the off-hand slot; this goes just past it.
		boolean right = player.getMainArm().getOpposite() == Arm.LEFT;
		int step = client.options.getAttackIndicator().getValue() == AttackIndicator.HOTBAR ? 22 : 0;
		int x = right ? center + 91 + 6 + step : center - 91 - 22 - step;
		context.drawGuiTexture(BACKGROUND, x, y, 18, 18);
		int filled = Math.round((1.0f - cooling) * 18);
		if (filled > 0) {
			context.drawGuiTexture(PROGRESS, 18, 18, 0, 18 - filled, x, y + 18 - filled, 18, filled);
		}
	}
}
