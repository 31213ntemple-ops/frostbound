package com.frostbound.livingtrees;

import com.frostbound.Frostbound;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;

/**
 * {@code /frostbound livingtree place [seed] [pos]}: builds a living tree with its trunk's foot at your feet
 * (or {@code pos}), from {@code seed} (a random one if left out; the feedback says which, to build it again,
 * and where the nodes are).
 * {@code /frostbound livingtree wake [pos]}: mines the block at {@code pos} (or the one you're looking at) as if you had
 * and wakes something in it, whatever the chance ({@link TreeSpawns#wake}), to see the emergence.
 * Operators only.
 */
final class LivingTreeCommands {
	private LivingTreeCommands() {}

	static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
		dispatcher.register(CommandManager.literal(Frostbound.MOD_ID)
				.requires(source -> source.hasPermissionLevel(2))
				.then(CommandManager.literal("livingtree")
						.then(CommandManager.literal("place")
								.executes(ctx -> place(ctx.getSource(), ctx.getSource().getWorld().random.nextLong(),
										BlockPos.ofFloored(ctx.getSource().getPosition())))
								.then(CommandManager.argument("seed", LongArgumentType.longArg())
										.executes(ctx -> place(ctx.getSource(), LongArgumentType.getLong(ctx, "seed"),
												BlockPos.ofFloored(ctx.getSource().getPosition())))
										.then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
												.executes(ctx -> place(ctx.getSource(), LongArgumentType.getLong(ctx, "seed"),
														BlockPosArgumentType.getBlockPos(ctx, "pos"))))))
						.then(CommandManager.literal("wake")
								.executes(ctx -> wake(ctx.getSource(), null))
								.then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
										.executes(ctx -> wake(ctx.getSource(), BlockPosArgumentType.getLoadedBlockPos(ctx, "pos")))))));
	}

	private static int wake(ServerCommandSource source, BlockPos pos) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		net.minecraft.server.network.ServerPlayerEntity player = source.getPlayerOrThrow();
		if (pos == null) {
			net.minecraft.util.hit.HitResult hit = player.raycast(6, 0, false);
			if (!(hit instanceof net.minecraft.util.hit.BlockHitResult block) || hit.getType() != net.minecraft.util.hit.HitResult.Type.BLOCK) {
				source.sendError(Text.literal("Look at a block (or give its position)"));
				return 0;
			}
			pos = block.getBlockPos();
		}
		BlockPos at = pos;
		source.getWorld().breakBlock(at, false, player);
		net.minecraft.entity.mob.MobEntity mob = TreeSpawns.wake(source.getWorld(), at, player);
		if (mob == null) {
			source.sendError(Text.literal("Nothing in livingTrees.woodSpawnPool can wake"));
			return 0;
		}
		source.sendFeedback(() -> Text.literal("Woke a " + mob.getType().getName().getString() + " at " + at.toShortString()), false);
		return 1;
	}

	private static int place(ServerCommandSource source, long seed, BlockPos pos) {
		LivingTreeShape shape = LivingTreeShape.generate(seed);
		LivingTrees.place(source.getWorld(), pos, shape, BlockBox.infinite());
		String nodes = shape.nodes.stream().map(n -> pos.add(n.anchor()).toShortString()).collect(java.util.stream.Collectors.joining("; "));
		source.sendFeedback(() -> Text.literal("Placed a living tree (seed " + seed + ") at " + pos.toShortString()
				+ " with " + shape.nodes.size() + " nodes: " + nodes), true);
		return 1;
	}
}
