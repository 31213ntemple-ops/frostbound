package com.frostbound.wetcaves.mobs;

import com.frostbound.wetcaves.WetCaves;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * An Ancient Glyph in flight from an {@link OvergrownZombieEntity}'s hand. It follows a fixed arc (worked out the
 * same on both sides from its start, end and flight time, so it never stutters) and, where it comes down, sets into
 * the ground as an {@link AncientGlyphBlock} tied to its thrower.
 */
public class ThrownGlyphEntity extends Entity {
	private static final TrackedData<Vector3f> FROM = DataTracker.registerData(ThrownGlyphEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
	private static final TrackedData<Vector3f> TO = DataTracker.registerData(ThrownGlyphEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
	private static final TrackedData<Integer> FLIGHT = DataTracker.registerData(ThrownGlyphEntity.class, TrackedDataHandlerRegistry.INTEGER);
	private @Nullable UUID thrower;

	public ThrownGlyphEntity(EntityType<? extends ThrownGlyphEntity> type, World world) {
		super(type, world);
		this.noClip = true;
	}

	public ThrownGlyphEntity(World world, OvergrownZombieEntity thrower, Vec3d landing) {
		this(WetCaves.THROWN_GLYPH, world);
		Vec3d from = thrower.getPos().add(0, thrower.getHeight() + 0.2, 0);
		this.thrower = thrower.getUuid();
		int flight = Math.max(10, (int) Math.round(from.distanceTo(landing) * 2.2));
		this.dataTracker.set(FROM, from.toVector3f());
		this.dataTracker.set(TO, landing.toVector3f());
		this.dataTracker.set(FLIGHT, flight);
		this.setPosition(from);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		builder.add(FROM, new Vector3f());
		builder.add(TO, new Vector3f());
		builder.add(FLIGHT, 20);
	}

	/** Where it is {@code t} ticks into its flight: a parabola peaking 2.5 blocks over the higher end. */
	public Vec3d at(float t) {
		Vec3d from = new Vec3d(this.dataTracker.get(FROM)), to = new Vec3d(this.dataTracker.get(TO));
		float s = Math.min(1.0f, t / this.dataTracker.get(FLIGHT));
		Vec3d flat = from.lerp(to, s);
		double peak = Math.max(from.y, to.y) + 2.5;
		// Height: from → peak → to, smooth.
		double y = (1 - s) * (1 - s) * from.y + 2 * (1 - s) * s * (2 * peak - (from.y + to.y) / 2) + s * s * to.y;
		return new Vec3d(flat.x, y, flat.z);
	}

	public int flightTicks() {
		return this.dataTracker.get(FLIGHT);
	}

	@Override
	public void tick() {
		super.tick();
		Vec3d now = this.at(this.age);
		this.setPosition(now);
		if (this.getWorld() instanceof ServerWorld world) {
			if (this.age % 2 == 0) {
				world.spawnParticles(ParticleTypes.GLOW, now.x, now.y + 0.25, now.z, 1, 0.08, 0.08, 0.08, 0.0);
			}
			if (this.age >= this.flightTicks()) {
				this.land(world, now);
				this.discard();
			}
		}
	}

	private void land(ServerWorld world, Vec3d where) {
		OvergrownZombieEntity owner = this.thrower != null && world.getEntity(this.thrower) instanceof OvergrownZombieEntity z ? z : null;
		BlockPos spot = findSpot(world, BlockPos.ofFloored(where));
		if (spot == null) {
			if (owner != null) {
				owner.glyphLost();
			}
			return;
		}
		BlockState below = world.getBlockState(spot.down());
		world.setBlockState(spot, WetCaves.ANCIENT_GLYPH.getDefaultState());
		if (world.getBlockEntity(spot) instanceof AncientGlyphBlock.Entity glyph && owner != null) {
			glyph.setOwner(owner.getUuid());
		}
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, below), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5,
				24, 0.4, 0.1, 0.4, 0.1);
		world.spawnParticles(ParticleTypes.GLOW, spot.getX() + 0.5, spot.getY() + 0.6, spot.getZ() + 0.5, 12, 0.35, 0.35, 0.35, 0.03);
		world.playSound(null, spot, SoundEvents.BLOCK_DEEPSLATE_BRICKS_PLACE, SoundCategory.HOSTILE, 1.2f, 0.6f);
		world.playSound(null, spot, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.HOSTILE, 1.0f, 0.7f);
		if (owner != null) {
			owner.glyphSet(spot);
		}
	}

	/** Air (or a plant) over solid ground near {@code pos}: straight down first, then a step round. */
	static @Nullable BlockPos findSpot(ServerWorld world, BlockPos pos) {
		for (int r = 0; r <= 3; r++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
						continue;
					}
					for (int dy = 3; dy >= -6; dy--) {
						BlockPos p = pos.add(dx, dy, dz);
						BlockState there = world.getBlockState(p);
						if ((there.isAir() || there.isReplaceable()) && there.getFluidState().isEmpty()
								&& world.getBlockState(p.down()).isSideSolidFullSquare(world, p.down(), Direction.UP)
								&& world.getOtherEntities(null, new net.minecraft.util.math.Box(p)).stream().noneMatch(e -> e instanceof net.minecraft.entity.LivingEntity)) {
							return p;
						}
					}
				}
			}
		}
		return null;
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean canHit() {
		return false;
	}

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		if (nbt.containsUuid("Thrower")) {
			this.thrower = nbt.getUuid("Thrower");
		}
		this.dataTracker.set(FROM, new Vector3f(nbt.getFloat("FromX"), nbt.getFloat("FromY"), nbt.getFloat("FromZ")));
		this.dataTracker.set(TO, new Vector3f(nbt.getFloat("ToX"), nbt.getFloat("ToY"), nbt.getFloat("ToZ")));
		this.dataTracker.set(FLIGHT, Math.max(1, nbt.getInt("Flight")));
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		if (this.thrower != null) {
			nbt.putUuid("Thrower", this.thrower);
		}
		Vector3f from = this.dataTracker.get(FROM), to = this.dataTracker.get(TO);
		nbt.putFloat("FromX", from.x);
		nbt.putFloat("FromY", from.y);
		nbt.putFloat("FromZ", from.z);
		nbt.putFloat("ToX", to.x);
		nbt.putFloat("ToY", to.y);
		nbt.putFloat("ToZ", to.z);
		nbt.putInt("Flight", this.flightTicks());
	}
}
