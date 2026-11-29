package com.frostbound.drycaves.ruins;

import com.frostbound.drycaves.DryCaves;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * A Nether fortress ruin as one structure piece: its blocks come from {@link NetherRuinLayout} (same seed, same
 * ruin in every chunk it spans), with nether brick foundations down to the sand, the dunes cleared out of its
 * way, and the netherrack and fire ring laid on whatever ground is round it.
 */
public class NetherRuinPiece extends StructurePiece {
	/** How far the ruin's blocks reach above and below its floor (the box). */
	private static final int UP = 9, DOWN = 8;
	/**
	 * The box reaches this far past the ruin and its ring on every side: wither skeletons spawn in the box (the
	 * structure's spawn list), so this is the "round the ruin" they turn up in.
	 */
	public static final int SPAWN_MARGIN = 8;
	/** How far above and below the floor the netherrack ring looks for the ground (not up onto a ledge: those are 6+ up). */
	private static final int RING_SEARCH = 3;

	private final BlockPos center;
	private final NetherRuinLayout.Variant variant;
	private final BlockRotation rotation;
	private final long seed;
	@Nullable
	private NetherRuinLayout layout;

	public NetherRuinPiece(BlockPos center, NetherRuinLayout.Variant variant, BlockRotation rotation, long seed) {
		super(DryCaves.RUIN_PIECE, 0, box(center, NetherRuinLayout.generate(variant, rotation, seed)));
		this.center = center.toImmutable();
		this.variant = variant;
		this.rotation = rotation;
		this.seed = seed;
		this.setOrientation(null);
	}

	public NetherRuinPiece(StructureContext context, NbtCompound nbt) {
		super(DryCaves.RUIN_PIECE, nbt);
		this.center = NbtHelper.toBlockPos(nbt, "Center").orElse(BlockPos.ORIGIN);
		this.variant = NetherRuinLayout.Variant.values()[Math.floorMod(nbt.getInt("Variant"), NetherRuinLayout.Variant.values().length)];
		this.rotation = BlockRotation.values()[Math.floorMod(nbt.getInt("Rotation"), BlockRotation.values().length)];
		this.seed = nbt.getLong("Seed");
	}

	private static BlockBox box(BlockPos center, NetherRuinLayout layout) {
		int minX = 0, maxX = 0, minZ = 0, maxZ = 0;
		for (BlockPos p : layout.blocks.keySet()) {
			minX = Math.min(minX, p.getX());
			maxX = Math.max(maxX, p.getX());
			minZ = Math.min(minZ, p.getZ());
			maxZ = Math.max(maxZ, p.getZ());
		}
		for (BlockPos p : layout.border.keySet()) {
			minX = Math.min(minX, p.getX());
			maxX = Math.max(maxX, p.getX());
			minZ = Math.min(minZ, p.getZ());
			maxZ = Math.max(maxZ, p.getZ());
		}
		return new BlockBox(center.getX() + minX - SPAWN_MARGIN, center.getY() - DOWN, center.getZ() + minZ - SPAWN_MARGIN,
				center.getX() + maxX + SPAWN_MARGIN, center.getY() + UP, center.getZ() + maxZ + SPAWN_MARGIN);
	}

	@Override
	protected void writeNbt(StructureContext context, NbtCompound nbt) {
		nbt.put("Center", NbtHelper.fromBlockPos(this.center));
		nbt.putInt("Variant", this.variant.ordinal());
		nbt.putInt("Rotation", this.rotation.ordinal());
		nbt.putLong("Seed", this.seed);
	}

	public NetherRuinLayout layout() {
		if (this.layout == null) {
			this.layout = NetherRuinLayout.generate(this.variant, this.rotation, this.seed);
		}
		return this.layout;
	}

	@Override
	public void generate(StructureWorldAccess world, StructureAccessor structureAccessor, ChunkGenerator chunkGenerator, Random random,
			BlockBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
		place(world, this.center, this.layout(), chunkBox, random);
	}

	/** Builds the ruin with its floor's centre at {@code center}, only within {@code clip}. */
	public static void place(ServerWorldAccess world, BlockPos center, NetherRuinLayout layout, BlockBox clip, Random random) {
		BlockPos.Mutable pos = new BlockPos.Mutable();
		// Clear sand and the like out of the ruin's way (a dune running into it).
		for (BlockPos column : layout.foundations) {
			for (int y = 0; y <= UP; y++) {
				pos.set(center.getX() + column.getX(), center.getY() + y, center.getZ() + column.getZ());
				if (clip.contains(pos) && !layout.blocks.containsKey(new BlockPos(column.getX(), y, column.getZ())) && isLoose(world.getBlockState(pos))) {
					world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
				}
			}
		}
		// Foundations: nether brick down to solid ground.
		for (BlockPos column : layout.foundations) {
			for (int y = -1; y >= -DOWN; y--) {
				pos.set(center.getX() + column.getX(), center.getY() + y, center.getZ() + column.getZ());
				if (!clip.contains(pos)) {
					break;
				}
				BlockState there = world.getBlockState(pos);
				if (there.isSolidBlock(world, pos)) {
					break;
				}
				world.setBlockState(pos, Blocks.NETHER_BRICKS.getDefaultState(), Block.NOTIFY_LISTENERS);
			}
		}
		for (Map.Entry<BlockPos, BlockState> entry : layout.blocks.entrySet()) {
			pos.set(center).move(entry.getKey());
			if (clip.contains(pos)) {
				world.setBlockState(pos, entry.getValue(), Block.NOTIFY_LISTENERS);
			}
		}
		// The netherrack ring, with fire on some of it, on the ground wherever it is.
		for (Map.Entry<BlockPos, Boolean> entry : layout.border.entrySet()) {
			int x = center.getX() + entry.getKey().getX(), z = center.getZ() + entry.getKey().getZ();
			for (int y = center.getY() + RING_SEARCH; y >= center.getY() - RING_SEARCH; y--) {
				pos.set(x, y, z);
				if (!clip.contains(pos)) {
					continue;
				}
				BlockState there = world.getBlockState(pos);
				if (there.isAir() || there.isReplaceable()) {
					continue;
				}
				if (isGround(there)) {
					world.setBlockState(pos, Blocks.NETHERRACK.getDefaultState(), Block.NOTIFY_LISTENERS);
					// Whatever grew on it (a dead bush) burns away; some of it is on fire.
					world.setBlockState(pos.move(0, 1, 0), entry.getValue() ? Blocks.FIRE.getDefaultState() : Blocks.AIR.getDefaultState(),
							Block.NOTIFY_LISTENERS);
				}
				break;
			}
		}
		if (layout.chest != null) {
			pos.set(center).move(layout.chest);
			if (clip.contains(pos) && world.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
				chest.setLootTable(DryCaves.RUIN_CHEST_LOOT, random.nextLong());
			}
		}
		if (layout.spawner != null) {
			pos.set(center).move(layout.spawner);
			if (clip.contains(pos) && world.getBlockEntity(pos) instanceof MobSpawnerBlockEntity spawner) {
				spawner.setEntityType(EntityType.BLAZE, random);
			}
		}
	}

	/** Loose floor stuff a ruin pushes out of its way. */
	private static boolean isLoose(BlockState state) {
		return state.isIn(BlockTags.SAND) || state.isOf(Blocks.DEAD_BUSH) || state.isOf(Blocks.SANDSTONE) || state.isOf(Blocks.RED_SANDSTONE);
	}

	/** What the netherrack ring takes the place of: the cavern's floor, not the ruin or the rock. */
	private static boolean isGround(BlockState state) {
		return state.isIn(BlockTags.SAND) || state.isIn(BlockTags.DIRT) || state.isOf(Blocks.SANDSTONE) || state.isOf(Blocks.RED_SANDSTONE)
				|| state.isOf(Blocks.STONE);
	}
}
