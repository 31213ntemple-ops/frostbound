package com.frostbound.mixin.cavegear;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The Savanna Bow's Neutral arrows pierce: vanilla only sets the pierce level from enchantments. */
@Mixin(PersistentProjectileEntity.class)
public interface PersistentProjectileEntityAccessor {
	@Invoker("setPierceLevel")
	void frostbound$setPierceLevel(byte level);
}
