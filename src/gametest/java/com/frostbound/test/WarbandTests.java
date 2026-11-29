package com.frostbound.test;

import com.frostbound.config.FrostboundConfig;
import com.frostbound.drycaves.CaveWitherSkeleton;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.drycaves.Warbands;
import com.frostbound.drycaves.WitherMageEntity;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.DyeColor;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.List;

/** Wither warbands: a Mage with its Soldiers and Archers, their formation, volleys, the Mage's fall and the spoils. */
public class WarbandTests implements FabricGameTest {
	private static final FrostboundConfig.DryCavesOptions OPTIONS = FrostboundConfig.get().dryCaves;

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void aMageBringsItsBand(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		floor(ctx, 8);
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, 4, 4);
		List<CaveWitherSkeleton> band = mage.raiseBand(world, SpawnReason.STRUCTURE);
		check(band.size() == 1 + OPTIONS.bandSoldiers + OPTIONS.bandArchers, "the Mage comes with 2 Soldiers and 2 Archers, got " + band.size());
		check(band.stream().filter(m -> m instanceof CaveWitherSkeleton.Soldier).count() == OPTIONS.bandSoldiers
				&& band.stream().filter(m -> m instanceof CaveWitherSkeleton.Archer).count() == OPTIONS.bandArchers, "two of each");
		check(band.stream().allMatch(m -> mage.getUuid().equals(m.warband()) && m.isPersistent()), "all of one band (the Mage's), kept");
		check(band.stream().allMatch(m -> m.squaredDistanceTo(mage) < 5 * 5), "round the Mage");
		check(Warbands.band(mage.getUuid()) != null && Warbands.band(mage.getUuid()).size() == 5, "the band is known, five strong");
		CaveWitherSkeleton soldier = band.stream().filter(m -> m instanceof CaveWitherSkeleton.Soldier).findFirst().orElseThrow();
		check(soldier.getOffHandStack().isOf(Items.SHIELD) && soldier.getOffHandStack().get(DataComponentTypes.BASE_COLOR) == DyeColor.BLACK,
				"a Soldier carries a black shield");
		check(!WitherMageEntity.canSpawnMage(DryCaves.WITHER_MAGE, world, SpawnReason.NATURAL, mage.getBlockPos().east(10), Random.create(1)),
				"no second band spawns within " + OPTIONS.bandSpacing + " blocks");
		band.forEach(MobEntity::discard);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void soldiersShieldTheBandUntilTheMageFalls(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		floor(ctx, 8);
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, 2, 2);
		CaveWitherSkeleton.Soldier soldier = spawn(ctx, DryCaves.WITHER_SOLDIER, 6, 2);
		Warbands.form(mage, List.of(mage, soldier));
		ArrowEntity arrow = new ArrowEntity(EntityType.ARROW, world);
		float before = soldier.getHealth();
		soldier.damage(world.getDamageSources().arrow(arrow, null), 10.0f);
		float taken = before - soldier.getHealth();
		check(Math.abs(taken - 10.0f * OPTIONS.soldierProjectileDamage) < 0.6f, "an arrow does 40% to a Soldier while its Mage lives, took " + taken);
		CaveWitherSkeleton.Minion minion = spawn(ctx, DryCaves.WITHER_MINION, 3, 3);
		minion.setSummoned(true);

		mage.kill();
		check(!minion.isAlive() || minion.isRemoved(), "the Mage's summoned minions crumble when it dies");
		check(soldier.hasStatusEffect(StatusEffects.SLOWNESS) && soldier.hasStatusEffect(StatusEffects.WEAKNESS), "the rest are staggered");
		check(Warbands.band(mage.getUuid()).isLeaderless() && !Warbands.ledBy(soldier), "and leaderless");
		soldier.timeUntilRegen = 0;
		before = soldier.getHealth();
		soldier.damage(world.getDamageSources().arrow(arrow, null), 4.0f);
		check(before - soldier.getHealth() > 3.5f, "arrows hurt a leaderless Soldier fully, took " + (before - soldier.getHealth()));
		soldier.discard();
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void soldiersFormALineBetweenTheMageAndItsTarget(TestContext ctx) {
		Vec3d mage = new Vec3d(0, 0, 0), target = new Vec3d(10, 0, 0);
		Vec3d left = Warbands.guardSpot(mage, target, 0, 2), right = Warbands.guardSpot(mage, target, 1, 2);
		check(Math.abs(left.x - OPTIONS.lineDistance) < 1e-6 && Math.abs(right.x - OPTIONS.lineDistance) < 1e-6,
				"the line is " + OPTIONS.lineDistance + " in front of the Mage, towards the target");
		check(Math.abs(left.z + 0.8) < 1e-6 && Math.abs(right.z - 0.8) < 1e-6, "the two Soldiers side by side, 1.6 apart");
		check(Warbands.guardSpot(mage, target, 0, 1).z == 0, "one Soldier stands in the middle");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 140)
	public void soldiersHoldTheLine(TestContext ctx) {
		// The test's own 8 blocks (neighbouring tests clear theirs), so the distances shrink for it.
		double line = OPTIONS.lineDistance, engage = OPTIONS.engageRange, keep = OPTIONS.mageKeepBack;
		OPTIONS.lineDistance = 2.0;
		OPTIONS.engageRange = 1.5;
		OPTIONS.mageKeepBack = 5.0;
		floor(ctx, 8);
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, 0, 4);
		CaveWitherSkeleton.Soldier soldier = spawn(ctx, DryCaves.WITHER_SOLDIER, 1, 0);
		ArmorStandEntity dummy = dummy(ctx, 7, 4);
		Warbands.form(mage, List.of(mage, soldier));
		mage.setTarget(dummy);
		soldier.setTarget(dummy);
		ctx.runAtTick(100, () -> {
			try {
				Vec3d spot = Warbands.guardSpot(mage.getPos(), dummy.getPos(), 0, 1);
				check(soldier.getPos().distanceTo(spot) < 1.8, "the Soldier takes its place in the line, " + soldier.getPos().distanceTo(spot) + " off");
				check(soldier.distanceTo(dummy) > OPTIONS.engageRange, "and holds it rather than charging a target that stays away");
				check(mage.distanceTo(dummy) > OPTIONS.mageKeepBack - 1.6, "the Mage keeps back behind it, " + mage.distanceTo(dummy));
			} finally {
				OPTIONS.lineDistance = line;
				OPTIONS.engageRange = engage;
				OPTIONS.mageKeepBack = keep;
				List.of(mage, soldier, dummy).forEach(e -> e.discard());
			}
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 100)
	public void theMageCallsVolleys(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		floor(ctx, 8);
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, 0, 0);
		CaveWitherSkeleton.Archer archer = spawn(ctx, DryCaves.WITHER_ARCHER, 1, 1);
		archer.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new net.minecraft.item.ItemStack(Items.BOW));
		ArmorStandEntity dummy = dummy(ctx, 7, 7);
		Warbands.form(mage, List.of(mage, archer));
		mage.setTarget(dummy);
		archer.setTarget(dummy);
		check(mage.callVolley(world) == 1 && archer.isVolleyOrdered(), "the Mage's horn orders its Archer's volley");
		int tell = OPTIONS.volleyTellTicks;
		ctx.runAtTick(tell / 2, () -> check(archer.isUsingItem(), "the Archer draws during the tell"));
		ctx.runAtTick(tell + 6, () -> {
			List<PersistentProjectileEntity> shot = world.getEntitiesByClass(PersistentProjectileEntity.class,
					new Box(archer.getBlockPos()).expand(12), a -> a.getOwner() == archer);
			check(shot.size() >= OPTIONS.volleyArrows, "then looses " + OPTIONS.volleyArrows + " arrows at once, " + shot.size());
			shot.forEach(PersistentProjectileEntity::discard);
			List.of(mage, archer, dummy).forEach(e -> e.discard());
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void theBandSharesItsTarget(TestContext ctx) {
		floor(ctx, 8);
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, 2, 2);
		CaveWitherSkeleton.Archer archer = spawn(ctx, DryCaves.WITHER_ARCHER, 5, 2);
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.refreshPositionAndAngles(ctx.getAbsolutePos(new BlockPos(5, 2, 6)), 0, 0);
		Warbands.form(mage, List.of(mage, archer));
		mage.setTarget(player);
		ctx.runAtTick(22, () -> {
			check(archer.getTarget() == player, "what the Mage fights, its Archer fights");
			List.of(mage, archer).forEach(e -> e.discard());
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void aDefeatedBandLeavesSpoils(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		floor(ctx, 8);
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		WitherMageEntity mage = spawn(ctx, DryCaves.WITHER_MAGE, 2, 2);
		CaveWitherSkeleton.Soldier soldier = spawn(ctx, DryCaves.WITHER_SOLDIER, 5, 5);
		Warbands.form(mage, List.of(mage, soldier));
		mage.damage(world.getDamageSources().playerAttack(player), 1000.0f);
		Box around = new Box(ctx.getAbsolutePos(new BlockPos(0, 0, 0))).expand(12);
		check(world.getEntitiesByClass(ItemEntity.class, around, i -> i.getStack().isOf(Items.GOLD_INGOT)).isEmpty(),
				"no spoils while a member stands");
		soldier.damage(world.getDamageSources().playerAttack(player), 1000.0f);
		List<ItemEntity> gold = world.getEntitiesByClass(ItemEntity.class, around, i -> i.getStack().isOf(Items.GOLD_INGOT));
		check(!gold.isEmpty() && gold.stream().mapToInt(i -> i.getStack().getCount()).sum() >= 4, "the last kill drops the spoils (4-8 gold)");
		check(Warbands.band(mage.getUuid()) == null, "and the band is done");
		world.getEntitiesByClass(ItemEntity.class, around, i -> true).forEach(ItemEntity::discard);
		world.getEntitiesByClass(net.minecraft.entity.ExperienceOrbEntity.class, around, i -> true).forEach(e -> e.discard());
		ctx.complete();
	}

	// ---- Helpers ----

	/**
	 * A stone floor at y 1 across {@code size}×{@code size}, clear above (the world's kept between runs). Stay within
	 * the test's own 8 blocks: neighbouring tests clear theirs, entities included.
	 */
	private static void floor(TestContext ctx, int size) {
		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				ctx.setBlockState(new BlockPos(x, 1, z), Blocks.STONE.getDefaultState());
				for (int y = 2; y < 6; y++) {
					ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());
				}
			}
		}
	}

	/**
	 * A target that stands still and can't be hurt: an armour stand (a pig would be taken away, no farm animals in the
	 * cold, and a zombie turned Frozen).
	 */
	private static ArmorStandEntity dummy(TestContext ctx, int x, int z) {
		ArmorStandEntity stand = ctx.spawnEntity(EntityType.ARMOR_STAND, x, 2, z);
		stand.setInvulnerable(true);
		return stand;
	}

	private static <T extends MobEntity> T spawn(TestContext ctx, EntityType<T> type, int x, int z) {
		T mob = ctx.spawnEntity(type, x, 2, z);
		mob.setPersistent();
		return mob;
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
