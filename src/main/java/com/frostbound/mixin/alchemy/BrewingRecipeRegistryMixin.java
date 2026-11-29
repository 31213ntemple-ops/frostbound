package com.frostbound.mixin.alchemy;

import com.frostbound.alchemy.Concentrate;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.BrewingRecipeRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Concentrates brew like their base ingredient, with the potion boosted ({@link Concentrate#brew}): in any brewing stand,
 * by hand or by hopper.
 */
@Mixin(BrewingRecipeRegistry.class)
public abstract class BrewingRecipeRegistryMixin {
	@Inject(method = "isValidIngredient", at = @At("HEAD"), cancellable = true)
	private void frostbound$concentrateIsIngredient(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		Concentrate concentrate = Concentrate.isConcentrate(stack) ? Concentrate.of(stack) : null;
		if (concentrate != null) {
			cir.setReturnValue(((BrewingRecipeRegistry) (Object) this).isValidIngredient(concentrate.baseStack()));
		}
	}

	@Inject(method = "hasRecipe", at = @At("HEAD"), cancellable = true)
	private void frostbound$concentrateRecipe(ItemStack input, ItemStack ingredient, CallbackInfoReturnable<Boolean> cir) {
		Concentrate concentrate = Concentrate.isConcentrate(ingredient) ? Concentrate.of(ingredient) : null;
		if (concentrate != null) {
			cir.setReturnValue(((BrewingRecipeRegistry) (Object) this).hasRecipe(input, concentrate.baseStack()));
		}
	}

	@Inject(method = "craft", at = @At("HEAD"), cancellable = true)
	private void frostbound$brewConcentrate(ItemStack ingredient, ItemStack input, CallbackInfoReturnable<ItemStack> cir) {
		Concentrate concentrate = Concentrate.isConcentrate(ingredient) ? Concentrate.of(ingredient) : null;
		if (concentrate != null && !input.isEmpty()) {
			cir.setReturnValue(concentrate.brew((BrewingRecipeRegistry) (Object) this, input));
		}
	}
}
