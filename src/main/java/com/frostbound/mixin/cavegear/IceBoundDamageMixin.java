package com.frostbound.mixin.cavegear;

import com.frostbound.cavegear.IceBound;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The hit that breaks an encased mob out of its ice does 150% damage ({@link IceBound#shatter}). */
@Mixin(LivingEntity.class)
public abstract class IceBoundDamageMixin {
	@ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
	private float frostbound$shatter(float amount, @Local(argsOnly = true) DamageSource source) {
		return amount * IceBound.shatter((LivingEntity) (Object) this, source);
	}
}
