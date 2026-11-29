package com.frostbound.test;

import com.frostbound.Frostbound;
import com.frostbound.compat.TanTemperature;
import com.frostbound.drycaves.CavernMushroomFeature;
import com.frostbound.drycaves.CavernShape;
import com.frostbound.drycaves.CavesBiomeFilter;
import com.frostbound.drycaves.CaveWitherSkeleton;
import com.frostbound.drycaves.DryCavernFeature;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.drycaves.SurfaceMarkerFeature;
import com.frostbound.drycaves.WitherMageEntity;
import com.frostbound.drycaves.ruins.NetherRuinLayout;
import com.frostbound.drycaves.ruins.NetherRuinPiece;
import com.frostbound.mushrooms.GiantMushroomShape;
import com.frostbound.mushrooms.GiantMushrooms;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.resource.Resource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.MultiNoiseBiomeSource;
import net.minecraft.world.biome.source.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.gen.chunk.ChunkGeneratorSettings;
import net.minecraft.world.gen.chunk.NoiseChunkGenerator;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.noise.NoiseConfig;

import java.io.BufferedReader;
import java.util.List;
import java.util.Map;

/**
 * Dry Forested Caves: the biome and where it generates, the cavern's shape and dressing, the surface marker,
 * giant mushrooms on the ledges, the Nether fortress ruins and their loot, Compressed Coal, the wither skeleton
 * variants, the Wither Mage's cast and the blazes' shorter reach.
 *
 * The test world is flat, so the cavern is carved and the ruins built far out in its sky ({@link #FAR}) with a
 * made-up biome mask instead of the real biome.
 */
public class DryCavesTests implements FabricGameTest {
	private static final TagKey<Biome> TAN_HOT = TagKey.of(RegistryKeys.BIOME, Identifier.of("toughasnails", "hot_biomes"));
	/** Where the world-building tests work: far from the test structures, high in the flat world's sky. */
	private static final int FAR = 6000;

	// --- The biome ---

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void biomeIsHotDryAndUnderground(TestContext ctx) {
		RegistryEntry<Biome> entry = biomes(ctx).entryOf(DryCaves.BIOME);
		Biome biome = entry.value();
		check(biome.getTemperature() >= 1.0f, "the caves should be hot (vanilla temperature 1 or more), got " + biome.getTemperature());
		check(!biome.hasPrecipitation(), "no rain or snow in the caves");
		check(entry.isIn(ConventionalBiomeTags.IS_CAVE) && entry.isIn(ConventionalBiomeTags.IS_UNDERGROUND), "tagged c:is_cave and c:is_underground");
		check(entry.isIn(TAN_HOT), "tagged toughasnails:hot_biomes");

		check(biome.getSpawnSettings().getSpawnEntries(SpawnGroup.MONSTER).isEmpty(),
				"nothing hostile spawns in the caves themselves: the wither skeletons are the ruins'");
		var ruin = ctx.getWorld().getRegistryManager().get(RegistryKeys.STRUCTURE).get(Frostbound.id("nether_ruin"));
		check(ruin != null && ruin.getStructureSpawns().containsKey(SpawnGroup.MONSTER), "the ruins have their own spawn list");
		List<EntityType<?>> ruinMonsters = ruin.getStructureSpawns().get(SpawnGroup.MONSTER).spawns().getEntries().stream()
				.<EntityType<?>>map(e -> e.type).toList();
		check(ruinMonsters.equals(List.of(DryCaves.WITHER_MAGE)),
				"round the ruins only Wither Mages spawn (each brings its warband), got " + ruinMonsters);

		for (String id : List.of("dry_cavern", "dry_caves_acacias", "dry_caves_dead_bushes", "dry_caves_giant_mushrooms",
				"dry_caves_ledge_mushrooms", "dry_caves_ledge_acacias", "dry_caves_surface_marker")) {
			PlacedFeature feature = ctx.getWorld().getRegistryManager().get(RegistryKeys.PLACED_FEATURE).get(Frostbound.id(id));
			check(feature != null && biome.getGenerationSettings().isFeatureAllowed(feature), "the caves should have frostbound:" + id);
		}
		check(biome.getGenerationSettings().getFeatures().stream().flatMap(l -> l.stream())
				.noneMatch(f -> f.getKey().map(k -> k.getValue().getPath().contains("diamond")).orElse(false)), "no diamond ore in the caves");
		ctx.complete();
	}

	/** Real Overworld noise (vanilla settings, fixed seed): the caves come up deep down, never at the surface. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void cavesGenerateDeepUnderground(TestContext ctx) {
		var registries = ctx.getWorld().getRegistryManager();
		MultiNoiseBiomeSource source = MultiNoiseBiomeSource.create(registries
				.get(RegistryKeys.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).entryOf(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		check(source.getBiomes().stream().anyMatch(b -> b.matchesKey(DryCaves.BIOME)), "the Overworld's biome list should have the caves");
		NoiseConfig noise = NoiseConfig.create(
				registries.get(RegistryKeys.CHUNK_GENERATOR_SETTINGS).getOrThrow(ChunkGeneratorSettings.OVERWORLD),
				registries.getWrapperOrThrow(RegistryKeys.NOISE_PARAMETERS), 12345L);
		int deep = 0, lush = 0, surface = 0, samples = 0, mismatched = 0;
		List<String> problems = new java.util.ArrayList<>();
		MultiNoiseUtil.MultiNoiseSampler sampler = noise.getMultiNoiseSampler();
		CavernShape shape = CavernShape.create(source, sampler, CavernShape.seedOf(sampler));
		for (int x = -40; x < 40; x++) {
			for (int z = -40; z < 40; z++) {
				int bx = (x * 512) >> 2, bz = (z * 512) >> 2;
				samples++;
				RegistryEntry<Biome> at = source.getBiome(bx, CavernShape.SAMPLE_Y >> 2, bz, sampler);
				if (at.matchesKey(net.minecraft.world.biome.BiomeKeys.LUSH_CAVES)) {
					lush++;
				}
				CavernShape.Column column = shape.cellColumn(bx, bz);
				// Wherever the biome is, from the bottom of the world to the top, the cavern is: the spot is in an
				// open column, between under its floor and over its roof.
				for (int y = -64; y < 160; y += 8) {
					boolean caves = source.getBiome(bx, y >> 2, bz, sampler).matchesKey(DryCaves.BIOME);
					boolean inCavern = column.isOpen() && CavesBiomeFilter.inBand(column, (y >> 2) * 4 + 2);
					if (caves != inCavern && problems.size() < 5) {
						problems.add((caves ? "caves without a cavern at " : "a cavern without the caves at ") + (bx * 4) + " " + y + " " + (bz * 4) + " " + column
								+ " (the filter says " + CavesBiomeFilter.keeps(source, sampler, bx, y >> 2, bz) + ")");
					}
				}
				if (at.matchesKey(DryCaves.BIOME)) {
					deep++;
				}
				if (column.isOpen()) {
					// /locate biome steps 64 blocks up and down: the biome's band is taller than that, so it's never missed.
					if (!CavesBiomeFilter.inBand(column, column.floor() - 4) && problems.size() < 5) {
						problems.add("the biome's band should reach under the floor at " + (bx * 4) + " " + (bz * 4) + ": " + column);
					}
					// It sends you to the cavern floor, in the caves.
					BlockPos spot = CavesBiomeFilter.standingSpot(source, sampler, new BlockPos(bx * 4, 0, bz * 4));
					if ((spot.getY() != column.floor() + 1
							|| !source.getBiome(spot.getX() >> 2, spot.getY() >> 2, spot.getZ() >> 2, sampler).matchesKey(DryCaves.BIOME))
							&& problems.size() < 5) {
						problems.add("/locate would send you to " + spot + ", the floor is at " + column.floor());
					}
					// And the cavern is the caves: on its floor and under its roof.
					for (int y : new int[] {column.floor() + 1, column.ceiling() - 1}) {
						if (!source.getBiome(bx, y >> 2, bz, sampler).matchesKey(DryCaves.BIOME)) {
							mismatched++;
						}
					}
				}
			}
		}
		Frostbound.LOGGER.info("Dry Forested Caves at y {}: {}/{} samples ({}%; Lush Caves {}%); cavern spots not the caves: {}",
				CavernShape.SAMPLE_Y, deep, samples, String.format("%.1f", 100.0 * deep / samples),
				String.format("%.1f", 100.0 * lush / samples), mismatched);
		check(problems.isEmpty(), "the biome must only be where the cavern is: " + problems);
		check(mismatched == 0, "the cavern should be the caves floor to roof, " + mismatched + " spots weren't");
		check(CavesBiomeFilter.BAND > 64, "the band must be taller than /locate's 64-block steps");
		check(deep > samples / 100, "the caves should fill more than 1% of the underground at y " + CavernShape.SAMPLE_Y + ", got " + deep + "/" + samples);
		check(deep < samples / 8, "the caves should stay a find (under 12% of the underground), got " + deep + "/" + samples);
		// Just under the real ground (a few blocks down) it's never the caves.
		NoiseChunkGenerator generator = new NoiseChunkGenerator(source,
				registries.get(RegistryKeys.CHUNK_GENERATOR_SETTINGS).entryOf(ChunkGeneratorSettings.OVERWORLD));
		int checked = 0;
		// Over the caves it's land (so the surface marker shows), not sea.
		int over = 0, sea = 0, ocean = 0;
		Map<String, Integer> aboveCaves = new java.util.TreeMap<>();
		for (int x = -40; x < 40; x += 2) {
			for (int z = -40; z < 40; z += 2) {
				int bx = x * 512, bz = z * 512;
				if (!source.getBiome(bx >> 2, CavernShape.SAMPLE_Y >> 2, bz >> 2, noise.getMultiNoiseSampler()).matchesKey(DryCaves.BIOME)) {
					continue;
				}
				int top = generator.getHeight(bx, bz, Heightmap.Type.WORLD_SURFACE_WG, ctx.getWorld(), noise);
				int floor = generator.getHeight(bx, bz, Heightmap.Type.OCEAN_FLOOR_WG, ctx.getWorld(), noise);
				over++;
				RegistryEntry<Biome> up = source.getBiome(bx >> 2, top >> 2, bz >> 2, noise.getMultiNoiseSampler());
				aboveCaves.merge(up.getKey().orElseThrow().getValue().getPath() + (top - floor > 1 ? " (water)" : ""), 1, Integer::sum);
				if (top - floor > 1) {
					sea++;
				}
				if (up.isIn(net.minecraft.registry.tag.BiomeTags.IS_OCEAN)) {
					ocean++;
				}
			}
		}
		Frostbound.LOGGER.info("Dry Forested Caves under water: {}/{}; surface over them: {}", sea, over, aboveCaves);
		check(over > 0 && ocean * 20 <= over, "the caves should lie inland, not under the sea: " + ocean + "/" + over + " under ocean");
		check(sea * 3 <= over, "the caves should mostly lie under dry land (rivers are fine now and then): " + sea + "/" + over + " under water");
		for (int x = -10; x < 10; x++) {
			for (int z = -10; z < 10; z++) {
				int bx = x * 2048 + 300, bz = z * 2048 + 700;
				int top = generator.getHeight(bx, bz, Heightmap.Type.OCEAN_FLOOR_WG, ctx.getWorld(), noise);
				checked++;
				if (source.getBiome(bx >> 2, (top - 8) >> 2, bz >> 2, noise.getMultiNoiseSampler()).matchesKey(DryCaves.BIOME)) {
					surface++;
				}
			}
		}
		check(surface == 0, "the caves must stay deep: found right under the ground " + surface + "/" + checked + " times");
		ctx.complete();
	}

	/**
	 * Real Overworld noise over three areas 3200 blocks across: each cave (open columns that touch, at 8-block steps) and the ruins
	 * in it. Every cave should have room for ruins and get at least two.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
	public void everyCaveHasAtLeastTwoRuins(TestContext ctx) {
		var registries = ctx.getWorld().getRegistryManager();
		MultiNoiseBiomeSource source = MultiNoiseBiomeSource.create(registries
				.get(RegistryKeys.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).entryOf(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		NoiseConfig noise = NoiseConfig.create(
				registries.get(RegistryKeys.CHUNK_GENERATOR_SETTINGS).getOrThrow(ChunkGeneratorSettings.OVERWORLD),
				registries.getWrapperOrThrow(RegistryKeys.NOISE_PARAMETERS), 12345L);
		MultiNoiseUtil.MultiNoiseSampler sampler = noise.getMultiNoiseSampler();
		CavernShape shape = CavernShape.create(source, sampler, CavernShape.seedOf(sampler));
		// Caves at 8-block steps (so a narrow neck doesn't split one cave in two), over 3200 × 3200 blocks.
		int n = 400, step = 8;
		List<int[]> caves = new java.util.ArrayList<>(); // {chunks, chunks with room for a ruin, ruins}
		for (int[] origin : new int[][] {{-1600, -1600}, {6000, -9000}, {-11000, 7000}}) {
		int x0 = origin[0], z0 = origin[1];
		boolean[][] open = new boolean[n][n];
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < n; j++) {
				open[i][j] = shape.column(x0 + i * step + 4, z0 + j * step + 4).isOpen();
			}
		}
		int[][] cave = new int[n][n];
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < n; j++) {
				if (!open[i][j] || cave[i][j] != 0) {
					continue;
				}
				int id = i * n + j + 1;
				java.util.Set<ChunkPos> chunks = new java.util.HashSet<>();
				boolean edge = false;
				java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
				queue.add(new int[] {i, j});
				cave[i][j] = id;
				while (!queue.isEmpty()) {
					int[] c = queue.poll();
					edge |= c[0] == 0 || c[1] == 0 || c[0] == n - 1 || c[1] == n - 1;
					chunks.add(new ChunkPos((x0 + c[0] * step) >> 4, (z0 + c[1] * step) >> 4));
					for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
						int a = c[0] + d[0], b = c[1] + d[1];
						if (a >= 0 && a < n && b >= 0 && b < n && open[a][b] && cave[a][b] == 0) {
							cave[a][b] = id;
							queue.add(new int[] {a, b});
						}
					}
				}
				if (edge) {
					continue; // cut off by the edge of the area: can't tell its size
				}
				int[] stats = {chunks.size(), 0, 0};
				// Ruins whose chunk is in this cave, and their partners (which stand in it too).
				for (ChunkPos chunk : chunks) {
					var spot = com.frostbound.drycaves.ruins.NetherRuinStructure.spot(shape, chunk);
					if (spot.isPresent()) {
						stats[1]++;
						if (com.frostbound.drycaves.ruins.NetherRuinStructure.isRuinChunk(shape, 12345L, chunk)) {
							stats[2]++;
							var partner = com.frostbound.drycaves.ruins.NetherRuinStructure.partner(shape, 12345L, spot.get());
							if (partner.isPresent() && chunks.contains(new ChunkPos(partner.get()))) {
								stats[2]++;
							} else if (chunks.size() < 20) {
								Frostbound.LOGGER.info("Dry Forested Caves: no partner for the ruin at {} (found {}), cave chunks {}", spot.get(), partner, chunks);
							}
						}
					}
				}
				caves.add(stats);
			}
		}
		}
		StringBuilder log = new StringBuilder();
		int roomy = 0, short2 = 0;
		List<String> fewer = new java.util.ArrayList<>();
		for (int[] c : caves) {
			log.append(String.format(" %d/%d/%d", c[0], c[1], c[2]));
			roomy += c[1] >= 2 ? 1 : 0;
			if (c[2] < 2) {
				short2++;
				fewer.add(c[0] + " chunks, " + c[1] + " with room, " + c[2] + " ruins");
			}
		}
		Frostbound.LOGGER.info("Dry Forested Caves: {} caves (open chunks/with room for a ruin/ruins):{}", caves.size(), log);
		check(caves.size() >= 5, "there should be a few whole caves to look at, found " + caves.size());
		check(short2 == 0, "every cave should get two ruins, these didn't: " + fewer);
		ctx.complete();
	}

	/** How long the real biome lookups behind the cavern's shape take (they run for every cavern chunk and decoration). */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void cavernShapeIsCheapEnough(TestContext ctx) {
		var registries = ctx.getWorld().getRegistryManager();
		MultiNoiseBiomeSource source = MultiNoiseBiomeSource.create(registries
				.get(RegistryKeys.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).entryOf(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		NoiseConfig noise = NoiseConfig.create(
				registries.get(RegistryKeys.CHUNK_GENERATOR_SETTINGS).getOrThrow(ChunkGeneratorSettings.OVERWORLD),
				registries.getWrapperOrThrow(RegistryKeys.NOISE_PARAMETERS), 12345L);
		// Warm up, then time a chunk's worth of columns and single columns (what a decoration's placement costs).
		CavernShape.create(source, noise.getMultiNoiseSampler(), CavernShape.seedOf(noise.getMultiNoiseSampler())).column(0, 0);
		long t0 = System.nanoTime();
		int chunks = 20;
		for (int c = 0; c < chunks; c++) {
			CavernShape shape = CavernShape.create(source, noise.getMultiNoiseSampler(), CavernShape.seedOf(noise.getMultiNoiseSampler()));
			for (int dx = 0; dx < 16; dx++) {
				for (int dz = 0; dz < 16; dz++) {
					shape.column(c * 4096 + dx, dz);
				}
			}
		}
		double perChunk = (System.nanoTime() - t0) / 1e6 / chunks;
		t0 = System.nanoTime();
		for (int i = 0; i < 100; i++) {
			CavernShape.create(source, noise.getMultiNoiseSampler(), CavernShape.seedOf(noise.getMultiNoiseSampler())).column(i * 777, i * 333);
		}
		double perColumn = (System.nanoTime() - t0) / 1e6 / 100;
		Frostbound.LOGGER.info("Dry cavern shape: {} ms per chunk of columns, {} ms per lone column", String.format("%.2f", perChunk),
				String.format("%.2f", perColumn));
		check(perChunk < 40, "working out a chunk's cavern should stay cheap, took " + perChunk + " ms");
		ctx.complete();
	}

	// --- The cavern ---

	/** A round patch of biome cells, 9 cells (36 blocks) across from its centre. */
	private static CavernShape disc(int centerX, int centerZ, int baseY) {
		int cx = centerX >> 2, cz = centerZ >> 2, r = 9;
		return new CavernShape(42L, (bx, bz) -> (bx - cx) * (bx - cx) + (bz - cz) * (bz - cz) <= r * r, baseY);
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void cavernHasAFloorLedgesAlongTheWallsAndARoof(TestContext ctx) {
		CavernShape shape = disc(0, 0, 0);
		CavernShape.Column middle = shape.column(0, 0);
		check(middle.tier() == CavernShape.Tier.FLOOR, "the middle of the caves is main floor, got " + middle.tier());
		check(middle.room() >= 18, "the cavern should be tall, " + middle.room() + " blocks");
		check(!shape.column(80, 0).isOpen() && !shape.column(0, -80).isOpen(), "well outside the biome is rock");

		int[] tiers = new int[CavernShape.Tier.values().length];
		int wallsWithLedges = 0, walls = 0;
		for (int angle = 0; angle < 360; angle += 15) {
			double a = Math.toRadians(angle);
			CavernShape.Column last = null;
			for (int d = 0; d < 70; d++) {
				CavernShape.Column c = shape.column((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d));
				tiers[c.tier().ordinal()]++;
				if (!c.isOpen()) {
					walls++;
					if (last != null && last.tier().isLedge()) {
						wallsWithLedges++;
						check(last.floor() > middle.floor(), "a ledge stands above the main floor");
					}
					break;
				}
				last = c;
			}
		}
		check(tiers[CavernShape.Tier.LOW_LEDGE.ordinal()] > 0 && tiers[CavernShape.Tier.HIGH_LEDGE.ordinal()] > 0, "both ledges should show up");
		check(walls == 24 && wallsWithLedges >= 18, "nearly every way out should climb a ledge before the wall, " + wallsWithLedges + "/" + walls);
		ctx.complete();
	}

	/** No cliffs cut like chunks: the ground climbs to the walls in steps of a few blocks, and the roof comes down to meet it. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void cavernEdgesSlopeAndClose(TestContext ctx) {
		CavernShape shape = disc(0, 0, 0);
		int middleRoom = shape.column(0, 0).room();
		int biggestStep = 0, closing = 0, rays = 0, climbs = 0;
		for (int angle = 0; angle < 360; angle += 15) {
			double a = Math.toRadians(angle);
			CavernShape.Column last = null;
			java.util.Set<Integer> heights = new java.util.HashSet<>();
			for (int d = 0; d < 70; d++) {
				CavernShape.Column c = shape.column((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d));
				if (!c.isOpen()) {
					rays++;
					// The last open column before the rock: the roof has come down near the floor.
					if (last != null && last.room() <= CavernShape.ROOM_AT_WALL + 5) {
						closing++;
					}
					break;
				}
				if (last != null) {
					biggestStep = Math.max(biggestStep, Math.abs(c.floor() - last.floor()));
				}
				heights.add(c.rise());
				last = c;
			}
			climbs += heights.size() >= 4 ? 1 : 0;
		}
		check(biggestStep <= 7, "no cliff steps more than 7 between neighbouring columns, biggest " + biggestStep);
		check(closing >= rays * 3 / 4, "the roof comes down to meet the slope at the walls, on " + closing + " of " + rays + " ways out");
		check(climbs >= rays * 3 / 4, "the ground climbs in several steps, not one or two (" + climbs + " of " + rays + ")");
		check(middleRoom >= 18, "while the middle stays tall, " + middleRoom);
		ctx.complete();
	}

	/**
	 * Giant mushrooms are the ledges' crop: carved out, most ledge spots the placement tries take one (the slopes'
	 * terraces and the roof coming down must leave them room). Tries spots as the placed feature does (14 a chunk,
	 * on the ledges) and counts the ones a shape fits.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void giantMushroomsFitOnTheSlopes(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		int x0 = FAR + 1000, z0 = 0, baseY = 60;
		CavernShape shape = disc(x0, z0, baseY);
		Random random = Random.create(11);
		for (int cx = -3; cx <= 3; cx++) {
			for (int cz = -3; cz <= 3; cz++) {
				DryCavernFeature.carve(world, new ChunkPos((x0 >> 4) + cx, (z0 >> 4) + cz), disc(x0, z0, baseY), random);
			}
		}
		int tries = 0, fit = 0;
		for (int cx = -3; cx <= 3; cx++) {
			for (int cz = -3; cz <= 3; cz++) {
				int bx = (((x0 >> 4) + cx) << 4), bz = (((z0 >> 4) + cz) << 4);
				for (int i = 0; i < 14; i++) {
					int x = bx + random.nextInt(16), z = bz + random.nextInt(16);
					CavernShape.Column c = shape.column(x, z);
					if (!c.tier().isLedge()) {
						continue;
					}
					tries++;
					BlockPos origin = new BlockPos(x, c.floor() + 1, z);
					for (GiantMushroomShape s : GiantMushroomShape.values()) {
						if (CavernMushroomFeature.fits(world, origin, s)) {
							fit++;
							break;
						}
					}
				}
			}
		}
		Frostbound.LOGGER.info("Giant mushrooms: {} of {} ledge tries fit a shape", fit, tries);
		check(tries > 40, "the cavern has ledges to grow on, " + tries + " tries landed on them");
		check(fit >= tries / 3, "a giant mushroom should fit at most ledge spots, " + fit + " of " + tries);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void carvingDressesTheCavern(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		int x0 = FAR, z0 = 0, baseY = 60;
		CavernShape shape = disc(x0, z0, baseY);
		Random random = Random.create(7);
		int opened = 0;
		long t0 = System.nanoTime();
		for (int cx = -3; cx <= 3; cx++) {
			for (int cz = -3; cz <= 3; cz++) {
				opened += DryCavernFeature.carve(world, new ChunkPos((x0 >> 4) + cx, (z0 >> 4) + cz), disc(x0, z0, baseY), random);
			}
		}
		Frostbound.LOGGER.info("Dry cavern: carved 49 chunks in {} ms", (System.nanoTime() - t0) / 1_000_000);
		check(opened > 2000, "the cavern should open up a big room, " + opened + " columns");
		int sand = 0, red = 0, floors = 0, rootedRoof = 0, hangingRoots = 0, chains = 0, froglights = 0, ledgeTops = 0, veins = 0, open = 0;
		int banded = 0, bareRisers = 0, wallSkin = 0;
		int longestVein = 0;
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int x = x0 - 56; x <= x0 + 56; x++) {
			for (int z = z0 - 56; z <= z0 + 56; z++) {
				CavernShape.Column c = shape.column(x, z);
				if (!c.isOpen()) {
					continue;
				}
				BlockState floor = world.getBlockState(pos.set(x, c.floor(), z));
				open++;
				if (shape.vein(x, z) != CavernShape.Vein.NONE) {
					veins++;
					check(isFroglight(floor), "a vein is froglight set into the floor at " + pos + ", got " + floor);
					check(world.getBlockState(pos.set(x, c.floor() + 1, z)).isAir(), "a vein lies flush with the floor, open above");
					int run = 0;
					while (run < 40 && shape.vein(x + run + 1, z) != CavernShape.Vein.NONE) {
						run++;
					}
					longestVein = Math.max(longestVein, run);
					continue;
				}
				if (c.tier() == CavernShape.Tier.FLOOR) {
					floors++;
					sand += floor.isOf(Blocks.SAND) ? 1 : 0;
					red += floor.isOf(Blocks.RED_SAND) ? 1 : 0;
					check(floor.isIn(BlockTags.SAND), "the main floor is sand at " + pos + ", got " + floor);
					BlockState under = world.getBlockState(pos.set(x, c.floor() - 2, z));
					check(under.isOf(Blocks.SANDSTONE) || under.isOf(Blocks.RED_SANDSTONE), "sandstone holds the sand up at " + pos);
				} else {
					ledgeTops += floor.isOf(Blocks.PODZOL) || floor.isOf(Blocks.COARSE_DIRT) ? 1 : 0;
					bareRisers += floor.isIn(BlockTags.TERRACOTTA) ? 1 : 0;
					banded += world.getBlockState(pos.set(x, c.floor() - 3, z)).isIn(BlockTags.TERRACOTTA) ? 1 : 0;
				}
				// The rock beside an open column at its floor's height: the walls' skin of bands.
				if (!shape.column(x + 1, z).isOpen()) {
					wallSkin += world.getBlockState(pos.set(x + 1, c.floor() + 1, z)).isIn(BlockTags.TERRACOTTA) ? 1 : 0;
				}
				check(world.getBlockState(pos.set(x, c.floor() + 1, z)).isAir(), "air over the floor at " + pos);
				BlockState roof = world.getBlockState(pos.set(x, c.ceiling() + 1, z));
				rootedRoof += roof.isOf(Blocks.ROOTED_DIRT) ? 1 : 0;
				froglights += roof.isOf(Blocks.OCHRE_FROGLIGHT) || roof.isOf(Blocks.PEARLESCENT_FROGLIGHT) || roof.isOf(Blocks.VERDANT_FROGLIGHT) ? 1 : 0;
				BlockState top = world.getBlockState(pos.set(x, c.ceiling(), z));
				hangingRoots += top.isOf(Blocks.HANGING_ROOTS) ? 1 : 0;
				if (top.isOf(Blocks.CHAIN)) {
					chains++;
					int y = c.ceiling();
					while (world.getBlockState(pos.set(x, y, z)).isOf(Blocks.CHAIN)) {
						y--;
					}
					int length = c.ceiling() - y;
					BlockState end = world.getBlockState(pos);
					check(end.isOf(Blocks.LANTERN) && end.get(LanternBlock.HANGING), "a chain should end in a hanging lantern at " + pos + ", got " + end);
					check(length >= 1 && length <= DryCavernFeature.MAX_CHAIN, "chains hang 1–8 blocks, got " + length);
					check(y > c.floor() + 3, "a lantern hangs well clear of the floor");
				}
			}
		}
		check(veins > open / 100 && veins < open / 6, "froglight veins should run through the floor now and then, " + veins + "/" + open);
		check(longestVein >= 2, "veins are lines, not specks");
		check(sand > floors / 6 && red > floors / 6, "the floor mixes sand (" + sand + ") and red sand (" + red + ") of " + floors);
		check(ledgeTops > 0, "the ledges are topped with podzol and coarse dirt");
		check(banded > 0 && bareRisers > 0, "the slopes are layered terracotta inside (" + banded + "), bare on steep risers (" + bareRisers + ")");
		check(wallSkin > 0, "the walls show the same bands, " + wallSkin);
		check(rootedRoof > 0 && hangingRoots > 0, "roots in the roof: " + rootedRoof + " rooted dirt, " + hangingRoots + " hanging roots");
		check(chains >= 5, "lanterns hang on chains from the roof, found " + chains);
		check(froglights >= 5, "froglights light the roof, found " + froglights);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void surfaceMarkerBreaksThroughTheSnow(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		int x = FAR + 300, z = 8;
		// Snow over the flat world's grass, round the spot.
		BlockPos.Mutable pos = new BlockPos.Mutable();
		world.getChunk(x >> 4, z >> 4);
		// The flat world's ground: under any tree or snow a run before left there.
		int ground = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
		while (!(world.getBlockState(pos.set(x, ground, z)).isIn(BlockTags.DIRT) || world.getBlockState(pos).isIn(BlockTags.SAND))) {
			ground--;
		}
		for (int dx = -7; dx <= 7; dx++) {
			for (int dz = -7; dz <= 7; dz++) {
				world.setBlockState(pos.set(x + dx, ground + 1, z + dz), Blocks.SNOW.getDefaultState());
			}
		}
		// Clear what an earlier run left (the test world is kept).
		for (BlockPos p : BlockPos.iterate(x - 8, ground + 2, z - 8, x + 8, ground + 12, z + 8)) {
			world.setBlockState(p, Blocks.AIR.getDefaultState());
		}
		for (BlockPos p : BlockPos.iterate(x - 7, ground, z - 7, x + 7, ground, z + 7)) {
			world.setBlockState(p, Blocks.GRASS_BLOCK.getDefaultState());
		}
		check(SurfaceMarkerFeature.mark(world, world.getChunkManager().getChunkGenerator(), Random.create(3), x, z),
				"the marker should go down on snowy grass");
		int sand = 0, bareSnow = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BlockState state = world.getBlockState(pos.set(x + dx, ground, z + dz));
				sand += state.isIn(BlockTags.SAND) ? 1 : 0;
				bareSnow += world.getBlockState(pos.set(x + dx, ground + 1, z + dz)).isOf(Blocks.SNOW) ? 1 : 0;
			}
		}
		check(sand >= 6, "sand and red sand should break through round the spot, " + sand + "/9");
		boolean acacia = false;
		BlockPos trunk = null;
		for (BlockPos p : BlockPos.iterate(x - 5, ground + 1, z - 5, x + 5, ground + 4, z + 5)) {
			if (world.getBlockState(p).isOf(Blocks.ACACIA_LOG)) {
				acacia = true;
				trunk = trunk == null ? p.toImmutable() : trunk;
			}
		}
		check(bareSnow == 0, "no snow left on the patch's middle, " + bareSnow + " (the acacia at " + trunk + ", the spot " + x + " " + ground + " " + z + ")");
		check(acacia, "an acacia grows out of the patch");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void giantMushroomsGrowOnLedges(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos origin = new BlockPos(FAR + 600, 120, 0);
		for (int dx = -10; dx <= 10; dx++) {
			for (int dz = -10; dz <= 10; dz++) {
				world.setBlockState(origin.add(dx, -1, dz), Blocks.PODZOL.getDefaultState());
			}
		}
		check(CavernMushroomFeature.fits(world, origin, GiantMushroomShape.TOADSTOOL), "a toadstool fits in open air");
		world.setBlockState(origin.up(4), Blocks.STONE.getDefaultState());
		check(!CavernMushroomFeature.fits(world, origin, GiantMushroomShape.TOADSTOOL), "rock in the stem's way: no mushroom");
		world.setBlockState(origin.up(4), Blocks.AIR.getDefaultState());
		GiantMushrooms.placeGenerated(world, origin, GiantMushroomShape.FLATCAP);
		check(world.getBlockState(origin).isOf(GiantMushrooms.STEM), "the stem stands on the ledge");
		ctx.runAtTick(3, () -> {
			check(GiantMushrooms.find(world, origin) != null, "a generated mushroom should join the world's list (to be harvested like any other)");
			GiantMushrooms.remove(world, GiantMushrooms.find(world, origin));
			ctx.complete();
		});
	}

	// --- Ruins ---

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void ruinsComeInThreeKinds(TestContext ctx) {
		for (NetherRuinLayout.Variant variant : NetherRuinLayout.Variant.values()) {
			int chests = 0;
			for (long seed = 0; seed < 16; seed++) {
				NetherRuinLayout ruin = NetherRuinLayout.generate(variant, BlockRotation.values()[(int) (seed % 4)], seed * 31L);
				String where = " (" + variant.id() + ", seed " + seed + ")";
				long bricks = ruin.blocks.values().stream().filter(s -> s.isOf(Blocks.NETHER_BRICKS) || s.isOf(Blocks.CRACKED_NETHER_BRICKS)).count();
				check(bricks > 30, "a ruin is built of nether brick" + where);
				check(ruin.blocks.values().stream().anyMatch(s -> s.isOf(Blocks.CRACKED_NETHER_BRICKS)), "a ruin is cracked with age" + where);
				check(ruin.border.size() > 30, "netherrack rings the ruin" + where);
				long fires = ruin.border.values().stream().filter(b -> b).count();
				check(fires > 3, "fire burns on the ring" + where);
				check(ruin.border.keySet().stream().noneMatch(ruin.foundations::contains), "the ring never runs under the ruin" + where);
				check((variant == NetherRuinLayout.Variant.SPAWNER) == (ruin.spawner != null), "only the spawner ruin has a spawner" + where);
				if (ruin.spawner != null) {
					check(ruin.blocks.get(ruin.spawner).isOf(Blocks.SPAWNER), "the spawner block is there" + where);
				}
				if (ruin.chest != null) {
					chests++;
					check(ruin.blocks.get(ruin.chest).isOf(Blocks.CHEST), "the chest block is there" + where);
				}
			}
			if (variant == NetherRuinLayout.Variant.SPAWNER) {
				check(chests > 0 && chests < 16, "the spawner ruin sometimes has a chest, " + chests + "/16");
			} else {
				check(chests == 16, variant.id() + " always has a chest, " + chests + "/16");
			}
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void ruinIsBuiltWithFireLootAndASpawner(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos center = new BlockPos(FAR + 900, 150, 0);
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int dx = -14; dx <= 14; dx++) {
			for (int dz = -14; dz <= 14; dz++) {
				world.setBlockState(pos.set(center.getX() + dx, center.getY() - 1, center.getZ() + dz), Blocks.SAND.getDefaultState());
				world.setBlockState(pos.set(center.getX() + dx, center.getY() - 2, center.getZ() + dz), Blocks.SANDSTONE.getDefaultState());
				// A dead bush here and there (and a clean slate over the rest: the test world is kept between runs).
				world.setBlockState(pos.set(center.getX() + dx, center.getY(), center.getZ() + dz),
						(dx * 7 + dz * 3) % 11 == 0 ? Blocks.DEAD_BUSH.getDefaultState() : Blocks.AIR.getDefaultState());
				for (int y = 1; y <= 10; y++) {
					world.setBlockState(pos.set(center.getX() + dx, center.getY() + y, center.getZ() + dz), Blocks.AIR.getDefaultState());
				}
			}
		}
		NetherRuinLayout ruin = NetherRuinLayout.generate(NetherRuinLayout.Variant.SPAWNER, BlockRotation.NONE, 5L);
		NetherRuinPiece.place(world, center, ruin, BlockBox.infinite(), Random.create(5));
		check(world.getBlockEntity(center.add(ruin.spawner)) instanceof MobSpawnerBlockEntity spawner
				&& spawner.getLogic().getRenderedEntity(world, center.add(ruin.spawner)) instanceof BlazeEntity, "the spawner spawns blazes");
		int netherrack = 0, fire = 0;
		List<String> missed = new java.util.ArrayList<>();
		for (BlockPos column : ruin.border.keySet()) {
			BlockPos ground = center.add(column.getX(), -1, column.getZ());
			netherrack += world.getBlockState(ground).isOf(Blocks.NETHERRACK) ? 1 : 0;
			if (!world.getBlockState(ground).isOf(Blocks.NETHERRACK) && missed.size() < 6) {
				missed.add(column + "=" + world.getBlockState(ground) + "/" + world.getBlockState(ground.up()));
			}
			fire += world.getBlockState(ground.up()).isOf(Blocks.FIRE) ? 1 : 0;
		}
		check(netherrack > ruin.border.size() * 0.9, "the ring is netherrack on the sand, " + netherrack + "/" + ruin.border.size() + " " + missed);
		check(fire > 3, "fire burns on the netherrack, " + fire);

		NetherRuinLayout room = NetherRuinLayout.generate(NetherRuinLayout.Variant.ROOM, BlockRotation.CLOCKWISE_90, 9L);
		BlockPos roomCenter = center.add(40, 0, 0);
		NetherRuinPiece.place(world, roomCenter, room, BlockBox.infinite(), Random.create(9));
		check(world.getBlockEntity(roomCenter.add(room.chest)) instanceof ChestBlockEntity chest
				&& DryCaves.RUIN_CHEST_LOOT.equals(chest.getLootTable()), "the room's chest holds the ruin loot");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void ruinLootIsBlazePowderGoldAndIronNeverDiamonds(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		LootTable table = world.getServer().getReloadableRegistries().getLootTable(DryCaves.RUIN_CHEST_LOOT);
		int blaze = 0, gold = 0, iron = 0, rolls = 300;
		for (long seed = 0; seed < rolls; seed++) {
			List<ItemStack> loot = table.generateLoot(new LootContextParameterSet.Builder(world)
					.add(LootContextParameters.ORIGIN, ctx.getAbsolute(new BlockPos(0, 1, 0).toCenterPos()))
					.build(LootContextTypes.CHEST), seed);
			for (ItemStack stack : loot) {
				String id = Registries.ITEM.getId(stack.getItem()).getPath();
				check(!id.contains("diamond"), "no diamonds in ruin chests (they're Purgatory's), found " + id);
			}
			blaze += loot.stream().anyMatch(s -> s.isOf(Items.BLAZE_POWDER)) ? 1 : 0;
			gold += loot.stream().anyMatch(s -> Registries.ITEM.getId(s.getItem()).getPath().contains("gold")) ? 1 : 0;
			iron += loot.stream().anyMatch(s -> s.isOf(Items.IRON_INGOT) || s.isOf(Items.IRON_NUGGET)) ? 1 : 0;
		}
		check(blaze > rolls * 0.6, "most chests have blaze powder, " + blaze + "/" + rolls);
		check(gold > rolls * 0.7, "most chests have gold, " + gold + "/" + rolls);
		check(iron > rolls * 0.5, "many chests have iron, " + iron + "/" + rolls);
		ctx.complete();
	}

	// --- Items ---

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void compressedCoalIsPressedFromCoalAndBurnsLong(TestContext ctx) {
		Integer burn = FuelRegistry.INSTANCE.get(DryCaves.COMPRESSED_COAL);
		check(burn != null && burn == DryCaves.options().compressedCoalBurnTicks, "compressed coal burns " + burn + " ticks");
		check(burn > 4 * 1600, "compressed coal should burn longer than the 4 coal it's made of");
		var recipe = ctx.getWorld().getRecipeManager().get(Frostbound.id("compressed_coal"));
		check(recipe.isPresent(), "there should be a compressed coal recipe");
		ItemStack result = recipe.get().value().getResult(ctx.getWorld().getRegistryManager());
		check(result.isOf(DryCaves.COMPRESSED_COAL), "the recipe makes compressed coal");
		ctx.complete();
	}

	/** The staff is the mage's alone: no loot table (any data pack's) hands it out. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void witherStaffIsInNoLootTable(TestContext ctx) {
		Map<Identifier, Resource> tables = ctx.getWorld().getServer().getResourceManager()
				.findResources("loot_table", id -> id.getPath().endsWith(".json"));
		check(!tables.isEmpty(), "there should be loot tables to look through");
		for (Map.Entry<Identifier, Resource> entry : tables.entrySet()) {
			try (BufferedReader reader = entry.getValue().getReader()) {
				check(reader.lines().noneMatch(line -> line.contains("frostbound:wither_staff")), entry.getKey() + " hands out the Wither Staff");
			} catch (java.io.IOException e) {
				throw new GameTestException("could not read " + entry.getKey() + ": " + e);
			}
		}
		ctx.complete();
	}

	// --- Mobs ---

	private static <T extends MobEntity> T spawn(TestContext ctx, EntityType<T> type, BlockPos relative) {
		ServerWorld world = ctx.getWorld();
		BlockPos pos = ctx.getAbsolutePos(relative);
		T mob = type.create(world);
		mob.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0f, 0.0f);
		mob.initialize(world, world.getLocalDifficulty(pos), SpawnReason.SPAWN_EGG, null);
		mob.setPersistent();
		world.spawnEntity(mob);
		return mob;
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void witherVariantsWearTheirKit(TestContext ctx) {
		var minion = spawn(ctx, DryCaves.WITHER_MINION, new BlockPos(0, 1, 0));
		check(minion.getMainHandStack().isEmpty(), "the minion is unarmed, holds " + minion.getMainHandStack());
		var soldier = spawn(ctx, DryCaves.WITHER_SOLDIER, new BlockPos(1, 1, 0));
		check(soldier.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.IRON_CHESTPLATE), "the soldier wears an iron chestplate");
		check(soldier.getMainHandStack().isOf(Items.STONE_AXE), "the soldier swings a stone axe");
		var archer = spawn(ctx, DryCaves.WITHER_ARCHER, new BlockPos(2, 1, 0));
		check(archer.getEquippedStack(EquipmentSlot.LEGS).isOf(Items.CHAINMAIL_LEGGINGS)
				&& archer.getEquippedStack(EquipmentSlot.FEET).isOf(Items.CHAINMAIL_BOOTS), "the archer wears chainmail leggings and boots");
		check(archer.getMainHandStack().isOf(Items.BOW), "the archer has a bow");
		var mage = spawn(ctx, DryCaves.WITHER_MAGE, new BlockPos(3, 1, 0));
		check(mage.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.GOLDEN_CHESTPLATE)
				&& mage.getEquippedStack(EquipmentSlot.LEGS).isOf(Items.GOLDEN_LEGGINGS), "the mage wears gold");
		check(mage.getMainHandStack().isOf(DryCaves.WITHER_STAFF), "the mage holds the Wither Staff");
		check(!mage.canPickUpLoot(), "the mage never swaps its staff for something it picks up");
		check(mage.isFireImmune() && soldier.isFireImmune(), "wither skeletons don't burn");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void witherVariantsDropCompressedCoal(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		int rolls = 2000;
		for (EntityType<? extends CaveWitherSkeleton> type : List.of(DryCaves.WITHER_MINION, DryCaves.WITHER_SOLDIER,
				DryCaves.WITHER_ARCHER, DryCaves.WITHER_MAGE)) {
			CaveWitherSkeleton mob = spawn(ctx, type, new BlockPos(1, 1, 1));
			LootTable table = world.getServer().getReloadableRegistries().getLootTable(type.getLootTableId());
			int one = 0, two = 0, bones = 0;
			for (long seed = 0; seed < rolls; seed++) {
				List<ItemStack> drops = table.generateLoot(killedBy(world, mob, player), seed * 0x9E3779B97F4A7C15L);
				int coal = drops.stream().filter(s -> s.isOf(DryCaves.COMPRESSED_COAL)).mapToInt(ItemStack::getCount).sum();
				check(coal <= 2, "at most 2 compressed coal, got " + coal);
				one += coal == 1 ? 1 : 0;
				two += coal == 2 ? 1 : 0;
				bones += drops.stream().anyMatch(s -> s.isOf(Items.BONE)) ? 1 : 0;
			}
			String name = EntityType.getId(type).getPath();
			check(one > rolls * 0.21 && one < rolls * 0.29, name + " should drop 1 compressed coal 25% of the time, " + one + "/" + rolls);
			check(two > rolls * 0.07 && two < rolls * 0.13, name + " should drop 2 compressed coal 10% of the time, " + two + "/" + rolls);
			check(bones > rolls * 0.4, name + " still drops a wither skeleton's bones");
			mob.discard();
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 20)
	public void summonedMinionsDropNothing(TestContext ctx) {
		CaveWitherSkeleton.Minion minion = spawn(ctx, DryCaves.WITHER_MINION, new BlockPos(1, 1, 1));
		minion.setSummoned(true);
		minion.kill();
		ctx.runAtTick(2, () -> {
			Box around = new Box(ctx.getAbsolutePos(BlockPos.ORIGIN)).expand(6);
			check(ctx.getWorld().getEntitiesByClass(ItemEntity.class, around, e -> true).isEmpty(), "a summoned minion drops nothing");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void mageHealsAndSummonsOnlyOnceAnAllyIsBelowHalf(TestContext ctx) {
		var config = DryCaves.options();
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, new BlockPos(1, 1, 1));
		CaveWitherSkeleton.Soldier soldier = spawn(ctx, DryCaves.WITHER_SOLDIER, new BlockPos(3, 1, 1));
		CaveWitherSkeleton.Archer archer = spawn(ctx, DryCaves.WITHER_ARCHER, new BlockPos(1, 1, 3));
		float[] before = new float[2];
		ctx.runAtTick(1, () -> {
			soldier.setHealth(soldier.getMaxHealth() * 0.6f);
			mage.setHealth(mage.getMaxHealth() * 0.2f);
		});
		ctx.runAtTick(40, () -> {
			check(mage.cooldown() == 0, "no ally below half (only the mage itself is): no cast yet");
			check(summoned(ctx) == 0, "no minion yet");
			archer.setHealth(archer.getMaxHealth() * 0.3f);
			before[0] = archer.getHealth();
			before[1] = soldier.getHealth();
		});
		ctx.runAtTick(40 + config.mageTellTicks + 15, () -> {
			check(mage.cooldown() > 0 || summoned(ctx) > 0, "an ally below half health: the mage casts");
			check(archer.getHealth() >= before[0] + config.mageHealAmount - 0.01f, "the most hurt ally is healed by "
					+ config.mageHealAmount + ": " + before[0] + " -> " + archer.getHealth());
			check(soldier.getHealth() >= before[1] + config.mageHealAmount - 0.01f || soldier.getHealth() >= soldier.getMaxHealth() - 0.01f,
					"the next most hurt ally is healed too");
			check(mage.getHealth() <= mage.getMaxHealth() * 0.2f + 0.01f, "the mage never heals itself");
			check(summoned(ctx) == 1, "one Wither Minion is summoned, got " + summoned(ctx));
		});
		ctx.runAtTick(40 + config.mageTellTicks + config.mageRecoveryTicks + 20, () -> {
			archer.setHealth(archer.getMaxHealth() * 0.3f);
		});
		ctx.runAtTick(40 + config.mageTellTicks * 2 + config.mageRecoveryTicks + 50, () -> {
			check(summoned(ctx) == 1, "still on cooldown: no second minion");
			ctx.complete();
		});
	}

	private static int summoned(TestContext ctx) {
		Box around = new Box(ctx.getAbsolutePos(BlockPos.ORIGIN)).expand(16);
		return ctx.getWorld().getEntitiesByClass(CaveWitherSkeleton.Minion.class, around, m -> m.isAlive() && m.isSummoned()).size();
	}

	/** Round the ruins they spawn whatever the light (the ruins burn), like in a Nether fortress. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void witherSkeletonsSpawnInFirelight(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos floor = ctx.getAbsolutePos(new BlockPos(2, 1, 2));
		world.setBlockState(floor, Blocks.NETHERRACK.getDefaultState());
		world.setBlockState(floor.up(), Blocks.AIR.getDefaultState());
		world.setBlockState(floor.up(2), Blocks.AIR.getDefaultState());
		world.setBlockState(floor.east(), Blocks.NETHERRACK.getDefaultState());
		world.setBlockState(floor.east().up(), Blocks.FIRE.getDefaultState());
		ctx.runAtTick(2, () -> {
			check(world.getLightLevel(net.minecraft.world.LightType.BLOCK, floor.up()) >= 14, "the spot is lit by the fire");
			for (EntityType<? extends CaveWitherSkeleton> type : List.of(DryCaves.WITHER_MINION, DryCaves.WITHER_SOLDIER,
					DryCaves.WITHER_ARCHER, DryCaves.WITHER_MAGE)) {
				// (The light rule itself: a Mage also keeps its distance from other bands, which other tests may have left about.)
				check(CaveWitherSkeleton.canSpawn(type, world, SpawnReason.NATURAL, floor.up(), Random.create(1)),
						EntityType.getId(type) + " should be able to spawn by the fire");
			}
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void blazesInTheCavesNoticeYouFrom20Blocks(TestContext ctx) {
		BlazeEntity blaze = ctx.spawnEntity(EntityType.BLAZE, 1, 2, 1);
		check(blaze.getAttributeValue(EntityAttributes.GENERIC_FOLLOW_RANGE) == 48.0, "a blaze elsewhere keeps vanilla's 48 blocks");
		DryCaves.tuneBlaze(blaze);
		check(blaze.getAttributeValue(EntityAttributes.GENERIC_FOLLOW_RANGE) == DryCaves.options().blazeFollowRange,
				"a blaze in the caves notices you from " + DryCaves.options().blazeFollowRange + " blocks");
		check(DryCaves.options().blazeFollowRange == 20.0, "20 by default");
		ctx.complete();
	}

	private enum Level { ICY, COLD, NEUTRAL, WARM, HOT }

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void cavesAreHotForToughAsNails(TestContext ctx) {
		check(TanTemperature.caveLevel(Level.ICY) == Level.HOT, "the caves are Hot, whatever TAN worked out before");
		check(TanTemperature.caveLevel(Level.NEUTRAL) == Level.HOT, "the caves are Hot underground too (TAN calls it Neutral)");
		check(TanTemperature.modifyAt(ctx.getWorld(), ctx.getAbsolutePos(BlockPos.ORIGIN), Level.COLD) == Level.COLD,
				"outside the caves nothing changes");
		ctx.complete();
	}

	private static LootContextParameterSet killedBy(ServerWorld world, net.minecraft.entity.LivingEntity victim, PlayerEntity player) {
		return new LootContextParameterSet.Builder(world)
				.add(LootContextParameters.THIS_ENTITY, victim)
				.add(LootContextParameters.ORIGIN, victim.getPos())
				.add(LootContextParameters.DAMAGE_SOURCE, world.getDamageSources().playerAttack(player))
				.add(LootContextParameters.ATTACKING_ENTITY, player)
				.add(LootContextParameters.DIRECT_ATTACKING_ENTITY, player)
				.add(LootContextParameters.LAST_DAMAGE_PLAYER, player)
				.build(LootContextTypes.ENTITY);
	}

	private static net.minecraft.registry.Registry<Biome> biomes(TestContext ctx) {
		return ctx.getWorld().getRegistryManager().get(RegistryKeys.BIOME);
	}

	private static boolean isFroglight(BlockState state) {
		return state.isOf(Blocks.OCHRE_FROGLIGHT) || state.isOf(Blocks.PEARLESCENT_FROGLIGHT) || state.isOf(Blocks.VERDANT_FROGLIGHT);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
