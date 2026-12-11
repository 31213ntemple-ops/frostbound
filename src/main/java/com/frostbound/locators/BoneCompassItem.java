package com.frostbound.locators;

import com.frostbound.alpha.den.ClearedDens;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Unit;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.World;

import java.util.Optional;

/**
 * The Bone Compass: points to the nearest wolf den whose Alpha still lives. Its den is set once, when it's crafted
 * (or first held, if it came some other way): {@link DenSearch} looks for it from where the crafter stands, and the
 * compass spins until it's found. It gnaws at whoever holds it ({@code compassDamage} every
 * {@code compassDamageIntervalTicks}, ignoring armour), and crumbles to bone dust once its den is cleared.
 */
public class BoneCompassItem extends Item {
	public BoneCompassItem(Settings settings) {
		super(settings);
	}

	@Override
	public void onCraftByPlayer(ItemStack stack, World world, PlayerEntity player) {
		super.onCraftByPlayer(stack, world, player);
		// Start looking right away, from where it was made.
		if (world instanceof ServerWorld server && stack.get(Locators.DEN_TARGET) == null) {
			DenSearch.poll(server, player.getUuid(), player.getBlockPos());
		}
	}

	@Override
	public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
		if (!(world instanceof ServerWorld server) || !(entity instanceof PlayerEntity player)) {
			return;
		}
		GlobalPos target = stack.get(Locators.DEN_TARGET);
		if (target == null) {
			bind(stack, server, player);
		} else if (isCleared(server, target)) {
			crumble(stack, server, player);
			return;
		}
		boolean held = player.getMainHandStack() == stack || player.getOffHandStack() == stack;
		int interval = Math.max(1, Locators.options().compassDamageIntervalTicks);
		if (held && player.age % interval == 0 && Locators.options().compassDamage > 0) {
			player.damage(server.getDamageSources().create(Locators.BONE_COMPASS_DAMAGE), Locators.options().compassDamage);
		}
	}

	/** Takes the den its search found (or marks it lost, and looks again later). */
	private static void bind(ItemStack stack, ServerWorld world, PlayerEntity player) {
		Optional<Optional<BlockPos>> result = DenSearch.poll(world, player.getUuid(), player.getBlockPos());
		if (result.isEmpty()) {
			return;
		}
		if (result.get().isPresent()) {
			stack.set(Locators.DEN_TARGET, GlobalPos.create(world.getRegistryKey(), result.get().get()));
			stack.remove(Locators.DEN_LOST);
			DenSearch.forget(player.getUuid());
			world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_SKELETON_AMBIENT, SoundCategory.PLAYERS, 0.6f, 0.7f);
		} else if (!stack.contains(Locators.DEN_LOST)) {
			stack.set(Locators.DEN_LOST, Unit.INSTANCE);
		}
	}

	static boolean isCleared(ServerWorld world, GlobalPos target) {
		ServerWorld denWorld = world.getServer().getWorld(target.dimension());
		return denWorld != null && ClearedDens.get(denWorld).isCleared(target.pos());
	}

	/** Its den is cleared: it falls apart in the holder's hands. */
	static void crumble(ItemStack stack, ServerWorld world, PlayerEntity player) {
		ItemStack shown = stack.copy();
		stack.setCount(0);
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_BONE_BLOCK_BREAK, SoundCategory.PLAYERS, 1.0f, 0.6f);
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_SKELETON_DEATH, SoundCategory.PLAYERS, 0.5f, 1.4f);
		world.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, shown), player.getX(), player.getBodyY(0.6), player.getZ(),
				16, 0.25, 0.25, 0.25, 0.08);
		world.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.BONE_MEAL)), player.getX(), player.getBodyY(0.6),
				player.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
		player.sendMessage(Text.translatable("item.frostbound.bone_compass.crumbled").formatted(Formatting.GRAY), true);
	}

	@Override
	public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
		return false;
	}
}
