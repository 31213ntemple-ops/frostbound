package com.frostbound.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.component.ComponentType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.SpecialRecipeSerializer;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The gear made from what the Dry Forested Caves give (acacia, mushroom samples, spores, the ruins' loot):
 *
 * <ul>
 *   <li>{@link Fireglade}: the Fireglade headband, robes and sandals; a little cooling each, and a set bonus while hot.</li>
 *   <li>{@link MushroomTools}: the Mushroom Scythe (a hoe) and Mushroom Chopper (an axe), with mushroom break power,
 *   the Fungi Milestone, and the Fungal Harvest enchantment.</li>
 *   <li>{@link NetherBlade}: an unbreakable sword fed with lava, deadly to Frozen mobs.</li>
 *   <li>{@link SavannaBow}: a bow that changes with your temperature, and {@link IceBound}, the freezing its arrows do
 *   while you're Freezing.</li>
 * </ul>
 * Always registered, like the other items. Balance is in {@code caveGear} in config/frostbound.json.
 */
public final class CaveGear {
	/** Bosses, for the Nether Blade (a Frozen boss costs it more charges) and the Vision Dash (bosses ignore the vision). */
	public static final TagKey<EntityType<?>> BOSSES = TagKey.of(RegistryKeys.ENTITY_TYPE, Frostbound.id("bosses"));

	/** Mushroom blocks a Fungi Milestone tool has mined. */
	public static final ComponentType<Integer> MUSHROOMS_MINED = Registry.register(Registries.DATA_COMPONENT_TYPE,
			Frostbound.id("mushrooms_mined"), ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());
	/** Lava charges in a Nether Blade. */
	public static final ComponentType<Integer> LAVA_CHARGES = Registry.register(Registries.DATA_COMPONENT_TYPE,
			Frostbound.id("lava_charges"), ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());

	public static final RecipeSerializer<NetherBlade.FuelRecipe> NETHER_BLADE_FUELING = Registry.register(Registries.RECIPE_SERIALIZER,
			Frostbound.id("nether_blade_fueling"), new SpecialRecipeSerializer<>(NetherBlade.FuelRecipe::new));

	private CaveGear() {}

	/** A plain status effect (its attribute modifiers added with {@link StatusEffect#addAttributeModifier}). */
	public static class CaveEffect extends StatusEffect {
		public CaveEffect(StatusEffectCategory category, int color) {
			super(category, color);
		}
	}

	public static void init() {
		// Load the classes: their static fields register the items, armour, effects and passives.
		Object[] loaded = {Fireglade.HEADBAND, MushroomTools.SCYTHE, NetherBlade.NETHER_BLADE, SavannaBow.SAVANNA_BOW, IceBound.EFFECT};

		IceBound.init();
		SavannaBow.init();
		ServerTickEvents.END_WORLD_TICK.register(world -> {
			for (ServerPlayerEntity player : world.getPlayers()) {
				if ((player.age + player.getId()) % 5 == 0) {
					Fireglade.tick(player);
				}
			}
			IceBound.tick(world);
		});

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
			entries.addAfter(Items.LEATHER_BOOTS, Fireglade.HEADBAND, Fireglade.ROBES, Fireglade.SANDALS);
			entries.addAfter(Items.NETHERITE_SWORD, NetherBlade.NETHER_BLADE);
			entries.addAfter(Items.BOW, SavannaBow.SAVANNA_BOW);
			entries.addAfter(Items.NETHERITE_AXE, MushroomTools.CHOPPER);
		});
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries ->
				entries.addAfter(Items.NETHERITE_HOE, MushroomTools.CHOPPER, MushroomTools.SCYTHE));
		FrostboundEvents.init();
	}
}
