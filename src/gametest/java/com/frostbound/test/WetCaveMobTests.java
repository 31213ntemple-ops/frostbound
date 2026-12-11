package com.frostbound.test;

import com.frostbound.copper.CopperGear;
import com.frostbound.wetcaves.Entrapment;
import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.mobs.AncientDiscipleEntity;
import com.frostbound.wetcaves.mobs.ArchaicCryptidEntity;
import com.frostbound.wetcaves.mobs.CrypticHuskEntity;
import com.frostbound.wetcaves.mobs.CryptidEchoEntity;
import com.frostbound.wetcaves.mobs.ExaltedCryptidEntity;
import com.frostbound.wetcaves.mobs.OvergrownZombieEntity;
import com.frostbound.wetcaves.mobs.ReclaimedSkeletonEntity;
import com.frostbound.wetcaves.mobs.SonOfTheForestEntity;
import com.frostbound.wetcaves.mobs.WardShieldEntity;
import com.frostbound.wetcaves.monolith.PiglinCommanderEntity;
import com.frostbound.wetcaves.monolith.SpikedGloves;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PiglinEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.lang.reflect.Method;
import java.util.List;

/**
 * The Wet Forested Caves' mobs: their health (multiples of a zombie's 20), and each one's own mechanic, tested by what
 * it does to hits: the Overgrown Zombie's glyph ward, the Reclaimed Skeleton's shields broken in order, the Cryptic
 * Husk's split (and the visions going with it), the Archaic Cryptid knocked out of the air, the Son of the Forest's
 * shed into copper, the Ancient Disciple turning arrows from the front, the Exalted Cryptid's anchor, the Piglin
 * Commander shrugging off arrows and calling its guard; Entrapment biting as you strain; the Spiked Gloves' thorns
 * from behind.
 */
public class WetCaveMobTests implements FabricGameTest {
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void eachMobHasItsHealth(TestContext ctx) {
		Object[][] mobs = {
				{WetCaves.OVERGROWN_ZOMBIE, 40.0}, {WetCaves.RECLAIMED_SKELETON, 40.0}, {WetCaves.CRYPTIC_HUSK, 50.0},
				{WetCaves.ARCHAIC_CRYPTID, 50.0}, {WetCaves.SON_OF_THE_FOREST, 60.0}, {WetCaves.ANCIENT_DISCIPLE, 80.0},
				{WetCaves.EXALTED_CRYPTID, 100.0}, {WetCaves.PIGLIN_COMMANDER, 40.0}};
		for (Object[] m : mobs) {
			LivingEntity mob = (LivingEntity) ((EntityType<?>) m[0]).create(ctx.getWorld());
			check(mob != null && mob.getMaxHealth() == ((Double) m[1]).floatValue(),
					m[0] + " has " + m[1] + " health (" + (mob == null ? "none" : mob.getMaxHealth()) + ")");
			check(Text.translatable(((EntityType<?>) m[0]).getTranslationKey()).getString().indexOf('.') < 0, m[0] + " has a name");
			mob.discard();
		}
		{
			LivingEntity forestling = WetCaves.FORESTLING.create(ctx.getWorld());
			check(forestling != null && forestling.getMaxHealth() < 30, "the Forestling is weaker than a breeze (30)");
		}
		ctx.complete();
	}

	/** Every tree mob is quicker than a zombie (0.23), at the speed the config gives it. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void treeMobsAreQuick(TestContext ctx) {
		var o = WetCaves.options();
		Object[][] mobs = {
				{WetCaves.OVERGROWN_ZOMBIE, o.zombieSpeed}, {WetCaves.RECLAIMED_SKELETON, o.skeletonSpeed}, {WetCaves.FORESTLING, o.forestlingSpeed},
				{WetCaves.CRYPTIC_HUSK, o.huskSpeed}, {WetCaves.ARCHAIC_CRYPTID, o.cryptidSpeed}, {WetCaves.SON_OF_THE_FOREST, o.sonSpeed},
				{WetCaves.ANCIENT_DISCIPLE, o.discipleSpeed}, {WetCaves.EXALTED_CRYPTID, o.exaltedSpeed}};
		for (Object[] m : mobs) {
			LivingEntity mob = (LivingEntity) ((EntityType<?>) m[0]).create(ctx.getWorld());
			double speed = mob.getAttributeBaseValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
			check(Math.abs(speed - (Double) m[1]) < 1e-6, m[0] + " moves at its config speed " + m[1] + " (" + speed + ")");
			mob.discard();
		}
		check(o.zombieSpeed > 0.23 && o.skeletonSpeed > 0.25 && o.huskSpeed > 0.23 && o.cryptidSpeed > 0.3,
				"faster than the vanilla mobs they're built on by default");
		ctx.complete();
	}

	/**
	 * Mining living wood only wakes the trees' own mobs: the old placeholder pool (vanilla zombies, skeletons and
	 * spiders) is gone from the default and dropped from configs that still carry it, but a weight someone chose
	 * themselves stays.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void livingWoodWakesNoVanillaMobs(TestContext ctx) {
		check(new com.frostbound.config.FrostboundConfig().livingTrees.woodSpawnPool.keySet().stream().noneMatch(id -> id.startsWith("minecraft:")),
				"no vanilla mobs in the default pool");
		java.util.Map<String, Integer> old = new java.util.LinkedHashMap<>(java.util.Map.of("minecraft:zombie", 4, "minecraft:skeleton", 3,
				"minecraft:spider", 2, "frostbound:overgrown_zombie", 5));
		com.frostbound.config.FrostboundConfig.LivingTreeOptions.dropOldPlaceholders(old);
		check(old.equals(java.util.Map.of("frostbound:overgrown_zombie", 5)), "the old placeholders are dropped: " + old);
		java.util.Map<String, Integer> chosen = new java.util.LinkedHashMap<>(java.util.Map.of("minecraft:zombie", 7));
		com.frostbound.config.FrostboundConfig.LivingTreeOptions.dropOldPlaceholders(chosen);
		check(chosen.equals(java.util.Map.of("minecraft:zombie", 7)), "a weight set by hand is kept");
		ctx.complete();
	}

	/**
	 * Each mob's Blockbench project (tools/WetCaveMobModels.java) has the bones and animations its model class plays
	 * (client/wetcaves/WetCaveModels, ForestlingModel): its idle and walk, and one animation per move.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void mobModelsHaveTheirAnimations(TestContext ctx) {
		String[][] models = {
				{"overgrown_zombie", "idle walk attack throw_tell throw", "held_glyph glyph_chip"},
				{"reclaimed_skeleton", "idle walk attack", "branch"},
				{"forestling", "idle walk hop_tell hop spit_tell spit", "head jaw throat"},
				{"cryptic_husk", "idle walk attack split_tell split", "pendant"},
				{"archaic_cryptid", "stance idle walk attack dash_tell dash dash_recover ambush_tell hang fall", "jaw antlers cloak"},
				{"exalted_cryptid", "stance idle walk attack dash_tell dash dash_recover", "jaw antlers cloak crown"},
				{"son_of_the_forest", "idle walk swing swap charge shed rush_tell rush stunned", "antlers cape"},
				{"ancient_disciple", "idle walk parry ascend glyph_tell strike drained recharge", "halo robe"},
				{"piglin_commander", "stance idle walk rally swing swap", "jaw left_ear right_ear pauldron"}};
		for (String[] m : models) {
			com.google.gson.JsonObject model = modelJson(m[0]);
			java.util.Set<String> bones = new java.util.HashSet<>();
			model.getAsJsonArray("bones").forEach(b -> bones.add(b.getAsJsonObject().get("name").getAsString()));
			com.google.gson.JsonObject animations = model.getAsJsonObject("animations");
			for (String name : m[1].split(" ")) {
				check(animations.has(name), m[0] + " has a '" + name + "' animation (it has " + animations.keySet() + ")");
			}
			for (String bone : m[2].split(" ")) {
				check(bones.contains(bone), m[0] + " has a '" + bone + "' bone");
			}
			if (!m[0].equals("forestling")) {
				for (String biped : List.of("head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg")) {
					check(bones.contains(biped), m[0] + " keeps the biped's " + biped + " (armour and held items fit it)");
				}
			}
			for (String name : animations.keySet()) {
				for (String bone : animations.getAsJsonObject(name).getAsJsonObject("bones").keySet()) {
					check(bones.contains(bone), m[0] + "/" + name + " animates a bone it has (" + bone + ")");
				}
			}
		}
		ctx.complete();
	}

	private static com.google.gson.JsonObject modelJson(String name) {
		String path = "/assets/frostbound/blockbench/entity/" + name + ".json";
		try (var stream = WetCaveMobTests.class.getResourceAsStream(path)) {
			check(stream != null, path + " wasn't generated");
			return com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new GameTestException(path + ": " + e);
		}
	}

	/** Its glyph out: hits glance off until the glyph is mined (a pickaxe block); then it can be hurt again. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void overgrownZombieWardedByItsGlyph(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		OvergrownZombieEntity zombie = ctx.spawnEntity(WetCaves.OVERGROWN_ZOMBIE, 2, 2, 2);
		zombie.setAiDisabled(true);
		BlockPos glyph = ctx.getAbsolutePos(new BlockPos(6, 2, 6));
		world.setBlockState(glyph, WetCaves.ANCIENT_GLYPH.getDefaultState());
		check(WetCaves.ANCIENT_GLYPH.getDefaultState().isIn(BlockTags.PICKAXE_MINEABLE), "the glyph is mined with a pickaxe");
		invoke(zombie, OvergrownZombieEntity.class, "glyphSet", new Class<?>[] {BlockPos.class}, glyph);
		float health = zombie.getHealth();
		check(!zombie.damage(world.getDamageSources().generic(), 6) && zombie.getHealth() == health, "a hit glances off while the glyph stands");
		ctx.runAtTick(3, () -> world.setBlockState(glyph, Blocks.AIR.getDefaultState()));
		ctx.runAtTick(6, () -> {
			check(!zombie.isWarded(), "the ward lifts once the glyph is mined");
			check(zombie.damage(world.getDamageSources().generic(), 6) && zombie.getHealth() < health, "and it can be hurt");
			zombie.discard();
			ctx.complete();
		});
	}

	/** Four shields orbit it; it can't be hurt until all are broken, and only the marked one (in order) breaks. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void reclaimedSkeletonShieldsBreakInOrder(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ReclaimedSkeletonEntity skeleton = ctx.spawnEntity(WetCaves.RECLAIMED_SKELETON, 3, 2, 3);
		skeleton.setAiDisabled(true);
		ctx.runAtTick(3, () -> {
			List<WardShieldEntity> shields = world.getEntitiesByClass(WardShieldEntity.class, skeleton.getBoundingBox().expand(3), s -> s.owner() == skeleton);
			check(shields.size() == ReclaimedSkeletonEntity.SHIELDS, "four shields orbit it (" + shields.size() + ")");
			check(shields.stream().filter(WardShieldEntity::isMarked).count() == 1, "one of them is marked");
			check(!skeleton.damage(world.getDamageSources().generic(), 5), "it can't be hurt behind its shields");
			for (int i = 0; i < ReclaimedSkeletonEntity.SHIELDS; i++) {
				int next = skeleton.nextShield();
				WardShieldEntity marked = shields.stream().filter(s -> s.index() == next).findFirst().orElseThrow();
				check(marked.isMarked(), "the next in order is the marked one");
				WardShieldEntity other = shields.stream().filter(s -> !s.isRemoved() && s.index() != next).findFirst().orElse(null);
				if (other != null) {
					check(!other.damage(world.getDamageSources().generic(), 5) && !other.isRemoved(), "an unmarked shield doesn't break");
				}
				check(marked.damage(world.getDamageSources().generic(), 5) && marked.isRemoved(), "the marked one breaks");
				check(skeleton.nextShield() == next + 1, "and the next one lights up");
			}
			check(!skeleton.hasShields() && skeleton.damage(world.getDamageSources().generic(), 5), "with all four gone it can be hurt");
			skeleton.discard();
			ctx.complete();
		});
	}

	/** Under half health it splits into itself and two visions; kill the real one and the visions go too, dropping nothing. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void crypticHuskSplitsAndItsVisionsDieWithIt(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ArmorStandEntity target = ctx.spawnEntity(EntityType.ARMOR_STAND, 6, 2, 6);
		CrypticHuskEntity husk = ctx.spawnEntity(WetCaves.CRYPTIC_HUSK, 2, 2, 2);
		husk.setHealth(husk.getMaxHealth() * 0.4f);
		husk.setTarget(target);
		ctx.runAtTick(80, () -> {
			check(husk.hasSplit(), "it split under half health");
			List<CrypticHuskEntity> visions = world.getEntitiesByClass(CrypticHuskEntity.class, husk.getBoundingBox().expand(8), CrypticHuskEntity::isVision);
			check(visions.size() == 2 && husk.visions().size() == 2, "into two visions (" + visions.size() + ")");
			check(!husk.isVision(), "the real one isn't a vision");
			husk.kill();
		});
		ctx.runAtTick(90, () -> {
			List<CrypticHuskEntity> left = world.getEntitiesByClass(CrypticHuskEntity.class, new Box(ctx.getAbsolutePos(BlockPos.ORIGIN)).expand(12), LivingEntity::isAlive);
			check(left.isEmpty(), "the visions die with it (" + left.size() + " left)");
			target.discard();
			ctx.complete();
		});
	}

	/** Hit while it hangs in the air over you, it takes extra damage and falls without shooting. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void archaicCryptidKnockedOutOfTheAir(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ArmorStandEntity hitter = ctx.spawnEntity(EntityType.ARMOR_STAND, 6, 2, 6);
		ArchaicCryptidEntity standing = ctx.spawnEntity(WetCaves.ARCHAIC_CRYPTID, 1, 2, 1);
		ArchaicCryptidEntity hanging = ctx.spawnEntity(WetCaves.ARCHAIC_CRYPTID, 4, 2, 1);
		standing.initialize(world, world.getLocalDifficulty(standing.getBlockPos()), net.minecraft.entity.SpawnReason.COMMAND, null);
		standing.setAiDisabled(true);
		hanging.setAiDisabled(true);
		check(standing.getEquippedStack(EquipmentSlot.FEET).isOf(Items.IRON_BOOTS), "it wears iron boots");
		hanging.setAction(ArchaicCryptidEntity.HANG);
		hanging.setNoGravity(true);
		standing.damage(world.getDamageSources().mobAttack(hitter), 10);
		hanging.damage(world.getDamageSources().mobAttack(hitter), 10);
		float a = standing.getMaxHealth() - standing.getHealth(), b = hanging.getMaxHealth() - hanging.getHealth();
		check(b > a * 1.1f, "hanging, it takes more (" + b + " against " + a + ")");
		check(hanging.action() == ArchaicCryptidEntity.FALL && !hanging.hasNoGravity(), "and falls, its shot lost");
		standing.discard();
		hanging.discard();
		hitter.discard();
		ctx.complete();
	}

	/** Iron and Thorns with a shield to start; under half health it sheds into Protection IV copper and a Rush shield. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void sonOfTheForestShedsIntoCopper(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		SonOfTheForestEntity son = ctx.spawnEntity(WetCaves.SON_OF_THE_FOREST, 3, 2, 3);
		son.initialize(world, world.getLocalDifficulty(son.getBlockPos()), net.minecraft.entity.SpawnReason.COMMAND, null);
		check(son.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.IRON_CHESTPLATE)
				&& level(world, son.getEquippedStack(EquipmentSlot.CHEST), Enchantments.THORNS) > 0, "iron armour with Thorns");
		check(son.getOffHandStack().isOf(Items.SHIELD), "a shield in its off hand");
		son.disableShield(40);
		check(son.shieldDisabled(), "an axe can put its shield down");
		son.setHealth(son.getMaxHealth() * 0.45f);
		ctx.runAtTick(70, () -> {
			check(son.hasShed(), "it shed its iron under half health");
			ItemStack chest = son.getEquippedStack(EquipmentSlot.CHEST);
			check(chest.isOf(CopperGear.COPPER_CHESTPLATE) && level(world, chest, Enchantments.PROTECTION) == 4, "into Protection IV copper");
			check(son.getOffHandStack().isOf(WetCaves.COPPER_SHIELD) && level(world, son.getOffHandStack(), WetCaves.RUSH) == 1,
					"with a copper shield of Rush");
			son.discard();
			ctx.complete();
		});
	}

	/** Arrows from in front glance off its sword; from behind they hit. Its sword has Entrapping. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void ancientDiscipleTurnsArrowsFromTheFront(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		AncientDiscipleEntity disciple = ctx.spawnEntity(WetCaves.ANCIENT_DISCIPLE, 3, 2, 3);
		disciple.initialize(world, world.getLocalDifficulty(disciple.getBlockPos()), net.minecraft.entity.SpawnReason.COMMAND, null);
		disciple.setAiDisabled(true);
		disciple.setYaw(0);
		disciple.setBodyYaw(0);
		disciple.setHeadYaw(0);
		check(disciple.getMainHandStack().isOf(Items.GOLDEN_SWORD) && WetCaves.entrapping(disciple.getMainHandStack(), disciple) == 3,
				"a gold sword of Entrapping III");
		ArrowEntity front = new ArrowEntity(EntityType.ARROW, world);
		front.setPosition(disciple.getPos().add(0, 1, 3));
		ArrowEntity behind = new ArrowEntity(EntityType.ARROW, world);
		behind.setPosition(disciple.getPos().add(0, 1, -3));
		float health = disciple.getHealth();
		check(!disciple.damage(world.getDamageSources().arrow(front, null), 6) && disciple.getHealth() == health, "an arrow from in front is turned aside");
		check(disciple.damage(world.getDamageSources().arrow(behind, null), 6) && disciple.getHealth() < health, "one from behind hits");
		disciple.discard();
		ctx.complete();
	}

	/** At 66% it sends out its anchor; breaking the anchor (one hit) takes every echo with it. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void exaltedCryptidSendsAnAnchor(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ExaltedCryptidEntity exalted = ctx.spawnEntity(WetCaves.EXALTED_CRYPTID, 3, 2, 3);
		exalted.setAiDisabled(true);
		check(!exalted.anchorSent(), "no anchor at full health");
		exalted.setHealth(exalted.getMaxHealth() * 0.6f);
		ctx.runAtTick(3, () -> {
			check(exalted.anchorSent() && exalted.anchorStands(), "an anchor at 60%");
			List<CryptidEchoEntity> echoes = world.getEntitiesByClass(CryptidEchoEntity.class, exalted.getBoundingBox().expand(6), CryptidEchoEntity::isAnchor);
			check(echoes.size() == 1 && echoes.get(0).getMaxHealth() <= 1.0f, "one anchor, one hit to break");
			echoes.get(0).damage(world.getDamageSources().generic(), 2);
		});
		ctx.runAtTick(6, () -> {
			check(!exalted.anchorStands(), "broken, the anchor is gone");
			exalted.discard();
			ctx.complete();
		});
	}

	/** Arrows glance off it; under 66% health it calls one or two sword piglins (who won't zombify). */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void piglinCommanderShrugsOffArrowsAndCallsItsGuard(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ArmorStandEntity target = ctx.spawnEntity(EntityType.ARMOR_STAND, 7, 2, 7);
		PiglinCommanderEntity commander = ctx.spawnEntity(WetCaves.PIGLIN_COMMANDER, 2, 2, 2);
		ArrowEntity arrow = new ArrowEntity(EntityType.ARROW, world);
		arrow.setPosition(commander.getPos().add(0, 1, 3));
		float health = commander.getHealth();
		check(!commander.damage(world.getDamageSources().arrow(arrow, null), 8) && commander.getHealth() == health, "arrows glance off");
		check(commander.isFireImmune(), "it doesn't burn");
		commander.setHealth(commander.getMaxHealth() * 0.6f);
		commander.setTarget(target);
		ctx.runAtTick(70, () -> {
			check(commander.calls() == 1, "it called its guard once under 66% (" + commander.calls() + ")");
			List<PiglinEntity> guard = world.getEntitiesByClass(PiglinEntity.class, commander.getBoundingBox().expand(6), p -> true);
			check(guard.size() >= 1 && guard.size() <= 2, "one or two piglins (" + guard.size() + ")");
			check(guard.stream().allMatch(p -> p.getMainHandStack().isOf(Items.GOLDEN_SWORD)
					&& (Boolean) invoke(p, net.minecraft.entity.mob.AbstractPiglinEntity.class, "isImmuneToZombification", new Class<?>[0])),
					"with gold swords, never zombifying");
			guard.forEach(MobEntity::discard);
			commander.discard();
			target.discard();
			ctx.complete();
		});
	}

	/** Entrapped: slowed, and every few blocks of straining the vines bite; standing still they don't. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void entrapmentBitesAsYouStrain(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		OvergrownZombieEntity still = ctx.spawnEntity(WetCaves.OVERGROWN_ZOMBIE, 1, 2, 1);
		OvergrownZombieEntity moving = ctx.spawnEntity(WetCaves.OVERGROWN_ZOMBIE, 1, 2, 5);
		for (OvergrownZombieEntity z : List.of(still, moving)) {
			z.setAiDisabled(true);
		}
		double speed = still.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
		Entrapment.apply(still, 200, 0);
		Entrapment.apply(moving, 200, 0);
		check(Entrapment.isEntrapped(still) && still.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) < speed, "entrapped and slowed");
		Vec3d start = moving.getPos();
		for (int t = 2; t <= 9; t++) {
			int step = t - 1;
			ctx.runAtTick(t, () -> moving.setPosition(start.add(0.9 * (step % 2 == 1 ? 1 : 0), 0, 0)));
		}
		ctx.runAtTick(14, () -> {
			check(still.getHealth() == still.getMaxHealth(), "standing still, nothing bites");
			check(moving.getHealth() < moving.getMaxHealth(), "straining, the vines bite");
			still.discard();
			moving.discard();
			ctx.complete();
		});
	}

	/** Worn in the glove slot: +4 armour, and thorns on whatever hits you from behind (not from in front). */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void spikedGlovesStrikeBackFromBehind(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.setPosition(ctx.getAbsolutePos(new BlockPos(3, 2, 3)).toBottomCenterPos());
		player.setYaw(0);
		player.setBodyYaw(0);
		var slot = TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory().get("hand").get("glove");
		check(slot != null, "players have a glove slot");
		slot.setStack(0, new ItemStack(WetCaves.SPIKED_GLOVES));
		check(SpikedGloves.wearing(player), "the gloves are worn");
		check(new ItemStack(WetCaves.SPIKED_GLOVES).isIn(SpikedGloves.TAG), "they have the Spiked Guard passive");

		OvergrownZombieEntity behind = ctx.spawnEntity(WetCaves.OVERGROWN_ZOMBIE, 3, 2, 1);
		OvergrownZombieEntity front = ctx.spawnEntity(WetCaves.OVERGROWN_ZOMBIE, 3, 2, 5);
		behind.setAiDisabled(true);
		front.setAiDisabled(true);
		check(SpikedGloves.fromBehind(player, behind) && !SpikedGloves.fromBehind(player, front), "behind is behind");
		invoke(null, SpikedGloves.class, "strikeBack", new Class<?>[] {net.minecraft.entity.player.PlayerEntity.class,
				net.minecraft.entity.damage.DamageSource.class}, player, world.getDamageSources().mobAttack(behind));
		invoke(null, SpikedGloves.class, "strikeBack", new Class<?>[] {net.minecraft.entity.player.PlayerEntity.class,
				net.minecraft.entity.damage.DamageSource.class}, player, world.getDamageSources().mobAttack(front));
		check(behind.getHealth() < behind.getMaxHealth(), "thorns on the one behind");
		check(front.getHealth() == front.getMaxHealth(), "none on the one in front");
		var modifiers = ((SpikedGloves.GlovesItem) WetCaves.SPIKED_GLOVES).getModifiers(new ItemStack(WetCaves.SPIKED_GLOVES), null, player,
				net.minecraft.util.Identifier.of("frostbound", "test"));
		check(modifiers.get(EntityAttributes.GENERIC_ARMOR).stream().mapToDouble(m -> m.value()).sum() == WetCaves.options().glovesArmor,
				"+" + WetCaves.options().glovesArmor + " armour");
		behind.discard();
		front.discard();
		ctx.complete();
	}

	/** The Spiked Guard passive's tooltip, from the config. */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void spikedGuardTooltipText(TestContext ctx) {
		check(SpikedGloves.PASSIVE.title().getString().equals("Spiked Guard"), "Spiked Guard");
		String desc = SpikedGloves.PASSIVE.description().getString();
		check(desc.contains("+4 armor") && desc.contains("from behind"), "the description says what it does: " + desc);
		check(Text.translatable("item.frostbound.spiked_gloves").getString().equals("Spiked Gloves"), "Spiked Gloves");
		ctx.complete();
	}

	private static int level(ServerWorld world, ItemStack stack, RegistryKey<Enchantment> key) {
		return world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(key).map(e -> EnchantmentHelper.getLevel(e, stack)).orElse(0);
	}

	static Object invoke(Object target, Class<?> owner, String name, Class<?>[] types, Object... args) {
		try {
			Method m = owner.getDeclaredMethod(name, types);
			m.setAccessible(true);
			return m.invoke(target, args);
		} catch (ReflectiveOperationException e) {
			throw new GameTestException(name + ": " + e);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
