package com.frostbound.livingtrees;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Predicate;

/**
 * One living tree, worked out from a seed: every block, relative to its origin (the middle of the trunk's
 * foot, on the floor). The same seed always gives the same tree, so world generation can build it a chunk
 * at a time ({@link LivingTrees#place} with a clip box).
 *
 * <ul>
 *   <li><b>Trunk:</b> two or three strands twisting round a curving spine (an S-bend, leaning a few blocks),
 *   so it looks wrung like a rope, thick at the foot and thinner where it splits, 18–21 blocks up.</li>
 *   <li><b>Branches:</b> four to six long limbs arching out from the top, their tips dipping like an umbrella's ribs, each
 *   forking once or twice, one or two short limbs climbing out of the middle so the crown domes,
 *   and often a lower limb from partway up the trunk. Every tip ends in a clump of blue leaves.</li>
 *   <li><b>Leaves:</b> domed clumps, puffs heaped on top and round them, gaps between them, and strands drooping from their
 *   undersides. Persistent, so they never decay.</li>
 *   <li><b>Roots:</b> five to seven, flaring out of the foot and down over the mound.</li>
 *   <li><b>Mound:</b> a low hill of mossy rock under the tree (stone, andesite, tuff, cobble, moss on top) with
 *   white calcite boulders and pillars poking out.</li>
 * </ul>
 *
 * The wood is two layers: {@link LivingTrees#LIVING_BARK bark} on every face that touches anything else, and
 * the flesh inside it ({@link #FLESH}, living wood). Three or four {@link LivingNodeEntity nodes} cling to
 * the bark (on top of a block, on its side or across an edge): one on the trunk a few blocks over the mound, the
 * others spread as far apart along the bark as they go, each with open air in front. Every bark block belongs to the node nearest it
 * along the bark (its {@link LivingBarkBlock#REGION region}); generated bark is protected until its node breaks.
 */
public final class LivingTreeShape {
	/** The tree's inside, under the bark: grown living wood, which can wake something when it's mined ({@link TreeSpawns}). */
	public static final BlockState FLESH = com.frostbound.materials.Materials.LIVING_WOOD.getDefaultState().with(LivingWoodBlock.GROWN, true);
	/** About one line of flesh in this many (across the grain) carries a vein. */
	static final int VEIN_EVERY = 6;

	/** Whether {@code state} is a tree's flesh (grown living wood, any axis, veined or not). */
	public static boolean isFlesh(BlockState state) {
		return state.isOf(com.frostbound.materials.Materials.LIVING_WOOD) && state.get(LivingWoodBlock.GROWN);
	}

	public final long seed;
	/**
	 * The nodes (relative to the origin): the first on the trunk within reach of the mound, the rest spread over the
	 * limbs. Node {@code i} guards the bark of region {@code i} ({@link LivingBarkBlock#REGION}).
	 */
	public final List<Node> nodes;
	/** Height where the trunk splits into its branches. */
	public final int trunkHeight;
	/** Height of the mound's top under the trunk. */
	public final int moundTop;
	/** The box round every block (relative to the origin). */
	public final BlockBox bounds;
	private final Long2ObjectLinkedOpenHashMap<BlockState> blocks;

	/**
	 * A node: the bark block it clings to (relative to the origin) and the way it faces out from it, a face (one axis set:
	 * on top, on a side) or an edge between two faces (two set).
	 */
	public record Node(BlockPos anchor, Vec3i normal) {}

	private LivingTreeShape(long seed, Long2ObjectLinkedOpenHashMap<BlockState> blocks, List<Node> nodes, int trunkHeight, int moundTop) {
		this.seed = seed;
		this.blocks = blocks;
		this.nodes = nodes;
		this.trunkHeight = trunkHeight;
		this.moundTop = moundTop;
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (long key : blocks.keySet()) {
			int x = BlockPos.unpackLongX(key), y = BlockPos.unpackLongY(key), z = BlockPos.unpackLongZ(key);
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			minZ = Math.min(minZ, z);
			maxX = Math.max(maxX, x);
			maxY = Math.max(maxY, y);
			maxZ = Math.max(maxZ, z);
		}
		this.bounds = new BlockBox(minX, minY, minZ, maxX, maxY, maxZ);
	}

	/** How many blocks the tree has, mound included. */
	public int size() {
		return this.blocks.size();
	}

	/** The block at {@code rel} (relative to the origin), or null if the tree leaves that spot alone. */
	public BlockState get(BlockPos rel) {
		return this.blocks.get(rel.asLong());
	}

	/** Every block, relative to the origin, in placing order (rock, wood, leaves, then what sits on them). */
	public void forEach(BiConsumer<BlockPos, BlockState> action) {
		BlockPos.Mutable p = new BlockPos.Mutable();
		for (Long2ObjectMap.Entry<BlockState> e : this.blocks.long2ObjectEntrySet()) {
			action.accept(p.set(e.getLongKey()), e.getValue());
		}
	}

	/** The spots (relative to the origin) holding a block that matches. */
	public List<BlockPos> positions(Predicate<BlockState> which) {
		List<BlockPos> out = new ArrayList<>();
		for (Long2ObjectMap.Entry<BlockState> e : this.blocks.long2ObjectEntrySet()) {
			if (which.test(e.getValue())) {
				out.add(BlockPos.fromLong(e.getLongKey()));
			}
		}
		return out;
	}

	public static LivingTreeShape generate(long seed) {
		return new Builder(seed).build();
	}

	// ---- Generation ----

	private static final class Builder {
		private static final double STEP = 0.35;
		/** Every length and radius is this much bigger than the numbers written below. */
		private static final double S = 1.25;
		/** Bark on wood at least this thick (radius) looks old, at least {@link #MATURE_RADIUS} mature, else young. */
		private static final float OLD_RADIUS = 2.6f, MATURE_RADIUS = 1.6f;
		/** Nothing goes deeper than this under the origin (the mound's and the trunk's foot). */
		private static final int FOOT = -3;

		final long seed;
		final Random rng;
		final LongSet wood = new LongOpenHashSet();
		final LongSet leaves = new LongOpenHashSet();
		/** For each wood block, the limb nearest its middle: how close (distance / radius), its radius and which way it runs. */
		final it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap closeness = new it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap();
		final it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap radius = new it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap();
		final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Direction.Axis> axis = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
		final Long2ObjectLinkedOpenHashMap<BlockState> rock = new Long2ObjectLinkedOpenHashMap<>();
		final double moundRadius;
		final double moundHeight;
		final double lobe1, lobe2;
		List<Vec3d> spine;

		Builder(long seed) {
			this.seed = seed;
			this.rng = Random.create(seed);
			this.moundRadius = (9 + this.rng.nextInt(4)) * S;
			this.moundHeight = (3 + this.rng.nextInt(2)) * S;
			this.lobe1 = this.rng.nextDouble() * Math.PI * 2;
			this.lobe2 = this.rng.nextDouble() * Math.PI * 2;
		}

		LivingTreeShape build() {
			this.mound();
			int trunkHeight = (int) Math.round((14 + this.rng.nextInt(4)) * S);
			int moundTop = (int) Math.floor(this.moundAt(0, 0));
			this.trunk(trunkHeight);
			this.roots();
			this.rocks();

			// Bark on every face of the wood that touches anything else, the flesh inside.
			Long2ObjectLinkedOpenHashMap<BlockState> out = new Long2ObjectLinkedOpenHashMap<>();
			this.rock.forEach((key, state) -> {
				if (!this.wood.contains(key)) {
					out.put((long) key, state);
				}
			});
			BlockState bark = LivingTrees.LIVING_BARK.getDefaultState().with(LivingBarkBlock.PROTECTED, true);
			for (long key : sorted(this.wood)) {
				out.put(key, this.isInside(key) ? this.flesh(key) : bark);
			}
			long[] barkKeys = java.util.Arrays.stream(sorted(this.wood)).filter(k -> out.get(k) == bark).toArray();
			LongSet barkSet = new LongOpenHashSet(barkKeys);

			// The nodes: the first on the trunk's skin a few blocks over the mound, within reach; the rest spread
			// as far (along the bark) from the others as they can go, on any limb, on top of it, on its side or across
			// an edge, wherever there's open air in front.
			List<Node> nodes = new ArrayList<>();
			nodes.add(this.trunkNode(barkSet, moundTop));
			int count = 3 + this.rng.nextInt(2);
			it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap nearest = distances(barkSet, nodes.get(0).anchor.asLong());
			while (nodes.size() < count) {
				long bestKey = Long.MIN_VALUE;
				Vec3i bestNormal = null;
				int bestDistance = -1;
				for (long key : barkKeys) {
					int d = nearest.getOrDefault(key, -1);
					if (d <= bestDistance || BlockPos.unpackLongY(key) < moundTop + 3 || tooClose(key, nodes)) {
						continue;
					}
					Vec3i normal = this.limbNormal(key);
					if (normal != null) {
						bestKey = key;
						bestNormal = normal;
						bestDistance = d;
					}
				}
				if (bestNormal == null) {
					break;
				}
				nodes.add(new Node(BlockPos.fromLong(bestKey), bestNormal));
				var more = distances(barkSet, bestKey);
				for (long key : barkKeys) {
					nearest.put(key, Math.min(nearest.getOrDefault(key, Integer.MAX_VALUE), more.getOrDefault(key, Integer.MAX_VALUE)));
				}
			}

			// Each bark block belongs to the node nearest it along the bark: that node's region (a piece in one, since
			// the regions grow out from their nodes together), and only breaking that node softens it.
			it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap region = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
			it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue queue = new it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue();
			for (int i = 0; i < nodes.size(); i++) {
				long key = nodes.get(i).anchor.asLong();
				region.put(key, i);
				queue.enqueue(key);
			}
			while (!queue.isEmpty()) {
				long key = queue.dequeueLong();
				int r = region.get(key);
				forEachNeighbour(key, n -> {
					if (barkSet.contains(n) && !region.containsKey(n)) {
						region.put(n, r);
						queue.enqueue(n);
					}
				});
			}
			for (long key : barkKeys) {
				float r = this.radius.getOrDefault(key, 1.0f);
				LivingBarkBlock.Growth growth = r >= OLD_RADIUS ? LivingBarkBlock.Growth.OLD
						: r >= MATURE_RADIUS ? LivingBarkBlock.Growth.MATURE : LivingBarkBlock.Growth.YOUNG;
				out.put(key, bark.with(LivingBarkBlock.REGION, region.getOrDefault(key, 0))
						.with(LivingBarkBlock.AXIS, this.axis.getOrDefault(key, Direction.Axis.Y)).with(LivingBarkBlock.GROWTH, growth));
			}

			// Leaves, where there's nothing else.
			BlockState leaf = LivingTrees.LIVING_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
			for (long key : sorted(this.leaves)) {
				if (!out.containsKey(key)) {
					out.put(key, leaf);
				}
			}
			// Moss carpet here and there on the mound's mossy top.
			BlockState moss = Blocks.MOSS_BLOCK.getDefaultState();
			List<Long> carpets = new ArrayList<>();
			for (Long2ObjectMap.Entry<BlockState> e : out.long2ObjectEntrySet()) {
				long above = BlockPos.offset(e.getLongKey(), Direction.UP);
				if (e.getValue() == moss && !out.containsKey(above) && this.hash(above, 7) < 0.2) {
					carpets.add(above);
				}
			}
			for (long key : carpets) {
				out.put(key, Blocks.MOSS_CARPET.getDefaultState());
			}
			return new LivingTreeShape(this.seed, out, List.copyOf(nodes), trunkHeight, moundTop);
		}

		/**
		 * The flesh at {@code key}: its grain along the limb, and veined if its line along that axis is one of the veined
		 * ones (picked from the tree's seed and the two coordinates across the grain), so veins run unbroken along a
		 * limb for as long as its direction holds.
		 */
		BlockState flesh(long key) {
			Direction.Axis axis = this.axis.getOrDefault(key, Direction.Axis.Y);
			int x = BlockPos.unpackLongX(key), y = BlockPos.unpackLongY(key), z = BlockPos.unpackLongZ(key);
			int u = axis == Direction.Axis.X ? y : x, v = axis == Direction.Axis.Z ? y : z;
			long h = it.unimi.dsi.fastutil.HashCommon.murmurHash3(this.seed * 31 + axis.ordinal() * 1_000_003L
					+ (long) u * 73_856_093L + (long) v * 19_349_663L);
			return FLESH.with(net.minecraft.block.PillarBlock.AXIS, axis).with(LivingWoodBlock.VEINED, Math.floorMod(h, VEIN_EVERY) == 0);
		}

		boolean isInside(long key) {
			for (Direction d : Direction.values()) {
				if (!this.wood.contains(BlockPos.offset(key, d))) {
					return false;
				}
			}
			return true;
		}

		/** On a limb: on top of the bark first, then across a top edge, on a side, across a side edge. */
		private static final List<Vec3i> LIMB_NORMALS = List.of(
				new Vec3i(0, 1, 0),
				new Vec3i(1, 1, 0), new Vec3i(-1, 1, 0), new Vec3i(0, 1, 1), new Vec3i(0, 1, -1),
				new Vec3i(1, 0, 0), new Vec3i(-1, 0, 0), new Vec3i(0, 0, 1), new Vec3i(0, 0, -1),
				new Vec3i(1, 0, 1), new Vec3i(1, 0, -1), new Vec3i(-1, 0, 1), new Vec3i(-1, 0, -1));
		/** On the trunk: on a side or across a side edge, facing out. */
		private static final List<Vec3i> TRUNK_NORMALS = LIMB_NORMALS.subList(5, LIMB_NORMALS.size());

		/** The trunk's node: on its skin a few blocks over the mound, facing out (higher if roots are in the way). */
		Node trunkNode(LongSet bark, int moundTop) {
			double want = this.rng.nextDouble() * Math.PI * 2;
			int firstY = moundTop + 3 + this.rng.nextInt(2);
			for (int nodeY = firstY; nodeY < firstY + 8; nodeY++) {
				Vec3d centre = this.spineAtY(nodeY);
				long bestKey = 0;
				Vec3i bestNormal = null;
				double bestScore = Double.NEGATIVE_INFINITY;
				for (long key : sorted(bark)) {
					if (BlockPos.unpackLongY(key) != nodeY) {
						continue;
					}
					int x = BlockPos.unpackLongX(key), z = BlockPos.unpackLongZ(key);
					double ox = x + 0.5 - centre.x, oz = z + 0.5 - centre.z;
					double len = Math.sqrt(ox * ox + oz * oz);
					if (len < 1e-6 || len > 8) {
						continue;
					}
					for (Vec3i n : TRUNK_NORMALS) {
						double nl = Math.sqrt(n.getX() * n.getX() + n.getZ() * n.getZ());
						double outward = (ox * n.getX() + oz * n.getZ()) / (len * nl);
						if (outward < 0.6 || !this.fits(key, n)) {
							continue;
						}
						double score = (ox * Math.cos(want) + oz * Math.sin(want)) / len + outward * 0.5;
						if (score > bestScore) {
							bestScore = score;
							bestKey = key;
							bestNormal = n;
						}
					}
				}
				if (bestNormal != null) {
					return new Node(BlockPos.fromLong(bestKey), bestNormal);
				}
			}
			throw new IllegalStateException("living tree " + this.seed + " has no room for its trunk's node");
		}

		/** Whether {@code key} is within 10 blocks of a node already chosen (far along the bark can still be close by). */
		static boolean tooClose(long key, List<Node> nodes) {
			BlockPos p = BlockPos.fromLong(key);
			return nodes.stream().anyMatch(n -> n.anchor.getSquaredDistance(p) < 10 * 10);
		}

		/** The first way a node fits on this limb's bark, by {@link #LIMB_NORMALS}, or null. */
		Vec3i limbNormal(long key) {
			for (Vec3i n : LIMB_NORMALS) {
				if (this.fits(key, n)) {
					return n;
				}
			}
			return null;
		}

		/**
		 * Whether a node fits on bark {@code key} facing {@code n}: the blocks it sits in front of (each face it covers, and the
		 * block straight out) and the one over that empty, so it shows and its breezes have room, and wood behind it.
		 */
		boolean fits(long key, Vec3i n) {
			int x = BlockPos.unpackLongX(key), y = BlockPos.unpackLongY(key), z = BlockPos.unpackLongZ(key);
			long out = BlockPos.asLong(x + n.getX(), y + n.getY(), z + n.getZ());
			if (!this.empty(out) || !this.empty(BlockPos.offset(out, Direction.UP))) {
				return false;
			}
			boolean behind = false;
			int[][] parts = {{n.getX(), 0, 0}, {0, n.getY(), 0}, {0, 0, n.getZ()}};
			for (int[] c : parts) {
				if (c[0] == 0 && c[1] == 0 && c[2] == 0) {
					continue;
				}
				if (!this.empty(BlockPos.asLong(x + c[0], y + c[1], z + c[2]))) {
					return false;
				}
				behind |= this.wood.contains(BlockPos.asLong(x - c[0], y - c[1], z - c[2]));
			}
			return behind;
		}

		boolean empty(long key) {
			return !this.wood.contains(key) && !this.rock.containsKey(key) && !this.leaves.contains(key);
		}

		/** Steps along the bark (edges and corners count) from {@code from} to every bark block. */
		static it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap distances(LongSet bark, long from) {
			it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap dist = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
			it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue queue = new it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue();
			dist.put(from, 0);
			queue.enqueue(from);
			while (!queue.isEmpty()) {
				long key = queue.dequeueLong();
				int d = dist.get(key) + 1;
				forEachNeighbour(key, n -> {
					if (bark.contains(n) && !dist.containsKey(n)) {
						dist.put(n, d);
						queue.enqueue(n);
					}
				});
			}
			return dist;
		}

		/** The 26 blocks round {@code key}, in a fixed order. */
		static void forEachNeighbour(long key, java.util.function.LongConsumer action) {
			int x = BlockPos.unpackLongX(key), y = BlockPos.unpackLongY(key), z = BlockPos.unpackLongZ(key);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx != 0 || dy != 0 || dz != 0) {
							action.accept(BlockPos.asLong(x + dx, y + dy, z + dz));
						}
					}
				}
			}
		}

		// ---- Trunk and branches ----

		void trunk(int height) {
			// The spine: straight out of the ground, then an S-bend, leaning a few blocks.
			double a = this.rng.nextDouble() * Math.PI * 2;
			Vec3d o2 = horizontal(a, (1.5 + this.rng.nextDouble()) * S);
			Vec3d o3 = o2.add(horizontal(a + Math.PI + (this.rng.nextDouble() - 0.5) * 1.2, (2.0 + this.rng.nextDouble() * 1.5) * S));
			Vec3d o4 = o3.add(horizontal(a + (this.rng.nextDouble() - 0.5) * 2.0, (1.0 + this.rng.nextDouble() * 1.5) * S));
			Vec3d foot = new Vec3d(0.5, -3, 0.5);
			this.spine = catmullRom(List.of(foot, foot.add(0, 3, 0), foot.add(o2.x, 3 + height * 0.35, o2.z),
					foot.add(o3.x, 3 + height * 0.7, o3.z), foot.add(o4.x, 3 + height, o4.z)), STEP);

			// Strands twisting round it; the spine itself filled in so there's no gap between them.
			int strands = this.rng.nextInt(3) == 0 ? 3 : 2;
			double start = this.rng.nextDouble() * Math.PI * 2;
			double twist = (1.0 + this.rng.nextDouble() * 0.6) * Math.PI * 2 * (this.rng.nextBoolean() ? 1 : -1);
			int n = this.spine.size();
			double footFlareTop = this.moundHeight + 3;
			for (int i = 0; i < strands; i++) {
				List<Vec3d> strand = new ArrayList<>(n);
				for (int j = 0; j < n; j++) {
					double t = j / (n - 1.0);
					double angle = start + i * Math.PI * 2 / strands + twist * t;
					strand.add(this.spine.get(j).add(horizontal(angle, MathHelper.lerp(t, 1.3, 1.0) * S)));
				}
				this.tube(strand, t -> {
					double y = MathHelper.lerp(t, -3, 3 + height - 3);
					double flare = 1.4 * MathHelper.clamp(1 - (y + 3) / (footFlareTop + 3), 0, 1);
					return (MathHelper.lerp(t, 2.0, 1.4) + flare) * S;
				});
			}
			this.tube(this.spine, t -> MathHelper.lerp(t, 1.8, 0.9) * S);

			// Main branches out of the top, evenly round with a little wobble.
			Vec3d top = this.spine.get(n - 1);
			int mains = strands + 2 + this.rng.nextInt(2);
			double first = start + twist;
			for (int i = 0; i < mains; i++) {
				double az = first + i * Math.PI * 2 / mains + (this.rng.nextDouble() - 0.5) * 0.6;
				Vec3d from = top.add(horizontal(az, S)).add(0, -1.5 * S, 0);
				this.branch(from, az, 11 + this.rng.nextInt(7), 0.5 + this.rng.nextDouble() * 4, 1.6, 0.8, 1.0, true);
			}
			// One or two short crown limbs climbing out of the middle, so the crown domes over the trunk.
			int crowns = 1 + this.rng.nextInt(2);
			for (int i = 0; i < crowns; i++) {
				double az = this.rng.nextDouble() * Math.PI * 2;
				this.branch(top.add(0, -S, 0), az, 3 + this.rng.nextDouble() * 3, 5 + this.rng.nextDouble() * 2.5, 1.4, 0.9, 1.0, false);
			}
			// Often a lower limb, partway up the trunk.
			if (this.rng.nextFloat() < 0.8f) {
				Vec3d from = this.spine.get((int) (n * (0.5 + this.rng.nextDouble() * 0.15)));
				this.branch(from, this.rng.nextDouble() * Math.PI * 2, 9 + this.rng.nextInt(5), 2 + this.rng.nextDouble() * 3, 1.3, 0.8, 0.85, false);
			}
		}

		/** A limb curving out from {@code from} towards {@code az}, rising {@code rise} over {@code length}, leaves on the end. */
		void branch(Vec3d from, double az, double length, double rise, double r0, double r1, double clump, boolean forks) {
			length *= S;
			rise *= S;
			double a0 = r0 * S, a1 = r1 * S;
			Vec3d dir = horizontal(az, 1);
			Vec3d side = new Vec3d(-dir.z, 0, dir.x);
			double sway = (this.rng.nextDouble() - 0.5) * 6 * S;
			// Most limbs arch, their tips dipping a little; some climb all the way.
			double arch = (this.rng.nextFloat() < 0.75f ? 2.5 + this.rng.nextDouble() * 2 : 1.0) * S;
			Vec3d p1 = from.add(dir.multiply(1.5 * S)).add(0, 3.0 * S, 0);
			Vec3d p2 = from.add(dir.multiply(length * 0.55)).add(0, rise + arch, 0).add(side.multiply(sway * 0.5));
			Vec3d p3 = from.add(dir.multiply(length)).add(0, rise, 0).add(side.multiply(sway));
			List<Vec3d> limb = bezier(from, p1, p2, p3, STEP);
			this.tube(limb, t -> MathHelper.lerp(t, a0, a1));
			this.clump(p3, clump);
			if (!forks) {
				return;
			}
			// Sometimes a tuft of leaves partway along, then one or two forks.
			if (this.rng.nextBoolean()) {
				Vec3d along = limb.get((int) (limb.size() * 0.6));
				this.ellipsoid(along.add(0, S, 0), 1.9 * S, 1.3 * S, 1.9 * S);
			}
			int forksCount = this.rng.nextFloat() < 0.45f ? 2 : 1;
			double sign = this.rng.nextBoolean() ? 1 : -1;
			for (int f = 0; f < forksCount; f++, sign = -sign) {
				int at = (int) (limb.size() * (0.45 + this.rng.nextDouble() * 0.25));
				Vec3d base = limb.get(at);
				Vec3d tangent = limb.get(Math.min(at + 1, limb.size() - 1)).subtract(limb.get(Math.max(at - 1, 0)));
				double turn = sign * (0.6 + this.rng.nextDouble() * 0.5);
				double subAz = Math.atan2(tangent.z, tangent.x) + turn;
				Vec3d subDir = horizontal(subAz, 1);
				double len = (6 + this.rng.nextDouble() * 4) * S;
				double subRise = (-1 + this.rng.nextDouble() * 4) * S;
				Vec3d q3 = base.add(subDir.multiply(len)).add(0, subRise, 0);
				List<Vec3d> sub = bezier(base, base.add(subDir.multiply(2 * S)).add(0, S, 0),
						base.add(subDir.multiply(len * 0.6)).add(0, subRise + 0.8 * S, 0), q3, STEP);
				this.tube(sub, t -> MathHelper.lerp(t, 1.1, 0.75) * S);
				this.clump(q3, 0.8);
			}
		}

		// ---- Leaves ----

		/** A broad, flattened clump of leaves over {@code tip}, with smaller puffs round it. */
		void clump(Vec3d tip, double size) {
			double rx = (3.6 + this.rng.nextDouble() * 1.0) * size * S;
			double ry = (2.4 + this.rng.nextDouble() * 0.8) * Math.max(size, 0.85) * S;
			Vec3d centre = tip.add(0, 1.2 * S, 0);
			this.ellipsoid(centre, rx, ry, rx);
			int puffs = 3 + this.rng.nextInt(2);
			for (int i = 0; i < puffs; i++) {
				double angle = this.rng.nextDouble() * Math.PI * 2;
				Vec3d at = centre.add(horizontal(angle, rx * (0.5 + this.rng.nextDouble() * 0.35))).add(0, this.rng.nextDouble() * 1.8 * S, 0);
				double r = rx * (0.55 + this.rng.nextDouble() * 0.15);
				this.ellipsoid(at, r, ry * 0.8, r);
			}
		}

		/** Leaves filling an ellipsoid, its edge ragged; strands droop from its underside. */
		void ellipsoid(Vec3d c, double rx, double ry, double rz) {
			int x0 = MathHelper.floor(c.x - rx), x1 = MathHelper.floor(c.x + rx);
			int y0 = MathHelper.floor(c.y - ry), y1 = MathHelper.floor(c.y + ry);
			int z0 = MathHelper.floor(c.z - rz), z1 = MathHelper.floor(c.z + rz);
			for (int x = x0; x <= x1; x++) {
				for (int y = y0; y <= y1; y++) {
					for (int z = z0; z <= z1; z++) {
						double dx = (x + 0.5 - c.x) / rx, dy = (y + 0.5 - c.y) / ry, dz = (z + 0.5 - c.z) / rz;
						double q = dx * dx + dy * dy + dz * dz;
						long key = BlockPos.asLong(x, y, z);
						if (q <= 1.0 - 0.4 * this.hash(key, 1)) {
							this.leaves.add(key);
						} else {
							continue;
						}
						// The lowest leaves of the clump sometimes hang down a few blocks, like wisteria.
						if (dy < -0.35 && (y - 1 + 0.5 - c.y) / ry * ((y - 1 + 0.5 - c.y) / ry) + dx * dx + dz * dz > 1.0) {
							double roll = this.hash(key, 2);
							int hang = roll < 0.08 ? 1 : roll < 0.14 ? 2 : roll < 0.18 ? 3 : roll < 0.2 ? 4 + (int) (this.hash(key, 3) * 2) : 0;
							for (int h = 1; h <= hang; h++) {
								this.leaves.add(BlockPos.asLong(x, y - h, z));
							}
						}
					}
				}
			}
		}

		// ---- Roots, mound, rocks ----

		void roots() {
			int count = 5 + this.rng.nextInt(3);
			double first = this.rng.nextDouble() * Math.PI * 2;
			for (int i = 0; i < count; i++) {
				double az = first + i * Math.PI * 2 / count + (this.rng.nextDouble() - 0.5) * 0.7;
				double length = (5 + this.rng.nextDouble() * 4.5) * S;
				double wiggle = (this.rng.nextDouble() - 0.5) * 2.4 * S;
				Vec3d dir = horizontal(az, 1), side = new Vec3d(-dir.z, 0, dir.x);
				List<Vec3d> points = new ArrayList<>();
				for (double f : new double[] {0, 0.33, 0.66, 1}) {
					double r = 1.2 * S + f * length;
					Vec3d flat = new Vec3d(0.5, 0, 0.5).add(dir.multiply(r)).add(side.multiply(wiggle * Math.sin(f * Math.PI)));
					double y = this.moundAt(flat.x - 0.5, flat.z - 0.5) + MathHelper.lerp(f, 1.6, -0.7) * S;
					points.add(new Vec3d(flat.x, y, flat.z));
				}
				this.tube(catmullRom(points, STEP), t -> MathHelper.lerp(t, 1.7, 0.6) * S);
			}
		}

		/** The mound's surface height at {@code x}, {@code z} from the trunk's middle (0 past its edge). */
		double moundAt(double x, double z) {
			double d = Math.sqrt(x * x + z * z);
			double angle = Math.atan2(z, x);
			double edge = this.moundRadius * (1 + 0.14 * Math.sin(3 * angle + this.lobe1) + 0.08 * Math.sin(5 * angle + this.lobe2));
			if (d >= edge) {
				return 0;
			}
			double u = d / edge;
			return this.moundHeight * Math.pow(1 - u * u, 0.9);
		}

		void mound() {
			int reach = (int) Math.ceil(this.moundRadius * 1.25) + 1;
			for (int x = -reach; x <= reach; x++) {
				for (int z = -reach; z <= reach; z++) {
					double h = this.moundAt(x, z);
					if (h <= 0) {
						continue;
					}
					int top = (int) Math.floor(h + (this.hash(BlockPos.asLong(x, 0, z), 4) - 0.5) * 0.8);
					if (top < 0) {
						continue;
					}
					for (int y = FOOT; y <= top; y++) {
						long key = BlockPos.asLong(x, y, z);
						this.rock.put(key, y == top ? this.topBlock(key) : this.bodyBlock(key));
					}
				}
			}
		}

		BlockState topBlock(long key) {
			double r = this.hash(key, 5);
			return (r < 0.62 ? Blocks.MOSS_BLOCK : r < 0.77 ? Blocks.MOSSY_COBBLESTONE : r < 0.87 ? Blocks.STONE
					: r < 0.94 ? Blocks.ROOTED_DIRT : Blocks.CALCITE).getDefaultState();
		}

		BlockState bodyBlock(long key) {
			double r = this.hash(key, 6);
			return (r < 0.45 ? Blocks.STONE : r < 0.65 ? Blocks.ANDESITE : r < 0.8 ? Blocks.COBBLESTONE
					: r < 0.9 ? Blocks.TUFF : Blocks.MOSSY_COBBLESTONE).getDefaultState();
		}

		/** White calcite boulders and pillars poking out of the mound. */
		void rocks() {
			int count = 4 + this.rng.nextInt(4);
			for (int i = 0; i < count; i++) {
				double angle = this.rng.nextDouble() * Math.PI * 2;
				double r = this.moundRadius * (0.4 + this.rng.nextDouble() * 0.45);
				int x = MathHelper.floor(Math.cos(angle) * r), z = MathHelper.floor(Math.sin(angle) * r);
				int ground = (int) Math.floor(this.moundAt(x, z));
				if (this.rng.nextFloat() < 0.6f) {
					double rx = (1.2 + this.rng.nextDouble() * 0.6) * S, ry = (1.0 + this.rng.nextDouble() * 0.6) * S;
					for (int dx = -3; dx <= 3; dx++) {
						for (int dy = -3; dy <= 3; dy++) {
							for (int dz = -3; dz <= 3; dz++) {
								double q = (dx * dx + dz * dz) / (rx * rx) + (dy * dy) / (ry * ry);
								long key = BlockPos.asLong(x + dx, ground + dy, z + dz);
								if (q <= 1.0 - 0.3 * this.hash(key, 8)) {
									this.rock.put(key, (this.hash(key, 9) < 0.75 ? Blocks.CALCITE : Blocks.DIORITE).getDefaultState());
								}
							}
						}
					}
				} else {
					int height = 2 + this.rng.nextInt(4);
					boolean wide = this.rng.nextBoolean();
					for (int dy = -1; dy <= height; dy++) {
						for (int dx = 0; dx <= (wide ? 1 : 0); dx++) {
							for (int dz = 0; dz <= (wide ? 1 : 0); dz++) {
								// A wide pillar narrows to one block for its top.
								if (wide && dy >= height - 1 && (dx + dz) > 0 && (dy == height || this.hash(BlockPos.asLong(x + dx, ground + dy, z + dz), 10) < 0.5)) {
									continue;
								}
								this.rock.put(BlockPos.asLong(x + dx, ground + dy, z + dz), Blocks.CALCITE.getDefaultState());
							}
						}
					}
				}
			}
		}

		// ---- Geometry ----

		/** Fills the wood along a polyline, its radius {@code radius(t)} from 0 at the first point to 1 at the last. */
		void tube(List<Vec3d> points, DoubleUnaryOperator radius) {
			int n = points.size();
			for (int i = 0; i + 1 < n; i++) {
				this.cone(points.get(i), points.get(i + 1), radius.applyAsDouble(i / (n - 1.0)), radius.applyAsDouble((i + 1) / (n - 1.0)));
			}
		}

		/** Every block whose middle is within the (linearly narrowing) radius of segment a–b. */
		void cone(Vec3d a, Vec3d b, double ra, double rb) {
			ra = Math.max(ra, 0.75);
			rb = Math.max(rb, 0.75);
			double r = Math.max(ra, rb);
			Vec3d ab = b.subtract(a);
			double lenSq = ab.lengthSquared();
			// Which way the limb runs: up unless it leans past 45°, then whichever way it mostly goes.
			double ax = Math.abs(ab.x), ay = Math.abs(ab.y), az = Math.abs(ab.z);
			Direction.Axis along = ay >= Math.max(ax, az) * 0.9 ? Direction.Axis.Y : ax >= az ? Direction.Axis.X : Direction.Axis.Z;
			int x0 = MathHelper.floor(Math.min(a.x, b.x) - r), x1 = MathHelper.floor(Math.max(a.x, b.x) + r);
			int y0 = MathHelper.floor(Math.min(a.y, b.y) - r), y1 = MathHelper.floor(Math.max(a.y, b.y) + r);
			int z0 = MathHelper.floor(Math.min(a.z, b.z) - r), z1 = MathHelper.floor(Math.max(a.z, b.z) + r);
			for (int x = x0; x <= x1; x++) {
				for (int y = y0; y <= y1; y++) {
					for (int z = z0; z <= z1; z++) {
						double px = x + 0.5 - a.x, py = y + 0.5 - a.y, pz = z + 0.5 - a.z;
						double t = lenSq < 1e-9 ? 0 : MathHelper.clamp((px * ab.x + py * ab.y + pz * ab.z) / lenSq, 0, 1);
						double dx = px - ab.x * t, dy = py - ab.y * t, dz = pz - ab.z * t;
						double rr = MathHelper.lerp(t, ra, rb);
						double distSq = dx * dx + dy * dy + dz * dz;
						if (y >= FOOT && distSq <= rr * rr) {
							long key = BlockPos.asLong(x, y, z);
							this.wood.add(key);
							float close = (float) (Math.sqrt(distSq) / rr);
							if (close < this.closeness.getOrDefault(key, Float.MAX_VALUE)) {
								this.closeness.put(key, close);
								this.radius.put(key, (float) rr);
								this.axis.put(key, along);
							}
						}
					}
				}
			}
		}

		/** The point of the spine nearest height {@code y}. */
		Vec3d spineAtY(int y) {
			Vec3d best = this.spine.get(0);
			for (Vec3d p : this.spine) {
				if (Math.abs(p.y - (y + 0.5)) < Math.abs(best.y - (y + 0.5))) {
					best = p;
				}
			}
			return best;
		}

		/** A number in [0, 1) fixed by the seed, the spot and {@code salt}. */
		double hash(long key, int salt) {
			long h = key * 0x9E3779B97F4A7C15L ^ this.seed ^ (salt * 0xC2B2AE3D27D4EB4FL);
			h ^= h >>> 33;
			h *= 0xFF51AFD7ED558CCDL;
			h ^= h >>> 33;
			h *= 0xC4CEB9FE1A85EC53L;
			h ^= h >>> 33;
			return (h >>> 11) * 0x1.0p-53;
		}

		static Vec3d horizontal(double angle, double length) {
			return new Vec3d(Math.cos(angle) * length, 0, Math.sin(angle) * length);
		}

		/** The set's keys in a fixed order, so the same seed places blocks in the same order. */
		static long[] sorted(LongSet set) {
			long[] keys = set.toLongArray();
			java.util.Arrays.sort(keys);
			return keys;
		}

		/** Points every {@code step} or so along a cubic Bézier curve. */
		static List<Vec3d> bezier(Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3, double step) {
			double approx = p0.distanceTo(p1) + p1.distanceTo(p2) + p2.distanceTo(p3);
			int n = Math.max(2, (int) Math.ceil(approx / step));
			List<Vec3d> out = new ArrayList<>(n + 1);
			for (int i = 0; i <= n; i++) {
				double t = i / (double) n, u = 1 - t;
				out.add(p0.multiply(u * u * u).add(p1.multiply(3 * u * u * t)).add(p2.multiply(3 * u * t * t)).add(p3.multiply(t * t * t)));
			}
			return out;
		}

		/** Points every {@code step} or so along a Catmull-Rom spline through {@code control}. */
		static List<Vec3d> catmullRom(List<Vec3d> control, double step) {
			List<Vec3d> out = new ArrayList<>();
			int n = control.size();
			for (int i = 0; i + 1 < n; i++) {
				Vec3d p0 = control.get(Math.max(i - 1, 0)), p1 = control.get(i), p2 = control.get(i + 1), p3 = control.get(Math.min(i + 2, n - 1));
				int samples = Math.max(2, (int) Math.ceil(p1.distanceTo(p2) / step));
				for (int s = 0; s < samples; s++) {
					double t = s / (double) samples, t2 = t * t, t3 = t2 * t;
					out.add(p0.multiply(-0.5 * t3 + t2 - 0.5 * t)
							.add(p1.multiply(1.5 * t3 - 2.5 * t2 + 1))
							.add(p2.multiply(-1.5 * t3 + 2 * t2 + 0.5 * t))
							.add(p3.multiply(0.5 * t3 - 0.5 * t2)));
				}
			}
			out.add(control.get(n - 1));
			return out;
		}
	}
}
