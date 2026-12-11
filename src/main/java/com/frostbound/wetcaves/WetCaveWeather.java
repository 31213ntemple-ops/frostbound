package com.frostbound.wetcaves;

import com.frostbound.Frostbound;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.Locale;

/**
 * The Wet Forested Caves' own weather, the same in every cave of the world: a clear spell, then clouds rolling in under
 * the roof, then (by {@code rainChance}) rain falling from the ceiling, then clear again; each spell a random length
 * between the config's {@code *MinTicks} and {@code *MaxTicks}. Saved with the Overworld, sent to players as it
 * changes ({@link SyncPayload}); the client draws it while the player is in the caves ({@code client.wetcaves.CaveWeatherClient}).
 * The wind (which way the clouds drift) turns a little with every spell. {@code /frostbound wetweather <clear|cloudy|rain>}
 * sets it.
 */
public final class WetCaveWeather extends PersistentState {
	public enum Phase { CLEAR, CLOUDY, RAIN }

	/** The clouds that roll through under the roof (drawn on the client). */
	public static final net.minecraft.particle.SimpleParticleType CAVE_CLOUD = net.minecraft.registry.Registry.register(
			net.minecraft.registry.Registries.PARTICLE_TYPE, Frostbound.id("cave_cloud"),
			net.fabricmc.fabric.api.particle.v1.FabricParticleTypes.simple(true));

	/** The rain falling from the cave's roof (drawn on the client). */
	public static final net.minecraft.particle.SimpleParticleType CAVE_RAIN = net.minecraft.registry.Registry.register(
			net.minecraft.registry.Registries.PARTICLE_TYPE, Frostbound.id("cave_rain"),
			net.fabricmc.fabric.api.particle.v1.FabricParticleTypes.simple(true));

	private static final PersistentState.Type<WetCaveWeather> TYPE = new PersistentState.Type<>(WetCaveWeather::new, WetCaveWeather::read, null);

	/** Server → client: the phase, how far through it (0–1 when sent), and the wind's heading (radians). */
	public record SyncPayload(int phase, float wind) implements CustomPayload {
		public static final CustomPayload.Id<SyncPayload> ID = new CustomPayload.Id<>(Frostbound.id("wet_cave_weather"));
		public static final PacketCodec<RegistryByteBuf, SyncPayload> CODEC = PacketCodec.tuple(
				PacketCodecs.VAR_INT, SyncPayload::phase,
				PacketCodecs.FLOAT, SyncPayload::wind,
				SyncPayload::new);

		public Phase weather() {
			return Phase.values()[Math.floorMod(this.phase, Phase.values().length)];
		}

		@Override
		public Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	private Phase phase = Phase.CLEAR;
	private int ticksLeft = -1;
	private float wind;

	public static WetCaveWeather get(MinecraftServer server) {
		return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, Frostbound.MOD_ID + "_wet_cave_weather");
	}

	public Phase phase() {
		return this.phase;
	}

	public int ticksLeft() {
		return this.ticksLeft;
	}

	public float wind() {
		return this.wind;
	}

	/** One tick: counts the spell down and moves on when it's over; true if the phase changed. */
	public boolean tick(Random random) {
		if (this.ticksLeft < 0) {
			this.ticksLeft = length(this.phase, random);
			this.markDirty();
		}
		if (--this.ticksLeft > 0) {
			if (this.ticksLeft % 200 == 0) {
				this.markDirty();
			}
			return false;
		}
		switch (this.phase) {
			case CLEAR -> set(Phase.CLOUDY, random);
			// Rain thins back to cloud (a shorter spell) before it clears.
			case RAIN -> {
				set(Phase.CLOUDY, random);
				this.afterRain = true;
				this.ticksLeft = Math.max(1, this.ticksLeft / 2);
			}
			case CLOUDY -> set(!this.afterRain && random.nextDouble() < WetCaves.options().rainChance ? Phase.RAIN : Phase.CLEAR, random);
		}
		return true;
	}

	/** Starts {@code phase} now, for a fresh spell length; the wind turns a little. */
	public void set(Phase phase, Random random) {
		this.phase = phase;
		this.ticksLeft = length(phase, random);
		this.afterRain = false;
		this.wind += (float) ((random.nextDouble() - 0.5) * 1.2);
		this.markDirty();
	}

	/** Whether this cloudy spell is the tail of a rain (it then always clears). */
	private boolean afterRain;

	public boolean afterRain() {
		return this.afterRain;
	}

	static int length(Phase phase, Random random) {
		var o = WetCaves.options();
		int min, max;
		switch (phase) {
			case CLEAR -> {
				min = o.clearMinTicks;
				max = o.clearMaxTicks;
			}
			case CLOUDY -> {
				min = o.cloudMinTicks;
				max = o.cloudMaxTicks;
			}
			default -> {
				min = o.rainMinTicks;
				max = o.rainMaxTicks;
			}
		}
		min = Math.max(1, min);
		return min + (max > min ? random.nextInt(max - min + 1) : 0);
	}

	private static WetCaveWeather read(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		WetCaveWeather weather = new WetCaveWeather();
		try {
			weather.phase = Phase.valueOf(nbt.getString("Phase"));
		} catch (IllegalArgumentException e) {
			weather.phase = Phase.CLEAR;
		}
		weather.ticksLeft = nbt.contains("TicksLeft") ? nbt.getInt("TicksLeft") : -1;
		weather.wind = nbt.getFloat("Wind");
		weather.afterRain = nbt.getBoolean("AfterRain");
		return weather;
	}

	@Override
	public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		nbt.putString("Phase", this.phase.name());
		nbt.putInt("TicksLeft", this.ticksLeft);
		nbt.putFloat("Wind", this.wind);
		nbt.putBoolean("AfterRain", this.afterRain);
		return nbt;
	}

	public SyncPayload payload() {
		return new SyncPayload(this.phase.ordinal(), this.wind);
	}

	public static void sync(MinecraftServer server) {
		SyncPayload payload = get(server).payload();
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (ServerPlayNetworking.canSend(player, SyncPayload.ID)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	static void init() {
		PayloadTypeRegistry.playS2C().register(SyncPayload.ID, SyncPayload.CODEC);
		ServerTickEvents.END_WORLD_TICK.register(world -> {
			if (world.getRegistryKey() != World.OVERWORLD) {
				return;
			}
			if (get(world.getServer()).tick(world.random)) {
				sync(world.getServer());
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (ServerPlayNetworking.canSend(handler.getPlayer(), SyncPayload.ID)) {
				ServerPlayNetworking.send(handler.getPlayer(), get(server).payload());
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
				CommandManager.literal(Frostbound.MOD_ID)
						.requires(source -> source.hasPermissionLevel(2))
						.then(CommandManager.literal("wetweather")
								.then(CommandManager.argument("phase", StringArgumentType.word())
										.suggests((ctx, builder) -> {
											for (Phase p : Phase.values()) {
												builder.suggest(p.name().toLowerCase(Locale.ROOT));
											}
											return builder.buildFuture();
										})
										.executes(ctx -> {
											Phase phase;
											try {
												phase = Phase.valueOf(StringArgumentType.getString(ctx, "phase").toUpperCase(Locale.ROOT));
											} catch (IllegalArgumentException e) {
												ctx.getSource().sendError(Text.literal("clear, cloudy or rain"));
												return 0;
											}
											ServerWorld world = ctx.getSource().getServer().getOverworld();
											get(world.getServer()).set(phase, world.random);
											sync(world.getServer());
											ctx.getSource().sendFeedback(() -> Text.literal("Wet cave weather: " + phase.name().toLowerCase(Locale.ROOT)), true);
											return 1;
										})))));
	}
}
