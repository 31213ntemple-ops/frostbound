package com.frostbound.test;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.alpha.MarkOfThePack;
import com.frostbound.cavegear.Fireglade;
import com.frostbound.cavegear.NetherBlade;
import com.frostbound.cavegear.SavannaBow;
import com.frostbound.drops.RareDrops;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.materials.Materials;
import com.frostbound.mushrooms.GiantMushrooms;
import com.frostbound.scrolls.VisionDash;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.CrafterBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Rare drop announcements, the progression's materials and the crafting recipes that take stacks. */
public class MaterialsTests implements FabricGameTest {
	private record Found(ServerPlayerEntity player, ItemStack stack, RareDrops.Rarity rarity) {}

	private static final List<Found> FOUND = new ArrayList<>();

	static {
		RareDrops.FOUND.register((player, stack, rarity, chance) -> FOUND.add(new Found(player, stack, rarity)));
	}

	// ---- Rare drops ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void rareDropMessage(TestContext ctx) {
		Text rare = RareDrops.message(new ItemStack(Materials.SILK), 0.05f);
		check(rare.getString().equals("aRare drop!a You found Silk! (5% chance)"), "the rare line reads right, got " + rare.getString());
		check(RareDrops.message(new ItemStack(Materials.SILK), 0.08f).getString().equals("aRare drop!a You found Silk! (8% chance)"),
				"an 8% drop is rare too, and says 8%");
		check(RareDrops.Rarity.of(0.1f) == RareDrops.Rarity.RARE && RareDrops.Rarity.of(0.05f) == RareDrops.Rarity.RARE
				&& RareDrops.Rarity.of(0.049f) == RareDrops.Rarity.VERY_RARE && RareDrops.Rarity.of(0.02f) == RareDrops.Rarity.VERY_RARE,
				"5-10% is rare, 2-5% very rare");
		Text lead = rare.getSiblings().get(0);
		check(lead.getStyle().isObfuscated() && lead.getStyle().isBold() && Formatting.GOLD.getColorValue().equals(lead.getStyle().getColor().getRgb()),
				"it starts with a scrambled gold letter");
		Text title = rare.getSiblings().get(1);
		check(title.getStyle().isBold() && !title.getStyle().isObfuscated() && Formatting.GOLD.getColorValue().equals(title.getStyle().getColor().getRgb()),
				"\"Rare drop!\" is bold gold");
		Text found = rare.getSiblings().get(3);
		Text name = (Text) ((net.minecraft.text.TranslatableTextContent) found.getContent()).getArgs()[0];
		check(Formatting.GREEN.getColorValue().equals(name.getStyle().getColor().getRgb()) && name.getStyle().getHoverEvent() != null,
				"the item's name is green and shows the item on hover");
		check(Formatting.GRAY.getColorValue().equals(rare.getSiblings().get(4).getStyle().getColor().getRgb()), "the chance is grey");

		Text veryRare = RareDrops.message(new ItemStack(Items.WITHER_SKELETON_SKULL), 0.025f);
		check(veryRare.getString().equals("a Very rare drop!a You found Wither Skeleton Skull! (2.5% chance)"),
				"the very rare line reads right, got " + veryRare.getString());
		check(Formatting.RED.getColorValue().equals(veryRare.getSiblings().get(1).getStyle().getColor().getRgb()), "\"Very rare drop!\" is red");
		Text veryRareName = (Text) ((net.minecraft.text.TranslatableTextContent) veryRare.getSiblings().get(3).getContent()).getArgs()[0];
		check(Formatting.AQUA.getColorValue().equals(veryRareName.getStyle().getColor().getRgb()), "and the item aqua");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void spidersDropSilkRarely(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		SpiderEntity spider = ctx.spawnEntity(EntityType.SPIDER, 1, 2, 1);
		LootTable table = world.getServer().getReloadableRegistries().getLootTable(EntityType.SPIDER.getLootTableId());
		int rolls = 4000;
		int silk = countDrops(table, kill(world, spider, player), rolls, Materials.SILK);
		List<Found> told = found(player);
		check(silk > rolls * 0.035 && silk < rolls * 0.065, "spiders a player kills drop silk 5% of the time, got " + silk + " in " + rolls);
		check(told.size() == silk && told.stream().allMatch(f -> f.rarity == RareDrops.Rarity.RARE && f.stack.isOf(Materials.SILK)),
				"and the player hears of each one as a rare drop, " + told.size() + " for " + silk);
		FOUND.clear();
		int unseen = countDrops(table, kill(world, spider, null), rolls, Materials.SILK);
		check(unseen == 0 && FOUND.isEmpty(), "no player, no silk and nobody told");
		check(countDrops(table, kill(world, spider, player), 200, Items.STRING) > 0, "spiders still drop string");
		spider.discard();
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void frostboundRareDropsAreAnnounced(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		SpiderEntity victim = ctx.spawnEntity(EntityType.SPIDER, 1, 2, 1);
		LootContextParameterSet kill = kill(world, victim, player);
		int rolls = 4000;
		int skulls = countDrops(table(world, "entities/wither_minion"), kill, rolls, Items.WITHER_SKELETON_SKULL);
		check(skulls > 0 && found(player).size() == skulls && found(player).stream().allMatch(f -> f.rarity == RareDrops.Rarity.VERY_RARE),
				"a wither mob's skull (2.5%) is a very rare drop, " + found(player).size() + " told for " + skulls);
		FOUND.clear();
		int marks = countDrops(table(world, "entities/alpha_wolf"), kill, 400, MarkOfThePack.MARK_OF_THE_PACK);
		check(marks > 0 && found(player).stream().filter(f -> f.stack.isOf(MarkOfThePack.MARK_OF_THE_PACK)).count() == marks
						&& found(player).stream().allMatch(f -> f.rarity == RareDrops.Rarity.RARE),
				"the Alpha's Mark of the Pack (10%) is a rare drop");
		FOUND.clear();
		countDrops(table(world, "entities/pack_wolf"), kill, 400, Items.AIR);
		check(found(player).size() > 0 && found(player).stream().allMatch(f -> f.rarity == RareDrops.Rarity.RARE), "and so is a pack wolf's tooth (10%)");
		FOUND.clear();
		victim.discard();
		ctx.complete();
	}

	// ---- Materials ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void livingWoodIsALog(TestContext ctx) {
		BlockPos pos = new BlockPos(1, 2, 1);
		ctx.setBlockState(pos, Materials.LIVING_WOOD.getDefaultState());
		check(Materials.LIVING_WOOD.getDefaultState().isIn(BlockTags.AXE_MINEABLE), "living wood is cut with an axe");
		List<ItemStack> drops = net.minecraft.block.Block.getDroppedStacks(ctx.getBlockState(pos), ctx.getWorld(), ctx.getAbsolutePos(pos), null);
		check(drops.size() == 1 && drops.get(0).isOf(Materials.LIVING_WOOD_ITEM), "and drops itself, got " + drops);
		ctx.setBlockState(pos, net.minecraft.block.Blocks.AIR.getDefaultState());
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void everyRecipeLoads(TestContext ctx) {
		for (String name : List.of("hallucinogenic_condensation", "ancient_tome", "heart_of_the_safari", "savanna_bow", "fireglade_headband",
				"fireglade_robes", "fireglade_sandals", "fungal_harvest_1", "fungal_harvest_2", "fungal_harvest_3", "vision_dash_scroll",
				"nether_blade", "mushroom_scythe", "mushroom_chopper")) {
			check(ctx.getWorld().getRecipeManager().get(Frostbound.id(name)).isPresent(), "the " + name + " recipe loads");
		}
		ctx.complete();
	}

	// ---- Recipes with stacks ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void heartOfTheSafariTakesStacks(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack e = ItemStack.EMPTY;
		CraftingScreenHandler grid = grid(ctx, player, e, logs(70), e, logs(70), wood(65), logs(70), e, logs(70), e);
		check(result(grid).isOf(Materials.HEART_OF_THE_SAFARI), "64 living wood in 64 acacia logs a side makes the Heart of the Safari");
		check(take(grid, player).isOf(Materials.HEART_OF_THE_SAFARI), "and it can be taken");
		check(count(grid, 2) == 6 && count(grid, 4) == 6 && count(grid, 6) == 6 && count(grid, 8) == 6 && count(grid, 5) == 1,
				"which uses 64 of each, left " + counts(grid));
		check(result(grid).isEmpty(), "and with 6 logs left there's nothing more to make");

		CraftingScreenHandler short_ = grid(ctx, player, e, logs(64), e, logs(63), wood(64), logs(64), e, logs(64), e);
		check(result(short_).isEmpty(), "one log short and there's no result");
		CraftingScreenHandler acaciaWood = grid(ctx, player, e, logs(64), e, new ItemStack(Items.STRIPPED_ACACIA_LOG, 64), wood(64), logs(64), e, logs(64), e);
		check(result(acaciaWood).isOf(Materials.HEART_OF_THE_SAFARI), "any acacia log will do");

		CraftingRecipeInput input = CraftingRecipeInput.create(3, 3, List.of(e, logs(64), e, logs(64), wood(64), logs(64), e, logs(64), e));
		check(CrafterBlock.getCraftingRecipe(ctx.getWorld(), input).isEmpty(), "a crafter can't make it (it'd take one of each)");
		CraftingRecipeInput tome = CraftingRecipeInput.create(3, 3, List.of(e, wood(1), e, wood(1), new ItemStack(Items.BOOK), wood(1), e, wood(1), e));
		check(CrafterBlock.getCraftingRecipe(ctx.getWorld(), tome).isPresent(), "but it still makes ordinary recipes (the Ancient Tome)");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void savannaBowRecipeMirrors(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack silk = new ItemStack(Materials.SILK), heart = new ItemStack(Materials.HEART_OF_THE_SAFARI);
		CraftingScreenHandler right = grid(ctx, player, samples(32), logs(64), silk, logs(64), heart, silk.copy(), samples(32), logs(64), silk.copy());
		check(result(right).isOf(SavannaBow.SAVANNA_BOW), "the heart, acacia, silk on the right and samples on the left make the Savanna Bow");
		CraftingScreenHandler left = grid(ctx, player, silk.copy(), logs(64), samples(40), silk.copy(), heart.copy(), logs(64), silk.copy(), logs(64), samples(40));
		check(result(left).isOf(SavannaBow.SAVANNA_BOW), "and mirrored");
		take(left, player);
		check(count(left, 3) == 8 && count(left, 9) == 8 && count(left, 1) == 0 && count(left, 5) == 0, "mirrored, it still takes 32 samples, left " + counts(left));
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void firegladeAndBladeRecipes(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack e = ItemStack.EMPTY;
		ItemStack redstone = new ItemStack(Items.REDSTONE_BLOCK);
		check(result(grid(ctx, player, gold(4), redstone, gold(4), coal(8), e, coal(8), e, e, e)).isOf(Fireglade.HEADBAND), "the headband, top rows");
		check(result(grid(ctx, player, e, e, e, gold(4), redstone.copy(), gold(4), coal(8), e, coal(8))).isOf(Fireglade.HEADBAND), "the headband shifted down one");
		check(result(grid(ctx, player, gold(4), redstone.copy(), gold(4), coal(7), e, coal(8), e, e, e)).isEmpty(), "7 compressed coal isn't 8");
		check(result(grid(ctx, player, coal(8), redstone.copy(), coal(8), gold(4), coal(8), gold(4), e, new ItemStack(Items.GOLD_BLOCK), e))
				.isOf(Fireglade.ROBES), "the robes");
		check(result(grid(ctx, player, e, e, e, coal(8), e, coal(8), gold(4), e, gold(4))).isOf(Fireglade.SANDALS), "the sandals, shifted down one");

		CraftingScreenHandler blade = grid(ctx, player, e, new ItemStack(Items.LAVA_BUCKET), e, coal(8), new ItemStack(Items.GOLD_BLOCK), coal(8),
				e, gold(12), e);
		ItemStack made = take(blade, player);
		check(made.isOf(NetherBlade.NETHER_BLADE) && NetherBlade.charges(made) == 64, "the Nether Blade starts with 64 charges, has " + NetherBlade.charges(made));
		check(blade.getSlot(2).getStack().isOf(Items.BUCKET) && count(blade, 8) == 0 && count(blade, 4) == 0, "and the lava bucket leaves its bucket, left "
				+ counts(blade));
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void tomeRecipes(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack e = ItemStack.EMPTY;
		ItemStack tome = new ItemStack(Materials.ANCIENT_TOME);
		check(result(grid(ctx, player, e, wood(1), e, wood(1), new ItemStack(Items.BOOK), wood(1), e, wood(1), e)).isOf(Materials.ANCIENT_TOME),
				"a book in living wood is an Ancient Tome");
		var fungal = ctx.getWorld().getRegistryManager().get(RegistryKeys.ENCHANTMENT)
				.getEntry(RegistryKey.of(RegistryKeys.ENCHANTMENT, Frostbound.id("fungal_harvest"))).orElseThrow();
		int[] samples = {4, 10, 16};
		for (int level = 1; level <= 3; level++) {
			int n = samples[level - 1];
			ItemStack book = result(grid(ctx, player, samples(n), samples(n), samples(n), samples(n), tome.copy(), samples(n), samples(n), samples(n), samples(n)));
			var stored = book.get(DataComponentTypes.STORED_ENCHANTMENTS);
			check(book.isOf(Items.ENCHANTED_BOOK) && stored != null && stored.getLevel(fungal) == level,
					"a tome in " + n + " samples a slot is Fungal Harvest " + level + ", got " + book + " " + stored);
		}
		check(result(grid(ctx, player, samples(9), samples(9), samples(9), samples(9), tome.copy(), samples(9), samples(9), samples(9), samples(9)))
				.isOf(Items.ENCHANTED_BOOK), "9 a slot is still level 1");
		check(result(grid(ctx, player, samples(3), samples(4), samples(4), samples(4), tome.copy(), samples(4), samples(4), samples(4), samples(4))).isEmpty(),
				"3 in one slot is too few");
		ItemStack condensation = new ItemStack(Materials.HALLUCINOGENIC_CONDENSATION);
		check(result(grid(ctx, player, e, condensation, e, e, tome.copy(), e, e, condensation.copy(), e)).isOf(VisionDash.SCROLL),
				"a tome between two condensations is the Vision Dash scroll");
		ItemStack crystal = new ItemStack(Materials.DUPLEX_CRYSTAL);
		check(result(grid(ctx, player, samples(12), samples(12), samples(12), samples(12), crystal, samples(12), samples(12), samples(12), samples(12)))
				.isOf(Materials.HALLUCINOGENIC_CONDENSATION), "a duplex crystal in 12 samples a slot condenses");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void mushroomToolRecipes(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack e = ItemStack.EMPTY;
		ItemStack hoe = new ItemStack(Items.IRON_HOE), axe = new ItemStack(Items.IRON_AXE), stick = new ItemStack(Items.STICK);
		{
			CraftingScreenHandler scythe = grid(ctx, player, samples(64), samples(64), e, e, hoe, samples(64), e, stick, e);
			check(result(scythe).isOf(com.frostbound.cavegear.MushroomTools.SCYTHE), "64 samples top left, top and right of an iron hoe, a stick under: the Scythe");
			take(scythe, player);
			check(count(scythe, 1) == 0 && count(scythe, 6) == 0 && count(scythe, 5) == 0, "using all 64 of each, left " + counts(scythe));
			check(result(grid(ctx, player, e, samples(64), samples(64), samples(64), new ItemStack(Items.IRON_HOE), e, e, new ItemStack(Items.STICK), e))
					.isOf(com.frostbound.cavegear.MushroomTools.SCYTHE), "the Scythe mirrored");
			check(result(grid(ctx, player, samples(64), samples(64), e, samples(64), axe, e, e, new ItemStack(Items.STICK), e))
					.isOf(com.frostbound.cavegear.MushroomTools.CHOPPER), "64 samples top left, top and left of an iron axe, a stick under: the Chopper");
			check(result(grid(ctx, player, e, samples(64), samples(64), e, new ItemStack(Items.IRON_AXE), samples(64), e, new ItemStack(Items.STICK), e))
					.isOf(com.frostbound.cavegear.MushroomTools.CHOPPER), "the Chopper mirrored");
			check(result(grid(ctx, player, samples(63), samples(64), e, e, new ItemStack(Items.IRON_HOE), samples(64), e, new ItemStack(Items.STICK), e)).isEmpty(), "63 isn't 64");
		}
		ItemStack tool = new ItemStack(com.frostbound.cavegear.MushroomTools.SCYTHE);
		int per = FrostboundConfig.get().caveGear.milestoneBlocks;
		for (int milestone = 0; milestone <= 5; milestone++) {
			tool.set(com.frostbound.cavegear.CaveGear.MUSHROOMS_MINED, milestone * per);
			int stage = com.frostbound.cavegear.MushroomTools.milestoneStage(tool);
			check(stage == Math.min(4, milestone), "after " + milestone + " milestones the tool looks like stage " + Math.min(4, milestone) + ", got " + stage);
		}
		ctx.complete();
	}

	// ---- Helpers ----

	private static LootContextParameterSet kill(ServerWorld world, SpiderEntity victim, ServerPlayerEntity player) {
		LootContextParameterSet.Builder builder = new LootContextParameterSet.Builder(world)
				.add(LootContextParameters.THIS_ENTITY, victim)
				.add(LootContextParameters.ORIGIN, victim.getPos());
		if (player != null) {
			builder.add(LootContextParameters.DAMAGE_SOURCE, world.getDamageSources().playerAttack(player))
					.add(LootContextParameters.ATTACKING_ENTITY, player)
					.add(LootContextParameters.DIRECT_ATTACKING_ENTITY, player)
					.add(LootContextParameters.LAST_DAMAGE_PLAYER, player);
		} else {
			builder.add(LootContextParameters.DAMAGE_SOURCE, world.getDamageSources().generic());
		}
		return builder.build(LootContextTypes.ENTITY);
	}

	private static LootTable table(ServerWorld world, String path) {
		return world.getServer().getReloadableRegistries().getLootTable(RegistryKey.of(RegistryKeys.LOOT_TABLE, Frostbound.id(path)));
	}

	/** How many of {@code item} {@code rolls} rolls of {@code table} give (any item for air). */
	private static int countDrops(LootTable table, LootContextParameterSet params, int rolls, Item item) {
		int count = 0;
		for (int i = 0; i < rolls; i++) {
			for (ItemStack stack : table.generateLoot(params)) {
				if (item == Items.AIR || stack.isOf(item)) {
					count += stack.getCount();
				}
			}
		}
		return count;
	}

	private static List<Found> found(ServerPlayerEntity player) {
		return FOUND.stream().filter(f -> f.player == player).toList();
	}

	private static CraftingScreenHandler grid(TestContext ctx, ServerPlayerEntity player, ItemStack... stacks) {
		CraftingScreenHandler handler = new CraftingScreenHandler(1, player.getInventory(),
				ScreenHandlerContext.create(ctx.getWorld(), ctx.getAbsolutePos(new BlockPos(1, 2, 1))));
		for (int i = 0; i < 9; i++) {
			handler.getSlot(1 + i).setStack(stacks[i]);
		}
		return handler;
	}

	private static ItemStack result(CraftingScreenHandler grid) {
		return grid.getSlot(0).getStack();
	}

	/** Takes the result as a click would. */
	private static ItemStack take(CraftingScreenHandler grid, ServerPlayerEntity player) {
		Slot slot = grid.getSlot(0);
		ItemStack taken = slot.takeStack(slot.getStack().getCount());
		slot.onTakeItem(player, taken);
		return taken;
	}

	/** The count in grid slot {@code n} (1–9, row by row). */
	private static int count(CraftingScreenHandler grid, int n) {
		return grid.getSlot(n).getStack().getCount();
	}

	private static String counts(CraftingScreenHandler grid) {
		int[] counts = new int[9];
		for (int i = 0; i < 9; i++) {
			counts[i] = count(grid, i + 1);
		}
		return Arrays.toString(counts);
	}

	private static ItemStack logs(int n) {
		return new ItemStack(Items.ACACIA_LOG, n);
	}

	private static ItemStack wood(int n) {
		return new ItemStack(Materials.LIVING_WOOD_ITEM, n);
	}

	private static ItemStack samples(int n) {
		return new ItemStack(GiantMushrooms.MUSHROOM_SAMPLE, n);
	}

	private static ItemStack gold(int n) {
		return new ItemStack(Items.GOLD_INGOT, n);
	}

	private static ItemStack coal(int n) {
		return new ItemStack(DryCaves.COMPRESSED_COAL, n);
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
