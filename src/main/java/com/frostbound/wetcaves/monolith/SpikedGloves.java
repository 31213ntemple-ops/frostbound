package com.frostbound.wetcaves.monolith;

import com.frostbound.Frostbound;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import com.frostbound.wetcaves.WetCaves;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;

/**
 * Spiked Gloves: made from a Piglin Commander's shoulder plate, worn in the hand/glove slot (Trinkets). +4 armour,
 * and anything that strikes you from behind ({@link #fromBehind}) takes Thorns damage back ({@code glovesThornsMin}
 * to {@code glovesThornsMax}): the spikes are on the backs of the hands and the plate rides your shoulders.
 */
public final class SpikedGloves {
	public static final TagKey<Item> TAG = TagKey.of(RegistryKeys.ITEM, Frostbound.id("spiked_guard"));
	public static final Passive PASSIVE = Passives.register(new Passive("spiked_guard", Formatting.GOLD, TAG,
			() -> new Object[] {Passive.number(WetCaves.options().glovesArmor)}));
	private static final Identifier ARMOR_ID = Frostbound.id("spiked_gloves_armor");

	private SpikedGloves() {}

	public static class GlovesItem extends TrinketItem {
		public GlovesItem() {
			super(new Item.Settings().maxCount(1).rarity(Rarity.RARE));
		}

		@Override
		public Multimap<RegistryEntry<EntityAttribute>, EntityAttributeModifier> getModifiers(ItemStack stack, SlotReference slot, LivingEntity entity,
				Identifier slotIdentifier) {
			Multimap<RegistryEntry<EntityAttribute>, EntityAttributeModifier> modifiers = HashMultimap.create();
			modifiers.put(EntityAttributes.GENERIC_ARMOR, new EntityAttributeModifier(ARMOR_ID, WetCaves.options().glovesArmor,
					EntityAttributeModifier.Operation.ADD_VALUE));
			return modifiers;
		}
	}

	public static boolean wearing(LivingEntity entity) {
		return TrinketsApi.getTrinketComponent(entity).map(c -> c.isEquipped(WetCaves.SPIKED_GLOVES)).orElse(false);
	}

	/** Whether {@code attacker} is in the half behind {@code victim} (by where its body faces). */
	public static boolean fromBehind(LivingEntity victim, Entity attacker) {
		Vec3d facing = Vec3d.fromPolar(0, victim.bodyYaw);
		Vec3d to = attacker.getPos().subtract(victim.getPos()).multiply(1, 0, 1);
		return to.lengthSquared() > 1.0e-6 && facing.dotProduct(to.normalize()) < 0.0;
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, baseDamage, damageTaken, blocked) -> {
			if (victim instanceof PlayerEntity player && !blocked) {
				strikeBack(player, source);
			}
		});
	}

	/** Thorns on whatever hit {@code player} from behind (melee only: the striker itself, not its arrow). */
	static void strikeBack(PlayerEntity player, DamageSource source) {
		Entity attacker = source.getAttacker();
		if (!(attacker instanceof LivingEntity living) || source.getSource() != attacker || attacker == player
				|| !(player.getWorld() instanceof ServerWorld world) || !wearing(player) || !fromBehind(player, attacker)) {
			return;
		}
		int min = WetCaves.options().glovesThornsMin, max = Math.max(min, WetCaves.options().glovesThornsMax);
		float damage = min + player.getRandom().nextInt(max - min + 1);
		living.damage(world.getDamageSources().thorns(player), damage);
		world.spawnParticles(ParticleTypes.CRIT, living.getX(), living.getBodyY(0.6), living.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANT_THORNS_HIT, player.getSoundCategory(), 1.0f, 1.0f);
	}
}
