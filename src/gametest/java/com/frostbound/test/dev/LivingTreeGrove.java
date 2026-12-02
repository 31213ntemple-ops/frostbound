package com.frostbound.test.dev;

import com.frostbound.Frostbound;
import com.frostbound.livingtrees.LivingTreeShape;
import com.frostbound.livingtrees.LivingTrees;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.mob.BreezeEntity;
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

import java.util.List;

/**
 * Dev tool, not shipped: with {@code -Dfrostbound.grove=true} (gradlew runGrove) the client opens a fresh
 * superflat world (LivingTreeGroveClient) with three living trees in a row, for trying their bark and nodes.
 * Commands, for that world only:
 *
 * <pre>
 *   /grove reset   rebuild the three trees whole (protected bark, nodes back) and clear away the breezes
 *   /grove kit     survival with pickaxes (wood, iron, diamond), an iron axe and sword, a shield, iron armour, food,
 *                  and 64 living wood to offer at the altar
 *   /grove look    back in front of the trees, in creative
 * </pre>
 * {@code /frostbound livingtree place [seed]} builds more anywhere.
 */
public class LivingTreeGrove implements ModInitializer {
	public static final boolean ENABLED = Boolean.getBoolean("frostbound.grove");
	/** The trees' seeds and how far apart they stand (along x, centred on 0, at z = {@link #Z}). */
	private static final long[] SEEDS = {777L, 1L, 42L};
	private static final int SPACING = 70;
	private static final int Z = 40;

	private static int ground;

	@Override
	public void onInitialize() {
		if (!ENABLED) {
			return;
		}
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
				CommandManager.literal("grove")
						.requires(source -> source.hasPermissionLevel(2))
						.then(CommandManager.literal("reset").executes(LivingTreeGrove::reset))
						.then(CommandManager.literal("kit").executes(LivingTreeGrove::kit))
						.then(CommandManager.literal("look").executes(LivingTreeGrove::look))));
	}

	/** First time in the world: still, clear daylight, nothing else spawning, the trees built, the player in front of them. */
	static void setUp(MinecraftServer server) {
		ServerWorld world = server.getOverworld();
		for (String rule : List.of("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
				"gamerule keepInventory true", "gamerule doInsomnia false", "time set 6000", "weather clear")) {
			command(server, rule);
		}
		world.getChunk(0, Z >> 4);
		ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, 0, Z);
		build(world);
		ServerPlayerEntity player = server.getPlayerManager().getPlayerList().get(0);
		toFront(player);
		player.sendMessage(Text.literal("Living tree grove: /grove kit (survival), /grove reset, /grove look; "
				+ "/frostbound livingtree place [seed] and /frostbound altar place [seed] for more"), false);
	}

	private static void build(ServerWorld world) {
		for (int i = 0; i < SEEDS.length; i++) {
			BlockPos origin = new BlockPos((i - 1) * SPACING, ground, Z);
			LivingTreeShape shape = LivingTreeShape.generate(SEEDS[i]);
			BlockBox b = shape.bounds;
			for (BreezeEntity breeze : world.getEntitiesByClass(BreezeEntity.class, new Box(origin).expand(48), e -> true)) {
				breeze.discard();
			}
			for (var node : world.getEntitiesByClass(com.frostbound.livingtrees.LivingNodeEntity.class, new Box(origin).expand(48), e -> true)) {
				node.discard();
			}
			// Clear what's left of the old tree (above the ground; the mound under it is rebuilt anyway).
			for (BlockPos p : BlockPos.iterate(origin.add(b.getMinX() - 2, 0, b.getMinZ() - 2), origin.add(b.getMaxX() + 2, b.getMaxY() + 2, b.getMaxZ() + 2))) {
				if (!world.getBlockState(p).isAir()) {
					world.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
				}
			}
			LivingTrees.place(world, origin, shape, BlockBox.infinite());
			Frostbound.LOGGER.info("Grove: tree {} (seed {}) at {}, {} tall, {} x {} across, nodes at {}", i, SEEDS[i], origin,
					b.getBlockCountY(), b.getBlockCountX(), b.getBlockCountZ(), shape.nodes.stream().map(n -> origin.add(n.anchor()).toShortString()).toList());
		}
		// An Altar of the Ancients between you and the middle tree, facing you.
		com.frostbound.altar.AncientAltar.place(world, new BlockPos(0, ground - 1, Z - 36),
				com.frostbound.altar.AltarSite.generate(1L, net.minecraft.util.math.Direction.NORTH), BlockBox.infinite());
	}

	private static void toFront(ServerPlayerEntity player) {
		player.changeGameMode(GameMode.CREATIVE);
		player.teleport(player.getServerWorld(), 0.5, ground + 5, Z - 44.5, 0.0f, 5.0f);
	}

	private static int reset(CommandContext<ServerCommandSource> context) {
		build(context.getSource().getWorld());
		context.getSource().sendFeedback(() -> Text.literal("Trees and altar rebuilt whole, nodes and all."), false);
		return 1;
	}

	private static int kit(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
		ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
		MinecraftServer server = context.getSource().getServer();
		player.getInventory().clear();
		String name = player.getGameProfile().getName();
		for (String slot : List.of("armor.head with iron_helmet", "armor.chest with iron_chestplate", "armor.legs with iron_leggings",
				"armor.feet with iron_boots", "weapon.offhand with shield")) {
			command(server, "item replace entity " + name + " " + slot);
		}
		for (String item : List.of("iron_pickaxe", "diamond_pickaxe", "wooden_pickaxe", "iron_axe", "iron_sword", "bow", "arrow 32",
				"scaffolding 64", "cooked_beef 16", "frostbound:living_wood 64")) {
			command(server, "give " + name + " " + item);
		}
		player.changeGameMode(GameMode.SURVIVAL);
		player.setHealth(player.getMaxHealth());
		player.getHungerManager().setFoodLevel(20);
		return 1;
	}

	private static int look(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
		toFront(context.getSource().getPlayerOrThrow());
		return 1;
	}

	private static void command(MinecraftServer server, String command) {
		server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), command);
	}
}
