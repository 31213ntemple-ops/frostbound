package com.frostbound.livingtrees;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.materials.Materials;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What lives in a living tree's wood. Mining a block of its flesh ({@link LivingWoodBlock#GROWN grown} living wood,
 * survival only) has a {@code livingTrees.woodSpawnChance} (7.5%) chance to wake a mob, picked by weight from
 * {@code woodSpawnPool} (zombies, skeletons and spiders for now; the tree's own mobs and proficiency levels come later).
 *
 * The mob never appears inside the tree. It {@link Emergence emerges}: it stirs in the hole you mined (the tell),
 * then flies out of the tree on a long arc, growing as it goes, its outline glowing through the bark, to a roomy spot
 * on the ground outside ({@link #landing}), and lands with a crash; then it fights, glowing for {@code glowTicks}
 * (4 s) so you can find it. If nobody hurts it for
 * {@code pingTicks}, it pings its miner again ({@link #ping}: a glow, a call from its direction, a light over it), in
 * case it wandered somewhere out of sight.
 *
 * While any mob you woke is about (loaded and alive), you have {@link #UNREST Unrest}: grown living wood mines at
 * {@code unrestWoodSpeed} for you. Kill them and it lifts. At most {@code maxAwakePerPlayer} are woken for one player.
 * Who woke a mob, and whether it's still on its way out, is saved on it ({@link #WOKEN}).
 */
public final class TreeSpawns {
	/** You woke something in a living tree and it's still about: grown living wood mines slowly. */
	public static final RegistryEntry<StatusEffect> UNREST = Registry.registerReference(Registries.STATUS_EFFECT,
			Frostbound.id("unrest"), new UnrestEffect());

	/** On a woken mob: who woke it, when it was last hurt or pinged (world time), and whether it's still emerging. */
	public record Woken(UUID owner, long quietSince, boolean emerging) {
		public static final Codec<Woken> CODEC = RecordCodecBuilder.create(i -> i.group(
				Uuids.CODEC.fieldOf("owner").forGetter(Woken::owner),
				Codec.LONG.fieldOf("quiet_since").forGetter(Woken::quietSince),
				Codec.BOOL.fieldOf("emerging").forGetter(Woken::emerging)).apply(i, Woken::new));

		Woken quietFrom(long time) {
			return new Woken(this.owner, time, this.emerging);
		}
	}

	public static final AttachmentType<Woken> WOKEN = AttachmentRegistry.<Woken>builder()
			.persistent(Woken.CODEC)
			.buildAndRegister(Frostbound.id("woken"));

	/** Where a woken mob lands: the spot it stands on, and the ground under it (for the dust it throws up). */
	public record Landing(BlockPos pos, BlockState ground) {}

	/** Woken mobs glow in this team's colour (teal, like the wood's glow). */
	private static final String TEAM = "frostbound_woken";

	/** Woken mobs that are loaded. */
	private static final Set<MobEntity> AWAKE = Collections.newSetFromMap(new IdentityHashMap<>());
	/** Players with Unrest from us, so it's lifted even from one who isn't in the player list. */
	private static final Map<UUID, ServerPlayerEntity> MINERS = new HashMap<>();
	/** Players one of whose woken mobs was killed since the last upkeep: when their Unrest lifts, they're told. */
	private static final Set<UUID> AVENGED = new HashSet<>();

	private TreeSpawns() {}

	static FrostboundConfig.LivingTreeOptions options() {
		return FrostboundConfig.get().livingTrees;
	}

	static void init() {
		PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
			if (world instanceof ServerWorld serverWorld && player instanceof ServerPlayerEntity miner) {
				mined(serverWorld, miner, pos, state);
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof MobEntity mob && mob.hasAttached(WOKEN)) {
				AWAKE.add(mob);
				// Saved while still inside the tree: it carries on out from where it was.
				if (mob.getAttached(WOKEN).emerging() && !Emergence.isRunning(mob)) {
					Emergence.resume(mob);
				}
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
			if (entity instanceof MobEntity mob && AWAKE.remove(mob)) {
				Entity.RemovalReason reason = mob.getRemovalReason();
				if (reason != null && reason.shouldDestroy()) {
					leaveTeam(mob);
					if (reason == Entity.RemovalReason.KILLED) {
						AVENGED.add(mob.getAttached(WOKEN).owner());
					}
				}
			}
		});
		// A player hurting it means they've found it: the ping waits.
		ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, baseDamage, damageTaken, blocked) -> {
			Woken woken = target.getAttached(WOKEN);
			if (woken != null && source.getAttacker() instanceof PlayerEntity) {
				target.setAttached(WOKEN, woken.quietFrom(target.getWorld().getTime()));
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Emergence.tickAll();
			if (server.getTicks() % 10 == 0) {
				upkeep(server);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			AWAKE.clear();
			MINERS.clear();
			AVENGED.clear();
			Emergence.clear();
		});
	}

	/** A block was mined: grown living wood, by a player in survival, may wake something. */
	static void mined(ServerWorld world, ServerPlayerEntity player, BlockPos pos, BlockState state) {
		if (!state.isOf(Materials.LIVING_WOOD) || !state.get(LivingWoodBlock.GROWN) || player.isCreative() || player.isSpectator()) {
			return;
		}
		if (world.random.nextDouble() < options().woodSpawnChance && awake(player.getUuid()) < options().maxAwakePerPlayer) {
			wake(world, pos, player);
		}
	}

	/**
	 * Wakes a mob from the pool in the (mined) block at {@code from}, woken by {@code player}, and starts it on its way
	 * out of the tree. Null if the pool has nothing that can.
	 */
	public static @Nullable MobEntity wake(ServerWorld world, BlockPos from, ServerPlayerEntity player) {
		EntityType<?> type = pick(world.random);
		Entity entity = type == null ? null : type.create(world);
		if (!(entity instanceof MobEntity mob)) {
			if (entity != null) {
				entity.discard();
			}
			return null;
		}
		mob.refreshPositionAndAngles(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, world.random.nextFloat() * 360, 0);
		mob.initialize(world, world.getLocalDifficulty(from), SpawnReason.TRIGGERED, null);
		// No jockeys: a rider or a mount wouldn't come through the wood with it.
		if (mob.getVehicle() != null) {
			Entity mount = mob.getVehicle();
			mob.stopRiding();
			mount.discard();
		}
		mob.removeAllPassengers();
		mob.setPersistent();
		mob.setAttached(WOKEN, new Woken(player.getUuid(), world.getTime(), true));
		Emergence.start(mob, from, landing(world, from, mob.getType(), player));
		world.spawnEntity(mob);
		MINERS.put(player.getUuid(), player);
		player.addStatusEffect(unrest());
		player.sendMessage(Text.translatable("frostbound.living_tree.stirred").formatted(Formatting.DARK_AQUA), true);
		return mob;
	}

	/** A type from {@code woodSpawnPool}, by weight; unknown ids and anything that isn't a mob are skipped. */
	static @Nullable EntityType<?> pick(Random random) {
		List<EntityType<?>> types = new ArrayList<>();
		List<Integer> weights = new ArrayList<>();
		int total = 0;
		for (Map.Entry<String, Integer> entry : options().woodSpawnPool.entrySet()) {
			Identifier id = Identifier.tryParse(entry.getKey());
			if (id == null || entry.getValue() == null || entry.getValue() <= 0 || !Registries.ENTITY_TYPE.containsId(id)) {
				continue;
			}
			types.add(Registries.ENTITY_TYPE.get(id));
			weights.add(entry.getValue());
			total += entry.getValue();
		}
		if (total <= 0) {
			return null;
		}
		int roll = random.nextInt(total);
		for (int i = 0; i < types.size(); i++) {
			roll -= weights.get(i);
			if (roll < 0) {
				return types.get(i);
			}
		}
		return types.get(types.size() - 1);
	}

	/**
	 * Where a mob of {@code type} woken at {@code from} lands: on the ground outside the tree (never on its bark, wood or
	 * leaves, so never in your tunnel or on a branch), with room round it ({@code landingRoom} blocks on every side of
	 * the mob, a block over its head; the tree's bigger mobs will need it). Within {@code landingReach}; the best is
	 * {@code landingDistance} from where it woke (out in the open, not hugging the trunk), and near its height, then
	 * near the player. With nowhere that roomy, anywhere it fits; with nowhere at all, beside the player.
	 */
	public static Landing landing(ServerWorld world, BlockPos from, EntityType<?> type, @Nullable PlayerEntity player) {
		FrostboundConfig.LivingTreeOptions options = options();
		int reach = Math.max(2, options.landingReach);
		EntityDimensions size = type.getDimensions();
		record Spot(BlockPos pos, BlockState ground, double score) {}
		List<Spot> spots = new ArrayList<>();
		BlockPos.Mutable p = new BlockPos.Mutable();
		int top = from.getY() + 6, bottom = Math.max(world.getBottomY(), from.getY() - reach - 8);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double across = Math.sqrt(dx * dx + dz * dz);
				if (across > reach || !world.isChunkLoaded(p.set(from.getX() + dx, from.getY(), from.getZ() + dz))) {
					continue;
				}
				// Down the column: a solid top with two clear blocks over it is a spot.
				int clear = 0;
				for (int y = top; y >= bottom; y--) {
					p.set(from.getX() + dx, y, from.getZ() + dz);
					BlockState state = world.getBlockState(p);
					if (state.getCollisionShape(world, p).isEmpty() && state.getFluidState().isEmpty()) {
						clear++;
						continue;
					}
					if (clear >= 2 && !isTree(state) && state.isSideSolidFullSquare(world, p, Direction.UP)) {
						double score = Math.abs(across - options.landingDistance) + 0.25 * Math.abs(y + 1 - from.getY())
								+ (player == null ? 0 : 0.05 * Math.sqrt(player.squaredDistanceTo(Vec3d.ofBottomCenter(p.up()))));
						spots.add(new Spot(p.up().toImmutable(), state, score));
					}
					clear = 0;
				}
			}
		}
		spots.sort(java.util.Comparator.comparingDouble(Spot::score));
		for (double room : new double[] {Math.max(0, options.landingRoom), 0}) {
			double half = size.width() / 2 + room;
			for (Spot spot : spots) {
				Vec3d foot = Vec3d.ofBottomCenter(spot.pos());
				if (world.isSpaceEmpty(new net.minecraft.util.math.Box(foot.x - half, foot.y, foot.z - half,
						foot.x + half, foot.y + size.height() + (room > 0 ? 1 : 0), foot.z + half))) {
					return new Landing(spot.pos(), spot.ground());
				}
			}
		}
		BlockPos near = player != null ? player.getBlockPos() : from;
		for (int r = 0; r <= 3; r++) {
			for (BlockPos q : BlockPos.iterateOutwards(near, r, r, r)) {
				if (world.isSpaceEmpty(size.getBoxAt(Vec3d.ofBottomCenter(q)))) {
					return new Landing(q.toImmutable(), world.getBlockState(q.down()));
				}
			}
		}
		return new Landing(near, world.getBlockState(near.down()));
	}

	/** Where a woken mob still on its way out of its tree will land (null once it has, or if it isn't one). */
	public static @Nullable Landing landingOf(MobEntity mob) {
		return Emergence.landingOf(mob);
	}

	/** Part of a living tree: its bark, wood or leaves. */
	static boolean isTree(BlockState state) {
		return state.isOf(LivingTrees.LIVING_BARK) || state.isOf(Materials.LIVING_WOOD) || state.isOf(LivingTrees.LIVING_LEAVES);
	}

	/**
	 * Calls its miner's attention to a woken mob: it glows for {@code glowTicks}, calls out, and its miner (if online,
	 * in the same world) hears a chime from its direction and sees a light rise over it from any distance.
	 */
	public static void ping(MobEntity mob) {
		ServerWorld world = (ServerWorld) mob.getWorld();
		glow(mob, options().glowTicks);
		mob.playAmbientSound();
		world.spawnParticles(ParticleTypes.GLOW, mob.getX(), mob.getBodyY(0.5), mob.getZ(), 14, 0.35, 0.6, 0.35, 0.05);
		Woken woken = mob.getAttached(WOKEN);
		ServerPlayerEntity owner = woken == null ? null : owner(world.getServer(), woken.owner());
		if (owner == null || owner.getWorld() != world) {
			return;
		}
		double top = mob.getBoundingBox().maxY;
		for (int i = 0; i < 8; i++) {
			world.spawnParticles(owner, ParticleTypes.END_ROD, true, mob.getX(), top + 0.6 + i * 0.6, mob.getZ(), 3, 0.06, 0.2, 0.06, 0.01);
		}
		world.spawnParticles(owner, ParticleTypes.GLOW, true, mob.getX(), top + 2.4, mob.getZ(), 16, 0.15, 1.8, 0.15, 0.02);
		// The chime is placed between the player and the mob (at most 8 blocks off), so it's heard from its direction however far.
		Vec3d ear = owner.getEyePos(), to = mob.getEyePos().subtract(ear);
		double far = to.length();
		Vec3d at = far > 8 ? ear.add(to.multiply(8 / far)) : mob.getEyePos();
		sendSound(owner, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, at, 1.0f, 0.55f);
		sendSound(owner, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, at, 1.0f, 0.7f);
	}

	private static void sendSound(ServerPlayerEntity player, SoundEvent sound, Vec3d at, float volume, float pitch) {
		player.networkHandler.sendPacket(new PlaySoundS2CPacket(Registries.SOUND_EVENT.getEntry(sound), SoundCategory.HOSTILE,
				at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
	}

	/** Lights {@code mob}'s outline (seen through walls) in the woken's colour for {@code ticks}. */
	static void glow(MobEntity mob, int ticks) {
		Scoreboard scoreboard = mob.getWorld().getScoreboard();
		Team team = scoreboard.getTeam(TEAM);
		if (team == null) {
			team = scoreboard.addTeam(TEAM);
			team.setColor(Formatting.DARK_AQUA);
		}
		if (scoreboard.getScoreHolderTeam(mob.getNameForScoreboard()) == null) {
			scoreboard.addScoreHolderToTeam(mob.getNameForScoreboard(), team);
		}
		StatusEffectInstance current = mob.getStatusEffect(StatusEffects.GLOWING);
		if (current == null || current.getDuration() < ticks) {
			mob.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, ticks, 0, false, false));
		}
	}

	private static void leaveTeam(MobEntity mob) {
		Scoreboard scoreboard = mob.getWorld().getScoreboard();
		Team team = scoreboard.getTeam(TEAM);
		if (team != null && scoreboard.getScoreHolderTeam(mob.getNameForScoreboard()) == team) {
			scoreboard.removeScoreHolderFromTeam(mob.getNameForScoreboard(), team);
		}
	}

	/** Twice a second: pings for mobs left alone too long, and Unrest on exactly the players who have mobs about. */
	static void upkeep(MinecraftServer server) {
		Map<UUID, Integer> counts = new HashMap<>();
		for (MobEntity mob : List.copyOf(AWAKE)) {
			Woken woken = mob.getAttached(WOKEN);
			if (!mob.isAlive() || woken == null) {
				continue;
			}
			counts.merge(woken.owner(), 1, Integer::sum);
			long now = mob.getWorld().getTime();
			if (!woken.emerging() && now - woken.quietSince() >= options().pingTicks) {
				mob.setAttached(WOKEN, woken.quietFrom(now));
				ping(mob);
			}
		}
		Set<ServerPlayerEntity> players = Collections.newSetFromMap(new IdentityHashMap<>());
		players.addAll(MINERS.values());
		players.addAll(server.getPlayerManager().getPlayerList());
		for (ServerPlayerEntity player : players) {
			UUID id = player.getUuid();
			if (player.isRemoved()) {
				MINERS.remove(id, player);
				continue;
			}
			boolean owes = counts.containsKey(id);
			if (owes && !player.hasStatusEffect(UNREST)) {
				player.addStatusEffect(unrest());
			} else if (!owes && player.hasStatusEffect(UNREST)) {
				player.removeStatusEffect(UNREST);
				if (AVENGED.contains(id)) {
					player.sendMessage(Text.translatable("frostbound.living_tree.settled").formatted(Formatting.DARK_AQUA), true);
					sendSound(player, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, player.getEyePos(), 0.8f, 1.4f);
				}
			}
			if (!owes) {
				MINERS.remove(id);
			}
		}
		AVENGED.clear();
	}

	/** How many mobs {@code owner} woke are loaded and alive. */
	public static int awake(UUID owner) {
		int n = 0;
		for (MobEntity mob : AWAKE) {
			Woken woken = mob.getAttached(WOKEN);
			if (mob.isAlive() && woken != null && woken.owner().equals(owner)) {
				n++;
			}
		}
		return n;
	}

	static @Nullable ServerPlayerEntity owner(MinecraftServer server, UUID id) {
		ServerPlayerEntity player = MINERS.get(id);
		return player != null && !player.isRemoved() ? player : server.getPlayerManager().getPlayer(id);
	}

	private static StatusEffectInstance unrest() {
		return new StatusEffectInstance(UNREST, StatusEffectInstance.INFINITE, 0, false, false, true);
	}

	/** Unrest: only a marker (the slowdown is in {@link LivingWoodBlock}); it lasts as long as your woken mobs. */
	static final class UnrestEffect extends StatusEffect {
		UnrestEffect() {
			super(StatusEffectCategory.HARMFUL, 0x3E8A70);
		}
	}
}
