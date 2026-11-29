package com.frostbound.test.dev;

import com.frostbound.Frostbound;
import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.PackWolfEntity;
import com.frostbound.alpha.den.WolfDenLayout;
import com.frostbound.alpha.den.WolfDenPiece;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import net.minecraft.world.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Dev tool, not shipped: with {@code -Dfrostbound.arena=true} (gradlew runArena) the client opens a
 * fresh superflat world (AlphaArenaClient) holding only the Alpha's den and its sleeping pack, for
 * looking at the boss fight in isolation. Commands, for that world only:
 *
 * <pre>
 *   /arena reset        rebuild the den and put a fresh pack to sleep in it
 *   /arena phase 1|2|3  move the Alpha to the start of that phase (phase 2 with its intermission)
 *   /arena kit          survival with what the fight is balanced for: iron armour, shield, copper sword, iron axe,
 *                       bow and 8 arrows, cooked mutton, 7 hearts
 *   /arena look         back to the den's edge, in creative
 * </pre>
 */
public class AlphaArena implements ModInitializer {
	public static final boolean ENABLED = Boolean.getBoolean("frostbound.arena");
	/** The den's floor centre is this far south of the world's middle; its height is found when it's built. */
	private static final int DEN_Z = 40;

	@Nullable
	private static BlockPos den;

	@Override
	public void onInitialize() {
		if (!ENABLED) {
			return;
		}
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
				CommandManager.literal("arena")
						.requires(source -> source.hasPermissionLevel(2))
						.then(CommandManager.literal("reset").executes(AlphaArena::reset))
						.then(CommandManager.literal("phase")
								.then(CommandManager.argument("phase", IntegerArgumentType.integer(1, AlphaWolfEntity.PHASES))
										.executes(AlphaArena::phase)))
						.then(CommandManager.literal("kit").executes(AlphaArena::kit))
						.then(CommandManager.literal("look").executes(AlphaArena::look))));
	}

	/** First time in the world: still, clear daylight, nothing else spawning, the den built, and the player at its edge. */
	static void setUp(MinecraftServer server) {
		ServerWorld world = server.getOverworld();
		for (String rule : List.of("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
				"gamerule keepInventory true", "gamerule doInsomnia false", "time set 6000", "weather clear")) {
			command(server, rule);
		}
		world.getChunk(0, DEN_Z >> 4);
		den = new BlockPos(0, world.getTopY(Heightmap.Type.MOTION_BLOCKING, 0, DEN_Z) - 1, DEN_Z);
		build(world);
		ServerPlayerEntity player = server.getPlayerManager().getPlayerList().get(0);
		toEdge(player);
		player.sendMessage(Text.literal("Alpha arena: /arena reset, /arena phase <1-3>, /arena kit, /arena look"), false);
	}

	private static void build(ServerWorld world) {
		// Every wolf goes first, so a reset never leaves a pack wandering about.
		Box area = new Box(den).expand(WolfDenLayout.RADIUS + 48);
		for (PackWolfEntity wolf : world.getEntitiesByClass(PackWolfEntity.class, area, wolf -> true)) {
			wolf.discard();
		}
		WolfDenPiece.place(world, den, WolfDenLayout.generate(world.getRandom().nextLong()), BlockBox.infinite(), true);
		Frostbound.LOGGER.info("Alpha arena: den built at {}", den);
	}

	private static void toEdge(ServerPlayerEntity player) {
		player.changeGameMode(GameMode.CREATIVE);
		player.teleport(player.getServerWorld(), den.getX() + 0.5, den.getY() + 5, den.getZ() - WolfDenLayout.EDGE - 6, 0.0f, 20.0f);
	}

	private static int reset(CommandContext<ServerCommandSource> context) {
		if (den == null) {
			return 0;
		}
		build(context.getSource().getWorld());
		context.getSource().sendFeedback(() -> Text.literal("Den rebuilt with a fresh pack asleep."), false);
		return 1;
	}

	private static int phase(CommandContext<ServerCommandSource> context) {
		int phase = IntegerArgumentType.getInteger(context, "phase");
		AlphaWolfEntity alpha = alpha(context.getSource());
		if (alpha == null) {
			context.getSource().sendError(Text.literal("No Alpha nearby."));
			return 0;
		}
		alpha.jumpToPhase(phase, true);
		context.getSource().sendFeedback(() -> Text.literal("Alpha at the top of phase " + phase + "."), false);
		return 1;
	}

	private static int kit(CommandContext<ServerCommandSource> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
		MinecraftServer server = context.getSource().getServer();
		player.getInventory().clear();
		String name = player.getGameProfile().getName();
		// What the fight is balanced for: iron armour and a shield, a copper sword and an iron axe, a bow with 8 arrows,
		// some cooked mutton, no golden apples, and 7 hearts.
		for (String slot : List.of("armor.head with iron_helmet", "armor.chest with iron_chestplate", "armor.legs with iron_leggings",
				"armor.feet with iron_boots", "weapon.offhand with shield")) {
			command(server, "item replace entity " + name + " " + slot);
		}
		for (String item : List.of("frostbound:copper_sword", "iron_axe", "bow", "arrow 8", "cooked_mutton 12")) {
			command(server, "give " + name + " " + item);
		}
		command(server, "attribute " + name + " minecraft:generic.max_health base set 14");
		player.changeGameMode(GameMode.SURVIVAL);
		player.setHealth(player.getMaxHealth());
		player.getHungerManager().setFoodLevel(20);
		return 1;
	}

	private static int look(CommandContext<ServerCommandSource> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		if (den == null) {
			return 0;
		}
		ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
		command(context.getSource().getServer(), "attribute " + player.getGameProfile().getName() + " minecraft:generic.max_health base set 20");
		toEdge(player);
		return 1;
	}

	@Nullable
	private static AlphaWolfEntity alpha(ServerCommandSource source) {
		Box area = new Box(den != null ? den : BlockPos.ofFloored(source.getPosition())).expand(96);
		return source.getWorld().getEntitiesByClass(AlphaWolfEntity.class, area, AlphaWolfEntity::isAlive).stream().findFirst().orElse(null);
	}

	private static void command(MinecraftServer server, String command) {
		server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), command);
	}
}
