package com.frostbound.alchemy;

import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.mushrooms.Spores;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The Mixing Cauldron (part of the alchemy station), a cauldron that blends potions:
 *
 * <ol>
 *   <li>Pour in 2 to 5 drinkable potions (right-click with each; you get the bottle back). Sneak-right-click with a glass
 *   bottle to take the last one back out.</li>
 *   <li>Right-click with an empty hand to add the spores ({@code blendSporesPerPotion} a potion, from your count).</li>
 *   <li>Right-click with a glass bottle for the Blended Potion: all their effects in one, shorter
 *   ({@link MixingCauldronBlockEntity#blend}).</li>
 * </ol>
 * {@link #LEVEL} is the number of potions in it (the liquid rises), {@link #BLENDED} whether the spores are in.
 */
public class MixingCauldronBlock extends BlockWithEntity {
	public static final MapCodec<MixingCauldronBlock> CODEC = createCodec(MixingCauldronBlock::new);
	public static final IntProperty LEVEL = IntProperty.of("potions", 0, MixingCauldronBlockEntity.MAX_POTIONS);
	public static final BooleanProperty BLENDED = BooleanProperty.of("blended");

	public MixingCauldronBlock(Settings settings) {
		super(settings);
		setDefaultState(getStateManager().getDefaultState().with(LEVEL, 0).with(BLENDED, false));
	}

	@Override
	protected MapCodec<? extends BlockWithEntity> getCodec() {
		return CODEC;
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(LEVEL, BLENDED);
	}

	@Override
	protected BlockRenderType getRenderType(BlockState state) {
		return BlockRenderType.MODEL;
	}

	@Override
	protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		return Blocks.CAULDRON.getDefaultState().getOutlineShape(world, pos, context);
	}

	@Override
	protected VoxelShape getRaycastShape(BlockState state, BlockView world, BlockPos pos) {
		return Blocks.CAULDRON.getDefaultState().getRaycastShape(world, pos);
	}

	@Nullable
	@Override
	public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
		return new MixingCauldronBlockEntity(pos, state);
	}

	@Override
	protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand,
			BlockHitResult hit) {
		if (!(world.getBlockEntity(pos) instanceof MixingCauldronBlockEntity cauldron)) {
			return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		if (MixingCauldronBlockEntity.canPour(stack)) {
			if (cauldron.isBlended()) {
				message(player, "frostbound.mixing_cauldron.bottle_first");
				return ItemActionResult.CONSUME;
			}
			if (cauldron.isFull()) {
				message(player, "frostbound.mixing_cauldron.full");
				return ItemActionResult.CONSUME;
			}
			if (!world.isClient) {
				cauldron.pour(stack);
				player.setStackInHand(hand, ItemUsage.exchangeStack(stack, player, new ItemStack(Items.GLASS_BOTTLE)));
				world.playSound(null, pos, SoundEvents.ITEM_BOTTLE_EMPTY, SoundCategory.BLOCKS, 1.0f, 1.0f);
			}
			return ItemActionResult.success(world.isClient);
		}
		if (stack.isOf(Items.GLASS_BOTTLE)) {
			if (cauldron.isBlended()) {
				if (!world.isClient) {
					int count = cauldron.potions().size();
					ItemStack blend = cauldron.bottle();
					player.setStackInHand(hand, ItemUsage.exchangeStack(stack, player, blend));
					world.playSound(null, pos, SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.BLOCKS, 1.0f, 1.0f);
					if (player instanceof ServerPlayerEntity serverPlayer) {
						FrostboundEvents.trigger(serverPlayer, FrostboundEvents.BLEND);
						if (count >= MixingCauldronBlockEntity.MAX_POTIONS) {
							FrostboundEvents.trigger(serverPlayer, FrostboundEvents.BLEND_FIVE);
						}
					}
				}
				return ItemActionResult.success(world.isClient);
			}
			if (player.isSneaking() && !cauldron.potions().isEmpty()) {
				if (!world.isClient) {
					player.setStackInHand(hand, ItemUsage.exchangeStack(stack, player, cauldron.takeBack()));
					world.playSound(null, pos, SoundEvents.ITEM_BOTTLE_FILL, SoundCategory.BLOCKS, 1.0f, 1.0f);
				}
				return ItemActionResult.success(world.isClient);
			}
			message(player, cauldron.potions().size() < 2 ? "frostbound.mixing_cauldron.need_potions" : "frostbound.mixing_cauldron.need_spores",
					cauldron.sporeCost());
			return ItemActionResult.CONSUME;
		}
		return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	/** An empty hand adds the spores. */
	@Override
	protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
		if (!(world.getBlockEntity(pos) instanceof MixingCauldronBlockEntity cauldron)) {
			return ActionResult.PASS;
		}
		if (world.isClient) {
			return ActionResult.SUCCESS;
		}
		addSpores(world, pos, player, cauldron);
		return ActionResult.CONSUME;
	}

	/** Blends the potions in {@code cauldron} with {@code player}'s spores, if there are enough of both. Returns whether it did. */
	public static boolean addSpores(World world, BlockPos pos, PlayerEntity player, MixingCauldronBlockEntity cauldron) {
		if (cauldron.isBlended()) {
			message(player, "frostbound.mixing_cauldron.bottle_first");
			return false;
		}
		if (!cauldron.canBlend()) {
			message(player, "frostbound.mixing_cauldron.need_potions");
			return false;
		}
		int cost = cauldron.sporeCost();
		if (!player.isCreative()) {
			if (Spores.get(player) < cost) {
				message(player, "frostbound.mixing_cauldron.too_few_spores", cost, Spores.get(player));
				return false;
			}
			Spores.set(player, Spores.get(player) - cost);
		}
		cauldron.setBlended();
		world.playSound(null, pos, SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 1.0f, 0.8f);
		if (world instanceof ServerWorld server) {
			server.spawnParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 16, 0.25, 0.1, 0.25, 0.02);
		}
		return true;
	}

	private static void message(PlayerEntity player, String key, Object... args) {
		if (!player.getWorld().isClient) {
			player.sendMessage(Text.translatable(key, args).formatted(Formatting.GRAY), true);
		}
	}

	@Override
	protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
		if (!newState.isOf(this)) {
			if (world.getBlockEntity(pos) instanceof MixingCauldronBlockEntity cauldron && !cauldron.isBlended()) {
				// Unblended potions spill out as they went in; a blend is lost.
				for (ItemStack potion : cauldron.potions()) {
					ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), potion);
				}
			}
			if (world instanceof ServerWorld serverWorld) {
				AlchemyStation.dismantle(serverWorld, pos, null);
			}
		}
		super.onStateReplaced(state, world, pos, newState, moved);
	}
}
