package com.frostbound.wetcaves.gen;

import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.GlowLichenBlock;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.TreeConfiguredFeatures;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * The Wet Forested Caves' wood ({@code frostbound:wet_cave_forest}): dark oak over most of the floor, jungle round the
 * monoliths ({@link WetCavernShape#isJungle}), both sparser than on the surface, with grass, ferns and moss under
 * them. Keeps off the landmarks' ground and grows nothing that wouldn't fit under the roof.
 */
public class WetCaveForestFeature extends Feature<DefaultFeatureConfig> {
	/** Tree tries a chunk: dark oak, and in the jungle normal trees, giants and bushes. */
	public static final int DARK_OAK_TRIES = 3, JUNGLE_TRIES = 3, BUSH_TRIES = 3;
	public static final float GIANT_CHANCE = 0.35f;
	public static final int COVER_TRIES = 40;
	/** The chance a tree gets a shroomlight hung under its crown (and again for a second). */
	public static final float DARK_OAK_LAMPS = 0.7f, JUNGLE_LAMPS = 0.4f;
	/** Glow lichen covers the floor where a patch noise (0–1) rises over this, thicker toward the patch's heart. */
	public static final double LICHEN_PATCH = 0.68;

	public WetCaveForestFeature(Codec<DefaultFeatureConfig> codec) {
		super(codec);
	}

	@Override
	public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
		if (!WetCavesBiome.generates()) {
			return false;
		}
		StructureWorldAccess world = context.getWorld();
		WetCavernShape shape = WetCavernShape.of(context.getGenerator().getBiomeSource(),
				world.toServerWorld().getChunkManager().getNoiseConfig().getMultiNoiseSampler());
		ChunkPos chunk = new ChunkPos(context.getOrigin());
		WetCavernShape.Cave cave = shape.caveAt(chunk.getCenterX(), chunk.getCenterZ());
		if (cave == null) {
			return false;
		}
		return grow(world, context, cave, chunk, context.getRandom()) > 0;
	}

	public static int grow(StructureWorldAccess world, FeatureContext<DefaultFeatureConfig> context, WetCavernShape.Cave cave, ChunkPos chunk,
			Random random) {
		int grown = 0;
		BlockPos.Mutable pos = new BlockPos.Mutable();
		// Ground cover first (trees then grow over it).
		for (int i = 0; i < COVER_TRIES; i++) {
			int x = chunk.getStartX() + random.nextInt(16), z = chunk.getStartZ() + random.nextInt(16);
			WetCavernShape.Column c = WetCavernShape.column(cave, x, z);
			if (!c.open() || WetCavernShape.landmarkAt(cave, x, z) != null) {
				continue;
			}
			pos.set(x, c.floor() + 1, z);
			if (!world.getBlockState(pos).isAir() || !world.getBlockState(pos.down()).isIn(BlockTags.DIRT)) {
				continue;
			}
			boolean jungle = WetCavernShape.isJungle(cave, x, z);
			float r = random.nextFloat();
			if (r < 0.12f && world.getBlockState(pos.up()).isAir()) {
				BlockState tall = (jungle ? Blocks.LARGE_FERN : Blocks.TALL_GRASS).getDefaultState();
				world.setBlockState(pos, tall.with(TallPlantBlock.HALF, DoubleBlockHalf.LOWER), Block.NOTIFY_LISTENERS);
				world.setBlockState(pos.up(), tall.with(TallPlantBlock.HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_LISTENERS);
			} else if (r < 0.5f) {
				world.setBlockState(pos, Blocks.SHORT_GRASS.getDefaultState(), Block.NOTIFY_LISTENERS);
			} else if (r < 0.75f) {
				world.setBlockState(pos, Blocks.FERN.getDefaultState(), Block.NOTIFY_LISTENERS);
			} else if (r < 0.9f) {
				world.setBlockState(pos, Blocks.MOSS_CARPET.getDefaultState(), Block.NOTIFY_LISTENERS);
			} else if (r < 0.95f) {
				world.setBlockState(pos, (jungle ? Blocks.AZALEA : Blocks.BROWN_MUSHROOM).getDefaultState(), Block.NOTIFY_LISTENERS);
			} else if (jungle && r < 0.965f) {
				world.setBlockState(pos, Blocks.MELON.getDefaultState(), Block.NOTIFY_LISTENERS);
			}
		}
		// Glow lichen in soft patches over the floor (a noise, so they're the same however the chunks come): the
		// floor's own light, the cave being far too tall for the roof's to reach it.
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				int x = chunk.getStartX() + dx, z = chunk.getStartZ() + dz;
				double patch = WetCavernFeature.patch(cave.seed() ^ 0x6C1C4E11L, x, z, 9.0);
				if (patch < LICHEN_PATCH || WetCavernFeature.hash(cave.seed() ^ 0x11C4E2L, x, z) > (patch - LICHEN_PATCH) * 2.6) {
					continue;
				}
				WetCavernShape.Column c = WetCavernShape.column(cave, x, z);
				if (!c.open() || WetCavernShape.landmarkAt(cave, x, z) != null) {
					continue;
				}
				pos.set(x, c.floor() + 1, z);
				if (world.getBlockState(pos).isAir() && world.getBlockState(pos.down()).isSideSolidFullSquare(world, pos.down(), Direction.UP)) {
					world.setBlockState(pos, Blocks.GLOW_LICHEN.getDefaultState().with(GlowLichenBlock.getProperty(Direction.DOWN), true),
							Block.NOTIFY_LISTENERS);
				}
			}
		}
		int tries = DARK_OAK_TRIES + JUNGLE_TRIES + BUSH_TRIES;
		for (int i = 0; i < tries; i++) {
			int x = chunk.getStartX() + random.nextInt(16), z = chunk.getStartZ() + random.nextInt(16);
			WetCavernShape.Column c = WetCavernShape.column(cave, x, z);
			if (!c.open() || c.edge() > WetCavernShape.SLOPE_START || nearLandmark(cave, x, z)) {
				continue;
			}
			boolean jungle = WetCavernShape.isJungle(cave, x, z);
			RegistryKey<ConfiguredFeature<?, ?>> tree;
			int needs;
			if (!jungle) {
				if (i >= DARK_OAK_TRIES) {
					continue;
				}
				tree = TreeConfiguredFeatures.DARK_OAK;
				needs = 12;
			} else if (i < DARK_OAK_TRIES) {
				boolean giant = random.nextFloat() < GIANT_CHANCE;
				tree = giant ? TreeConfiguredFeatures.MEGA_JUNGLE_TREE : TreeConfiguredFeatures.JUNGLE_TREE;
				needs = giant ? 36 : 17;
			} else if (i < DARK_OAK_TRIES + JUNGLE_TRIES) {
				tree = TreeConfiguredFeatures.JUNGLE_TREE;
				needs = 17;
			} else {
				tree = TreeConfiguredFeatures.JUNGLE_BUSH;
				needs = 5;
			}
			if (c.room() < needs) {
				continue;
			}
			pos.set(x, c.floor() + 1, z);
			BlockState below = world.getBlockState(pos.down());
			if (!below.isIn(BlockTags.DIRT) && !below.isOf(Blocks.GRASS_BLOCK)) {
				continue;
			}
			BlockState here = world.getBlockState(pos);
			if (!here.isAir() && !here.isReplaceable()) {
				continue;
			}
			if (!here.isAir()) {
				world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
			}
			var entry = world.getRegistryManager().get(RegistryKeys.CONFIGURED_FEATURE).getEntry(tree);
			BlockPos foot = pos.toImmutable();
			if (entry.isPresent() && entry.get().value().generate(world, context.getGenerator(), random, foot)) {
				grown++;
				float lamps = tree == TreeConfiguredFeatures.DARK_OAK ? DARK_OAK_LAMPS : tree == TreeConfiguredFeatures.JUNGLE_BUSH ? 0 : JUNGLE_LAMPS;
				for (int n = 0; n < 2 && random.nextFloat() < lamps; n++) {
					hangLamp(world, chunk, foot, random);
				}
			}
		}
		return grown;
	}

	/**
	 * A shroomlight hung under the crown of a tree just grown at {@code foot}, like a glowing fruit: under a leaf with
	 * open air below it, 3 to 9 blocks up and within 4 sideways, in this chunk only. The floor's light where trees stand.
	 */
	static boolean hangLamp(StructureWorldAccess world, ChunkPos chunk, BlockPos foot, Random random) {
		BlockPos.Mutable at = new BlockPos.Mutable();
		for (int attempt = 0; attempt < 24; attempt++) {
			int x = foot.getX() + random.nextInt(9) - 4, z = foot.getZ() + random.nextInt(9) - 4;
			if (x < chunk.getStartX() || x > chunk.getEndX() || z < chunk.getStartZ() || z > chunk.getEndZ()) {
				continue;
			}
			for (int y = foot.getY() + 10; y >= foot.getY() + 3; y--) {
				at.set(x, y, z);
				if (world.getBlockState(at).isIn(BlockTags.LEAVES)) {
					at.move(Direction.DOWN);
					if (world.getBlockState(at).isAir() && world.getBlockState(at.down()).isAir()) {
						world.setBlockState(at, Blocks.SHROOMLIGHT.getDefaultState(), Block.NOTIFY_LISTENERS);
						return true;
					}
					break;
				}
			}
		}
		return false;
	}

	/** Trees keep a little further off the landmarks than the ground cover does (their crowns spread; a monolith's more). */
	private static boolean nearLandmark(WetCavernShape.Cave cave, int x, int z) {
		for (WetCavernShape.Landmark l : cave.layout().landmarks()) {
			int margin = l.kind() == WetCavernShape.Kind.MONOLITH ? 10 : 5;
			if (Math.hypot(x + 0.5 - l.x(), z + 0.5 - l.z()) < l.clear() + margin) {
				return true;
			}
		}
		return false;
	}
}
