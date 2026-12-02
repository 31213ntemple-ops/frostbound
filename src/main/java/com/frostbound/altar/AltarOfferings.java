package com.frostbound.altar;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.livingtrees.LivingTrees;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Offering at the Altar of the Ancients. Over the altar float the items your next proficiency level takes, see-through
 * until you've laid them there. Sneak and use the altar to lay down what's in your hand (as much as is still wanted);
 * sneak and use while aiming at one of the icons to take what you laid of it back. Use it without sneaking to open its
 * screen, which makes the offering once everything's there: it's used up, and your level goes up by one.
 *
 * What's been laid is kept per player on the altar ({@link AncientAltarBlockEntity}); your level is on you
 * ({@link Proficiency}). The client asks ({@link UsePayload}, {@link OfferPayload}) and the server checks everything:
 * that you're in {@code altar.reach}, that it's an altar, what's wanted, and what you laid.
 */
public final class AltarOfferings {
	/** Client → server: sneak-used the altar at {@code pos}, aiming at the icon of {@code aimed} (if any). */
	public record UsePayload(BlockPos pos, Optional<Item> aimed) implements CustomPayload {
		public static final CustomPayload.Id<UsePayload> ID = new CustomPayload.Id<>(Frostbound.id("altar_use"));
		public static final PacketCodec<RegistryByteBuf, UsePayload> CODEC = PacketCodec.tuple(
				BlockPos.PACKET_CODEC, UsePayload::pos,
				PacketCodecs.optional(PacketCodecs.registryValue(RegistryKeys.ITEM)), UsePayload::aimed,
				UsePayload::new);

		@Override
		public Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	/** Client → server: make the offering at the altar at {@code pos} (the screen's button). */
	public record OfferPayload(BlockPos pos) implements CustomPayload {
		public static final CustomPayload.Id<OfferPayload> ID = new CustomPayload.Id<>(Frostbound.id("altar_offer"));
		public static final PacketCodec<RegistryByteBuf, OfferPayload> CODEC = PacketCodec.tuple(BlockPos.PACKET_CODEC, OfferPayload::pos, OfferPayload::new);

		@Override
		public Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	/** What a sneak-use did. */
	public enum Use { OFFERED, TOOK_BACK, NOT_WANTED, ENOUGH, NOTHING, OUT_OF_REACH }

	private AltarOfferings() {}

	static void init() {
		PayloadTypeRegistry.playS2C().register(Proficiency.SyncPayload.ID, Proficiency.SyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(UsePayload.ID, UsePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(OfferPayload.ID, OfferPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(UsePayload.ID, (payload, context) -> use(context.player(), payload.pos(), payload.aimed().orElse(null)));
		ServerPlayNetworking.registerGlobalReceiver(OfferPayload.ID, (payload, context) -> offer(context.player(), payload.pos()));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Proficiency.sync(handler.getPlayer()));
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> Proficiency.sync(newPlayer));
		// The tiers may have changed with the config.
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> server.getPlayerManager().getPlayerList().forEach(Proficiency::sync));
	}

	/** The altar at {@code pos} if {@code player} can reach it, else null. */
	static @Nullable AncientAltarBlockEntity reach(ServerPlayerEntity player, BlockPos pos) {
		double reach = FrostboundConfig.get().altar.reach;
		if (player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) > reach * reach) {
			return null;
		}
		return player.getWorld().getBlockEntity(pos) instanceof AncientAltarBlockEntity altar ? altar : null;
	}

	/**
	 * A sneak-use of the altar at {@code pos}: lays down what's in {@code player}'s main hand if the next level takes it
	 * (as much as it still wants; the rest stays in hand); otherwise, aiming at the icon of {@code aimed}, takes back
	 * all of it they laid there.
	 */
	public static Use use(ServerPlayerEntity player, BlockPos pos, @Nullable Item aimed) {
		AncientAltarBlockEntity altar = reach(player, pos);
		if (altar == null) {
			return Use.OUT_OF_REACH;
		}
		ServerWorld world = (ServerWorld) player.getWorld();
		ItemStack hand = player.getMainHandStack();
		List<Proficiency.Requirement> wanted = Proficiency.requirements(Proficiency.level(player));
		if (!hand.isEmpty()) {
			Proficiency.Requirement req = wanted.stream().filter(r -> r.item() == hand.getItem()).findFirst().orElse(null);
			if (req != null) {
				int still = req.count() - altar.offered(player.getUuid(), req.item());
				if (still <= 0 && aimed == null) {
					player.sendMessage(Text.translatable("frostbound.altar.enough", hand.getName()).formatted(Formatting.GRAY), true);
					return Use.ENOUGH;
				}
				if (still > 0) {
					int take = Math.min(still, hand.getCount());
					altar.add(player.getUuid(), req.item(), take);
					if (!player.isCreative()) {
						hand.decrement(take);
					}
					int index = wanted.indexOf(req);
					Vec3d icon = AltarIcons.position(pos, facing(world, pos), index, wanted.size());
					world.playSound(null, icon.x, icon.y, icon.z, SoundEvents.BLOCK_DECORATED_POT_INSERT, SoundCategory.BLOCKS, 1.0f, 0.8f);
					world.spawnParticles(ParticleTypes.GLOW, icon.x, icon.y, icon.z, 6, 0.12, 0.12, 0.12, 0.02);
					return Use.OFFERED;
				}
			} else if (aimed == null) {
				player.sendMessage(Text.translatable("frostbound.altar.not_wanted").formatted(Formatting.GRAY), true);
				return Use.NOT_WANTED;
			}
		}
		if (aimed != null && altar.offered(player.getUuid(), aimed) > 0) {
			int count = altar.takeBack(player.getUuid(), aimed);
			give(player, aimed, count);
			world.playSound(null, pos.getX() + 0.5, pos.getY() + 1.8, pos.getZ() + 0.5, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 0.9f);
			return Use.TOOK_BACK;
		}
		return Use.NOTHING;
	}

	/** Makes {@code player}'s offering at the altar at {@code pos} if it's all there: it's used up and their level rises. */
	public static boolean offer(ServerPlayerEntity player, BlockPos pos) {
		AncientAltarBlockEntity altar = reach(player, pos);
		int level = Proficiency.level(player);
		List<Proficiency.Requirement> wanted = Proficiency.requirements(level);
		if (altar == null || wanted.isEmpty() || !complete(altar, player, wanted)) {
			return false;
		}
		// Anything laid beyond what was wanted (the config changed) goes back.
		Map<Item, Integer> laid = altar.offered(player.getUuid());
		for (Proficiency.Requirement req : wanted) {
			laid.merge(req.item(), -req.count(), Integer::sum);
		}
		altar.consume(player.getUuid());
		laid.forEach((item, count) -> give(player, item, count));
		Proficiency.set(player, level + 1);

		ServerWorld world = (ServerWorld) player.getWorld();
		Vec3d top = new Vec3d(pos.getX() + 0.5, pos.getY() + AltarIcons.TOP + 0.2, pos.getZ() + 0.5);
		world.playSound(null, top.x, top.y, top.z, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 1.0f, 1.2f);
		world.playSound(null, top.x, top.y, top.z, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1.2f, 0.7f);
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 0.8f);
		world.spawnParticles(ParticleTypes.GLOW, top.x, top.y + 0.3, top.z, 40, 0.3, 0.4, 0.3, 0.15);
		world.spawnParticles(ParticleTypes.END_ROD, top.x, top.y + 0.3, top.z, 20, 0.1, 0.1, 0.1, 0.12);
		BlockStateParticleEffect leaves = new BlockStateParticleEffect(ParticleTypes.BLOCK, LivingTrees.LIVING_LEAVES.getDefaultState());
		world.spawnParticles(leaves, top.x, top.y, top.z, 30, 0.5, 0.3, 0.5, 0.1);
		player.sendMessage(Text.translatable("frostbound.altar.level_up", level + 1).formatted(Formatting.DARK_AQUA), true);
		return true;
	}

	/** Whether {@code player} has laid everything {@code wanted} on {@code altar}. */
	public static boolean complete(AncientAltarBlockEntity altar, net.minecraft.entity.player.PlayerEntity player, List<Proficiency.Requirement> wanted) {
		return !wanted.isEmpty() && wanted.stream().allMatch(r -> altar.offered(player.getUuid(), r.item()) >= r.count());
	}

	static Direction facing(ServerWorld world, BlockPos pos) {
		BlockState state = world.getBlockState(pos);
		return state.contains(AncientAltarBlock.FACING) ? state.get(AncientAltarBlock.FACING) : Direction.NORTH;
	}

	/** {@code count} of {@code item} into {@code player}'s inventory, in full stacks, dropping what doesn't fit. */
	static void give(ServerPlayerEntity player, Item item, int count) {
		int max = new ItemStack(item).getMaxCount();
		while (count > 0) {
			int n = Math.min(max, count);
			player.getInventory().offerOrDrop(new ItemStack(item, n));
			count -= n;
		}
	}
}
