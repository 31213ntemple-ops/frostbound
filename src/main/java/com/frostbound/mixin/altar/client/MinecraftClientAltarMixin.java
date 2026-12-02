package com.frostbound.mixin.altar.client;

import com.frostbound.client.altar.AltarClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sneak-use at an altar (on one of its floating icons, or with the crosshair on it) goes to the altar instead of
 * anything else: vanilla would place a held block on it or use the item ({@link AltarClient#sneakUse}).
 */
@Mixin(MinecraftClient.class)
abstract class MinecraftClientAltarMixin {
	@Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
	private void frostbound$altarSneakUse(CallbackInfo ci) {
		if (AltarClient.sneakUse((MinecraftClient) (Object) this)) {
			ci.cancel();
		}
	}
}
