package com.frostbound.locators;

import com.frostbound.Frostbound;
import com.frostbound.drycaves.CavernShape;
import com.frostbound.drycaves.DryCaves;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Where the Dry Forested Caves are, for the Wayward Spores: the world split into {@link #TILE}-block tiles, each
 * looked over once (on a background thread) and remembered for as long as the server runs.
 *
 * <p>A tile is looked over on a {@link #GRID}-block grid. A grid point whose biome cell the biome source makes the
 * caves at every height ({@link CavernShape#isBiomeCell}, cheap) is then checked against the cavern itself: if a column
 * within half a grid step of it is open ({@link CavernShape#column}), the point is a cave point. Every cave opens round a
 * core at least about 50 blocks across, so a 32-block grid never steps over one, and scraps of the biome too thin for a
 * cave (which stay rock) never count. The same {@link CavernShape} the carving uses, so the spores agree with the world.
 *
 * <p>Range is a square ({@code sporeRange} each way along x and z), and only x and z count: standing over a cave is like
 * standing in it.
 */
public final class DryCaveFinder {
	public static final int TILE = 512;
	public static final int GRID = 32;

	/** Looks a tile over: the cave points in it (x, floor, z). Runs on the finder's thread. */
	@FunctionalInterface
	public interface CaveSource {
		List<BlockPos> scanTile(int tileX, int tileZ);
	}

	/** What a lookup found: the nearest cave point in range (or none), its distance, and whether every tile it needed was known. */
	public record Lookup(@Nullable BlockPos nearest, double distance, boolean complete) {
		public static final Lookup NONE = new Lookup(null, Double.POSITIVE_INFINITY, true);

		public boolean found() {
			return this.nearest != null;
		}
	}

	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frostbound cave finder");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final Map<ServerWorld, DryCaveFinder> BY_WORLD = new WeakHashMap<>();
	/** No caves in this world (no Dry Forested Caves in its biome source, or the biome is off). */
	private static final DryCaveFinder NOWHERE = new DryCaveFinder((tx, tz) -> List.of());

	private final CaveSource source;
	private final Map<Long, List<BlockPos>> tiles = new ConcurrentHashMap<>();
	private final Map<Long, Boolean> queued = new ConcurrentHashMap<>();

	public DryCaveFinder(CaveSource source) {
		this.source = source;
	}

	/** The finder for a world (made on first use, on the server thread). */
	public static synchronized DryCaveFinder of(ServerWorld world) {
		return BY_WORLD.computeIfAbsent(world, DryCaveFinder::create);
	}

	/** For tests: use this finder for the world from now on (null: back to the world's own). */
	public static synchronized void install(ServerWorld world, @Nullable DryCaveFinder finder) {
		if (finder == null) {
			BY_WORLD.remove(world);
		} else {
			BY_WORLD.put(world, finder);
		}
	}

	private static DryCaveFinder create(ServerWorld world) {
		BiomeSource biomes = world.getChunkManager().getChunkGenerator().getBiomeSource();
		if (!DryCaves.generates() || biomes.getBiomes().stream().noneMatch(b -> b.matchesKey(DryCaves.BIOME))) {
			return NOWHERE;
		}
		MultiNoiseUtil.MultiNoiseSampler sampler = world.getChunkManager().getNoiseConfig().getMultiNoiseSampler();
		// The shape is reused per thread (CavernShape.of), and the finder only ever runs on its own.
		return new DryCaveFinder((tx, tz) -> scan(CavernShape.of(biomes, sampler), tx, tz));
	}

	public static int range() {
		return Locators.options().sporeRange;
	}

	// ---- Looking a tile over ----

	/** The cave points in a tile (see the class comment). */
	public static List<BlockPos> scan(CavernShape shape, int tileX, int tileZ) {
		List<BlockPos> points = new ArrayList<>();
		int n = TILE / GRID;
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < n; j++) {
				int x = tileX * TILE + i * GRID + GRID / 2;
				int z = tileZ * TILE + j * GRID + GRID / 2;
				if (!shape.isBiomeCell(x >> 2, z >> 2)) {
					continue;
				}
				BlockPos open = openNear(shape, x, z);
				if (open != null) {
					points.add(open);
				}
			}
		}
		return points;
	}

	/** An open column within half a grid step of (x, z), nearest first: the point itself, then rings of 8 blocks. */
	@Nullable
	private static BlockPos openNear(CavernShape shape, int x, int z) {
		CavernShape.Column here = shape.column(x, z);
		if (here.isOpen()) {
			return new BlockPos(x, here.floor() + 1, z);
		}
		for (int d = 8; d <= GRID / 2; d += 8) {
			for (int dx = -d; dx <= d; dx += 8) {
				for (int dz = -d; dz <= d; dz += 8) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != d) {
						continue;
					}
					CavernShape.Column c = shape.column(x + dx, z + dz);
					if (c.isOpen()) {
						return new BlockPos(x + dx, c.floor() + 1, z + dz);
					}
				}
			}
		}
		return null;
	}

	// ---- Lookups ----

	/**
	 * The nearest cave point to (x, z) out of what's known, right away (server thread). Tiles it would need that
	 * haven't been looked over yet are queued, and the lookup says it isn't {@link Lookup#complete} (ask again later).
	 */
	public Lookup lookup(int x, int z) {
		return nearest(x, z, false);
	}

	/** The nearest cave point to (x, z), once every tile it needs has been looked over (completes on the finder's thread). */
	public CompletableFuture<Lookup> find(int x, int z) {
		return CompletableFuture.supplyAsync(() -> nearest(x, z, true), EXECUTOR);
	}

	/** {@link #find} without the thread, for tests. */
	public Lookup findNow(int x, int z) {
		return nearest(x, z, true);
	}

	private Lookup nearest(int x, int z, boolean scanNow) {
		int range = range();
		BlockPos best = null;
		double bestSq = Double.POSITIVE_INFINITY;
		boolean complete = true;
		for (long key : tilesAround(x, z, range)) {
			int tx = (int) (key >> 32), tz = (int) key;
			// Nothing in this tile can beat what's been found.
			if (tileDistanceSq(tx, tz, x, z) > bestSq) {
				break;
			}
			List<BlockPos> points = this.tiles.get(key);
			if (points == null) {
				if (scanNow) {
					points = scanTile(tx, tz);
				} else {
					complete = false;
					queue(tx, tz);
					continue;
				}
			}
			for (BlockPos p : points) {
				int dx = p.getX() - x, dz = p.getZ() - z;
				if (Math.abs(dx) > range || Math.abs(dz) > range) {
					continue;
				}
				double sq = (double) dx * dx + (double) dz * dz;
				if (sq < bestSq) {
					bestSq = sq;
					best = p;
				}
			}
		}
		return best == null ? new Lookup(null, Double.POSITIVE_INFINITY, complete) : new Lookup(best, Math.sqrt(bestSq), complete);
	}

	/** Tiles touching the range square round (x, z), nearest first. */
	private static List<Long> tilesAround(int x, int z, int range) {
		int minX = Math.floorDiv(x - range, TILE), maxX = Math.floorDiv(x + range, TILE);
		int minZ = Math.floorDiv(z - range, TILE), maxZ = Math.floorDiv(z + range, TILE);
		List<Long> keys = new ArrayList<>((maxX - minX + 1) * (maxZ - minZ + 1));
		for (int tx = minX; tx <= maxX; tx++) {
			for (int tz = minZ; tz <= maxZ; tz++) {
				keys.add(key(tx, tz));
			}
		}
		keys.sort(Comparator.comparingDouble(k -> tileDistanceSq((int) (k >> 32), (int) (long) k, x, z)));
		return keys;
	}

	/** Squared distance from (x, z) to the nearest point of a tile (0 inside it). */
	private static double tileDistanceSq(int tx, int tz, int x, int z) {
		double dx = Math.max(0, Math.max(tx * TILE - x, x - (tx * TILE + TILE - 1)));
		double dz = Math.max(0, Math.max(tz * TILE - z, z - (tz * TILE + TILE - 1)));
		return dx * dx + dz * dz;
	}

	private static long key(int tx, int tz) {
		return ((long) tx << 32) | (tz & 0xFFFFFFFFL);
	}

	private void queue(int tx, int tz) {
		long key = key(tx, tz);
		if (this.queued.putIfAbsent(key, Boolean.TRUE) == null) {
			EXECUTOR.execute(() -> scanTile(tx, tz));
		}
	}

	private List<BlockPos> scanTile(int tx, int tz) {
		long key = key(tx, tz);
		List<BlockPos> known = this.tiles.get(key);
		if (known != null) {
			return known;
		}
		List<BlockPos> points;
		try {
			points = List.copyOf(this.source.scanTile(tx, tz));
		} catch (RuntimeException e) {
			Frostbound.LOGGER.warn("Wayward Spores: could not look over tile {}, {}", tx, tz, e);
			points = List.of();
		}
		this.tiles.put(key, points);
		return points;
	}
}
