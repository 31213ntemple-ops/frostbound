package com.frostbound.advancement;

import com.frostbound.Frostbound;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancement.criterion.AbstractCriterion;
import net.minecraft.predicate.entity.EntityPredicate;
import net.minecraft.predicate.entity.LootContextPredicate;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Optional;

/**
 * The advancement trigger {@code frostbound:event}: something Frostbound-specific happened to a player, named by
 * {@code "event"} (one of the constants here). The Frostbound advancement tab
 * ({@code data/frostbound/advancement/frostbound/}) uses it for what vanilla's triggers can't see.
 *
 * <pre>{"trigger": "frostbound:event", "conditions": {"event": "vision_dash"}}</pre>
 */
public final class FrostboundEvents extends AbstractCriterion<FrostboundEvents.Conditions> {
	/** The Fireglade set bonus came on. */
	public static final String FIREGLADE = "fireglade";
	/** A Fungi Milestone tool reached its last milestone. */
	public static final String FUNGI_MILESTONE = "fungi_milestone";
	/** A Nether Blade was fuelled (a lava source or a bucket). */
	public static final String FUEL_NETHER_BLADE = "fuel_nether_blade";
	/** A mob encased in ice was broken out. */
	public static final String SHATTER = "shatter";
	public static final String WARBAND = "warband";
	/** A Vision Dash. */
	public static final String VISION_DASH = "vision_dash";
	/** An alchemy station was set up. */
	public static final String ALCHEMY_STATION = "alchemy_station";
	/** A concentrate came out of a Distillation Machine. */
	public static final String DISTILL = "distill";
	/** A blended potion came out of a Mixing Cauldron, and one of five potions. */
	public static final String BLEND = "blend";
	public static final String BLEND_FIVE = "blend_five";
	/** Mining a living tree's wood woke something. */
	public static final String AWAKEN = "awaken";
	/** An offering at the Altar of the Ancients raised the player's proficiency. */
	public static final String PROFICIENCY = "proficiency";
	/** A rite was raised at the altar. */
	public static final String RITE = "rite";

	public static final FrostboundEvents CRITERION = Registry.register(Registries.CRITERION, Frostbound.id("event"), new FrostboundEvents());

	private FrostboundEvents() {}

	public static void init() {
		// Loading the class registers the criterion.
	}

	public static void trigger(ServerPlayerEntity player, String event) {
		CRITERION.trigger(player, conditions -> conditions.event().equals(event));
	}

	@Override
	public Codec<Conditions> getConditionsCodec() {
		return Conditions.CODEC;
	}

	public record Conditions(Optional<LootContextPredicate> player, String event) implements AbstractCriterion.Conditions {
		public static final Codec<Conditions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				EntityPredicate.LOOT_CONTEXT_PREDICATE_CODEC.optionalFieldOf("player").forGetter(Conditions::player),
				Codec.STRING.fieldOf("event").forGetter(Conditions::event)
		).apply(instance, Conditions::new));
	}
}
