package com.frostbound.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.mushrooms.MushroomMining;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.block.Block;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ToolMaterial;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * The mushroom tools: the Mushroom Scythe (a hoe, for caps) and the Mushroom Chopper (an axe, for stems).
 *
 * <ul>
 *   <li><b>Mushroom break power</b>: how many giant mushroom blocks one break takes (a hoe on a cap, an axe on the stem's
 *   active layer; {@code mushrooms.MushroomMining}). Both start at 6 (a netherite hoe is 5).</li>
 *   <li><b>Fungi Milestone</b> (both): +1 break power for every 250 mushroom blocks the tool has mined, up to +4. The count
 *   is kept on the tool ({@link CaveGear#MUSHROOMS_MINED}).</li>
 *   <li><b>Fungal Harvest</b> (enchantment, I–III, any hoe or axe, from the Nether ruins' chests): +1 break power a level.</li>
 * </ul>
 */
public final class MushroomTools {
	/** Tools with the Fungi Milestone. */
	public static final TagKey<Item> FUNGI_MILESTONE_ITEMS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("fungi_milestone"));
	public static final TagKey<Item> REPAIRS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("mushroom_tool_materials"));
	public static final RegistryKey<Enchantment> FUNGAL_HARVEST = RegistryKey.of(RegistryKeys.ENCHANTMENT, Frostbound.id("fungal_harvest"));

	/** An item with a mushroom break power of its own (instead of its tier's). */
	public interface MushroomTool {
		int baseBreakPower();
	}

	/** Iron's tier and a little faster; the attack numbers are set on each tool. */
	public static final ToolMaterial MATERIAL = new ToolMaterial() {
		@Override public int getDurability() { return 1000; }
		@Override public float getMiningSpeedMultiplier() { return 7.0f; }
		@Override public float getAttackDamage() { return 0.0f; }
		@Override public TagKey<Block> getInverseTag() { return BlockTags.INCORRECT_FOR_IRON_TOOL; }
		@Override public int getEnchantability() { return 14; }
		@Override public Ingredient getRepairIngredient() { return Ingredient.fromTag(REPAIRS); }
	};

	/** A hoe, only a hoe (not an axe): 7 attack damage, 0.7 attack speed. */
	public static class ScytheItem extends HoeItem implements MushroomTool {
		public ScytheItem(Settings settings) {
			super(MATERIAL, settings);
		}

		@Override
		public int baseBreakPower() {
			return FrostboundConfig.get().caveGear.scytheBreakPower;
		}
	}

	/** An axe, only an axe (not a hoe): 6 attack damage, 0.9 attack speed. */
	public static class ChopperItem extends AxeItem implements MushroomTool {
		public ChopperItem(Settings settings) {
			super(MATERIAL, settings);
		}

		@Override
		public int baseBreakPower() {
			return FrostboundConfig.get().caveGear.chopperBreakPower;
		}
	}

	public static final Item SCYTHE = Registry.register(Registries.ITEM, Frostbound.id("mushroom_scythe"),
			new ScytheItem(new Item.Settings().attributeModifiers(attack(7.0, 0.7))));
	public static final Item CHOPPER = Registry.register(Registries.ITEM, Frostbound.id("mushroom_chopper"),
			new ChopperItem(new Item.Settings().attributeModifiers(attack(6.0, 0.9))));

	public static final Passive FUNGI_MILESTONE = Passives.register(new Passive("fungi_milestone", Formatting.GREEN,
			stack -> stack.isIn(FUNGI_MILESTONE_ITEMS), stack -> {
				FrostboundConfig.CaveGearOptions c = FrostboundConfig.get().caveGear;
				return new Object[] {c.milestoneBlocks, c.milestoneMaxBonus, mined(stack), milestoneBonus(stack)};
			}));

	private MushroomTools() {}

	/** Attack damage and speed as the tooltip shows them (a player's base damage is 1 and base speed 4). */
	private static AttributeModifiersComponent attack(double damage, double speed) {
		return AttributeModifiersComponent.builder()
				.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID,
						damage - 1.0, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
				.add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(Item.BASE_ATTACK_SPEED_MODIFIER_ID,
						speed - 4.0, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
				.build();
	}

	/** Mushroom blocks this tool has mined. */
	public static int mined(ItemStack stack) {
		return stack.getOrDefault(CaveGear.MUSHROOMS_MINED, 0);
	}

	/** The Fungi Milestone's break power: +1 for every {@code milestoneBlocks} mined, up to {@code milestoneMaxBonus}. */
	public static int milestoneBonus(ItemStack stack) {
		if (!stack.isIn(FUNGI_MILESTONE_ITEMS)) {
			return 0;
		}
		FrostboundConfig.CaveGearOptions c = FrostboundConfig.get().caveGear;
		return Math.min(c.milestoneMaxBonus, mined(stack) / Math.max(1, c.milestoneBlocks));
	}

	/** Fungal Harvest's level on {@code stack} (no registry needed: it's matched by key). */
	/** 0 to 4: how far along its Fungi Milestones a tool is, in quarters of the most it can get (its look, in the item model). */
	public static int milestoneStage(ItemStack stack) {
		int max = Math.max(1, FrostboundConfig.get().caveGear.milestoneMaxBonus);
		return Math.min(4, milestoneBonus(stack) * 4 / max);
	}

	public static int fungalHarvestLevel(ItemStack stack) {
		ItemEnchantmentsComponent enchantments = stack.getEnchantments();
		for (Object2IntMap.Entry<RegistryEntry<Enchantment>> entry : enchantments.getEnchantmentEntries()) {
			if (entry.getKey().matchesKey(FUNGAL_HARVEST)) {
				return entry.getIntValue();
			}
		}
		return 0;
	}

	/** Break power on top of the tool's own: the Fungi Milestone and Fungal Harvest. */
	public static int bonusBreakPower(ItemStack stack) {
		return milestoneBonus(stack) + fungalHarvestLevel(stack) * FrostboundConfig.get().caveGear.fungalHarvestPerLevel;
	}

	/**
	 * {@code player} mined {@code count} giant mushroom blocks with {@code tool} in one break: a Fungi Milestone tool
	 * counts them, and says so when it passes a milestone.
	 */
	public static void mined(PlayerEntity player, ItemStack tool, int count) {
		if (count <= 0 || player.isCreative() || !tool.isIn(FUNGI_MILESTONE_ITEMS)) {
			return;
		}
		int before = milestoneBonus(tool);
		tool.set(CaveGear.MUSHROOMS_MINED, (int) Math.min(Integer.MAX_VALUE, (long) mined(tool) + count));
		int after = milestoneBonus(tool);
		if (after > before) {
			player.sendMessage(Text.translatable("frostbound.fungi_milestone.reached", tool.getName(), after,
					MushroomMining.shownBreakPower(tool)).formatted(Formatting.GREEN), true);
			if (after >= FrostboundConfig.get().caveGear.milestoneMaxBonus && player instanceof ServerPlayerEntity serverPlayer) {
				FrostboundEvents.trigger(serverPlayer, FrostboundEvents.FUNGI_MILESTONE);
			}
		}
	}
}
