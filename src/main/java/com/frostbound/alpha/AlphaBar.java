package com.frostbound.alpha;

import com.frostbound.Frostbound;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Uuids;

import java.util.List;
import java.util.UUID;

/**
 * The Alpha's boss bar and its phase hitches. A vanilla bar can only be notched evenly, so the bar
 * itself is plain and the client draws the two hitches on it (client.alpha.AlphaBarHitches): the
 * server tells each player which bar is the Alpha's, and where its hitches are, when the bar is
 * shown to them.
 */
public final class AlphaBar {
	private AlphaBar() {}

	/** Bar {@code bar} is an Alpha's; draw a hitch at each share of {@code hitches} (highest first). */
	public record HitchesPayload(UUID bar, List<Float> hitches) implements CustomPayload {
		public static final CustomPayload.Id<HitchesPayload> ID = new CustomPayload.Id<>(Frostbound.id("alpha_bar_hitches"));
		public static final PacketCodec<RegistryByteBuf, HitchesPayload> CODEC = PacketCodec.tuple(
				Uuids.PACKET_CODEC, HitchesPayload::bar,
				PacketCodecs.FLOAT.collect(PacketCodecs.toList()), HitchesPayload::hitches,
				HitchesPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	static void init() {
		PayloadTypeRegistry.playS2C().register(HitchesPayload.ID, HitchesPayload.CODEC);
	}

	/** Tells {@code player} that {@code bar} is an Alpha's, with the configured hitches. */
	static void sendHitches(ServerPlayerEntity player, UUID bar, double[] hitches) {
		if (player.networkHandler == null || !ServerPlayNetworking.canSend(player, HitchesPayload.ID)) {
			return;
		}
		Float[] shares = new Float[hitches.length];
		for (int i = 0; i < hitches.length; i++) {
			shares[i] = (float) hitches[i];
		}
		ServerPlayNetworking.send(player, new HitchesPayload(bar, List.of(shares)));
	}
}
