package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.Entrapment;
import com.frostbound.wetcaves.WetCaves;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

/**
 * A Forestling's seed pod: slow, straight (no gravity), easy to sidestep. A hit gives {@code Entrapment}
 * ({@code forestlingSeedEntrapTicks}) and a little damage; anything solid bursts it.
 */
public class EntrapSeedEntity extends ThrownItemEntity {
	public EntrapSeedEntity(EntityType<? extends EntrapSeedEntity> type, World world) {
		super(type, world);
	}

	public EntrapSeedEntity(World world, LivingEntity owner) {
		super(WetCaves.ENTRAP_SEED, owner, world);
	}

	@Override
	protected Item getDefaultItem() {
		return WetCaves.ENTRAPPING_SEED;
	}

	@Override
	protected double getGravity() {
		return 0.0;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.getWorld() instanceof ServerWorld world) {
			if (this.age % 2 == 0) {
				world.spawnParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.getX(), this.getY(), this.getZ(), 1, 0.02, 0.02, 0.02, 0);
			}
			if (this.age > 100) {
				this.burst(world);
			}
		}
	}

	@Override
	protected boolean canHit(Entity entity) {
		return !(entity instanceof TreeMobEntity) && !(entity instanceof WardShieldEntity) && super.canHit(entity);
	}

	@Override
	protected void onEntityHit(EntityHitResult result) {
		super.onEntityHit(result);
		if (result.getEntity() instanceof LivingEntity target && this.getWorld() instanceof ServerWorld world) {
			target.damage(world.getDamageSources().mobProjectile(this, this.getOwner() instanceof LivingEntity l ? l : null), 2.0f);
			Entrapment.apply(target, WetCaves.options().forestlingSeedEntrapTicks, 0);
		}
	}

	@Override
	protected void onCollision(HitResult result) {
		super.onCollision(result);
		if (this.getWorld() instanceof ServerWorld world) {
			this.burst(world);
		}
	}

	private void burst(ServerWorld world) {
		world.spawnParticles(ParticleTypes.COMPOSTER, this.getX(), this.getY(), this.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
		world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_AZALEA_LEAVES_BREAK, SoundCategory.HOSTILE, 0.8f, 1.2f);
		this.discard();
	}
}
