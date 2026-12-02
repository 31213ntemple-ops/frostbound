package com.frostbound.livingtrees;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.materials.Materials;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ServerWorldAccess;

/**
 * Living trees: the giant blue-leaved trees in the middle of the Wet Forested Caves. A tree has two layers,
 * its {@link #LIVING_BARK bark} and the flesh inside it ({@link LivingTreeShape#FLESH}, living wood, mined with an axe; it can wake mobs, {@link TreeSpawns}).
 * The bark is mined with a pickaxe, slowly while the {@link LivingNodeEntity node} guarding it is whole; breaking
 * that node (an entity clinging to the bark) lets out a breeze or two and softens its share of the bark ({@link NodeRelease}).
 *
 * The shapes come from a seed ({@link LivingTreeShape}). Place one with
 * {@code /frostbound livingtree place [seed] [pos]} ({@link LivingTreeCommands}); no world generation yet.
 * Balance numbers are in {@code livingTrees} in the config.
 */
public final class LivingTrees {
	// Hardness is fixed when blocks are registered, so barkHardness needs a restart.
	public static final Block LIVING_BARK = Registry.register(Registries.BLOCK, Frostbound.id("living_bark"),
			new LivingBarkBlock(AbstractBlock.Settings.create().mapColor(MapColor.TERRACOTTA_WHITE).instrument(NoteBlockInstrument.BASS)
					.strength(options().barkHardness, 6.0f).requiresTool().sounds(BlockSoundGroup.WOOD)));
	public static final Block LIVING_LEAVES = Registry.register(Registries.BLOCK, Frostbound.id("living_leaves"),
			new LeavesBlock(AbstractBlock.Settings.copy(Blocks.OAK_LEAVES).mapColor(MapColor.BLUE)));

	public static final EntityType<LivingNodeEntity> LIVING_NODE = Registry.register(Registries.ENTITY_TYPE, Frostbound.id("living_node"),
			EntityType.Builder.<LivingNodeEntity>create(LivingNodeEntity::new, SpawnGroup.MISC)
					.dimensions(LivingNodeEntity.HALF * 2, LivingNodeEntity.HALF * 2).maxTrackingRange(8).trackingTickInterval(20)
					.makeFireImmune().build("living_node"));

	public static final Item LIVING_BARK_ITEM = item(LIVING_BARK);
	public static final Item LIVING_LEAVES_ITEM = item(LIVING_LEAVES);

	private LivingTrees() {}

	private static Item item(Block block) {
		return Registry.register(Registries.ITEM, Registries.BLOCK.getId(block), new BlockItem(block, new Item.Settings()));
	}

	public static FrostboundConfig.LivingTreeOptions options() {
		return FrostboundConfig.get().livingTrees;
	}

	/**
	 * Builds the tree with its trunk's foot at {@code origin}, over whatever is there, only inside {@code clip}
	 * ({@link BlockBox#infinite()} for all of it; a chunk's box for world generation), and puts its nodes on the bark
	 * (each with the clip if its anchor is in it). No neighbour updates, so nothing pops off or decays while it goes up.
	 */
	public static void place(ServerWorldAccess world, BlockPos origin, LivingTreeShape shape, BlockBox clip) {
		BlockPos.Mutable at = new BlockPos.Mutable();
		shape.forEach((rel, state) -> {
			at.set(origin.getX() + rel.getX(), origin.getY() + rel.getY(), origin.getZ() + rel.getZ());
			if (clip.contains(at)) {
				world.setBlockState(at, state, Block.NOTIFY_LISTENERS);
			}
		});
		for (int i = 0; i < shape.nodes.size(); i++) {
			LivingTreeShape.Node node = shape.nodes.get(i);
			BlockPos anchor = origin.add(node.anchor());
			if (clip.contains(anchor)) {
				world.spawnEntity(LivingNodeEntity.create(world.toServerWorld(), anchor, node.normal(), i));
			}
		}
	}

	public static void init() {
		ServerTickEvents.END_WORLD_TICK.register(NodeRelease::tick);
		TreeSpawns.init();
		// A hint the first time you hit protected bark: the node is what to go for.
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
			if (world instanceof ServerWorld && !player.isSpectator() && !player.isCreative()) {
				BlockState state = world.getBlockState(pos);
				if (state.isOf(LIVING_BARK) && state.get(LivingBarkBlock.PROTECTED)) {
					player.sendMessage(Text.translatable("frostbound.living_tree.protected").formatted(Formatting.AQUA), true);
				}
			}
			return ActionResult.PASS;
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> LivingTreeCommands.register(dispatcher));
		FlammableBlockRegistry.getDefaultInstance().add(LIVING_LEAVES, 30, 60);
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.NATURAL).register(entries ->
				entries.addAfter(Materials.LIVING_WOOD_ITEM, LIVING_BARK_ITEM, LIVING_LEAVES_ITEM));
	}
}
