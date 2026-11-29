package com.frostbound.test;

import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.PackTactics;
import com.frostbound.alpha.PackWolfEntity;
import com.frostbound.alpha.WolfAction;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Phase 2 of the Alpha fight, the duel: the intermission (nothing hurt, the pack up and on the ring),
 * the ring (unhurtable wolves that bite whoever comes close; outside it the Alpha heals), arrows
 * glancing off, and the Alpha's moves: the combo bite, reaching prey up on a pillar, and the Maul
 * breaking a raised shield. Also the pack's Shield Rip (phase 1).
 *
 * Every arena is far from the test and force-loaded (WolfDenTests.arena); a scenario starts at START.
 */
public class PhaseTwoTests implements FabricGameTest {
	private static final FrostboundConfig.AlphaWolfOptions CONFIG = FrostboundConfig.get().alphaWolf;
	private static final FrostboundConfig.PhaseTwo PHASE_TWO = CONFIG.phaseTwo;
	private static final int START = 10;

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
	public void intermissionThenThePackTakesTheRing(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2200, 16);
		Object[] s = new Object[3];
		int intermission = (int) Math.round(PHASE_TWO.intermissionSeconds * 20);
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, 0));
			List<PackWolfEntity> pack = alpha.spawnPack(3);
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(floor.add(5, 1, 0)));
			alpha.setTarget(player);
			alpha.setCallCooldown(100000);
			alpha.setRingCooldown(100000);
			alpha.setPincerCooldown(100000);
			s[0] = alpha;
			s[1] = pack;
			s[2] = player;
		});
		ctx.runAtTick(START + 3, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[1];
			DamageSource hit = ctx.getWorld().getDamageSources().playerAttack((PlayerEntity) s[2]);
			pack.forEach(wolf -> wolf.damage(hit, 100.0f));
		});
		ctx.runAtTick(START + 6, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[1];
			check(alpha.phase() == 2 && alpha.inIntermission(), "the pack down, phase 2 opens with the intermission");
			check(pack.stream().allMatch(PackWolfEntity::isDowned), "the pack is still down at the start of it");
			float before = alpha.getHealth();
			alpha.timeUntilRegen = 0;
			check(!alpha.damage(ctx.getWorld().getDamageSources().playerAttack((PlayerEntity) s[2]), 10.0f) && alpha.getHealth() == before,
					"nothing hurts the Alpha during the intermission");
		});
		ctx.runAtTick(START + 6 + intermission / 2, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[1];
			check(alpha.inIntermission(), "halfway through, it's still the intermission");
			check(alpha.barColor() == net.minecraft.entity.boss.BossBar.Color.BLUE, "the boss bar turns blue for the duel");
			check(pack.stream().noneMatch(PackWolfEntity::isDowned), "the pack gets up during the intermission");
		});
		ctx.runAtTick(START + 6 + intermission + 60, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[1];
			check(!alpha.inIntermission() && alpha.ringCenter() != null, "then the duel is on, round the ring");
			for (PackWolfEntity wolf : pack) {
				double off = Math.sqrt(PackTactics.horizontalSquaredDistance(wolf.getPos(), alpha.ringGuardPoint(wolf)));
				check(off < 2.5, "each wolf holds its spot on the ring, one is " + off + " off");
				check(wolf.isGuardingRing(), "and guards it");
				wolf.timeUntilRegen = 0;
				check(!wolf.damage(ctx.getWorld().getDamageSources().playerAttack((PlayerEntity) s[2]), 5.0f), "a ring wolf can't be hurt");
			}
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void leavingTheRingHealsTheAlpha(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2300, 18);
		Object[] s = new Object[2];
		float[] health = new float[1];
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = duelist(ctx, floor, 0);
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(floor.add(4, 1, 0)));
			alpha.setTarget(player);
			alpha.jumpToPhase(2, false);
			alpha.setMoveCooldown(100000);
			alpha.setMaulCooldown(100000);
			alpha.setLungeCooldown(100000);
			alpha.damage(ctx.getWorld().getDamageSources().playerAttack(player), 20.0f);
			s[0] = alpha;
			s[1] = player;
		});
		ctx.runAtTick(START + 30, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			check(alpha.getHealth() < alpha.hitchHealth(1) - 5.0f, "the Alpha is hurt");
			health[0] = alpha.getHealth();
			// Out past the ring.
			((PlayerEntity) s[1]).setPosition(alpha.ringCenter().add(alpha.ringRadius() + 3.0, 0.0, 0.0));
		});
		ctx.runAtTick(START + 30 + PHASE_TWO.outsideGraceTicks + 40, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			check(alpha.getHealth() > health[0] + 5.0f, "outside the ring the Alpha heals: " + health[0] + " → " + alpha.getHealth());
			check(alpha.getHealth() <= alpha.hitchHealth(1) + 0.01f, "never past the hitch the phase started at");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void arrowsGlanceOffInTheDuel(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2400, 10);
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = duelist(ctx, floor, 0);
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(floor.add(4, 1, 0)));
			alpha.setTarget(player);
			alpha.jumpToPhase(2, false);
			float before = alpha.getHealth();
			ArrowEntity arrow = new ArrowEntity(EntityType.ARROW, ctx.getWorld());
			arrow.setOwner(player);
			check(!alpha.damage(ctx.getWorld().getDamageSources().arrow(arrow, player), 9.0f) && alpha.getHealth() == before,
					"an arrow glances off the Alpha in the duel");
			alpha.timeUntilRegen = 0;
			check(alpha.damage(ctx.getWorld().getDamageSources().playerAttack(player), 6.0f) && alpha.getHealth() < before,
					"a sword doesn't");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 160)
	public void ringWolfBitesWhoeverComesClose(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2500, 18);
		Object[] s = new Object[3];
		float[] health = new float[1];
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = duelist(ctx, floor, 3);
			PigEntity pig = pig(ctx, floor.add(2, 1, 0));
			alpha.setTarget(pig);
			alpha.jumpToPhase(2, false);
			alpha.setMoveCooldown(100000);
			alpha.setMaulCooldown(100000);
			alpha.setLungeCooldown(100000);
			PackWolfEntity guard = alpha.requiredWolves().get(0);
			for (PackWolfEntity wolf : alpha.requiredWolves()) {
				Vec3d spot = alpha.ringGuardPoint(wolf);
				wolf.refreshPositionAndAngles(spot.x, spot.y, spot.z, 0.0f, 0.0f);
			}
			s[0] = alpha;
			s[1] = guard;
			s[2] = pig;
		});
		ctx.runAtTick(START + 10, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			PackWolfEntity guard = (PackWolfEntity) s[1];
			PigEntity pig = (PigEntity) s[2];
			// Right up against the ring, next to a wolf.
			Vec3d spot = alpha.ringGuardPoint(guard);
			Vec3d in = alpha.ringCenter().subtract(spot).multiply(1.0, 0.0, 1.0).normalize().multiply(1.5);
			pig.refreshPositionAndAngles(spot.x + in.x, spot.y, spot.z + in.z, 0.0f, 0.0f);
			health[0] = pig.getHealth();
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START + 10 || health[0] < 0) {
				return;
			}
			if (((PigEntity) s[2]).getHealth() < health[0]) {
				health[0] = -1;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 120, () -> {
			if (health[0] >= 0) {
				throw new GameTestException("no ring wolf bit the prey standing by it (" + ((PackWolfEntity) s[1]).getAction() + ")");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void alphaBitesInACombo(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2600, 12);
		Object[] s = new Object[2];
		int[] hits = {0};
		int[] first = {-1};
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = duelist(ctx, floor, 0);
			PigEntity pig = pig(ctx, floor.add(2, 1, 0));
			alpha.setTarget(pig);
			alpha.jumpToPhase(2, false);
			alpha.setMoveCooldown(100000);
			alpha.setMaulCooldown(100000);
			alpha.setLungeCooldown(0);
			s[0] = alpha;
			s[1] = pig;
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START || first[0] == -2) {
				return;
			}
			PigEntity pig = (PigEntity) s[1];
			if (pig.getHealth() < pig.getMaxHealth()) {
				hits[0]++;
				if (first[0] < 0) {
					first[0] = (int) ctx.getTick();
				}
				pig.setHealth(pig.getMaxHealth());
				pig.timeUntilRegen = 0;
			}
			if (first[0] > 0 && ctx.getTick() == first[0] + PHASE_TWO.comboGapTicks + 20) {
				check(hits[0] >= PHASE_TWO.comboBites, "the Alpha's bite comes as a combo of " + PHASE_TWO.comboBites + ", landed " + hits[0]);
				first[0] = -2;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 160, () -> {
			if (first[0] == -1) {
				throw new GameTestException("the Alpha never bit");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void pounceReachesPreyOnAPillar(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2700, 12);
		ServerWorld world = ctx.getWorld();
		Object[] s = new Object[2];
		float[] health = new float[1];
		ctx.runAtTick(START, () -> {
			for (int y = 1; y <= 4; y++) {
				world.setBlockState(floor.add(3, y, 0), Blocks.STONE.getDefaultState());
			}
			AlphaWolfEntity alpha = duelist(ctx, floor, 0);
			PigEntity pig = pig(ctx, floor.add(3, 5, 0));
			alpha.setTarget(pig);
			alpha.jumpToPhase(2, false);
			alpha.setMaulCooldown(100000);
			alpha.setProwlCooldown(100000);
			alpha.setMoveCooldown(0);
			s[0] = alpha;
			s[1] = pig;
			health[0] = pig.getHealth();
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START || health[0] < 0) {
				return;
			}
			if (((PigEntity) s[1]).getHealth() < health[0]) {
				health[0] = -1;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 160, () -> {
			if (health[0] >= 0) {
				throw new GameTestException("the Alpha never reached the prey 4 blocks up (" + ((AlphaWolfEntity) s[0]).getAction() + ")");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void maulBreaksARaisedShield(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2800, 12);
		Object[] s = new Object[2];
		int[] mark = {-1};
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = duelist(ctx, floor, 0);
			PlayerEntity player = blockingPlayer(ctx, Vec3d.ofBottomCenter(floor.add(3, 1, 0)), alpha.getPos());
			alpha.setTarget(player);
			alpha.jumpToPhase(2, false);
			alpha.setMoveCooldown(100000);
			alpha.setLungeCooldown(100000);
			alpha.setMaulCooldown(0);
			s[0] = alpha;
			s[1] = player;
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START || mark[0] == -2) {
				return;
			}
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			PlayerEntity player = (PlayerEntity) s[1];
			if (mark[0] < 0) {
				check(player.isBlocking(), "the player holds the shield up");
				if (alpha.getAction() == WolfAction.REARING) {
					mark[0] = (int) ctx.getTick();
				}
				return;
			}
			if (ctx.getTick() == mark[0] + PHASE_TWO.maulWindupTicks + 10) {
				check(!player.isBlocking() && player.getItemCooldownManager().isCoolingDown(Items.SHIELD),
						"the Maul tears a raised shield down");
				mark[0] = -2;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 120, () -> {
			if (mark[0] == -1) {
				throw new GameTestException("the Alpha never reared to Maul someone hiding behind a shield (" + ((AlphaWolfEntity) s[0]).getAction() + ")");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void shieldRipTearsTheGuardDown(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2900, 12);
		Object[] s = new Object[3];
		int[] mark = {-1};
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(-8, 1, 0));
			PackWolfEntity wolf = alpha.spawnPack(1).get(0);
			wolf.refreshPositionAndAngles(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 5.5, 0.0f, 0.0f);
			PlayerEntity player = blockingPlayer(ctx, Vec3d.ofBottomCenter(floor.add(0, 1, 0)), wolf.getPos());
			alpha.setTarget(player);
			alpha.setCallCooldown(100000);
			alpha.setRingCooldown(100000);
			alpha.setPincerCooldown(100000);
			alpha.setShieldRipCooldown(0);
			s[0] = alpha;
			s[1] = wolf;
			s[2] = player;
		});
		ctx.runAtTick(START + 2, () -> ((PackWolfEntity) s[1]).setLungeCooldown(0));
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START + 2 || mark[0] == -2) {
				return;
			}
			PackWolfEntity wolf = (PackWolfEntity) s[1];
			PlayerEntity player = (PlayerEntity) s[2];
			// Keeps facing the wolf, shield up.
			Vec3d to = wolf.getPos().subtract(player.getPos());
			float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
			player.setYaw(yaw);
			player.setHeadYaw(yaw);
			if (mark[0] < 0) {
				if (wolf.getAction() == WolfAction.RIP_WINDUP) {
					mark[0] = (int) ctx.getTick();
				}
				return;
			}
			if (player.getItemCooldownManager().isCoolingDown(Items.SHIELD)) {
				check(!player.isBlocking(), "the guard is down");
				mark[0] = -2;
				ctx.complete();
			} else if (ctx.getTick() > mark[0] + CONFIG.lungeWindupTicks + 30) {
				throw new GameTestException("the Shield Rip never tore the shield down");
			}
		});
		ctx.runAtTick(START + 150, () -> {
			if (mark[0] == -1) {
				throw new GameTestException("the wolf never went for the shield (" + ((PackWolfEntity) s[1]).getAction() + ")");
			}
		});
	}

	// --- Helpers ---

	/** An Alpha on its own (with {@code wolves} pack wolves), out of its first phase's reach. */
	private static AlphaWolfEntity duelist(TestContext ctx, BlockPos floor, int wolves) {
		AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, 0));
		alpha.spawnPack(wolves);
		alpha.setCallCooldown(100000);
		alpha.setRingCooldown(100000);
		alpha.setPincerCooldown(100000);
		return alpha;
	}

	/** A mock player at {@code at}, facing {@code facing}, holding a shield up (mock players don't tick, so it stays up). */
	private static PlayerEntity blockingPlayer(TestContext ctx, Vec3d at, Vec3d facing) {
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		player.setInvulnerable(true);
		Vec3d to = facing.subtract(at);
		float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
		player.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0.0f);
		player.setHeadYaw(yaw);
		player.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.SHIELD));
		player.setCurrentHand(Hand.OFF_HAND);
		try {
			// A shield only blocks once it's been up for 5 ticks.
			Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
			left.setAccessible(true);
			left.setInt(player, left.getInt(player) - 10);
		} catch (ReflectiveOperationException e) {
			throw new GameTestException("can't raise the shield: " + e);
		}
		return player;
	}

	private static PigEntity pig(TestContext ctx, BlockPos pos) {
		PigEntity pig = EntityType.PIG.create(ctx.getWorld());
		pig.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0f, 0.0f);
		pig.setAiDisabled(true);
		pig.setPersistent();
		ctx.getWorld().spawnEntity(pig);
		return pig;
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			com.frostbound.Frostbound.LOGGER.error("PhaseTwoTests: {}", message);
			throw new GameTestException(message);
		}
	}
}
