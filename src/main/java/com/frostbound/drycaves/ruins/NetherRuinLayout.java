package com.frostbound.drycaves.ruins;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.ConnectingBlock;
import net.minecraft.block.NetherWartBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The blocks of one Nether fortress ruin, relative to its centre on the cavern floor (y 0 is the first block
 * above the sand). The same seed always gives the same ruin, so every chunk it spans builds the same one.
 *
 * <ul>
 *   <li>{@link Variant#BRIDGE}: a stretch of fortress bridge on three arched piers, one end broken off and a
 *   gap fallen out of the middle, rubble underneath, a chest under an arch.</li>
 *   <li>{@link Variant#ROOM}: a nether brick chamber with one corner caved in and most of its roof down, fence
 *   windows, a nether wart patch on soul sand, a chest.</li>
 *   <li>{@link Variant#SPAWNER}: a raised platform with steps up to a blaze spawner, broken fencing round it
 *   and stumps of corner pillars; sometimes a chest.</li>
 * </ul>
 * Each is ringed by netherrack with fire burning on it ({@link #border}); the piece finds the ground for that.
 */
public final class NetherRuinLayout {
	public enum Variant {
		BRIDGE, ROOM, SPAWNER;

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public final Variant variant;
	/** Every block the ruin places (air where it clears its own space, e.g. a doorway). */
	public final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
	/** Columns (y 0) that need nether brick under them down to the ground. */
	public final Set<BlockPos> foundations = new LinkedHashSet<>();
	/** Columns of the netherrack ring (y 0), and whether fire burns on each. */
	public final Map<BlockPos, Boolean> border = new LinkedHashMap<>();
	@Nullable
	public BlockPos chest;
	@Nullable
	public BlockPos spawner;

	private final Random random;

	private NetherRuinLayout(Variant variant, long seed) {
		this.variant = variant;
		this.random = new CheckedRandom(seed);
	}

	public static NetherRuinLayout generate(Variant variant, BlockRotation rotation, long seed) {
		NetherRuinLayout layout = new NetherRuinLayout(variant, seed);
		switch (variant) {
			case BRIDGE -> layout.bridge();
			case ROOM -> layout.room();
			case SPAWNER -> layout.spawnerPlatform();
		}
		return layout.rotated(rotation).connectFences();
	}

	// ---- Bridge ----

	private void bridge() {
		int half = 10 + this.random.nextInt(3);
		int deck = 5;
		int[] piers = {-8, 0, 8};
		// One end has broken off; a gap has fallen out between two piers.
		boolean brokenEast = this.random.nextBoolean();
		int breakAt = half - 1 - this.random.nextInt(3);
		int gapAt = this.random.nextBoolean() ? -4 : 4;
		int gap = 1 + this.random.nextInt(2);
		for (int x = -half; x <= half; x++) {
			for (int z = -2; z <= 2; z++) {
				int jag = this.random.nextInt(2);
				if ((brokenEast ? x : -x) > breakAt - jag || Math.abs(x - gapAt) < gap + (Math.abs(z) == 2 ? jag : 0)) {
					continue;
				}
				put(x, deck, z, brick(0.25));
				if (Math.abs(z) == 2 && this.random.nextFloat() > 0.18f) {
					put(x, deck + 1, z, brick(0.3));
					if ((x & 1) == 0 && this.random.nextFloat() > 0.35f) {
						put(x, deck + 2, z, Blocks.NETHER_BRICK_FENCE.getDefaultState());
					}
				}
			}
		}
		// Piers with arches under the deck.
		for (int px : piers) {
			for (int x = px - 1; x <= px + 1; x++) {
				for (int z = -2; z <= 2; z++) {
					for (int y = 0; y < deck; y++) {
						put(x, y, z, brick(0.2));
					}
					this.foundations.add(new BlockPos(x, 0, z));
				}
			}
			for (int z = -2; z <= 2; z++) {
				for (int side : new int[] {-2, 2}) {
					if (Math.abs(px + side) <= half) {
						put(px + side, deck - 1, z, brick(0.3));
					}
				}
			}
		}
		// Rubble from the gap and the broken end, lying on the sand.
		for (int i = 0; i < 9; i++) {
			int x = (i < 5 ? gapAt : (brokenEast ? breakAt + 1 : -breakAt - 1)) + this.random.nextInt(5) - 2;
			int z = this.random.nextInt(7) - 3;
			if (!this.blocks.containsKey(new BlockPos(x, 0, z))) {
				put(x, 0, z, this.random.nextFloat() < 0.3f ? Blocks.NETHER_BRICK_SLAB.getDefaultState() : brick(0.6));
				this.foundations.add(new BlockPos(x, 0, z));
			}
		}
		// The chest: on the ground under an arch, against a pier.
		int pier = piers[this.random.nextInt(piers.length)];
		int side = this.random.nextBoolean() ? 1 : -1;
		this.chest = new BlockPos(pier + 2 * side, 0, this.random.nextInt(3) - 1);
		put(this.chest, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, side > 0 ? Direction.EAST : Direction.WEST));
		this.foundations.add(this.chest);
		ring(half + 3, 6);
	}

	// ---- Room ----

	private void room() {
		int r = 4, height = 5;
		// The caved-in corner, and which wall has the doorway.
		int cx = this.random.nextBoolean() ? r : -r, cz = this.random.nextBoolean() ? r : -r;
		Direction door = Direction.Type.HORIZONTAL.random(this.random);
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				put(x, 0, z, brick(0.3));
				this.foundations.add(new BlockPos(x, 0, z));
				boolean wall = Math.abs(x) == r || Math.abs(z) == r;
				double fromCorner = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz));
				int top = Math.min(height, (int) Math.round(fromCorner * 0.9) + this.random.nextInt(2));
				if (wall) {
					for (int y = 1; y <= top; y++) {
						int along = Math.abs(x) == r ? z : x;
						boolean window = y == 3 && Math.abs(along) == 2;
						if (window) {
							put(x, y, z, Blocks.NETHER_BRICK_FENCE.getDefaultState());
						} else if (this.random.nextFloat() > 0.08f) {
							put(x, y, z, brick(0.3));
						}
					}
				} else if (top >= height && Math.abs(x - cx) + Math.abs(z - cz) > 6 && this.random.nextFloat() < 0.45f) {
					// What's left of the roof, over the side away from the cave-in.
					put(x, height + 1, z, this.random.nextFloat() < 0.5f ? Blocks.NETHER_BRICK_SLAB.getDefaultState() : brick(0.4));
				}
			}
		}
		// The doorway.
		BlockPos doorway = BlockPos.ORIGIN.offset(door, r);
		for (int y = 1; y <= 3; y++) {
			put(doorway.up(y), y == 3 && this.blocks.containsKey(doorway.up(4)) ? brick(0) : Blocks.AIR.getDefaultState());
		}
		// Fallen roof under the cave-in.
		for (int i = 0; i < 8; i++) {
			int x = Integer.signum(cx) * (1 + this.random.nextInt(3)), z = Integer.signum(cz) * (1 + this.random.nextInt(3));
			put(x, 1, z, this.random.nextFloat() < 0.4f ? Blocks.NETHER_BRICK_SLAB.getDefaultState() : brick(0.7));
		}
		// Nether wart on soul sand in the corner opposite the cave-in.
		int wx = -Integer.signum(cx), wz = -Integer.signum(cz);
		for (int i = 2; i <= 3; i++) {
			for (int j = 2; j <= 3; j++) {
				put(wx * i, 0, wz * j, Blocks.SOUL_SAND.getDefaultState());
				put(wx * i, 1, wz * j, Blocks.NETHER_WART.getDefaultState().with(NetherWartBlock.AGE, this.random.nextInt(4)));
			}
		}
		// The chest, against the wall beside the wart, facing into the room.
		this.chest = new BlockPos(wx * 3, 1, -wz);
		put(this.chest, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, wx > 0 ? Direction.WEST : Direction.EAST));
		ring(r + 4, r + 4);
	}

	// ---- Blaze spawner platform ----

	private void spawnerPlatform() {
		int r = 3;
		int brokenX = this.random.nextBoolean() ? r : -r, brokenZ = this.random.nextBoolean() ? r : -r;
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				boolean broken = Math.abs(x - brokenX) + Math.abs(z - brokenZ) <= 1 + this.random.nextInt(2);
				put(x, 0, z, brick(0.2));
				this.foundations.add(new BlockPos(x, 0, z));
				if (broken) {
					continue;
				}
				put(x, 1, z, brick(0.3));
				boolean edge = Math.abs(x) == r || Math.abs(z) == r;
				boolean corner = Math.abs(x) == r && Math.abs(z) == r;
				if (corner) {
					int stump = 2 + this.random.nextInt(3);
					for (int y = 2; y <= stump; y++) {
						put(x, y, z, brick(0.4));
					}
				} else if (edge && z != -r && this.random.nextFloat() > 0.3f) {
					put(x, 2, z, Blocks.NETHER_BRICK_FENCE.getDefaultState());
				}
			}
		}
		// Steps up on the north side.
		for (int x = -1; x <= 1; x++) {
			put(x, 0, -r - 1, Blocks.NETHER_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
			this.foundations.add(new BlockPos(x, 0, -r - 1));
			put(x, 2, -r, Blocks.AIR.getDefaultState());
		}
		this.spawner = new BlockPos(0, 2, 0);
		put(this.spawner, Blocks.SPAWNER.getDefaultState());
		if (this.random.nextBoolean()) {
			int sx = this.random.nextBoolean() ? 2 : -2;
			BlockPos chest = new BlockPos(sx, 2, 2);
			if (this.blocks.containsKey(chest.down()) && this.blocks.get(chest.down()).isOpaque()) {
				this.chest = chest;
				put(chest, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH));
			}
		}
		ring(r + 4, r + 4);
	}

	// ---- Helpers ----

	/** Nether bricks, cracked with this chance (and now and then chiseled). */
	private BlockState brick(double cracked) {
		float roll = this.random.nextFloat();
		if (roll < cracked) {
			return Blocks.CRACKED_NETHER_BRICKS.getDefaultState();
		}
		return roll > 0.97f ? Blocks.CHISELED_NETHER_BRICKS.getDefaultState() : Blocks.NETHER_BRICKS.getDefaultState();
	}

	/** The netherrack ring: an ellipse this wide and deep round the ruin, ragged at the edge, fire on about a quarter. */
	private void ring(int rx, int rz) {
		for (int x = -rx - 1; x <= rx + 1; x++) {
			for (int z = -rz - 1; z <= rz + 1; z++) {
				double d = (double) (x * x) / (rx * rx) + (double) (z * z) / (rz * rz);
				if (d > 1.0 + this.random.nextDouble() * 0.25 || this.random.nextDouble() > 1.25 - d * 0.5) {
					continue;
				}
				BlockPos column = new BlockPos(x, 0, z);
				if (!this.foundations.contains(column)) {
					this.border.put(column, this.random.nextFloat() < 0.25f);
				}
			}
		}
	}

	private void put(int x, int y, int z, BlockState state) {
		put(new BlockPos(x, y, z), state);
	}

	private void put(BlockPos pos, BlockState state) {
		this.blocks.put(pos, state);
	}

	private NetherRuinLayout rotated(BlockRotation rotation) {
		if (rotation == BlockRotation.NONE) {
			return this;
		}
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		this.blocks.forEach((pos, state) -> blocks.put(pos.rotate(rotation), state.rotate(rotation)));
		this.blocks.clear();
		this.blocks.putAll(blocks);
		Set<BlockPos> foundations = new LinkedHashSet<>();
		this.foundations.forEach(pos -> foundations.add(pos.rotate(rotation)));
		this.foundations.clear();
		this.foundations.addAll(foundations);
		Map<BlockPos, Boolean> border = new LinkedHashMap<>();
		this.border.forEach((pos, fire) -> border.put(pos.rotate(rotation), fire));
		this.border.clear();
		this.border.putAll(border);
		this.chest = this.chest == null ? null : this.chest.rotate(rotation);
		this.spawner = this.spawner == null ? null : this.spawner.rotate(rotation);
		return this;
	}

	/** Fences placed without block updates don't join up on their own: join each to the fences and bricks beside it. */
	private NetherRuinLayout connectFences() {
		Map<BlockPos, BlockState> joined = new HashMap<>();
		this.blocks.forEach((pos, state) -> {
			if (state.isOf(Blocks.NETHER_BRICK_FENCE)) {
				for (Direction side : Direction.Type.HORIZONTAL) {
					BlockState next = this.blocks.get(pos.offset(side));
					boolean joins = next != null && (next.isOf(Blocks.NETHER_BRICK_FENCE) || next.isOpaque());
					state = state.with(ConnectingBlock.FACING_PROPERTIES.get(side), joins);
				}
				joined.put(pos, state);
			}
		});
		this.blocks.putAll(joined);
		return this;
	}
}
