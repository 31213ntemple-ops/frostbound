package com.frostbound.client.wetcaves;

import com.frostbound.wetcaves.WetCaveWeather;
import com.frostbound.wetcaves.gen.WetCavesBiome;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

/**
 * The Wet Caves' weather on the client, while the player is in the caves: clouds drifting with the wind a few blocks
 * under the roof (thicker in rain), and in rain, drops falling from the ceiling with the sound of it. Fades in and out
 * as the weather changes or the player comes and goes.
 */
public final class CaveWeatherClient {
	static WetCaveWeather.Phase phase = WetCaveWeather.Phase.CLEAR;
	static float wind;
	/** How thick the clouds and the rain are now (eased toward the weather's). */
	static float clouds, rain;
	private static int soundTicks;

	private CaveWeatherClient() {}

	static void init() {
		ParticleFactoryRegistry.getInstance().register(WetCaveWeather.CAVE_CLOUD, Cloud.Factory::new);
		ParticleFactoryRegistry.getInstance().register(WetCaveWeather.CAVE_RAIN, Drop.Factory::new);
		ClientPlayNetworking.registerGlobalReceiver(WetCaveWeather.SyncPayload.ID, (payload, context) -> {
			phase = payload.weather();
			wind = payload.wind();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			phase = WetCaveWeather.Phase.CLEAR;
			clouds = rain = 0;
		});
		ClientTickEvents.END_CLIENT_TICK.register(CaveWeatherClient::tick);
	}

	/** The weather as the client has it (scene shots and tests). */
	public static WetCaveWeather.Phase phase() {
		return phase;
	}

	static void tick(MinecraftClient client) {
		if (client.world == null || client.player == null || client.isPaused()) {
			return;
		}
		boolean inCaves = client.world.getBiome(client.player.getBlockPos()).matchesKey(WetCavesBiome.KEY);
		float cloudTarget = !inCaves ? 0 : phase == WetCaveWeather.Phase.RAIN ? 1.4f : phase == WetCaveWeather.Phase.CLOUDY ? 1.0f : 0;
		float rainTarget = inCaves && phase == WetCaveWeather.Phase.RAIN ? 1.0f : 0;
		clouds += (cloudTarget - clouds) * 0.01f;
		rain += (rainTarget - rain) * 0.02f;
		if (clouds < 0.01f && rain < 0.01f) {
			return;
		}
		ClientWorld world = client.world;
		Random random = world.random;
		BlockPos.Mutable pos = new BlockPos.Mutable();
		double px = client.player.getX(), py = client.player.getY(), pz = client.player.getZ();
		float drift = 0.035f;
		double vx = MathHelper.cos(wind) * drift, vz = MathHelper.sin(wind) * drift;
		// Clouds: a few a second, out to 48 blocks, a few blocks under the roof.
		if (random.nextFloat() < clouds * 0.7f) {
			double x = px + (random.nextDouble() - 0.5) * 96, z = pz + (random.nextDouble() - 0.5) * 96;
			int roof = roof(world, pos, x, py, z, 60);
			if (roof != Integer.MIN_VALUE) {
				double y = roof - 2.5 - random.nextDouble() * 5;
				if (world.getBlockState(pos.set(x, y, z)).isAir() && y > py - 4) {
					world.addParticle(WetCaveWeather.CAVE_CLOUD, x, y, z, vx, 0, vz);
				}
			}
		}
		// Rain from the ceiling, round the player.
		int drops = Math.round(rain * 22);
		for (int i = 0; i < drops; i++) {
			double x = px + (random.nextDouble() - 0.5) * 40, z = pz + (random.nextDouble() - 0.5) * 40;
			int roof = roof(world, pos, x, py, z, 60);
			if (roof != Integer.MIN_VALUE) {
				// Spread down the fall, so the rain is already falling everywhere rather than starting at the roof.
				double y = roof - 0.2 - random.nextDouble() * Math.max(0, roof - py) * 0.8;
				world.addParticle(WetCaveWeather.CAVE_RAIN, x, y, z, vx * 4, 0, vz * 4);
			}
		}
		if (rain > 0.05f && --soundTicks <= 0) {
			soundTicks = 8 + random.nextInt(8);
			client.getSoundManager().play(new PositionedSoundInstance(SoundEvents.WEATHER_RAIN, SoundCategory.WEATHER, 0.22f * rain,
					0.7f + random.nextFloat() * 0.15f, random, px + random.nextGaussian() * 6, py + 4, pz + random.nextGaussian() * 6));
		}
	}

	/** The bottom face of the roof over (x, z), searching up from y; MIN_VALUE if there's sky (or nothing near). */
	static int roof(ClientWorld world, BlockPos.Mutable pos, double x, double y, double z, int reach) {
		int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
		int from = MathHelper.floor(y);
		if (world.isSkyVisible(pos.set(bx, from, bz))) {
			return Integer.MIN_VALUE;
		}
		for (int dy = 0; dy <= reach; dy++) {
			if (!world.getBlockState(pos.set(bx, from + dy, bz)).isAir()) {
				return dy < 3 ? Integer.MIN_VALUE : from + dy;
			}
		}
		return Integer.MIN_VALUE;
	}

	/** A soft cloud of mist: big, pale, see-through, drifting with the wind, fading in and out over its long life. */
	static final class Cloud extends SpriteBillboardParticle {
		private final float peak;

		Cloud(ClientWorld world, double x, double y, double z, double vx, double vz, SpriteProvider sprites) {
			super(world, x, y, z);
			this.setSprite(sprites);
			this.scale = 2.5f + this.random.nextFloat() * 2.5f;
			this.maxAge = 260 + this.random.nextInt(180);
			this.velocityX = vx;
			this.velocityY = (this.random.nextDouble() - 0.5) * 0.004;
			this.velocityZ = vz;
			this.velocityMultiplier = 1.0f;
			this.gravityStrength = 0;
			this.collidesWithWorld = false;
			float shade = 0.82f + this.random.nextFloat() * 0.1f;
			this.setColor(shade * 0.97f, shade, shade * 0.96f);
			this.peak = 0.22f + this.random.nextFloat() * 0.12f;
			this.alpha = 0;
		}

		@Override
		public void tick() {
			super.tick();
			float t = this.age / (float) this.maxAge;
			this.alpha = this.peak * Math.min(1.0f, Math.min(t / 0.2f, (1.0f - t) / 0.3f));
		}

		@Override
		public ParticleTextureSheet getType() {
			return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
		}

		@Override
		protected int getBrightness(float tint) {
			return glow(super.getBrightness(tint), CLOUD_LIGHT);
		}

		record Factory(SpriteProvider sprites) implements ParticleFactory<SimpleParticleType> {
			@Override
			public Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z, double vx, double vy, double vz) {
				return new Cloud(world, x, y, z, vx, vz, this.sprites);
			}
		}
	}

	/** Mist and rain catch what light there is (the shroomlights, the glow lichen): never darker than this block light. */
	static final int CLOUD_LIGHT = 9, RAIN_LIGHT = 10;

	static int glow(int packed, int least) {
		return LightmapTextureManager.pack(Math.max(LightmapTextureManager.getBlockLightCoordinates(packed), least),
				LightmapTextureManager.getSkyLightCoordinates(packed));
	}

	/** A raindrop from the roof: a thin streak falling fast, splashing where it lands. */
	static final class Drop extends SpriteBillboardParticle {
		Drop(ClientWorld world, double x, double y, double z, double vx, double vz, SpriteProvider sprites) {
			super(world, x, y, z);
			this.setSprite(sprites);
			this.scale = 0.22f + this.random.nextFloat() * 0.08f;
			this.maxAge = 80;
			this.velocityX = vx;
			this.velocityY = -0.7 - this.random.nextDouble() * 0.2;
			this.velocityZ = vz;
			this.velocityMultiplier = 1.0f;
			this.gravityStrength = 0.6f;
			this.collidesWithWorld = true;
			this.alpha = 0.55f + this.random.nextFloat() * 0.25f;
		}

		@Override
		public void tick() {
			super.tick();
			if (this.onGround || (this.velocityY == 0 && this.age > 1)) {
				this.markDead();
				if (this.random.nextFloat() < 0.5f) {
					this.world.addParticle(ParticleTypes.SPLASH, this.x, this.y + 0.05, this.z, 0, 0, 0);
				}
			}
		}

		@Override
		public ParticleTextureSheet getType() {
			return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
		}

		@Override
		protected int getBrightness(float tint) {
			return glow(super.getBrightness(tint), RAIN_LIGHT);
		}

		record Factory(SpriteProvider sprites) implements ParticleFactory<SimpleParticleType> {
			@Override
			public Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z, double vx, double vy, double vz) {
				return new Drop(world, x, y, z, vx, vz, this.sprites);
			}
		}
	}
}
