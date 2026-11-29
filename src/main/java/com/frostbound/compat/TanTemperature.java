package com.frostbound.compat;

import com.frostbound.Frostbound;
import com.frostbound.addons.FlameExtract;
import com.frostbound.cavegear.Fireglade;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.habanero.Habaneros;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Warmth from Frostbound in Tough As Nails' temperature: one step warmer while Spicy, and one more while fully
 * insulated by flame extract; one step cooler in a full set of Fireglade ({@link #cooling}); and the Dry Forested
 * Caves are Hot ({@link #modifyAt}). Like TAN's own warmth from food and clothing, this never pushes you into Hot (it
 * stops at Warm) unless you were Hot already.
 *
 * Registered through TAN's API ({@code TemperatureHelper.registerPlayerTemperatureModifier}) by reflection, so
 * Frostbound builds and runs without TAN. Done when the first server starts (TAN sets its API up in its own init).
 */
public final class TanTemperature {
	private static boolean registered;

	private TanTemperature() {}

	public static void init() {
		if (!FabricLoader.getInstance().isModLoaded("toughasnails")) {
			return;
		}
		ServerLifecycleEvents.SERVER_STARTING.register(server -> register());
	}

	/** Steps warmer Frostbound makes {@code player}: Spicy and full insulation, one each. */
	public static int warmth(PlayerEntity player) {
		int steps = 0;
		if (player.hasStatusEffect(Habaneros.SPICY_EFFECT)) {
			steps++;
		}
		if (FlameExtract.isFullyInsulated(player)) {
			steps++;
		}
		return steps;
	}

	/** {@code level} (TAN's TemperatureLevel: ICY, COLD, NEUTRAL, WARM, HOT) moved {@code steps} warmer, stopping at Warm. */
	public static <E extends Enum<E>> E warmer(E level, int steps) {
		E[] levels = level.getDeclaringClass().getEnumConstants();
		int hot = levels.length - 1;
		int from = level.ordinal();
		int to = Math.min(hot, from + steps);
		if (to == hot && from != hot) {
			to = hot - 1;
		}
		return levels[Math.max(from, to)];
	}

	private static synchronized void register() {
		if (registered) {
			return;
		}
		registered = true;
		try {
			Class<?> modifier = Class.forName("toughasnails.api.temperature.IPlayerTemperatureModifier");
			Method register = Class.forName("toughasnails.api.temperature.TemperatureHelper")
					.getMethod("registerPlayerTemperatureModifier", modifier);
			Object proxy = Proxy.newProxyInstance(TanTemperature.class.getClassLoader(), new Class<?>[] {modifier}, (self, method, args) -> {
				if (method.getName().equals("modify") && args != null && args.length == 2) {
					return modify((PlayerEntity) args[0], args[1]);
				}
				return switch (method.getName()) {
					case "hashCode" -> System.identityHashCode(self);
					case "equals" -> self == args[0];
					case "toString" -> "Frostbound warmth";
					default -> null;
				};
			});
			register.invoke(null, proxy);
		} catch (ReflectiveOperationException | LinkageError e) {
			Frostbound.LOGGER.warn("Could not hook Frostbound's warmth (spicy food, insulation) into Tough As Nails", e);
		}
		try {
			Class<?> modifier = Class.forName("toughasnails.api.temperature.IPositionalTemperatureModifier");
			Method register = Class.forName("toughasnails.api.temperature.TemperatureHelper")
					.getMethod("registerPositionalTemperatureModifier", modifier);
			Object proxy = Proxy.newProxyInstance(TanTemperature.class.getClassLoader(), new Class<?>[] {modifier}, (self, method, args) -> {
				if (method.getName().equals("modify") && args != null && args.length == 3) {
					return modifyAt((World) args[0], (BlockPos) args[1], args[2]);
				}
				return switch (method.getName()) {
					case "hashCode" -> System.identityHashCode(self);
					case "equals" -> self == args[0];
					case "toString" -> "Frostbound Dry Forested Caves heat";
					default -> null;
				};
			});
			register.invoke(null, proxy);
		} catch (ReflectiveOperationException | LinkageError e) {
			Frostbound.LOGGER.warn("Could not hook the Dry Forested Caves' heat into Tough As Nails", e);
		}
	}

	/**
	 * Temperature at a position: anywhere in the Dry Forested Caves it's {@code dryCaves.temperature} (Hot).
	 * TAN ignores biomes underground (everything below its altitude without sky is Neutral), so this is what
	 * makes the caves warm. Heat sources (campfires) still apply on top. {@code level} is a TAN TemperatureLevel.
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static Object modifyAt(World world, BlockPos pos, Object level) {
		if (!(level instanceof Enum e) || !DryCaves.isInCaves(world, pos)) {
			return level;
		}
		return caveLevel(e);
	}

	/** {@code dryCaves.temperature} as a constant of the same enum as {@code level} (unknown names leave it alone). */
	public static <E extends Enum<E>> E caveLevel(E level) {
		String name = DryCaves.options().temperature;
		for (E constant : level.getDeclaringClass().getEnumConstants()) {
			if (constant.name().equalsIgnoreCase(name)) {
				return constant;
			}
		}
		return level;
	}

	/** Steps cooler Frostbound makes {@code player}: a full Fireglade set, one. */
	public static int cooling(PlayerEntity player) {
		return Fireglade.coolingSteps(player);
	}

	/**
	 * {@code level} moved {@code steps} cooler, stopping at Cold (like TAN's own cooling armour, it never makes you Icy
	 * unless you were already).
	 */
	public static <E extends Enum<E>> E cooler(E level, int steps) {
		E[] levels = level.getDeclaringClass().getEnumConstants();
		int from = level.ordinal();
		int to = Math.max(0, from - steps);
		if (to == 0 && from != 0) {
			to = 1;
		}
		return levels[Math.min(from, to)];
	}

	/** Frostbound's warmth and cooling on a TAN level: warmth first (stopping at Warm), then cooling. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static Object modify(PlayerEntity player, Object level) {
		if (!(level instanceof Enum e)) {
			return level;
		}
		Enum result = e;
		int warm = warmth(player);
		if (warm > 0) {
			result = warmer(result, warm);
		}
		int cool = cooling(player);
		if (cool > 0) {
			result = cooler(result, cool);
		}
		return result;
	}
}
