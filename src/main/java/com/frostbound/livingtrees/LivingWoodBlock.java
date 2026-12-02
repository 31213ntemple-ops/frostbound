package com.frostbound.livingtrees;

import com.frostbound.config.FrostboundConfig;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.PillarBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

/**
 * Living wood: the flesh of a living tree, under its bark, mined with an axe. The tree's own wood is {@link #GROWN};
 * mining it can wake something in the tree ({@link TreeSpawns}), and while what woke is still about, the miner has
 * {@link TreeSpawns#UNREST Unrest} and grown wood mines slowly for them ({@code livingTrees.unrestWoodSpeed}).
 * Wood a player places isn't grown: it's a building block, nothing in it. In a tree the flesh's grain follows the
 * limb ({@code axis}, like the bark's) and some of it carries a {@link #VEINED vein}.
 *
 * The state is on the block so the client, which works out its own mining progress, agrees with the server.
 */
public class LivingWoodBlock extends PillarBlock {
	public static final MapCodec<LivingWoodBlock> CODEC = createCodec(LivingWoodBlock::new);
	/** Part of a living tree (from generation), not placed by a player. */
	public static final BooleanProperty GROWN = BooleanProperty.of("grown");
	/**
	 * A vein of sap runs through it, along its axis. Set by the tree (lines of flesh along each limb), never by chance,
	 * so veined blocks line up into long veins up the trunk and out along the limbs. Placed wood has none.
	 */
	public static final BooleanProperty VEINED = BooleanProperty.of("veined");
	/** Cherry wood's crisp, clean sounds (not a log's dull thunk), a touch higher. */
	public static final BlockSoundGroup SOUNDS = new BlockSoundGroup(1.0f, 1.1f, SoundEvents.BLOCK_CHERRY_WOOD_BREAK,
			SoundEvents.BLOCK_CHERRY_WOOD_STEP, SoundEvents.BLOCK_CHERRY_WOOD_PLACE, SoundEvents.BLOCK_CHERRY_WOOD_HIT,
			SoundEvents.BLOCK_CHERRY_WOOD_FALL);

	public LivingWoodBlock(Settings settings) {
		super(settings);
		setDefaultState(getDefaultState().with(GROWN, false).with(VEINED, false));
	}

	@Override
	public MapCodec<? extends LivingWoodBlock> getCodec() {
		return CODEC;
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		super.appendProperties(builder);
		builder.add(GROWN, VEINED);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		BlockState state = super.getPlacementState(ctx);
		return state == null ? null : state.with(GROWN, false).with(VEINED, false);
	}

	@Override
	protected float calcBlockBreakingDelta(BlockState state, PlayerEntity player, BlockView world, BlockPos pos) {
		float delta = super.calcBlockBreakingDelta(state, player, world, pos);
		if (state.get(GROWN) && player.hasStatusEffect(TreeSpawns.UNREST)) {
			delta *= (float) FrostboundConfig.get().livingTrees.unrestWoodSpeed;
		}
		return delta;
	}
}
