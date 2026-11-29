package com.frostbound.alchemy;

import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.mushrooms.GiantMushrooms;
import com.frostbound.mushrooms.Spores;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.BrewingRecipeRegistry;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The Distillation Machine's menu. A 3×3 grid: the centre takes one brewing ingredient (the concentrate's base), each of
 * the eight slots round it a modifier, {@code redstonePerSlot} (12) redstone for +30 s or {@code luminescencePerSlot} (6)
 * Luminescence for +12.5% strength. The side slot takes Mushroom Samples: 3, 6, 9, 12, 18, 24, 30 or 42 of them for 1 to
 * 8 modifier slots used ({@code sampleCosts}). Taking the concentrate from the result slot uses all that up, plus
 * {@code sporeBase} × {@code sporeGrowth}^slots spores (50 × 1.2^n, rounded up) from the player's count. The screen
 * shows the player's spores and the cost.
 *
 * Slots: 0 result, 1–9 grid (row by row, 5 is the centre), 10 samples, 11–37 inventory, 38–46 hotbar.
 */
public class DistillationScreenHandler extends ScreenHandler {
	public static final int RESULT = 0;
	public static final int GRID_START = 1;
	public static final int CENTER = 4;
	public static final int CENTER_SLOT = GRID_START + CENTER;
	public static final int SAMPLES = 10;
	private static final int INVENTORY_START = 11;
	private static final int HOTBAR_START = 38;
	private static final int END = 47;

	/** Layout (keep in step with tools/CaveGearTextures.java and DistillationScreen). */
	public static final int CENTER_X = 44, CENTER_Y = 38, GRID_PITCH = 20;
	public static final int SAMPLES_X = 98, SAMPLES_Y = 58;
	public static final int RESULT_X = 134, RESULT_Y = 38;
	public static final int INVENTORY_Y = 104;

	private final SimpleInventory grid = new SimpleInventory(10);
	private final CraftingResultInventory result = new CraftingResultInventory();
	private final ScreenHandlerContext context;
	private final PlayerEntity player;

	/** Client side. */
	public DistillationScreenHandler(int syncId, PlayerInventory playerInventory) {
		this(syncId, playerInventory, ScreenHandlerContext.EMPTY);
	}

	public DistillationScreenHandler(int syncId, PlayerInventory playerInventory, ScreenHandlerContext context) {
		super(Alchemy.DISTILLATION_SCREEN, syncId);
		this.context = context;
		this.player = playerInventory.player;
		grid.addListener(this::onContentChanged);

		addSlot(new ResultSlot(RESULT_X, RESULT_Y));
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int index = col + row * 3;
				int x = CENTER_X + (col - 1) * GRID_PITCH;
				int y = CENTER_Y + (row - 1) * GRID_PITCH;
				addSlot(index == CENTER ? new BaseSlot(x, y) : new ModifierSlot(index, x, y));
			}
		}
		addSlot(new Slot(grid, 9, SAMPLES_X, SAMPLES_Y) {
			@Override
			public boolean canInsert(ItemStack stack) {
				return stack.isOf(GiantMushrooms.MUSHROOM_SAMPLE);
			}
		});
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
			}
		}
		for (int col = 0; col < 9; col++) {
			addSlot(new Slot(playerInventory, col, 8 + col * 18, INVENTORY_Y + 58));
		}
	}

	// ---- The recipe ----

	/** What the grid holds, worked out: the base, the slots used of each kind, and what it all costs. */
	public record Plan(ItemStack base, int redstoneSlots, int luminescenceSlots, int samplesNeeded, int sporesNeeded) {
		public int slotsUsed() {
			return redstoneSlots + luminescenceSlots;
		}
	}

	/** Spores a concentrate with {@code slots} modifier slots costs: 50 × 1.2^slots, rounded up. */
	public static int sporeCost(int slots) {
		FrostboundConfig.AlchemyOptions c = FrostboundConfig.get().alchemy;
		return (int) Math.ceil(c.sporeBase * Math.pow(c.sporeGrowth, slots) - 1.0e-9);
	}

	/** Mushroom Samples needed for {@code slots} (1–8) modifier slots. */
	public static int samplesNeeded(int slots) {
		int[] costs = FrostboundConfig.get().alchemy.sampleCosts;
		return slots <= 0 ? 0 : costs[Math.min(slots, costs.length) - 1];
	}

	/**
	 * The plan for a base and eight modifier stacks, or null if they make nothing: no brewing ingredient in the centre (or
	 * a concentrate), a modifier slot with anything but redstone or Luminescence or too little of it, or no modifiers.
	 */
	public static Plan plan(BrewingRecipeRegistry brewing, ItemStack base, List<ItemStack> ring) {
		FrostboundConfig.AlchemyOptions c = FrostboundConfig.get().alchemy;
		if (base.isEmpty() || Concentrate.isConcentrate(base) || !brewing.isValidIngredient(base)) {
			return null;
		}
		int redstone = 0, luminescence = 0;
		for (ItemStack stack : ring) {
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.isOf(Items.REDSTONE) && stack.getCount() >= c.redstonePerSlot) {
				redstone++;
			} else if (stack.isOf(Alchemy.LUMINESCENCE) && stack.getCount() >= c.luminescencePerSlot) {
				luminescence++;
			} else {
				return null;
			}
		}
		int slots = redstone + luminescence;
		if (slots == 0) {
			return null;
		}
		return new Plan(base, redstone, luminescence, samplesNeeded(slots), sporeCost(slots));
	}

	/** The concentrate a plan makes. */
	public static ItemStack craft(Plan plan) {
		return Concentrate.stack(plan.base().getItem(), plan.redstoneSlots(), plan.luminescenceSlots());
	}

	private List<ItemStack> ring() {
		List<ItemStack> ring = new ArrayList<>(8);
		for (int i = 0; i < 9; i++) {
			if (i != CENTER) {
				ring.add(grid.getStack(i));
			}
		}
		return ring;
	}

	/** The current plan (either side; the client's brewing registry is its world's). */
	public Plan currentPlan() {
		World world = player.getWorld();
		return plan(world.getBrewingRecipeRegistry(), grid.getStack(CENTER), ring());
	}

	/** Whether the player has the samples and spores the plan needs. */
	public boolean canAfford(Plan plan) {
		return plan != null && grid.getStack(9).getCount() >= plan.samplesNeeded() && (player.isCreative() || spores() >= plan.sporesNeeded());
	}

	/** The player's spores (the client's own count on the client). */
	public int spores() {
		return player.getWorld().isClient ? Spores.ClientState.count : Spores.get(player);
	}

	@Override
	public void onContentChanged(Inventory inventory) {
		context.run((world, pos) -> {
			Plan plan = currentPlan();
			result.setStack(0, canAfford(plan) ? craft(plan) : ItemStack.EMPTY);
			sendContentUpdates();
		});
	}

	@Override
	public void onClosed(PlayerEntity player) {
		super.onClosed(player);
		context.run((world, pos) -> dropInventory(player, grid));
	}

	@Override
	public boolean canUse(PlayerEntity player) {
		return canUse(context, player, Alchemy.DISTILLATION_MACHINE);
	}

	@Override
	public boolean canInsertIntoSlot(ItemStack stack, Slot slot) {
		return slot.inventory != result && super.canInsertIntoSlot(stack, slot);
	}

	@Override
	public ItemStack quickMove(PlayerEntity player, int index) {
		Slot slot = slots.get(index);
		if (slot == null || !slot.hasStack()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getStack();
		ItemStack original = stack.copy();
		if (index == RESULT) {
			if (!insertItem(stack, INVENTORY_START, END, true)) {
				return ItemStack.EMPTY;
			}
			slot.onQuickTransfer(stack, original);
		} else if (index >= INVENTORY_START) {
			boolean moved;
			if (stack.isOf(GiantMushrooms.MUSHROOM_SAMPLE)) {
				moved = insertItem(stack, SAMPLES, SAMPLES + 1, false);
			} else if (stack.isOf(Items.REDSTONE) || stack.isOf(Alchemy.LUMINESCENCE)) {
				moved = insertItem(stack, GRID_START, CENTER_SLOT, false) || insertItem(stack, CENTER_SLOT + 1, SAMPLES, false);
			} else {
				moved = insertItem(stack, CENTER_SLOT, CENTER_SLOT + 1, false);
			}
			if (!moved && (index < HOTBAR_START ? !insertItem(stack, HOTBAR_START, END, false) : !insertItem(stack, INVENTORY_START, HOTBAR_START, false))) {
				return ItemStack.EMPTY;
			}
		} else if (!insertItem(stack, INVENTORY_START, END, false)) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setStack(ItemStack.EMPTY);
		} else {
			slot.markDirty();
		}
		if (stack.getCount() == original.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTakeItem(player, stack);
		return original;
	}

	/** The centre: one brewing ingredient. */
	private class BaseSlot extends Slot {
		BaseSlot(int x, int y) {
			super(grid, CENTER, x, y);
		}

		@Override
		public boolean canInsert(ItemStack stack) {
			return !Concentrate.isConcentrate(stack) && player.getWorld().getBrewingRecipeRegistry().isValidIngredient(stack);
		}
	}

	/** A modifier slot: redstone or Luminescence. */
	private class ModifierSlot extends Slot {
		ModifierSlot(int index, int x, int y) {
			super(grid, index, x, y);
		}

		@Override
		public boolean canInsert(ItemStack stack) {
			return stack.isOf(Items.REDSTONE) || stack.isOf(Alchemy.LUMINESCENCE);
		}
	}

	/** Shows the concentrate; taking it uses up the base, the modifiers, the samples and the spores. */
	private class ResultSlot extends Slot {
		ResultSlot(int x, int y) {
			super(result, 0, x, y);
		}

		@Override
		public boolean canInsert(ItemStack stack) {
			return false;
		}

		@Override
		public boolean canTakeItems(PlayerEntity playerEntity) {
			return canAfford(currentPlan());
		}

		@Override
		public void onTakeItem(PlayerEntity taker, ItemStack stack) {
			Plan plan = currentPlan();
			if (plan != null) {
				FrostboundConfig.AlchemyOptions c = FrostboundConfig.get().alchemy;
				grid.removeStack(CENTER, 1);
				for (int i = 0; i < 9; i++) {
					ItemStack modifier = grid.getStack(i);
					if (i != CENTER && !modifier.isEmpty()) {
						grid.removeStack(i, modifier.isOf(Items.REDSTONE) ? c.redstonePerSlot : c.luminescencePerSlot);
					}
				}
				grid.removeStack(9, plan.samplesNeeded());
				if (!taker.getWorld().isClient && !taker.isCreative()) {
					Spores.set(taker, Spores.get(taker) - plan.sporesNeeded());
				}
				if (taker instanceof ServerPlayerEntity serverPlayer) {
					FrostboundEvents.trigger(serverPlayer, FrostboundEvents.DISTILL);
				}
				context.run((world, pos) -> {
					world.playSound(null, pos, SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 1.0f, 1.2f);
					world.playSound(null, pos, SoundEvents.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundCategory.BLOCKS, 0.8f, 1.4f);
					if (world instanceof ServerWorld server) {
						server.spawnParticles(ParticleTypes.EFFECT, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 12, 0.25, 0.2, 0.25, 0.02);
					}
				});
			}
			super.onTakeItem(taker, stack);
			onContentChanged(grid);
		}
	}
}
