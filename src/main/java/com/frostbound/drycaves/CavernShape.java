package com.frostbound.drycaves;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.noise.SimplexNoiseSampler;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.MultiNoiseBiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the Dry Forested Caves' cavern is, column by column: whether a column is open, its floor (the main
 * floor, or a raised ledge along the walls) and its ceiling. Everything placed in the caves reads it: the
 * carving ({@link DryCavernFeature}), the floor and ledge decorations ({@link CavernFloorPlacement}), the
 * surface marker and the ruins, so they always agree on where the floor is.
 *
 * <p>A column is only ever open inside the biome (its 4×4 cell is the caves at each of {@link #SAMPLE_YS}), and the
 * biome is only ever where the cavern is ({@link CavesBiomeFilter}), so standing in Dry Forested Caves means standing
 * in the cavern. A column's <b>openness</b> is how much of the biome surrounds it: the share of the biome's cells
 * within {@link #REACH} blocks, nearer cells weighing more. 1 deep inside, about 0.5 on the biome's edge. A little
 * noise wiggles it (two scales: bays and crags) so the walls aren't the biome's blocky outline. Then, with {@code e}
 * that wiggled openness:
 * <pre>
 *   e &lt; 0.5          rock (the wall, at or just inside the biome's edge; e wiggles inward from the openness)
 *   0.5 – 0.88       the slopes: the ground climbs towards the wall, 5 to 15 blocks by the time it gets there
 *                    (only in their outer three quarters: their foot stays level, so even a small cave has a
 *                    floor for its ruins)
 *   0.88 and over    the main floor: sand and red sand, acacias, the ruins
 * </pre>
 * The climb isn't a staircase: it steepens towards the wall (a scree curve), rocky lumps stand out of it near the
 * wall, and where a slow noise says so it breaks into terraces of uneven height (flat shelves with short risers), so
 * some of the edge is eroded mesa and some plain slope. Its {@link Column#rise} names the tier the decorations go by:
 * under 3 up is main floor, under 8 a low ledge, higher a high ledge. Giant mushrooms grow on both ledges.
 *
 * <p>The floor rolls gently (dunes). The roof is about {@link #HEIGHT} above it, lumpy, and in the outer 40% of
 * the slopes it curves down to meet the ground (the ledges inside that keep room for giant mushrooms) ({@link #ROOF_MEETS}), so the cavern closes like a cave rather than
 * ending in a sheer wall.
 * Depends only on the world's noise (its seed included: {@link #seedOf}) and the biome, so every chunk, structure
 * and biome lookup works the same column out the same way.
 */
public final class CavernShape {
	/**
	 * Heights the biome is checked at: about the floor, the middle and the roof. A cell only counts as the caves if
	 * it's the caves at all three. Biomes deep down reach a little past their climate wherever nothing else is closer,
	 * and how far changes with depth, so the edge of the biome isn't straight up and down; this keeps the cavern
	 * inside it from floor to roof (its spawns, temperature and colours all the way up).
	 */
	public static final int[] SAMPLE_YS = {-40, -24, -6};
	/** The middle one, for code that looks at a single height. */
	public static final int SAMPLE_Y = -24;
	/** Average main floor in a real world. */
	public static final int BASE_FLOOR_Y = -36;
	/** Average room between the main floor and the ceiling. */
	public static final int HEIGHT = 32;
	/** How far around a column the biome is looked at for its openness, in blocks. */
	public static final int REACH = 28;
	/** How far up a column's floor must be for a low ledge, and for a high one. */
	public static final int LOW_LEDGE_RISE = 3;
	public static final int HIGH_LEDGE_RISE = 8;
	/** Room left where the roof meets the slope, at the very wall. */
	public static final int ROOM_AT_WALL = 3;

	static final double WALL = 0.5;
	/** Where the ground starts climbing towards the walls. */
	static final double SLOPE_START = 0.88;
	/** How far across the slopes (0 at their foot, 1 at the wall) the roof starts coming down to meet them. */
	static final double ROOF_MEETS = 0.6;
	/** A core cell: this much of its surroundings (by the mask) are the caves. A cave only opens near one ({@link #cell}). */
	static final double CORE = 0.9;
	/** How near a core a cell must be to open, in cells (4 blocks each). */
	static final int CORE_REACH = 7;

	public enum Tier {
		/** Rock: no cavern here. */
		NONE,
		FLOOR,
		LOW_LEDGE,
		HIGH_LEDGE;

		public boolean isLedge() {
			return this == LOW_LEDGE || this == HIGH_LEDGE;
		}
	}

	/**
	 * One column: the top block of its floor (air starts one above), the last air block under the ceiling, and how
	 * far the floor stands above the main floor's ground there (0 on the main floor), and how far across the slopes it
	 * is ({@code edge}: 0 at their foot or on the main floor, 1 at the wall).
	 */
	public record Column(Tier tier, int floor, int ceiling, int rise, double edge) {
		static final Column ROCK = new Column(Tier.NONE, 0, 0, 0, 1.0);

		public boolean isOpen() {
			return this.tier != Tier.NONE;
		}

		public int room() {
			return this.ceiling - this.floor;
		}
	}

	/** Whether a biome cell (biome coordinates, a column of them through the cavern's height) is the caves. */
	@FunctionalInterface
	public interface BiomeMask {
		boolean contains(int biomeX, int biomeZ);
	}

	private final Noises noises;
	private final BiomeMask mask;
	private final int baseY;
	/** Biome cells already looked up ({@link #rawCell}), and which of them the cavern can open in ({@link #cell}). */
	private final Long2ByteOpenHashMap rawCells = new Long2ByteOpenHashMap();
	private final Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
	private final Long2ByteOpenHashMap cores = new Long2ByteOpenHashMap();
	/** Columns already worked out, by cell middle, for {@link CavesBiomeFilter} (it asks about one cell at many heights). */
	private final Long2ObjectOpenHashMap<Column> cellColumns = new Long2ObjectOpenHashMap<>();
	/** What the mask reads, for {@link #of(StructureWorldAccess, ChunkGenerator)} to know a shape it can reuse. */
	private BiomeSource source;
	private MultiNoiseUtil.MultiNoiseSampler sampler;

	public CavernShape(long seed, BiomeMask mask, int baseY) {
		this.noises = Noises.of(seed);
		this.mask = mask;
		this.baseY = baseY;
	}

	/**
	 * The shape in a real world being generated (its biome source, so it works outside the chunks in reach). Each
	 * worker thread keeps one per world and reuses it, so the biome cells a chunk's carving looked up are still
	 * there for its decorations.
	 */
	public static CavernShape of(StructureWorldAccess world, ChunkGenerator generator) {
		return of(generator.getBiomeSource(), world.toServerWorld().getChunkManager().getNoiseConfig().getMultiNoiseSampler());
	}

	/** The shape for this biome source and world noise, reused per thread (see above). */
	public static CavernShape of(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler) {
		CavernShape last = LAST.get();
		if (last != null && last.source == source && last.sampler == sampler) {
			if (last.rawCells.size() > 32768) {
				last.rawCells.clear();
				last.cells.clear();
				last.cores.clear();
			}
			if (last.cellColumns.size() > 4096) {
				last.cellColumns.clear();
			}
			return last;
		}
		CavernShape shape = create(source, sampler, seedOf(sampler));
		LAST.set(shape);
		return shape;
	}

	private static final ThreadLocal<CavernShape> LAST = new ThreadLocal<>();

	/**
	 * A fresh shape. The mask reads the biome source's own pick (for vanilla's multi-noise source, before
	 * {@link CavesBiomeFilter} trims the biome to the cavern, which would be going round in circles).
	 */
	public static CavernShape create(BiomeSource source, MultiNoiseUtil.MultiNoiseSampler sampler, long seed) {
		CavernShape shape = new CavernShape(seed, (bx, bz) -> {
			for (int y : SAMPLE_YS) {
				int by = BiomeCoords.fromBlock(y);
				RegistryEntry<Biome> biome = source instanceof MultiNoiseBiomeSource multiNoise
						? multiNoise.getBiomeAtPoint(sampler.sample(bx, by, bz))
						: source.getBiome(bx, by, bz, sampler);
				if (!isCaves(biome)) {
					return false;
				}
			}
			return true;
		}, BASE_FLOOR_Y);
		shape.source = source;
		shape.sampler = sampler;
		return shape;
	}

	/**
	 * The seed for the cavern's own noise (dunes, walls, the roof), from the world's noise: biome lookups (which
	 * {@link CavesBiomeFilter} runs in) only have that, not the world seed. The same world always gives the same.
	 */
	public static long seedOf(MultiNoiseUtil.MultiNoiseSampler sampler) {
		long seed = 0x44727943617665L;
		int[][] points = {{0, 0}, {1000, -700}, {-2300, 1900}, {5100, 4100}};
		for (int[] p : points) {
			MultiNoiseUtil.NoiseValuePoint n = sampler.sample(p[0], 0, p[1]);
			for (long v : new long[] {n.temperatureNoise(), n.humidityNoise(), n.continentalnessNoise(), n.erosionNoise(), n.weirdnessNoise()}) {
				seed = seed * 31 + v;
			}
		}
		return seed;
	}

	static boolean isCaves(RegistryEntry<Biome> biome) {
		return biome.matchesKey(DryCaves.BIOME);
	}

	public int baseY() {
		return this.baseY;
	}

	// ---- Columns ----

	public Column column(BlockPos pos) {
		return column(pos.getX(), pos.getZ());
	}

	public Column column(int x, int z) {
		if (!cell(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(z))) {
			return Column.ROCK;
		}
		return column(x, z, openness(x, z));
	}

	/** The column in the middle of a biome cell (cached: the biome filter asks about each cell at many heights). */
	public Column cellColumn(int biomeX, int biomeZ) {
		long key = ((long) biomeX << 32) | (biomeZ & 0xFFFFFFFFL);
		Column c = this.cellColumns.get(key);
		if (c == null) {
			c = column(biomeX * 4 + 2, biomeZ * 4 + 2);
			this.cellColumns.put(key, c);
		}
		return c;
	}

	/** The column with its openness already worked out. */
	Column column(int x, int z, double openness) {
		// Never past the biome's edge.
		if (!cell(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(z))) {
			return Column.ROCK;
		}
		// The wall wiggles inward only, so it never pinches a pocket off outside a cave: wide bays and small crags.
		double e = openness - 0.06 * (1.0 + this.noises.wall.sample(x / 14.0, z / 14.0))
				- 0.025 * (1.0 + this.noises.crags.sample(x / 5.0, z / 5.0));
		if (e < WALL) {
			return Column.ROCK;
		}
		int ground = this.baseY + (int) Math.round(3.0 * this.noises.dunes.sample(x / 40.0, z / 40.0)
				+ 0.8 * this.noises.ripples.sample(x / 9.0, z / 9.0));
		// How far up the slopes: 0 at their foot, 1 at the wall.
		double s = MathHelper.clamp((SLOPE_START - e) / (SLOPE_START - WALL), 0.0, 1.0);
		int rise = (int) Math.round(rise(x, z, s));
		Tier tier = rise < LOW_LEDGE_RISE ? Tier.FLOOR : rise < HIGH_LEDGE_RISE ? Tier.LOW_LEDGE : Tier.HIGH_LEDGE;
		int floor = ground + rise;
		// The roof: about HEIGHT up and lumpy, then curving down to meet the slope near the wall.
		double meet = smoothstep(ROOF_MEETS, 1.0, s);
		double roof = ground + HEIGHT + 3.0 * this.noises.height.sample(x / 50.0, z / 50.0)
				+ 1.2 * (1.0 - meet) * this.noises.ripples.sample(z / 7.0, x / 7.0);
		int ceiling = (int) Math.round(roof + (floor + ROOM_AT_WALL - roof) * meet);
		return new Column(tier, floor, Math.max(ceiling, floor + ROOM_AT_WALL), rise, s);
	}

	/** How far the ground climbs at {@code s} across the slopes (see the class comment). */
	double rise(int x, int z, double s) {
		if (s <= 0) {
			return 0;
		}
		// How high this stretch of wall's slopes go: 5 to 15.
		double top = 10.0 + 5.0 * this.noises.plateau.sample(x / 70.0, z / 70.0);
		// A scree curve from a quarter of the way across, steeper towards the wall, with rocky lumps standing out of it
		// in its outer half.
		double raw = top * Math.pow(smoothstep(0.25, 1.0, s), 1.3)
				+ smoothstep(0.5, 1.0, s) * 3.5 * Math.max(0.0, this.noises.crags.sample(x / 9.0, z / 9.0));
		// Terraces of uneven height (3 to 4.5), flat shelves with short risers, where the terrace noise says so.
		double step = 3.75 + 0.75 * this.noises.terraceHeight.sample(x / 50.0, z / 50.0);
		double t = raw / step;
		double terraced = (Math.floor(t) + Math.pow(t - Math.floor(t), 5)) * step;
		double mix = smoothstep(-0.2, 0.4, this.noises.terraces.sample(x / 45.0, z / 45.0));
		return raw + (terraced - raw) * mix;
	}

	static double smoothstep(double from, double to, double v) {
		double t = MathHelper.clamp((v - from) / (to - from), 0.0, 1.0);
		return t * t * (3 - 2 * t);
	}

	/**
	 * Which band of the layered rock (the slopes' insides and the walls' skin) is at height {@code y}: the layers
	 * undulate a few blocks over tens of blocks, so they read as sediment, not a ruler.
	 */
	public int stratum(int x, int y, int z) {
		return y + (int) Math.round(2.5 * this.noises.strata.sample(x / 35.0, z / 35.0) + 0.8 * this.noises.strata.sample(z / 11.0, x / 11.0));
	}

	/** How much of the biome surrounds this column: 0 (none) to 1 (all of it). See the class comment. */
	public double openness(int x, int z) {
		return openness(x, z, false);
	}

	/** Openness counting cells by the mask's own answer ({@code raw}) or by {@link #cell} (which also wants a core). */
	private double openness(int x, int z, boolean raw) {
		int cx = BiomeCoords.fromBlock(x), cz = BiomeCoords.fromBlock(z);
		int r = REACH / 4 + 1;
		double total = 0, inside = 0;
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				double ox = (cx + dx) * 4 + 2 - (x + 0.5), oz = (cz + dz) * 4 + 2 - (z + 0.5);
				double w = 1.0 - Math.sqrt(ox * ox + oz * oz) / REACH;
				if (w <= 0) {
					continue;
				}
				total += w;
				if (raw ? rawCell(cx + dx, cz + dz) : cell(cx + dx, cz + dz)) {
					inside += w;
				}
			}
		}
		return total == 0 ? 0 : inside / total;
	}

	/**
	 * Whether the biome source puts the caves in this cell at every height the mask looks at, before anything else (a
	 * core nearby) is asked: cheap, for a first look over a wide area (the Wayward Spores' search).
	 */
	public boolean isBiomeCell(int bx, int bz) {
		return rawCell(bx, bz);
	}

	/** Whether the biome cell is the caves at every height the mask looks at (the cavern only opens in these). */
	public boolean isCavesCell(int bx, int bz) {
		return cell(bx, bz);
	}

	/**
	 * A cell the cavern can open in: the caves by the mask, within {@link #CORE_REACH} cells of a core (a cell deep in
	 * the biome, {@link #CORE} of its surroundings the caves). So every cave grows out of a core and has a main floor
	 * with room for ruins, and scraps of the biome too thin for one (its ragged edge, narrow arms) stay rock.
	 */
	private boolean cell(int bx, int bz) {
		long key = ((long) bx << 32) | (bz & 0xFFFFFFFFL);
		byte known = this.cells.getOrDefault(key, (byte) -1);
		if (known < 0) {
			known = (byte) (rawCell(bx, bz) && nearCore(bx, bz) ? 1 : 0);
			this.cells.put(key, known);
		}
		return known == 1;
	}

	private boolean nearCore(int bx, int bz) {
		int r = CORE_REACH;
		for (int d = 0; d <= r; d++) {
			// Nearest rings first: most cells near a core find it at once.
			for (int dx = -d; dx <= d; dx++) {
				for (int dz = -d; dz <= d; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) == d && dx * dx + dz * dz <= r * r && core(bx + dx, bz + dz)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private boolean core(int bx, int bz) {
		long key = ((long) bx << 32) | (bz & 0xFFFFFFFFL);
		byte known = this.cores.getOrDefault(key, (byte) -1);
		if (known < 0) {
			known = (byte) (rawCell(bx, bz) && openness(bx * 4 + 2, bz * 4 + 2, true) >= CORE ? 1 : 0);
			this.cores.put(key, known);
		}
		return known == 1;
	}

	private boolean rawCell(int bx, int bz) {
		long key = ((long) bx << 32) | (bz & 0xFFFFFFFFL);
		byte known = this.rawCells.getOrDefault(key, (byte) -1);
		if (known < 0) {
			known = (byte) (this.mask.contains(bx, bz) ? 1 : 0);
			this.rawCells.put(key, known);
		}
		return known == 1;
	}

	// ---- Materials (also noise, so neighbouring chunks agree) ----

	/** Red sand here rather than sand. Big soft patches of each. */
	public boolean isRedSand(int x, int z) {
		return this.noises.sand.sample(x / 12.0, z / 12.0) + 0.25 * this.noises.ripples.sample(x / 3.0, z / 3.0) > 0.05;
	}

	/** Roots grow down through the roof here (rooted dirt in the ceiling, hanging roots under it). */
	public boolean hasRoots(int x, int z) {
		return this.noises.roots.sample(x / 10.0, z / 10.0) > -0.25;
	}

	/** Froglight veins in the floor: none, or which froglight. */
	public enum Vein {
		NONE, OCHRE, PEARLESCENT, VERDANT
	}

	/**
	 * A froglight vein runs through the floor here: thin winding lines (where one noise crosses zero, about 30 blocks
	 * apart) broken into lengths by another, each stretch mostly one colour (ochre most, then pearlescent, verdant).
	 */
	public Vein vein(int x, int z) {
		double line = this.noises.veins.sample(x / 30.0, z / 30.0);
		if (Math.abs(line) > VEIN_WIDTH || this.noises.veinBreaks.sample(x / 22.0, z / 22.0) < -0.25) {
			return Vein.NONE;
		}
		double colour = this.noises.veinColours.sample(x / 60.0, z / 60.0);
		return colour < 0.2 ? Vein.OCHRE : colour < 0.55 ? Vein.PEARLESCENT : Vein.VERDANT;
	}

	/** How close to the line a column must be to be in a vein (in noise; about a block or two wide). */
	static final double VEIN_WIDTH = 0.05;

	/** The noise samplers for one seed, made once and shared (they're read-only once made). */
	private record Noises(SimplexNoiseSampler wall, SimplexNoiseSampler dunes, SimplexNoiseSampler ripples,
			SimplexNoiseSampler height, SimplexNoiseSampler sand, SimplexNoiseSampler roots,
			SimplexNoiseSampler veins, SimplexNoiseSampler veinBreaks, SimplexNoiseSampler veinColours,
			SimplexNoiseSampler crags, SimplexNoiseSampler plateau, SimplexNoiseSampler terraces,
			SimplexNoiseSampler terraceHeight, SimplexNoiseSampler strata) {
		private static final Map<Long, Noises> BY_SEED = new ConcurrentHashMap<>();

		static Noises of(long seed) {
			return BY_SEED.computeIfAbsent(seed, s -> {
				CheckedRandom random = new CheckedRandom(s ^ 0x44727943617665L);
				// The first nine in their old order, so the dunes, sand and veins of a world stay where they were.
				return new Noises(new SimplexNoiseSampler(random), new SimplexNoiseSampler(random), new SimplexNoiseSampler(random),
						new SimplexNoiseSampler(random), new SimplexNoiseSampler(random), new SimplexNoiseSampler(random),
						new SimplexNoiseSampler(random), new SimplexNoiseSampler(random), new SimplexNoiseSampler(random),
						new SimplexNoiseSampler(random), new SimplexNoiseSampler(random), new SimplexNoiseSampler(random),
						new SimplexNoiseSampler(random), new SimplexNoiseSampler(random));
			});
		}
	}
}
