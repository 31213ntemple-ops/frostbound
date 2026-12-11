package com.frostbound.test;

import com.frostbound.Frostbound;
import com.frostbound.altar.AncientAltar;
import com.frostbound.altar.Proficiency;
import com.frostbound.altar.Rites;
import com.frostbound.livingtrees.LivingTreeShape;
import com.frostbound.materials.Materials;
import com.frostbound.wetcaves.WetCaveWeather;
import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.gen.WetCavePiece;
import com.frostbound.wetcaves.gen.WetCavernShape;
import com.frostbound.wetcaves.monolith.MonolithShape;
import com.frostbound.wetcaves.monolith.Monoliths;
import com.frostbound.wetcaves.monolith.PiglinCommanderEntity;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.List;
import java.util.Map;

/**
 * The Wet Forested Caves' world: where the caves are and their shape ({@link WetCavernShape}: one landmark layout a
 * cave, three trees, one or two monoliths and an altar, apart and with room under the roof; jungle round the
 * monoliths), the monolith ({@link MonolithShape}: its gold, chest, gate and commanders), the weather's cycle, the
 * rites and the trees' pool ({@link Rites}), the loot tables and the advancement line. The GameTest world is flat, so
 * the shape is checked with a made-up climate (wet everywhere) and the monolith is built in the sky.
 */
public class WetCaveWorldTests implements FabricGameTest {
	private static WetCavernShape shape() {
		return new WetCavernShape(1234L, new WetCavernShape.Climate() {
			@Override
			public boolean wet(int x, int y, int z) {
				return true;
			}

			@Override
			public boolean dry(int x, int y, int z) {
				return false;
			}
		}, 768);
	}

	/** Every cave: 3 trees, 1–2 monoliths, 1 altar, all inside it, far enough apart, on flat ground with room overhead. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void everyCaveHasItsLandmarks(TestContext ctx) {
		WetCavernShape shape = shape();
		int caves = 0;
		for (int rx = -4; rx <= 4; rx++) {
			for (int rz = -4; rz <= 4; rz++) {
				WetCavernShape.Cave cave = shape.caveOfRegion(rx, rz);
				check(cave != null, "with the climate wet everywhere, every region has a cave");
				caves++;
				WetCavernShape.Layout layout = cave.layout();
				check(layout.of(WetCavernShape.Kind.TREE).size() == 3, "three living trees");
				int monoliths = layout.of(WetCavernShape.Kind.MONOLITH).size();
				check(monoliths >= 1 && monoliths <= 2, "one or two monoliths (" + monoliths + ")");
				check(layout.of(WetCavernShape.Kind.ALTAR).size() == 1, "one altar");
				List<WetCavernShape.Landmark> all = layout.landmarks();
				for (int i = 0; i < all.size(); i++) {
					WetCavernShape.Landmark a = all.get(i);
					WetCavernShape.Column c = WetCavernShape.column(cave, a.x(), a.z());
					check(c.open(), a.kind() + " stands inside its cave");
					check(c.edge() < WetCavernShape.SLOPE_START - 0.05, a.kind() + " on the flat, not the slopes (" + c.edge() + ")");
					check(c.floor() == cave.floorY(), a.kind() + " on the level floor");
					int needs = switch (a.kind()) {
						case TREE -> 38;
						case MONOLITH -> 14;
						case ALTAR -> 9;
					};
					check(c.room() >= needs, a.kind() + " has room under the roof (" + c.room() + ")");
					for (int j = i + 1; j < all.size(); j++) {
						WetCavernShape.Landmark b = all.get(j);
						double apart = Math.hypot(a.x() - b.x(), a.z() - b.z());
						check(apart >= a.clear() + b.clear(), a.kind() + " and " + b.kind() + " keep apart (" + apart + ")");
					}
					check(Math.abs((a.x() >> 4) - (cave.x() >> 4)) <= 6 && Math.abs((a.z() >> 4) - (cave.z() >> 4)) <= 6,
							"within reach of the structure's start chunk");
				}
				for (WetCavernShape.Landmark m : layout.of(WetCavernShape.Kind.MONOLITH)) {
					check(WetCavernShape.isJungle(cave, m.x() + 20, m.z()) && WetCavernShape.isJungle(cave, m.x(), m.z() - 20),
							"jungle grows round a monolith");
				}
				for (WetCavernShape.Landmark t : layout.of(WetCavernShape.Kind.TREE)) {
					boolean nearMonolith = layout.of(WetCavernShape.Kind.MONOLITH).stream()
							.anyMatch(m -> Math.hypot(m.x() - t.x(), m.z() - t.z()) < WetCavernShape.JUNGLE_RADIUS + 6);
					check(nearMonolith || !WetCavernShape.isJungle(cave, t.x(), t.z()), "dark oak round the trees, away from the monoliths");
				}
				// The same cave every time it's asked (any order, any thread).
				WetCavernShape.Cave again = shape().caveOfRegion(rx, rz);
				check(again.x() == cave.x() && again.z() == cave.z() && again.layout().equals(cave.layout()), "the same cave from a fresh shape");
			}
		}
		check(caves == 81, "81 caves");
		ctx.complete();
	}

	/** The biome is the cave: open columns from under the floor to over the roof, nothing in the rock round it. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void theBiomeIsTheCave(TestContext ctx) {
		WetCavernShape shape = shape();
		WetCavernShape.Cave cave = shape.caveOfRegion(0, 0);
		int bx = cave.x() >> 2, bz = cave.z() >> 2;
		WetCavernShape.Column middle = WetCavernShape.column(cave, cave.x(), cave.z());
		check(shape.keeps(bx, (middle.floor() + 4) >> 2, bz), "the air over the floor is the biome");
		check(!shape.keeps(bx, (middle.ceiling() + 40) >> 2, bz), "high over the roof isn't");
		int out = (cave.x() + cave.radius() + 30) >> 2;
		check(!shape.keeps(out, (middle.floor() + 4) >> 2, bz), "the rock outside the cave isn't");
		check(middle.room() >= WetCavernShape.DOME - 5, "the dome is high in the middle (" + middle.room() + ")");
		WetCavernShape.Column edge = WetCavernShape.column(cave, cave.x() + (int) (cave.radiusTowards(1, 0) * 0.95), cave.z());
		check(!edge.open() || edge.floor() > middle.floor() && edge.room() < middle.room(), "the floor climbs and the roof comes down at the edge");
		ctx.complete();
	}

	/** A monolith: 3–4 gold blocks and a chest in the vault, a gate towards the cave's middle, the tower into the roof, its commanders. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 300)
	public void theMonolith(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		MonolithShape shape = MonolithShape.generate(77L, Direction.SOUTH, 16);
		check(same(shape, MonolithShape.generate(77L, Direction.SOUTH, 16)), "the same seed builds the same monolith");
		int gold = shape.hoard().size();
		check(gold >= 3 && gold <= 4, "3 or 4 gold blocks (" + gold + ")");
		check(shape.get(shape.chest).isOf(Blocks.CHEST), "a chest in the vault");
		check(shape.get(new BlockPos(0, 16 + MonolithShape.INTO_ROOF, 0)) != null, "the tower runs up into the roof");
		BlockPos gate = BlockPos.ORIGIN.offset(Direction.SOUTH, MonolithShape.WALL).up(2);
		check(shape.get(gate) != null && shape.get(gate).isAir(), "the gate faces the cave's middle");
		check(!shape.get(BlockPos.ORIGIN.offset(Direction.NORTH, MonolithShape.WALL).up(2)).isAir(), "the wall is whole round the back");
		check(shape.get(new BlockPos(6, 0, 0)).isOf(Blocks.MAGMA_BLOCK), "a magma courtyard");

		BlockPos floor = ctx.getAbsolutePos(BlockPos.ORIGIN).add(0, 40, 9000);
		WolfDenTests.forceLoad(world, floor, 20);
		for (BlockPos p : BlockPos.iterate(floor.add(-14, -5, -14), floor.add(14, 22, 14))) {
			world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
		}
		// The far spot is built (and its commanders spawned) only once its chunks tick entities, then checked 20 ticks on.
		int[] placedAt = {-1};
		int[] tick = {0};
		ctx.runAtEveryTick(() -> {
			tick[0]++;
			if (placedAt[0] < 0) {
				for (int dx = -16; dx <= 16; dx += 16) {
					for (int dz = -16; dz <= 16; dz += 16) {
						if (!world.shouldTickEntity(floor.add(dx, 0, dz))) {
							return;
						}
					}
				}
				world.getEntitiesByClass(PiglinCommanderEntity.class, new Box(floor).expand(30), e -> true).forEach(e -> e.discard());
				WetCavePiece.placeMonolith(world, floor, shape, BlockBox.infinite(), Random.create(5));
				placedAt[0] = tick[0];
				return;
			}
			if (tick[0] - placedAt[0] != 20) {
				return;
			}
			check(world.getBlockState(floor.add(shape.chest)).isOf(Blocks.CHEST)
					&& world.getBlockEntity(floor.add(shape.chest)) instanceof ChestBlockEntity chest
					&& Monoliths.CHEST_LOOT.equals(chest.getLootTable()), "the chest has the monolith's loot");
			check(shape.hoard().stream().allMatch(p -> world.getBlockState(floor.add(p)).isOf(Blocks.GOLD_BLOCK)), "the gold is placed");
			List<PiglinCommanderEntity> commanders = world.getEntitiesByClass(PiglinCommanderEntity.class, new Box(floor).expand(20), e -> true);
			check(commanders.size() >= 1 && commanders.size() <= 2, "one or two commanders hold it (" + commanders.size() + ")");
			check(commanders.stream().allMatch(c -> c.isPersistent() && c.getPositionTarget().isWithinDistance(floor, 2)),
					"they stay, and keep to their monolith");
			commanders.forEach(c -> c.discard());
			ctx.complete();
		});
	}

	/** Clear → cloudy → rain or clear; rain thins to cloud, then clears. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void theWeatherTurns(TestContext ctx) {
		var options = WetCaves.options();
		int[] saved = {options.clearMinTicks, options.clearMaxTicks, options.cloudMinTicks, options.cloudMaxTicks, options.rainMinTicks, options.rainMaxTicks};
		double chance = options.rainChance;
		try {
			options.clearMinTicks = options.clearMaxTicks = 3;
			options.cloudMinTicks = options.cloudMaxTicks = 4;
			options.rainMinTicks = options.rainMaxTicks = 6;
			options.rainChance = 1.0;
			WetCaveWeather weather = new WetCaveWeather();
			Random random = Random.create(1);
			weather.set(WetCaveWeather.Phase.CLEAR, random);
			check(run(weather, random, 10) == WetCaveWeather.Phase.CLOUDY, "clear turns cloudy");
			check(run(weather, random, 10) == WetCaveWeather.Phase.RAIN, "cloud turns to rain (rainChance 1)");
			check(run(weather, random, 10) == WetCaveWeather.Phase.CLOUDY && weather.afterRain(), "rain thins to cloud");
			check(run(weather, random, 10) == WetCaveWeather.Phase.CLEAR, "which clears");
			options.rainChance = 0.0;
			run(weather, random, 10);
			check(run(weather, random, 10) == WetCaveWeather.Phase.CLEAR, "with rainChance 0, cloud just clears");
		} finally {
			options.clearMinTicks = saved[0];
			options.clearMaxTicks = saved[1];
			options.cloudMinTicks = saved[2];
			options.cloudMaxTicks = saved[3];
			options.rainMinTicks = saved[4];
			options.rainMaxTicks = saved[5];
			options.rainChance = chance;
		}
		ctx.complete();
	}

	private static WetCaveWeather.Phase run(WetCaveWeather weather, Random random, int max) {
		for (int i = 0; i < max; i++) {
			if (weather.tick(random)) {
				return weather.phase();
			}
		}
		return null;
	}

	/**
	 * The trees' pool: what the player's levels unlock, the lower levels more common; Lure raises a mob's weight. Rites
	 * cost residue, wood and the mob's own drop, rising by rank; raised at the altar with it all in the inventory.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void ritesAndThePool(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		Identifier forestling = Frostbound.id("forestling"), exalted = Frostbound.id("exalted_cryptid");
		var trees = com.frostbound.config.FrostboundConfig.get().livingTrees;
		Map<String, Integer> extras = trees.woodSpawnPool;
		trees.woodSpawnPool = Map.of();
		try {
			pool(ctx, player, forestling, exalted);
		} finally {
			trees.woodSpawnPool = extras;
		}
		ctx.complete();
	}

	private static void pool(TestContext ctx, ServerPlayerEntity player, Identifier forestling, Identifier exalted) {
		ServerWorld world = ctx.getWorld();
		Map<EntityType<?>, Double> start = Rites.pool(player);
		check(start.size() == 3 && start.containsKey(WetCaves.OVERGROWN_ZOMBIE) && start.containsKey(WetCaves.RECLAIMED_SKELETON)
				&& start.containsKey(WetCaves.FORESTLING), "level 0 wakes the zombie, skeleton and forestling: " + start.keySet());
		Proficiency.set(player, 3);
		Map<EntityType<?>, Double> all = Rites.pool(player);
		check(all.size() == 8, "level 3 wakes all eight: " + all.keySet());
		check(all.get(WetCaves.OVERGROWN_ZOMBIE) > all.get(WetCaves.CRYPTIC_HUSK) && all.get(WetCaves.CRYPTIC_HUSK) > all.get(WetCaves.ANCIENT_DISCIPLE)
				&& all.get(WetCaves.ANCIENT_DISCIPLE) > all.get(WetCaves.EXALTED_CRYPTID), "the lower levels are always more common");
		check(Rites.unlocked(player).contains(exalted), "the Exalted Cryptid is unlocked at 3");

		List<Proficiency.Requirement> two = Rites.cost(forestling, 2);
		check(two.stream().anyMatch(r -> r.item() == WetCaves.RITUAL_RESIDUE && r.count() == 2)
				&& two.stream().anyMatch(r -> r.item() == Materials.LIVING_WOOD_ITEM && r.count() == 64)
				&& two.stream().anyMatch(r -> r.item() == WetCaves.ENCHANTED_VINES && r.count() == 8), "rank 2 of a forestling rite: " + two);
		check(Rites.cost(exalted, 1).stream().anyMatch(r -> r.item() == Materials.ANCIENT_FRAGMENT), "others ask for fragments");
		check(Rites.cost(forestling, Rites.options().maxRiteRank + 1).isEmpty(), "nothing past the top rank");

		BlockPos altar = ctx.getAbsolutePos(new BlockPos(2, 1, 2));
		world.setBlockState(altar, AncientAltar.ANCIENT_ALTAR.getDefaultState());
		player.refreshPositionAndAngles(altar.getX() + 0.5, altar.getY(), altar.getZ() - 2.5, 0, 0);
		check(!Rites.raise(player, altar, forestling, Rites.Kind.LURE), "no rite without the cost");
		player.getInventory().insertStack(new ItemStack(WetCaves.RITUAL_RESIDUE, 3));
		player.getInventory().insertStack(new ItemStack(Materials.LIVING_WOOD_ITEM, 64));
		player.getInventory().insertStack(new ItemStack(WetCaves.ENCHANTED_VINES, 12));
		double before = Rites.pool(player).get(WetCaves.FORESTLING);
		check(Rites.raise(player, altar, forestling, Rites.Kind.LURE), "Lure I raised");
		check(Rites.rank(player, Rites.Kind.LURE, forestling) == 1 && player.getInventory().count(WetCaves.RITUAL_RESIDUE) == 2
				&& player.getInventory().count(Materials.LIVING_WOOD_ITEM) == 32 && player.getInventory().count(WetCaves.ENCHANTED_VINES) == 8,
				"rank 1, its cost taken");
		check(Rites.pool(player).get(WetCaves.FORESTLING) > before, "the forestling wakes more often");
		check(Rites.raise(player, altar, forestling, Rites.Kind.BOUNTY), "Bounty I too");
		check(Rites.rank(player, Rites.Kind.BOUNTY, WetCaves.FORESTLING) == 1, "the bounty rank reads by type (for the loot condition)");
		Proficiency.set(player, 0);
		player.getInventory().insertStack(new ItemStack(WetCaves.RITUAL_RESIDUE, 3));
		player.getInventory().insertStack(new ItemStack(Materials.LIVING_WOOD_ITEM, 64));
		player.getInventory().insertStack(new ItemStack(Materials.ANCIENT_FRAGMENT, 8));
		check(!Rites.raise(player, altar, exalted, Rites.Kind.LURE), "no rite for a mob not yet unlocked");
		check(Rites.residueFor(1) == 3 && Rites.residueFor(2) == 4 && Rites.residueFor(3) == 5, "residue: 3, 4, 5 a level");
	}

	/** Every new loot table loads and has something in it. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void lootTablesLoad(TestContext ctx) {
		var registries = ctx.getWorld().getServer().getReloadableRegistries();
		for (String name : List.of("entities/overgrown_zombie", "entities/reclaimed_skeleton", "entities/forestling", "entities/cryptic_husk",
				"entities/archaic_cryptid", "entities/son_of_the_forest", "entities/ancient_disciple", "entities/exalted_cryptid",
				"entities/piglin_commander", "chests/monolith")) {
			LootTable table = registries.getLootTable(RegistryKey.of(RegistryKeys.LOOT_TABLE, Frostbound.id(name)));
			check(table != LootTable.EMPTY, name + " loads");
		}
		ctx.complete();
	}

	/** The Wet Forested Caves' line on the Frostbound tab. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void wetCavesAdvancements(TestContext ctx) {
		var loader = ctx.getWorld().getServer().getAdvancementLoader();
		for (String name : List.of("enter", "living_wood", "awaken", "proficiency", "rite", "duplex_crystal", "exalted_cryptid", "piglin_commander",
				"spiked_gloves")) {
			AdvancementEntry entry = loader.get(Frostbound.id("frostbound/wet_caves/" + name));
			check(entry != null && entry.value().parent().isPresent(), "the Wet Forested Caves line has " + name);
		}
		ctx.complete();
	}

	/** The cave's landmarks fit what goes there: a tree's crown under the dome. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void treesFitUnderTheRoof(TestContext ctx) {
		WetCavernShape.Cave cave = shape().caveOfRegion(1, -1);
		for (WetCavernShape.Landmark tree : cave.layout().of(WetCavernShape.Kind.TREE)) {
			LivingTreeShape shape = WetCavePiece.tree(tree.seed());
			int top = shape.bounds.getMaxY() + 1;
			for (int dx = shape.bounds.getMinX(); dx <= shape.bounds.getMaxX(); dx += 3) {
				for (int dz = shape.bounds.getMinZ(); dz <= shape.bounds.getMaxZ(); dz += 3) {
					WetCavernShape.Column c = WetCavernShape.column(cave, tree.x() + dx, tree.z() + dz);
					check(c.open(), "the tree's spread stays inside the cave");
				}
			}
			WetCavernShape.Column middle = WetCavernShape.column(cave, tree.x(), tree.z());
			check(middle.room() > top + 1, "the tree (" + top + " tall) fits under the roof (" + middle.room() + ")");
		}
		ctx.complete();
	}

	private static boolean same(MonolithShape a, MonolithShape b) {
		boolean[] same = {true};
		a.forEach((pos, state) -> same[0] &= state.equals(b.get(pos)));
		return same[0];
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
