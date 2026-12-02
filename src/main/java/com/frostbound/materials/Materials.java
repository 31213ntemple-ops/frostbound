package com.frostbound.materials;

import com.frostbound.Frostbound;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.livingtrees.LivingWoodBlock;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;

/**
 * Crafting materials of the caves' progression, some of them ahead of the cave that will give them:
 *
 * <ul>
 *   <li><b>Silk:</b> a rare drop from spiders (5%).</li>
 *   <li><b>Duplex Crystal:</b> a rare drop from Cryptic Husks (10%), which come with the Wet Caves; unobtainable until
 *   then.</li>
 *   <li><b>Hallucinogenic Condensation:</b> a duplex crystal in 12 Mushroom Samples a slot.</li>
 *   <li><b>Ancient Tome:</b> a book in 4 living wood; the base of the scrolls and books.</li>
 *   <li><b>Ancient Fragment:</b> a common drop from the Wet Caves' mobs; unobtainable until then.</li>
 *   <li><b>Heart of the Safari:</b> 64 living wood in 64 acacia logs a side; the Savanna Bow's core.</li>
 *   <li><b>Living Wood:</b> the flesh of the Wet Forested Caves' living trees ({@link LivingWoodBlock}), under their bark.</li>
 * </ul>
 * The recipes are in data/frostbound/recipe (the ones that take stacks are {@code frostbound:crafting_counted}).
 */
public final class Materials {
	public static final Item SILK = item("silk", new Item(new Item.Settings()));
	public static final Item DUPLEX_CRYSTAL = item("duplex_crystal", new Item(new Item.Settings().rarity(Rarity.UNCOMMON)));
	public static final Item HALLUCINOGENIC_CONDENSATION = item("hallucinogenic_condensation",
			new Item(new Item.Settings().rarity(Rarity.UNCOMMON)));
	public static final Item ANCIENT_TOME = item("ancient_tome", new Item(new Item.Settings().maxCount(16)));
	public static final Item ANCIENT_FRAGMENT = item("ancient_fragment", new Item(new Item.Settings()));
	public static final Item HEART_OF_THE_SAFARI = item("heart_of_the_safari", new Item(new Item.Settings().rarity(Rarity.RARE)));

	public static final Block LIVING_WOOD = Registry.register(Registries.BLOCK, Frostbound.id("living_wood"),
			new LivingWoodBlock(AbstractBlock.Settings.copy(Blocks.ACACIA_LOG).mapColor(MapColor.DARK_GREEN).sounds(LivingWoodBlock.SOUNDS)));
	public static final Item LIVING_WOOD_ITEM = item("living_wood", new BlockItem(LIVING_WOOD, new Item.Settings()));

	private Materials() {}

	private static Item item(String name, Item item) {
		return Registry.register(Registries.ITEM, Frostbound.id(name), item);
	}

	public static void init() {
		FlammableBlockRegistry.getDefaultInstance().add(LIVING_WOOD, 5, 5);
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> {
			entries.addAfter(Items.STRING, SILK);
			entries.addAfter(DryCaves.COMPRESSED_COAL, DUPLEX_CRYSTAL, HALLUCINOGENIC_CONDENSATION, ANCIENT_FRAGMENT, ANCIENT_TOME,
					HEART_OF_THE_SAFARI);
		});
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.BUILDING_BLOCKS).register(entries -> entries.addAfter(Items.STRIPPED_ACACIA_WOOD, LIVING_WOOD_ITEM));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries -> entries.addAfter(Items.ACACIA_LOG, LIVING_WOOD_ITEM));
	}
}
