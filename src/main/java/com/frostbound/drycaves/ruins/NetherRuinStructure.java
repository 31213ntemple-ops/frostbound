package com.frostbound.drycaves.ruins;

import com.frostbound.drycaves.CavernShape;
import com.frostbound.drycaves.DryCaves;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.Optional;

/**
 * The ruins' structure type ({@code frostbound:nether_ruin}): one {@link NetherRuinPiece} in the middle of the
 * chunk, standing on the Dry Forested Caves' floor: the main floor, or a broad enough stretch of ledge (in a small
 * cave that's often all there is).
 *
 * <p><b>Where:</b> every chunk is a candidate (the structure set's spacing is 1). A chunk that can hold a ruin
 * ({@link #spot}: one level of floor at least {@link #CLEARANCE} blocks out every way, roof high enough for a bridge)
 * gets one if no other chunk within {@link #APART} chunks that can hold one scores higher ({@link #score}, from the
 * seed). The best chunk in a cave always wins, so every cave gets one, and every ruin brings a second
 * ({@link #partner}) 26–50 blocks away on the same cave's floor: at least two in every cave (the tests measure it).
 * Big caves get a pair every {@code APART + 1} chunks or so.
 */
public class NetherRuinStructure extends Structure {
	public static final MapCodec<NetherRuinStructure> CODEC = createCodec(NetherRuinStructure::new);
	private static final int CLEARANCE = 7, PARTNER_CLEARANCE = 5;
	private static final int MIN_ROOM = 12;
	/** Chunks round a ruin where no other ruin can be. */
	public static final int APART = 3;

	public NetherRuinStructure(Config config) {
		super(config);
	}

	@Override
	protected Optional<StructurePosition> getStructurePosition(Context context) {
		if (!DryCaves.generates()) {
			return Optional.empty();
		}
		CavernShape shape = CavernShape.of(context.biomeSource(), context.noiseConfig().getMultiNoiseSampler());
		Optional<BlockPos> spot = spot(shape, context.chunkPos());
		if (spot.isEmpty() || !beatsNeighbours(shape, context.seed(), context.chunkPos())) {
			return Optional.empty();
		}
		BlockPos center = spot.get();
		Optional<BlockPos> partner = partner(shape, context.seed(), center);
		NetherRuinLayout.Variant[] variants = NetherRuinLayout.Variant.values();
		int first = context.random().nextInt(variants.length);
		// A partner squeezed in close (a small cave): no long bridge beside it.
		if (first == NetherRuinLayout.Variant.BRIDGE.ordinal() && partner.isPresent() && partner.get().getSquaredDistance(center) < 26 * 26) {
			first = NetherRuinLayout.Variant.ROOM.ordinal();
		}
		// The partner is a compact one (a room or the spawner platform, not the long bridge), not the same as the first.
		int firstKind = first;
		int second = firstKind == NetherRuinLayout.Variant.ROOM.ordinal() ? NetherRuinLayout.Variant.SPAWNER.ordinal()
				: firstKind == NetherRuinLayout.Variant.SPAWNER.ordinal() ? NetherRuinLayout.Variant.ROOM.ordinal()
				: context.random().nextBoolean() ? NetherRuinLayout.Variant.ROOM.ordinal() : NetherRuinLayout.Variant.SPAWNER.ordinal();
		BlockRotation rotation = BlockRotation.random(context.random()), rotation2 = BlockRotation.random(context.random());
		long seed = context.random().nextLong(), seed2 = context.random().nextLong();
		return Optional.of(new StructurePosition(center, collector -> {
			collector.addPiece(new NetherRuinPiece(center, variants[firstKind], rotation, seed));
			partner.ifPresent(p -> collector.addPiece(new NetherRuinPiece(p, variants[second], rotation2, seed2)));
		}));
	}

	/** Whether a ruin goes in this chunk: it can hold one and no chunk within {@link #APART} that can scores higher. */
	public static boolean isRuinChunk(CavernShape shape, long seed, ChunkPos chunk) {
		return spot(shape, chunk).isPresent() && beatsNeighbours(shape, seed, chunk);
	}

	private static boolean beatsNeighbours(CavernShape shape, long seed, ChunkPos chunk) {
		long mine = score(seed, chunk.x, chunk.z);
		for (int dx = -APART; dx <= APART; dx++) {
			for (int dz = -APART; dz <= APART; dz++) {
				if ((dx != 0 || dz != 0) && score(seed, chunk.x + dx, chunk.z + dz) > mine
						&& spot(shape, new ChunkPos(chunk.x + dx, chunk.z + dz)).isPresent()) {
					return false;
				}
			}
		}
		return true;
	}

	/** A chunk's draw for a ruin: a hash of the seed and the chunk (no two chunks the same, near enough). */
	static long score(long seed, int chunkX, int chunkZ) {
		long h = seed ^ (chunkX * 0x9E3779B97F4A7C15L) ^ (chunkZ * 0xC2B2AE3D27D4EB4FL);
		h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		return h ^ (h >>> 33) ^ ((long) chunkX << 20) ^ chunkZ;
	}

	/**
	 * The second ruin of a pair: the first spot found on rings 20–50 blocks round the first ruin (starting at an angle
	 * from the seed), on a smaller stretch of flat floor than the first needs ({@link #PARTNER_CLEARANCE}: the partner
	 * is a compact kind); in a small cave without one, any open floor with room 14–50 blocks away.
	 */
	public static Optional<BlockPos> partner(CavernShape shape, long seed, BlockPos first) {
		double start = (score(seed ^ 0x5EC0DL, first.getX(), first.getZ()) & 0xFFFF) / 65536.0 * Math.PI * 2;
		// Flat floor first; in a small cave with none left, any open floor with room (foundations even it out).
		for (boolean flat : new boolean[] {true, false}) {
			for (int distance = flat ? 20 : 14; distance <= 50; distance += flat ? 5 : 3) {
				for (int k = 0; k < 16; k++) {
					double a = start + k * Math.PI / 8;
					int x = first.getX() + (int) Math.round(Math.cos(a) * distance), z = first.getZ() + (int) Math.round(Math.sin(a) * distance);
					Optional<BlockPos> p = flat ? spotAt(shape, x, z, PARTNER_CLEARANCE) : roughSpotAt(shape, x, z);
					if (p.isPresent()) {
						return p;
					}
				}
			}
		}
		return Optional.empty();
	}

	/**
	 * Each chunk's {@link #spot}, per thread and shape: a chunk's check looks at the chunks round it, and their checks
	 * at it, so each is worked out once.
	 */
	private static final ThreadLocal<SpotCache> SPOTS = ThreadLocal.withInitial(SpotCache::new);

	private static final class SpotCache {
		CavernShape shape;
		final Long2ObjectOpenHashMap<Optional<BlockPos>> spots = new Long2ObjectOpenHashMap<>();
	}

	/** Where a ruin would stand in this chunk (its floor's centre, one above the sand), if anywhere: the middle, or a step off it. */
	public static Optional<BlockPos> spot(CavernShape shape, ChunkPos chunk) {
		SpotCache cache = SPOTS.get();
		if (cache.shape != shape || cache.spots.size() > 8192) {
			cache.shape = shape;
			cache.spots.clear();
		}
		long key = chunk.toLong();
		Optional<BlockPos> known = cache.spots.get(key);
		if (known == null) {
			known = findSpot(shape, chunk);
			cache.spots.put(key, known);
		}
		return known;
	}

	private static Optional<BlockPos> findSpot(CavernShape shape, ChunkPos chunk) {
		int[][] tries = {{0, 0}, {5, 0}, {-5, 0}, {0, 5}, {0, -5}};
		for (int[] t : tries) {
			Optional<BlockPos> p = spotAt(shape, chunk.getCenterX() + t[0], chunk.getCenterZ() + t[1]);
			if (p.isPresent()) {
				return p;
			}
		}
		return Optional.empty();
	}

	/** Open floor with room at column x, z and open all round it (not against a wall), level or not. */
	private static Optional<BlockPos> roughSpotAt(CavernShape shape, int x, int z) {
		CavernShape.Column middle = shape.column(x, z);
		if (!middle.isOpen() || middle.room() < MIN_ROOM) {
			return Optional.empty();
		}
		int d = 3;
		for (int[] o : new int[][] {{d, 0}, {-d, 0}, {0, d}, {0, -d}}) {
			if (!shape.column(x + o[0], z + o[1]).isOpen()) {
				return Optional.empty();
			}
		}
		return Optional.of(new BlockPos(x, middle.floor() + 1, z));
	}

	/** A ruin's spot at column x, z, if the floor there is flat and roomy enough. */
	public static Optional<BlockPos> spotAt(CavernShape shape, int x, int z) {
		return spotAt(shape, x, z, CLEARANCE);
	}

	private static Optional<BlockPos> spotAt(CavernShape shape, int x, int z, int clearance) {
		CavernShape.Column middle = shape.column(x, z);
		if (!middle.isOpen() || middle.room() < MIN_ROOM) {
			return Optional.empty();
		}
		// Flat all round: the same floor (the main floor, or one ledge) CLEARANCE blocks out every way, diagonals too.
		int d = clearance, h = (int) Math.round(clearance * 0.7);
		int[][] around = {{d, 0}, {-d, 0}, {0, d}, {0, -d}, {h, h}, {-h, h}, {h, -h}, {-h, -h}};
		for (int[] o : around) {
			if (shape.column(x + o[0], z + o[1]).tier() != middle.tier()) {
				return Optional.empty();
			}
		}
		return Optional.of(new BlockPos(x, middle.floor() + 1, z));
	}

	@Override
	public StructureType<?> getType() {
		return DryCaves.RUIN_STRUCTURE;
	}
}
