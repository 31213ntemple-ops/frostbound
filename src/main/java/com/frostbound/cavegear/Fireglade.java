package com.frostbound.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.compat.BodyTemperature;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Fireglade: light acacia-and-ember clothing for the Dry Forested Caves. Three pieces (no leggings): the
 * headband (1 armour), the robes (2) and the sandals (1).
 *
 * <ul>
 *   <li><b>Cooling</b> (each piece): a third of a step cooler for Tough As Nails ({@code firegladePiecesPerCoolingStep}),
 *   so the whole set is one step: standing in the caves (Burning, TAN's Hot) you only get Hot (TAN's Warm).</li>
 *   <li><b>Fireglade</b> (set bonus, all three, while Hot or Burning): +12 armour, +0.3 attack speed and +5 mining speed
 *   on giant mushrooms, through the Fireglade effect ({@link #EFFECT}), which comes and goes with the conditions.</li>
 * </ul>
 */
public final class Fireglade {
	/** Fireglade armour (counts towards the set, shows the passives). */
	public static final TagKey<Item> ITEMS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("fireglade"));
	/** Pieces in the set. */
	public static final int SET_SIZE = 3;

	/** frostbound:fireglade. Textures: textures/models/armor/fireglade_layer_1.png (no leggings, so no layer 2). */
	public static final RegistryEntry<ArmorMaterial> ARMOR_MATERIAL = Registry.registerReference(Registries.ARMOR_MATERIAL,
			Frostbound.id("fireglade"), new ArmorMaterial(
					new EnumMap<>(Map.of(
							ArmorItem.Type.BOOTS, 1,
							ArmorItem.Type.LEGGINGS, 0,
							ArmorItem.Type.CHESTPLATE, 2,
							ArmorItem.Type.HELMET, 1,
							ArmorItem.Type.BODY, 2)),
					15, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, () -> Ingredient.ofItems(Items.ACACIA_LOG),
					List.of(new ArmorMaterial.Layer(Frostbound.id("fireglade"))), 0.0f, 0.0f));
	/** Durability multiplier (leather 5, iron 15): headband 110, robes 160, sandals 130. */
	private static final int DURABILITY = 10;

	public static final Item HEADBAND = armor("fireglade_headband", ArmorItem.Type.HELMET);
	public static final Item ROBES = armor("fireglade_robes", ArmorItem.Type.CHESTPLATE);
	public static final Item SANDALS = armor("fireglade_sandals", ArmorItem.Type.BOOTS);
	public static final List<Item> ARMOR = List.of(HEADBAND, ROBES, SANDALS);

	/** The set bonus, while it holds: armour and attack speed here, mushroom mining speed read by {@link #mushroomMiningSpeed}. */
	public static final RegistryEntry<StatusEffect> EFFECT = Registry.registerReference(Registries.STATUS_EFFECT, Frostbound.id("fireglade"),
			new CaveGear.CaveEffect(StatusEffectCategory.BENEFICIAL, 0xF08A24)
					.addAttributeModifier(EntityAttributes.GENERIC_ARMOR, Frostbound.id("effect.fireglade_armor"),
							options().firegladeArmor, EntityAttributeModifier.Operation.ADD_VALUE)
					.addAttributeModifier(EntityAttributes.GENERIC_ATTACK_SPEED, Frostbound.id("effect.fireglade_attack_speed"),
							options().firegladeAttackSpeed, EntityAttributeModifier.Operation.ADD_VALUE));

	public static final Passive COOLING = Passives.register(new Passive("cooling", Formatting.AQUA, ITEMS,
			() -> new Object[] {options().firegladePiecesPerCoolingStep}));
	public static final Passive SET_BONUS = Passives.register(new Passive("fireglade", Formatting.GOLD, ITEMS, () -> {
		FrostboundConfig.CaveGearOptions c = options();
		return new Object[] {SET_SIZE, Passive.number(c.firegladeArmor), Passive.number(c.firegladeAttackSpeed), Passive.number(c.firegladeMushroomSpeed)};
	}));

	private Fireglade() {}

	private static Item armor(String name, ArmorItem.Type type) {
		return Registry.register(Registries.ITEM, Frostbound.id(name),
				new ArmorItem(ARMOR_MATERIAL, type, new Item.Settings().maxDamage(type.getMaxDamage(DURABILITY))));
	}

	static FrostboundConfig.CaveGearOptions options() {
		return FrostboundConfig.get().caveGear;
	}

	/** Fireglade pieces {@code player} wears. */
	public static int pieces(PlayerEntity player) {
		int count = 0;
		for (ItemStack stack : player.getArmorItems()) {
			if (stack.isIn(ITEMS)) {
				count++;
			}
		}
		return count;
	}

	/** Steps cooler Fireglade makes {@code player} for Tough As Nails: one for every {@code firegladePiecesPerCoolingStep} pieces. */
	public static int coolingSteps(PlayerEntity player) {
		return pieces(player) / Math.max(1, options().firegladePiecesPerCoolingStep);
	}

	/** Whether the set bonus should hold: all three pieces, Hot or Burning. */
	public static boolean bonusHolds(PlayerEntity player) {
		return pieces(player) >= SET_SIZE && BodyTemperature.of(player).isHot();
	}

	/** Mining speed added on giant mushroom blocks (0 without the set bonus). Works on either side (effects sync to their player). */
	public static double mushroomMiningSpeed(PlayerEntity player) {
		return player != null && player.hasStatusEffect(EFFECT) ? options().firegladeMushroomSpeed : 0.0;
	}

	/** Gives or takes the set bonus as the conditions change. Server side, a few times a second. */
	public static void tick(PlayerEntity player) {
		if (player.getWorld().isClient) {
			return;
		}
		boolean holds = player.isAlive() && bonusHolds(player);
		StatusEffectInstance current = player.getStatusEffect(EFFECT);
		if (holds && current == null) {
			player.addStatusEffect(new StatusEffectInstance(EFFECT, StatusEffectInstance.INFINITE, 0, true, false, true));
			if (player instanceof ServerPlayerEntity serverPlayer) {
				FrostboundEvents.trigger(serverPlayer, FrostboundEvents.FIREGLADE);
			}
		} else if (!holds && current != null) {
			player.removeStatusEffect(EFFECT);
		}
	}
}
