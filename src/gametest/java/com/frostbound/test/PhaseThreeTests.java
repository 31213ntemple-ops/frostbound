package com.frostbound.test;

import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.PackWolfEntity;
import com.frostbound.alpha.WolfAction;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.List;

/**
 * Phase 3 of the Alpha fight, the Siphon: the pack kneels, is called in one by one and drained (the
 * Alpha untouchable meanwhile), each wolf drained making the Alpha bigger and stronger; a wolf cut down
 * on its way in gives it nothing; then the last duel.
 */
public class PhaseThreeTests implements FabricGameTest {
	private static final FrostboundConfig.PhaseThree PHASE_THREE = FrostboundConfig.get().alphaWolf.phaseThree;
	private static final int START = 10;

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 600)
	public void siphonDrainsThePackAndFeedsTheAlpha(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -3300, 16);
		Object[] s = new Object[3];
		float[] before = new float[2];
		boolean[] seen = new boolean[3]; // kneeling, drained part-way, called
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, 0));
			List<PackWolfEntity> pack = alpha.spawnPack(2);
			pack.get(0).refreshPositionAndAngles(floor.getX() + 6.5, floor.getY() + 1, floor.getZ() + 0.5, 0.0f, 0.0f);
			pack.get(1).refreshPositionAndAngles(floor.getX() - 5.5, floor.getY() + 1, floor.getZ() + 0.5, 0.0f, 0.0f);
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(floor.add(0, 1, 10)));
			alpha.setTarget(player);
			alpha.jumpToPhase(3, true);
			before[0] = alpha.getScale();
			before[1] = (float) alpha.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
			s[0] = alpha;
			s[1] = pack;
			s[2] = player;
		});
		ctx.runAtTick(START + 3, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			check(alpha.phase() == 3 && alpha.isSiphoning(), "phase 3 opens with the Siphon");
			alpha.timeUntilRegen = 0;
			check(!alpha.damage(ctx.getWorld().getDamageSources().playerAttack((PlayerEntity) s[2]), 10.0f), "nothing hurts the Alpha while it feeds");
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START + 3 || s[0] == null) {
				return;
			}
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[1];
			for (PackWolfEntity wolf : pack) {
				if (wolf.isRemoved()) {
					continue;
				}
				seen[0] |= wolf.getAction() == WolfAction.KNEELING;
				seen[1] |= wolf.getAction() == WolfAction.SIPHONED && wolf.drain() > 0.3f && wolf.drain() < 0.9f;
				seen[2] |= wolf.getAction() == WolfAction.CALLED;
			}
			if (!alpha.isFeeding() && pack.stream().allMatch(PackWolfEntity::isRemoved)) {
				check(seen[0] && seen[2], "the pack kneels, then is called in one by one");
				check(seen[1], "and each is drained at the Alpha's jaws, a bit at a time");
				check(alpha.siphonStacks() == 2, "two wolves drained, two stacks: " + alpha.siphonStacks());
				check(alpha.getScale() > before[0] + 0.05f, "the Alpha grows with what it feeds on: " + before[0] + " → " + alpha.getScale());
				check(alpha.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) >= before[1] + 2 * PHASE_THREE.stackDamage - 0.01,
						"and bites harder");
				check(alpha.hitMultiplier() > 1.0f, "and its big moves hit harder");
				alpha.timeUntilRegen = 0;
				check(alpha.damage(ctx.getWorld().getDamageSources().playerAttack((PlayerEntity) s[2]), 10.0f),
						"then the last duel: it can be hurt again");
				s[0] = null;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 560, () -> {
			if (s[0] != null) {
				throw new GameTestException("the Siphon never finished (stacks " + ((AlphaWolfEntity) s[0]).siphonStacks() + ")");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 300)
	public void cuttingDownACalledWolfStarvesTheAlpha(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -3400, 16);
		Object[] s = new Object[3];
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, 0));
			PackWolfEntity wolf = alpha.spawnPack(1).get(0);
			wolf.refreshPositionAndAngles(floor.getX() + 8.5, floor.getY() + 1, floor.getZ() + 0.5, 0.0f, 0.0f);
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(floor.add(9, 1, 2)));
			alpha.setTarget(player);
			alpha.jumpToPhase(3, true);
			s[0] = alpha;
			s[1] = wolf;
			s[2] = player;
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START || s[0] == null) {
				return;
			}
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			PackWolfEntity wolf = (PackWolfEntity) s[1];
			if (wolf.isAlive() && wolf.isCalled()) {
				// On its way in: cut it down.
				wolf.damage(ctx.getWorld().getDamageSources().playerAttack((PlayerEntity) s[2]), 100.0f);
				check(!wolf.isAlive(), "in phase 3 the pack is mortal");
			}
			if (!wolf.isAlive() && !alpha.isSiphoning()) {
				check(alpha.siphonStacks() == 0, "a wolf killed before it's drained gives the Alpha nothing, stacks " + alpha.siphonStacks());
				s[0] = null;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 260, () -> {
			if (s[0] != null) {
				throw new GameTestException("the wolf was never called, or the Siphon never ended");
			}
		});
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			com.frostbound.Frostbound.LOGGER.error("PhaseThreeTests: {}", message);
			throw new GameTestException(message);
		}
	}
}
