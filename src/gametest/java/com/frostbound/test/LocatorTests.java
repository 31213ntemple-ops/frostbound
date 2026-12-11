package com.frostbound.test;

import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.AlphaWolves;
import com.frostbound.Frostbound;
import com.frostbound.alpha.den.ClearedDens;
import com.frostbound.alpha.den.DenRingsPlacement;
import com.frostbound.alpha.den.WolfDenStructure;
import com.frostbound.alpha.den.WolfDens;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.drycaves.CavernShape;
import com.frostbound.locators.DenSearch;
import com.frostbound.locators.DryCaveFinder;
import com.frostbound.locators.Locators;
import com.frostbound.locators.SporeTendril;
import com.frostbound.locators.WaywardSporesItem;
import com.frostbound.passives.Passive;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.biome.source.MultiNoiseBiomeSource;
import net.minecraft.world.biome.source.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.gen.chunk.ChunkGeneratorSettings;
import net.minecraft.world.gen.chunk.NoiseChunkGenerator;
import net.minecraft.world.gen.noise.NoiseConfig;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Wayward Spores (growth, the cave finder in real noise, the podzol tendril) and the Bone Compass (den search, gnawing, crumbling). */
public class LocatorTests implements FabricGameTest {
	// ---- Wayward Spores ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void waywardSporesRecipe(TestContext ctx) {
		ItemStack m = new ItemStack(Items.RED_MUSHROOM), b = new ItemStack(Items.BROWN_MUSHROOM), c = new ItemStack(Items.COPPER_INGOT);
		ItemStack out = craft(ctx, List.of(c, m, c, b, new ItemStack(Items.SPIDER_EYE), m, c, b, c));
		check(out.isOf(Locators.WAYWARD_SPORES), "4 mushrooms (any mix), a spider eye and 4 copper make Wayward Spores, got " + out);
		ItemStack wrong = craft(ctx, List.of(c, m, c, m, new ItemStack(Items.BONE), m, c, m, c));
		check(!wrong.isOf(Locators.WAYWARD_SPORES), "it needs the spider eye in the middle");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void sporesGrowByDistance(TestContext ctx) {
		int[] d = Locators.options().sporeStageDistances;
		check(WaywardSporesItem.stage(Double.POSITIVE_INFINITY) == 0, "no cave in range: dormant");
		check(WaywardSporesItem.stage(d[0] + 1) == 0, "just out of range: dormant");
		check(WaywardSporesItem.stage(d[0]) == 1, "at the edge of range: stirring");
		for (int i = 1; i < 5; i++) {
			check(WaywardSporesItem.stage(d[i]) == i + 1, "within " + d[i] + " blocks: stage " + (i + 1));
			check(WaywardSporesItem.stage(d[i] + 1) == i, "just past " + d[i] + " blocks: stage " + i);
		}
		check(WaywardSporesItem.stage(0) == WaywardSporesItem.MAX_STAGE, "over a cave: fully grown");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void waywardTooltipText(TestContext ctx) {
		Passive passive = Locators.WAYWARD_PASSIVE;
		check(passive.title().getString().equals("Wayward"), "title should read Wayward, got " + passive.title().getString());
		check(Formatting.GREEN.getColorValue().equals(passive.title().getStyle().getColor().getRgb()), "Wayward is green");
		ItemStack spores = new ItemStack(Locators.WAYWARD_SPORES);
		spores.set(Locators.SPORE_GROWTH, 3);
		String expected = "Grows as a Dry Forested Cave nears.\nSenses caves up to " + Passive.number(Locators.options().sporeRange)
				+ " blocks away.\nUse on podzol to point the way.\nRight now: Swelling";
		String got = passive.description(spores).getString();
		check(got.equals(expected), "description should be \"" + expected + "\", got \"" + got + "\"");
		check(passive.appliesTo(spores), "the spores have Wayward");
		for (String line : got.split("\n")) {
			check(line.length() <= 38, "no line longer than 38 characters: " + line);
		}
		ctx.complete();
	}

	/** The finder against real Overworld noise: from inside a cave it's right there, from 1000 blocks off it's at most that far. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
	public void caveFinderFindsRealCaves(TestContext ctx) {
		var registries = ctx.getWorld().getRegistryManager();
		MultiNoiseBiomeSource source = MultiNoiseBiomeSource.create(registries
				.get(RegistryKeys.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).entryOf(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		NoiseConfig noise = NoiseConfig.create(registries.get(RegistryKeys.CHUNK_GENERATOR_SETTINGS).getOrThrow(ChunkGeneratorSettings.OVERWORLD),
				registries.getWrapperOrThrow(RegistryKeys.NOISE_PARAMETERS), 12345L);
		MultiNoiseUtil.MultiNoiseSampler sampler = noise.getMultiNoiseSampler();
		CavernShape shape = CavernShape.create(source, sampler, CavernShape.seedOf(sampler));
		BlockPos open = null;
		// Well inside a cave: open 32 blocks round it too.
		for (int x = -3000; x < 3000 && open == null; x += 32) {
			for (int z = -3000; z < 3000 && open == null; z += 32) {
				if (shape.column(x, z).isOpen() && shape.column(x + 32, z).isOpen() && shape.column(x - 32, z).isOpen()
						&& shape.column(x, z + 32).isOpen() && shape.column(x, z - 32).isOpen()) {
					open = new BlockPos(x, 0, z);
				}
			}
		}
		check(open != null, "there should be a cave within 3000 blocks of 0, 0 to test against");
		DryCaveFinder finder = new DryCaveFinder((tx, tz) -> DryCaveFinder.scan(shape, tx, tz));
		DryCaveFinder.Lookup here = finder.findNow(open.getX(), open.getZ());
		check(here.found() && here.complete(), "standing over a cave, the finder finds it");
		check(here.distance() <= 24, "over a cave, its nearest point is right there (got " + here.distance() + ")");
		check(WaywardSporesItem.stage(here.distance()) == WaywardSporesItem.MAX_STAGE, "over a cave the spores are fully grown");
		check(shape.column(here.nearest().getX(), here.nearest().getZ()).isOpen(), "a cave point is an open column");
		DryCaveFinder.Lookup away = finder.findNow(open.getX() + 1000, open.getZ());
		check(away.found() && away.distance() <= 1000 + 24, "1000 blocks off, a cave is at most that far (got " + away.distance() + ")");
		check(shape.column(away.nearest().getX(), away.nearest().getZ()).isOpen(), "the point found is in a cave");
		// Only x and z count: the finder knows nothing of height.
		check(here.nearest().getY() > -64, "a cave point's y is the cave floor");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void tendrilPathReachesForTheCave(TestContext ctx) {
		BlockPos start = new BlockPos(1000, 64, -2000);
		for (int i = 0; i < 16; i++) {
			double a = i * Math.PI / 8;
			double dx = Math.cos(a), dz = Math.sin(a);
			List<BlockPos> path = SporeTendril.path(start.add(i * 37, 0, i * 11), dx, dz, i * 7919L, 12);
			BlockPos s = path.get(0);
			check(path.size() == 12, "the tendril is 12 blocks long, got " + path.size());
			check(s.equals(start.add(i * 37, 0, i * 11).up()), "it starts right on top of the podzol");
			check(new HashSet<>(path).size() == path.size(), "it never passes through itself");
			for (int j = 1; j < path.size(); j++) {
				check(path.get(j).getManhattanDistance(path.get(j - 1)) == 1, "each block touches the last by a face: " + path);
			}
			BlockPos tip = path.get(path.size() - 1);
			double ox = tip.getX() - s.getX(), oz = tip.getZ() - s.getZ();
			double reach = Math.sqrt(ox * ox + oz * oz);
			double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, (ox * dx + oz * dz) / reach))));
			check(reach >= 4, "it reaches well out along the ground (" + reach + ")");
			check(angle < 30, "its tip lies towards the cave (off by " + angle + "°)");
			check(tip.getY() > s.getY() && tip.getY() - s.getY() <= 5, "it ends a little above the ground, " + (tip.getY() - s.getY()) + " up");
			int top = path.stream().mapToInt(BlockPos::getY).max().getAsInt();
			check(top - s.getY() >= 3, "it rears up out of the ground first");
		}
		ctx.complete();
	}

	/** Spores in a pocket grow when a cave is near; used on podzol they grow a tendril towards it. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 160)
	public void sporesGrowAndReachFromPodzol(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		for (BlockPos p : BlockPos.iterate(0, 1, 0, 7, 7, 7)) {
			ctx.setBlockState(p, Blocks.AIR);
		}
		BlockPos podzol = ctx.getAbsolutePos(new BlockPos(1, 1, 4));
		ctx.setBlockState(new BlockPos(1, 1, 4), Blocks.PODZOL);
		// A cave 300 blocks east of the podzol (only x and z count).
		BlockPos cave = podzol.add(300, -80, 0);
		DryCaveFinder.install(world, new DryCaveFinder((tx, tz) ->
				Math.floorDiv(cave.getX(), DryCaveFinder.TILE) == tx && Math.floorDiv(cave.getZ(), DryCaveFinder.TILE) == tz ? List.of(cave) : List.of()));
		FrostboundConfig.LocatorOptions options = Locators.options();
		int length = options.tendrilLength;
		options.tendrilLength = 7;

		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		player.refreshPositionAndAngles(podzol.getX() + 0.5, podzol.getY() + 1, podzol.getZ() + 0.5, 0, 0);
		ItemStack spores = new ItemStack(Locators.WAYWARD_SPORES);
		player.setStackInHand(Hand.MAIN_HAND, spores);
		player.age = 0;
		spores.inventoryTick(world, player, 0, true); // asks; the finder looks on its own thread
		ctx.runAtTick(10, () -> {
			player.age = 20;
			spores.inventoryTick(world, player, 0, true);
			check(WaywardSporesItem.growth(spores) == 4, "300 blocks from a cave the spores are at stage 4, got " + WaywardSporesItem.growth(spores));
			spores.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(podzol).add(0, 0.5, 0), Direction.UP, podzol, false)));
			check(player.getItemCooldownManager().isCoolingDown(Locators.WAYWARD_SPORES), "the spores rest after growing a tendril");
		});
		ctx.runAtTick(110, () -> {
			options.tendrilLength = length;
			DryCaveFinder.install(world, null);
			check(world.getBlockState(podzol.up()).isOf(Blocks.MUSHROOM_STEM), "the tendril grows straight up out of the podzol");
			List<BlockPos> path = SporeTendril.path(podzol, 1, 0, podzol.asLong(), 7);
			BlockPos tip = path.get(path.size() - 1);
			check(world.getBlockState(tip).isOf(Blocks.RED_MUSHROOM_BLOCK), "its tip is a red cap, at " + ctx.getRelativePos(tip));
			check(tip.getX() > podzol.getX(), "it reaches east, towards the cave");
			for (BlockPos p : path) {
				var state = world.getBlockState(p);
				check(state.isOf(Blocks.MUSHROOM_STEM) || state.isOf(Blocks.BROWN_MUSHROOM_BLOCK) || state.isOf(Blocks.RED_MUSHROOM_BLOCK),
						"the tendril is mushroom all the way, not " + state + " at " + ctx.getRelativePos(p));
			}
			ctx.complete();
		});
	}

	// ---- Bone Compass ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void boneCompassRecipe(TestContext ctx) {
		ItemStack e = ItemStack.EMPTY, block = new ItemStack(Items.BONE_BLOCK), bone = new ItemStack(Items.BONE);
		ItemStack out = craft(ctx, List.of(e, block, e, bone, new ItemStack(Items.COMPASS), bone, e, block, e));
		check(out.isOf(Locators.BONE_COMPASS), "bone blocks above and below, bones either side and a compass make a Bone Compass, got " + out);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void boneHungerTooltipText(TestContext ctx) {
		Passive passive = Locators.BONE_HUNGER_PASSIVE;
		check(passive.title().getString().equals("Bone Hunger"), "title should read Bone Hunger, got " + passive.title().getString());
		ItemStack compass = new ItemStack(Locators.BONE_COMPASS);
		check(passive.appliesTo(compass), "the compass has Bone Hunger");
		FrostboundConfig.LocatorOptions c = Locators.options();
		String expected = "Points to the nearest uncleared den.\nBites for " + Passive.number(c.compassDamage / 2.0) + "❤ every "
				+ Passive.number(c.compassDamageIntervalTicks / 20.0) + "s while held.\nCrumbles when its den is cleared.\nRight now: Searching";
		check(passive.description(compass).getString().equals(expected), "description should be \"" + expected + "\", got \"" + passive.description(compass).getString() + "\"");
		compass.set(Locators.DEN_TARGET, GlobalPos.create(ctx.getWorld().getRegistryKey(), BlockPos.ORIGIN));
		check(passive.description(compass).getString().endsWith("Right now: Bound to a den"), "once bound it says so");
		ctx.complete();
	}

	/** Dens on a line east: the nearest wins, a cleared one is passed over for the next, a start with no den is skipped, none in reach is none. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void denSearchSkipsClearedDens(TestContext ctx) {
		Set<BlockPos> cleared = new HashSet<>();
		Set<ChunkPos> empty = new HashSet<>();
		List<ChunkPos> starts = List.of(new ChunkPos(40, 0), new ChunkPos(10, 0), new ChunkPos(-30, 0), new ChunkPos(20, 0));
		DenSearch.DenList dens = new DenSearch.DenList() {
			@Override
			public List<ChunkPos> starts() {
				return starts;
			}

			@Override
			public BlockPos center(ChunkPos start) {
				// Each den moved 20 blocks south of its chunk to find level ground.
				return empty.contains(start) ? null : new BlockPos(start.getCenterX(), 70, start.getCenterZ() + 20);
			}

			@Override
			public boolean isCleared(BlockPos center) {
				return cleared.contains(center);
			}
		};
		BlockPos from = new BlockPos(8, 70, 8);
		BlockPos first = new DenSearch(dens, from, 100000).runNow();
		check(first != null && first.getX() == 168 && first.getZ() == 28, "the nearest den is chunk 10's, moved to 168, 28; got " + first);
		cleared.add(new BlockPos(168, 70, 28));
		BlockPos second = new DenSearch(dens, from, 100000).runNow();
		check(second != null && second.getX() == 328, "a cleared den is passed over for the next nearest (chunk 20's), got " + second);
		empty.add(new ChunkPos(20, 0));
		BlockPos third = new DenSearch(dens, from, 100000).runNow();
		check(third != null && third.getX() == -472, "a start with no den is skipped too, got " + third);
		DenSearch none = new DenSearch(dens, from, 400);
		check(none.runNow() == null && none.isDone(), "none in reach (400 blocks): none, and the search ends");
		ctx.complete();
	}

	// ---- Where dens go ----

	private static DenRingsPlacement denRings(TestContext ctx) {
		var set = ctx.getWorld().getRegistryManager().get(RegistryKeys.STRUCTURE_SET).get(Frostbound.id("wolf_dens"));
		check(set != null && set.placement() instanceof DenRingsPlacement, "wolf dens are placed in rings round spawn");
		return (DenRingsPlacement) set.placement();
	}

	/** Which band a den this far from spawn is in: 0 for under 1000 blocks, then one a thousand. */
	private static int band(double d) {
		return d < 1000 ? 0 : (int) ((d - 1000) / 1000) + 1;
	}

	/** One den 500-1000 blocks from spawn, two 1000-2000 out, then four in every 1000 blocks, spread round each band. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void densSitInRingsRoundSpawn(TestContext ctx) {
		DenRingsPlacement rings = denRings(ctx);
		int cx = 137, cz = -251;
		for (long seed : new long[] {12345L, 1L, -987654321L}) {
			List<ChunkPos> dens = rings.layout(cx, cz, seed, (x, z) -> true);
			int[] perBand = new int[rings.rings() + 2];
			double nearest = Double.MAX_VALUE;
			for (ChunkPos den : dens) {
				double d = Math.hypot(den.getCenterX() - cx, den.getCenterZ() - cz);
				nearest = Math.min(nearest, d);
				// Even after the den shifts to level ground it stays in its band.
				check(d - WolfDenStructure.MAX_SHIFT - 12 >= 500, "no den closer than 500 blocks to spawn, even shifted (" + d + ")");
				perBand[band(d)]++;
			}
			check(nearest + WolfDenStructure.MAX_SHIFT + 12 <= 1000, "the nearest den is within 1000 blocks of spawn, even shifted (" + nearest + ")");
			check(perBand[0] == 1, "one den 500-1000 blocks out, got " + perBand[0]);
			check(perBand[1] == 2, "two 1000-2000 out, got " + perBand[1]);
			for (int b = 2; b < rings.rings(); b++) {
				check(perBand[b] == 4, "four " + (1000 * b) + "-" + (1000 * (b + 1)) + " out, got " + perBand[b]);
			}
			check(dens.size() == 1 + 2 + 4 * (rings.rings() - 2), "every band's dens and no more, got " + dens.size());
			check(new HashSet<>(dens).size() == dens.size(), "no two dens in one chunk");
			check(rings.layout(cx, cz, seed, (x, z) -> true).equals(dens), "the same seed gives the same dens");
			// Spread round their band: two in one band are never close.
			for (ChunkPos a : dens) {
				for (ChunkPos b : dens) {
					double da = Math.hypot(a.getCenterX() - cx, a.getCenterZ() - cz), db = Math.hypot(b.getCenterX() - cx, b.getCenterZ() - cz);
					if (a != b && band(da) == band(db)) {
						double gap = Math.hypot(a.getCenterX() - b.getCenterX(), a.getCenterZ() - b.getCenterZ());
						check(gap > 500, "dens in one band are spread out, these are " + gap + " apart: " + a + ", " + b);
					}
				}
			}
		}
		// Biomes: with only the east good, dens go east where their slot reaches it.
		List<ChunkPos> east = rings.layout(0, 0, 12345L, (x, z) -> x > 0);
		long good = east.stream().filter(c -> c.getCenterX() > 0).count();
		long anyway = rings.layout(0, 0, 12345L, (x, z) -> true).stream().filter(c -> c.getCenterX() > 0).count();
		check(good > anyway, "dens move towards a good biome when their spot isn't one (" + good + " east against " + anyway + ")");
		ctx.complete();
	}

	/**
	 * Real Overworld noise and terrain (seed 12345): the dens round the spawn point vanilla picks, and the first seven
	 * (the first three bands) each find level ground above sea level in a den biome, so each is really built.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 600)
	public void firstDensAreRealInRealTerrain(TestContext ctx) {
		var registries = ctx.getWorld().getRegistryManager();
		MultiNoiseBiomeSource source = MultiNoiseBiomeSource.create(registries
				.get(RegistryKeys.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).entryOf(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		var settings = registries.get(RegistryKeys.CHUNK_GENERATOR_SETTINGS).getEntry(ChunkGeneratorSettings.OVERWORLD).orElseThrow();
		NoiseConfig noise = NoiseConfig.create(settings.value(), registries.getWrapperOrThrow(RegistryKeys.NOISE_PARAMETERS), 12345L);
		NoiseChunkGenerator generator = new NoiseChunkGenerator(source, settings);
		DenRingsPlacement rings = denRings(ctx);
		BlockPos spawn = noise.getMultiNoiseSampler().findBestSpawnPosition();
		List<ChunkPos> dens = rings.positions(noise, source, 12345L);
		var structure = registries.get(RegistryKeys.STRUCTURE).getEntry(WolfDens.WOLF_DEN).orElseThrow().value();
		var biomeTag = structure.getValidBiomes();
		StringBuilder log = new StringBuilder();
		for (int i = 0; i < 7; i++) {
			ChunkPos den = dens.get(i);
			var context = new net.minecraft.world.gen.structure.Structure.Context(registries, generator, source, noise,
					ctx.getWorld().getStructureTemplateManager(), 12345L, den, ctx.getWorld(), biomeTag::contains);
			var spot = WolfDenStructure.findSpot(context, den.getCenterX(), den.getCenterZ());
			if (spot.isEmpty()) {
				StringBuilder why = new StringBuilder();
				for (int dz = -96; dz <= 96; dz += 32) {
					why.append("\n");
					for (int dx = -96; dx <= 96; dx += 32) {
						int x = den.getCenterX() + dx, z = den.getCenterZ() + dz;
						int h = generator.getHeightInGround(x, z, net.minecraft.world.Heightmap.Type.WORLD_SURFACE_WG, ctx.getWorld(), noise);
						var b = source.getBiome(x >> 2, h >> 2, z >> 2, noise.getMultiNoiseSampler());
						why.append(String.format("%4d%s ", h, biomeTag.contains(b) ? "+" : "-")).append(b.getKey().map(k -> k.getValue().getPath()).orElse("?")).append(" ");
					}
				}
				Frostbound.LOGGER.info("Den {} at {}: heights and biomes round it (+ a den biome):{}", i, den, why);
			}
			check(spot.isPresent(), "den " + i + " at " + den + " finds level ground in a den biome");
			BlockPos at = spot.get();
			double d = Math.hypot(at.getX() - spawn.getX(), at.getZ() - spawn.getZ());
			log.append(String.format(" %d: %.0f blocks out (moved %.0f), y %d;", i, d,
					Math.hypot(at.getX() - den.getCenterX(), at.getZ() - den.getCenterZ()), at.getY()));
			if (i == 0) {
				check(d >= 500 && d <= 1000, "the first den is 500-1000 blocks from spawn, got " + d);
			}
		}
		Frostbound.LOGGER.info("Wolf dens round spawn {} (seed 12345):{}", spawn, log);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void killingADenAlphaClearsTheDen(TestContext ctx) {
		BlockPos den = ctx.getAbsolutePos(new BlockPos(4, 1, 4));
		ClearedDens dens = ClearedDens.get(ctx.getWorld());
		dens.forget(den);
		AlphaWolfEntity alpha = ctx.spawnEntity(AlphaWolves.ALPHA_WOLF, 4, 2, 4);
		alpha.setDen(den, null);
		check(!dens.isCleared(den), "a den with a living Alpha isn't cleared");
		alpha.kill();
		check(dens.isCleared(den), "killing its Alpha clears the den");
		check(dens.isCleared(new ChunkPos(den)), "the den is known by its chunk");
		dens.forget(den);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void boneCompassGnawsAndCrumbles(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos den = new BlockPos(-123456, 0, 654321);
		ClearedDens.get(world).forget(den);
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		player.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		ItemStack compass = new ItemStack(Locators.BONE_COMPASS);
		compass.set(Locators.DEN_TARGET, GlobalPos.create(world.getRegistryKey(), den));
		player.setStackInHand(Hand.MAIN_HAND, compass);
		int interval = Locators.options().compassDamageIntervalTicks;
		float before = player.getHealth();
		player.age = interval * 7;
		compass.inventoryTick(world, player, 0, true);
		check(Math.abs(before - player.getHealth() - Locators.options().compassDamage) < 0.01f,
				"held, it bites for " + Locators.options().compassDamage + " through armour, took " + (before - player.getHealth()));
		player.hurtTime = 0;
		player.timeUntilRegen = 0;
		before = player.getHealth();
		player.age = interval * 7 + 1;
		compass.inventoryTick(world, player, 0, true);
		check(player.getHealth() == before, "only every " + interval + " ticks");
		ItemStack pocketed = compass.copy();
		player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
		player.getInventory().setStack(9, pocketed);
		player.age = interval * 8;
		player.timeUntilRegen = 0;
		pocketed.inventoryTick(world, player, 9, false);
		check(player.getHealth() == before, "in a pocket it doesn't bite");

		ClearedDens.get(world).clear(den);
		pocketed.inventoryTick(world, player, 9, false);
		check(pocketed.isEmpty(), "once its den is cleared the compass crumbles");
		ClearedDens.get(world).forget(den);
		ctx.complete();
	}

	// ---- Helpers ----

	private static ItemStack craft(TestContext ctx, List<ItemStack> stacks) {
		CraftingRecipeInput input = CraftingRecipeInput.create(3, 3, stacks);
		return ctx.getWorld().getRecipeManager().getFirstMatch(RecipeType.CRAFTING, input, ctx.getWorld())
				.map(entry -> entry.value().craft(input, ctx.getWorld().getRegistryManager()))
				.orElse(ItemStack.EMPTY);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
