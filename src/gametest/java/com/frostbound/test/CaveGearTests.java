package com.frostbound.test;

import com.frostbound.Frostbound;
import com.frostbound.client.PassiveTooltips;
import com.frostbound.client.cavegear.BowStats;
import com.frostbound.alpha.AlphaWolves;
import com.frostbound.cavegear.CaveGear;
import com.frostbound.cavegear.Fireglade;
import com.frostbound.cavegear.IceBound;
import com.frostbound.cavegear.MushroomTools;
import com.frostbound.cavegear.NetherBlade;
import com.frostbound.cavegear.SavannaBow;
import com.frostbound.compat.BodyTemperature;
import com.frostbound.compat.TanTemperature;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.mobs.FrozenMob;
import com.frostbound.mushrooms.GiantMushroomShape;
import com.frostbound.mushrooms.GiantMushrooms;
import com.frostbound.mushrooms.GiantStemBlock;
import com.frostbound.mushrooms.Mushroom;
import com.frostbound.mushrooms.MushroomMining;
import com.frostbound.mushrooms.GiantCapBlock;
import com.frostbound.passives.Passive;
import com.frostbound.scrolls.VisionDash;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Fireglade armour, the mushroom tools (break power, Fungi Milestone, Fungal Harvest), the Nether Blade, the Savanna Bow and freezing. */
public class CaveGearTests implements FabricGameTest {
	private static final FrostboundConfig.CaveGearOptions OPTIONS = FrostboundConfig.get().caveGear;

	// ---- Fireglade ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void firegladeIsThreeLightPieces(TestContext ctx) {
		check(armor(Fireglade.HEADBAND) == 1 && armor(Fireglade.ROBES) == 2 && armor(Fireglade.SANDALS) == 1, "headband 1, robes 2, sandals 1");
		check(((ArmorItem) Fireglade.HEADBAND).getType() == ArmorItem.Type.HELMET && ((ArmorItem) Fireglade.ROBES).getType() == ArmorItem.Type.CHESTPLATE
				&& ((ArmorItem) Fireglade.SANDALS).getType() == ArmorItem.Type.BOOTS, "a helmet, a chestplate and boots (no leggings)");
		check(Fireglade.ARMOR.stream().allMatch(i -> new ItemStack(i).isIn(Fireglade.ITEMS)), "all three are in frostbound:fireglade");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void firegladeSetIsOneStepCooler(TestContext ctx) throws Exception {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		wear(player, 2);
		check(Fireglade.coolingSteps(player) == 0, "two pieces aren't a step");
		wear(player, 3);
		check(Fireglade.coolingSteps(player) == 1, "the whole set is one step cooler");
		if (FabricLoader.getInstance().isModLoaded("toughasnails")) {
			Class<? extends Enum> level = tanLevel();
			Object hot = Enum.valueOf(level, "HOT"), warm = Enum.valueOf(level, "WARM"), cold = Enum.valueOf(level, "COLD");
			check(TanTemperature.modify(player, hot) == warm, "standing in the caves (Hot) in the set is only Warm (Frostbound's Hot)");
			check(TanTemperature.modify(player, cold) == cold, "cooling never makes you Icy");
			player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
			check(TanTemperature.modify(player, hot) == hot, "without the full set the caves still burn");
		}
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void firegladeSetBonusWhileHot(TestContext ctx) throws Exception {
		if (!FabricLoader.getInstance().isModLoaded("toughasnails")) {
			ctx.complete();
			return;
		}
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		wear(player, 3);
		double armor = player.getAttributeValue(EntityAttributes.GENERIC_ARMOR);
		double speed = player.getAttributeValue(EntityAttributes.GENERIC_ATTACK_SPEED);
		setTemperature(player, "WARM");
		check(BodyTemperature.of(player) == BodyTemperature.Level.HOT, "TAN's Warm is Hot, is " + BodyTemperature.of(player));
		Fireglade.tick(player);
		check(player.hasStatusEffect(Fireglade.EFFECT), "all three pieces while Hot give the set bonus");
		check(Math.abs(player.getAttributeValue(EntityAttributes.GENERIC_ARMOR) - armor - OPTIONS.firegladeArmor) < 1e-6, "+12 armour");
		check(Math.abs(player.getAttributeValue(EntityAttributes.GENERIC_ATTACK_SPEED) - speed - OPTIONS.firegladeAttackSpeed) < 1e-6, "+0.3 attack speed");
		check(Fireglade.mushroomMiningSpeed(player) == OPTIONS.firegladeMushroomSpeed, "+5 mushroom mining speed");
		setTemperature(player, "HOT");
		Fireglade.tick(player);
		check(player.hasStatusEffect(Fireglade.EFFECT), "and while Burning");
		setTemperature(player, "NEUTRAL");
		Fireglade.tick(player);
		check(!player.hasStatusEffect(Fireglade.EFFECT) && Fireglade.mushroomMiningSpeed(player) == 0, "it goes when you cool down");
		setTemperature(player, "HOT");
		wear(player, 2);
		Fireglade.tick(player);
		check(!player.hasStatusEffect(Fireglade.EFFECT), "two pieces give no set bonus");
		ctx.complete();
	}

	// ---- Mushroom tools ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void mushroomToolsStatsAndBreakPower(TestContext ctx) {
		ItemStack scythe = new ItemStack(MushroomTools.SCYTHE), chopper = new ItemStack(MushroomTools.CHOPPER);
		check(scythe.isIn(ItemTags.HOES) && !scythe.isIn(ItemTags.AXES), "the scythe is a hoe, only a hoe");
		check(chopper.isIn(ItemTags.AXES) && !chopper.isIn(ItemTags.HOES), "the chopper is an axe, only an axe");
		checkAttack(MushroomTools.SCYTHE, 7.0, 0.7);
		checkAttack(MushroomTools.CHOPPER, 6.0, 0.9);
		check(MushroomMining.capBreakPower(scythe) == 6 && MushroomMining.stemBreakPower(chopper) == 6, "both start at 6 break power");
		check(MushroomMining.capBreakPower(chopper) == 1 && MushroomMining.stemBreakPower(scythe) == 1, "each only on its own part");
		check(MushroomMining.capBreakPower(new ItemStack(Items.IRON_HOE)) == FrostboundConfig.get().giantMushrooms.hoeBlocks.iron, "an iron hoe keeps its 3");
		check(MushroomMining.stemBreakPower(new ItemStack(Items.IRON_AXE)) == FrostboundConfig.get().giantMushrooms.axeBreakPower, "an axe is 5");
		check(MushroomMining.shownBreakPower(new ItemStack(Items.IRON_SWORD)) == 0, "a sword has none");

		RegistryEntry<Enchantment> fungal = ctx.getWorld().getRegistryManager().get(RegistryKeys.ENCHANTMENT).entryOf(MushroomTools.FUNGAL_HARVEST);
		ItemStack hoe = new ItemStack(Items.IRON_HOE);
		hoe.addEnchantment(fungal, 3);
		check(MushroomMining.capBreakPower(hoe) == 3 + 3 * OPTIONS.fungalHarvestPerLevel, "Fungal Harvest III adds 3, is " + MushroomMining.capBreakPower(hoe));
		check(fungal.value().isSupportedItem(new ItemStack(Items.WOODEN_AXE)) && !fungal.value().isSupportedItem(new ItemStack(Items.IRON_SWORD)),
				"Fungal Harvest goes on axes and hoes, not swords");

		scythe.set(CaveGear.MUSHROOMS_MINED, OPTIONS.milestoneBlocks - 1);
		check(MushroomTools.milestoneBonus(scythe) == 0, "nothing before 250");
		scythe.set(CaveGear.MUSHROOMS_MINED, OPTIONS.milestoneBlocks);
		check(MushroomTools.milestoneBonus(scythe) == 1 && MushroomMining.capBreakPower(scythe) == 7, "+1 at 250");
		scythe.set(CaveGear.MUSHROOMS_MINED, OPTIONS.milestoneBlocks * 20);
		check(MushroomTools.milestoneBonus(scythe) == OPTIONS.milestoneMaxBonus, "never past +4");

		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack fresh = new ItemStack(MushroomTools.CHOPPER);
		MushroomTools.mined(player, fresh, 6);
		check(MushroomTools.mined(fresh) == 6, "the tool counts what it mines");
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		MushroomTools.mined(player, axe, 6);
		check(!axe.contains(CaveGear.MUSHROOMS_MINED), "other tools don't count");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void scytheCarvesSixAndCounts(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos at = site(ctx, 4100, GiantMushroomShape.FLATCAP);
		Mushroom m = GiantMushrooms.place(world, at, GiantMushroomShape.FLATCAP);
		ctx.runAtTick(3, () -> {
			ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
			player.setStackInHand(Hand.MAIN_HAND, new ItemStack(MushroomTools.SCYTHE));
			BlockPos center = m.origin.add(m.shape.capCenter);
			BlockPos top = m.capPositions().stream().filter(p -> p.getX() == center.getX() && p.getZ() == center.getZ())
					.max(java.util.Comparator.comparingInt(BlockPos::getY)).orElseThrow();
			long before = capLeft(world, m);
			check(player.interactionManager.tryBreakBlock(top), "the player breaks a cap block");
			long gone = before - capLeft(world, m);
			check(gone == 6, "a Mushroom Scythe takes 6 cap blocks a break, took " + gone);
			check(MushroomTools.mined(player.getMainHandStack()) == 6, "and counts all 6 for its milestone");
			GiantMushrooms.remove(world, m);
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void chopperSweepsSix(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos at = site(ctx, 4200, GiantMushroomShape.TOADSTOOL);
		Mushroom m = GiantMushrooms.place(world, at, GiantMushroomShape.TOADSTOOL);
		m.capPositions().forEach(p -> world.setBlockState(p, Blocks.AIR.getDefaultState()));
		int top = at.getY() + m.shape.layers - 1;
		ctx.runAtTick(3, () -> {
			ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
			player.setStackInHand(Hand.MAIN_HAND, new ItemStack(MushroomTools.CHOPPER));
			List<BlockPos> layer = m.stemPositions().stream().filter(p -> p.getY() == top).toList();
			BlockPos middle = new BlockPos(at.getX(), top, at.getZ());
			check(world.getBlockState(middle).get(GiantStemBlock.ACTIVE), "the top layer should be active");
			check(player.interactionManager.tryBreakBlock(middle), "the player breaks the stem block");
			long gone = layer.stream().filter(p -> world.getBlockState(p).isAir()).count();
			check(gone == Math.min(6, layer.size()), "a Mushroom Chopper takes 6 of the layer (of " + layer.size() + "), took " + gone);
			GiantMushrooms.remove(world, m);
			ctx.complete();
		});
	}

	// ---- Nether Blade ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void netherBladeHitsFrozenMobsHarder(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		ItemStack blade = new ItemStack(NetherBlade.NETHER_BLADE);
		player.setStackInHand(Hand.MAIN_HAND, blade);
		check(!blade.isDamageable() && blade.contains(DataComponentTypes.UNBREAKABLE), "the blade is unbreakable");
		check(NetherBlade.charges(blade) == 0, "it starts empty");
		checkAttack(NetherBlade.NETHER_BLADE, OPTIONS.netherBlade.damage, 1.6);
		ZombieEntity normal = ctx.spawnEntity(EntityType.ZOMBIE, 1, 2, 1);
		ZombieEntity frozen = ctx.spawnEntity(EntityType.ZOMBIE, 3, 2, 1);
		((FrozenMob) frozen).frostbound$setFrozen(true);
		var source = ctx.getWorld().getDamageSources().playerAttack(player);
		NetherBlade.BladeItem item = (NetherBlade.BladeItem) NetherBlade.NETHER_BLADE;
		check(item.getBonusAttackDamage(normal, 4, source) == (float) (OPTIONS.netherBlade.emptyDamage - OPTIONS.netherBlade.damage), "empty, it does 1");
		NetherBlade.setCharges(blade, 20);
		check(item.getBonusAttackDamage(normal, 4, source) == 0.0f, "4 against a mob that isn't Frozen");
		check(item.getBonusAttackDamage(frozen, 4, source) == (float) (OPTIONS.netherBlade.frozenDamage - OPTIONS.netherBlade.damage), "8 against a Frozen one");

		item.postHit(blade, frozen, player);
		check(NetherBlade.charges(blade) == 20 - OPTIONS.netherBlade.frozenCharges, "a Frozen mob costs 2 charges");
		check(frozen.isOnFire() && frozen.getFireTicks() >= OPTIONS.netherBlade.frozenFireSeconds * 20 - 1, "and burns like Fire Aspect III");

		MobEntity alpha = ctx.spawnEntity(AlphaWolves.ALPHA_WOLF, 5, 2, 1);
		((FrozenMob) alpha).frostbound$setFrozen(true);
		NetherBlade.setCharges(blade, 20);
		item.postHit(blade, alpha, player);
		check(NetherBlade.charges(blade) == 20 - OPTIONS.netherBlade.frozenBossCharges, "a Frozen boss costs 4");

		NetherBlade.setCharges(blade, OPTIONS.netherBlade.maxCharges);
		for (int i = 0; i < 100; i++) {
			item.postHit(blade, normal, player);
		}
		int used = OPTIONS.netherBlade.maxCharges - NetherBlade.charges(blade);
		check(used > 30 && used < 70, "about half the hits on a normal mob use a charge, used " + used + " in 100");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void netherBladeDrinksLava(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos lava = ctx.getAbsolutePos(new BlockPos(2, 1, 2));
		world.setBlockState(lava, Blocks.LAVA.getDefaultState());
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.refreshPositionAndAngles(lava.getX() + 0.5, lava.getY() + 1.2, lava.getZ() + 0.5, 0.0f, 90.0f);
		ItemStack blade = new ItemStack(NetherBlade.NETHER_BLADE);
		player.setStackInHand(Hand.MAIN_HAND, blade);
		blade.use(world, player, Hand.MAIN_HAND);
		check(NetherBlade.charges(player.getMainHandStack()) == OPTIONS.netherBlade.lavaCharges, "a lava source adds 64 charges, has "
				+ NetherBlade.charges(player.getMainHandStack()));
		check(world.getBlockState(lava).isAir(), "and the source is used up");
		NetherBlade.setCharges(blade, OPTIONS.netherBlade.maxCharges - 10);
		world.setBlockState(lava, Blocks.LAVA.getDefaultState());
		blade.use(world, player, Hand.MAIN_HAND);
		check(NetherBlade.charges(blade) == OPTIONS.netherBlade.maxCharges, "never past 128");
		world.setBlockState(lava, Blocks.LAVA.getDefaultState());
		blade.use(world, player, Hand.MAIN_HAND);
		check(world.getBlockState(lava).isOf(Blocks.LAVA), "a full blade leaves the lava alone");

		NetherBlade.FuelRecipe recipe = (NetherBlade.FuelRecipe) world.getRecipeManager().get(Frostbound.id("nether_blade_fueling"))
				.orElseThrow(() -> new GameTestException("no fuelling recipe")).value();
		ItemStack empty = new ItemStack(NetherBlade.NETHER_BLADE);
		CraftingRecipeInput input = CraftingRecipeInput.create(2, 1, List.of(empty, new ItemStack(Items.LAVA_BUCKET)));
		check(recipe.matches(input, world), "a blade and a lava bucket in the grid match");
		check(NetherBlade.charges(recipe.craft(input, world.getRegistryManager())) == OPTIONS.netherBlade.lavaCharges, "and make a blade with 64 charges");
		check(recipe.getRemainder(input).stream().anyMatch(s -> s.isOf(Items.BUCKET)), "the bucket comes back");
		check(!recipe.matches(CraftingRecipeInput.create(2, 1, List.of(blade, new ItemStack(Items.LAVA_BUCKET))), world), "not with a full blade");
		check(!recipe.matches(CraftingRecipeInput.create(2, 1, List.of(empty, new ItemStack(Items.WATER_BUCKET))), world), "not with water");
		ctx.complete();
	}

	// ---- Savanna Bow ----

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void savannaBowChangesWithTemperature(TestContext ctx) {
		check(SavannaBow.arrows(BodyTemperature.Level.FREEZING) == 3 && SavannaBow.arrows(BodyTemperature.Level.COLD) == 2
				&& SavannaBow.arrows(BodyTemperature.Level.NEUTRAL) == 1 && SavannaBow.arrows(BodyTemperature.Level.BURNING) == 1,
				"3 arrows Freezing, 2 Cold, 1 otherwise");
		float freezing = SavannaBow.pullProgress(10, BodyTemperature.Level.FREEZING), cold = SavannaBow.pullProgress(10, BodyTemperature.Level.COLD);
		float neutral = SavannaBow.pullProgress(10, BodyTemperature.Level.NEUTRAL), hot = SavannaBow.pullProgress(10, BodyTemperature.Level.HOT);
		float burning = SavannaBow.pullProgress(10, BodyTemperature.Level.BURNING);
		check(freezing < cold && cold < neutral && neutral < hot && hot < burning, "the draw speeds up as you warm up");
		check(neutral == net.minecraft.item.BowItem.getPullProgress(10), "Neutral draws like a bow");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void savannaBowShootsByTemperature(TestContext ctx) throws Exception {
		if (!FabricLoader.getInstance().isModLoaded("toughasnails")) {
			ctx.complete();
			return;
		}
		ServerWorld world = ctx.getWorld();
		checkShot(ctx, world, "ICY", 3, BodyTemperature.Level.FREEZING, 0);
		checkShot(ctx, world, "COLD", 2, BodyTemperature.Level.COLD, 0);
		checkShot(ctx, world, "NEUTRAL", 1, BodyTemperature.Level.NEUTRAL, OPTIONS.savannaBow.neutralPierce);
		ctx.complete();
	}

	private void checkShot(TestContext ctx, ServerWorld world, String tan, int arrows, BodyTemperature.Level level, int pierce) throws Exception {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		BlockPos at = ctx.getAbsolutePos(new BlockPos(1, 2, 1)).add(0, 20 + 10 * level.ordinal(), 0);
		player.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0f, -80.0f);
		setTemperature(player, tan);
		ItemStack bow = new ItemStack(SavannaBow.SAVANNA_BOW);
		player.setStackInHand(Hand.MAIN_HAND, bow);
		player.getInventory().insertStack(new ItemStack(Items.ARROW, 10));
		bow.onStoppedUsing(world, player, bow.getMaxUseTime(player) - 60);
		List<PersistentProjectileEntity> shot = world.getEntitiesByClass(PersistentProjectileEntity.class, new Box(at).expand(4), e -> e.getOwner() == player);
		check(shot.size() == arrows, level + " shoots " + arrows + " arrows, shot " + shot.size());
		check(player.getInventory().count(Items.ARROW) == 9, level + " uses one arrow");
		check(shot.stream().allMatch(a -> level.name().equals(a.getAttached(SavannaBow.ARROW_MOOD))), "the arrows remember the temperature");
		check(shot.stream().allMatch(a -> a.getPierceLevel() == pierce), level + " arrows pierce " + pierce);
		check(shot.stream().allMatch(a -> a.getDamage() == OPTIONS.savannaBow.arrowDamage), level + " arrows hit a little harder than a bow's (2.5, not 2)");
		shot.forEach(PersistentProjectileEntity::discard);
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void savannaArrowsSlowAndBurn(TestContext ctx) {
		ZombieEntity zombie = ctx.spawnEntity(EntityType.ZOMBIE, 1, 2, 1);
		zombie.setPersistent();
		PersistentProjectileEntity arrow = EntityType.ARROW.create(ctx.getWorld());
		SavannaBow.onHit(zombie, arrow, BodyTemperature.Level.COLD);
		check(zombie.hasStatusEffect(StatusEffects.SLOWNESS) && zombie.getStatusEffect(StatusEffects.SLOWNESS).getAmplifier() == OPTIONS.savannaBow.slownessLevel - 1,
				"Cold arrows slow");
		SavannaBow.onHit(zombie, arrow, BodyTemperature.Level.HOT);
		check(zombie.getFireTicks() == OPTIONS.savannaBow.hotBurnTicks * 20, "Hot arrows burn for 2 ticks of damage, fire " + zombie.getFireTicks());
		zombie.extinguish();
		SavannaBow.onHit(zombie, arrow, BodyTemperature.Level.BURNING);
		check(zombie.getFireTicks() == OPTIONS.savannaBow.burningBurnTicks * 20, "Burning arrows for 4");
		ctx.complete();
	}

	/** First hit roots, a second encases in a block of ice, and the next hit does 150% and breaks it out. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 60)
	public void freezingRootsThenEncasesThenShatters(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		net.minecraft.entity.passive.PigEntity zombie = ctx.spawnEntity(EntityType.PIG, 1, 2, 1); // no armour, so the 150% shows whole
		zombie.setPersistent();
		check(IceBound.freezeHit(zombie, null) == 0, "the first hit roots it");
		check(IceBound.stage(zombie) == 0 && zombie.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) == 0.0, "rooted, it can't move");
		check(IceBound.iceOf(world, zombie) != null, "ice shows round its legs");
		check(IceBound.freezeHit(zombie, null) == -1, "a second arrow of the same volley does nothing");
		ctx.runAtTick(10, () -> {
			check(IceBound.freezeHit(zombie, null) == 1, "a second hit encases it");
			check(IceBound.isEncased(zombie) && IceBound.iceOf(world, zombie) != null, "in a block of ice");
		});
		ctx.runAtTick(20, () -> {
			ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
			float health = zombie.getHealth();
			zombie.damage(world.getDamageSources().playerAttack(player), 4.0f);
			float lost = health - zombie.getHealth();
			check(Math.abs(lost - 4.0f * OPTIONS.iceBound.shatterMultiplier) < 0.01, "the next hit does 150%, did " + lost);
			check(!IceBound.isBound(zombie), "and breaks it out");
		});
		ctx.runAtTick(22, () -> {
			check(IceBound.iceOf(world, zombie) == null, "the ice is gone");
			zombie.discard();
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void caveGearTooltipText(TestContext ctx) {
		check(Fireglade.SET_BONUS.title().getString().equals("Fireglade"), "the set bonus is called Fireglade");
		String bonus = Fireglade.SET_BONUS.description().getString();
		check(bonus.equals("All 3 pieces, while Hot or Burning:\n+12 armor\n+0.3 attack speed\n+5 mushroom mining speed"), "got " + bonus);
		String cooling = Fireglade.COOLING.description().getString();
		check(cooling.equals("Every 3 pieces worn: one step cooler.\nThe full set keeps you from Burning."), "got " + cooling);
		ItemStack scythe = new ItemStack(MushroomTools.SCYTHE);
		scythe.set(CaveGear.MUSHROOMS_MINED, 312);
		String milestone = MushroomTools.FUNGI_MILESTONE.description(scythe).getString();
		check(milestone.equals("Grows stronger with mushrooms mined.\n+1 break power every 250, up to +4.\nMined: 312 (+1)"), "got " + milestone);
		String bow = SavannaBow.PASSIVE.description(new ItemStack(SavannaBow.SAVANNA_BOW)).getString();
		check(bow.equals("Changes with your temperature.\nRight now: Neutral\nArrows pierce 1 enemy."), "the bow says what it does now, got " + bow);
		check(NetherBlade.PASSIVE.title().getString().equals("Molten Edge"), "the blade's passive is Molten Edge");
		String blade = NetherBlade.PASSIVE.description().getString();
		check(blade.equals("Frozen mobs take 8 damage and burn.\nCosts 2 charges a hit (4 on bosses).\nOther hits: 50% chance to cost 1.\n"
				+ "Lava refuels it: +64, up to 128.\nEmpty, it's only a hilt: 1 damage."), "got " + blade);
		String dash = VisionDash.PASSIVE.description().getString();
		check(dash.equals("Sneak and jump in mid-air.\nYou dash 4 blocks ahead.\nA vision stays behind to lure mobs.\nRecharges in 6 seconds."), "got " + dash);
		ctx.complete();
	}

	/** No run-on lines: every line of the cave gear's descriptions is one short statement that fits without wrapping. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void caveGearDescriptionsAreShortLines(TestContext ctx) {
		ItemStack scythe = new ItemStack(MushroomTools.SCYTHE);
		List<Text> texts = new java.util.ArrayList<>(List.of(Fireglade.SET_BONUS.description(), Fireglade.COOLING.description(),
				MushroomTools.FUNGI_MILESTONE.description(scythe), NetherBlade.PASSIVE.description(), VisionDash.PASSIVE.description()));
		for (BodyTemperature.Level level : BodyTemperature.Level.values()) {
			texts.add(SavannaBow.effectText(level));
		}
		for (Text text : texts) {
			for (String line : text.getString().split("\n")) {
				check(line.length() <= 38, "\"" + line + "\" is " + line.length() + " characters, too long for one tooltip line");
			}
		}
		// The tooltip cuts at the line breaks and keeps a styled word's style (the bow's bold, coloured temperature).
		List<MutableText> lines = PassiveTooltips.splitLines(SavannaBow.PASSIVE.description(new ItemStack(SavannaBow.SAVANNA_BOW)));
		check(lines.size() == 3 && lines.get(1).getString().equals("Right now: Neutral"), "three lines, got " + lines.stream().map(Text::getString).toList());
		boolean boldGreen = lines.get(1).getSiblings().stream().anyMatch(t -> t.getString().equals("Neutral") && t.getStyle().isBold()
				&& t.getStyle().getColor() != null && t.getStyle().getColor().equals(TextColor.fromFormatting(Formatting.GREEN)));
		check(boldGreen, "the temperature is bold and coloured: " + lines.get(1).getSiblings());
		check(BodyTemperature.Level.FREEZING.color() == Formatting.AQUA && BodyTemperature.Level.BURNING.color() == Formatting.RED,
				"Freezing is aqua, Burning red");
		ctx.complete();
	}

	/** Under the passive, vanilla-style stat lines: a full draw's damage range and the draw time at your temperature. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void savannaBowStatLines(TestContext ctx) {
		int[] damage = SavannaBow.fullDrawDamage();
		check(damage[0] == 8 && damage[1] == 13, "a full draw of 2.5 an arrow hits for 8 to 13, got " + damage[0] + "-" + damage[1]);
		check(SavannaBow.drawSeconds(BodyTemperature.Level.NEUTRAL) == 1.0, "Neutral draws in a second like a bow");
		check(Passive.number(SavannaBow.drawSeconds(BodyTemperature.Level.FREEZING)).equals("1.67"), "Freezing in 1.67 s");
		check(Passive.number(SavannaBow.drawSeconds(BodyTemperature.Level.BURNING)).equals("0.63"), "Burning in 0.63 s");
		List<Text> lines = new java.util.ArrayList<>(List.of(Text.literal("Savanna Bow"), Text.empty(), Text.literal("Savanna Winds")));
		BowStats.add(new ItemStack(SavannaBow.SAVANNA_BOW), lines);
		List<String> strings = lines.stream().map(Text::getString).toList();
		check(strings.equals(List.of("Savanna Bow", "", "Savanna Winds", "", " 8-13 Damage", " 1s Draw Time")), "got " + strings);
		check(lines.get(4).getStyle().getColor().equals(TextColor.fromFormatting(Formatting.DARK_GREEN)), "dark green like vanilla's stats");
		// With advanced tooltips they go before the durability line.
		List<Text> advanced = new java.util.ArrayList<>(List.of(Text.literal("Savanna Bow"),
				Text.translatable("item.durability", 384, 384), Text.literal("frostbound:savanna_bow")));
		BowStats.add(new ItemStack(SavannaBow.SAVANNA_BOW), advanced);
		check(advanced.get(2).getString().equals(" 8-13 Damage") && advanced.get(4).getContent() instanceof TranslatableTextContent t
				&& t.getKey().equals("item.durability"), "before the durability, got " + advanced.stream().map(Text::getString).toList());
		ctx.complete();
	}

	/** The bow has a look for each temperature (and its pulling frames); the blade a hilt and a fuelled flame. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void caveGearModelsChangeWithState(TestContext ctx) {
		JsonObject bow = json("/assets/frostbound/models/item/savanna_bow.json");
		JsonArray overrides = bow.getAsJsonArray("overrides");
		for (BodyTemperature.Level level : BodyTemperature.Level.values()) {
			String id = SavannaBow.id(level);
			for (String suffix : new String[] {"", "_pulling_0", "_pulling_1", "_pulling_2"}) {
				String model = "frostbound:item/savanna_bow_" + id + suffix;
				boolean listed = overrides.asList().stream().anyMatch(o -> o.getAsJsonObject().get("model").getAsString().equals(model));
				check(listed || (level == BodyTemperature.Level.FREEZING && suffix.isEmpty()), model + " isn't in the bow's overrides");
				check(resource("/assets/frostbound/textures/item/savanna_bow_" + id + suffix + ".png"), "no texture for " + model);
			}
		}
		// The last match wins: a Burning bow drawn all the way picks the Burning pulling_2 model.
		JsonObject last = null;
		for (var o : overrides) {
			JsonObject predicate = o.getAsJsonObject().getAsJsonObject("predicate");
			float temperature = predicate.has("frostbound:temperature") ? predicate.get("frostbound:temperature").getAsFloat() : 0;
			float pull = predicate.has("pull") ? predicate.get("pull").getAsFloat() : 0;
			if (temperature <= 1.0f && pull <= 1.0f) {
				last = o.getAsJsonObject();
			}
		}
		check(last != null && last.get("model").getAsString().equals("frostbound:item/savanna_bow_burning_pulling_2"), "got " + last);
		JsonObject blade = json("/assets/frostbound/models/item/nether_blade.json");
		JsonObject fueled = blade.getAsJsonArray("overrides").get(0).getAsJsonObject();
		check(fueled.getAsJsonObject("predicate").get("frostbound:fueled").getAsFloat() == 1.0f
				&& fueled.get("model").getAsString().equals("frostbound:item/nether_blade_fueled"), "a fuelled blade has its own model");
		check(resource("/assets/frostbound/textures/item/nether_blade_fueled.png.mcmeta"), "the flame is animated");
		check(!resource("/assets/frostbound/textures/item/nether_blade.png.mcmeta"), "the empty hilt is still (an old animation file would break it)");
		ctx.complete();
	}

	private static JsonObject json(String path) {
		try (InputStream stream = CaveGearTests.class.getResourceAsStream(path)) {
			check(stream != null, "no " + path);
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException e) {
			throw new GameTestException(path + ": " + e);
		}
	}

	private static boolean resource(String path) {
		try (InputStream stream = CaveGearTests.class.getResourceAsStream(path)) {
			return stream != null;
		} catch (IOException e) {
			return false;
		}
	}

	// ---- Helpers ----

	static double armor(Item item) {
		return ((ArmorItem) item).getProtection();
	}

	static void wear(ServerPlayerEntity player, int pieces) {
		player.equipStack(EquipmentSlot.HEAD, pieces >= 3 ? new ItemStack(Fireglade.HEADBAND) : ItemStack.EMPTY);
		player.equipStack(EquipmentSlot.CHEST, pieces >= 1 ? new ItemStack(Fireglade.ROBES) : ItemStack.EMPTY);
		player.equipStack(EquipmentSlot.FEET, pieces >= 2 ? new ItemStack(Fireglade.SANDALS) : ItemStack.EMPTY);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	static Class<? extends Enum> tanLevel() throws ClassNotFoundException {
		return (Class<? extends Enum>) Class.forName("toughasnails.api.temperature.TemperatureLevel");
	}

	/** Sets {@code player}'s Tough As Nails temperature (ICY, COLD, NEUTRAL, WARM or HOT). */
	@SuppressWarnings({"unchecked", "rawtypes"})
	static void setTemperature(ServerPlayerEntity player, String level) throws Exception {
		Class<? extends Enum> levels = tanLevel();
		Object data = Class.forName("toughasnails.api.temperature.TemperatureHelper")
				.getMethod("getTemperatureData", net.minecraft.entity.player.PlayerEntity.class).invoke(null, player);
		Method set = Class.forName("toughasnails.api.temperature.ITemperature").getMethod("setLevel", levels);
		set.invoke(data, Enum.valueOf(levels, level));
	}

	static void checkAttack(Item tool, double damage, double speed) {
		AttributeModifiersComponent mods = new ItemStack(tool).getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT);
		double attack = 1.0, attackSpeed = 4.0;
		for (AttributeModifiersComponent.Entry entry : mods.modifiers()) {
			if (entry.attribute().equals(EntityAttributes.GENERIC_ATTACK_DAMAGE)) {
				attack += entry.modifier().value();
			} else if (entry.attribute().equals(EntityAttributes.GENERIC_ATTACK_SPEED)) {
				attackSpeed += entry.modifier().value();
			}
		}
		check(Math.abs(attack - damage) < 1e-6 && Math.abs(attackSpeed - speed) < 1e-6,
				tool + " should be " + damage + " damage / " + speed + " speed, is " + attack + " / " + attackSpeed);
	}

	private static BlockPos site(TestContext ctx, int dz, GiantMushroomShape shape) {
		ServerWorld world = ctx.getWorld();
		BlockPos at = ctx.getAbsolutePos(new BlockPos(0, 1, 0)).add(0, 0, dz);
		WolfDenTests.forceLoad(world, at, 24);
		net.minecraft.util.math.BlockBox box = shape.bounds;
		for (BlockPos p : BlockPos.iterate(at.add(box.getMinX() - 3, -1, box.getMinZ() - 3), at.add(box.getMaxX() + 3, box.getMaxY() + 3, box.getMaxZ() + 3))) {
			world.setBlockState(p, p.getY() == at.getY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
		}
		return at;
	}

	private static long capLeft(ServerWorld world, Mushroom m) {
		return m.capPositions().stream().filter(p -> world.getBlockState(p).getBlock() instanceof GiantCapBlock).count();
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
