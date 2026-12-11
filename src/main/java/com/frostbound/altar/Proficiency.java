package com.frostbound.altar;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A player's proficiency: the level they've reached at the Altar of the Ancients (0 to start, one more for each
 * offering made, up to the number of tiers in {@code altar.tiers}). Saved on the player, kept through death, and sent
 * to their client with what the next level takes ({@link SyncPayload}), which the altar shows.
 */
public final class Proficiency {
	public static final AttachmentType<Integer> LEVEL = AttachmentRegistry.<Integer>builder()
			.persistent(Codec.INT)
			.copyOnDeath()
			.initializer(() -> 0)
			.buildAndRegister(Frostbound.id("proficiency"));

	/** {@code count} of {@code item}: one line of an offering. */
	public record Requirement(Item item, int count) {
		public static final PacketCodec<RegistryByteBuf, Requirement> CODEC = PacketCodec.tuple(
				PacketCodecs.registryValue(RegistryKeys.ITEM), Requirement::item,
				PacketCodecs.VAR_INT, Requirement::count,
				Requirement::new);
	}

	/**
	 * Server → client: the player's level, the highest there is, what the next one takes (empty at the top), and what
	 * the trees wake at each level ({@link #awakens}), all from the server's config so the altar's screen agrees with it.
	 */
	public record SyncPayload(int level, int max, List<Requirement> next, List<List<Identifier>> awakens) implements CustomPayload {
		public static final CustomPayload.Id<SyncPayload> ID = new CustomPayload.Id<>(Frostbound.id("proficiency"));
		public static final PacketCodec<RegistryByteBuf, SyncPayload> CODEC = PacketCodec.tuple(
				PacketCodecs.VAR_INT, SyncPayload::level,
				PacketCodecs.VAR_INT, SyncPayload::max,
				Requirement.CODEC.collect(PacketCodecs.toList()), SyncPayload::next,
				Identifier.PACKET_CODEC.collect(PacketCodecs.toList()).collect(PacketCodecs.toList()), SyncPayload::awakens,
				SyncPayload::new);

		@Override
		public Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	private Proficiency() {}

	public static int level(PlayerEntity player) {
		Integer level = player.getAttached(LEVEL);
		return level == null ? 0 : level;
	}

	/** The highest level there is (one per tier). */
	public static int maxLevel() {
		return FrostboundConfig.get().altar.tiers.size();
	}

	/** What reaching {@code level} + 1 takes: the next tier's items (unknown ids skipped), or empty at the top. */
	public static List<Requirement> requirements(int level) {
		List<Map<String, Integer>> tiers = FrostboundConfig.get().altar.tiers;
		List<Requirement> out = new ArrayList<>();
		if (level < 0 || level >= tiers.size() || tiers.get(level) == null) {
			return out;
		}
		for (Map.Entry<String, Integer> e : tiers.get(level).entrySet()) {
			Identifier id = Identifier.tryParse(e.getKey());
			if (id != null && Registries.ITEM.containsId(id) && e.getValue() != null && e.getValue() > 0) {
				out.add(new Requirement(Registries.ITEM.get(id), e.getValue()));
			}
		}
		return out;
	}

	/** What the trees can wake from {@code level} on that they couldn't before (entity ids; level 0 is the start). */
	public static List<Identifier> awakens(int level) {
		List<List<String>> awakens = FrostboundConfig.get().altar.awakens;
		List<Identifier> out = new ArrayList<>();
		if (awakens == null || level < 0 || level >= awakens.size() || awakens.get(level) == null) {
			return out;
		}
		for (String id : awakens.get(level)) {
			Identifier parsed = id == null ? null : Identifier.tryParse(id);
			if (parsed != null) {
				out.add(parsed);
			}
		}
		return out;
	}

	public static void set(ServerPlayerEntity player, int level) {
		player.setAttached(LEVEL, Math.max(0, Math.min(maxLevel(), level)));
		sync(player);
		Rites.sync(player);
	}

	public static void sync(ServerPlayerEntity player) {
		if (ServerPlayNetworking.canSend(player, SyncPayload.ID)) {
			int level = level(player);
			List<List<Identifier>> awakens = new ArrayList<>();
			for (int l = 0; l <= maxLevel(); l++) {
				awakens.add(awakens(l));
			}
			ServerPlayNetworking.send(player, new SyncPayload(level, maxLevel(), requirements(level), awakens));
		}
	}
}
