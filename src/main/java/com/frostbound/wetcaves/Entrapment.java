package com.frostbound.wetcaves;

import com.frostbound.Frostbound;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Entrapment: vines bind you. You're slowed ({@code entrapmentSlowness}), and moving strains against them: every
 * {@code entrapmentStrainPerHurt} blocks you move (walking, jumping, being knocked about) they bite for
 * {@code entrapmentDamage} (more a level), through armour. Standing still costs nothing. The vines creep in round the
 * edge of your screen as the strain builds, like freezing in powder snow ({@code client/wetcaves/EntrapmentOverlay}).
 * Given by Forestlings' seed pods, the Archaic Cryptid's arrows, and weapons with Entrapping.
 */
public final class Entrapment {
	public static final RegistryKey<DamageType> DAMAGE = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Frostbound.id("entrapment"));
	public static final RegistryEntry<StatusEffect> EFFECT = Registry.registerReference(Registries.STATUS_EFFECT, Frostbound.id("entrapment"),
			new Effect());

	/** How far each entrapped mob has strained since the vines last bit, and where it was last tick (server). */
	private static final Map<LivingEntity, double[]> STRAIN = new WeakHashMap<>();

	private Entrapment() {}

	static void init() {}

	/** Entraps {@code target} for {@code ticks} at {@code amplifier} (0 = level I); a longer one already on it stays. */
	public static void apply(LivingEntity target, int ticks, int amplifier) {
		StatusEffectInstance current = target.getStatusEffect(EFFECT);
		if (current == null || current.getDuration() < ticks || current.getAmplifier() < amplifier) {
			target.addStatusEffect(new StatusEffectInstance(EFFECT, ticks, amplifier, false, true, true));
		}
		if (target.getWorld() instanceof ServerWorld world) {
			world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.VINE.getDefaultState()),
					target.getX(), target.getBodyY(0.4), target.getZ(), 16, 0.3, 0.5, 0.3, 0.05);
			world.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BLOCK_VINE_PLACE, target.getSoundCategory(), 1.0f, 0.7f);
		}
	}

	public static boolean isEntrapped(LivingEntity entity) {
		return entity.hasStatusEffect(EFFECT);
	}

	/** How far (blocks) {@code entity} has strained since the vines last bit: 0 to {@code entrapmentStrainPerHurt}. */
	public static double strain(LivingEntity entity) {
		double[] s = STRAIN.get(entity);
		return s == null ? 0 : s[0];
	}

	/**
	 * How far a move of {@code moved} counts towards the strain: teleports and big knockbacks (over a block in a tick)
	 * count as one block, so being thrown about hurts but a teleport doesn't kill.
	 */
	public static double strainOf(Vec3d moved) {
		return Math.min(1.0, moved.length());
	}

	static void tick(LivingEntity entity, int amplifier) {
		if (!(entity.getWorld() instanceof ServerWorld world)) {
			return;
		}
		double[] s = STRAIN.computeIfAbsent(entity, e -> new double[] {0, e.getX(), e.getY(), e.getZ()});
		Vec3d moved = new Vec3d(entity.getX() - s[1], entity.getY() - s[2], entity.getZ() - s[3]);
		s[1] = entity.getX();
		s[2] = entity.getY();
		s[3] = entity.getZ();
		s[0] += strainOf(moved);
		double per = Math.max(0.25, WetCaves.options().entrapmentStrainPerHurt);
		if (s[0] >= per) {
			s[0] -= per;
			DamageSource source = world.getDamageSources().create(DAMAGE);
			entity.damage(source, WetCaves.options().entrapmentDamage * (amplifier + 1));
			world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.VINE.getDefaultState()),
					entity.getX(), entity.getBodyY(0.3), entity.getZ(), 10, 0.3, 0.3, 0.3, 0.05);
			world.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.BLOCK_CAVE_VINES_BREAK, entity.getSoundCategory(), 1.0f, 0.6f);
		}
	}

	static void clear(LivingEntity entity) {
		STRAIN.remove(entity);
	}

	static final class Effect extends StatusEffect {
		Effect() {
			super(StatusEffectCategory.HARMFUL, 0x4E7B2F);
			this.addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, Frostbound.id("effect.entrapment"),
					-WetCaves.options().entrapmentSlowness, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			this.addAttributeModifier(EntityAttributes.GENERIC_JUMP_STRENGTH, Frostbound.id("effect.entrapment_jump"),
					-0.25, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}

		@Override
		public boolean canApplyUpdateEffect(int duration, int amplifier) {
			return true;
		}

		@Override
		public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
			Entrapment.tick(entity, amplifier);
			if (entity.getStatusEffect(EFFECT) != null && entity.getStatusEffect(EFFECT).getDuration() <= 1) {
				Entrapment.clear(entity);
			}
			return true;
		}
	}
}
