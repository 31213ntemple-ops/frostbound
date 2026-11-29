package com.frostbound.drycaves;

import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.TreeConfiguredFeatures;
import net.minecraft.world.gen.feature.util.FeatureContext;

import java.util.ArrayList;
import java.util.List;

/**
 * What gives the Dry Forested Caves away from the surface, like azaleas over Lush Caves
 * ({@code frostbound:dry_caves_surface_marker}): now and then, over the cavern's main floor, a patch of sand and
 * red sand breaks through the snow with an acacia growing out of it (and a dead bush or two).
 *
 * The acacia comes first and the patch is laid round wherever it grew, so a patch always has its tree. Runs after
 * snow is laid ({@code freeze_top_layer}), so the patch stays bare and the acacia has no snow on it.
 * Only touches its own chunk (the tree can reach a little past it, as trees do).
 */
public class SurfaceMarkerFeature extends Feature<DefaultFeatureConfig> {
	/** One chunk in this many over the cavern gets a patch. */
	public static final int RARITY = 3;
	/** Spots tried for the acacia round one column, and columns tried in a chunk. */
	private static final int TREE_TRIES = 8, SPOT_TRIES = 4;

	public SurfaceMarkerFeature(Codec<DefaultFeatureConfig> codec) {
		super(codec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		if (!DryCaves.generates()) {
			return false;
		}
		Random random = context.getRandom();
		if (random.nextInt(RARITY) != 0) {
			return false;
		}
		ChunkPos chunk = new ChunkPos(context.getOrigin());
		StructureWorldAccess world = context.getWorld();
		CavernShape shape = CavernShape.of(world, context.getGenerator());
		// A few spots over the cavern (its floor or ledges), until one has room for the acacia.
		for (int i = 0; i < SPOT_TRIES; i++) {
			int x = chunk.getStartX() + 3 + random.nextInt(10), z = chunk.getStartZ() + 3 + random.nextInt(10);
			if (shape.column(x, z).isOpen() && mark(world, context.getGenerator(), random, x, z)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Grows the acacia at column x, z (or a spot within 2 blocks of it with room: a spruce's branches can be in the way)
	 * and lays the patch round it. Without room for the tree anywhere there, it does nothing and returns false.
	 */
	public static boolean mark(StructureWorldAccess world, ChunkGenerator generator, Random random, int x, int z) {
		BlockPos start = ground(world, x, z);
		var acacia = world.getRegistryManager().get(RegistryKeys.CONFIGURED_FEATURE).getEntry(TreeConfiguredFeatures.ACACIA);
		if (start == null || acacia.isEmpty()) {
			return false;
		}
		BlockPos tree = null;
		for (int i = 0; i < TREE_TRIES && tree == null; i++) {
			BlockPos at = i == 0 ? start : ground(world, x + random.nextInt(5) - 2, z + random.nextInt(5) - 2);
			if (at == null || Math.abs(at.getY() - start.getY()) > 2) {
				continue;
			}
			// A tree can't grow up through a snow layer: clear it first, and put it back if the tree doesn't fit.
			BlockState above = world.getBlockState(at.up());
			if (above.isOf(Blocks.SNOW)) {
				world.setBlockState(at.up(), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
			}
			if (acacia.get().value().generate(world, generator, random, at.up())) {
				tree = at;
			} else if (above.isOf(Blocks.SNOW)) {
				world.setBlockState(at.up(), above, Block.NOTIFY_LISTENERS);
			}
		}
		if (tree == null) {
			return false;
		}
		BlockPos center = tree;
		ChunkPos chunk = new ChunkPos(center);
		boolean mostlyRed = random.nextBoolean();
		int radius = 3 + random.nextInt(3);
		BlockPos.Mutable pos = new BlockPos.Mutable();
		List<BlockPos> sand = new ArrayList<>();
		// Under the trunk too (the tree put dirt there).
		world.setBlockState(center, (mostlyRed ? Blocks.RED_SAND : Blocks.SAND).getDefaultState(), Block.NOTIFY_LISTENERS);
		for (int dx = -radius - 1; dx <= radius + 1; dx++) {
			for (int dz = -radius - 1; dz <= radius + 1; dz++) {
				int px = center.getX() + dx, pz = center.getZ() + dz;
				if (px < chunk.getStartX() || px > chunk.getEndX() || pz < chunk.getStartZ() || pz > chunk.getEndZ()
						|| dx * dx + dz * dz > radius * radius + random.nextInt(radius + 2)) {
					continue;
				}
				BlockPos top = ground(world, px, pz);
				if (top == null || Math.abs(top.getY() - center.getY()) > 2) {
					continue;
				}
				// Bare it: no snow or (snowy) grass on it.
				pos.set(top).move(0, 1, 0);
				BlockState above = world.getBlockState(pos);
				if (!above.isAir() && (above.isOf(Blocks.SNOW) || above.isReplaceable())) {
					world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
					// And a tall plant's top half.
					if (above.contains(Properties.DOUBLE_BLOCK_HALF)) {
						world.setBlockState(pos.move(0, 1, 0), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
					}
				}
				boolean red = random.nextFloat() < (mostlyRed ? 0.7f : 0.3f);
				world.setBlockState(top, (red ? Blocks.RED_SAND : Blocks.SAND).getDefaultState(), Block.NOTIFY_LISTENERS);
				sand.add(top);
				pos.set(top).move(0, -1, 0);
				if (isGround(world.getBlockState(pos))) {
					world.setBlockState(pos, (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).getDefaultState(), Block.NOTIFY_LISTENERS);
				}
			}
		}
		for (int i = 0; i < 2 && !sand.isEmpty(); i++) {
			BlockPos at = sand.get(random.nextInt(sand.size())).up();
			if (world.getBlockState(at).isAir()) {
				world.setBlockState(at, Blocks.DEAD_BUSH.getDefaultState(), Block.NOTIFY_LISTENERS);
			}
		}
		return true;
	}

	/** The top ground block of a column (under any tree, snow or grass), or null if it's water, ice or something not to bury. */
	static BlockPos ground(StructureWorldAccess world, int x, int z) {
		BlockPos.Mutable pos = new BlockPos.Mutable(x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
		while (pos.getY() > world.getBottomY() && isOver(world.getBlockState(pos))) {
			pos.move(0, -1, 0);
		}
		return isGround(world.getBlockState(pos)) ? pos.toImmutable() : null;
	}

	/** What's over the ground: looked past for it (branches, snow, grass). */
	private static boolean isOver(BlockState state) {
		return state.isAir() || state.isOf(Blocks.SNOW) || state.isIn(BlockTags.LOGS) || state.isIn(BlockTags.LEAVES)
				|| state.isReplaceable() && state.getFluidState().isEmpty();
	}

	private static boolean isGround(BlockState state) {
		return state.isIn(BlockTags.DIRT) || state.isIn(BlockTags.SAND) || state.isOf(Blocks.SNOW_BLOCK) || state.isOf(Blocks.GRAVEL)
				|| state.isOf(Blocks.STONE) || state.isOf(Blocks.POWDER_SNOW) || state.isOf(Blocks.SANDSTONE) || state.isOf(Blocks.RED_SANDSTONE);
	}
}
