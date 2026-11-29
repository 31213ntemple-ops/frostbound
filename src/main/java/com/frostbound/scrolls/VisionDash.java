package com.frostbound.scrolls;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import com.mojang.serialization.Codec;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ability scrolls go in their own Trinkets slot ("Ability Scroll", data/trinkets/slots/ability/scroll.json). The first is
 * the Vision Dash: <b>sneak + jump in mid-air</b> to dash {@code distance} (4) blocks the way you're looking (less if
 * something's in the way), invulnerable for a moment ({@code invulnerableTicks}), leaving a {@link VisionEntity} where
 * you were that draws mobs off you. Recharges in {@code cooldownSeconds} (6), shown next to the hotbar. One vision at
 * a time: a new dash takes the old one away.
 *
 * The client asks ({@link DashPayload}) when it sees the keys; the server checks the scroll, the air and the recharge.
 */
public final class VisionDash {
	/** Items that go in the ability scroll slot. */
	public static final TagKey<Item> ABILITY_SCROLLS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("ability_scrolls"));
	/** Items that do a Vision Dash. */
	public static final TagKey<Item> ITEMS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("vision_dash"));

	public static final Item SCROLL = Registry.register(Registries.ITEM, Frostbound.id("vision_dash_scroll"),
			new TrinketItem(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));

	public static final EntityType<VisionEntity> VISION = Registry.register(Registries.ENTITY_TYPE, Frostbound.id("vision"),
			EntityType.Builder.create(VisionEntity::new, SpawnGroup.MISC)
					.dimensions(0.6f, 1.8f)
					.eyeHeight(1.62f)
					.disableSummon()
					.maxTrackingRange(10)
					.build("vision"));

	/** World time (ticks) the scroll is ready again. */
	public static final AttachmentType<Long> READY_AT = AttachmentRegistry.<Long>builder()
			.persistent(Codec.LONG)
			.copyOnDeath()
			.initializer(() -> 0L)
			.buildAndRegister(Frostbound.id("vision_dash_ready_at"));
	/** World time until which the dash keeps the player from harm (not saved). */
	public static final AttachmentType<Long> INVULNERABLE_UNTIL = AttachmentRegistry.createDefaulted(Frostbound.id("vision_dash_invulnerable"), () -> 0L);

	public static final Passive PASSIVE = Passives.register(new Passive("vision_dash", Formatting.LIGHT_PURPLE, ITEMS, () -> {
		FrostboundConfig.VisionDashOptions c = FrostboundConfig.get().visionDash;
		return new Object[] {Passive.number(c.distance), Passive.number(c.cooldownSeconds)};
	}));

	/** Each player's current vision. */
	private static final Map<UUID, UUID> VISIONS = new HashMap<>();

	/** Client → server: sneak + jump was pressed in mid-air. */
	public record DashPayload() implements CustomPayload {
		public static final CustomPayload.Id<DashPayload> ID = new CustomPayload.Id<>(Frostbound.id("vision_dash"));
		public static final PacketCodec<RegistryByteBuf, DashPayload> CODEC = PacketCodec.unit(new DashPayload());

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	private VisionDash() {}

	public static void init() {
		FabricDefaultAttributeRegistry.register(VISION, VisionEntity.createVisionAttributes());
		PayloadTypeRegistry.playC2S().register(DashPayload.ID, DashPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(DashPayload.ID, (payload, context) -> dash(context.player()));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof PlayerEntity player) || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) || !isInvulnerable(player));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> VISIONS.clear());
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> entries.addAfter(Items.TOTEM_OF_UNDYING, SCROLL));
	}

	/** Whether {@code player} has a Vision Dash scroll in a trinket slot. */
	public static boolean isWorn(PlayerEntity player) {
		return TrinketsApi.getTrinketComponent(player).map(trinkets -> trinkets.isEquipped(stack -> stack.isIn(ITEMS))).orElse(false);
	}

	/** Ticks until the scroll is ready (0 = ready). */
	public static long cooldownLeft(PlayerEntity player) {
		long left = player.getAttachedOrElse(READY_AT, 0L) - player.getWorld().getTime();
		long max = Math.round(FrostboundConfig.get().visionDash.cooldownSeconds * 20);
		return left > max ? 0 : Math.max(0, left);
	}

	public static boolean isInvulnerable(PlayerEntity player) {
		return player.getAttachedOrElse(INVULNERABLE_UNTIL, 0L) > player.getWorld().getTime();
	}

	/** Whether {@code player} could dash now as far as the air goes (not on the ground, flying, gliding, swimming or riding). */
	public static boolean canDashFrom(PlayerEntity player) {
		return !player.isOnGround() && !player.hasVehicle() && !player.isFallFlying() && !player.getAbilities().flying
				&& !player.isTouchingWater() && !player.isClimbing() && !player.isSpectator();
	}

	/** {@code player}'s vision, or null. */
	public static VisionEntity visionOf(ServerWorld world, PlayerEntity player) {
		UUID id = VISIONS.get(player.getUuid());
		return id != null && world.getEntity(id) instanceof VisionEntity vision && vision.isAlive() ? vision : null;
	}

	/** The keys were pressed: dashes if it can. Returns the vision left behind, or null if nothing happened. */
	public static VisionEntity dash(ServerPlayerEntity player) {
		if (!(player.getWorld() instanceof ServerWorld world) || !player.isAlive() || !isWorn(player) || !canDashFrom(player)) {
			return null;
		}
		long left = cooldownLeft(player);
		if (left > 0) {
			player.sendMessage(Text.translatable("frostbound.vision_dash.recharging", (left + 19) / 20).formatted(Formatting.GRAY), true);
			return null;
		}
		FrostboundConfig.VisionDashOptions c = FrostboundConfig.get().visionDash;
		Vec3d start = player.getPos();
		Vec3d look = player.getRotationVector();
		Vec3d move = Entity.adjustMovementForCollisions(player, look.multiply(c.distance), player.getBoundingBox(), world, List.of());
		Vec3d end = start.add(move);

		VisionEntity old = visionOf(world, player);
		if (old != null) {
			old.vanish(world);
		}
		VisionEntity vision = VISION.create(world);
		if (vision != null) {
			vision.refreshPositionAndAngles(start.x, start.y, start.z, player.getYaw(), player.getPitch());
			vision.setOwner(player);
			world.spawnEntity(vision);
			VISIONS.put(player.getUuid(), vision.getUuid());
			vision.lure(world, c.lureRadius);
		}

		player.requestTeleport(end.x, end.y, end.z);
		player.setVelocity(look.multiply(0.25));
		player.velocityModified = true;
		player.fallDistance = 0.0f;
		long now = world.getTime();
		player.setAttached(INVULNERABLE_UNTIL, now + c.invulnerableTicks);
		int cooldown = (int) Math.round(c.cooldownSeconds * 20);
		player.setAttached(READY_AT, now + cooldown);
		player.getItemCooldownManager().set(SCROLL, cooldown);

		// A streak of the dash, from the vision to where you are.
		for (int i = 0; i <= 8; i++) {
			Vec3d p = start.add(move.multiply(i / 8.0));
			world.spawnParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y + 1.0, p.z, 3, 0.15, 0.4, 0.15, 0.0);
		}
		world.playSound(null, start.x, start.y, start.z, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, SoundCategory.PLAYERS, 1.0f, 1.2f);
		FrostboundEvents.trigger(player, FrostboundEvents.VISION_DASH);
		return vision;
	}
}
