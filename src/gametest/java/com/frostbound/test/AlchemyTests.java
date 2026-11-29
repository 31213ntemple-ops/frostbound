package com.frostbound.test;

import com.frostbound.alchemy.Alchemy;
import com.frostbound.alchemy.AlchemyStation;
import com.frostbound.alchemy.Concentrate;
import com.frostbound.alchemy.DistillationMachineBlock;
import com.frostbound.alchemy.DistillationScreenHandler;
import com.frostbound.alchemy.MixingCauldronBlock;
import com.frostbound.alchemy.MixingCauldronBlockEntity;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.mushrooms.GiantMushrooms;
import com.frostbound.mushrooms.Spores;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.recipe.BrewingRecipeRegistry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

/** The alchemy station multiblock, the Distillation Machine and its concentrates, the Mixing Cauldron, and Luminescence. */
public class AlchemyTests implements FabricGameTest {
	private static final FrostboundConfig.AlchemyOptions OPTIONS = FrostboundConfig.get().alchemy;

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void stationPlacesItsSixBlocks(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		for (Direction facing : Direction.Type.HORIZONTAL) {
			BlockPos anchor = ctx.getAbsolutePos(new BlockPos(4, 2, 4)).add(0, 0, 40 + 10 * facing.getHorizontal());
			clear(world, anchor);
			check(AlchemyStation.place(world, anchor, facing, null), "the station fits facing " + facing);
			Direction right = facing.rotateYClockwise(), left = right.getOpposite(), front = facing.getOpposite();
			BlockState slab = world.getBlockState(anchor);
			check(slab.isOf(Blocks.SPRUCE_SLAB) && slab.get(SlabBlock.TYPE) == SlabType.TOP, "an upper spruce slab in the middle");
			BlockState l = world.getBlockState(anchor.offset(left)), r = world.getBlockState(anchor.offset(right));
			check(l.isOf(Blocks.SPRUCE_STAIRS) && l.get(StairsBlock.HALF) == BlockHalf.TOP && l.get(StairsBlock.FACING) == left,
					"upside-down stairs on the left, facing the slab, got " + l);
			check(r.isOf(Blocks.SPRUCE_STAIRS) && r.get(StairsBlock.HALF) == BlockHalf.TOP && r.get(StairsBlock.FACING) == right,
					"and on the right, got " + r);
			check(world.getBlockState(anchor.offset(left).up()).isOf(Blocks.BREWING_STAND), "a brewing stand on the left stair");
			BlockState distiller = world.getBlockState(anchor.offset(right).up());
			check(distiller.isOf(Alchemy.DISTILLATION_MACHINE) && distiller.get(DistillationMachineBlock.FACING) == front,
					"the Distillation Machine on the right stair, its window to the front");
			check(world.getBlockState(anchor.offset(left, 2).offset(front)).isOf(Alchemy.MIXING_CAULDRON), "the Mixing Cauldron two left and one forward");
			check(!AlchemyStation.fits(world, anchor, facing, null), "a second doesn't fit on top of it");
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void breakingAnyBlockPacksItUp(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos anchor = ctx.getAbsolutePos(new BlockPos(4, 2, 4));
		clear(world, anchor);
		check(AlchemyStation.place(world, anchor, Direction.NORTH, null), "the station is placed");
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		BlockPos stand = anchor.west().up();
		check(!player.interactionManager.tryBreakBlock(stand), "the brewing stand isn't broken on its own");
		for (BlockPos pos : AlchemyStation.layout(anchor, Direction.NORTH).keySet()) {
			check(world.getBlockState(pos).isAir(), "every block of the station goes, " + pos + " is " + world.getBlockState(pos));
		}
		List<ItemEntity> drops = world.getEntitiesByClass(ItemEntity.class, new Box(anchor).expand(4), e -> true);
		check(drops.size() == 1 && drops.get(0).getStack().isOf(Alchemy.STATION_ITEM), "only the station item drops, got " + drops);
		check(AlchemyStation.stationAt(world, anchor) == null, "and the world forgets the station");
		drops.forEach(ItemEntity::discard);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void distillationCostsAndNames(TestContext ctx) {
		int[] samples = {3, 6, 9, 12, 18, 24, 30, 42};
		for (int n = 1; n <= 8; n++) {
			check(DistillationScreenHandler.samplesNeeded(n) == samples[n - 1], n + " slots need " + samples[n - 1] + " samples");
			check(DistillationScreenHandler.sporeCost(n) == (int) Math.ceil(50 * Math.pow(1.2, n) - 1e-9), n + " slots cost 50 × 1.2^n spores");
		}
		check(DistillationScreenHandler.sporeCost(8) == 215, "8 slots cost 215 spores");
		BrewingRecipeRegistry brewing = ctx.getWorld().getBrewingRecipeRegistry();
		ItemStack sugar = new ItemStack(Items.SUGAR);
		List<ItemStack> ring = ring(new ItemStack(Items.REDSTONE, 12), new ItemStack(Items.REDSTONE, 12), new ItemStack(Alchemy.LUMINESCENCE, 6));
		DistillationScreenHandler.Plan plan = DistillationScreenHandler.plan(brewing, sugar, ring);
		check(plan != null && plan.redstoneSlots() == 2 && plan.luminescenceSlots() == 1 && plan.samplesNeeded() == 9, "3 slots: 2 redstone, 1 Luminescence, 9 samples");
		check(DistillationScreenHandler.plan(brewing, sugar, ring(new ItemStack(Items.REDSTONE, 11))) == null, "11 redstone isn't a slot");
		check(DistillationScreenHandler.plan(brewing, sugar, ring(new ItemStack(Items.DIRT, 12))) == null, "dirt isn't a modifier");
		check(DistillationScreenHandler.plan(brewing, new ItemStack(Items.DIRT), ring(new ItemStack(Items.REDSTONE, 12))) == null, "dirt isn't a base");
		check(DistillationScreenHandler.plan(brewing, sugar, ring()) == null, "a concentrate needs a modifier");
		check(Concentrate.stack(Items.SUGAR, 2, 2).getName().getString().equals("Lengthy Strong Sugar Concentrate"), "named after its slots");
		check(Concentrate.stack(Items.BLAZE_POWDER, 4, 0).getName().getString().equals("Very Lengthy Blaze Powder Concentrate"), "Very Lengthy at 4");
		check(Concentrate.stack(Items.SUGAR, 1, 6).getName().getString().equals("Ultra Strong Sugar Concentrate"), "Ultra Strong at 6, nothing for one redstone slot");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void distillationMachineMakesAConcentrate(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
		world.setBlockState(pos, Alchemy.DISTILLATION_MACHINE.getDefaultState());
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		Spores.set(player, 500);
		DistillationScreenHandler menu = new DistillationScreenHandler(0, player.getInventory(), ScreenHandlerContext.create(world, pos));
		menu.getSlot(DistillationScreenHandler.CENTER_SLOT).setStack(new ItemStack(Items.SUGAR, 2));
		menu.getSlot(DistillationScreenHandler.GRID_START).setStack(new ItemStack(Items.REDSTONE, 20));
		menu.getSlot(DistillationScreenHandler.GRID_START + 1).setStack(new ItemStack(Items.REDSTONE, 12));
		menu.getSlot(DistillationScreenHandler.GRID_START + 2).setStack(new ItemStack(Alchemy.LUMINESCENCE, 6));
		menu.getSlot(DistillationScreenHandler.SAMPLES).setStack(new ItemStack(GiantMushrooms.MUSHROOM_SAMPLE, 8));
		check(menu.getSlot(DistillationScreenHandler.RESULT).getStack().isEmpty(), "8 samples aren't enough for 3 slots");
		menu.getSlot(DistillationScreenHandler.SAMPLES).setStack(new ItemStack(GiantMushrooms.MUSHROOM_SAMPLE, 10));
		ItemStack result = menu.getSlot(DistillationScreenHandler.RESULT).getStack();
		check(Concentrate.isConcentrate(result) && Concentrate.of(result).redstoneSlots() == 2 && Concentrate.of(result).luminescenceSlots() == 1,
				"sugar, 2 redstone and 1 Luminescence slots make a concentrate, got " + result);
		menu.quickMove(player, DistillationScreenHandler.RESULT);
		check(player.getInventory().count(Alchemy.CONCENTRATE_ITEM) == 1, "the player gets the concentrate");
		check(menu.getSlot(DistillationScreenHandler.CENTER_SLOT).getStack().getCount() == 1, "one sugar used");
		check(menu.getSlot(DistillationScreenHandler.GRID_START).getStack().getCount() == 8 && menu.getSlot(DistillationScreenHandler.GRID_START + 1).getStack().isEmpty(),
				"12 redstone a slot used");
		check(menu.getSlot(DistillationScreenHandler.GRID_START + 2).getStack().isEmpty(), "6 Luminescence used");
		check(menu.getSlot(DistillationScreenHandler.SAMPLES).getStack().getCount() == 1, "9 samples used");
		check(Spores.get(player) == 500 - DistillationScreenHandler.sporeCost(3), "and 87 spores, has " + Spores.get(player));

		Spores.set(player, 10);
		menu.getSlot(DistillationScreenHandler.GRID_START + 1).setStack(new ItemStack(Items.REDSTONE, 12));
		menu.getSlot(DistillationScreenHandler.SAMPLES).setStack(new ItemStack(GiantMushrooms.MUSHROOM_SAMPLE, 6));
		check(menu.getSlot(DistillationScreenHandler.RESULT).getStack().isEmpty(), "not without the spores");
		menu.onClosed(player);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void concentratesBrewBoostedPotions(TestContext ctx) {
		BrewingRecipeRegistry brewing = ctx.getWorld().getBrewingRecipeRegistry();
		ItemStack concentrate = Concentrate.stack(Items.SUGAR, 2, 4); // +60 s, +50%
		ItemStack awkward = PotionContentsComponent.createStack(Items.POTION, Potions.AWKWARD);
		check(brewing.isValidIngredient(concentrate), "a brewing stand takes a concentrate");
		check(brewing.hasRecipe(awkward, concentrate), "into an awkward potion, like sugar");
		ItemStack brewed = brewing.craft(concentrate, awkward);
		List<StatusEffectInstance> effects = new ArrayList<>();
		brewed.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT).getEffects().forEach(effects::add);
		check(effects.size() == 1 && effects.get(0).getEffectType().equals(StatusEffects.SPEED), "it makes Swiftness, got " + effects);
		check(effects.get(0).getDuration() == 3600 + 2 * OPTIONS.secondsPerRedstoneSlot * 20, "3:00 and 60 s more, is " + effects.get(0).getDuration());
		check(effects.get(0).getAmplifier() == 1, "+50% strength rounds level I up to II");
		check(brewed.getName().getString().equals("Lengthy Very Strong Potion of Swiftness"), "named for it, got " + brewed.getName().getString());
		ItemStack faint = brewing.craft(Concentrate.stack(Items.SUGAR, 1, 1), awkward);
		StatusEffectInstance speed = faint.get(DataComponentTypes.POTION_CONTENTS).getEffects().iterator().next();
		check(speed.getAmplifier() == 0 && speed.getDuration() == 3600 + OPTIONS.secondsPerRedstoneSlot * 20, "+12.5% leaves level I, +30 s");
		check(Concentrate.of(concentrate).preview().getName().getString().equals("Lengthy Very Strong Potion of Swiftness"), "the tooltip shows what it brews");
		ItemStack water = PotionContentsComponent.createStack(Items.POTION, Potions.WATER);
		ItemStack mundane = brewing.craft(Concentrate.stack(Items.BLAZE_POWDER, 2, 2), water);
		check(mundane.getName().getString().equals("Mundane Potion") && !mundane.contains(DataComponentTypes.CUSTOM_NAME),
				"a potion without effects (water and blaze powder make a mundane one) comes out as it would, got " + mundane.getName().getString());
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void mixingCauldronBlendsPotions(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
		world.setBlockState(pos, Alchemy.MIXING_CAULDRON.getDefaultState());
		MixingCauldronBlockEntity cauldron = (MixingCauldronBlockEntity) world.getBlockEntity(pos);
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		check(!cauldron.pour(new ItemStack(Items.GLASS_BOTTLE)) && !cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.WATER)),
				"only potions with effects go in");
		cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.SWIFTNESS));
		check(!MixingCauldronBlock.addSpores(world, pos, player, cauldron), "one potion can't be blended");
		cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.STRONG_SWIFTNESS));
		cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.STRENGTH));
		check(world.getBlockState(pos).get(MixingCauldronBlock.LEVEL) == 3, "the liquid rises with each potion");
		Spores.set(player, 50);
		check(!MixingCauldronBlock.addSpores(world, pos, player, cauldron), "3 potions take 60 spores");
		Spores.set(player, 100);
		check(MixingCauldronBlock.addSpores(world, pos, player, cauldron) && Spores.get(player) == 100 - 3 * OPTIONS.blendSporesPerPotion,
				"with enough spores they blend");
		check(!cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.HEALING)), "nothing more goes in once blended");
		ItemStack blend = cauldron.bottle();
		check(blend.getName().getString().equals("Blended Potion"), "a Blended Potion comes out");
		List<StatusEffectInstance> effects = new ArrayList<>();
		blend.get(DataComponentTypes.POTION_CONTENTS).getEffects().forEach(effects::add);
		check(effects.size() == 2, "Speed and Strength, got " + effects);
		StatusEffectInstance speed = effects.stream().filter(e -> e.getEffectType().equals(StatusEffects.SPEED)).findFirst().orElseThrow();
		check(speed.getAmplifier() == 1 && speed.getDuration() == Math.round(1800 * 0.45), "the strongest Speed (II, 1:30) at 45% for three potions");
		StatusEffectInstance strength = effects.stream().filter(e -> e.getEffectType().equals(StatusEffects.STRENGTH)).findFirst().orElseThrow();
		check(strength.getDuration() == Math.round(3600 * 0.45), "Strength 3:00 at 45%");
		check(cauldron.potions().isEmpty() && !cauldron.isBlended() && world.getBlockState(pos).get(MixingCauldronBlock.LEVEL) == 0, "and it's empty again");

		for (int i = 0; i < 5; i++) {
			check(cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.NIGHT_VISION)), "five potions go in");
		}
		check(!cauldron.pour(PotionContentsComponent.createStack(Items.POTION, Potions.NIGHT_VISION)), "not a sixth");
		check(MixingCauldronBlockEntity.blend(cauldron.potions()).get(DataComponentTypes.POTION_CONTENTS).getEffects().iterator().next().getDuration()
				== Math.round(3600 * OPTIONS.blendKeeps[3]), "five keep 55%");
		check(MixingCauldronBlockEntity.blend(List.of(PotionContentsComponent.createStack(Items.POTION, Potions.NIGHT_VISION),
				PotionContentsComponent.createStack(Items.POTION, Potions.NIGHT_VISION))).get(DataComponentTypes.POTION_CONTENTS)
				.getEffects().iterator().next().getDuration() == Math.round(3600 * 0.4), "two keep 40%");
		check(!cauldron.takeBack().isEmpty() && cauldron.potions().size() == 4, "the last one can be taken back before blending");
		world.setBlockState(pos, Blocks.AIR.getDefaultState());
		world.getEntitiesByClass(ItemEntity.class, new Box(pos).expand(3), e -> true).forEach(ItemEntity::discard);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void froglightsGiveLuminescence(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos pos = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
		BlockState froglight = Blocks.OCHRE_FROGLIGHT.getDefaultState();
		int total = 0, none = 0, two = 0, rolls = 300;
		for (int i = 0; i < rolls; i++) {
			List<ItemStack> drops = Block.getDroppedStacks(froglight, world, pos, null, null, new ItemStack(Items.IRON_PICKAXE)).stream()
					.filter(s -> !s.isEmpty()).toList();
			check(drops.stream().allMatch(s -> s.isOf(Alchemy.LUMINESCENCE)), "an iron pickaxe gets Luminescence, not the froglight, got " + drops);
			int count = drops.stream().mapToInt(ItemStack::getCount).sum();
			check(count <= 2, "at most 2");
			total += count;
			none += count == 0 ? 1 : 0;
			two += count == 2 ? 1 : 0;
		}
		check(none > 0 && two > 0 && total > rolls * 0.7 && total < rolls * 1.3, "0–2 a block, about 1 on average: " + total + " in " + rolls);
		ItemStack silk = new ItemStack(Items.IRON_PICKAXE);
		silk.addEnchantment(world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).entryOf(Enchantments.SILK_TOUCH), 1);
		List<ItemStack> kept = Block.getDroppedStacks(Blocks.PEARLESCENT_FROGLIGHT.getDefaultState(), world, pos, null, null, silk);
		check(kept.size() == 1 && kept.get(0).isOf(Items.PEARLESCENT_FROGLIGHT), "Silk Touch keeps the froglight");
		check(Block.getDroppedStacks(Blocks.VERDANT_FROGLIGHT.getDefaultState(), world, pos, null, null, new ItemStack(Items.STONE_PICKAXE))
				.stream().allMatch(ItemStack::isEmpty), "a stone pickaxe gets nothing");
		check(Block.getDroppedStacks(froglight, world, pos, null, null, ItemStack.EMPTY).stream().allMatch(ItemStack::isEmpty), "nor a bare hand");
		ctx.complete();
	}

	private static List<ItemStack> ring(ItemStack... stacks) {
		List<ItemStack> ring = new ArrayList<>(List.of(stacks));
		while (ring.size() < 8) {
			ring.add(ItemStack.EMPTY);
		}
		return ring;
	}

	private static void clear(ServerWorld world, BlockPos anchor) {
		for (BlockPos p : BlockPos.iterate(anchor.add(-3, -1, -3), anchor.add(3, 2, 3))) {
			world.setBlockState(p, p.getY() == anchor.getY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
		}
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
