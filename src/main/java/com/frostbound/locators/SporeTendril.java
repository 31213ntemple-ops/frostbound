package com.frostbound.locators;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The tendril the Wayward Spores grow out of podzol: it heaves up out of the ground, bends over and reaches along the
 * ground towards the nearest Dry Forested Cave, its tip (a swollen red cap) a block ahead of the stalk filling in
 * behind it. Mushroom stem with brown warts, a red cap at the end, and mushrooms sprouting on the podzol round its foot.
 * Real blocks: it stays, a signpost to the caves.
 *
 * <p>The path ({@link #path}) is worked out from where it starts, the way to the cave and a seed (the start), so the
 * same spot always grows the same tendril: up out of the ground, a lean back, then a curve over (a little sideways
 * wiggle) to a tip that points along the ground at the cave. Every block touches the last by a face. It grows one
 * block every {@code tendrilTicksPerBlock} ticks, and stops early against anything solid.
 */
public final class SporeTendril {
	private static final Map<ServerWorld, List<SporeTendril>> ACTIVE = new WeakHashMap<>();
	/** Ticks the ground heaves before the tendril breaks out. */
	static final int STIR_TICKS = 16;

	private final ServerWorld world;
	private final BlockPos start;
	private final List<BlockPos> path;
	private final int ticksPerBlock;
	private int age;
	private int placed;
	@Nullable
	private DisplayEntity.BlockDisplayEntity tip;
	private boolean finished;

	private SporeTendril(ServerWorld world, BlockPos start, List<BlockPos> path, int ticksPerBlock) {
		this.world = world;
		this.start = start;
		this.path = path;
		this.ticksPerBlock = Math.max(1, ticksPerBlock);
	}

	public static void init() {
		ServerTickEvents.END_WORLD_TICK.register(world -> {
			List<SporeTendril> list = ACTIVE.get(world);
			if (list != null) {
				list.removeIf(SporeTendril::tick);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (List<SporeTendril> list : ACTIVE.values()) {
				list.forEach(SporeTendril::finishNow);
			}
			ACTIVE.clear();
		});
	}

	/** Grows a tendril from the podzol at {@code podzol} towards {@code target} (only its x and z count). */
	public static SporeTendril start(ServerWorld world, BlockPos podzol, BlockPos target) {
		return start(world, podzol, target, Locators.options().tendrilLength);
	}

	public static SporeTendril start(ServerWorld world, BlockPos podzol, BlockPos target, int length) {
		double dx = target.getX() - podzol.getX(), dz = target.getZ() - podzol.getZ();
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0e-3) {
			dx = 0;
			dz = 1;
			len = 1;
		}
		List<BlockPos> path = path(podzol, dx / len, dz / len, podzol.asLong(), length);
		SporeTendril tendril = new SporeTendril(world, podzol, path, Locators.options().tendrilTicksPerBlock);
		ACTIVE.computeIfAbsent(world, w -> new ArrayList<>()).add(tendril);
		world.playSound(null, podzol, SoundEvents.BLOCK_SCULK_SPREAD, SoundCategory.BLOCKS, 1.2f, 0.5f);
		return tendril;
	}

	/** No cave in reach: the ground stirs, a few mushrooms push up and nothing more. */
	public static void wilt(ServerWorld world, BlockPos podzol) {
		world.playSound(null, podzol, SoundEvents.BLOCK_FUNGUS_BREAK, SoundCategory.BLOCKS, 1.0f, 0.5f);
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.PODZOL.getDefaultState()),
				podzol.getX() + 0.5, podzol.getY() + 1.0, podzol.getZ() + 0.5, 20, 0.3, 0.1, 0.3, 0.1);
		world.spawnParticles(ParticleTypes.SMOKE, podzol.getX() + 0.5, podzol.getY() + 1.1, podzol.getZ() + 0.5, 6, 0.2, 0.05, 0.2, 0.01);
	}

	public List<BlockPos> path() {
		return this.path;
	}

	public boolean isFinished() {
		return this.finished;
	}

	// ---- The shape ----

	/**
	 * The blocks of a tendril from the podzol at {@code podzol}, reaching along (dirX, dirZ) (a unit vector), {@code length}
	 * blocks long. A cubic curve: straight up out of the ground (3 or 4 blocks, leaning back a little), then over and
	 * along, wiggling to one side, ending a block or two above the ground with its tip pointing along the way.
	 */
	public static List<BlockPos> path(BlockPos podzol, double dirX, double dirZ, long seed, int length) {
		Random random = Random.create(seed ^ 0x5370_6f72_6554_656eL);
		double rise = 3.0 + random.nextInt(2);
		double wiggle = (random.nextDouble() * 2.0 - 1.0) * 1.2;
		double reach = Math.max(2.0, length - rise - 1.0);
		double px = -dirZ, pz = dirX;
		Vec3d o = new Vec3d(podzol.getX() + 0.5, podzol.getY() + 1.5, podzol.getZ() + 0.5);
		Vec3d p1 = o.add(-dirX * 0.6, rise * 1.25, -dirZ * 0.6);
		Vec3d p2 = o.add(dirX * reach * 0.45 + px * wiggle, rise, dirZ * reach * 0.45 + pz * wiggle);
		Vec3d p3 = o.add(dirX * reach + px * wiggle * 0.25, rise - 1.5, dirZ * reach + pz * wiggle * 0.25);
		List<BlockPos> blocks = new ArrayList<>();
		blocks.add(podzol.up());
		for (int i = 1; i <= 400 && blocks.size() < length; i++) {
			double t = i / 400.0, u = 1 - t;
			Vec3d p = o.multiply(u * u * u).add(p1.multiply(3 * u * u * t)).add(p2.multiply(3 * u * t * t)).add(p3.multiply(t * t * t));
			stepTo(blocks, BlockPos.ofFloored(p), length);
		}
		// Short of length (a short curve): carry on straight along the way.
		double x = p3.x, z = p3.z;
		while (blocks.size() < length) {
			x += dirX * 0.5;
			z += dirZ * 0.5;
			stepTo(blocks, BlockPos.ofFloored(x, p3.y, z), length);
		}
		return List.copyOf(blocks);
	}

	/** Adds {@code to} after the last block, through face neighbours (up and down first, then across). */
	private static void stepTo(List<BlockPos> blocks, BlockPos to, int length) {
		BlockPos last = blocks.get(blocks.size() - 1);
		while (!last.equals(to) && blocks.size() < length) {
			if (last.getY() != to.getY()) {
				last = last.up(Integer.signum(to.getY() - last.getY()));
			} else if (Math.abs(to.getX() - last.getX()) >= Math.abs(to.getZ() - last.getZ())) {
				last = last.east(Integer.signum(to.getX() - last.getX()));
			} else {
				last = last.south(Integer.signum(to.getZ() - last.getZ()));
			}
			// Doubling back over itself: cut the loop, so each block still touches the one before it.
			int seen = blocks.indexOf(last);
			if (seen >= 0) {
				blocks.subList(seen + 1, blocks.size()).clear();
			} else {
				blocks.add(last);
			}
		}
	}

	/** The block at step {@code i}: the cap at the tip, a brown wart now and then, stem elsewhere. */
	BlockState blockAt(int i) {
		if (i == this.path.size() - 1) {
			return Blocks.RED_MUSHROOM_BLOCK.getDefaultState();
		}
		long h = this.start.asLong() * 31 + i * 0x9E3779B97F4A7C15L;
		if (i > 1 && Math.floorMod(h >>> 7, 5) == 0) {
			return Blocks.BROWN_MUSHROOM_BLOCK.getDefaultState();
		}
		return Blocks.MUSHROOM_STEM.getDefaultState();
	}

	// ---- Growing ----

	/** One tick; true once it's done (to drop it). */
	private boolean tick() {
		this.age++;
		if (this.age <= STIR_TICKS) {
			stir();
			return false;
		}
		if ((this.age - STIR_TICKS) % this.ticksPerBlock != 0) {
			return false;
		}
		if (this.placed >= this.path.size()) {
			finish();
			return true;
		}
		BlockPos pos = this.path.get(this.placed);
		if (!this.world.isChunkLoaded(pos) || !canGrowInto(this.world.getBlockState(pos))) {
			// Against something solid (or out of reach): it stops there, the last block swelling into the cap.
			finish();
			return true;
		}
		grow(pos, this.placed);
		this.placed++;
		return false;
	}

	private static boolean canGrowInto(BlockState state) {
		return state.isAir() || state.isReplaceable();
	}

	/** The ground heaves: podzol crumbs thrown up, a low grinding. */
	private void stir() {
		BlockPos p = this.start;
		if (this.age % 4 == 1) {
			this.world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.PODZOL.getDefaultState()),
					p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, 6 + this.age / 2, 0.35, 0.05, 0.35, 0.15);
			this.world.playSound(null, p, SoundEvents.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.BLOCKS, 0.8f, 0.5f + this.age * 0.02f);
		}
		if (this.age == STIR_TICKS) {
			this.world.playSound(null, p, SoundEvents.BLOCK_MUD_BREAK, SoundCategory.BLOCKS, 1.2f, 0.6f);
			this.tip = spawnTip(p.up());
		}
	}

	/** Places step {@code i}; the tip moves on to the next block, so it always leads. */
	private void grow(BlockPos pos, int i) {
		BlockState state = blockAt(i);
		this.world.setBlockState(pos, state);
		Vec3d c = Vec3d.ofCenter(pos);
		this.world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.MUSHROOM_STEM.getDefaultState()),
				c.x, c.y, c.z, 8, 0.3, 0.3, 0.3, 0.1);
		this.world.spawnParticles(ParticleTypes.MYCELIUM, c.x, c.y, c.z, 6, 0.45, 0.45, 0.45, 0.0);
		if (i % 2 == 0) {
			// The spider eye's colour: a wet red spatter.
			this.world.spawnParticles(new DustParticleEffect(new Vector3f(0.55f, 0.05f, 0.12f), 1.0f), c.x, c.y, c.z, 4, 0.3, 0.3, 0.3, 0.0);
		}
		float pitch = 0.55f + 0.04f * i;
		this.world.playSound(null, pos, SoundEvents.BLOCK_FUNGUS_PLACE, SoundCategory.BLOCKS, 1.0f, pitch);
		this.world.playSound(null, pos, SoundEvents.ENTITY_SLIME_SQUISH_SMALL, SoundCategory.BLOCKS, 0.6f, pitch * 0.8f);
		if (this.tip != null) {
			BlockPos next = i + 1 < this.path.size() ? this.path.get(i + 1) : pos;
			Vec3d n = Vec3d.ofCenter(next);
			this.tip.refreshPositionAndAngles(n.x, n.y, n.z, 0.0f, 0.0f);
		}
	}

	/** Done (grown or stopped): the cap on the end, a puff of spores, mushrooms up round its foot. */
	private void finish() {
		if (this.finished) {
			return;
		}
		this.finished = true;
		if (this.tip != null) {
			this.tip.discard();
			this.tip = null;
		}
		if (this.placed == 0) {
			wilt(this.world, this.start);
			return;
		}
		BlockPos end = this.path.get(this.placed - 1);
		this.world.setBlockState(end, Blocks.RED_MUSHROOM_BLOCK.getDefaultState());
		Vec3d c = Vec3d.ofCenter(end);
		this.world.spawnParticles(ParticleTypes.SPORE_BLOSSOM_AIR, c.x, c.y, c.z, 30, 0.6, 0.6, 0.6, 0.0);
		this.world.spawnParticles(ParticleTypes.CRIMSON_SPORE, c.x, c.y, c.z, 20, 0.6, 0.6, 0.6, 0.0);
		this.world.playSound(null, end, SoundEvents.BLOCK_FUNGUS_BREAK, SoundCategory.BLOCKS, 1.2f, 0.5f);
		this.world.playSound(null, end, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 0.8f, 0.6f);
		sproutAround();
	}

	/** Mushrooms on the podzol (any light: podzol holds them) round the tendril's foot. */
	private void sproutAround() {
		Random random = Random.create(this.start.asLong());
		for (int n = 0; n < 6; n++) {
			BlockPos ground = this.start.add(random.nextInt(5) - 2, 0, random.nextInt(5) - 2);
			for (int dy = 1; dy >= -1; dy--) {
				BlockPos g = ground.up(dy);
				BlockPos above = g.up();
				if (this.world.getBlockState(g).isOf(Blocks.PODZOL) && this.world.getBlockState(above).isAir() && !this.path.contains(above)) {
					BlockState mushroom = (random.nextBoolean() ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).getDefaultState();
					if (mushroom.canPlaceAt(this.world, above)) {
						this.world.setBlockState(above, mushroom);
					}
					break;
				}
			}
		}
	}

	private void finishNow() {
		while (!this.finished && this.placed < this.path.size()) {
			BlockPos pos = this.path.get(this.placed);
			if (!this.world.isChunkLoaded(pos) || !canGrowInto(this.world.getBlockState(pos))) {
				break;
			}
			this.world.setBlockState(pos, blockAt(this.placed));
			this.placed++;
		}
		finish();
	}

	/** The swollen red tip that leads the growth: a shrunk mushroom block gliding a block ahead. */
	@Nullable
	private DisplayEntity.BlockDisplayEntity spawnTip(BlockPos at) {
		DisplayEntity.BlockDisplayEntity display = EntityType.BLOCK_DISPLAY.create(this.world);
		if (display == null) {
			return null;
		}
		NbtCompound nbt = new NbtCompound();
		nbt.put("block_state", NbtHelper.fromBlockState(Blocks.RED_MUSHROOM_BLOCK.getDefaultState()));
		NbtCompound transform = new NbtCompound();
		float s = 0.8f;
		transform.put("scale", floats(s, s, s));
		transform.put("translation", floats(-s / 2, -s / 2, -s / 2));
		transform.put("left_rotation", floats(0, 0, 0, 1));
		transform.put("right_rotation", floats(0, 0, 0, 1));
		nbt.put("transformation", transform);
		nbt.putInt("teleport_duration", this.ticksPerBlock);
		display.readNbt(nbt);
		Vec3d c = Vec3d.ofCenter(at);
		display.refreshPositionAndAngles(c.x, c.y, c.z, 0.0f, 0.0f);
		display.addCommandTag("frostbound_spore_tendril");
		this.world.spawnEntity(display);
		return display;
	}

	private static NbtList floats(float... values) {
		NbtList list = new NbtList();
		for (float v : values) {
			list.add(NbtFloat.of(v));
		}
		return list;
	}
}
