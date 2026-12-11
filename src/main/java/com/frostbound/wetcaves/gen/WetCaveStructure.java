package com.frostbound.wetcaves.gen;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import java.util.Optional;

/**
 * A Wet Forested Cave's landmarks as one structure, started from the chunk holding the cave's middle (every chunk is
 * asked; only that one says yes): a piece per landmark of its {@link WetCavernShape.Layout}, three living trees, one or
 * two monoliths and the Altar of the Ancients. Each piece places its part a chunk at a time, clipped to the chunk.
 */
public class WetCaveStructure extends Structure {
	public static final MapCodec<WetCaveStructure> CODEC = createCodec(WetCaveStructure::new);

	public WetCaveStructure(Config config) {
		super(config);
	}

	@Override
	protected Optional<StructurePosition> getStructurePosition(Context context) {
		if (!WetCavesBiome.generates()) {
			return Optional.empty();
		}
		WetCavernShape shape = WetCavernShape.of(context.biomeSource(), context.noiseConfig().getMultiNoiseSampler());
		ChunkPos chunk = context.chunkPos();
		WetCavernShape.Cave cave = shape.caveAt(chunk.getCenterX(), chunk.getCenterZ());
		if (cave == null || cave.x() >> 4 != chunk.x || cave.z() >> 4 != chunk.z) {
			return Optional.empty();
		}
		BlockPos middle = new BlockPos(cave.x(), WetCavernShape.column(cave, cave.x(), cave.z()).floor() + 1, cave.z());
		return Optional.of(new StructurePosition(middle, collector -> {
			for (WetCavernShape.Landmark landmark : cave.layout().landmarks()) {
				collector.addPiece(WetCavePiece.of(cave, landmark));
			}
		}));
	}

	@Override
	public StructureType<?> getType() {
		return WetCaveGen.STRUCTURE;
	}
}
