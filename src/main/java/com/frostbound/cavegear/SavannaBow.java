package com.frostbound.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.compat.BodyTemperature;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.mixin.cavegear.PersistentProjectileEntityAccessor;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Unit;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The Savanna Bow: a little more damage than a normal bow (2.5 an arrow, not 2), and the rest depends on your temperature ({@link BodyTemperature}) when you
 * let go:
 *
 * <ul>
 *   <li><b>Freezing:</b> 3 arrows at once, slower draw, and the arrows freeze ({@link IceBound}).</li>
 *   <li><b>Cold:</b> 2 arrows at once, a little slower draw, and the arrows slow (Slowness II).</li>
 *   <li><b>Neutral:</b> arrows pierce 1 enemy.</li>
 *   <li><b>Hot:</b> faster draw; hits burn for 2 ticks.</li>
 *   <li><b>Burning:</b> faster still; hits burn for 4 ticks.</li>
 * </ul>
 * One arrow is used a shot; the extra ones can't be picked up (like Multishot). The arrows remember what they do.
 */
public final class SavannaBow {
	public static final TagKey<Item> ITEMS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("savanna_bow"));

	/** What an arrow from the bow does when it hits: the shooter's temperature when it was shot. */
	public static final AttachmentType<String> ARROW_MOOD = AttachmentRegistry.<String>builder()
			.persistent(Codec.STRING)
			.buildAndRegister(Frostbound.id("savanna_arrow"));

	public static final Item SAVANNA_BOW = Registry.register(Registries.ITEM, Frostbound.id("savanna_bow"),
			new Bow(new Item.Settings().maxDamage(384)));

	/** The temperature the tooltip and the draw animation go by. The client sets this to its own player's. */
	public static Supplier<BodyTemperature.Level> clientTemperature = () -> BodyTemperature.Level.NEUTRAL;

	/**
	 * Savanna Winds: "Changes with your temperature." / "Right now: <b>Freezing</b>" (bold, in the level's colour) / what
	 * the bow does at that temperature, one line each.
	 */
	public static final Passive PASSIVE = Passives.register(new Passive("savanna_winds", Formatting.GOLD,
			stack -> stack.isIn(ITEMS), stack -> {
				BodyTemperature.Level now = clientTemperature.get();
				return new Object[] {now.displayName(), effectText(now)};
			}));

	private SavannaBow() {}

	static FrostboundConfig.SavannaBowOptions options() {
		return FrostboundConfig.get().caveGear.savannaBow;
	}

	/** Draw speed at {@code level} (1 = a normal bow). */
	public static double drawSpeed(BodyTemperature.Level level) {
		FrostboundConfig.SavannaBowOptions c = options();
		return switch (level) {
			case FREEZING -> c.freezingDraw;
			case COLD -> c.coldDraw;
			case NEUTRAL -> c.neutralDraw;
			case HOT -> c.hotDraw;
			case BURNING -> c.burningDraw;
		};
	}

	/** Arrows a shot fires at {@code level}. */
	public static int arrows(BodyTemperature.Level level) {
		FrostboundConfig.SavannaBowOptions c = options();
		return Math.max(1, switch (level) {
			case FREEZING -> c.freezingArrows;
			case COLD -> c.coldArrows;
			default -> 1;
		});
	}

	/** How far drawn the bow is after {@code useTicks} at {@code level}: vanilla's curve, sped up or slowed down. */
	public static float pullProgress(int useTicks, BodyTemperature.Level level) {
		float f = (float) (useTicks * drawSpeed(level)) / 20.0f;
		f = (f * f + f * 2.0f) / 3.0f;
		return Math.min(1.0f, f);
	}

	/** What the bow does at {@code level}, for the tooltip's line under "Right now": "Fires 3 arrows that freeze." and so on. */
	public static Text effectText(BodyTemperature.Level level) {
		FrostboundConfig.SavannaBowOptions c = options();
		return switch (level) {
			case FREEZING -> Text.translatable("passive.frostbound.savanna_winds.freezing", c.freezingArrows);
			case COLD -> Text.translatable("passive.frostbound.savanna_winds.cold", c.coldArrows);
			case NEUTRAL -> Text.translatable("passive.frostbound.savanna_winds.neutral", c.neutralPierce);
			case HOT -> Text.translatable("passive.frostbound.savanna_winds.hot", c.hotBurnTicks);
			case BURNING -> Text.translatable("passive.frostbound.savanna_winds.burning", c.burningBurnTicks);
		};
	}

	/** Seconds to draw the bow all the way at {@code level} (a normal bow: 1). */
	public static double drawSeconds(BodyTemperature.Level level) {
		return 1.0 / drawSpeed(level);
	}

	/**
	 * Damage of a fully drawn arrow, {min, max}: vanilla's sum at full speed (3), rounded up, and a full draw is always
	 * critical, which adds up to half again plus one. Enchantments aren't counted (vanilla's stat lines leave Sharpness out
	 * too).
	 */
	public static int[] fullDrawDamage() {
		int min = (int) Math.ceil(3.0 * options().arrowDamage);
		return new int[] {min, min + min / 2 + 1};
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (!blocked && source.getSource() instanceof PersistentProjectileEntity arrow && arrow.hasAttached(ARROW_MOOD)) {
				onHit(entity, arrow, BodyTemperature.Level.valueOf(arrow.getAttached(ARROW_MOOD)));
			}
		});
	}

	/** An arrow shot at {@code level} hit {@code target}. */
	public static void onHit(LivingEntity target, PersistentProjectileEntity arrow, BodyTemperature.Level level) {
		FrostboundConfig.SavannaBowOptions c = options();
		switch (level) {
			case FREEZING -> {
				if (IceBound.canFreeze(target)) {
					IceBound.freezeHit(target, arrow.getOwner());
				}
			}
			case COLD -> target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, c.slownessSeconds * 20,
					Math.max(0, c.slownessLevel - 1)), arrow.getOwner());
			case HOT -> target.setOnFireFor(c.hotBurnTicks);
			case BURNING -> target.setOnFireFor(c.burningBurnTicks);
			default -> {
			}
		}
	}

	public static class Bow extends BowItem {
		public Bow(Settings settings) {
			super(settings);
		}

		/** A bow's shot, with the draw time and arrow count of the shooter's temperature. */
		@Override
		public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
			if (!(user instanceof PlayerEntity player)) {
				return;
			}
			ItemStack projectile = player.getProjectileType(stack);
			if (projectile.isEmpty()) {
				return;
			}
			BodyTemperature.Level level = BodyTemperature.of(player);
			float pull = pullProgress(getMaxUseTime(stack, user) - remainingUseTicks, level);
			if (pull < 0.1f) {
				return;
			}
			List<ItemStack> arrows = new ArrayList<>(load(stack, projectile, player));
			if (!arrows.isEmpty()) {
				ItemStack template = arrows.get(0);
				for (int i = 1; i < arrows(level); i++) {
					ItemStack extra = template.copyWithCount(1);
					extra.set(DataComponentTypes.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
					arrows.add(extra);
				}
			}
			if (world instanceof ServerWorld serverWorld && !arrows.isEmpty()) {
				shootAll(serverWorld, player, player.getActiveHand(), stack, arrows, pull * 3.0f, 1.0f, pull == 1.0f, null);
			}
			world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS,
					1.0f, 1.0f / (world.getRandom().nextFloat() * 0.4f + 1.2f) + pull * 0.5f);
			player.incrementStat(Stats.USED.getOrCreateStat(this));
		}

		/** Arrows fan out: the first straight, then one to each side, {@code spreadDegrees} apart. */
		@Override
		protected void shoot(LivingEntity shooter, ProjectileEntity projectile, int index, float speed, float divergence, float yaw,
				@Nullable LivingEntity target) {
			float spread = (float) options().spreadDegrees;
			float offset = index == 0 ? 0.0f : ((index + 1) / 2) * spread * (index % 2 == 1 ? 1 : -1);
			projectile.setVelocity(shooter, shooter.getPitch(), shooter.getYaw() + offset, 0.0f, speed, divergence);
		}

		/** Each arrow remembers the shooter's temperature; Neutral ones pierce. */
		@Override
		protected ProjectileEntity createArrowEntity(World world, LivingEntity shooter, ItemStack weaponStack, ItemStack projectileStack,
				boolean critical) {
			ProjectileEntity projectile = super.createArrowEntity(world, shooter, weaponStack, projectileStack, critical);
			if (shooter instanceof PlayerEntity player && projectile instanceof PersistentProjectileEntity arrow) {
				BodyTemperature.Level level = BodyTemperature.of(player);
				arrow.setDamage(options().arrowDamage);
				arrow.setAttached(ARROW_MOOD, level.name());
				if (level == BodyTemperature.Level.NEUTRAL) {
					((PersistentProjectileEntityAccessor) arrow).frostbound$setPierceLevel(
							(byte) Math.min(127, arrow.getPierceLevel() + options().neutralPierce));
				}
			}
			return projectile;
		}
	}

	/** "freezing", for model and lang names. */
	public static String id(BodyTemperature.Level level) {
		return level.name().toLowerCase(Locale.ROOT);
	}
}
