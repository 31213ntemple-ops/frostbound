package com.frostbound.wetcaves.mobs;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

/**
 * The Ancient Disciple's three ground glyphs, as the columns their lines run through (x, z offsets from the middle,
 * within {@code radius}). Each leaves room to stand between its lines: you dodge by standing in a gap, not by running
 * out of it. The disciple casts them in turn.
 *
 * <ul>
 *   <li>{@link #SPOKES}: eight lines running out from a ring round the middle, like a wheel (stand between spokes).</li>
 *   <li>{@link #RINGS}: rings at a third and two thirds of the way out and at the rim, each broken by a gap (stand
 *   between rings, or slip through a gap).</li>
 *   <li>{@link #LATTICE}: a grid of lines three blocks apart, turned 45° (stand in a diamond).</li>
 * </ul>
 */
public final class DiscipleGlyphs {
	public static final int SPOKES = 0, RINGS = 1, LATTICE = 2, COUNT = 3;

	private DiscipleGlyphs() {}

	/** The columns of glyph {@code pattern} at {@code radius}, turned by {@code turn} radians (packed with {@link ChunkPos#toLong}). */
	public static LongSet columns(int pattern, int radius, double turn) {
		LongSet out = new LongLinkedOpenHashSet();
		switch (pattern) {
			case SPOKES -> {
				ring(out, 1.6, 0.6, radius, turn, -1);
				for (int k = 0; k < 8; k++) {
					double a = turn + k * Math.PI / 4;
					for (double r = 1.5; r <= radius + 0.01; r += 0.35) {
						add(out, Math.cos(a) * r, Math.sin(a) * r);
					}
				}
			}
			case RINGS -> {
				ring(out, radius / 3.0, 0.55, radius, turn, 0);
				ring(out, radius * 2 / 3.0, 0.55, radius, turn + 2.1, 0);
				ring(out, radius, 0.55, radius, turn + 4.2, 0);
				add(out, 0, 0);
			}
			default -> {
				double c = Math.cos(turn + Math.PI / 4), s = Math.sin(turn + Math.PI / 4);
				for (int x = -radius; x <= radius; x++) {
					for (int z = -radius; z <= radius; z++) {
						if (x * x + z * z > radius * radius) {
							continue;
						}
						// In the turned frame, on a line every three blocks either way.
						double u = x * c + z * s, v = -x * s + z * c;
						if (near(u, 3.0) || near(v, 3.0)) {
							out.add(ChunkPos.toLong(x, z));
						}
					}
				}
			}
		}
		return out;
	}

	private static boolean near(double value, double spacing) {
		double m = Math.abs(value - Math.round(value / spacing) * spacing);
		return m < 0.5;
	}

	/** A ring of radius {@code r}, {@code width} thick, with a two-block gap at angle {@code gapAt} (none if {@code gap} < 0). */
	private static void ring(LongSet out, double r, double width, int limit, double gapAt, int gap) {
		int span = (int) Math.ceil(r + width + 1);
		for (int x = -span; x <= span; x++) {
			for (int z = -span; z <= span; z++) {
				double d = Math.sqrt(x * x + z * z);
				if (Math.abs(d - r) > width || d > limit + 0.5) {
					continue;
				}
				if (gap >= 0) {
					double a = Math.atan2(z, x) - gapAt;
					a = Math.atan2(Math.sin(a), Math.cos(a));
					if (Math.abs(a) * Math.max(r, 1) < 1.3) {
						continue;
					}
				}
				out.add(ChunkPos.toLong(x, z));
			}
		}
	}

	private static void add(LongSet out, double x, double z) {
		out.add(ChunkPos.toLong((int) Math.round(x), (int) Math.round(z)));
	}

	public static int x(long column) {
		return ChunkPos.getPackedX(column);
	}

	public static int z(long column) {
		return ChunkPos.getPackedZ(column);
	}

	/** The block a line at {@code column} is carved into: the top of the ground there, near {@code centre}'s height. */
	public static BlockPos ground(net.minecraft.world.World world, BlockPos centre, long column) {
		BlockPos.Mutable p = new BlockPos.Mutable(centre.getX() + x(column), centre.getY() + 3, centre.getZ() + z(column));
		for (int i = 0; i < 8; i++) {
			if (!world.getBlockState(p).isAir() && world.getBlockState(p.up()).getCollisionShape(world, p.up()).isEmpty()) {
				return p.toImmutable();
			}
			p.move(0, -1, 0);
		}
		return null;
	}
}
