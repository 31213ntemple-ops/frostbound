package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A line of an Ancient Disciple's glyph, carved for a moment into the ground. It stands in for the block that was
 * there (kept in its block entity) and puts it back by itself at {@code revertAt}, so the ground always comes back,
 * whatever happens to the disciple. {@link #ACTIVE}: dim while it charges (the tell), blazing when it strikes.
 * Unbreakable while it lasts, and it drops nothing.
 */
public class GlyphLineBlock extends BlockWithEntity {
	public static final MapCodec<GlyphLineBlock> CODEC = createCodec(GlyphLineBlock::new);
	public static final BooleanProperty ACTIVE = BooleanProperty.of("active");

	public GlyphLineBlock(Settings settings) {
		super(settings);
		this.setDefaultState(this.getDefaultState().with(ACTIVE, false));
	}

	@Override
	protected MapCodec<? extends BlockWithEntity> getCodec() {
		return CODEC;
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(ACTIVE);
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
		return world.isClient ? null : validateTicker(type, WetCaves.GLYPH_LINE_ENTITY, (w, pos, s, line) -> line.serverTick((ServerWorld) w, pos));
	}

	/**
	 * Carves a line into {@code pos} (whatever's there goes into the line, to come back at {@code revertAt}). False if
	 * the block there shouldn't be touched (see {@link #carvable}).
	 */
	public static boolean carve(ServerWorld world, BlockPos pos, long revertAt) {
		BlockState there = world.getBlockState(pos);
		if (there.isOf(WetCaves.GLYPH_LINE)) {
			if (world.getBlockEntity(pos) instanceof Entity line) {
				line.revertAt = Math.max(line.revertAt, revertAt);
			}
			return true;
		}
		if (!carvable(world, pos, there)) {
			return false;
		}
		world.setBlockState(pos, WetCaves.GLYPH_LINE.getDefaultState(), Block.NOTIFY_LISTENERS);
		if (world.getBlockEntity(pos) instanceof Entity line) {
			line.original = there;
			line.revertAt = revertAt;
			line.markDirty();
		}
		return true;
	}

	/** Plain ground only: a full solid cube, no block entity, breakable, not part of anything Frostbound built. */
	public static boolean carvable(ServerWorld world, BlockPos pos, BlockState state) {
		return state.isOpaqueFullCube(world, pos) && !state.hasBlockEntity() && state.getHardness(world, pos) >= 0
				&& state.getHardness(world, pos) < 30 && !state.isOf(Blocks.BEDROCK)
				&& !state.isIn(net.minecraft.registry.tag.BlockTags.WITHER_IMMUNE)
				&& !net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).getPath().startsWith("living_")
				&& !state.isOf(WetCaves.ANCIENT_GLYPH);
	}

	/** Lights the line (the strike). */
	public static void activate(ServerWorld world, BlockPos pos) {
		BlockState state = world.getBlockState(pos);
		if (state.isOf(WetCaves.GLYPH_LINE) && !state.get(ACTIVE)) {
			world.setBlockState(pos, state.with(ACTIVE, true), Block.NOTIFY_LISTENERS);
		}
	}

	public static class Entity extends BlockEntity {
		private BlockState original = Blocks.STONE.getDefaultState();
		private long revertAt;

		public Entity(BlockPos pos, BlockState state) {
			super(WetCaves.GLYPH_LINE_ENTITY, pos, state);
		}

		public BlockState original() {
			return this.original;
		}

		void serverTick(ServerWorld world, BlockPos pos) {
			if (world.getTime() >= this.revertAt) {
				world.setBlockState(pos, this.original, Block.NOTIFY_ALL);
			}
		}

		@Override
		protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
			super.readNbt(nbt, registries);
			this.original = NbtHelper.toBlockState(registries.getWrapperOrThrow(RegistryKeys.BLOCK), nbt.getCompound("Original"));
			this.revertAt = nbt.getLong("RevertAt");
		}

		@Override
		protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
			super.writeNbt(nbt, registries);
			nbt.put("Original", NbtHelper.fromBlockState(this.original));
			nbt.putLong("RevertAt", this.revertAt);
		}
	}
}
