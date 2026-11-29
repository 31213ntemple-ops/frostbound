package com.frostbound.client.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.cavegear.MushroomTools;
import com.frostbound.cavegear.NetherBlade;
import com.frostbound.cavegear.SavannaBow;
import com.frostbound.compat.BodyTemperature;
import com.frostbound.mushrooms.MushroomMining;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Client side of the cave gear: the Savanna Bow draws at the speed of your temperature and looks like it (its pull
 * animation, texture and tooltip go by your own player's), the Nether Blade's flame shows only while it's fuelled, and
 * hoes and axes show their mushroom break power with their stats.
 */
public final class CaveGearClient {
	private CaveGearClient() {}

	public static void init() {
		SavannaBow.clientTemperature = () -> {
			PlayerEntity player = MinecraftClient.getInstance().player;
			return player == null ? BodyTemperature.Level.NEUTRAL : BodyTemperature.of(player);
		};
		// Vanilla's bow predicates, with the draw sped up or slowed down like the shot.
		ModelPredicateProviderRegistry.register(SavannaBow.SAVANNA_BOW, Identifier.ofVanilla("pull"), (stack, world, entity, seed) -> {
			if (entity == null || entity.getActiveItem() != stack) {
				return 0.0f;
			}
			int ticks = stack.getMaxUseTime(entity) - entity.getItemUseTimeLeft();
			return (float) (ticks * drawSpeed(entity)) / 20.0f;
		});
		ModelPredicateProviderRegistry.register(SavannaBow.SAVANNA_BOW, Identifier.ofVanilla("pulling"),
				(stack, world, entity, seed) -> entity != null && entity.isUsingItem() && entity.getActiveItem() == stack ? 1.0f : 0.0f);
		// Its look follows the holder's temperature (yours for a bow on the ground or in a frame): 0, 0.25 ... 1 from Freezing to Burning.
		ModelPredicateProviderRegistry.register(SavannaBow.SAVANNA_BOW, Frostbound.id("temperature"),
				(stack, world, entity, seed) -> temperature(entity).ordinal() / 4.0f);

		// The Nether Blade shows only its hilt until it's fuelled; then a flame blade burns out of it.
		ModelPredicateProviderRegistry.register(NetherBlade.NETHER_BLADE, Frostbound.id("fueled"),
				(stack, world, entity, seed) -> NetherBlade.charges(stack) > 0 ? 1.0f : 0.0f);

		// The Scythe's and Chopper's look grows with their Fungi Milestone (stages 1-4 in the item models).
		for (Item tool : new Item[] {MushroomTools.SCYTHE, MushroomTools.CHOPPER}) {
			ModelPredicateProviderRegistry.register(tool, Frostbound.id("milestone"), (stack, world, entity, seed) -> MushroomTools.milestoneStage(stack) / 4.0f);
		}

		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			addBreakPower(stack, lines);
			BowStats.add(stack, lines);
		});
	}

	private static double drawSpeed(LivingEntity entity) {
		return entity instanceof PlayerEntity player ? SavannaBow.drawSpeed(BodyTemperature.of(player)) : 1.0;
	}

	private static BodyTemperature.Level temperature(LivingEntity entity) {
		return entity instanceof PlayerEntity player ? BodyTemperature.of(player) : SavannaBow.clientTemperature.get();
	}

	/** " 6 Mushroom Break Power" in the main-hand stats of a hoe or axe (after its attack speed), green like them. */
	public static void addBreakPower(ItemStack stack, List<Text> lines) {
		if (lines.isEmpty() || !(stack.isIn(ItemTags.HOES) || stack.isIn(ItemTags.AXES))) {
			return;
		}
		Text line = Text.literal(" ").append(Text.translatable("tooltip.frostbound.mushroom_break_power", MushroomMining.shownBreakPower(stack)))
				.formatted(Formatting.DARK_GREEN);
		int header = -1;
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).getContent() instanceof TranslatableTextContent t && t.getKey().equals("item.modifiers.mainhand")) {
				header = i;
				break;
			}
		}
		if (header < 0) {
			lines.add(line);
			return;
		}
		int at = header + 1;
		while (at < lines.size() && lines.get(at).getString().startsWith(" ")) {
			at++;
		}
		lines.add(at, line);
	}
}
