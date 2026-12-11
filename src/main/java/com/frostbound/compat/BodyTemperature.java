package com.frostbound.compat;

import com.frostbound.drycaves.DryCaves;
import com.frostbound.environment.FrostboundClimate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * How hot or cold a player is, in Frostbound's words: Freezing, Cold, Neutral, Hot and Burning. These are
 * Tough As Nails' five levels (Icy, Cold, Neutral, Warm, Hot) under the names the cave gear uses, read
 * from TAN by reflection (its level is synced, so this works on the client too).
 *
 * Without TAN there's no body temperature, so this falls back to where the player stands: the Dry
 * Forested Caves are {@code dryCaves.temperature}, elsewhere the biome's °C (Frostbound's climate table).
 */
public final class BodyTemperature {
	public enum Level {
		FREEZING, COLD, NEUTRAL, HOT, BURNING;

		/** Hot or Burning. */
		public boolean isHot() {
			return this == HOT || this == BURNING;
		}

		/** The colour the level's name is shown in: aqua, dark aqua, green, gold, red. */
		public Formatting color() {
			return switch (this) {
				case FREEZING -> Formatting.AQUA;
				case COLD -> Formatting.DARK_AQUA;
				case NEUTRAL -> Formatting.GREEN;
				case HOT -> Formatting.GOLD;
				case BURNING -> Formatting.RED;
			};
		}

		/** "Freezing", bold, in the level's colour. */
		public Text displayName() {
			return Text.translatable(translationKey()).formatted(Formatting.BOLD, color());
		}

		/** The lang key of the level's name, {@code temperature.frostbound.<level>}. */
		public String translationKey() {
			return "temperature.frostbound." + name().toLowerCase(Locale.ROOT);
		}

		/** From a TAN TemperatureLevel name (ICY, COLD, NEUTRAL, WARM, HOT), or null. */
		public static Level fromTan(String name) {
			return switch (name) {
				case "ICY" -> FREEZING;
				case "COLD" -> COLD;
				case "NEUTRAL" -> NEUTRAL;
				case "WARM" -> HOT;
				case "HOT" -> BURNING;
				default -> null;
			};
		}
	}

	private static Method tanLevel;
	private static boolean tanChecked;

	private BodyTemperature() {}

	public static Level of(PlayerEntity player) {
		Level tan = fromTan(player);
		return tan != null ? tan : fallback(player);
	}

	private static Level fromTan(PlayerEntity player) {
		Method method = tanMethod();
		if (method == null) {
			return null;
		}
		try {
			Object level = method.invoke(null, player);
			return level instanceof Enum<?> e ? Level.fromTan(e.name()) : null;
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	private static synchronized Method tanMethod() {
		if (!tanChecked) {
			tanChecked = true;
			if (FabricLoader.getInstance().isModLoaded("toughasnails")) {
				try {
					Class<?> helper = Class.forName("toughasnails.api.temperature.TemperatureHelper");
					if (Boolean.TRUE.equals(helper.getMethod("isTemperatureEnabled").invoke(null))) {
						tanLevel = helper.getMethod("getTemperatureForPlayer", PlayerEntity.class);
					}
				} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
					tanLevel = null;
				}
			}
		}
		return tanLevel;
	}

	/** Without TAN: the caves' setting in the caves, otherwise by the biome's °C. */
	private static Level fallback(PlayerEntity player) {
		if (DryCaves.isInCaves(player.getWorld(), player.getBlockPos())) {
			Level caves = Level.fromTan(DryCaves.options().temperature.toUpperCase(Locale.ROOT));
			return caves != null ? caves : Level.BURNING;
		}
		if (player.getWorld().getBiome(player.getBlockPos()).matchesKey(com.frostbound.wetcaves.gen.WetCavesBiome.KEY)) {
			Level caves = Level.fromTan(com.frostbound.wetcaves.WetCaves.options().temperature.toUpperCase(Locale.ROOT));
			return caves != null ? caves : Level.NEUTRAL;
		}
		float celsius = FrostboundClimate.getCelsius(player.getWorld().getBiome(player.getBlockPos()));
		return celsius <= -20 ? Level.FREEZING : celsius <= 0 ? Level.COLD : celsius < 25 ? Level.NEUTRAL : celsius < 35 ? Level.HOT : Level.BURNING;
	}
}
