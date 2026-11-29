package com.frostbound.client.cavegear;

import com.frostbound.cavegear.SavannaBow;
import com.frostbound.passives.Passive;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Formatting;

import java.util.List;

/** The Savanna Bow's stat lines in its tooltip (kept apart from {@link CaveGearClient} so GameTests can load it). */
public final class BowStats {
	private BowStats() {}

	/**
	 * The Savanna Bow's stats, in vanilla's stat style (dark green, a space in front), after the enchantments and before
	 * the advanced lines: " 8-13 Damage" (a full draw) and " 1s Draw Time" (at your temperature now).
	 */
	public static void add(ItemStack stack, List<Text> lines) {
		if (lines.isEmpty() || !stack.isIn(SavannaBow.ITEMS)) {
			return;
		}
		int[] damage = SavannaBow.fullDrawDamage();
		double seconds = SavannaBow.drawSeconds(SavannaBow.clientTemperature.get());
		List<Text> stats = List.of(Text.empty(),
				Text.literal(" ").append(Text.translatable("tooltip.frostbound.arrow_damage", damage[0], damage[1])).formatted(Formatting.DARK_GREEN),
				Text.literal(" ").append(Text.translatable("tooltip.frostbound.draw_time", Passive.number(seconds))).formatted(Formatting.DARK_GREEN));
		int at = lines.size();
		String id = Registries.ITEM.getId(stack.getItem()).toString();
		for (int i = 1; i < lines.size(); i++) {
			Text line = lines.get(i);
			if (line.getContent() instanceof TranslatableTextContent t && t.getKey().equals("item.durability") || line.getString().equals(id)) {
				at = i;
				break;
			}
		}
		// Vanilla's last block may already end on a blank line: don't double it.
		lines.addAll(at, at > 0 && lines.get(at - 1).getString().isEmpty() ? stats.subList(1, stats.size()) : stats);
	}
}
