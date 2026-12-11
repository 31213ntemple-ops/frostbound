package com.frostbound.test;

import com.frostbound.config.FrostboundConfig;
import com.frostbound.livingtrees.LivingBarkBlock;
import com.frostbound.livingtrees.LivingTreeShape;
import com.frostbound.livingtrees.LivingTrees;
import com.frostbound.livingtrees.LivingWoodBlock;
import com.frostbound.livingtrees.TreeSpawns;
import com.frostbound.materials.Materials;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.List;
import java.util.Map;

/**
 * Living wood, a living tree's flesh ({@link LivingWoodBlock}), and what wakes in it ({@link TreeSpawns}): the tree is
 * made of grown wood and placed wood isn't; where a woken mob lands (on open ground outside the tree with room round it, never in your tunnel);
 * the emergence (small and untouchable in the hole, an arc out to roomy ground, glowing, then a normal mob);
 * Unrest slowing the miner's wood until it's gone; the ping when it's left alone; and what wakes nothing (placed wood,
 * creative, past the cap). The tests that spawn mobs wait for the box's chunks to tick entities first ({@link Script}).
 * The tests that change the config each run in a batch of their own, so they don't change it
 * under each other. Spiders stand in for the tree's mobs (they don't burn in the sun). Each test builds a box "tree" (bark round grown wood, on stone) well away from the others.
 */
public class LivingWoodTests implements FabricGameTest {
	private static final FrostboundConfig.LivingTreeOptions OPTIONS = FrostboundConfig.get().livingTrees;
	/** The box tree: 7 blocks a side (-3..3 round its middle column), on a stone floor, its middle 4 blocks up. */
	private static final int HALF = 3;

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void fleshIsGrownLivingWood(TestContext ctx) {
		check(LivingTreeShape.FLESH.isOf(Materials.LIVING_WOOD) && LivingTreeShape.FLESH.get(LivingWoodBlock.GROWN),
				"a tree's flesh is grown living wood");
		LivingTreeShape shape = LivingTreeShape.generate(42L);
		check(!shape.positions(LivingTreeShape::isFlesh).isEmpty(), "a generated tree has grown wood inside");
		check(!Materials.LIVING_WOOD.getDefaultState().get(LivingWoodBlock.GROWN), "living wood from the item (placed) isn't grown");
		check(Materials.LIVING_WOOD.getDefaultState().isIn(BlockTags.AXE_MINEABLE), "living wood is an axe block");
		check(Text.translatable("block.frostbound.living_wood").getString().equals("Living Wood"), "Living Wood");
		check(TreeSpawns.UNREST.value().getName().getString().equals("Unrest"), "the effect is called Unrest");
		ctx.complete();
	}

	/**
	 * A mob woken in the middle of the tree lands on the ground outside it, out in the open (about landingDistance from
	 * where it woke, not against the trunk), with room all round it; ground that's cluttered close in sends it further
	 * out, to where there's room; with a tunnel dug to the middle, still on the open ground, never in the tunnel.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE)
	public void wokenMobsLandOutsideWithRoom(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos mid = box(ctx, 6200);
		world.setBlockState(mid, Blocks.AIR.getDefaultState());
		TreeSpawns.Landing landing = TreeSpawns.landing(world, mid, EntityType.ZOMBIE, null);
		checkLanding(world, mid, landing, "a zombie from the middle");
		double out = Math.sqrt(landing.pos().getSquaredDistance(mid.getX(), landing.pos().getY(), mid.getZ()));
		check(Math.abs(out - OPTIONS.landingDistance) <= 1.5, "about landingDistance out (" + out + ")");

		// Pillars scattered over the floor out to 7.5 blocks: no room there, so it lands beyond them.
		for (BlockPos p : BlockPos.iterate(mid.add(-10, -HALF, -10), mid.add(10, -HALF, 10))) {
			double across = Math.sqrt(p.getSquaredDistance(mid.getX(), p.getY(), mid.getZ()));
			if (!inBox(mid, p) && across <= 7.5 && (p.getX() + p.getZ()) % 3 == 0) {
				for (int y = 0; y <= 2 * HALF + 6; y++) {
					world.setBlockState(p.up(y), Blocks.COBBLESTONE.getDefaultState());
				}
			}
		}
		TreeSpawns.Landing roomy = TreeSpawns.landing(world, mid, EntityType.ZOMBIE, null);
		checkLanding(world, mid, roomy, "a zombie past the clutter");
		check(roomy.pos().getSquaredDistance(mid.getX(), roomy.pos().getY(), mid.getZ()) > 7.5 * 7.5, "beyond the clutter (" + roomy.pos() + ")");

		// A tunnel from the side to the middle: still out on the ground, not down the tunnel.
		for (int x = 1; x <= HALF; x++) {
			world.setBlockState(mid.east(x), Blocks.AIR.getDefaultState());
			world.setBlockState(mid.east(x).up(), Blocks.AIR.getDefaultState());
		}
		checkLanding(world, mid, TreeSpawns.landing(world, mid, EntityType.ZOMBIE, null), "a zombie from the end of a tunnel");
		for (BlockPos p : BlockPos.iterate(mid.add(-10, -HALF, -10), mid.add(10, HALF + 6, 10))) {
			if (!inBox(mid, p)) {
				world.setBlockState(p, Blocks.AIR.getDefaultState());
			}
		}
		clear(world, mid);
		ctx.complete();
	}

	/**
	 * Mining grown wood (in survival) wakes a mob in the hole: small, glowing, untouchable, passing through blocks. The
	 * miner gets Unrest, and grown wood mines at unrestWoodSpeed for them (placed wood as ever). It flies out and lands
	 * on the ground outside the tree: not stuck in anything, full size, a normal mob again, glowing for glowTicks. Once
	 * it's gone, Unrest lifts.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 700, batchId = "living_wood_mining")
	public void miningGrownWoodWakesAMob(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos mid = box(ctx, 6400);
		Script script = new Script(ctx, world, mid);
		Restore restore = new Restore();
		OPTIONS.woodSpawnChance = 1.0;
		OPTIONS.woodSpawnPool = Map.of("minecraft:spider", 1);
		OPTIONS.proficiencyPool = false;
		OPTIONS.pingTicks = 100000;
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.setPosition(mid.east(HALF + 2).toBottomCenterPos());
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		player.setOnGround(true);
		BlockState grown = world.getBlockState(mid.up());
		float plain = grown.calcBlockBreakingDelta(player, world, mid.up());
		script.at(0, () -> check(player.interactionManager.tryBreakBlock(mid), "the player mines the middle of the tree"));

		MobEntity[] mob = new MobEntity[1];
		int stir = OPTIONS.stirTicks;
		script.at(Math.max(1, stir / 2), () -> {
			List<MobEntity> woken = woken(world, mid);
			check(woken.size() == 1, "one mob woke, found " + woken.size());
			mob[0] = woken.get(0);
			check(mob[0].getType() == EntityType.SPIDER, "from the pool");
			check(mob[0].getPos().squaredDistanceTo(mid.toBottomCenterPos()) < 0.3 * 0.3, "it stirs in the hole it was mined out of");
			check(mob[0].getScale() < 0.5f, "small at first (" + mob[0].getScale() + ")");
			check(mob[0].isInvulnerable() && mob[0].noClip && mob[0].isAiDisabled(), "untouchable and passing through the wood while it emerges");
			check(mob[0].hasStatusEffect(StatusEffects.GLOWING), "glowing, to be seen through the bark");
			check(player.hasStatusEffect(TreeSpawns.UNREST), "the miner has Unrest");
			float slowed = grown.calcBlockBreakingDelta(player, world, mid.up());
			check(Math.abs(slowed - plain * OPTIONS.unrestWoodSpeed) < 1e-5, "grown wood mines at unrestWoodSpeed: " + slowed + " vs " + plain);
			BlockState placed = grown.with(LivingWoodBlock.GROWN, false);
			check(Math.abs(placed.calcBlockBreakingDelta(player, world, mid.up()) - plain) < 1e-5, "placed wood mines as ever");
		});
		int out = stir + OPTIONS.arcMaxTicks + 3;
		script.at(out, () -> {
			TreeSpawns.Woken woken = mob[0].getAttached(TreeSpawns.WOKEN);
			check(woken != null && !woken.emerging(), "it's landed after its flight (arcMaxTicks at most)");
			check(!inBox(mid, mob[0].getBlockPos()), "outside the tree (" + mob[0].getBlockPos() + ")");
			check(world.isSpaceEmpty(mob[0]), "not stuck in anything at " + mob[0].getBlockPos());
			check(Math.abs(mob[0].getScale() - 1) < 1e-4, "full size");
			check(!mob[0].isInvulnerable() && !mob[0].noClip && !mob[0].isAiDisabled() && !mob[0].hasNoGravity(), "a normal mob again");
			check(mob[0].hasStatusEffect(StatusEffects.GLOWING), "glowing, so it can be found");
			check(woken.owner().equals(player.getUuid()), "it knows who woke it");
			mob[0].setAiDisabled(true);
		});
		script.at(out + OPTIONS.glowTicks + 2, () -> {
			check(!mob[0].hasStatusEffect(StatusEffects.GLOWING), "the glow lasts glowTicks");
			check(player.hasStatusEffect(TreeSpawns.UNREST), "Unrest lasts while it's about");
			mob[0].discard();
		});
		script.at(out + OPTIONS.glowTicks + 16, () -> {
			check(!player.hasStatusEffect(TreeSpawns.UNREST), "Unrest lifts once it's gone");
			restore.run();
			clear(world, mid);
			ctx.complete();
		});
		script.start();
	}

	/** Not hurt for pingTicks, a woken mob glows again; a hit from a player puts the ping off. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 640, batchId = "living_wood_ping")
	public void aMobLeftAlonePings(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos mid = box(ctx, 6600);
		Script script = new Script(ctx, world, mid);
		Restore restore = new Restore();
		OPTIONS.woodSpawnPool = Map.of("minecraft:spider", 1);
		OPTIONS.proficiencyPool = false;
		OPTIONS.glowTicks = 40;
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		MobEntity[] woke = new MobEntity[1];
		script.at(0, () -> {
			world.setBlockState(mid, Blocks.AIR.getDefaultState());
			woke[0] = TreeSpawns.wake(world, mid, player);
			check(woke[0] != null, "a mob woke");
		});
		int out = OPTIONS.stirTicks + OPTIONS.arcMaxTicks + 3;
		script.at(out, () -> {
			MobEntity mob = woke[0];
			mob.setAiDisabled(true);
			TreeSpawns.Woken woken = mob.getAttached(TreeSpawns.WOKEN);
			check(!woken.emerging(), "it's out");
			mob.removeStatusEffect(StatusEffects.GLOWING);
			// Left alone for pingTicks.
			mob.setAttached(TreeSpawns.WOKEN, new TreeSpawns.Woken(woken.owner(), world.getTime() - OPTIONS.pingTicks, false));
		});
		script.at(out + 12, () -> {
			MobEntity mob = woke[0];
			check(mob.hasStatusEffect(StatusEffects.GLOWING), "left alone, it pings: it glows again");
			check(world.getTime() - mob.getAttached(TreeSpawns.WOKEN).quietSince() <= 12, "and the next ping is pingTicks from now");
			mob.removeStatusEffect(StatusEffects.GLOWING);
			// Due again in 5 ticks, but a player hits it.
			TreeSpawns.Woken woken = mob.getAttached(TreeSpawns.WOKEN);
			mob.setAttached(TreeSpawns.WOKEN, new TreeSpawns.Woken(woken.owner(), world.getTime() - OPTIONS.pingTicks + 5, false));
			mob.setHealth(mob.getMaxHealth());
			check(mob.damage(world.getDamageSources().playerAttack(player), 1.0f), "the hit lands");
		});
		script.at(out + 30, () -> {
			MobEntity mob = woke[0];
			check(!mob.hasStatusEffect(StatusEffects.GLOWING), "hurt by a player, it doesn't ping");
			mob.discard();
			restore.run();
			clear(world, mid);
			ctx.complete();
		});
		script.start();
	}

	/** Placed wood wakes nothing, nor grown wood mined in creative; and one player has at most maxAwakePerPlayer about. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 460, batchId = "living_wood_nothing")
	public void whatWakesNothing(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		BlockPos mid = box(ctx, 6800);
		Script script = new Script(ctx, world, mid);
		Restore restore = new Restore();
		OPTIONS.woodSpawnChance = 1.0;
		OPTIONS.woodSpawnPool = Map.of("minecraft:spider", 1);
		OPTIONS.proficiencyPool = false;
		OPTIONS.maxAwakePerPlayer = 1;
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		script.at(0, () -> {
			world.setBlockState(mid, Materials.LIVING_WOOD.getDefaultState());
			check(player.interactionManager.tryBreakBlock(mid), "mines placed wood");
			check(woken(world, mid).isEmpty(), "placed wood wakes nothing");
			player.changeGameMode(GameMode.CREATIVE);
			check(player.interactionManager.tryBreakBlock(mid.up()), "mines grown wood in creative");
			check(woken(world, mid).isEmpty(), "nothing wakes for a player in creative");
			player.changeGameMode(GameMode.SURVIVAL);
			check(player.interactionManager.tryBreakBlock(mid.down()), "mines grown wood");
		});
		script.at(2, () -> {
			check(woken(world, mid).size() == 1, "grown wood in survival wakes one");
			check(player.interactionManager.tryBreakBlock(mid.north()), "mines more");
		});
		script.at(4, () -> {
			check(woken(world, mid).size() == 1, "but no more than maxAwakePerPlayer (1)");
			woken(world, mid).forEach(MobEntity::discard);
			restore.run();
			clear(world, mid);
			ctx.complete();
		});
		script.start();
	}

	// ---- Helpers ----

	/**
	 * Steps at ticks counted from when the box's surroundings tick entities. A spot force-loaded far off takes a while
	 * (longer while the server is busy with every other test), and a mob spawned before then isn't tracked yet.
	 */
	private static final class Script {
		final TestContext ctx;
		final ServerWorld world;
		final BlockPos mid;
		final List<Map.Entry<Integer, Runnable>> steps = new java.util.ArrayList<>();
		int tick, ready = -1, next;

		Script(TestContext ctx, ServerWorld world, BlockPos mid) {
			this.ctx = ctx;
			this.world = world;
			this.mid = mid;
		}

		/** {@code step} at {@code t} ticks after it's ready. */
		void at(int t, Runnable step) {
			this.steps.add(Map.entry(t, step));
		}

		void start() {
			this.steps.sort(Map.Entry.comparingByKey());
			this.ctx.runAtEveryTick(this::tick);
		}

		private void tick() {
			this.tick++;
			if (this.ready < 0) {
				for (int dx = -16; dx <= 16; dx += 16) {
					for (int dz = -16; dz <= 16; dz += 16) {
						if (!this.world.shouldTickEntity(this.mid.add(dx, 0, dz))) {
							return;
						}
					}
				}
				this.ready = this.tick;
			}
			while (this.next < this.steps.size() && this.tick - this.ready >= this.steps.get(this.next).getKey()) {
				this.steps.get(this.next++).getValue().run();
			}
		}
	}

	/** Puts the config back as it was. */
	private static final class Restore implements Runnable {
		final double chance = OPTIONS.woodSpawnChance;
		final Map<String, Integer> pool = OPTIONS.woodSpawnPool;
		final boolean proficiency = OPTIONS.proficiencyPool;
		final int ping = OPTIONS.pingTicks, glow = OPTIONS.glowTicks, max = OPTIONS.maxAwakePerPlayer;

		@Override
		public void run() {
			OPTIONS.woodSpawnChance = this.chance;
			OPTIONS.woodSpawnPool = this.pool;
			OPTIONS.proficiencyPool = this.proficiency;
			OPTIONS.pingTicks = this.ping;
			OPTIONS.glowTicks = this.glow;
			OPTIONS.maxAwakePerPlayer = this.max;
		}
	}

	/**
	 * A box tree {@code dz} blocks from the test, force-loaded and cleared first: grown living wood with a skin of
	 * (protected) bark, on a stone floor. Returns its middle.
	 */
	private static BlockPos box(TestContext ctx, int dz) {
		ServerWorld world = ctx.getWorld();
		BlockPos mid = ctx.getAbsolutePos(new BlockPos(0, 1, 0)).add(0, 12 + HALF + 1, dz);
		WolfDenTests.forceLoad(world, mid, 24);
		for (BlockPos p : BlockPos.iterate(mid.add(-HALF - 8, -HALF - 1, -HALF - 8), mid.add(HALF + 8, HALF + 6, HALF + 8))) {
			world.setBlockState(p, p.getY() == mid.getY() - HALF - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
		}
		BlockState bark = LivingTrees.LIVING_BARK.getDefaultState().with(LivingBarkBlock.PROTECTED, true);
		for (BlockPos p : BlockPos.iterate(mid.add(-HALF, -HALF, -HALF), mid.add(HALF, HALF, HALF))) {
			boolean skin = Math.abs(p.getX() - mid.getX()) == HALF || Math.abs(p.getY() - mid.getY()) == HALF || Math.abs(p.getZ() - mid.getZ()) == HALF;
			world.setBlockState(p, skin ? bark : LivingTreeShape.FLESH, 2);
		}
		for (MobEntity old : world.getEntitiesByClass(MobEntity.class, new Box(mid).expand(HALF + 10), e -> true)) {
			old.discard();
		}
		return mid;
	}

	private static void clear(ServerWorld world, BlockPos mid) {
		for (BlockPos p : BlockPos.iterate(mid.add(-HALF, -HALF, -HALF), mid.add(HALF, HALF, HALF))) {
			world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
		}
	}

	private static boolean inBox(BlockPos mid, BlockPos p) {
		return Math.abs(p.getX() - mid.getX()) <= HALF && Math.abs(p.getY() - mid.getY()) <= HALF && Math.abs(p.getZ() - mid.getZ()) <= HALF;
	}

	private static List<MobEntity> woken(ServerWorld world, BlockPos mid) {
		return world.getEntitiesByClass(MobEntity.class, new Box(mid).expand(HALF + 10), e -> e.hasAttached(TreeSpawns.WOKEN));
	}

	/** The landing is on the ground outside the tree (not its blocks), with landingRoom round a zombie and a block over it. */
	private static void checkLanding(ServerWorld world, BlockPos mid, TreeSpawns.Landing landing, String what) {
		BlockPos p = landing.pos();
		check(!inBox(mid, p), what + ": lands outside the tree (" + p + ")");
		check(world.getBlockState(p.down()).isOf(Blocks.STONE) && landing.ground().isOf(Blocks.STONE), what + ": on the ground (" + p + ")");
		double half = EntityType.ZOMBIE.getDimensions().width() / 2 + OPTIONS.landingRoom;
		Vec3d foot = p.toBottomCenterPos();
		check(world.isSpaceEmpty(new Box(foot.x - half, foot.y, foot.z - half, foot.x + half, foot.y + EntityType.ZOMBIE.getDimensions().height() + 1,
				foot.z + half)), what + ": with room all round (" + p + ")");
		check(Math.sqrt(p.getSquaredDistance(mid.getX(), p.getY(), mid.getZ())) <= OPTIONS.landingReach, what + ": within landingReach (" + p + ")");
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
