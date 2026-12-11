package com.frostbound.wetcaves.gen;

import com.frostbound.altar.AltarSite;
import com.frostbound.altar.AncientAltar;
import com.frostbound.livingtrees.LivingTreeShape;
import com.frostbound.livingtrees.LivingTrees;
import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.monolith.MonolithShape;
import com.frostbound.wetcaves.monolith.Monoliths;
import com.frostbound.wetcaves.monolith.PiglinCommanderEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One landmark of a Wet Forested Cave: a living tree, a monolith or the altar, worked out from its seed (the same
 * blocks in every chunk it spans) and placed clipped to the chunk being generated.
 */
public class WetCavePiece extends StructurePiece {
	private final WetCavernShape.Kind kind;
	/** The floor's top block under the landmark's middle. */
	private final BlockPos floor;
	private final long seed;
	private final Direction facing;
	/** Monoliths: floor to roof over the middle. */
	private final int height;

	private WetCavePiece(WetCavernShape.Kind kind, BlockPos floor, long seed, Direction facing, int height) {
		super(WetCaveGen.PIECE, 0, box(kind, floor, seed, facing, height));
		this.kind = kind;
		this.floor = floor.toImmutable();
		this.seed = seed;
		this.facing = facing;
		this.height = height;
		this.setOrientation(null);
	}

	public WetCavePiece(StructureContext context, NbtCompound nbt) {
		super(WetCaveGen.PIECE, nbt);
		this.kind = WetCavernShape.Kind.values()[Math.floorMod(nbt.getInt("Kind"), WetCavernShape.Kind.values().length)];
		this.floor = NbtHelper.toBlockPos(nbt, "Floor").orElse(BlockPos.ORIGIN);
		this.seed = nbt.getLong("Seed");
		this.facing = Direction.fromHorizontal(nbt.getInt("Facing"));
		this.height = nbt.getInt("Height");
	}

	public static WetCavePiece of(WetCavernShape.Cave cave, WetCavernShape.Landmark landmark) {
		WetCavernShape.Column column = WetCavernShape.column(cave, landmark.x(), landmark.z());
		return new WetCavePiece(landmark.kind(), new BlockPos(landmark.x(), column.floor(), landmark.z()), landmark.seed(),
				landmark.facing(), column.room());
	}

	@Override
	protected void writeNbt(StructureContext context, NbtCompound nbt) {
		nbt.putInt("Kind", this.kind.ordinal());
		nbt.put("Floor", NbtHelper.fromBlockPos(this.floor));
		nbt.putLong("Seed", this.seed);
		nbt.putInt("Facing", this.facing.getHorizontal());
		nbt.putInt("Height", this.height);
	}

	public WetCavernShape.Kind kind() {
		return this.kind;
	}

	public BlockPos floor() {
		return this.floor;
	}

	private static BlockBox box(WetCavernShape.Kind kind, BlockPos floor, long seed, Direction facing, int height) {
		return switch (kind) {
			case TREE -> {
				BlockBox b = tree(seed).bounds;
				BlockPos o = floor.up();
				yield new BlockBox(o.getX() + b.getMinX(), o.getY() + b.getMinY(), o.getZ() + b.getMinZ(),
						o.getX() + b.getMaxX(), o.getY() + b.getMaxY(), o.getZ() + b.getMaxZ());
			}
			case MONOLITH -> {
				int r = MonolithShape.WALL + 3;
				yield new BlockBox(floor.getX() - r, floor.getY() - MonolithShape.FOUNDATION, floor.getZ() - r,
						floor.getX() + r, floor.getY() + Math.max(height, 12) + MonolithShape.INTO_ROOF, floor.getZ() + r);
			}
			case ALTAR -> {
				int r = AltarSite.RADIUS + 3;
				yield new BlockBox(floor.getX() - r, floor.getY() - 4, floor.getZ() - r, floor.getX() + r, floor.getY() + AltarSite.HEADROOM + 2,
						floor.getZ() + r);
			}
		};
	}

	@Override
	public void generate(StructureWorldAccess world, StructureAccessor structureAccessor, ChunkGenerator chunkGenerator, Random random,
			BlockBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
		switch (this.kind) {
			case TREE -> LivingTrees.place(world, this.floor.up(), tree(this.seed), chunkBox);
			case ALTAR -> AncientAltar.place(world, this.floor, AltarSite.generate(this.seed, this.facing), chunkBox);
			case MONOLITH -> placeMonolith(world, this.floor, monolith(this.seed, this.facing, this.height), chunkBox, random);
		}
	}

	/** Builds a monolith with its middle at {@code floor} (the floor's top block), only within {@code clip}; its commanders too. */
	public static void placeMonolith(ServerWorldAccess world, BlockPos floor, MonolithShape shape, BlockBox clip, Random random) {
		BlockPos.Mutable at = new BlockPos.Mutable();
		shape.forEach((rel, state) -> {
			at.set(floor.getX() + rel.getX(), floor.getY() + rel.getY(), floor.getZ() + rel.getZ());
			if (clip.contains(at)) {
				world.setBlockState(at, state, Block.NOTIFY_LISTENERS);
			}
		});
		BlockPos chest = floor.add(shape.chest);
		if (clip.contains(chest) && world.getBlockEntity(chest) instanceof ChestBlockEntity box) {
			box.setLootTable(Monoliths.CHEST_LOOT, random.nextLong());
		}
		int commanders = 1 + (int) Math.floorMod(shape.seed >> 7, 2L);
		for (int i = 0; i < commanders; i++) {
			BlockPos spot = floor.add(shape.guardSpots().get(i));
			if (!clip.contains(spot)) {
				continue;
			}
			PiglinCommanderEntity commander = WetCaves.PIGLIN_COMMANDER.create(world.toServerWorld());
			if (commander == null) {
				continue;
			}
			commander.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, shape.facing.asRotation(), 0);
			commander.initialize(world, world.getLocalDifficulty(spot), SpawnReason.STRUCTURE, null);
			commander.setPersistent();
			commander.setHome(floor.up(), MonolithShape.WALL - 2);
			world.spawnEntity(commander);
		}
	}

	// Shapes are costly to work out (a tree is thousands of blocks), and every chunk a landmark spans asks for it.
	private static final Map<Long, LivingTreeShape> TREES = Collections.synchronizedMap(lru(24));
	private static final Map<Long, MonolithShape> MONOLITHS = Collections.synchronizedMap(lru(12));

	private static <V> Map<Long, V> lru(int size) {
		return new LinkedHashMap<>(size, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<Long, V> eldest) {
				return this.size() > size;
			}
		};
	}

	public static LivingTreeShape tree(long seed) {
		LivingTreeShape shape = TREES.get(seed);
		if (shape == null) {
			shape = LivingTreeShape.generate(seed);
			TREES.put(seed, shape);
		}
		return shape;
	}

	public static MonolithShape monolith(long seed, Direction facing, int height) {
		long key = seed * 31 + facing.ordinal() * 1000L + height;
		MonolithShape shape = MONOLITHS.get(key);
		if (shape == null) {
			shape = MonolithShape.generate(seed, facing, height);
			MONOLITHS.put(key, shape);
		}
		return shape;
	}
}
