package com.frostbound.mixin.crafting;

import com.frostbound.crafting.CountedShapedRecipe;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Taking a {@link CountedShapedRecipe}'s result takes the rest of each slot's count: worked out before vanilla takes one
 * of each (which updates the result, and the grid may no longer match), taken after.
 */
@Mixin(CraftingResultSlot.class)
public abstract class CraftingResultSlotMixin extends Slot {
	@Shadow
	@Final
	private RecipeInputInventory input;

	@Unique
	private int[] frostbound$extra;

	private CraftingResultSlotMixin(Inventory inventory, int index, int x, int y) {
		super(inventory, index, x, y);
	}

	@Inject(method = "onTakeItem", at = @At("HEAD"))
	private void frostbound$planExtra(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
		this.frostbound$extra = CountedShapedRecipe.extraUse(this.inventory, this.input);
	}

	@Inject(method = "onTakeItem", at = @At("TAIL"))
	private void frostbound$takeExtra(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
		int[] extra = this.frostbound$extra;
		this.frostbound$extra = null;
		if (extra == null) {
			return;
		}
		for (int i = 0; i < extra.length; i++) {
			if (extra[i] > 0) {
				this.input.removeStack(i, extra[i]);
			}
		}
	}
}
