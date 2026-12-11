package com.frostbound.client.altar;

import com.frostbound.altar.AltarIcons;
import com.frostbound.altar.AltarOfferings;
import com.frostbound.altar.AncientAltar;
import com.frostbound.altar.AncientAltarBlock;
import com.frostbound.altar.AncientAltarBlockEntity;
import com.frostbound.altar.Proficiency;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The altar on the client: this player's proficiency and what their next level takes (from the server), the floating
 * icons ({@link AltarRenderer}), which icon the crosshair is on and the line under the crosshair saying how much of it
 * is wanted, sneak-use ({@link #sneakUse}, from {@code MinecraftClientAltarMixin}) and the screen ({@link AltarScreen}).
 */
public final class AltarClient {
	/** This player's level, and what the next one takes (empty at the top). */
	static int level;
	static List<Proficiency.Requirement> next = List.of();
	/** The highest level, and what the trees wake at each level (from the server). */
	static int max;
	static List<List<net.minecraft.util.Identifier>> awakens = List.of();

	/** The icon the crosshair's on: the altar and which requirement. */
	record Aimed(BlockPos altar, int index) {}

	static @Nullable Aimed aimed;
	/** This player's rites (one per unlocked mob) and the top rank, from the server. */
	static List<com.frostbound.altar.Rites.Rite> rites = List.of();
	static int maxRank = 3;

	/**
	 * Whether use is still held since the last sneak-use (vanilla repeats a held use every 4 ticks, which laid a stack
	 * down and took it straight back), and ticks until the next sneak-use may be sent.
	 */
	private static boolean useHeld;
	private static int cooldown;

	private AltarClient() {}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(Proficiency.SyncPayload.ID, (payload, context) -> {
			level = payload.level();
			max = payload.max();
			next = List.copyOf(payload.next());
			awakens = payload.awakens().stream().map(List::copyOf).toList();
		});
		ClientPlayNetworking.registerGlobalReceiver(com.frostbound.altar.Rites.SyncPayload.ID, (payload, context) -> {
			rites = List.copyOf(payload.rites());
			maxRank = payload.maxRank();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			rites = List.of();
			level = 0;
			max = 0;
			next = List.of();
			awakens = List.of();
			aimed = null;
		});
		BlockEntityRendererFactories.register(AncientAltar.ANCIENT_ALTAR_ENTITY, AltarRenderer::new);
		AncientAltarBlock.openScreen = pos -> MinecraftClient.getInstance().setScreen(new AltarScreen(pos));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			findAimed(client);
			if (cooldown > 0) {
				cooldown--;
			}
			if (!client.options.useKey.isPressed()) {
				useHeld = false;
			}
		});
		HudRenderCallback.EVENT.register((context, tickCounter) -> drawHover(context));
	}

	public static int level() {
		return level;
	}

	public static List<Proficiency.Requirement> next() {
		return next;
	}

	public static int max() {
		return max;
	}

	public static List<com.frostbound.altar.Rites.Rite> rites() {
		return rites;
	}

	public static int maxRank() {
		return maxRank;
	}

	/** What the trees wake from {@code level} on (empty if the server didn't say). */
	public static List<net.minecraft.util.Identifier> awakens(int level) {
		return level >= 0 && level < awakens.size() ? awakens.get(level) : List.of();
	}

	/** Which icon of a nearby altar the crosshair is on, if any (the nearest). */
	private static void findAimed(MinecraftClient client) {
		aimed = null;
		if (client.player == null || client.world == null || next.isEmpty() || client.currentScreen != null) {
			return;
		}
		double reach = FrostboundConfig.get().altar.reach;
		BlockPos centre = client.player.getBlockPos();
		BlockPos.Mutable p = new BlockPos.Mutable();
		var eye = client.player.getEyePos();
		var look = client.player.getRotationVec(1.0f);
		double best = Double.MAX_VALUE;
		for (int dx = -6; dx <= 6; dx++) {
			for (int dy = -4; dy <= 3; dy++) {
				for (int dz = -6; dz <= 6; dz++) {
					p.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
					BlockState state = client.world.getBlockState(p);
					if (!state.isOf(AncientAltar.ANCIENT_ALTAR)) {
						continue;
					}
					Direction facing = state.get(AncientAltarBlock.FACING);
					int index = AltarIcons.aimed(eye, look, p, facing, next.size(), reach);
					if (index >= 0) {
						double d = AltarIcons.position(p, facing, index, next.size()).squaredDistanceTo(eye);
						if (d < best) {
							best = d;
							aimed = new Aimed(p.toImmutable(), index);
						}
					}
				}
			}
		}
	}

	/**
	 * A sneak-use: on an icon, or with the crosshair on an altar, ask the server to lay down what's in hand or take the
	 * icon's item back. True if it was an altar's (so nothing else happens: a held block isn't placed on it). Only a
	 * fresh press counts: while use is held, or within {@code altar.useCooldownTicks} of the last, it's swallowed.
	 */
	public static boolean sneakUse(MinecraftClient client) {
		if (client.player == null || !client.player.isSneaking() || client.player.isSpectator()) {
			return false;
		}
		BlockPos altar = null;
		Optional<Item> item = Optional.empty();
		if (aimed != null && aimed.index < next.size()) {
			altar = aimed.altar;
			item = Optional.of(next.get(aimed.index).item());
		} else if (client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
				&& client.world.getBlockState(hit.getBlockPos()).isOf(AncientAltar.ANCIENT_ALTAR)) {
			altar = hit.getBlockPos();
		}
		if (altar == null) {
			return false;
		}
		if (useHeld || cooldown > 0) {
			return true;
		}
		useHeld = true;
		cooldown = FrostboundConfig.get().altar.useCooldownTicks;
		ClientPlayNetworking.send(new AltarOfferings.UsePayload(altar, item));
		client.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
		return true;
	}

	/** How many of the {@code index}th requirement this player has laid on the altar at {@code pos}. */
	static int offered(BlockPos pos, Item item) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null || client.player == null || !(client.world.getBlockEntity(pos) instanceof AncientAltarBlockEntity altar)) {
			return 0;
		}
		return altar.offered(client.player.getUuid(), item);
	}

	/** Under the crosshair, while it's on an icon: the item, how many are laid of how many wanted, and what sneak-use does. */
	private static void drawHover(DrawContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (aimed == null || aimed.index >= next.size() || client.options.hudHidden || client.player == null) {
			return;
		}
		Proficiency.Requirement req = next.get(aimed.index);
		int have = offered(aimed.altar, req.item());
		boolean done = have >= req.count();
		TextRenderer text = client.textRenderer;
		int x = context.getScaledWindowWidth() / 2, y = context.getScaledWindowHeight() / 2 + 12;
		Text name = new ItemStack(req.item()).getName().copy().formatted(Formatting.WHITE);
		Text amount = Text.translatable("frostbound.altar.amount", have, req.count()).formatted(done ? Formatting.GREEN : Formatting.YELLOW);
		Text line = Text.empty().append(name).append("  ").append(amount);
		context.drawCenteredTextWithShadow(text, line, x, y, 0xFFFFFF);
		ItemStack hand = client.player.getMainHandStack();
		Text hint = !done && hand.isOf(req.item()) ? Text.translatable("frostbound.altar.hint.offer")
				: have > 0 ? Text.translatable("frostbound.altar.hint.take")
				: Text.translatable("frostbound.altar.hint.need", req.count() - have);
		context.drawCenteredTextWithShadow(text, hint.copy().formatted(Formatting.GRAY), x, y + 11, 0xAAAAAA);
	}
}
