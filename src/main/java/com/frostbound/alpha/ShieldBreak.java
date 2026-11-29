package com.frostbound.alpha;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;

/** Breaking a raised shield, like an axe does (the guard drops, the break sound plays), for the pack's Shield Rip and the Alpha's Maul. */
public final class ShieldBreak {
	private ShieldBreak() {}

	/** If {@code target} is a player holding up a shield, knocks it down for {@code ticks}; true if it did. */
	public static boolean breakShield(LivingEntity target, int ticks) {
		if (!(target instanceof PlayerEntity player) || !player.isBlocking()) {
			return false;
		}
		Item item = player.getActiveItem().getItem();
		player.disableShield();
		player.getItemCooldownManager().set(item, ticks);
		return true;
	}
}
