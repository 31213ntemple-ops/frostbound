package com.frostbound.alchemy;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.List;

/**
 * The alchemy station as an item: right-click a block to set the whole station up there, facing you (held, it shows
 * where it would go, client.alchemy.StationPreview). The centre block goes where a block placed there would.
 */
public class AlchemyStationItem extends Item {
	public AlchemyStationItem(Settings settings) {
		super(settings);
	}

	/** Where the centre block goes for a right-click described by {@code context} (as a block would be placed), or null. */
	public static BlockPos anchor(ItemUsageContext context) {
		ItemPlacementContext placement = new ItemPlacementContext(context);
		return placement.canPlace() ? placement.getBlockPos() : null;
	}

	/** The way the station faces: away from the player (its front, the Distillation Machine's window, towards them). */
	public static Direction facing(PlayerEntity player) {
		return player == null ? Direction.NORTH : player.getHorizontalFacing();
	}

	@Override
	public ActionResult useOnBlock(ItemUsageContext context) {
		BlockPos anchor = anchor(context);
		PlayerEntity player = context.getPlayer();
		if (anchor == null) {
			return ActionResult.FAIL;
		}
		Direction facing = facing(player);
		if (!AlchemyStation.fits(context.getWorld(), anchor, facing, player)) {
			if (player != null && context.getWorld().isClient) {
				player.sendMessage(Text.translatable("frostbound.alchemy_station.no_room").formatted(Formatting.RED), true);
			}
			return ActionResult.FAIL;
		}
		if (context.getWorld() instanceof ServerWorld world) {
			if (!AlchemyStation.place(world, anchor, facing, player)) {
				return ActionResult.FAIL;
			}
			if (player == null || !player.isCreative()) {
				context.getStack().decrement(1);
			}
		}
		return ActionResult.success(context.getWorld().isClient);
	}

	@Override
	public void appendTooltip(net.minecraft.item.ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
		tooltip.add(Text.translatable("item.frostbound.alchemy_station.desc").formatted(Formatting.GRAY));
	}
}
