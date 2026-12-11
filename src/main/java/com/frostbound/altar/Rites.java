package com.frostbound.altar;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.materials.Materials;
import com.frostbound.wetcaves.WetCaves;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.condition.LootConditionType;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rites of the Altar of the Ancients: what ritual residue is spent on. Each proficiency level brings residue
 * ({@code altar.residuePerLevel}); at the altar's Rites page a player spends it, with living wood and the mob's own
 * drop, on one of the mobs they've unlocked:
 * <ul>
 *   <li><b>Lure</b>: the trees wake it more often (its weight in the pool ×{@code 1 + lurePerRank × rank}).</li>
 *   <li><b>Bounty</b>: it drops more, a chance for an extra roll of its drops ({@code bounty_chance} on its loot table:
 *   {@code per_rank} a rank).</li>
 * </ul>
 * Up to {@code altar.maxRiteRank} (3) ranks each. Rank {@code r} costs {@code r} residue, {@code riteWoodPerRank × r}
 * living wood and {@code riteDropPerRank × r} of the mob's own drop ({@code altar.riteDrops}), from the inventory.
 * Saved on the player, kept through death.
 */
public final class Rites {
	public enum Kind {
		LURE, BOUNTY;

		public String key(Identifier mob) {
			return this.name().toLowerCase(java.util.Locale.ROOT) + ":" + mob;
		}
	}

	public static final AttachmentType<Map<String, Integer>> RANKS = AttachmentRegistry.<Map<String, Integer>>builder()
			.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT))
			.copyOnDeath()
			.initializer(Map::of)
			.buildAndRegister(Frostbound.id("rites"));

	/** One unlocked mob's ranks and what the next rank of each costs (empty at the top). */
	public record Rite(Identifier mob, int lure, int bounty, List<Proficiency.Requirement> lureCost, List<Proficiency.Requirement> bountyCost) {
		public static final PacketCodec<RegistryByteBuf, Rite> CODEC = PacketCodec.tuple(
				Identifier.PACKET_CODEC, Rite::mob,
				PacketCodecs.VAR_INT, Rite::lure,
				PacketCodecs.VAR_INT, Rite::bounty,
				Proficiency.Requirement.CODEC.collect(PacketCodecs.toList()), Rite::lureCost,
				Proficiency.Requirement.CODEC.collect(PacketCodecs.toList()), Rite::bountyCost,
				Rite::new);

		public int rank(Kind kind) {
			return kind == Kind.LURE ? this.lure : this.bounty;
		}

		public List<Proficiency.Requirement> cost(Kind kind) {
			return kind == Kind.LURE ? this.lureCost : this.bountyCost;
		}
	}

	/** Server → client: the player's rites (one per unlocked mob, in level order) and the top rank. */
	public record SyncPayload(List<Rite> rites, int maxRank) implements CustomPayload {
		public static final CustomPayload.Id<SyncPayload> ID = new CustomPayload.Id<>(Frostbound.id("rites"));
		public static final PacketCodec<RegistryByteBuf, SyncPayload> CODEC = PacketCodec.tuple(
				Rite.CODEC.collect(PacketCodecs.toList()), SyncPayload::rites,
				PacketCodecs.VAR_INT, SyncPayload::maxRank,
				SyncPayload::new);

		@Override
		public Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	/** Client → server: raise {@code kind} for {@code mob} at the altar at {@code pos}. */
	public record RaisePayload(BlockPos pos, Identifier mob, int kind) implements CustomPayload {
		public static final CustomPayload.Id<RaisePayload> ID = new CustomPayload.Id<>(Frostbound.id("rite_raise"));
		public static final PacketCodec<RegistryByteBuf, RaisePayload> CODEC = PacketCodec.tuple(
				BlockPos.PACKET_CODEC, RaisePayload::pos,
				Identifier.PACKET_CODEC, RaisePayload::mob,
				PacketCodecs.VAR_INT, RaisePayload::kind,
				RaisePayload::new);

		@Override
		public Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	/**
	 * {@code frostbound:bounty_chance}: passes with chance {@code chance + per_rank × rank}, the rank being the killer's
	 * Bounty for the killed mob's type (0 without a player killer).
	 */
	public record BountyChance(float chance, float perRank) implements LootCondition {
		public static final MapCodec<BountyChance> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.FLOAT.fieldOf("chance").forGetter(BountyChance::chance),
				Codec.FLOAT.optionalFieldOf("per_rank", 0.0f).forGetter(BountyChance::perRank)
		).apply(i, BountyChance::new));

		@Override
		public LootConditionType getType() {
			return BOUNTY_CHANCE;
		}

		@Override
		public boolean test(LootContext context) {
			Entity killed = context.get(LootContextParameters.THIS_ENTITY);
			PlayerEntity killer = context.get(LootContextParameters.LAST_DAMAGE_PLAYER);
			int rank = killed == null || killer == null ? 0 : rank(killer, Kind.BOUNTY, killed.getType());
			return context.getRandom().nextFloat() < this.chance + this.perRank * rank;
		}

		@Override
		public java.util.Set<net.minecraft.loot.context.LootContextParameter<?>> getRequiredParameters() {
			return java.util.Set.of(LootContextParameters.THIS_ENTITY);
		}
	}

	public static final LootConditionType BOUNTY_CHANCE = Registry.register(Registries.LOOT_CONDITION_TYPE, Frostbound.id("bounty_chance"),
			new LootConditionType(BountyChance.CODEC));

	private Rites() {}

	static void init() {
		PayloadTypeRegistry.playS2C().register(SyncPayload.ID, SyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RaisePayload.ID, RaisePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RaisePayload.ID, (payload, context) -> {
			if (payload.kind() >= 0 && payload.kind() < Kind.values().length) {
				raise(context.player(), payload.pos(), payload.mob(), Kind.values()[payload.kind()]);
			}
		});
	}

	public static FrostboundConfig.AltarOptions options() {
		return FrostboundConfig.get().altar;
	}

	public static int rank(PlayerEntity player, Kind kind, EntityType<?> type) {
		return rank(player, kind, Registries.ENTITY_TYPE.getId(type));
	}

	public static int rank(PlayerEntity player, Kind kind, Identifier mob) {
		Map<String, Integer> ranks = player.getAttached(RANKS);
		Integer rank = ranks == null ? null : ranks.get(kind.key(mob));
		return rank == null ? 0 : rank;
	}

	public static void set(ServerPlayerEntity player, Kind kind, Identifier mob, int rank) {
		Map<String, Integer> ranks = new HashMap<>(player.getAttachedOrElse(RANKS, Map.of()));
		ranks.put(kind.key(mob), Math.max(0, Math.min(options().maxRiteRank, rank)));
		player.setAttached(RANKS, Map.copyOf(ranks));
		sync(player);
	}

	/** The mobs {@code player} has unlocked (everything the levels up to theirs awaken), in level order. */
	public static List<Identifier> unlocked(PlayerEntity player) {
		List<Identifier> out = new ArrayList<>();
		for (int l = 0; l <= Proficiency.level(player); l++) {
			for (Identifier mob : Proficiency.awakens(l)) {
				if (!out.contains(mob)) {
					out.add(mob);
				}
			}
		}
		return out;
	}

	/** What rank {@code rank} (1 up) of a rite for {@code mob} costs: residue, living wood, the mob's own drop. */
	public static List<Proficiency.Requirement> cost(Identifier mob, int rank) {
		List<Proficiency.Requirement> out = new ArrayList<>();
		if (rank < 1 || rank > options().maxRiteRank) {
			return out;
		}
		out.add(new Proficiency.Requirement(WetCaves.RITUAL_RESIDUE, rank * Math.max(1, options().riteResiduePerRank)));
		if (options().riteWoodPerRank > 0) {
			out.add(new Proficiency.Requirement(Materials.LIVING_WOOD_ITEM, rank * options().riteWoodPerRank));
		}
		Item drop = drop(mob);
		if (drop != null && options().riteDropPerRank > 0) {
			out.add(new Proficiency.Requirement(drop, rank * options().riteDropPerRank));
		}
		return out;
	}

	/** The mob's own drop, as the rites ask for it ({@code altar.riteDrops}, else ancient fragments). */
	public static @Nullable Item drop(Identifier mob) {
		String id = options().riteDrops == null ? null : options().riteDrops.get(mob.toString());
		Identifier parsed = id == null ? null : Identifier.tryParse(id);
		if (parsed != null && Registries.ITEM.containsId(parsed)) {
			return Registries.ITEM.get(parsed);
		}
		return Materials.ANCIENT_FRAGMENT;
	}

	/** Raises a rite if the player is at the altar, has unlocked the mob and carries the cost; true if it did. */
	public static boolean raise(ServerPlayerEntity player, BlockPos pos, Identifier mob, Kind kind) {
		if (AltarOfferings.reach(player, pos) == null || !unlocked(player).contains(mob)) {
			return false;
		}
		int next = rank(player, kind, mob) + 1;
		List<Proficiency.Requirement> cost = cost(mob, next);
		if (cost.isEmpty() || !cost.stream().allMatch(r -> count(player, r.item()) >= r.count())) {
			return false;
		}
		for (Proficiency.Requirement r : cost) {
			AltarOfferings.takeFromInventory(player, r.item(), r.count());
		}
		set(player, kind, mob, next);
		com.frostbound.advancement.FrostboundEvents.trigger(player, com.frostbound.advancement.FrostboundEvents.RITE);
		ServerWorld world = (ServerWorld) player.getWorld();
		double x = pos.getX() + 0.5, y = pos.getY() + AltarIcons.TOP + 0.3, z = pos.getZ() + 0.5;
		world.playSound(null, x, y, z, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1.0f, 1.1f + 0.1f * next);
		world.playSound(null, x, y, z, SoundEvents.BLOCK_SCULK_CATALYST_BLOOM, SoundCategory.BLOCKS, 0.7f, 1.2f);
		world.spawnParticles(ParticleTypes.GLOW, x, y, z, 16 + 8 * next, 0.25, 0.3, 0.25, 0.08);
		world.spawnParticles(ParticleTypes.SCULK_SOUL, x, y, z, 4 * next, 0.2, 0.2, 0.2, 0.03);
		Text name = Registries.ENTITY_TYPE.get(mob).getName();
		player.sendMessage(Text.translatable("frostbound.altar.rite." + kind.name().toLowerCase(java.util.Locale.ROOT), name, next)
				.formatted(Formatting.DARK_AQUA), true);
		return true;
	}

	static int count(PlayerEntity player, Item item) {
		int n = 0;
		for (int i = 0; i < player.getInventory().size(); i++) {
			var stack = player.getInventory().getStack(i);
			if (stack.isOf(item)) {
				n += stack.getCount();
			}
		}
		return n;
	}

	/** Ritual residue a level brings ({@code altar.residuePerLevel}; the last entry for any past the list). */
	public static int residueFor(int level) {
		List<Integer> per = options().residuePerLevel;
		if (per == null || per.isEmpty() || level < 1) {
			return 0;
		}
		Integer n = per.get(Math.min(level, per.size()) - 1);
		return n == null ? 0 : Math.max(0, n);
	}

	public static void sync(ServerPlayerEntity player) {
		if (!ServerPlayNetworking.canSend(player, SyncPayload.ID)) {
			return;
		}
		List<Rite> rites = new ArrayList<>();
		for (Identifier mob : unlocked(player)) {
			int lure = rank(player, Kind.LURE, mob), bounty = rank(player, Kind.BOUNTY, mob);
			rites.add(new Rite(mob, lure, bounty, cost(mob, lure + 1), cost(mob, bounty + 1)));
		}
		ServerPlayNetworking.send(player, new SyncPayload(rites, options().maxRiteRank));
	}

	// ---- The trees' pool ----

	/**
	 * What the trees can wake for {@code player}, entity type → weight: every mob their proficiency has unlocked, the
	 * lower levels' always more common ({@code altar.tierWeights}), each ×{@code 1 + lurePerRank × Lure rank}; plus
	 * {@code livingTrees.woodSpawnPool} (extras from a data pack or config) as they are.
	 */
	public static Map<EntityType<?>, Double> pool(@Nullable PlayerEntity player) {
		Map<EntityType<?>, Double> pool = new LinkedHashMap<>();
		if (FrostboundConfig.get().livingTrees.proficiencyPool) {
			int level = player == null ? 0 : Proficiency.level(player);
			List<Integer> tierWeights = options().tierWeights;
			for (int l = 0; l <= level; l++) {
				double weight = tierWeights == null || tierWeights.isEmpty() ? 1 : tierWeights.get(Math.min(l, tierWeights.size() - 1));
				for (Identifier mob : Proficiency.awakens(l)) {
					if (weight <= 0 || !Registries.ENTITY_TYPE.containsId(mob)) {
						continue;
					}
					int lure = player == null ? 0 : rank(player, Kind.LURE, mob);
					pool.merge(Registries.ENTITY_TYPE.get(mob), weight * (1 + options().lurePerRank * lure), Double::sum);
				}
			}
		}
		Map<String, Integer> extra = FrostboundConfig.get().livingTrees.woodSpawnPool;
		if (extra != null) {
			for (Map.Entry<String, Integer> entry : extra.entrySet()) {
				Identifier id = Identifier.tryParse(entry.getKey());
				if (id != null && entry.getValue() != null && entry.getValue() > 0 && Registries.ENTITY_TYPE.containsId(id)) {
					pool.merge(Registries.ENTITY_TYPE.get(id), (double) entry.getValue(), Double::sum);
				}
			}
		}
		return pool;
	}

	/** A type from {@link #pool}, by weight; null if it's empty. */
	public static @Nullable EntityType<?> pick(Random random, @Nullable PlayerEntity player) {
		Map<EntityType<?>, Double> pool = pool(player);
		double total = pool.values().stream().mapToDouble(Double::doubleValue).sum();
		if (total <= 0) {
			return null;
		}
		double roll = random.nextDouble() * total;
		EntityType<?> last = null;
		for (Map.Entry<EntityType<?>, Double> e : pool.entrySet()) {
			last = e.getKey();
			roll -= e.getValue();
			if (roll < 0) {
				return last;
			}
		}
		return last;
	}
}
