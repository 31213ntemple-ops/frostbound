package com.frostbound.altar;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/**
 * The Altar of the Ancients' pedestal: a Blockbench model (src/main/blockbench/block/ancient_altar.bbmodel, from
 * tools/AncientAltarModel.java), 1.4 blocks tall, facing whoever placed it. It can't be broken in survival (it's the
 * heart of its site, {@link AltarSite}). Using it opens its screen; sneak-using it offers what's in your hand
 * ({@link AltarOfferings}, sent by the client, so a held block isn't placed on it).
 */
public class AncientAltarBlock extends HorizontalFacingBlock implements net.minecraft.block.BlockEntityProvider {
	/** Opens the altar's screen on the client (set by the client; does nothing on a server). */
	public static java.util.function.Consumer<BlockPos> openScreen = pos -> {};

	public static final MapCodec<AncientAltarBlock> CODEC = createCodec(AncientAltarBlock::new);
	/** Base, column and top slab (the same whichever way it faces). */
	private static final VoxelShape SHAPE = VoxelShapes.union(
			Block.createCuboidShape(0, 0, 0, 16, 3, 16),
			Block.createCuboidShape(2, 3, 2, 14, 17, 14),
			Block.createCuboidShape(1, 17, 1, 15, 19, 15),
			Block.createCuboidShape(0, 19, 0, 16, 22, 16));

	public AncientAltarBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(FACING, net.minecraft.util.math.Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalFacingBlock> getCodec() {
		return CODEC;
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
	}

	@Override
	public net.minecraft.block.entity.BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
		return new AncientAltarBlockEntity(pos, state);
	}

	@Override
	protected net.minecraft.util.ActionResult onUse(BlockState state, net.minecraft.world.World world, BlockPos pos,
			net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.hit.BlockHitResult hit) {
		if (world.isClient) {
			openScreen.accept(pos);
		}
		return net.minecraft.util.ActionResult.success(world.isClient);
	}

	/** Holding something, a plain use still opens the screen (and doesn't place what's held). */
	@Override
	protected net.minecraft.util.ItemActionResult onUseWithItem(net.minecraft.item.ItemStack stack, BlockState state, net.minecraft.world.World world,
			BlockPos pos, net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.Hand hand, net.minecraft.util.hit.BlockHitResult hit) {
		return net.minecraft.util.ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	/** If it's ever removed (creative, commands), whatever was laid on it drops. */
	@Override
	protected void onStateReplaced(BlockState state, net.minecraft.world.World world, BlockPos pos, BlockState newState, boolean moved) {
		if (!state.isOf(newState.getBlock()) && world.getBlockEntity(pos) instanceof AncientAltarBlockEntity altar) {
			altar.clear().values().forEach(items -> items.forEach((item, count) -> {
				int max = new net.minecraft.item.ItemStack(item).getMaxCount();
				for (int left = count; left > 0; left -= max) {
					net.minecraft.util.ItemScatterer.spawn(world, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5,
							new net.minecraft.item.ItemStack(item, Math.min(max, left)));
				}
			}));
		}
		super.onStateReplaced(state, world, pos, newState, moved);
	}

	@Override
	protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return SHAPE;
	}
}
