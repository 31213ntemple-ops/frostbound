package com.frostbound.drops;

import com.frostbound.Frostbound;
import com.frostbound.passives.Passive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.function.ConditionalLootFunction;
import net.minecraft.loot.function.LootFunctionType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.StringIdentifiable;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Tells a player when they get a rare drop: a line in chat ("Rare drop! You found Silk! (5-10% chance)", the item
 * hoverable) and a ding. Only the player who got it sees it.
 *
 * <p>A loot entry opts in with the {@code frostbound:rare_drop} loot function and its chance (the one shown; keep it in
 * step with the entry's {@code random_chance}):
 * <pre>{"function": "frostbound:rare_drop", "chance": 0.05}</pre>
 * The chance picks the tier: 5–10% (and up) is a rare drop, under 5% a very rare one ({@link Rarity#of}).
 * The player is the one who killed the mob ({@code last_damage_player}, or the attacker), or who broke the block or
 * opened the chest ({@code this_entity}, when it's a player). Drops nobody got (no player) stay quiet.
 */
public final class RareDrops {
	/** The tiers: the title and the colours of the title and item name. */
	public enum Rarity implements StringIdentifiable {
		/** 5% and up (5–10%). */
		RARE("rare", Formatting.GOLD, Formatting.GREEN, "a"),
		/** Under 5% (2–5%). */
		VERY_RARE("very_rare", Formatting.RED, Formatting.AQUA, "a ");

		private final String id;
		final Formatting color;
		final Formatting itemColor;
		/** The scrambled character before the title (vanilla's obfuscated text). */
		final String lead;

		Rarity(String id, Formatting color, Formatting itemColor, String lead) {
			this.id = id;
			this.color = color;
			this.itemColor = itemColor;
			this.lead = lead;
		}

		@Override
		public String asString() {
			return this.id;
		}

		/** The tier a drop with this chance (0.05 = 5%) gets: 5% and up rare, below that very rare. */
		public static Rarity of(float chance) {
			return chance >= 0.05f - 1e-6f ? RARE : VERY_RARE;
		}
	}

	/** Fired on the server for each rare drop a player gets, after they've been told. */
	public static final Event<Listener> FOUND = EventFactory.createArrayBacked(Listener.class, listeners -> (player, stack, rarity, chance) -> {
		for (Listener listener : listeners) {
			listener.found(player, stack, rarity, chance);
		}
	});

	@FunctionalInterface
	public interface Listener {
		void found(ServerPlayerEntity player, ItemStack stack, Rarity rarity, float chance);
	}

	public static final LootFunctionType<Announce> RARE_DROP = Registry.register(Registries.LOOT_FUNCTION_TYPE,
			Frostbound.id("rare_drop"), new LootFunctionType<>(Announce.CODEC));

	private RareDrops() {}

	public static void init() {
		// The static fields register the loot function.
	}

	/** "▓Rare drop!▓ You found Silk! (5% chance)", the tier from the chance. */
	public static MutableText message(ItemStack stack, float chance) {
		Rarity rarity = Rarity.of(chance);
		Text name = Text.empty().append(stack.getName()).formatted(rarity.itemColor)
				.styled(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackContent(stack))));
		return Text.empty()
				.append(Text.literal(rarity.lead).formatted(rarity.color, Formatting.BOLD, Formatting.OBFUSCATED))
				.append(Text.translatable("drop.frostbound." + rarity.id).formatted(rarity.color, Formatting.BOLD))
				.append(Text.literal("a ").formatted(rarity.color, Formatting.BOLD, Formatting.OBFUSCATED))
				.append(Text.translatable("drop.frostbound.found", name).formatted(Formatting.WHITE))
				.append(Text.translatable("drop.frostbound.chance", percent(chance)).formatted(Formatting.GRAY));
	}

	/** 0.05 → "5", 0.025 → "2.5". */
	public static String percent(float chance) {
		return Passive.number(Math.round(chance * 10000.0) / 100.0);
	}

	/** Tells {@code player} about {@code stack}, with a ding (a bell; very rare ones add a level-up chime). */
	public static void announce(ServerPlayerEntity player, ItemStack stack, float chance) {
		Rarity rarity = Rarity.of(chance);
		player.sendMessage(message(stack, chance), false);
		player.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 1.0f, 1.0f);
		if (rarity == Rarity.VERY_RARE) {
			player.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.6f, 1.5f);
		}
		FOUND.invoker().found(player, stack, rarity, chance);
	}

	/** Who got the loot: the killer, or the player who broke the block or opened the chest. */
	@Nullable
	static ServerPlayerEntity finder(LootContext context) {
		for (var parameter : List.of(LootContextParameters.LAST_DAMAGE_PLAYER, LootContextParameters.ATTACKING_ENTITY,
				LootContextParameters.THIS_ENTITY)) {
			Entity entity = context.get(parameter);
			if (entity instanceof ServerPlayerEntity player) {
				return player;
			}
		}
		return null;
	}

	/** The loot function: announces the stack it's on (and leaves it as it is). */
	public static class Announce extends ConditionalLootFunction {
		public static final MapCodec<Announce> CODEC = RecordCodecBuilder.mapCodec(instance -> addConditionsField(instance)
				.and(Codec.floatRange(0.0f, 1.0f).fieldOf("chance").forGetter(f -> f.chance))
				.apply(instance, Announce::new));

		private final float chance;

		public Announce(List<LootCondition> conditions, float chance) {
			super(conditions);
			this.chance = chance;
		}

		@Override
		public LootFunctionType<Announce> getType() {
			return RARE_DROP;
		}

		@Override
		protected ItemStack process(ItemStack stack, LootContext context) {
			ServerPlayerEntity player = stack.isEmpty() ? null : finder(context);
			if (player != null) {
				announce(player, stack.copy(), this.chance);
			}
			return stack;
		}
	}
}
