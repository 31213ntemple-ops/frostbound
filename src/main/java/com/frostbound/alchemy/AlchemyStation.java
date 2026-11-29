package com.frostbound.alchemy;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The alchemy station multiblock: one item that places six blocks. Seen from the front (where the player stands when
 * placing it), with the centre block at 0,0,0, x to the right, y up and z away from the player:
 *
 * <pre>
 *   0,0,0   spruce slab (upper half)              -1,1,0  brewing stand (on the left stair)
 *  -1,0,0   spruce stairs, upside down             1,1,0  Distillation Machine (on the right stair)
 *   1,0,0   spruce stairs, upside down            -2,0,-1 Mixing Cauldron (front left, on the floor)
 * </pre>
 * The stairs face the slab, so with the slab they make a little table three wide whose legs are the stairs' outer ends.
 * Breaking any of its blocks takes the whole station down and gives the item back ({@link #dismantle}); which blocks
 * belong to a station is saved per world ({@link Store}).
 */
public final class AlchemyStation {
	/** One block of the station: where (x right, y up, z away from the player) and what. */
	public record Part(int x, int y, int z, PartKind kind) {}

	public enum PartKind { SLAB, LEFT_STAIRS, RIGHT_STAIRS, BREWING_STAND, DISTILLER, CAULDRON }

	public static final List<Part> PARTS = List.of(
			new Part(0, 0, 0, PartKind.SLAB),
			new Part(-1, 0, 0, PartKind.LEFT_STAIRS),
			new Part(1, 0, 0, PartKind.RIGHT_STAIRS),
			new Part(-1, 1, 0, PartKind.BREWING_STAND),
			new Part(1, 1, 0, PartKind.DISTILLER),
			new Part(-2, 0, -1, PartKind.CAULDRON));

	private AlchemyStation() {}

	/** Where a part goes for a station at {@code anchor} placed by a player looking {@code facing}. */
	public static BlockPos partPos(BlockPos anchor, Direction facing, Part part) {
		Direction right = facing.rotateYClockwise();
		return anchor.offset(right, part.x()).up(part.y()).offset(facing, part.z());
	}

	/** The block a part is, for a player looking {@code facing}. */
	public static BlockState partState(Direction facing, PartKind kind) {
		Direction right = facing.rotateYClockwise();
		return switch (kind) {
			case SLAB -> Blocks.SPRUCE_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP);
			// "facing" is the stair's tall back: outward, so its front (and the step under it) faces the slab.
			case LEFT_STAIRS -> Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.HALF, BlockHalf.TOP).with(StairsBlock.FACING, right.getOpposite());
			case RIGHT_STAIRS -> Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.HALF, BlockHalf.TOP).with(StairsBlock.FACING, right);
			case BREWING_STAND -> Blocks.BREWING_STAND.getDefaultState();
			case DISTILLER -> Alchemy.DISTILLATION_MACHINE.getDefaultState().with(DistillationMachineBlock.FACING, facing.getOpposite());
			case CAULDRON -> Alchemy.MIXING_CAULDRON.getDefaultState();
		};
	}

	/** Every block of a station at {@code anchor}, where it goes. */
	public static Map<BlockPos, BlockState> layout(BlockPos anchor, Direction facing) {
		Map<BlockPos, BlockState> layout = new HashMap<>();
		for (Part part : PARTS) {
			layout.put(partPos(anchor, facing, part), partState(facing, part.kind()));
		}
		return layout;
	}

	/** Whether a station fits at {@code anchor}: every spot in the world and free (air, grass, water...). */
	public static boolean fits(World world, BlockPos anchor, Direction facing, PlayerEntity player) {
		for (Part part : PARTS) {
			BlockPos pos = partPos(anchor, facing, part);
			if (world.isOutOfHeightLimit(pos) || !world.getBlockState(pos).isReplaceable()
					|| (player != null && !world.canPlayerModifyAt(player, pos))) {
				return false;
			}
		}
		return true;
	}

	/** Places a station (if it fits). Returns whether it did. */
	public static boolean place(ServerWorld world, BlockPos anchor, Direction facing, PlayerEntity player) {
		if (!fits(world, anchor, facing, player)) {
			return false;
		}
		Store store = Store.get(world);
		for (Part part : PARTS) {
			world.setBlockState(partPos(anchor, facing, part), partState(facing, part.kind()), 3);
		}
		store.add(anchor, facing);
		BlockSoundGroup sound = BlockSoundGroup.WOOD;
		world.playSound(null, anchor, sound.getPlaceSound(), SoundCategory.BLOCKS, 1.0f, 0.8f);
		if (player instanceof ServerPlayerEntity serverPlayer) {
			FrostboundEvents.trigger(serverPlayer, FrostboundEvents.ALCHEMY_STATION);
		}
		return true;
	}

	/** The anchor of the station {@code pos} belongs to, or null. */
	public static BlockPos stationAt(ServerWorld world, BlockPos pos) {
		return Store.get(world).anchorOf(pos);
	}

	/**
	 * Takes the station that {@code pos} belongs to down: its blocks go (the brewing stand spills what's in it, the
	 * cauldron its potions) and the station item drops, unless {@code player} is in creative. A station missing a block
	 * (an explosion) gives no item back; its other blocks break as they would on their own. Returns whether there was one.
	 */
	public static boolean dismantle(ServerWorld world, BlockPos pos, PlayerEntity player) {
		Store store = Store.get(world);
		BlockPos anchor = store.anchorOf(pos);
		if (anchor == null) {
			return false;
		}
		Direction facing = store.facing(anchor);
		store.remove(anchor);
		boolean whole = true;
		List<BlockPos> parts = new ArrayList<>();
		for (Part part : PARTS) {
			BlockPos at = partPos(anchor, facing, part);
			parts.add(at);
			if (!world.getBlockState(at).isOf(partState(facing, part.kind()).getBlock())) {
				whole = false;
			}
		}
		for (int i = 0; i < PARTS.size(); i++) {
			BlockPos at = parts.get(i);
			if (world.getBlockState(at).isOf(partState(facing, PARTS.get(i).kind()).getBlock())) {
				if (whole) {
					world.removeBlock(at, false);
				} else {
					world.breakBlock(at, player == null || !player.isCreative(), player);
				}
			}
		}
		if (whole && (player == null || !player.isCreative())) {
			ItemEntity item = new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(Alchemy.STATION_ITEM));
			item.setToDefaultPickupDelay();
			world.spawnEntity(item);
		}
		world.playSound(null, pos, BlockSoundGroup.WOOD.getBreakSound(), SoundCategory.BLOCKS, 1.0f, 0.8f);
		return true;
	}

	/** Which blocks belong to which station, per world. */
	public static final class Store extends PersistentState {
		private static final PersistentState.Type<Store> TYPE = new PersistentState.Type<>(Store::new, Store::read, null);

		private final Map<Long, Direction> stations = new HashMap<>();
		private final Map<Long, Long> parts = new HashMap<>();

		public static Store get(ServerWorld world) {
			return world.getPersistentStateManager().getOrCreate(TYPE, Frostbound.MOD_ID + "_alchemy_stations");
		}

		void add(BlockPos anchor, Direction facing) {
			stations.put(anchor.asLong(), facing);
			for (Part part : PARTS) {
				parts.put(partPos(anchor, facing, part).asLong(), anchor.asLong());
			}
			markDirty();
		}

		void remove(BlockPos anchor) {
			Direction facing = stations.remove(anchor.asLong());
			if (facing != null) {
				for (Part part : PARTS) {
					parts.remove(partPos(anchor, facing, part).asLong());
				}
				markDirty();
			}
		}

		public BlockPos anchorOf(BlockPos pos) {
			Long anchor = parts.get(pos.asLong());
			return anchor == null ? null : BlockPos.fromLong(anchor);
		}

		public Direction facing(BlockPos anchor) {
			return stations.getOrDefault(anchor.asLong(), Direction.NORTH);
		}

		public int size() {
			return stations.size();
		}

		private static Store read(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
			Store store = new Store();
			NbtList list = nbt.getList("stations", NbtElement.COMPOUND_TYPE);
			for (int i = 0; i < list.size(); i++) {
				NbtCompound entry = list.getCompound(i);
				store.add(BlockPos.fromLong(entry.getLong("anchor")), Direction.fromHorizontal(entry.getInt("facing")));
			}
			return store;
		}

		@Override
		public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
			NbtList list = new NbtList();
			stations.forEach((anchor, facing) -> {
				NbtCompound entry = new NbtCompound();
				entry.putLong("anchor", anchor);
				entry.putInt("facing", facing.getHorizontal());
				list.add(entry);
			});
			nbt.put("stations", list);
			return nbt;
		}
	}
}
