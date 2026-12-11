package com.frostbound.test;

import com.frostbound.altar.AltarSite;
import com.frostbound.altar.AncientAltar;
import com.frostbound.altar.AncientAltarBlock;
import com.frostbound.livingtrees.LivingTrees;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import com.frostbound.altar.AltarIcons;
import com.frostbound.altar.AltarOfferings;
import com.frostbound.altar.AncientAltarBlockEntity;
import com.frostbound.altar.Proficiency;
import com.frostbound.materials.Materials;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Altar of the Ancients ({@link AncientAltar}): the pedestal (its name, unbreakable, taller than a block, facing
 * whichever way it's set), and its overgrown site ({@link AltarSite}): the same from the same seed, the pedestal on its
 * dais with room over it and the way in from the front open, the overgrowth there (moss, blue leaves that never decay,
 * pillars), and placed in the world with nothing left floating or unsupported. The offering: laying down, taking back,
 * making it, and the floating icons' layout and aim.
 */
public class AncientAltarTests implements FabricGameTest {
	private static final long[] SEEDS = {1L, 2L, 99L, -7L, 20261201L};

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void thePedestal(TestContext ctx) {
		BlockState altar = AncientAltar.ANCIENT_ALTAR.getDefaultState();
		check(Text.translatable("block.frostbound.ancient_altar").getString().equals("Altar of the Ancients"), "Altar of the Ancients");
		check(altar.getHardness(ctx.getWorld(), BlockPos.ORIGIN) < 0, "it can't be broken in survival");
		double top = altar.getOutlineShape(ctx.getWorld(), BlockPos.ORIGIN).getMax(Direction.Axis.Y);
		check(top > 1.2 && top <= 1.5, "a pedestal taller than a block (" + top + ")");
		for (Direction d : Direction.Type.HORIZONTAL) {
			check(altar.with(AncientAltarBlock.FACING, d).get(AncientAltarBlock.FACING) == d, "it faces " + d);
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void theSiteIsOvergrownRuins(TestContext ctx) {
		Set<Integer> sizes = new HashSet<>();
		for (long seed : SEEDS) {
			for (Direction facing : Direction.Type.HORIZONTAL) {
				AltarSite site = AltarSite.generate(seed, facing);
				String name = "seed " + seed + " facing " + facing;
				check(same(site, AltarSite.generate(seed, facing)), name + ": the same seed builds the same site");
				BlockState altar = site.get(AltarSite.ALTAR);
				check(altar != null && altar.isOf(AncientAltar.ANCIENT_ALTAR) && altar.get(AncientAltarBlock.FACING) == facing,
						name + ": the pedestal in the middle, facing " + facing);
				check(site.get(AltarSite.ALTAR.down()).isOf(Blocks.CHISELED_STONE_BRICKS), name + ": on the dais");
				for (int y = 1; y <= 2; y++) {
					BlockState over = site.get(AltarSite.ALTAR.up(y));
					check(over != null && over.isAir(), name + ": room over the pedestal");
				}
				// The way in: steps up the front, nothing standing between the rim and the steps.
				BlockPos step = BlockPos.ORIGIN.offset(facing, 2).up();
				check(site.get(step).isIn(net.minecraft.registry.tag.BlockTags.STAIRS), name + ": steps up the front");
				for (int out = 3; out <= 4; out++) {
					for (int y = 1; y <= 2; y++) {
						BlockState path = site.get(BlockPos.ORIGIN.offset(facing, out).up(y));
						check(path == null || path.isAir() || path.isOf(Blocks.MOSS_CARPET), name + ": the way in is open (" + out + " out)");
					}
				}
				List<BlockPos> floor = site.floor();
				sizes.add(floor.size());
				check(floor.size() >= 55, name + ": a floor 55+ blocks round the dais, has " + floor.size());
				List<BlockPos> leaves = site.positions(s -> s.isOf(LivingTrees.LIVING_LEAVES));
				check(leaves.size() >= 6, name + ": blue leaves (6+), has " + leaves.size());
				check(leaves.stream().allMatch(p -> site.get(p).get(LeavesBlock.PERSISTENT)), name + ": leaves that never decay");
				check(site.positions(s -> s.isOf(Blocks.MOSS_CARPET) || s.isOf(Blocks.MOSS_BLOCK)).size() >= 12, name + ": moss (12+)");
				check(site.positions(s -> s.isOf(Blocks.MOSSY_STONE_BRICKS)).size() >= 10, name + ": mossy old stone (10+)");
				long pillars = floor.stream().filter(p -> !p.equals(BlockPos.ORIGIN) && Math.max(Math.abs(p.getX()), Math.abs(p.getZ())) > 1
						&& site.get(p.up()) != null && site.get(p.up()).isIn(net.minecraft.registry.tag.BlockTags.STONE_BRICKS)
						&& site.get(p.up(2)) != null && !site.get(p.up(2)).isAir()).count();
				check(pillars >= 1, name + ": a pillar still standing");
			}
		}
		check(sizes.size() > 1, "different seeds give different floors");
		ctx.complete();
	}

	/** Placed in the world, every block of it is where it should be and stays: nothing floating or unsupported. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void placedWholeAndSupported(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos at = ctx.getAbsolutePos(new BlockPos(0, 1, 0)).add(0, 6, 7200);
		WolfDenTests.forceLoad(world, at, 16);
		for (BlockPos p : BlockPos.iterate(at.add(-10, -6, -10), at.add(10, AltarSite.HEADROOM + 2, 10))) {
			world.setBlockState(p, p.getY() < at.getY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
		}
		for (BlockPos p : BlockPos.iterate(at.add(-10, -1, -10), at.add(10, -1, 10))) {
			world.setBlockState(p, Blocks.GRASS_BLOCK.getDefaultState(), 2);
		}
		AltarSite site = AltarSite.generate(42L, Direction.EAST);
		AncientAltar.place(world, at, site, BlockBox.infinite());
		ctx.runAtTick(20, () -> {
			site.forEach((rel, state) -> {
				BlockPos p = at.add(rel);
				check(world.getBlockState(p).equals(state), "at " + rel + ": " + state + ", found " + world.getBlockState(p));
				check(state.canPlaceAt(world, p), state + " at " + rel + " can't stay there (nothing holding it)");
			});
			check(world.getBlockState(at.add(AltarSite.ALTAR)).get(AncientAltarBlock.FACING) == Direction.EAST, "facing east");
			site.forEach((rel, state) -> world.setBlockState(at.add(rel), Blocks.AIR.getDefaultState(), 2));
			ctx.complete();
		});
	}

	/**
	 * Offering: level 1 wants 48 living wood. Sneak-using with wood in hand lays down as much as is still wanted (the rest
	 * stays in hand), past that it has enough; it won't take what isn't wanted; aiming at the icon takes it all back;
	 * nothing from out of reach; the offering isn't made until it's all there, then it's used up and the level rises to
	 * 1, and level 2 wants more (wood and ancient fragments). What's laid is saved with the altar, per player. At the top
	 * level nothing more is wanted.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void offeringRaisesProficiency(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(2, 1, 2));
		world.setBlockState(pos, AncientAltar.ANCIENT_ALTAR.getDefaultState());
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 2.5, 0, 0);
		AncientAltarBlockEntity altar = (AncientAltarBlockEntity) world.getBlockEntity(pos);
		Item wood = Materials.LIVING_WOOD_ITEM;

		check(Proficiency.level(player) == 0, "you start at level 0");
		List<Proficiency.Requirement> one = Proficiency.requirements(0);
		check(one.size() == 1 && one.get(0).item() == wood && one.get(0).count() == 48, "level 1 wants 48 living wood: " + one);

		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(wood, 30));
		check(AltarOfferings.use(player, pos, null) == AltarOfferings.Use.OFFERED, "30 wood laid down");
		check(player.getMainHandStack().isEmpty() && altar.offered(player.getUuid(), wood) == 30, "all 30 from the hand");
		check(!AltarOfferings.offer(player, pos), "no offering with only 30 of 48 laid");
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(wood, 64));
		check(AltarOfferings.use(player, pos, null) == AltarOfferings.Use.OFFERED, "more wood laid");
		check(altar.offered(player.getUuid(), wood) == 48 && player.getMainHandStack().getCount() == 46, "only the 18 still wanted taken, 46 left in hand");
		check(AltarOfferings.use(player, pos, null) == AltarOfferings.Use.ENOUGH, "then it has enough");
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.DIRT, 5));
		check(AltarOfferings.use(player, pos, null) == AltarOfferings.Use.NOT_WANTED && player.getMainHandStack().getCount() == 5, "dirt isn't wanted");

		// Taken back, aiming at the icon, all 48.
		player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
		player.getInventory().clear();
		check(AltarOfferings.use(player, pos, wood) == AltarOfferings.Use.TOOK_BACK, "taken back");
		check(altar.offered(player.getUuid(), wood) == 0 && player.getInventory().count(wood) == 48, "all 48 back in the inventory");

		// Saved with the altar.
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(wood, 64));
		AltarOfferings.use(player, pos, null);
		AncientAltarBlockEntity copy = new AncientAltarBlockEntity(pos, world.getBlockState(pos));
		copy.read(altar.createNbt(world.getRegistryManager()), world.getRegistryManager());
		check(copy.offered(player.getUuid(), wood) == 48, "what's laid is saved with the altar");

		// Out of reach: nothing.
		player.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 12.5, 0, 0);
		check(AltarOfferings.use(player, pos, wood) == AltarOfferings.Use.OUT_OF_REACH && !AltarOfferings.offer(player, pos), "nothing from 12 blocks off");
		player.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 2.5, 0, 0);

		check(AltarOfferings.offer(player, pos), "the offering is made once it's all there");
		check(Proficiency.level(player) == 1 && altar.offered(player.getUuid(), wood) == 0, "level 1, the wood used up");
		check(player.getInventory().count(com.frostbound.wetcaves.WetCaves.RITUAL_RESIDUE) == com.frostbound.altar.Rites.residueFor(1)
				&& com.frostbound.altar.Rites.residueFor(1) > 0, "the level brings ritual residue");
		List<Proficiency.Requirement> two = Proficiency.requirements(1);
		check(two.stream().anyMatch(r -> r.item() == wood && r.count() > 48) && two.stream().anyMatch(r -> r.item() == Materials.ANCIENT_FRAGMENT),
				"level 2 wants more wood and ancient fragments: " + two);
		check(!AltarOfferings.offer(player, pos), "and nothing for level 2 is laid yet");

		Proficiency.set(player, Proficiency.maxLevel());
		check(Proficiency.requirements(Proficiency.level(player)).isEmpty() && !AltarOfferings.offer(player, pos), "nothing more at the top level");
		world.setBlockState(pos, Blocks.AIR.getDefaultState());
		ctx.complete();
	}

	/**
	 * Offerings over a stack: one sneak-use lays the held item down and the same item from the rest of the inventory, up
	 * to what's still wanted (128 wood for level 2 from three stacks, the rest left), never a renamed stack that isn't in
	 * hand. Uses from the client closer together than {@code altar.useCooldownTicks} are ignored, so a held or doubled
	 * click can't lay a stack down and take it straight back.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 60)
	public void layingTakesTheWholeOffering(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(2, 1, 2));
		world.setBlockState(pos, AncientAltar.ANCIENT_ALTAR.getDefaultState());
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 2.5, 0, 0);
		AncientAltarBlockEntity altar = (AncientAltarBlockEntity) world.getBlockEntity(pos);
		Item wood = Materials.LIVING_WOOD_ITEM;
		Proficiency.set(player, 1);
		int wanted = Proficiency.requirements(1).stream().filter(r -> r.item() == wood).findFirst().orElseThrow().count();
		check(wanted > 64, "level 2 wants more than a stack of wood: " + wanted);

		player.getInventory().clear();
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(wood, 64));
		player.getInventory().setStack(9, new ItemStack(wood, 64));
		player.getInventory().setStack(20, new ItemStack(wood, 64));
		ItemStack named = new ItemStack(wood, 64);
		named.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, Text.literal("Keepsake"));
		player.getInventory().setStack(3, named);
		check(AltarOfferings.use(player, pos, null) == AltarOfferings.Use.OFFERED, "laid down");
		check(altar.offered(player.getUuid(), wood) == wanted, "all " + wanted + " laid in one use, got " + altar.offered(player.getUuid(), wood));
		check(player.getMainHandStack().isEmpty(), "the hand's stack went first");
		check(player.getInventory().count(wood) == 64 * 4 - wanted, "the rest stays with you: " + player.getInventory().count(wood));
		check(player.getInventory().getStack(3).getCount() == 64, "a renamed stack isn't taken");
		check(AltarOfferings.use(player, pos, null) == AltarOfferings.Use.NOTHING && altar.offered(player.getUuid(), wood) == wanted, "an empty hand lays nothing more");

		// The client's uses: a second within the cooldown is ignored, so the wood isn't taken straight back.
		AltarOfferings.UsePayload aimed = new AltarOfferings.UsePayload(pos, java.util.Optional.of(wood));
		player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
		AltarOfferings.onUsePayload(player, aimed);
		int afterFirst = altar.offered(player.getUuid(), wood);
		check(afterFirst == 0, "an aimed use takes it all back");
		player.setStackInHand(Hand.MAIN_HAND, player.getInventory().getStack(9).copy());
		AltarOfferings.onUsePayload(player, new AltarOfferings.UsePayload(pos, java.util.Optional.empty()));
		check(altar.offered(player.getUuid(), wood) == 0, "a use right after is ignored");
		ctx.runAtTick(com.frostbound.config.FrostboundConfig.get().altar.useCooldownTicks + 2, () -> {
			player.setStackInHand(Hand.MAIN_HAND, new ItemStack(wood, 64));
			AltarOfferings.onUsePayload(player, new AltarOfferings.UsePayload(pos, java.util.Optional.empty()));
			check(altar.offered(player.getUuid(), wood) > 0, "after the cooldown it works again");
			world.setBlockState(pos, Blocks.AIR.getDefaultState());
			ctx.complete();
		});
	}

	/** What each level wakes: the planned mobs, by level, named in the lang file (the screen shows them). */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void eachLevelWakesMore(TestContext ctx) {
		List<net.minecraft.util.Identifier> start = Proficiency.awakens(0);
		check(start.stream().map(net.minecraft.util.Identifier::getPath).toList().equals(List.of("overgrown_zombie", "reclaimed_skeleton", "forestling")),
				"level 0: " + start);
		check(Proficiency.awakens(1).size() == 3 && Proficiency.awakens(2).size() == 1 && Proficiency.awakens(3).size() == 1, "then 3, 1 and 1");
		check(Proficiency.awakens(-1).isEmpty() && Proficiency.awakens(99).isEmpty(), "nothing outside the levels");
		for (int level = 0; level <= Proficiency.maxLevel(); level++) {
			for (net.minecraft.util.Identifier id : Proficiency.awakens(level)) {
				String key = "entity." + id.getNamespace() + "." + id.getPath();
				check(!Text.translatable(key).getString().equals(key), key + " has a name");
			}
		}
		check(Text.translatable("entity.frostbound.son_of_the_forest").getString().equals("Son of the Forest"), "names read as written");
		ctx.complete();
	}

	/**
	 * The floating icons: in a row across the top, centred, the first on your left as you face the altar; looking at one
	 * aims at it, looking away or from out of reach doesn't.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void iconsAreAimedAt(TestContext ctx) {
		BlockPos pos = new BlockPos(100, 64, 100);
		Vec3d a = AltarIcons.position(pos, Direction.NORTH, 0, 2), b = AltarIcons.position(pos, Direction.NORTH, 1, 2);
		check(Math.abs((a.x + b.x) / 2 - 100.5) < 1e-6 && a.y > pos.getY() + 1.4, "centred over the top");
		// Facing the altar's front (north) you look south, and your left is east.
		check(a.x > b.x, "the first on the left as you face it");
		Vec3d eye = new Vec3d(100.5, 65.6, 97.5);
		check(AltarIcons.aimed(eye, a.subtract(eye), pos, Direction.NORTH, 2, 6) == 0, "looking at the first aims at it");
		check(AltarIcons.aimed(eye, b.subtract(eye), pos, Direction.NORTH, 2, 6) == 1, "and the second");
		check(AltarIcons.aimed(eye, new Vec3d(0, 0, -1), pos, Direction.NORTH, 2, 6) == -1, "looking away, none");
		check(AltarIcons.aimed(eye, a.subtract(eye), pos, Direction.NORTH, 2, 1) == -1, "out of reach, none");
		ctx.complete();
	}

	private static boolean same(AltarSite a, AltarSite b) {
		List<String> left = new java.util.ArrayList<>(), right = new java.util.ArrayList<>();
		a.forEach((p, s) -> left.add(p + "=" + s));
		b.forEach((p, s) -> right.add(p + "=" + s));
		return left.equals(right);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
