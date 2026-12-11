package com.frostbound.wetcaves.gen;

import com.frostbound.drycaves.CavernShape;
import com.frostbound.drycaves.DryCavesBiome;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.MultiNoiseBiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Where the Wet Forested Caves are, and their shape, column by column. Everything placed in them reads this: the
 * carving ({@link WetCavernFeature}), the forest ({@link WetCaveForestFeature}), the landmarks ({@link WetCaveStructure})
 * and the biome itself ({@code MultiNoiseBiomeSourceMixin}), so they always agree.
 *
 * <p><b>Where:</b> the world is cut into regions {@code regionSize} blocks square (768). Each region tries up to
 * {@link #TRIES} spots for a cave's middle, well inside it, and takes the first where vanilla's own pick (before the
 * cavern trims the biome) is the Wet Caves' climate at the floor, the middle and the roof, and no Dry Forested Cave
 * is near. So a region has one cave or none, and a cave never meets another or a dry one.
 *
 * <p><b>The cave:</b> a great round hall {@link #MIN_RADIUS}–{@link #MAX_RADIUS} blocks across its radius, its outline
 * wobbling. The floor is flat-ish (it rolls a block or two), climbing the last {@code 1 - SLOPE_START} of the way to
 * the wall; the roof is a dome {@link #DOME} blocks over the floor in the middle, coming down to meet the slope at the
 * edge. Round each landmark the floor is flat.
 *
 * <p><b>Its landmarks</b> ({@link Layout}): three living trees in the middle, 120° apart, a little over a third of
 * the way out; one or two monoliths in the gaps between them, two thirds out; and the Altar of the Ancients in a free gap,
 * half way. Jungle grows within {@link #JUNGLE_RADIUS} of a monolith, dark oak elsewhere.
 *
 * <p>Depends only on the world's noise (its seed from {@link CavernShape#seedOf}) and vanilla's biome pick, so every
 * chunk, structure and biome lookup works out the same caves in any order.
 */
public final class WetCavernShape {
	public static final int[] SAMPLE_YS = {-40, -24, -6};
	public static final int BASE_FLOOR_Y = -38;
	public static final int MIN_RADIUS = 92, MAX_RADIUS = 108;
	/** The roof's height over the floor in the middle. */
	public static final int DOME = 50;
	/** Where (share of the radius) the floor starts climbing to the wall, and how far it climbs. */
	public static final double SLOPE_START = 0.86;
	public static final int EDGE_RISE = 10;
	/** Jungle grows this far round a monolith (blocks). */
	public static final int JUNGLE_RADIUS = 30;
	/** Flat ground kept round each landmark (blocks from its middle). */
	public static final int TREE_CLEAR = 24, MONOLITH_CLEAR = 15, ALTAR_CLEAR = 9;
	/** The biome's band in an open column: from {@link #ABOVE} over the roof down to {@link #BELOW} under the floor. */
	public static final int ABOVE = 16, BELOW = 12;
	static final int TRIES = 4;

	public enum Kind { TREE, MONOLITH, ALTAR }

	/** A landmark: what, where (its middle), its own seed, which way it faces (towards the cave's middle). */
	public record Landmark(Kind kind, int x, int z, long seed, Direction facing) {
		public int clear() {
			return switch (this.kind) {
				case TREE -> TREE_CLEAR;
				case MONOLITH -> MONOLITH_CLEAR;
				case ALTAR -> ALTAR_CLEAR;
			};
		}
	}

	public record Layout(List<Landmark> landmarks) {
		public List<Landmark> of(Kind kind) {
			return this.landmarks.stream().filter(l -> l.kind == kind).toList();
		}
	}

	/** A cave: its middle, radius, main floor height, seed and landmarks. */
	public record Cave(long seed, int x, int z, int radius, int floorY, Layout layout, double[] phases) {
		/** The radius towards (x, z), its outline wobbling. */
		public double radiusTowards(double dx, double dz) {
			double a = Math.atan2(dz, dx);
			return this.radius * (1 + 0.06 * Math.sin(3 * a + this.phases[0]) + 0.04 * Math.sin(5 * a + this.phases[1])
					+ 0.025 * Math.sin(9 * a + this.phases[2]));
		}
	}

	/**
	 * One column: open or rock, the top block of its floor (air starts one above), the last air block under the roof,
	 * how far out it is ({@code edge}: 0 in the middle, 1 at the wall), and its cave.
	 */
	public record Column(boolean open, int floor, int ceiling, double edge, @Nullable Cave cave) {
		public static final Column ROCK = new Column(false, 0, 0, 1, null);

		public int room() {
			return this.ceiling - this.floor;
		}
	}

	/** Vanilla's raw pick, as the cave finder asks it: whether a spot (block x, y, z) is the Wet Caves, or the Dry ones. */
	public interface Climate {
		boolean wet(int x, int y, int z);

		boolean dry(int x, int y, int z);
	}

	private final long seed;
	private final Climate climate;
	private final int regionSize;
	private final Long2ObjectOpenHashMap<Cave> regions = new Long2ObjectOpenHashMap<>();
	private static final Cave NONE = new Cave(0, 0, 0, 0, 0, new Layout(List.of()), new double[3]);
	private BiomeSource source;
	private MultiNoiseUtil.MultiNoiseSampler sampler;

	public WetCavernShape(long seed, Climate climate, int regionSize) {
		this.seed = seed ^ 0x57657443617665L;
		this.climate = climate;
		this.regionSize = Math.max(MAX_RADIUS * 3, regionSize);
	}

	private static final ThreadLocal<WetCavernShape> LAST = new ThreadLocal<>();

	/** The shape for this biome source and world noise, reused per thread. */
	public static WetCavernShape of(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler) {
		WetCavernShape last = LAST.get();
		if (last != null && last.source == source && last.sampler == sampler) {
			if (last.regions.size() > 4096) {
				last.regions.clear();
			}
			return last;
		}
		WetCavernShape shape = create(source, sampler);
		LAST.set(shape);
		return shape;
	}

	/** A shape reading vanilla's raw biome pick (before the caves trim the biomes to their caverns). */
	public static WetCavernShape create(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler) {
		Climate climate = new Climate() {
			private RegistryEntry<Biome> at(int x, int y, int z) {
				int bx = BiomeCoords.fromBlock(x), by = BiomeCoords.fromBlock(y), bz = BiomeCoords.fromBlock(z);
				return source instanceof MultiNoiseBiomeSource multiNoise ? multiNoise.getBiomeAtPoint(sampler.sample(bx, by, bz))
						: source.getBiome(bx, by, bz, sampler);
			}

			@Override
			public boolean wet(int x, int y, int z) {
				return WetCavesBiome.generates() && at(x, y, z).matchesKey(WetCavesBiome.KEY);
			}

			@Override
			public boolean dry(int x, int y, int z) {
				return at(x, y, z).matchesKey(DryCavesBiome.KEY);
			}
		};
		WetCavernShape shape = new WetCavernShape(CavernShape.seedOf(sampler), climate, WetCavesBiome.regionSize());
		shape.source = source;
		shape.sampler = sampler;
		return shape;
	}

	public int regionSize() {
		return this.regionSize;
	}

	// ---- Caves ----

	/** The cave of the region (region coordinates), or null. */
	public @Nullable Cave caveOfRegion(int rx, int rz) {
		long key = ((long) rx << 32) | (rz & 0xFFFFFFFFL);
		Cave cave = this.regions.get(key);
		if (cave == null) {
			cave = this.findCave(rx, rz);
			this.regions.put(key, cave == null ? NONE : cave);
		}
		return cave == NONE ? null : cave;
	}

	/** The cave whose region holds block (x, z), or null (its middle is always well inside the region). */
	public @Nullable Cave caveAt(int x, int z) {
		return this.caveOfRegion(Math.floorDiv(x, this.regionSize), Math.floorDiv(z, this.regionSize));
	}

	private @Nullable Cave findCave(int rx, int rz) {
		Random random = new Random(this.seed ^ (rx * 341873128712L) ^ (rz * 132897987541L));
		int margin = MAX_RADIUS + 24;
		for (int t = 0; t < TRIES; t++) {
			int x = rx * this.regionSize + margin + random.nextInt(this.regionSize - 2 * margin);
			int z = rz * this.regionSize + margin + random.nextInt(this.regionSize - 2 * margin);
			int radius = MIN_RADIUS + random.nextInt(MAX_RADIUS - MIN_RADIUS + 1);
			long caveSeed = random.nextLong();
			if (this.fits(x, z, radius)) {
				Random r = new Random(caveSeed);
				int floorY = BASE_FLOOR_Y + r.nextInt(5) - 2;
				double[] phases = {r.nextDouble() * Math.PI * 2, r.nextDouble() * Math.PI * 2, r.nextDouble() * Math.PI * 2};
				return new Cave(caveSeed, x, z, radius, floorY, layout(r, x, z, radius), phases);
			}
		}
		return null;
	}

	/** Whether a cave can open here: the Wet Caves' climate in its middle (all three heights) and no Dry Caves near. */
	private boolean fits(int x, int z, int radius) {
		for (int y : SAMPLE_YS) {
			if (!this.climate.wet(x, y, z)) {
				return false;
			}
		}
		int reach = radius + 40;
		for (int dx = -reach; dx <= reach; dx += 16) {
			for (int dz = -reach; dz <= reach; dz += 16) {
				if (dx * dx + dz * dz <= reach * reach && this.climate.dry(x + dx, CavernShape.SAMPLE_Y, z + dz)) {
					return false;
				}
			}
		}
		return true;
	}

	/** The landmarks: three trees round the middle, one or two monoliths and the altar in the gaps between them. */
	static Layout layout(Random r, int x, int z, int radius) {
		List<Landmark> out = new ArrayList<>();
		double a0 = r.nextDouble() * Math.PI * 2;
		for (int i = 0; i < 3; i++) {
			double a = a0 + i * Math.PI * 2 / 3 + (r.nextDouble() - 0.5) * 0.25;
			double d = radius * (0.34 + r.nextDouble() * 0.04);
			out.add(landmark(Kind.TREE, x, z, a, d, r.nextLong()));
		}
		List<Integer> gaps = new ArrayList<>(List.of(0, 1, 2));
		Collections.shuffle(gaps, r);
		int monoliths = 1 + r.nextInt(2);
		for (int i = 0; i < monoliths; i++) {
			double a = a0 + Math.PI / 3 + gaps.get(i) * Math.PI * 2 / 3 + (r.nextDouble() - 0.5) * 0.2;
			out.add(landmark(Kind.MONOLITH, x, z, a, radius * (0.62 + r.nextDouble() * 0.04), r.nextLong()));
		}
		double a = a0 + Math.PI / 3 + gaps.get(monoliths) * Math.PI * 2 / 3;
		out.add(landmark(Kind.ALTAR, x, z, a, radius * 0.48, r.nextLong()));
		return new Layout(List.copyOf(out));
	}

	private static Landmark landmark(Kind kind, int cx, int cz, double angle, double distance, long seed) {
		int x = cx + (int) Math.round(Math.cos(angle) * distance), z = cz + (int) Math.round(Math.sin(angle) * distance);
		// Facing the middle of the cave.
		Direction facing = Direction.fromVector(Integer.signum(Math.abs(cx - x) >= Math.abs(cz - z) ? cx - x : 0), 0,
				Integer.signum(Math.abs(cx - x) >= Math.abs(cz - z) ? 0 : cz - z));
		return new Landmark(kind, x, z, seed, facing == null ? Direction.NORTH : facing);
	}

	// ---- Columns ----

	public Column column(int x, int z) {
		Cave cave = this.caveAt(x, z);
		return cave == null ? Column.ROCK : column(cave, x, z);
	}

	/** Column (x, z) of {@code cave}. */
	public static Column column(Cave cave, int x, int z) {
		double dx = x + 0.5 - cave.x, dz = z + 0.5 - cave.z;
		double distance = Math.sqrt(dx * dx + dz * dz);
		double e = distance / cave.radiusTowards(dx, dz);
		if (e >= 1) {
			return Column.ROCK;
		}
		long s = cave.seed;
		// The floor rolls gently; it climbs to the wall over the outer slope (steeper as it goes).
		double roll = 1.3 * Math.sin(x * 0.047 + (s & 63)) * Math.cos(z * 0.052 + ((s >> 6) & 63)) + 0.6 * Math.sin((x + z) * 0.11 + ((s >> 12) & 63));
		double floor = cave.floorY + roll;
		if (e > SLOPE_START) {
			double t = (e - SLOPE_START) / (1 - SLOPE_START);
			floor += EDGE_RISE * t * t + 2.0 * t * Math.sin(Math.atan2(dz, dx) * 7 + (s & 31));
		}
		// Flat round the landmarks.
		for (Landmark l : cave.layout.landmarks) {
			double ld = Math.hypot(x + 0.5 - l.x, z + 0.5 - l.z);
			double inner = l.clear(), outer = l.clear() + 8;
			if (ld < outer) {
				double w = ld <= inner ? 0 : smooth((ld - inner) / (outer - inner));
				floor = cave.floorY + (floor - cave.floorY) * w;
			}
		}
		int floorY = (int) Math.round(floor);
		// The dome: high in the middle, curving down to the slope at the wall, a little lumpy.
		double lump = 1.5 * Math.sin(x * 0.09 + ((s >> 18) & 63)) * Math.sin(z * 0.083 + ((s >> 24) & 63));
		double roof = cave.floorY + 6 + (DOME - 6) * Math.sqrt(Math.max(0, 1 - e * e)) + lump;
		int ceiling = (int) Math.round(Math.max(roof, floorY + 3));
		return new Column(true, floorY, ceiling, e, cave);
	}

	private static double smooth(double t) {
		t = MathHelper.clamp(t, 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** Whether block (x, z) grows jungle (near a monolith) rather than dark oak. */
	public static boolean isJungle(Cave cave, int x, int z) {
		for (Landmark l : cave.layout.of(Kind.MONOLITH)) {
			double wobble = 4 * Math.sin(Math.atan2(z - l.z, x - l.x) * 5 + (l.seed & 15));
			if (Math.hypot(x - l.x, z - l.z) < JUNGLE_RADIUS + wobble) {
				return true;
			}
		}
		return false;
	}

	/** The landmark whose ground (block x, z) is, or null: the forest leaves it alone. */
	public static @Nullable Landmark landmarkAt(Cave cave, int x, int z) {
		for (Landmark l : cave.layout.landmarks) {
			if (Math.hypot(x + 0.5 - l.x, z + 0.5 - l.z) < l.clear() + 2) {
				return l;
			}
		}
		return null;
	}

	// ---- The biome ----

	/** Whether this biome cell (biome coordinates) is the Wet Caves: its column is open and the height in its band. */
	public boolean keeps(int biomeX, int biomeY, int biomeZ) {
		int x = BiomeCoords.toBlock(biomeX) + 2, z = BiomeCoords.toBlock(biomeZ) + 2;
		Cave cave = this.caveAt(x, z);
		if (cave == null) {
			return false;
		}
		Column column = column(cave, x, z);
		int y = BiomeCoords.toBlock(biomeY) + 2;
		// At least 70 tall, like the Dry Caves' band: taller than /locate biome's 64-block vertical steps.
		return column.open() && y <= column.ceiling() + ABOVE && y >= Math.min(column.floor() - BELOW, column.ceiling() + ABOVE - 70);
	}

	/** Cheap first look: whether this cell's region has a cave at all, and the cell is within its reach. */
	public boolean couldOpen(int biomeX, int biomeZ) {
		int x = BiomeCoords.toBlock(biomeX) + 2, z = BiomeCoords.toBlock(biomeZ) + 2;
		Cave cave = this.caveAt(x, z);
		return cave != null && Math.abs(x - cave.x) <= MAX_RADIUS * 1.2 && Math.abs(z - cave.z) <= MAX_RADIUS * 1.2;
	}
}
