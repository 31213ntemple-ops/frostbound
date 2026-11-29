package com.frostbound.mixin.cavegear;

import com.frostbound.cavegear.IceBound;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An Ice Bound mob (rooted or encased) does nothing: no goals, no brain, no pathing, no looking round. */
@Mixin(MobEntity.class)
public abstract class MobEntityIceBoundMixin extends LivingEntity {
	protected MobEntityIceBoundMixin(EntityType<? extends LivingEntity> type, World world) {
		super(type, world);
	}

	@Inject(method = "tickNewAi", at = @At("HEAD"), cancellable = true)
	private void frostbound$frozenStill(CallbackInfo ci) {
		if (IceBound.isBound(this)) {
			this.setVelocity(0.0, Math.min(0.0, this.getVelocity().y), 0.0);
			this.forwardSpeed = 0.0f;
			this.sidewaysSpeed = 0.0f;
			this.jumping = false;
			ci.cancel();
		}
	}
}
