package com.frostbound.test;

import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.AlphaWolves;
import com.frostbound.alpha.PackWolfEntity;
import com.frostbound.alpha.WolfAction;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.List;

/**
 * Phase 1 of the Alpha fight: the pack goes down instead of dying and the last one down starts phase 2,
 * summoned wolves are optional and vanish, the Alpha takes a tenth of the damage but a howl still breaks
 * on the full hit, and the pack's moves: Close the Ring, Hamstring, Pull Down, and the Alpha's Rebuff.
 */
public class PhaseOneTests implements FabricGameTest {
	private static final FrostboundConfig.AlphaWolfOptions CONFIG = FrostboundConfig.get().alphaWolf;
	private static final FrostboundConfig.PhaseOne PHASE_ONE = CONFIG.phaseOne;
	private static final int START = 10;

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 60)
	public void packGoesDownAndTheLastOneStartsPhaseTwo(TestContext ctx) {
		AlphaWolfEntity alpha = ctx.spawnEntity(AlphaWolves.ALPHA_WOLF, 1, 2, 1);
		List<PackWolfEntity> pack = alpha.spawnPack(3);
		pack.forEach(wolf -> wolf.setAiDisabled(true));
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		player.setInvulnerable(true);
		player.setPosition(Vec3d.ofCenter(ctx.getAbsolutePos(new BlockPos(6, 2, 6))));
		alpha.setTarget(player);
		alpha.setCallCooldown(100000);
		alpha.setRingCooldown(100000);
		alpha.setPincerCooldown(100000);
		DamageSource hit = ctx.getWorld().getDamageSources().playerAttack(player);
		float max = alpha.getMaxHealth();
		float hitch = alpha.hitchHealth(1);
		ctx.runAtTick(3, () -> {
			check(alpha.phase() == 1 && alpha.requiredWolves().size() == 3, "a fresh fight is phase 1 with 3 wolves to bring down");
			PackWolfEntity first = pack.get(0);
			first.damage(hit, 100.0f);
			check(first.isAlive() && first.isDowned() && first.getHealth() == 1.0f, "in phase 1 a pack wolf goes down instead of dying");
			first.timeUntilRegen = 0;
			check(!first.damage(hit, 100.0f) && first.isAlive(), "a downed wolf can't be hurt");
			check(first.getTarget() == null && alpha.packSize() == 3, "a downed wolf is out of the fight (pack of 3, the Alpha and 2 standing)");
			check(alpha.isDesperate(), "with 2 left standing the pack is desperate");
		});
		ctx.runAtTick(5, () -> {
			float expected = hitch + (max - hitch) * 2 / 3;
			check(Math.abs(alpha.getHealth() - expected) < 0.05f, "one wolf down of three takes a third of the bar to the hitch: "
					+ expected + " expected, " + alpha.getHealth());
			float before = alpha.getHealth();
			alpha.timeUntilRegen = 0;
			alpha.damage(hit, 30.0f);
			check(before - alpha.getHealth() <= 30.0f * PHASE_ONE.alphaDamageTaken + 0.01f && before > alpha.getHealth(),
					"in phase 1 the Alpha takes a tenth of a hit: " + (before - alpha.getHealth()));
			alpha.timeUntilRegen = 0;
			alpha.damage(ctx.getWorld().getDamageSources().generic(), 1000.0f);
			check(alpha.phase() == 1 && alpha.getHealth() > hitch, "hitting the Alpha never ends phase 1 while the pack stands");
		});
		ctx.runAtTick(7, () -> {
			pack.get(1).damage(hit, 100.0f);
			pack.get(2).damage(hit, 100.0f);
			check(pack.get(2).isDowned(), "the last wolf goes down too");
		});
		ctx.runAtTick(10, () -> {
			check(alpha.phase() == 2, "the last wolf down starts phase 2, phase is " + alpha.phase());
			check(Math.abs(alpha.getHealth() - hitch) < 0.01f, "phase 2 starts at the hitch, health " + alpha.getHealth());
			check(alpha.inIntermission() && pack.stream().allMatch(PackWolfEntity::isDowned),
					"it opens with the intermission, the pack still down (they get up during it)");
			alpha.skipIntermission();
		});
		ctx.runAtTick(13, () -> {
			for (PackWolfEntity wolf : pack) {
				check(!wolf.isDowned() && wolf.getHealth() == wolf.getMaxHealth(), "by the end of the intermission the downed are up and healed: "
						+ wolf.getAction() + " " + wolf.getHealth());
			}
			pack.get(0).timeUntilRegen = 0;
			check(!pack.get(0).damage(hit, 100.0f) && pack.get(0).isAlive(), "in phase 2 the pack holds the ring and can't be hurt");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void summonedWolvesAreOptionalAndVanish(TestContext ctx) {
		AlphaWolfEntity alpha = ctx.spawnEntity(AlphaWolves.ALPHA_WOLF, 1, 2, 1);
		PackWolfEntity wolf = alpha.spawnPack(1).get(0);
		wolf.setAiDisabled(true);
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		player.setInvulnerable(true);
		player.setPosition(Vec3d.ofCenter(ctx.getAbsolutePos(new BlockPos(6, 2, 6))));
		alpha.setTarget(player);
		alpha.setCallCooldown(100000);
		alpha.setRingCooldown(100000);
		alpha.setPincerCooldown(100000);
		DamageSource hit = ctx.getWorld().getDamageSources().playerAttack(player);
		Object[] summoned = new Object[1];
		ctx.runAtTick(3, () -> {
			float alphaHealth = alpha.getHealth();
			check(alpha.answerCall() == PHASE_ONE.wolvesPerHowl, "a phase 1 howl summons " + PHASE_ONE.wolvesPerHowl);
			check(alpha.getHealth() == alphaHealth, "the howl doesn't heal the Alpha in phase 1");
			List<PackWolfEntity> extra = alpha.getPack().stream().filter(PackWolfEntity::isSummoned).toList();
			check(extra.size() == PHASE_ONE.wolvesPerHowl, "the newcomers are summoned wolves");
			check(extra.stream().allMatch(w -> w.getMaxHealth() == (float) PHASE_ONE.summonedHealth),
					"summoned wolves have " + PHASE_ONE.summonedHealth + " health");
			check(alpha.requiredWolves().size() == 1, "summoned wolves aren't needed to end phase 1");
			extra.get(0).damage(hit, 100.0f);
			check(!extra.get(0).isAlive(), "a summoned wolf dies instead of going down");
			alpha.answerCall();
			alpha.answerCall();
			long alive = alpha.getPack().stream().filter(PackWolfEntity::isSummoned).count();
			check(alive == PHASE_ONE.maxSummoned, "never more than " + PHASE_ONE.maxSummoned + " summoned alive, " + alive);
			summoned[0] = alpha.getPack().stream().filter(PackWolfEntity::isSummoned).toList();
			wolf.damage(hit, 100.0f);
		});
		ctx.runAtTick(6, () -> {
			check(alpha.phase() == 2, "the one required wolf down ends phase 1");
			@SuppressWarnings("unchecked") List<PackWolfEntity> extra = (List<PackWolfEntity>) summoned[0];
			check(extra.stream().allMatch(PackWolfEntity::isRemoved), "summoned wolves vanish when phase 2 starts");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 120)
	public void phaseOneHowlBreaksOnTheFullHit(TestContext ctx) {
		AlphaWolfEntity alpha = ctx.spawnEntity(AlphaWolves.ALPHA_WOLF, 1, 2, 1);
		List<PackWolfEntity> pack = alpha.spawnPack(2);
		pack.forEach(wolf -> wolf.setAiDisabled(true));
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		player.setInvulnerable(true);
		player.setPosition(Vec3d.ofCenter(ctx.getAbsolutePos(new BlockPos(7, 2, 7))));
		alpha.setTarget(player);
		alpha.setRingCooldown(100000);
		alpha.setPincerCooldown(100000);
		alpha.setCallCooldown(0);
		float[] health = new float[1];
		ctx.runAtTick(10, () -> {
			check(alpha.isCalling(), "with its howl ready the Alpha howls");
			check(!alpha.holdsPackBack(), "in phase 1 the pack fights on through the howl");
			health[0] = alpha.getHealth();
			alpha.timeUntilRegen = 0;
			// A copper sword's hit and a bit: under a tenth of it reaches the Alpha, but all of it counts against the howl.
			alpha.damage(ctx.getWorld().getDamageSources().playerAttack(player), (float) PHASE_ONE.howlInterruptDamage + 0.5f);
		});
		ctx.runAtTick(12, () -> {
			check(!alpha.isCalling(), "a hit worth " + PHASE_ONE.howlInterruptDamage + " cuts the howl off");
			check(health[0] - alpha.getHealth() < 1.5f, "but barely scratches the Alpha: " + (health[0] - alpha.getHealth()));
			int retry = (int) Math.round(PHASE_ONE.interruptedRetrySeconds * 20);
			check(Math.abs(alpha.callCooldown() - retry) <= 4, "it tries again in " + retry + " ticks, waits " + alpha.callCooldown());
			check(alpha.getPack().stream().noneMatch(PackWolfEntity::isSummoned), "an interrupted howl summons nobody");
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 160)
	public void alphaRebuffsWhoeverCrowdsIt(TestContext ctx) {
		AlphaWolfEntity alpha = ctx.spawnEntity(AlphaWolves.ALPHA_WOLF, 2, 2, 2);
		List<PackWolfEntity> pack = alpha.spawnPack(2);
		pack.forEach(wolf -> wolf.setAiDisabled(true));
		PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
		Vec3d at = Vec3d.ofBottomCenter(ctx.getAbsolutePos(new BlockPos(4, 2, 2)));
		player.setPosition(at);
		alpha.setTarget(player);
		alpha.setCallCooldown(100000);
		alpha.setRingCooldown(100000);
		alpha.setPincerCooldown(100000);
		int[] mark = {-1};
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() < 2 || mark[0] == -2) {
				return;
			}
			player.setHealth(player.getMaxHealth());
			if (mark[0] < 0) {
				player.setPosition(at); // standing over it
				if (alpha.getAction() == WolfAction.CROUCH) {
					mark[0] = (int) ctx.getTick();
					check(ctx.getTick() >= PHASE_ONE.rebuffAfterTicks, "it only snarls after being crowded a while");
				}
				return;
			}
			if (ctx.getTick() == mark[0] + PHASE_ONE.rebuffWindupTicks + 3) {
				Vec3d push = player.getVelocity();
				Vec3d away = player.getPos().subtract(alpha.getPos()).multiply(1.0, 0.0, 1.0).normalize();
				check(push.x * away.x + push.z * away.z > 0.3, "the swat throws the player away from the Alpha: " + push);
				mark[0] = -2;
				ctx.complete();
			}
		});
		ctx.runAtTick(120, () -> {
			if (mark[0] == -1) {
				throw new GameTestException("the Alpha never snarled at the player crowding it");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void closeTheRingCatchesWhoStaysPut(TestContext ctx) {
		this.closeTheRing(ctx, -1800, false);
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
	public void steppingOutOfTheRingDodgesIt(TestContext ctx) {
		this.closeTheRing(ctx, -1900, true);
	}

	/** s: alpha, pig, wolves. mark: the tick the order was seen. */
	private void closeTheRing(TestContext ctx, int dz, boolean dodge) {
		BlockPos floor = WolfDenTests.arena(ctx, dz, 12);
		Object[] s = new Object[3];
		int[] mark = {-1};
		float[] health = {0.0f};
		int lockAt = PHASE_ONE.ringWindupTicks - PHASE_ONE.ringLockTicks;
		int landAt = PHASE_ONE.ringWindupTicks + AlphaWolfEntity.RingRush.AIR_TICKS;
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, -9));
			List<PackWolfEntity> pack = alpha.spawnPack(4);
			PigEntity pig = pig(ctx, floor.add(0, 1, 0));
			Vec3d c = pig.getPos();
			Vec3d[] spots = {c.add(4.5, 0, 0), c.add(-4.5, 0, 0), c.add(0, 0, 4.5), c.add(0.3, 0, -4.5)};
			for (int i = 0; i < 4; i++) {
				pack.get(i).refreshPositionAndAngles(spots[i].x, spots[i].y, spots[i].z, 0.0f, 0.0f);
			}
			alpha.setTarget(pig);
			alpha.setCallCooldown(100000);
			alpha.setPincerCooldown(100000);
			alpha.setLungeCooldown(100000);
			pack.forEach(wolf -> wolf.setLungeCooldown(100000));
			alpha.setRingCooldown(5);
			s[0] = alpha;
			s[1] = pig;
			s[2] = pack;
			health[0] = pig.getHealth();
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START) {
				return;
			}
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			PigEntity pig = (PigEntity) s[1];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[2];
			int tick = (int) ctx.getTick();
			if (mark[0] < 0 && alpha.rush() != null) {
				mark[0] = tick;
				check(alpha.getAction() == WolfAction.COMMANDING && alpha.holdsPackBack(), "the Alpha barks the order, and the pack holds its bites");
			}
			if (mark[0] < 0) {
				return;
			}
			int t = tick - mark[0];
			if (t == 6) {
				long crouched = pack.stream().filter(w -> w.getAction() == WolfAction.CROUCH).count();
				check(crouched >= PHASE_ONE.ringMinWolves, "every wolf round the prey crouches, " + crouched + " did");
			}
			if (dodge && t == lockAt + 2) {
				// The ring has stopped following: step out of it.
				pig.refreshPositionAndAngles(pig.getX() + 3.5, pig.getY(), pig.getZ() + 1.0, 0.0f, 0.0f);
			}
			if (t == landAt + 3) {
				boolean hurt = pig.getHealth() < health[0];
				if (dodge) {
					check(!hurt, "stepping out of the ring once it locks dodges it");
				} else {
					check(hurt && health[0] - pig.getHealth() >= PHASE_ONE.ringDamage - 0.01, "staying inside takes " + PHASE_ONE.ringDamage
							+ ", took " + (health[0] - pig.getHealth()));
				}
				long winded = pack.stream().filter(w -> w.getAction() == WolfAction.RECOVERING).count();
				check(winded >= PHASE_ONE.ringMinWolves, "after the leap the wolves stand winded together, " + winded + " did");
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 80, () -> {
			if (mark[0] < 0) {
				throw new GameTestException("the Alpha never gave the order to close the ring");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 220)
	public void hamstringLatchesFromBehindAndLetsGoWhenHit(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2000, 10);
		Object[] s = new Object[3];
		int[] mark = {-1};
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, 8));
			PackWolfEntity wolf = alpha.spawnPack(1).get(0);
			PigEntity pig = pig(ctx, floor.add(0, 1, 0));
			pig.setYaw(0.0f);
			pig.setHeadYaw(0.0f);
			pig.setBodyYaw(0.0f); // looking along +z: behind it is -z
			wolf.refreshPositionAndAngles(pig.getX() + 0.3, pig.getY(), pig.getZ() - 5.0, 0.0f, 0.0f);
			alpha.setTarget(pig);
			alpha.setCallCooldown(100000);
			alpha.setPincerCooldown(100000);
			alpha.setRingCooldown(100000);
			alpha.setHamstringCooldown(0);
			s[0] = alpha;
			s[1] = wolf;
			s[2] = pig;
		});
		ctx.runAtTick(START + 2, () -> ((PackWolfEntity) s[1]).setLungeCooldown(0));
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START + 2 || mark[0] == -2) {
				return;
			}
			PackWolfEntity wolf = (PackWolfEntity) s[1];
			PigEntity pig = (PigEntity) s[2];
			pig.setHealth(pig.getMaxHealth());
			pig.setHeadYaw(0.0f);
			if (mark[0] < 0) {
				if (wolf.getAction() == WolfAction.LATCHED) {
					mark[0] = (int) ctx.getTick();
				}
				return;
			}
			int t = (int) ctx.getTick() - mark[0];
			if (t == 2) {
				StatusEffectInstance slow = pig.getStatusEffect(StatusEffects.SLOWNESS);
				check(slow != null && slow.getAmplifier() == PHASE_ONE.hamstringSlownessLevel - 1,
						"a Hamstring slows its prey (Slowness " + PHASE_ONE.hamstringSlownessLevel + ")");
			}
			if (t == 4) {
				check(wolf.getAction() == WolfAction.LATCHED, "it holds on");
				wolf.damage(ctx.getWorld().getDamageSources().generic(), 1.0f);
			} else if (t == 6) {
				check(wolf.getAction() != WolfAction.LATCHED, "hit, it lets go");
				mark[0] = -2;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 160, () -> {
			if (mark[0] == -1) {
				throw new GameTestException("the wolf behind never latched on (" + ((PackWolfEntity) s[1]).getAction() + ")");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 220)
	public void pullDownReachesPreyOnAPerch(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -2100, 10);
		ServerWorld world = ctx.getWorld();
		Object[] s = new Object[3];
		float[] health = new float[1];
		ctx.runAtTick(START, () -> {
			// A 3-high stump, the prey on top.
			for (int y = 1; y <= 3; y++) {
				world.setBlockState(floor.add(0, y, 0), Blocks.STONE.getDefaultState());
			}
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, 8));
			PackWolfEntity wolf = alpha.spawnPack(1).get(0);
			PigEntity pig = pig(ctx, floor.add(0, 4, 0));
			wolf.refreshPositionAndAngles(pig.getX() + 1.6, floor.getY() + 1, pig.getZ(), 90.0f, 0.0f);
			alpha.setTarget(pig);
			alpha.setCallCooldown(100000);
			alpha.setPincerCooldown(100000);
			alpha.setRingCooldown(100000);
			s[0] = alpha;
			s[1] = wolf;
			s[2] = pig;
			health[0] = pig.getHealth();
		});
		ctx.runAtTick(START + 2, () -> ((PackWolfEntity) s[1]).setLungeCooldown(0));
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START + 2 || health[0] < 0) {
				return;
			}
			PigEntity pig = (PigEntity) s[2];
			if (pig.getHealth() < health[0]) {
				health[0] = -1;
				ctx.complete();
			}
		});
		ctx.runAtTick(START + 180, () -> {
			if (health[0] >= 0) {
				throw new GameTestException("no wolf reached the prey 3 blocks up (" + ((PackWolfEntity) s[1]).getAction() + ")");
			}
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 120)
	public void oneTappingASleepingWolfWakesThePack(TestContext ctx) {
		BlockPos center = WolfDenTests.arena(ctx, -3000, com.frostbound.alpha.den.WolfDenLayout.RADIUS + 2);
		Object[] s = new Object[2];
		ctx.runAtTick(START - 4, () -> s[0] = com.frostbound.alpha.den.WolfDenPiece.place(ctx.getWorld(), center,
				com.frostbound.alpha.den.WolfDenLayout.generate(77L), net.minecraft.util.math.BlockBox.infinite(), true));
		ctx.runAtTick(START + 2, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			check(alpha != null && alpha.isSleeping(), "the den's Alpha is asleep");
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(center.add(3, 1, 0)));
			PackWolfEntity wolf = alpha.getPack().stream().filter(w -> w != alpha).findFirst().orElseThrow();
			check(wolf.isSleeping(), "so is its pack");
			// One blow, more than it has.
			wolf.damage(ctx.getWorld().getDamageSources().playerAttack(player), 100.0f);
			check(wolf.isAlive() && wolf.isDowned(), "a wolf one-tapped in its sleep goes down instead of dying");
			s[1] = wolf;
		});
		ctx.runAtTick(START + 5, () -> {
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			check(alpha.getAction() == WolfAction.WAKING || !alpha.getAction().isResting(), "and the Alpha wakes, is " + alpha.getAction());
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 260)
	public void theAssaultIsFiveAndTheFlankHoldsBack(TestContext ctx) {
		BlockPos floor = WolfDenTests.arena(ctx, -3100, 16);
		Object[] s = new Object[3];
		int[] flankBites = {0};
		int[] mark = {-1};
		ctx.runAtTick(START, () -> {
			AlphaWolfEntity alpha = WolfDenTests.spawnAlpha(ctx, floor.add(0, 1, -12));
			List<PackWolfEntity> pack = alpha.spawnPack(10);
			for (int i = 0; i < pack.size(); i++) {
				double a = i * Math.PI * 2.0 / pack.size();
				pack.get(i).refreshPositionAndAngles(floor.getX() + 0.5 + Math.cos(a) * 6, floor.getY() + 1, floor.getZ() + 0.5 + Math.sin(a) * 6, 0.0f, 0.0f);
			}
			PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
			player.setInvulnerable(true);
			player.setPosition(Vec3d.ofBottomCenter(floor.add(0, 1, 0)));
			alpha.setTarget(player);
			alpha.setCallCooldown(100000);
			alpha.setRingCooldown(100000);
			alpha.setPincerCooldown(100000);
			s[0] = alpha;
			s[1] = pack;
			s[2] = player;
		});
		ctx.runAtEveryTick(() -> {
			if (ctx.getTick() <= START + 60 || mark[0] == -2) {
				return;
			}
			AlphaWolfEntity alpha = (AlphaWolfEntity) s[0];
			@SuppressWarnings("unchecked") List<PackWolfEntity> pack = (List<PackWolfEntity>) s[1];
			PlayerEntity player = (PlayerEntity) s[2];
			player.setHealth(player.getMaxHealth());
			long assault = pack.stream().filter(alpha::isAssault).count();
			check(assault == PHASE_ONE.assaultSize, "the pack attacks in a group of " + PHASE_ONE.assaultSize + ", is " + assault);
			if (mark[0] < 0) {
				// Standing in the middle: the flank keeps its distance and doesn't bite.
				flankBites[0] += (int) pack.stream().filter(w -> !alpha.isAssault(w) && w.isLunging()
						&& w.squaredDistanceTo(player) > PHASE_ONE.flankBiteRange * PHASE_ONE.flankBiteRange + 4).count();
				if (ctx.getTick() == START + 160) {
					check(flankBites[0] == 0, "flankers shouldn't come in while the prey keeps away from them, " + flankBites[0] + " ticks did");
					double assaultAway = pack.stream().filter(alpha::isAssault).mapToDouble(w -> w.distanceTo(player)).average().orElse(0);
					double flankAway = pack.stream().filter(w -> !alpha.isAssault(w)).mapToDouble(w -> w.distanceTo(player)).average().orElse(0);
					check(flankAway > assaultAway + 1.5, "the flank holds further out: assault " + assaultAway + ", flank " + flankAway);
					// Walk up to a flanker.
					PackWolfEntity flanker = pack.stream().filter(w -> !alpha.isAssault(w)).findFirst().orElseThrow();
					Vec3d at = flanker.getPos().add(player.getPos().subtract(flanker.getPos()).normalize().multiply(2.0));
					player.setPosition(at);
					mark[0] = (int) ctx.getTick();
				}
			} else {
				player.setPosition(player.getPos());
				if (pack.stream().anyMatch(w -> !alpha.isAssault(w) && w.isLunging())) {
					mark[0] = -2;
					ctx.complete();
				} else if (ctx.getTick() > mark[0] + 80) {
					throw new GameTestException("a flanker never bit the prey that walked up to it");
				}
			}
		});
	}

	// --- Helpers ---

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
			// Failures thrown from scheduled steps don't reach the log on their own.
			com.frostbound.Frostbound.LOGGER.error("PhaseOneTests: {}", message);
			throw new GameTestException(message);
		}
	}
}
