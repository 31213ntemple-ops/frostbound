package com.frostbound.mixin.crafting;

import com.frostbound.crafting.CountedShapedRecipe;
import net.minecraft.block.CrafterBlock;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Crafters take one of each slot, so they can't make {@link CountedShapedRecipe}s. */
@Mixin(CrafterBlock.class)
public abstract class CrafterBlockMixin {
	@Inject(method = "getCraftingRecipe", at = @At("RETURN"), cancellable = true)
	private static void frostbound$noCountedRecipes(World world, CraftingRecipeInput input,
			CallbackInfoReturnable<Optional<RecipeEntry<CraftingRecipe>>> cir) {
		if (cir.getReturnValue().filter(entry -> entry.value() instanceof CountedShapedRecipe).isPresent()) {
			cir.setReturnValue(Optional.empty());
		}
	}
}
