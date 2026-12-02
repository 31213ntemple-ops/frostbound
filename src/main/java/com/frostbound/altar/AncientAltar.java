package com.frostbound.altar;

import com.frostbound.Frostbound;
import com.frostbound.livingtrees.LivingTrees;
import com.mojang.brigadier.arguments.LongArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.ServerWorldAccess;

/**
 * The Altar of the Ancients: the Wet Forested Caves' shrine (one or more in every wet cave, once they generate), where
 * living wood is offered for proficiency ({@link AltarOfferings}, {@link Proficiency}): the {@link AncientAltarBlock
 * pedestal} on an overgrown ruined floor ({@link AltarSite}). Place one with {@code /frostbound altar place [seed] [pos]}; it faces you.
 */
public final class AncientAltar {
	/** The pedestal. Unbreakable in survival, like the heart of a structure. */
	public static final Block ANCIENT_ALTAR = Registry.register(Registries.BLOCK, Frostbound.id("ancient_altar"),
			new AncientAltarBlock(AbstractBlock.Settings.create().mapColor(MapColor.OFF_WHITE).instrument(NoteBlockInstrument.BASEDRUM)
					.strength(-1.0f, 3_600_000.0f).dropsNothing().nonOpaque().sounds(BlockSoundGroup.DEEPSLATE_BRICKS)
					.pistonBehavior(PistonBehavior.BLOCK).luminance(state -> 3)));
	public static final net.minecraft.block.entity.BlockEntityType<AncientAltarBlockEntity> ANCIENT_ALTAR_ENTITY = Registry.register(
			Registries.BLOCK_ENTITY_TYPE, Frostbound.id("ancient_altar"),
			net.minecraft.block.entity.BlockEntityType.Builder.create(AncientAltarBlockEntity::new, ANCIENT_ALTAR).build(null));
	public static final Item ANCIENT_ALTAR_ITEM = Registry.register(Registries.ITEM, Frostbound.id("ancient_altar"),
			new BlockItem(ANCIENT_ALTAR, new Item.Settings().rarity(Rarity.RARE)));

	private AncientAltar() {}

	/**
	 * Builds the site with its middle at {@code origin} (floor level), only inside {@code clip}: the floor replaces the
	 * ground, the space over it is cleared, and where the floor would hang over a drop, stone fills in under it (up to 4
	 * blocks). No neighbour updates, so nothing pops off while it goes up.
	 */
	public static void place(ServerWorldAccess world, BlockPos origin, AltarSite site, BlockBox clip) {
		BlockPos.Mutable at = new BlockPos.Mutable();
		site.forEach((rel, state) -> {
			at.set(origin.getX() + rel.getX(), origin.getY() + rel.getY(), origin.getZ() + rel.getZ());
			if (clip.contains(at)) {
				world.setBlockState(at, state, Block.NOTIFY_LISTENERS);
			}
		});
		for (BlockPos rel : site.floor()) {
			for (int down = 1; down <= 4; down++) {
				at.set(origin.getX() + rel.getX(), origin.getY() - down, origin.getZ() + rel.getZ());
				if (!clip.contains(at) || !world.getBlockState(at).isReplaceable()) {
					break;
				}
				world.setBlockState(at, (down == 1 ? Blocks.STONE_BRICKS : Blocks.STONE).getDefaultState(), Block.NOTIFY_LISTENERS);
			}
		}
	}

	public static void init() {
		AltarOfferings.init();
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
				CommandManager.literal(Frostbound.MOD_ID)
						.requires(source -> source.hasPermissionLevel(2))
						.then(CommandManager.literal("altar")
								.then(CommandManager.literal("place")
										.executes(ctx -> place(ctx.getSource(), ctx.getSource().getWorld().random.nextLong(),
												BlockPos.ofFloored(ctx.getSource().getPosition()).down()))
										.then(CommandManager.argument("seed", LongArgumentType.longArg())
												.executes(ctx -> place(ctx.getSource(), LongArgumentType.getLong(ctx, "seed"),
														BlockPos.ofFloored(ctx.getSource().getPosition()).down()))
												.then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
														.executes(ctx -> place(ctx.getSource(), LongArgumentType.getLong(ctx, "seed"),
																BlockPosArgumentType.getBlockPos(ctx, "pos")))))))));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries -> entries.addAfter(LivingTrees.LIVING_LEAVES_ITEM, ANCIENT_ALTAR_ITEM));
	}

	/** {@code /frostbound altar place}: the site with its floor at {@code pos}, the pedestal facing whoever ran it. */
	private static int place(ServerCommandSource source, long seed, BlockPos pos) {
		Entity entity = source.getEntity();
		Direction facing = entity == null ? Direction.NORTH : entity.getHorizontalFacing().getOpposite();
		AltarSite site = AltarSite.generate(seed, facing);
		place(source.getWorld(), pos, site, BlockBox.infinite());
		source.sendFeedback(() -> Text.literal("Placed an Altar of the Ancients (seed " + seed + ") at " + pos.toShortString()
				+ ", facing " + facing.asString() + "; the pedestal is at " + pos.add(AltarSite.ALTAR).toShortString()), true);
		return 1;
	}
}
