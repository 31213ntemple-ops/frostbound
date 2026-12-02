package com.frostbound.test;

import com.frostbound.config.FrostboundConfig;
import com.frostbound.livingtrees.LivingBarkBlock;
import com.frostbound.livingtrees.LivingNodeEntity;
import com.frostbound.livingtrees.LivingTreeShape;
import com.frostbound.livingtrees.LivingTrees;
import com.frostbound.livingtrees.NodeRelease;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.mob.BreezeEntity;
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
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Living trees ({@link LivingTrees}): the shapes (whole, two-layered, several nodes clinging to the bark with room in
 * front of them, each guarding one piece of it, the bark's look following the tree, the same tree from the same seed),
 * the place command (blocks and nodes), and the bark: slow with a pickaxe while its node is whole, quick once it
 * breaks; the node cracking under hits, rupturing, letting out breezes, and the softening covering exactly its region.
 * Each tree goes up well away from the other tests, its chunks force-loaded.
 */
public class LivingTreeTests implements FabricGameTest {
	private static final FrostboundConfig.LivingTreeOptions OPTIONS = FrostboundConfig.get().livingTrees;
	private static final long[] SEEDS = {1L, 42L, 777L, 20261130L, -5L, 9001L};

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void shapesAreWholeTrees(TestContext ctx) {
		Set<Integer> sizes = new HashSet<>();
		Set<String> allWays = new HashSet<>();
		for (long seed : SEEDS) {
			LivingTreeShape shape = LivingTreeShape.generate(seed);
			String name = "seed " + seed;
			List<BlockPos> bark = shape.positions(s -> s.isOf(LivingTrees.LIVING_BARK));
			List<BlockPos> flesh = shape.positions(LivingTreeShape::isFlesh);
			List<BlockPos> leaves = shape.positions(s -> s.isOf(LivingTrees.LIVING_LEAVES));
			Set<BlockPos> wood = new HashSet<>(bark);
			wood.addAll(flesh);

			check(shape.nodes.size() >= 3 && shape.nodes.size() <= 8, name + ": 3-8 nodes, has " + shape.nodes.size());
			check(bark.stream().allMatch(p -> shape.get(p).get(LivingBarkBlock.PROTECTED)), name + ": generated bark is protected");
			check(leaves.stream().allMatch(p -> shape.get(p).get(LeavesBlock.PERSISTENT)), name + ": leaves never decay");
			check(leaves.size() >= 2500, name + ": a big blue canopy (2500+ leaves), has " + leaves.size());
			// Two layers: the flesh is sealed in, every face of it touching wood.
			for (BlockPos p : flesh) {
				for (Direction d : Direction.values()) {
					check(wood.contains(p.offset(d)), name + ": flesh at " + p + " is open to the " + d + " (the bark should cover it)");
				}
			}
			check(flesh.size() >= 300, name + ": the trunk and big limbs have flesh inside (300+), has " + flesh.size());
			int mid = shape.trunkHeight / 2;
			check(flesh.stream().filter(p -> p.getY() == mid).count() >= 8, name + ": flesh inside the trunk halfway up");
			// Veins: a few lines of the flesh, running along the grain (a veined block's neighbour along its axis, if it's
			// flesh the same way, is veined too), not scattered.
			List<BlockPos> veined = flesh.stream().filter(p -> shape.get(p).get(com.frostbound.livingtrees.LivingWoodBlock.VEINED)).toList();
			double share = veined.size() / (double) flesh.size();
			check(share >= 0.06 && share <= 0.3, name + ": a few of the flesh's lines are veined (6-30%), " + Math.round(share * 100) + "%");
			for (BlockPos p : veined) {
				Direction.Axis axis = shape.get(p).get(net.minecraft.block.PillarBlock.AXIS);
				BlockPos next = p.offset(Direction.from(axis, Direction.AxisDirection.POSITIVE));
				BlockState there = shape.get(next);
				if (there != null && LivingTreeShape.isFlesh(there) && there.get(net.minecraft.block.PillarBlock.AXIS) == axis) {
					check(there.get(com.frostbound.livingtrees.LivingWoodBlock.VEINED), name + ": the vein at " + p + " runs on along the grain");
				}
			}
			check(flesh.stream().anyMatch(p -> shape.get(p).get(net.minecraft.block.PillarBlock.AXIS) != Direction.Axis.Y),
					name + ": the flesh's grain turns with the limbs");
			check(connected(wood), name + ": the wood should be one piece (trunk, roots and branches)");

			// The nodes: each clinging to bark, on top of it, on a side or across an edge (never underneath), with open
			// air where it sits and in front for its breezes, wood behind; the first on the trunk within reach, the others apart.
			Set<String> ways = new HashSet<>();
			for (int i = 0; i < shape.nodes.size(); i++) {
				LivingTreeShape.Node node = shape.nodes.get(i);
				BlockPos a = node.anchor();
				net.minecraft.util.math.Vec3i n = node.normal();
				BlockState state = shape.get(a);
				check(state != null && state.isOf(LivingTrees.LIVING_BARK) && state.get(LivingBarkBlock.REGION) == i,
						name + ": node " + i + " clings to bark of its own region at " + a);
				int axes = (n.getX() != 0 ? 1 : 0) + (n.getY() != 0 ? 1 : 0) + (n.getZ() != 0 ? 1 : 0);
				check((axes == 1 || axes == 2) && n.getY() >= 0 && Math.abs(n.getX()) <= 1 && Math.abs(n.getZ()) <= 1,
						name + ": node " + i + " faces out of a face or an edge, never down (" + n + ")");
				ways.add(axes == 2 ? "edge" : n.getY() > 0 ? "top" : "side");
				BlockPos out = a.add(n);
				check(shape.get(out) == null && shape.get(out.up()) == null, name + ": open air in front of node " + i);
				for (BlockPos part : new BlockPos[] {a.add(n.getX(), 0, 0), a.add(0, n.getY(), 0), a.add(0, 0, n.getZ())}) {
					check(part.equals(a) || shape.get(part) == null, name + ": node " + i + " sits over open faces (" + part + " is taken)");
				}
				for (int j = 0; j < i; j++) {
					check(a.getSquaredDistance(shape.nodes.get(j).anchor()) >= 8 * 8, name + ": nodes " + j + " and " + i + " are 8+ blocks apart");
				}
			}
			allWays.addAll(ways);
			BlockPos trunkNode = shape.nodes.get(0).anchor();
			check(shape.nodes.get(0).normal().getY() == 0, name + ": the trunk's node is on its side");
			check(trunkNode.getY() >= shape.moundTop + 3 && trunkNode.getY() <= shape.moundTop + 10 && Math.abs(trunkNode.getX()) <= 9 && Math.abs(trunkNode.getZ()) <= 9,
					name + ": the first node on the trunk, 3-10 blocks over the mound's top (" + shape.moundTop + "), is at " + trunkNode);

			// The bark's look follows the tree: old low on the trunk, young out on the limbs; the grain along each limb.
			double oldY = bark.stream().filter(p -> shape.get(p).get(LivingBarkBlock.GROWTH) == LivingBarkBlock.Growth.OLD).mapToInt(BlockPos::getY).average().orElse(999);
			double youngY = bark.stream().filter(p -> shape.get(p).get(LivingBarkBlock.GROWTH) == LivingBarkBlock.Growth.YOUNG).mapToInt(BlockPos::getY).average().orElse(-999);
			check(oldY < shape.trunkHeight / 2.0 && youngY > shape.trunkHeight / 2.0,
					name + ": old bark low on the trunk (mean y " + oldY + "), young bark up on the limbs (" + youngY + ")");
			for (LivingBarkBlock.Growth g : LivingBarkBlock.Growth.values()) {
				check(bark.stream().filter(p -> shape.get(p).get(LivingBarkBlock.GROWTH) == g).count() >= 100, name + ": 100+ " + g.asString() + " bark");
			}
			long sideways = bark.stream().filter(p -> shape.get(p).get(LivingBarkBlock.AXIS) != Direction.Axis.Y).count();
			check(sideways >= 200, name + ": the limbs' bark runs sideways along them (200+ blocks), " + sideways);
			check(bark.stream().filter(p -> p.getY() == mid && Math.abs(p.getX()) <= 8 && Math.abs(p.getZ()) <= 8)
					.allMatch(p -> shape.get(p).get(LivingBarkBlock.AXIS) == Direction.Axis.Y), name + ": the trunk's bark runs up it");

			// Every bark block belongs to one node's region, each region one piece touching its node.
			for (int i = 0; i < shape.nodes.size(); i++) {
				int r = i;
				Set<BlockPos> region = new HashSet<>(bark.stream().filter(p -> shape.get(p).get(LivingBarkBlock.REGION) == r).toList());
				check(region.size() >= 100, name + ": node " + i + " guards a real share of the bark (100+), guards " + region.size());
				check(region.contains(shape.nodes.get(i).anchor()), name + ": region " + i + " includes its node's own block");
				check(connected(region), name + ": region " + i + " is one piece, so its node's softening reaches all of it");
			}
			check(bark.stream().allMatch(p -> shape.get(p).get(LivingBarkBlock.REGION) < shape.nodes.size()), name + ": no bark belongs to a node that isn't there");

			BlockBox b = shape.bounds;
			check(b.getBlockCountY() >= 30 && b.getBlockCountY() <= 44,
					name + ": massive (30-44 tall from the mound's foot), is " + b.getBlockCountY());
			check(b.getBlockCountX() >= 34 && b.getBlockCountX() <= 66 && b.getBlockCountZ() >= 34 && b.getBlockCountZ() <= 66,
					name + ": a wide crown (34-66 across), is " + b.getBlockCountX() + " x " + b.getBlockCountZ());
			// Curvy: the trunk's middle wanders, not a straight post.
			check(spread(flesh, shape.trunkHeight) >= 1.5, name + ": the trunk should bend (its middle wanders 1.5+ blocks)");
			check(shape.positions(s -> s.isOf(Blocks.MOSS_BLOCK)).size() >= 60, name + ": a mossy mound under it");
			check(!shape.positions(s -> s.isOf(Blocks.CALCITE)).isEmpty(), name + ": white calcite rocks on the mound");
			sizes.add(shape.size());

			LivingTreeShape again = LivingTreeShape.generate(seed);
			check(again.size() == shape.size() && again.nodes.equals(shape.nodes) && again.bounds.equals(shape.bounds),
					name + ": the same seed gives the same tree");
		}
		check(sizes.size() == SEEDS.length, "different seeds give different trees");
		check(allWays.contains("side") && allWays.size() >= 2, "nodes sit more than one way (on top, on a side, across an edge), saw " + allWays);
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void placeCommandBuildsATree(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		LivingTreeShape shape = LivingTreeShape.generate(42L);
		BlockPos at = site(ctx, 5000, shape);
		String command = "frostbound livingtree place 42 " + at.getX() + " " + at.getY() + " " + at.getZ();
		try {
			int result = world.getServer().getCommandManager().getDispatcher().execute(command,
					world.getServer().getCommandSource().withWorld(world).withSilent());
			check(result == 1, "/" + command + " returned " + result);
		} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new GameTestException("/" + command + " failed: " + e.getMessage());
		}
		shape.forEach((rel, state) -> check(world.getBlockState(at.add(rel)) == state, "the tree's block at " + rel + " should be " + state));
		ctx.runAtTick(2, () -> {
			List<LivingNodeEntity> nodes = nodes(world, at, shape);
			check(nodes.size() == shape.nodes.size(), "the command puts every node on the tree (" + nodes.size() + " of " + shape.nodes.size() + ")");
			for (int i = 0; i < shape.nodes.size(); i++) {
				LivingTreeShape.Node n = shape.nodes.get(i);
				int region = i;
				check(nodes.stream().anyMatch(e -> e.anchor().equals(at.add(n.anchor())) && e.normal().equals(n.normal()) && e.region() == region),
						"a node on " + at.add(n.anchor()) + " facing " + n.normal() + " guarding region " + i);
			}
			nodes.forEach(LivingNodeEntity::discard);
			clear(world, at, shape);
			ctx.complete();
		});
	}

	/**
	 * Bark needs a pickaxe and is slow while its node is whole. A node lights the air in front of it; pickaxe hits crack it
	 * (iron: 5 hits), the last starts its rupture, and after the tell it bursts: gone, its light with it, 1-2 breezes out
	 * in front of it, and every bark block of its own region softens (nothing of the other nodes', nor bark that only sits
	 * near the tree), after which that bark mines quickly.
	 */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 220)
	public void breakingANodeSoftensItsBark(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		LivingTreeShape shape = LivingTreeShape.generate(777L);
		BlockPos at = site(ctx, 5300, shape);
		LivingTrees.place(world, at, shape, BlockBox.infinite());
		BlockPos anchor = at.add(shape.nodes.get(0).anchor());
		List<BlockPos> bark = shape.positions(s -> s.isOf(LivingTrees.LIVING_BARK)).stream().map(at::add).toList();
		List<BlockPos> mine = bark.stream().filter(p -> world.getBlockState(p).get(LivingBarkBlock.REGION) == 0).toList();
		List<BlockPos> others = bark.stream().filter(p -> world.getBlockState(p).get(LivingBarkBlock.REGION) != 0).toList();
		check(!mine.isEmpty() && !others.isEmpty(), "the trunk's node guards some of the bark and the others the rest");
		BlockPos sample = mine.stream().min(java.util.Comparator.comparingDouble(p -> p.getSquaredDistance(anchor.up(2)))).orElseThrow();
		// A lone protected bark block near the tree, in the same region, touching none of it: not part of this tree.
		BlockPos stray = at.add(shape.bounds.getMaxX() + 3, 1, 0);
		world.setBlockState(stray, LivingTrees.LIVING_BARK.getDefaultState().with(LivingBarkBlock.PROTECTED, true));

		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		player.setOnGround(true);
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		BlockState protectedBark = world.getBlockState(sample);
		float slow = protectedBark.calcBlockBreakingDelta(player, world, sample);
		BlockState soft = protectedBark.with(LivingBarkBlock.PROTECTED, false);
		float quick = soft.calcBlockBreakingDelta(player, world, sample);
		float plain = 6.0f / OPTIONS.barkHardness / 30.0f;
		check(Math.abs(slow - plain * OPTIONS.protectedBarkSpeed) < 1e-4, "protected bark with an iron pickaxe: " + slow + ", expected " + plain * OPTIONS.protectedBarkSpeed);
		check(Math.abs(quick - plain * OPTIONS.softBarkSpeed) < 1e-4, "soft bark with an iron pickaxe: " + quick + ", expected " + plain * OPTIONS.softBarkSpeed);
		check(1 / slow >= 60 && 1 / quick <= 8, "protected bark takes 60+ ticks with iron (" + 1 / slow + "), soft 8 or fewer (" + 1 / quick + ")");
		player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		check(soft.calcBlockBreakingDelta(player, world, sample) < quick / 3, "an axe is no good on bark (it wants a pickaxe)");
		check(soft.isIn(BlockTags.PICKAXE_MINEABLE), "bark is a pickaxe block");

		LivingNodeEntity[] node = new LivingNodeEntity[1];
		BlockPos[] eye = new BlockPos[1];
		ctx.runAtTick(15, () -> {
			node[0] = nodes(world, at, shape).stream().filter(e -> e.region() == 0).findFirst()
					.orElseThrow(() -> new GameTestException("no node guarding region 0"));
			eye[0] = node[0].eyeBlock();
			check(node[0].anchor().equals(anchor), "the trunk's node clings to its anchor");
			check(world.getBlockState(eye[0]).isOf(Blocks.LIGHT), "a whole node lights the air in front of it");
			player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
			int hits = (int) Math.ceil(OPTIONS.nodeIntegrity / 6.0f);
			for (int i = 1; i < hits; i++) {
				check(node[0].damage(world.getDamageSources().playerAttack(player), 1.0f), "hit " + i + " lands");
				check(node[0].rupture() < 0, "the node holds after " + i + " of " + hits + " hits");
			}
			check(node[0].cracks() > 0.6f, "it's cracked well before it goes (" + node[0].cracks() + ")");
			check(node[0].damage(world.getDamageSources().playerAttack(player), 1.0f) && node[0].rupture() == 0,
					"the " + hits + "th iron pickaxe hit starts the rupture");
			check(!node[0].damage(world.getDamageSources().playerAttack(player), 1.0f), "hits do nothing once it ruptures");
			check(!node[0].isRemoved() && breezes(world, anchor).isEmpty(), "the tell: nothing bursts yet");
		});
		int burst = 15 + OPTIONS.nodeRuptureTicks + 3;
		ctx.runAtTick(burst, () -> {
			check(node[0].isRemoved(), "the node bursts after its tell");
			check(!world.getBlockState(eye[0]).isOf(Blocks.LIGHT), "its light goes with it");
			List<BreezeEntity> breezes = breezes(world, anchor);
			check(breezes.size() >= OPTIONS.nodeBreezesMin && breezes.size() <= OPTIONS.nodeBreezesMax,
					"the node lets out " + OPTIONS.nodeBreezesMin + "-" + OPTIONS.nodeBreezesMax + " breezes, let out " + breezes.size());
			for (BreezeEntity breeze : breezes) {
				check(world.isSpaceEmpty(breeze), "a breeze came out stuck in the tree at " + breeze.getBlockPos());
				check(breeze.getPos().squaredDistanceTo(eye[0].toCenterPos()) <= 5 * 5, "a breeze came out near the node (" + breeze.getBlockPos() + ")");
				breeze.setAiDisabled(true);
			}
			check(mine.stream().anyMatch(p -> world.getBlockState(p).get(LivingBarkBlock.PROTECTED)), "the softening spreads out over time, not all at once");
		});
		ctx.runAtTick(burst + 140, () -> {
			check(NodeRelease.ripplesInProgress() == 0, "the softening should be done after 7 seconds");
			long still = mine.stream().filter(p -> world.getBlockState(p).get(LivingBarkBlock.PROTECTED)).count();
			check(still == 0, still + " of the node's " + mine.size() + " bark blocks are still protected");
			long softened = others.stream().filter(p -> !world.getBlockState(p).get(LivingBarkBlock.PROTECTED)).count();
			check(softened == 0, softened + " bark blocks of the other nodes softened too (each node guards only its own)");
			check(world.getBlockState(stray).get(LivingBarkBlock.PROTECTED), "bark that doesn't touch the tree stays protected");
			breezes(world, anchor).forEach(BreezeEntity::discard);
			nodes(world, at, shape).forEach(LivingNodeEntity::discard);
			clear(world, at, shape);
			world.setBlockState(stray, Blocks.AIR.getDefaultState());
			ctx.complete();
		});
	}

	/** A node whose bark is pulled out from under it ruptures and bursts the same, and is saved and loaded whole. */
	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 120)
	public void aNodeLosingItsBarkBursts(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		LivingTreeShape shape = LivingTreeShape.generate(42L);
		BlockPos at = site(ctx, 5600, shape);
		LivingTrees.place(world, at, shape, BlockBox.infinite());
		LivingNodeEntity[] node = new LivingNodeEntity[1];
		ctx.runAtTick(2, () -> {
			node[0] = nodes(world, at, shape).stream().filter(e -> e.region() == 1).findFirst()
					.orElseThrow(() -> new GameTestException("no node guarding region 1"));
			// Saved and loaded, it's the same node in the same place.
			net.minecraft.nbt.NbtCompound nbt = new net.minecraft.nbt.NbtCompound();
			node[0].writeNbt(nbt);
			LivingNodeEntity copy = new LivingNodeEntity(LivingTrees.LIVING_NODE, world);
			copy.readNbt(nbt);
			check(copy.anchor().equals(node[0].anchor()) && copy.normal().equals(node[0].normal()) && copy.region() == 1
					&& copy.getPos().squaredDistanceTo(node[0].getPos()) < 1e-6, "a node saves and loads whole");
			world.setBlockState(node[0].anchor(), Blocks.AIR.getDefaultState());
		});
		ctx.runAtTick(14, () -> check(node[0].rupture() >= 0, "with its bark gone it ruptures"));
		ctx.runAtTick(16 + OPTIONS.nodeRuptureTicks, () -> {
			check(node[0].isRemoved(), "and bursts");
			breezes(world, node[0].anchor()).forEach(BreezeEntity::discard);
		});
		ctx.runAtTick(100, () -> {
			List<BlockPos> region = shape.positions(s -> s.isOf(LivingTrees.LIVING_BARK) && s.get(LivingBarkBlock.REGION) == 1).stream()
					.map(at::add).filter(p -> !p.equals(node[0].anchor())).toList();
			check(region.stream().noneMatch(p -> world.getBlockState(p).get(LivingBarkBlock.PROTECTED)), "its bark softens");
			nodes(world, at, shape).forEach(LivingNodeEntity::discard);
			clear(world, at, shape);
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void blockNames(TestContext ctx) {
		check(Text.translatable("block.frostbound.living_bark").getString().equals("Living Bark"), "Living Bark");
		check(LivingTrees.LIVING_NODE.getName().getString().equals("Living Node"), "Living Node");
		check(Text.translatable("block.frostbound.living_leaves").getString().equals("Living Leaves"), "Living Leaves");
		ctx.complete();
	}

	// ---- Helpers ----

	private static List<LivingNodeEntity> nodes(ServerWorld world, BlockPos at, LivingTreeShape shape) {
		BlockBox b = shape.bounds;
		return world.getEntitiesByClass(LivingNodeEntity.class, new Box(at.getX() + b.getMinX() - 2, at.getY() + b.getMinY() - 2, at.getZ() + b.getMinZ() - 2,
				at.getX() + b.getMaxX() + 3, at.getY() + b.getMaxY() + 3, at.getZ() + b.getMaxZ() + 3), e -> true);
	}

	private static List<BreezeEntity> breezes(ServerWorld world, BlockPos node) {
		return world.getEntitiesByClass(BreezeEntity.class, new Box(node).expand(8), e -> true);
	}

	/** How far the middle of the flesh wanders, sideways, from the trunk's foot to where it splits. */
	private static double spread(List<BlockPos> flesh, int height) {
		double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		for (int y = 5; y < height - 2; y++) {
			int layer = y;
			List<BlockPos> at = flesh.stream().filter(p -> p.getY() == layer && Math.abs(p.getX()) < 10 && Math.abs(p.getZ()) < 10).toList();
			if (at.isEmpty()) {
				continue;
			}
			double x = at.stream().mapToInt(BlockPos::getX).average().orElse(0), z = at.stream().mapToInt(BlockPos::getZ).average().orElse(0);
			minX = Math.min(minX, x);
			maxX = Math.max(maxX, x);
			minZ = Math.min(minZ, z);
			maxZ = Math.max(maxZ, z);
		}
		return Math.max(maxX - minX, maxZ - minZ);
	}

	/** Whether the blocks are all one piece (touching by faces, edges or corners). */
	private static boolean connected(Set<BlockPos> blocks) {
		if (blocks.isEmpty()) {
			return true;
		}
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		BlockPos first = blocks.iterator().next();
		queue.add(first);
		seen.add(first);
		while (!queue.isEmpty()) {
			BlockPos p = queue.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos n = p.add(dx, dy, dz);
						if (blocks.contains(n) && seen.add(n)) {
							queue.add(n);
						}
					}
				}
			}
		}
		return seen.size() == blocks.size();
	}

	/** A cleared, force-loaded spot for the tree, {@code dz} blocks from the test, with a stone floor. Returns the origin. */
	private static BlockPos site(TestContext ctx, int dz, LivingTreeShape shape) {
		ServerWorld world = ctx.getWorld();
		BlockPos at = ctx.getAbsolutePos(new BlockPos(0, 1, 0)).add(0, 8, dz);
		WolfDenTests.forceLoad(world, at, 32);
		BlockBox b = shape.bounds;
		for (BlockPos p : BlockPos.iterate(at.add(b.getMinX() - 4, b.getMinY() - 1, b.getMinZ() - 4), at.add(b.getMaxX() + 4, b.getMaxY() + 2, b.getMaxZ() + 4))) {
			world.setBlockState(p, p.getY() == at.getY() + b.getMinY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
		}
		return at;
	}

	private static void clear(ServerWorld world, BlockPos at, LivingTreeShape shape) {
		shape.forEach((rel, state) -> world.setBlockState(at.add(rel), Blocks.AIR.getDefaultState(), 2));
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
