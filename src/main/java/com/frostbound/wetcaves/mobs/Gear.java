package com.frostbound.wetcaves.mobs;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.World;

/** Helpers for the gear the tree's mobs wear (none of it ever drops). */
public final class Gear {
	private Gear() {}

	/** {@code item} with {@code enchantment} at {@code level} (unchanged if the enchantment isn't loaded). */
	public static ItemStack enchanted(World world, Item item, RegistryKey<Enchantment> enchantment, int level) {
		ItemStack stack = new ItemStack(item);
		world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(enchantment).ifPresent(e -> stack.addEnchantment(e, level));
		return stack;
	}
}
