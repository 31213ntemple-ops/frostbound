package com.frostbound.altar;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Where an altar's floating offering icons are (one per item the next level takes, in a row across the top slab, left
 * to right as you face the altar) and which one a player is aiming at. Shared by the client (drawing them, the hover
 * text) and the server (checking what a player took back), so both agree.
 */
public final class AltarIcons {
	/** The top of the pedestal's slab over the block (its model is 22 pixels tall). */
	public static final double TOP = 22 / 16.0;
	/** How high over the slab the icons float (their middle). */
	public static final double FLOAT = 0.3;
	/** Between neighbouring icons. */
	public static final double SPACING = 0.42;
	/** An icon counts as aimed at within this of its middle. */
	public static final double RADIUS = 0.24;

	private AltarIcons() {}

	/** The {@code index}th of {@code count} icons' middle (before it bobs). */
	public static Vec3d position(BlockPos altar, Direction facing, int index, int count) {
		Direction right = facing.rotateYCounterclockwise();
		double offset = (index - (count - 1) / 2.0) * SPACING;
		return new Vec3d(altar.getX() + 0.5 + right.getOffsetX() * offset, altar.getY() + TOP + FLOAT, altar.getZ() + 0.5 + right.getOffsetZ() * offset);
	}

	/** Which of {@code count} icons a look from {@code eye} along {@code look} hits within {@code reach} (the nearest), or -1. */
	public static int aimed(Vec3d eye, Vec3d look, BlockPos altar, Direction facing, int count, double reach) {
		Vec3d dir = look.normalize();
		int best = -1;
		double bestT = Double.MAX_VALUE;
		for (int i = 0; i < count; i++) {
			Vec3d to = position(altar, facing, i, count).subtract(eye);
			double t = to.dotProduct(dir);
			if (t < 0 || t > reach) {
				continue;
			}
			double miss = to.subtract(dir.multiply(t)).lengthSquared();
			if (miss <= RADIUS * RADIUS && t < bestT) {
				best = i;
				bestT = t;
			}
		}
		return best;
	}
}
