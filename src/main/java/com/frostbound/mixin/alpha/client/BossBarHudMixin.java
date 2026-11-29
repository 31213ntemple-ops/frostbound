package com.frostbound.mixin.alpha.client;

import com.frostbound.client.alpha.AlphaBarHitches;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.entity.boss.BossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Alpha's phase hitches over its boss bar, once vanilla has drawn the bar (see AlphaBarHitches). */
@Mixin(BossBarHud.class)
public abstract class BossBarHudMixin {
	@Inject(method = "renderBossBar(Lnet/minecraft/client/gui/DrawContext;IILnet/minecraft/entity/boss/BossBar;)V", at = @At("TAIL"))
	private void frostbound$drawHitches(DrawContext context, int x, int y, BossBar bar, CallbackInfo ci) {
		AlphaBarHitches.draw(context, x, y, bar);
	}
}
