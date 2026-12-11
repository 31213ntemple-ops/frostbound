package com.frostbound.alpha.den;

import com.frostbound.Frostbound;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.PersistentState;

/**
 * The wolf dens of one world whose Alpha has been killed, by the chunk the den's middle is in (no two dens share
 * one). Saved data. The Bone Compass skips these and crumbles when its own
 * den joins them.
 */
public final class ClearedDens extends PersistentState {
	private static final PersistentState.Type<ClearedDens> TYPE = new PersistentState.Type<>(ClearedDens::new, ClearedDens::read, null);

	private final LongSet chunks = new LongOpenHashSet();

	public static ClearedDens get(ServerWorld world) {
		return world.getPersistentStateManager().getOrCreate(TYPE, Frostbound.MOD_ID + "_cleared_dens");
	}

	public boolean isCleared(ChunkPos den) {
		return this.chunks.contains(den.toLong());
	}

	public boolean isCleared(BlockPos den) {
		return isCleared(new ChunkPos(den));
	}

	/** The den whose middle is {@code den} has lost its Alpha. */
	public void clear(BlockPos den) {
		if (this.chunks.add(new ChunkPos(den).toLong())) {
			this.markDirty();
		}
	}

	/** For tests: forget a den was ever cleared. */
	public void forget(BlockPos den) {
		if (this.chunks.remove(new ChunkPos(den).toLong())) {
			this.markDirty();
		}
	}

	private static ClearedDens read(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		ClearedDens dens = new ClearedDens();
		for (long chunk : nbt.getLongArray("Chunks")) {
			dens.chunks.add(chunk);
		}
		return dens;
	}

	@Override
	public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		nbt.putLongArray("Chunks", this.chunks.toLongArray());
		return nbt;
	}
}
