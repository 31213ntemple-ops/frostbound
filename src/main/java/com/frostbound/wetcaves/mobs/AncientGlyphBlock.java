package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * An Ancient Glyph set into the ground by an {@link OvergrownZombieEntity}: while it stands, the zombie can't be
 * hurt. Mined with a pickaxe (it drops nothing). It crumbles on its own if its thrower is gone (dead, or nowhere
 * loaded) for {@link #ORPHAN_TICKS}, or after {@code glyphLifetimeTicks}.
 */
public class AncientGlyphBlock extends BlockWithEntity {
	public static final MapCodec<AncientGlyphBlock> CODEC = createCodec(AncientGlyphBlock::new);
	static final int ORPHAN_TICKS = 100;

	public AncientGlyphBlock(Settings settings) {
		super(settings);
	}

	@Override
	protected MapCodec<? extends BlockWithEntity> getCodec() {
		return CODEC;
	}

	@Override
	protected BlockRenderType getRenderType(BlockState state) {
		return BlockRenderType.MODEL;
	}

	@Override
	public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
		return new Entity(pos, state);
	}

	@Override
	public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
		return world.isClient ? null : validateTicker(type, WetCaves.ANCIENT_GLYPH_ENTITY, (w, pos, s, glyph) -> glyph.serverTick((ServerWorld) w, pos));
	}

	@Override
	public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
		if (random.nextInt(3) == 0) {
			world.addParticle(ParticleTypes.GLOW, pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(),
					0, 0.02, 0);
		}
	}

	/** The glyph's thrower and age. */
	public static class Entity extends BlockEntity {
		private @Nullable UUID owner;
		private int age, orphaned;

		public Entity(BlockPos pos, BlockState state) {
			super(WetCaves.ANCIENT_GLYPH_ENTITY, pos, state);
		}

		public void setOwner(UUID owner) {
			this.owner = owner;
			this.markDirty();
		}

		public @Nullable UUID owner() {
			return this.owner;
		}

		void serverTick(ServerWorld world, BlockPos pos) {
			this.age++;
			if (this.age % 20 != 0) {
				return;
			}
			net.minecraft.entity.Entity thrower = this.owner == null ? null : world.getEntity(this.owner);
			this.orphaned = thrower != null && thrower.isAlive() ? 0 : this.orphaned + 20;
			if (this.orphaned >= ORPHAN_TICKS || this.age >= WetCaves.options().glyphLifetimeTicks) {
				world.removeBlock(pos, false);
				world.spawnParticles(ParticleTypes.GLOW, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, 0.3, 0.3, 0.3, 0.04);
				world.playSound(null, pos, SoundEvents.BLOCK_DEEPSLATE_BREAK, SoundCategory.BLOCKS, 1.0f, 0.7f);
			}
		}

		@Override
		protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
			super.readNbt(nbt, registries);
			this.owner = nbt.containsUuid("Owner") ? nbt.getUuid("Owner") : null;
			this.age = nbt.getInt("Age");
		}

		@Override
		protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
			super.writeNbt(nbt, registries);
			if (this.owner != null) {
				nbt.putUuid("Owner", this.owner);
			}
			nbt.putInt("Age", this.age);
		}
	}
}
