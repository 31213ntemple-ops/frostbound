package com.frostbound.alchemy;

import com.frostbound.config.FrostboundConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.potion.Potions;
import net.minecraft.recipe.BrewingRecipeRegistry;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.StringHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A concentrate: a brewing ingredient (its base, e.g. sugar) boosted in the Distillation Machine. In a brewing stand it
 * does what its base does, and the potion comes out longer ({@code secondsPerRedstoneSlot}, 30 s, per redstone slot) and
 * stronger ({@code potencyPerLuminescenceSlot}, 12.5%, per Luminescence slot).
 *
 * Strength is a potion's level: the level is scaled by the bonus and rounded to the nearest whole level (so +50% turns
 * level I into II, and +25% leaves it at I but makes III out of II), never below what it was. Instant effects keep their
 * (instant) duration. The tooltip shows exactly what comes out.
 *
 * Named after its slots: 2 redstone slots make it "Lengthy", 4 "Very Lengthy", 6 "Ultra Lengthy"; Luminescence slots
 * likewise "Strong", "Very Strong", "Ultra Strong": "Lengthy Strong Sugar Concentrate".
 */
public record Concentrate(RegistryEntry<Item> base, int redstoneSlots, int luminescenceSlots) {
	public static final Codec<Concentrate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Registries.ITEM.getEntryCodec().fieldOf("base").forGetter(Concentrate::base),
			Codec.INT.optionalFieldOf("redstone_slots", 0).forGetter(Concentrate::redstoneSlots),
			Codec.INT.optionalFieldOf("luminescence_slots", 0).forGetter(Concentrate::luminescenceSlots)
	).apply(instance, Concentrate::new));
	public static final PacketCodec<RegistryByteBuf, Concentrate> PACKET_CODEC = PacketCodec.tuple(
			PacketCodecs.registryEntry(RegistryKeys.ITEM), Concentrate::base,
			PacketCodecs.VAR_INT, Concentrate::redstoneSlots,
			PacketCodecs.VAR_INT, Concentrate::luminescenceSlots,
			Concentrate::new);

	/** A brewing registry for tooltips (Fabric's brewing recipe event runs for it too, so modded recipes are in it). */
	private static BrewingRecipeRegistry tooltipRegistry;

	static FrostboundConfig.AlchemyOptions options() {
		return FrostboundConfig.get().alchemy;
	}

	public static Concentrate of(ItemStack stack) {
		return stack.get(Alchemy.CONCENTRATE);
	}

	public static boolean isConcentrate(ItemStack stack) {
		return stack.isOf(Alchemy.CONCENTRATE_ITEM) && stack.contains(Alchemy.CONCENTRATE);
	}

	public static ItemStack stack(Item base, int redstoneSlots, int luminescenceSlots) {
		ItemStack stack = new ItemStack(Alchemy.CONCENTRATE_ITEM);
		stack.set(Alchemy.CONCENTRATE, new Concentrate(Registries.ITEM.getEntry(base), redstoneSlots, luminescenceSlots));
		return stack;
	}

	public ItemStack baseStack() {
		return new ItemStack(base);
	}

	/** Seconds added to each effect's duration. */
	public int extraSeconds() {
		return redstoneSlots * options().secondsPerRedstoneSlot;
	}

	/** Strength added, 0.125 a Luminescence slot (0.5 = +50%). */
	public double potency() {
		return luminescenceSlots * options().potencyPerLuminescenceSlot;
	}

	/** The effect boosted: longer (unless instant or endless), and its level scaled by the potency and rounded. */
	public StatusEffectInstance boost(StatusEffectInstance effect) {
		int duration = effect.getDuration();
		if (!effect.getEffectType().value().isInstant() && !effect.isInfinite()) {
			duration += extraSeconds() * 20;
		}
		int level = effect.getAmplifier() + 1;
		int boosted = (int) Math.round(level * (1.0 + potency()));
		int amplifier = Math.max(effect.getAmplifier(), Math.min(255, boosted) - 1);
		return new StatusEffectInstance(effect.getEffectType(), duration, amplifier, effect.isAmbient(), effect.shouldShowParticles(), effect.shouldShowIcon());
	}

	/** The prefixes for its slots ("Lengthy Strong "), or empty. */
	public MutableText prefixes() {
		MutableText text = Text.empty();
		String length = tier(redstoneSlots, "lengthy");
		String strength = tier(luminescenceSlots, "strong");
		if (length != null) {
			text.append(Text.translatable("concentrate.frostbound.prefix." + length)).append(" ");
		}
		if (strength != null) {
			text.append(Text.translatable("concentrate.frostbound.prefix." + strength)).append(" ");
		}
		return text;
	}

	/** "lengthy" for 2–3 slots, "very_lengthy" for 4–5, "ultra_lengthy" for 6 or more, null under 2. */
	private static String tier(int slots, String word) {
		return slots >= 6 ? "ultra_" + word : slots >= 4 ? "very_" + word : slots >= 2 ? word : null;
	}

	/** "Lengthy Strong Sugar Concentrate". */
	public Text name() {
		return Text.translatable("item.frostbound.concentrate.of", prefixes().append(baseStack().getName()));
	}

	/**
	 * Brewing this concentrate into {@code input}: whatever its base would make of it, boosted. If the base makes
	 * nothing of it, the input is left as it is.
	 */
	public ItemStack brew(BrewingRecipeRegistry registry, ItemStack input) {
		ItemStack base = baseStack();
		if (!registry.hasRecipe(input, base)) {
			return input;
		}
		return boostPotion(registry.craft(base, input));
	}

	/** {@code potion} with every effect boosted and a name to match ("Lengthy Strong Potion of Swiftness"). */
	public ItemStack boostPotion(ItemStack potion) {
		PotionContentsComponent contents = potion.get(DataComponentTypes.POTION_CONTENTS);
		if (contents == null || !contents.hasEffects()) {
			return potion;
		}
		List<StatusEffectInstance> boosted = new ArrayList<>();
		for (StatusEffectInstance effect : contents.getEffects()) {
			boosted.add(boost(effect));
		}
		Text name = potion.getName();
		ItemStack result = potion.copy();
		result.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Optional.empty(), Optional.of(contents.getColor()), boosted));
		result.set(DataComponentTypes.CUSTOM_NAME, prefixes().append(name).styled(style -> style.withItalic(false)));
		return result;
	}

	/** What brewing it into an awkward potion makes, or EMPTY if its base makes nothing of one (redstone, glowstone...). */
	public ItemStack preview() {
		ItemStack awkward = PotionContentsComponent.createStack(Items.POTION, Potions.AWKWARD);
		ItemStack brewed = brew(registry(), awkward);
		return brewed == awkward ? ItemStack.EMPTY : brewed;
	}

	static synchronized BrewingRecipeRegistry registry() {
		if (tooltipRegistry == null) {
			tooltipRegistry = BrewingRecipeRegistry.create(FeatureFlags.VANILLA_FEATURES);
		}
		return tooltipRegistry;
	}

	/** The colour of what it brews (for the item's liquid), or an amber if it brews nothing on its own. */
	public int color() {
		ItemStack preview = preview();
		PotionContentsComponent contents = preview.get(DataComponentTypes.POTION_CONTENTS);
		return contents == null ? 0xE0A040 : contents.getColor();
	}

	/** The tooltip: the exact effects, strength bonus and durations it brews, or what it adds when used like its base. */
	public void appendTooltip(List<Text> tooltip) {
		ItemStack preview = preview();
		if (!preview.isEmpty()) {
			tooltip.add(Text.translatable("item.frostbound.concentrate.brews", preview.getName()).formatted(Formatting.GRAY));
			PotionContentsComponent contents = preview.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT);
			for (StatusEffectInstance effect : contents.getEffects()) {
				MutableText line = Text.translatable(effect.getTranslationKey());
				if (effect.getAmplifier() > 0) {
					line = Text.translatable("potion.withAmplifier", line, Text.translatable("potion.potency." + effect.getAmplifier()));
				}
				if (!effect.getEffectType().value().isInstant()) {
					line = Text.translatable("potion.withDuration", line, StringHelper.formatTicks(effect.getDuration(), 20.0f));
				}
				tooltip.add(Text.literal(" ").append(line).formatted(effect.getEffectType().value().getCategory().getFormatting()));
			}
		} else {
			tooltip.add(Text.translatable("item.frostbound.concentrate.used_like", baseStack().getName()).formatted(Formatting.GRAY));
		}
		if (redstoneSlots > 0) {
			tooltip.add(Text.translatable("item.frostbound.concentrate.duration", extraSeconds()).formatted(Formatting.BLUE));
		}
		if (luminescenceSlots > 0) {
			tooltip.add(Text.translatable("item.frostbound.concentrate.potency",
					com.frostbound.passives.Passive.number(potency() * 100)).formatted(Formatting.BLUE));
		}
	}

	/** The concentrate item: named and described from its {@link Concentrate} component. */
	public static class ConcentrateItem extends Item {
		public ConcentrateItem(Settings settings) {
			super(settings);
		}

		@Override
		public Text getName(ItemStack stack) {
			Concentrate concentrate = of(stack);
			return concentrate == null ? super.getName(stack) : concentrate.name();
		}

		@Override
		public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
			Concentrate concentrate = of(stack);
			if (concentrate != null) {
				concentrate.appendTooltip(tooltip);
			}
		}
	}
}
