package com.frostbound.locators;

import com.frostbound.alpha.den.ClearedDens;
import com.frostbound.alpha.den.WolfDenPiece;
import com.frostbound.alpha.den.WolfDens;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.chunk.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.structure.Structure;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The Bone Compass's search for the nearest wolf den whose Alpha still lives. Dens are placed in rings round spawn
 * ({@code alpha.den.DenRingsPlacement}), so the world has a known list of them: the search goes down it nearest first
 * (out to {@code compassRange} blocks), skipping cleared dens ({@link ClearedDens}), and takes the first that's really
 * there. Each den it looks at has its structure worked out (its chunk to structure starts, as /locate does) to find
 * where its middle ended up (a den moves up to 96 blocks to find level ground). Spread over server ticks
 * ({@code compassSearchMillisPerTick} a tick) so it never stalls the server.
 */
public final class DenSearch {
	/** A world's dens: where each may start, where its middle is (null for none there), and whether it's cleared. */
	public interface DenList {
		List<ChunkPos> starts();

		@Nullable
		BlockPos center(ChunkPos start);

		boolean isCleared(BlockPos center);
	}

	/** Searches running or finished, by the player they're for (one at a time each). */
	private static final Map<UUID, DenSearch> SEARCHES = new LinkedHashMap<>();

	private final DenList dens;
	private final BlockPos from;
	private final double range;
	@Nullable
	private List<ChunkPos> queue;
	private int next;
	@Nullable
	private BlockPos found;
	private boolean done;
	@Nullable
	private RegistryKey<World> dimension;
	/** Server tick it finished on, so a search that found nothing is tried again later. */
	private long finishedAt;

	public DenSearch(DenList dens, BlockPos from, double range) {
		this.dens = dens;
		this.from = from;
		this.range = range;
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(DenSearch::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SEARCHES.clear());
	}

	/**
	 * The search for this player: started from where they stand if there's none (or the last found nothing long enough
	 * ago). Empty while it runs; then the den found, or {@link Optional#empty()} inside for none in reach.
	 */
	public static Optional<Optional<BlockPos>> poll(ServerWorld world, UUID player, BlockPos from) {
		DenSearch search = SEARCHES.get(player);
		long now = world.getServer().getTicks();
		if (search != null && (search.dimension != world.getRegistryKey()
				|| search.done && search.found == null && now - search.finishedAt > Locators.options().compassRetryTicks)) {
			search = null;
		}
		if (search == null) {
			DenList dens = dens(world);
			search = new DenSearch(dens, from, Locators.options().compassRange);
			search.dimension = world.getRegistryKey();
			if (dens == null) {
				search.done = true;
				search.finishedAt = now;
			}
			SEARCHES.put(player, search);
		}
		if (!search.done) {
			return Optional.empty();
		}
		return Optional.of(Optional.ofNullable(search.found));
	}

	/** Forget this player's search (their compass took the result). */
	public static void forget(UUID player) {
		SEARCHES.remove(player);
	}

	private static void tick(MinecraftServer server) {
		if (SEARCHES.isEmpty()) {
			return;
		}
		long deadline = System.nanoTime() + (long) (Locators.options().compassSearchMillisPerTick * 1_000_000);
		long now = server.getTicks();
		for (DenSearch search : List.copyOf(SEARCHES.values())) {
			if (!search.done && !search.step(deadline)) {
				return; // out of time this tick
			}
			if (search.done && search.finishedAt == 0) {
				search.finishedAt = now;
			}
		}
	}

	/** Searches until the deadline (System.nanoTime) or the end; true if it ended. */
	public boolean step(long deadline) {
		if (this.queue == null) {
			List<ChunkPos> starts = new ArrayList<>();
			for (ChunkPos start : this.dens.starts()) {
				if (distance(start) <= this.range) {
					starts.add(start);
				}
			}
			starts.sort(Comparator.comparingDouble(this::distance));
			this.queue = starts;
		}
		while (!this.done) {
			if (this.next >= this.queue.size()) {
				this.done = true;
				break;
			}
			BlockPos center = this.dens.center(this.queue.get(this.next++));
			if (center != null && !this.dens.isCleared(center)) {
				this.found = new BlockPos(center.getX(), 0, center.getZ());
				this.done = true;
				break;
			}
			if (System.nanoTime() > deadline) {
				return false;
			}
		}
		return true;
	}

	private double distance(ChunkPos start) {
		return Math.hypot(start.getCenterX() - this.from.getX(), start.getCenterZ() - this.from.getZ());
	}

	/** Runs the whole search now, for tests. */
	@Nullable
	public BlockPos runNow() {
		step(Long.MAX_VALUE);
		return this.found;
	}

	public boolean isDone() {
		return this.done;
	}

	/** The den found (its middle, at y 0: only x and z matter), or null. */
	@Nullable
	public BlockPos result() {
		return this.found;
	}

	/** A world's real dens, or null if it has none (no den structure, or not placed in rings). */
	@Nullable
	static DenList dens(ServerWorld world) {
		Optional<RegistryEntry.Reference<Structure>> den = world.getRegistryManager().get(RegistryKeys.STRUCTURE).getEntry(WolfDens.WOLF_DEN);
		if (den.isEmpty()) {
			return null;
		}
		StructurePlacementCalculator calculator = world.getChunkManager().getStructurePlacementCalculator();
		ConcentricRingsStructurePlacement rings = null;
		for (StructurePlacement p : calculator.getPlacements(den.get())) {
			if (p instanceof ConcentricRingsStructurePlacement concentric) {
				rings = concentric;
				break;
			}
		}
		List<ChunkPos> starts = rings == null ? null : calculator.getPlacementPositions(rings);
		if (starts == null) {
			return null;
		}
		Structure structure = den.get().value();
		ClearedDens cleared = ClearedDens.get(world);
		return new DenList() {
			@Override
			public List<ChunkPos> starts() {
				return starts;
			}

			@Override
			public BlockPos center(ChunkPos start) {
				Chunk chunk = world.getChunk(start.x, start.z, ChunkStatus.STRUCTURE_STARTS);
				StructureStart found = world.getStructureAccessor().getStructureStart(ChunkSectionPos.from(chunk), structure, chunk);
				if (found == null || !found.hasChildren()) {
					return null;
				}
				for (StructurePiece piece : found.getChildren()) {
					if (piece instanceof WolfDenPiece denPiece) {
						return denPiece.center();
					}
				}
				return found.getBoundingBox().getCenter();
			}

			@Override
			public boolean isCleared(BlockPos center) {
				return cleared.isCleared(center);
			}
		};
	}
}
