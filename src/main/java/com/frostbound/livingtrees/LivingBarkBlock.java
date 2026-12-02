package com.frostbound.livingtrees;

import com.frostbound.config.FrostboundConfig;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.Direction;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

/**
 * The outer layer of a living tree: mined with a pickaxe (mineable/pickaxe, needs the tool to drop). While
 * its {@link LivingNodeEntity node} is whole the bark is {@link #PROTECTED} and mines slowly
 * ({@code livingTrees.protectedBarkSpeed}); breaking the node softens it ({@link NodeRelease}), and then it
 * mines quickly ({@code softBarkSpeed}).
 *
 * A tree has several nodes, and each guards only part of its bark: the bark's {@link #REGION} says which (the
 * blocks nearest that node along the bark). Breaking a node softens its own region and no other.
 *
 * The state is on the block itself, so the client, which works out its own mining progress, always agrees
 * with the server, protected bark can look different (its blue veins glow), and a tree needs no saved data:
 * generation sets it, a node's release clears it. Bark a player places is soft.
 *
 * Its look varies with the tree, never at random: the grain runs along the limb ({@link #AXIS}) and the bark
 * is older where the wood is thicker ({@link #GROWTH}), so a trunk shades from plated, furrowed bark at its foot
 * to smooth bark out on the thin limbs.
 */
public class LivingBarkBlock extends Block {
	public static final MapCodec<LivingBarkBlock> CODEC = createCodec(LivingBarkBlock::new);
	public static final BooleanProperty PROTECTED = BooleanProperty.of("protected");
	/** Which of its tree's nodes guards this bark (the node has the same number); a tree has at most 8. */
	public static final IntProperty REGION = IntProperty.of("region", 0, 7);
	/** The way the limb runs here, so the grain follows it (like a log's axis). */
	public static final EnumProperty<Direction.Axis> AXIS = Properties.AXIS;
	/** How old the bark looks: furrowed and plated low on the trunk and roots, smooth on the thin limbs. */
	public static final EnumProperty<Growth> GROWTH = EnumProperty.of("growth", Growth.class);

	/** The bark's look by how thick the wood is there: each has its own texture. */
	public enum Growth implements StringIdentifiable {
		/** The trunk's foot and the roots' thick ends: deep furrows, broken into plates. */
		OLD("old"),
		/** The trunk and the big limbs: long shallow furrows. */
		MATURE("mature"),
		/** The thin limbs and the tips: smooth, a few faint streaks and lenticels. */
		YOUNG("young");

		private final String name;

		Growth(String name) {
			this.name = name;
		}

		@Override
		public String asString() {
			return this.name;
		}
	}

	public LivingBarkBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(PROTECTED, false).with(REGION, 0).with(AXIS, Direction.Axis.Y)
				.with(GROWTH, Growth.MATURE));
	}

	@Override
	public MapCodec<? extends LivingBarkBlock> getCodec() {
		return CODEC;
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(PROTECTED, REGION, AXIS, GROWTH);
	}

	@Override
	public BlockState getPlacementState(ItemPlacementContext ctx) {
		return getDefaultState().with(AXIS, ctx.getSide().getAxis());
	}

	@Override
	protected float calcBlockBreakingDelta(BlockState state, PlayerEntity player, BlockView world, BlockPos pos) {
		FrostboundConfig.LivingTreeOptions options = FrostboundConfig.get().livingTrees;
		return super.calcBlockBreakingDelta(state, player, world, pos)
				* (float) (state.get(PROTECTED) ? options.protectedBarkSpeed : options.softBarkSpeed);
	}
}
