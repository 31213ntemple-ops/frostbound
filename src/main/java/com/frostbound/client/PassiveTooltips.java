package com.frostbound.client;

import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Draws each item's {@link Passive}s at the top of its tooltip, under the name and above the
 * vanilla lines (enchantments, attack damage, ...), with a blank line above and below each.
 *
 * A description is split into lines at each {@code \n} (one short sentence a line, so nothing runs on),
 * and a line still wider than {@link #WRAP_WIDTH} is wrapped. Styled arguments (a bold, coloured word)
 * keep their style; the rest is light grey.
 */
public final class PassiveTooltips {
	/** Description width in pixels, about the width of "5% chance to deal 150% damage to any mobs". */
	public static final int WRAP_WIDTH = 220;

	private PassiveTooltips() {}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			List<Passive> passives = Passives.of(stack);
			if (passives.isEmpty() || lines.isEmpty()) {
				return;
			}
			List<Text> added = new ArrayList<>();
			for (Passive passive : passives) {
				added.add(Text.empty()); // a blank line above each passive, to set it apart
				added.add(passive.title());
				added.addAll(wrap(passive.description(stack)));
			}
			int insertAt = 1;
			// Keep one blank line between the passives and the vanilla lines (whose attribute block often starts with one).
			if (insertAt >= lines.size() || !lines.get(insertAt).getString().isEmpty()) {
				added.add(Text.empty());
			}
			lines.addAll(insertAt, added);
		});
	}

	/** {@code text} as grey tooltip lines: split at each {@code \n}, then wrapped, styles kept. */
	public static List<Text> wrap(Text text) {
		List<Text> wrapped = new ArrayList<>();
		for (MutableText line : splitLines(text)) {
			for (StringVisitable part : MinecraftClient.getInstance().textRenderer.getTextHandler().wrapLines(line, WRAP_WIDTH, Style.EMPTY)) {
				wrapped.add(styled(part).formatted(Formatting.GRAY));
			}
		}
		return wrapped;
	}

	/** {@code text} cut at each {@code \n} into lines, each piece keeping its style. */
	public static List<MutableText> splitLines(Text text) {
		List<MutableText> lines = new ArrayList<>();
		lines.add(Text.empty());
		text.visit((style, string) -> {
			String[] pieces = string.split("\n", -1);
			for (int i = 0; i < pieces.length; i++) {
				if (i > 0) {
					lines.add(Text.empty());
				}
				if (!pieces[i].isEmpty()) {
					lines.get(lines.size() - 1).append(Text.literal(pieces[i]).setStyle(style));
				}
			}
			return Optional.empty();
		}, Style.EMPTY);
		return lines;
	}

	private static MutableText styled(StringVisitable visitable) {
		MutableText out = Text.empty();
		visitable.visit((style, string) -> {
			out.append(Text.literal(string).setStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}
}
