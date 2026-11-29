package com.frostbound.drycaves;

import com.frostbound.mushrooms.GiantMushroomShape;
import com.frostbound.mushrooms.GiantMushrooms;
import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

import java.util.List;

/**
 * A giant mushroom ({@link GiantMushrooms}) on a ledge of the Dry Forested Caves
 * ({@code frostbound:cavern_giant_mushroom}, placed on both ledges by {@link CavernFloorPlacement}, 14 tries a chunk). Picks a
 * shape at random among those that fit: the stem's path must be open above its foot (the foot's {@link #FOOT_LAYERS}
 * layers may root into the slope beside it) and most of the cap too (a cap may push a little into the wall or roof).
 */
public class CavernMushroomFeature extends Feature<DefaultFeatureConfig> {
	/** Most of the cap that may run into rock. */
	public static final double MAX_CAP_IN_ROCK = 0.25;
	/** Stem layers at the bottom that may be in the ground: the foot roots into the slope or terrace riser beside it. */
	public static final int FOOT_LAYERS = 4;

	public CavernMushroomFeature(Codec<DefaultFeatureConfig> codec) {
		super(codec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		StructureWorldAccess world = context.getWorld();
		BlockPos origin = context.getOrigin();
		if (!world.getBlockState(origin.down()).isSolidBlock(world, origin.down())) {
			return false;
		}
		List<GiantMushroomShape> shapes = Util.copyShuffled(GiantMushroomShape.values(), context.getRandom());
		for (GiantMushroomShape shape : shapes) {
			if (fits(world, origin, shape)) {
				GiantMushrooms.placeGenerated(world, origin, shape);
				return true;
			}
		}
		return false;
	}

	public static boolean fits(StructureWorldAccess world, BlockPos origin, GiantMushroomShape shape) {
		for (BlockPos rel : shape.stem) {
			// The flared foot may grow into the ground (on a slope it roots into the rise beside it); above it the
			// stem's path must be open.
			if (rel.getY() >= FOOT_LAYERS && !isOpen(world.getBlockState(origin.add(rel)))) {
				return false;
			}
		}
		int inRock = 0;
		for (BlockPos rel : shape.cap) {
			if (!isOpen(world.getBlockState(origin.add(rel)))) {
				inRock++;
			}
		}
		return inRock <= shape.cap.size() * MAX_CAP_IN_ROCK;
	}

	private static boolean isOpen(BlockState state) {
		return state.isAir() || state.isReplaceable();
	}
}
