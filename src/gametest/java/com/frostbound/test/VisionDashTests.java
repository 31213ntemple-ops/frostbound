package com.frostbound.test;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.scrolls.VisionDash;
import com.frostbound.scrolls.VisionEntity;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** The ability scroll slot and the Vision Dash; and the Frostbound advancement tab. */
public class VisionDashTests implements FabricGameTest {
	private static final FrostboundConfig.VisionDashOptions OPTIONS = FrostboundConfig.get().visionDash;
	private static final net.minecraft.registry.tag.TagKey<net.minecraft.item.Item> SLOT_TAG = net.minecraft.registry.tag.TagKey.of(
			net.minecraft.registry.RegistryKeys.ITEM, net.minecraft.util.Identifier.of("trinkets", "ability/scroll"));

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void scrollGoesInTheAbilitySlot(TestContext ctx) {
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		var slots = TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory();
		check(slots.containsKey("ability") && slots.get("ability").containsKey("scroll"), "players have the ability scroll slot, have " + slots.keySet());
		check(equip(player, new ItemStack(VisionDash.SCROLL)), "the Vision Dash scroll goes in it");
		check(VisionDash.isWorn(player), "and counts as worn there");
		check(!new ItemStack(com.frostbound.alpha.MarkOfThePack.MARK_OF_THE_PACK).isIn(SLOT_TAG), "a necklace doesn't go in the scroll slot");
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 40)
	public void visionDashMovesAndLeavesAVision(TestContext ctx) {
		ServerWorld world = ctx.getWorld();
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		BlockPos base = ctx.getAbsolutePos(new BlockPos(1, 6, 1));
		player.refreshPositionAndAngles(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, -90.0f, 0.0f); // facing east (+x)
		player.setOnGround(false);
		check(VisionDash.dash(player) == null, "no scroll, no dash");
		equip(player, new ItemStack(VisionDash.SCROLL));
		player.setOnGround(true);
		check(VisionDash.dash(player) == null, "not from the ground");
		player.setOnGround(false);

		ZombieEntity zombie = ctx.spawnEntity(EntityType.ZOMBIE, 1, 2, 4);
		zombie.setPersistent();
		zombie.setTarget(player);
		Vec3d start = player.getPos();
		VisionEntity vision = VisionDash.dash(player);
		check(vision != null, "a dash in mid-air with the scroll on");
		check(Math.abs(player.getX() - start.x - OPTIONS.distance) < 0.01 && Math.abs(player.getZ() - start.z) < 0.01,
				"it goes 4 blocks the way you look, went " + player.getPos().subtract(start));
		check(vision.getPos().distanceTo(start) < 0.01 && vision.getMaxHealth() == 1.0f, "the vision stays where you were, with 1 health");
		check(zombie.getTarget() == vision, "and draws the zombie off you");
		check(VisionDash.isInvulnerable(player) && !player.damage(world.getDamageSources().generic(), 5.0f), "you're invulnerable for a moment");
		check(VisionDash.cooldownLeft(player) == Math.round(OPTIONS.cooldownSeconds * 20), "then it recharges for 6 s");
		check(VisionDash.dash(player) == null, "no second dash while it recharges");

		player.setAttached(VisionDash.READY_AT, 0L);
		VisionEntity second = VisionDash.dash(player);
		check(second != null && !vision.isAlive() && VisionDash.visionOf(world, player) == second, "a new dash takes the old vision away");

		// A wall stops the dash short.
		player.setAttached(VisionDash.READY_AT, 0L);
		BlockPos wall = player.getBlockPos().east(2);
		world.setBlockState(wall, Blocks.STONE.getDefaultState());
		world.setBlockState(wall.up(), Blocks.STONE.getDefaultState());
		double before = player.getX();
		VisionDash.dash(player);
		check(player.getX() - before < 2.0, "a wall stops it short, went " + (player.getX() - before));
		world.setBlockState(wall, Blocks.AIR.getDefaultState());
		world.setBlockState(wall.up(), Blocks.AIR.getDefaultState());

		ctx.runAtTick(OPTIONS.invulnerableTicks + 2, () -> {
			check(!VisionDash.isInvulnerable(player), "the invulnerability is brief");
			zombie.discard();
			VisionEntity left = VisionDash.visionOf(world, player);
			if (left != null) {
				left.discard();
			}
			ctx.complete();
		});
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void visionDiesInOneHitAndIgnoresBosses(TestContext ctx) {
		VisionEntity vision = ctx.spawnEntity(VisionDash.VISION, 1, 2, 1);
		check(!vision.shouldSave(), "a vision is never saved");
		vision.damage(ctx.getWorld().getDamageSources().generic(), 1.0f);
		check(vision.isDead(), "one hit and it's gone");
		VisionEntity other = ctx.spawnEntity(VisionDash.VISION, 1, 2, 1);
		var alpha = ctx.spawnEntity(com.frostbound.alpha.AlphaWolves.ALPHA_WOLF, 3, 2, 1);
		other.lure(ctx.getWorld(), 8);
		check(alpha.getTarget() != other, "bosses don't fall for it");
		alpha.discard();
		other.discard();
		ctx.complete();
	}

	@GameTest(templateName = EMPTY_STRUCTURE)
	public void frostboundAdvancementTab(TestContext ctx) {
		var loader = ctx.getWorld().getServer().getAdvancementLoader();
		AdvancementEntry root = loader.get(Frostbound.id("frostbound/root"));
		check(root != null && root.value().display().isPresent() && root.value().parent().isEmpty(), "the Frostbound tab has a root");
		check(root.value().display().get().getBackground().isPresent(), "with a background");
		String[] line = {"wayward_spores", "enter", "mushroom_sample", "nether_ruin", "luminescence", "fireglade", "savanna_bow", "shatter", "mushroom_tools",
				"fungi_milestone", "vision_dash", "wither_mage", "warband", "fungal_harvest", "nether_blade", "alchemy_station", "distill", "blend", "blend_five"};
		for (String name : line) {
			AdvancementEntry entry = loader.get(Frostbound.id("frostbound/dry_caves/" + name));
			check(entry != null, "the Dry Forested Caves line has " + name);
			check(entry.value().parent().isPresent(), name + " hangs off the line");
		}
		ServerPlayerEntity player = ImbuementTests.serverPlayer(ctx);
		AdvancementEntry dash = loader.get(Frostbound.id("frostbound/dry_caves/vision_dash"));
		FrostboundEvents.trigger(player, FrostboundEvents.VISION_DASH);
		check(player.getAdvancementTracker().getProgress(dash).isDone(), "the frostbound:event trigger grants it");
		ctx.complete();
	}

	static boolean equip(ServerPlayerEntity player, ItemStack stack) {
		TrinketInventory slot = TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory().get("ability").get("scroll");
		if (!stack.isIn(SLOT_TAG)) {
			return false;
		}
		slot.setStack(0, stack);
		return true;
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestException(message);
		}
	}
}
