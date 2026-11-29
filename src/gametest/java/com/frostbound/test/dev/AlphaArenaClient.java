package com.frostbound.test.dev;

import com.frostbound.Frostbound;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.impl.resource.loader.ModResourcePackUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Client half of the Alpha arena (see {@link AlphaArena}): at the title screen it throws away the last
 * arena world and makes a new superflat one, so the den always comes from the current code, then has
 * the server build the den once the player is in.
 */
public class AlphaArenaClient implements ClientModInitializer {
	private static final String WORLD = "frostbound-arena";

	private boolean created;
	private boolean builtDen;

	@Override
	public void onInitializeClient() {
		if (!AlphaArena.ENABLED) {
			return;
		}
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(MinecraftClient client) {
		if (!this.created) {
			if (client.currentScreen instanceof TitleScreen) {
				this.created = true;
				deleteOldWorld(client.runDirectory.toPath().resolve("saves").resolve(WORLD));
				LevelInfo info = new LevelInfo(WORLD, GameMode.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(),
						ModResourcePackUtil.createDefaultDataConfiguration());
				client.createIntegratedServerLoader().createAndStart(WORLD, info, new GeneratorOptions(20261129L, false, false),
						registries -> registries.get(RegistryKeys.WORLD_PRESET).entryOf(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
						client.currentScreen);
			}
			return;
		}
		if (!this.builtDen && client.world != null && client.player != null && client.getServer() != null) {
			this.builtDen = true;
			MinecraftServer server = client.getServer();
			server.execute(() -> AlphaArena.setUp(server));
		}
	}

	private static void deleteOldWorld(Path dir) {
		if (!Files.isDirectory(dir)) {
			return;
		}
		try (Stream<Path> files = Files.walk(dir)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(file);
			}
		} catch (IOException e) {
			Frostbound.LOGGER.warn("Alpha arena: couldn't delete the old world", e);
		}
	}
}
