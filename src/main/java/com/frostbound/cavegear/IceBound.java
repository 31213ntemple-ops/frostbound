package com.frostbound.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Freezing, in two steps (the Savanna Bow's arrows while you're Freezing):
 *
 * <ol>
 *   <li>The first hit roots the mob in ice up to its middle: it can't move or act for {@code rootTicks}.</li>
 *   <li>A second hit while it's rooted, or within {@code chillTicks} of the first, encases it in a block of ice for
 *   {@code encaseTicks}: it can't move or act, and the next hit on it does {@code shatterMultiplier} (150%) damage
 *   and breaks it out.</li>
 * </ol>
 * Both are the Ice Bound effect ({@link #EFFECT}, level I rooted, II encased), which stops movement through attributes
 * and the mob's AI (mixin.cavegear.MobEntityIceBoundMixin). The ice is a block display following the mob, kept here.
 */
public final class IceBound {
	/** Ice Bound: rooted (level I) or encased (level II). No moving, no jumping, no being knocked about. */
	public static final RegistryEntry<StatusEffect> EFFECT = Registry.registerReference(Registries.STATUS_EFFECT, Frostbound.id("ice_bound"),
			new CaveGear.CaveEffect(StatusEffectCategory.HARMFUL, 0x9FD8F5)
					.addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, Frostbound.id("effect.ice_bound_speed"),
							-1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(EntityAttributes.GENERIC_FLYING_SPEED, Frostbound.id("effect.ice_bound_flying_speed"),
							-1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(EntityAttributes.GENERIC_JUMP_STRENGTH, Frostbound.id("effect.ice_bound_jump"),
							-1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, Frostbound.id("effect.ice_bound_knockback"),
							1.0, EntityAttributeModifier.Operation.ADD_VALUE));

	/** World time until which a second hit encases (from the first hit). Not saved: a reload thaws it. */
	public static final AttachmentType<Long> CHILLED_UNTIL = AttachmentRegistry.createDefaulted(Frostbound.id("chilled_until"), () -> 0L);
	/** World time the freezing last changed (so one volley, or the hit that shatters, only moves it one step). */
	public static final AttachmentType<Long> LAST_CHANGE = AttachmentRegistry.createDefaulted(Frostbound.id("ice_last_change"), () -> -100L);
	/** Ticks between two steps of freezing. */
	private static final int STEP_TICKS = 5;
	/** Tag on the ice displays, so ones left over from a save are thrown away when they load. */
	public static final String DISPLAY_TAG = "frostbound.ice";

	/** Each world's frozen mobs and the ice display round each. */
	private static final Map<ServerWorld, Map<UUID, UUID>> DISPLAYS = new HashMap<>();

	private IceBound() {}

	static FrostboundConfig.IceBoundOptions options() {
		return FrostboundConfig.get().caveGear.iceBound;
	}

	static void init() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> DISPLAYS.clear());
		// Ice displays saved with a chunk aren't frozen to anything any more.
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof DisplayEntity.BlockDisplayEntity && entity.getCommandTags().contains(DISPLAY_TAG)
					&& !DISPLAYS.getOrDefault(world, Map.of()).containsValue(entity.getUuid())) {
				entity.discard();
			}
		});
	}

	/** 0 = rooted, 1 = encased, -1 = not frozen. */
	public static int stage(LivingEntity entity) {
		StatusEffectInstance instance = entity.getStatusEffect(EFFECT);
		return instance == null ? -1 : Math.min(1, instance.getAmplifier());
	}

	public static boolean isBound(LivingEntity entity) {
		return entity.hasStatusEffect(EFFECT);
	}

	public static boolean isEncased(LivingEntity entity) {
		return stage(entity) >= 1;
	}

	/**
	 * A freezing hit landed on {@code target}: roots it, or encases it if it's rooted or still chilled from the
	 * first hit. An encased target isn't touched (the hit broke it out, {@link #shatter}). Returns the new stage, or -1.
	 */
	public static int freezeHit(LivingEntity target, Entity attacker) {
		if (!(target.getWorld() instanceof ServerWorld world) || !target.isAlive()) {
			return -1;
		}
		long now = world.getTime();
		if (now - target.getAttachedOrElse(LAST_CHANGE, -100L) < STEP_TICKS || isEncased(target)) {
			return -1;
		}
		FrostboundConfig.IceBoundOptions c = options();
		boolean chilled = isBound(target) || target.getAttachedOrElse(CHILLED_UNTIL, 0L) > now;
		target.setAttached(LAST_CHANGE, now);
		if (chilled) {
			target.removeStatusEffect(EFFECT);
			target.addStatusEffect(new StatusEffectInstance(EFFECT, c.encaseTicks, 1), attacker);
			target.setAttached(CHILLED_UNTIL, 0L);
			showIce(world, target, true);
			world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_GLASS_PLACE, SoundCategory.HOSTILE, 1.0f, 0.7f);
			return 1;
		}
		target.addStatusEffect(new StatusEffectInstance(EFFECT, c.rootTicks, 0), attacker);
		target.setAttached(CHILLED_UNTIL, now + c.chillTicks);
		showIce(world, target, false);
		world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_POWDER_SNOW_PLACE, SoundCategory.HOSTILE, 1.0f, 0.8f);
		return 0;
	}

	/**
	 * {@code target} is about to take a hit from {@code source}: if it's encased (and not mid-hurt), the ice breaks
	 * and the hit does {@code shatterMultiplier}. Returns the multiplier (1 if nothing happens).
	 */
	public static float shatter(LivingEntity target, DamageSource source) {
		if (!(target.getWorld() instanceof ServerWorld world) || source.getAttacker() == null || !isEncased(target)
				|| target.timeUntilRegen > 10) {
			return 1.0f;
		}
		long now = world.getTime();
		if (now - target.getAttachedOrElse(LAST_CHANGE, -100L) < STEP_TICKS) {
			return 1.0f;
		}
		target.setAttached(LAST_CHANGE, now);
		target.removeStatusEffect(EFFECT);
		removeIce(world, target);
		world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.ICE.getDefaultState()),
				target.getX(), target.getBodyY(0.5), target.getZ(), 40, target.getWidth() / 2, target.getHeight() / 3, target.getWidth() / 2, 0.2);
		world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.HOSTILE, 1.2f, 0.9f);
		if (source.getAttacker() instanceof ServerPlayerEntity player) {
			FrostboundEvents.trigger(player, FrostboundEvents.SHATTER);
		}
		return (float) options().shatterMultiplier;
	}

	// ---- The ice round a frozen mob ----

	private static void showIce(ServerWorld world, LivingEntity target, boolean encased) {
		removeIce(world, target);
		float width = target.getWidth() + (encased ? 0.3f : 0.25f);
		float height = encased ? target.getHeight() + 0.2f : target.getHeight() * 0.45f;
		NbtCompound nbt = new NbtCompound();
		nbt.putString("id", Registries.ENTITY_TYPE.getId(EntityType.BLOCK_DISPLAY).toString());
		NbtCompound state = new NbtCompound();
		state.putString("Name", Registries.BLOCK.getId(Blocks.ICE).toString());
		nbt.put("block_state", state);
		NbtCompound transformation = new NbtCompound();
		transformation.put("translation", floats(-width / 2, -0.05f, -width / 2));
		transformation.put("scale", floats(width, height, width));
		transformation.put("left_rotation", floats(0, 0, 0, 1));
		transformation.put("right_rotation", floats(0, 0, 0, 1));
		nbt.put("transformation", transformation);
		nbt.putInt("teleport_duration", 1);
		NbtList tags = new NbtList();
		tags.add(NbtString.of(DISPLAY_TAG));
		nbt.put("Tags", tags);
		Entity display = EntityType.loadEntityWithPassengers(nbt, world, entity -> {
			entity.refreshPositionAndAngles(target.getX(), target.getY(), target.getZ(), 0.0f, 0.0f);
			return entity;
		});
		if (display == null) {
			return;
		}
		// Known before it's spawned, so the load event (which throws away left-over ice) keeps it.
		Map<UUID, UUID> displays = DISPLAYS.computeIfAbsent(world, w -> new HashMap<>());
		displays.put(target.getUuid(), display.getUuid());
		if (!world.spawnEntity(display)) {
			displays.remove(target.getUuid());
		}
	}

	private static NbtList floats(float... values) {
		NbtList list = new NbtList();
		for (float value : values) {
			list.add(NbtFloat.of(value));
		}
		return list;
	}

	private static void removeIce(ServerWorld world, LivingEntity target) {
		Map<UUID, UUID> displays = DISPLAYS.get(world);
		UUID id = displays == null ? null : displays.remove(target.getUuid());
		Entity display = id == null ? null : world.getEntity(id);
		if (display != null) {
			display.discard();
		}
	}

	/** The ice display round {@code target}, or null. For tests. */
	public static Entity iceOf(ServerWorld world, LivingEntity target) {
		Map<UUID, UUID> displays = DISPLAYS.get(world);
		UUID id = displays == null ? null : displays.get(target.getUuid());
		return id == null ? null : world.getEntity(id);
	}

	/** Moves each ice display with its mob, and thaws the ones whose mob is free (or gone). */
	static void tick(ServerWorld world) {
		Map<UUID, UUID> displays = DISPLAYS.get(world);
		if (displays == null || displays.isEmpty()) {
			return;
		}
		for (Iterator<Map.Entry<UUID, UUID>> it = displays.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<UUID, UUID> entry = it.next();
			Entity mob = world.getEntity(entry.getKey());
			Entity display = world.getEntity(entry.getValue());
			if (!(mob instanceof LivingEntity living) || !living.isAlive() || !isBound(living) || display == null) {
				if (display != null) {
					display.discard();
				}
				it.remove();
			} else if (display.squaredDistanceTo(mob) > 1.0e-4) {
				display.refreshPositionAndAngles(mob.getX(), mob.getY(), mob.getZ(), 0.0f, 0.0f);
			}
		}
	}

	/** Whether {@code entity} can be frozen at all (not a spectator or creative player). */
	public static boolean canFreeze(LivingEntity entity) {
		return !(entity instanceof PlayerEntity player) || !player.getAbilities().invulnerable;
	}
}
