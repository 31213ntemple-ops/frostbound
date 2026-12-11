package com.frostbound.locators;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/**
 * The Wayward Spores: a clump of mushrooms bound in copper round a spider eye, that grows the nearer the Dry Forested
 * Caves are ({@link #stage}, kept on the stack as {@link Locators#SPORE_GROWTH} so the model shows it) and shrinks
 * again further away. Only x and z count, so standing over a cave is like standing in it. Used on podzol, it grows a
 * tendril out of the ground that reaches towards the nearest cave ({@link SporeTendril}).
 */
public class WaywardSporesItem extends Item {
	/** Growth stages: 0 (dormant: no cave in range) to {@link #MAX_STAGE} (over a cave). */
	public static final int MAX_STAGE = 5;

	public WaywardSporesItem(Settings settings) {
		super(settings);
	}

	/** The stage for a cave this far away (blocks; infinite for none): see {@code sporeStageDistances}. */
	public static int stage(double distance) {
		int[] stages = Locators.options().sporeStageDistances;
		int stage = 0;
		for (int i = 0; i < stages.length && i < MAX_STAGE; i++) {
			if (distance <= stages[i]) {
				stage = i + 1;
			}
		}
		return stage;
	}

	public static int growth(ItemStack stack) {
		return stack.getOrDefault(Locators.SPORE_GROWTH, 0);
	}

	@Override
	public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
		if (!(world instanceof ServerWorld server) || !(entity instanceof PlayerEntity) || (entity.age + slot) % 20 != 0) {
			return;
		}
		DryCaveFinder.Lookup lookup = DryCaveFinder.of(server).lookup(entity.getBlockX(), entity.getBlockZ());
		if (!lookup.complete() && !lookup.found()) {
			return; // still looking: keep the stage it has
		}
		int stage = stage(lookup.distance());
		if (stage != growth(stack)) {
			stack.set(Locators.SPORE_GROWTH, stage);
		}
	}

	@Override
	public ActionResult useOnBlock(ItemUsageContext context) {
		World world = context.getWorld();
		BlockPos pos = context.getBlockPos();
		if (!world.getBlockState(pos).isOf(Blocks.PODZOL) || context.getSide() == Direction.DOWN) {
			return ActionResult.PASS;
		}
		PlayerEntity player = context.getPlayer();
		if (world instanceof ServerWorld server) {
			if (player != null) {
				player.getItemCooldownManager().set(this, Locators.options().tendrilCooldownTicks);
			}
			server.playSound(null, pos, SoundEvents.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.BLOCKS, 1.0f, 0.6f);
			server.spawnParticles(ParticleTypes.MYCELIUM, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 12, 0.3, 0.02, 0.3, 0.0);
			DryCaveFinder.of(server).find(pos.getX(), pos.getZ()).thenAcceptAsync(lookup -> {
				if (!world.getBlockState(pos).isOf(Blocks.PODZOL)) {
					return;
				}
				if (lookup.found()) {
					SporeTendril.start(server, pos, lookup.nearest());
				} else {
					SporeTendril.wilt(server, pos);
					if (player != null) {
						player.sendMessage(Text.translatable("item.frostbound.wayward_spores.nothing").formatted(Formatting.GRAY), true);
					}
				}
			}, server.getServer());
		}
		return ActionResult.success(world.isClient);
	}

	@Override
	public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
		return false;
	}
}
