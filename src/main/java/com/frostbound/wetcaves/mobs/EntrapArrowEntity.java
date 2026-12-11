package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.Entrapment;
import com.frostbound.wetcaves.WetCaves;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.world.World;

/**
 * An arrow of entrapment, loosed by an {@link ArchaicCryptidEntity} from over your head: a hit gives Entrapment
 * ({@code cryptidArrowEntrapTicks}). Can't be picked up.
 */
public class EntrapArrowEntity extends PersistentProjectileEntity {
	public EntrapArrowEntity(EntityType<? extends EntrapArrowEntity> type, World world) {
		super(type, world);
	}

	public EntrapArrowEntity(World world, LivingEntity owner) {
		super(WetCaves.ENTRAP_ARROW, owner, world, new ItemStack(Items.ARROW), null);
		this.pickupType = PickupPermission.DISALLOWED;
	}

	@Override
	protected ItemStack getDefaultItemStack() {
		return new ItemStack(Items.ARROW);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.getWorld().isClient && !this.inGround && this.age % 2 == 0) {
			this.getWorld().addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, this.getX(), this.getY(), this.getZ(), 0, 0, 0);
		}
	}

	@Override
	protected void onHit(LivingEntity target) {
		super.onHit(target);
		Entrapment.apply(target, WetCaves.options().cryptidArrowEntrapTicks, 0);
	}
}
