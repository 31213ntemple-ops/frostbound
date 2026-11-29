package com.frostbound.alchemy;

import com.frostbound.Frostbound;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.component.ComponentType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;

/**
 * Alchemy: potion-making past vanilla's, with what the Dry Forested Caves give (spores, Mushroom Samples, Luminescence).
 *
 * <ul>
 *   <li>The alchemy station ({@link AlchemyStation}): a multiblock placed from one item, a little spruce table with a
 *   brewing stand, the Distillation Machine and the Mixing Cauldron.</li>
 *   <li>The Distillation Machine ({@link DistillationScreenHandler}) makes concentrates ({@link Concentrate}), brewing
 *   ingredients boosted for duration and strength, which any brewing stand takes in place of their base
 *   (mixin.alchemy.BrewingRecipeRegistryMixin).</li>
 *   <li>The Mixing Cauldron ({@link MixingCauldronBlock}) blends 2–5 potions into one bottle.</li>
 *   <li>Luminescence: from froglights mined with an iron pickaxe or better (0–2; Silk Touch keeps the froglight).
 *   That's the froglight loot tables, data/minecraft/loot_table/blocks/*_froglight.json.</li>
 * </ul>
 * Balance in {@code alchemy} in config/frostbound.json.
 */
public final class Alchemy {
	public static final Item LUMINESCENCE = Registry.register(Registries.ITEM, Frostbound.id("luminescence"), new Item(new Item.Settings()));

	public static final ComponentType<Concentrate> CONCENTRATE = Registry.register(Registries.DATA_COMPONENT_TYPE, Frostbound.id("concentrate"),
			ComponentType.<Concentrate>builder().codec(Concentrate.CODEC).packetCodec(Concentrate.PACKET_CODEC).build());
	public static final Item CONCENTRATE_ITEM = Registry.register(Registries.ITEM, Frostbound.id("concentrate"),
			new Concentrate.ConcentrateItem(new Item.Settings().maxCount(16)));

	public static final Block DISTILLATION_MACHINE = Registry.register(Registries.BLOCK, Frostbound.id("distillation_machine"),
			new DistillationMachineBlock(AbstractBlock.Settings.create().mapColor(MapColor.ORANGE).strength(1.5f)
					.sounds(BlockSoundGroup.COPPER).luminance(state -> 4).pistonBehavior(PistonBehavior.BLOCK).nonOpaque()));
	public static final Block MIXING_CAULDRON = Registry.register(Registries.BLOCK, Frostbound.id("mixing_cauldron"),
			new MixingCauldronBlock(AbstractBlock.Settings.copy(Blocks.CAULDRON).pistonBehavior(PistonBehavior.BLOCK)));
	public static final BlockEntityType<MixingCauldronBlockEntity> MIXING_CAULDRON_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
			Frostbound.id("mixing_cauldron"), BlockEntityType.Builder.create(MixingCauldronBlockEntity::new, MIXING_CAULDRON).build());

	public static final Item STATION_ITEM = Registry.register(Registries.ITEM, Frostbound.id("alchemy_station"),
			new AlchemyStationItem(new Item.Settings().maxCount(1)));

	public static final ScreenHandlerType<DistillationScreenHandler> DISTILLATION_SCREEN = Registry.register(Registries.SCREEN_HANDLER,
			Frostbound.id("distillation_machine"), new ScreenHandlerType<>(DistillationScreenHandler::new, FeatureFlags.VANILLA_FEATURES));

	private Alchemy() {}

	public static void init() {
		// Breaking any block of a station takes the whole station down and gives the item back (instead of that block's drop).
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
				!(world instanceof ServerWorld serverWorld) || !AlchemyStation.dismantle(serverWorld, pos, player));

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL).register(entries -> entries.addAfter(Items.BREWING_STAND, STATION_ITEM));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> entries.addAfter(Items.GLOWSTONE_DUST, LUMINESCENCE));
	}
}
