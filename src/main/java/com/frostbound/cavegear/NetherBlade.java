package com.frostbound.cavegear;

import com.frostbound.Frostbound;
import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.mobs.FrozenMob;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.FluidDrainable;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.UnbreakableComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Nether Blade: a sword whose base is unbreakable but which runs on lava. Empty it's only a hilt; with charges a
 * flame burns out of it as the blade (the item model's {@code frostbound:fueled} predicate). Right-click a lava source with it, or
 * craft it with a lava bucket, for 64 charges (128 at most; the bar under it shows them).
 *
 * <ul>
 *   <li>Against mobs that aren't Frozen: 4 attack damage, and half the hits use a charge.</li>
 *   <li>Against Frozen mobs: 8 attack damage and they burn as with Fire Aspect III; each hit uses 2 charges (4 on a
 *   Frozen boss, the tag {@code frostbound:bosses}).</li>
 *   <li>With no charges it's a cold lump of brick: 1 attack damage.</li>
 * </ul>
 */
public final class NetherBlade {
	/** Items that are Nether Blades (the passive's tag). */
	public static final TagKey<Item> ITEMS = TagKey.of(RegistryKeys.ITEM, Frostbound.id("nether_blade"));
	private static final int BAR_COLOR = 0xFF7A1C;

	/** Never wears out (it's unbreakable); the damage is set on the item. */
	private static final ToolMaterial MATERIAL = new ToolMaterial() {
		@Override public int getDurability() { return 1; }
		@Override public float getMiningSpeedMultiplier() { return 1.5f; }
		@Override public float getAttackDamage() { return 0.0f; }
		@Override public TagKey<Block> getInverseTag() { return BlockTags.INCORRECT_FOR_IRON_TOOL; }
		@Override public int getEnchantability() { return 10; }
		@Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
	};

	public static final Item NETHER_BLADE = Registry.register(Registries.ITEM, Frostbound.id("nether_blade"), new BladeItem(new Item.Settings()
			.rarity(Rarity.UNCOMMON)
			.fireproof()
			.component(DataComponentTypes.UNBREAKABLE, new UnbreakableComponent(true))
			.component(CaveGear.LAVA_CHARGES, 0)
			.attributeModifiers(AttributeModifiersComponent.builder()
					.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID,
							options().damage - 1.0, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
					.add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(Item.BASE_ATTACK_SPEED_MODIFIER_ID,
							-2.4, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
					.build())));

	public static final Passive PASSIVE = Passives.register(new Passive("molten_edge", Formatting.RED, ITEMS, () -> {
		FrostboundConfig.NetherBladeOptions c = options();
		return new Object[] {Passive.number(c.frozenDamage), c.frozenCharges, c.frozenBossCharges, Passive.number(c.chargeChance * 100),
				c.lavaCharges, c.maxCharges, Passive.number(c.emptyDamage)};
	}));

	private NetherBlade() {}

	static FrostboundConfig.NetherBladeOptions options() {
		return FrostboundConfig.get().caveGear.netherBlade;
	}

	public static int charges(ItemStack stack) {
		return stack.getOrDefault(CaveGear.LAVA_CHARGES, 0);
	}

	public static void setCharges(ItemStack stack, int charges) {
		stack.set(CaveGear.LAVA_CHARGES, MathHelper.clamp(charges, 0, options().maxCharges));
	}

	/** Whether {@code target} counts as a Frozen boss (more charges a hit). */
	public static boolean isBoss(Entity target) {
		return target.getType().isIn(CaveGear.BOSSES);
	}

	/** Charges a hit on {@code target} costs at most: 2 (4 on a boss) if it's Frozen, else 1 (half the time). */
	public static int hitCost(Entity target) {
		FrostboundConfig.NetherBladeOptions c = options();
		return FrozenMob.isFrozen(target) ? (isBoss(target) ? c.frozenBossCharges : c.frozenCharges) : 1;
	}

	public static class BladeItem extends SwordItem {
		public BladeItem(Settings settings) {
			super(MATERIAL, settings);
		}

		/** 8 against a Frozen mob (with charges), 1 with none, else the item's 4. */
		@Override
		public float getBonusAttackDamage(Entity target, float baseAttackDamage, DamageSource damageSource) {
			ItemStack stack = damageSource.getWeaponStack();
			if (stack == null || !stack.isOf(this)) {
				return 0.0f;
			}
			FrostboundConfig.NetherBladeOptions c = options();
			if (charges(stack) <= 0) {
				return (float) (c.emptyDamage - c.damage);
			}
			return FrozenMob.isFrozen(target) ? (float) (c.frozenDamage - c.damage) : 0.0f;
		}

		@Override
		public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
			int charges = charges(stack);
			if (charges <= 0 || attacker.getWorld().isClient) {
				return true;
			}
			FrostboundConfig.NetherBladeOptions c = options();
			if (FrozenMob.isFrozen(target)) {
				setCharges(stack, charges - hitCost(target));
				target.setOnFireFor(c.frozenFireSeconds);
				if (attacker.getWorld() instanceof ServerWorld world) {
					world.spawnParticles(ParticleTypes.LAVA, target.getX(), target.getBodyY(0.6), target.getZ(), 4, 0.3, 0.3, 0.3, 0.0);
				}
			} else if (attacker.getRandom().nextDouble() < c.chargeChance) {
				setCharges(stack, charges - 1);
			}
			if (charges(stack) == 0) {
				attacker.getWorld().playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), SoundEvents.BLOCK_FIRE_EXTINGUISH,
						SoundCategory.PLAYERS, 0.6f, 1.4f);
			}
			return true;
		}

		/** Right-click a lava source: it drinks it in (the source is used up) for {@code lavaCharges}. */
		@Override
		public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
			ItemStack stack = user.getStackInHand(hand);
			if (charges(stack) >= options().maxCharges) {
				return TypedActionResult.pass(stack);
			}
			BlockHitResult hit = raycast(world, user, RaycastContext.FluidHandling.SOURCE_ONLY);
			if (hit.getType() != HitResult.Type.BLOCK) {
				return TypedActionResult.pass(stack);
			}
			BlockPos pos = hit.getBlockPos();
			FluidState fluid = world.getFluidState(pos);
			BlockState state = world.getBlockState(pos);
			if (!fluid.isIn(FluidTags.LAVA) || !fluid.isStill() || !(state.getBlock() instanceof FluidDrainable drainable)
					|| !world.canPlayerModifyAt(user, pos)) {
				return TypedActionResult.pass(stack);
			}
			if (!world.isClient) {
				if (drainable.tryDrainFluid(user, world, pos, state).isEmpty()) {
					return TypedActionResult.fail(stack);
				}
				fuel(stack, user);
				world.playSound(null, pos, SoundEvents.ITEM_BUCKET_FILL_LAVA, SoundCategory.PLAYERS, 1.0f, 0.8f);
			}
			return TypedActionResult.success(stack, world.isClient);
		}

		@Override
		public boolean isItemBarVisible(ItemStack stack) {
			return true;
		}

		@Override
		public int getItemBarStep(ItemStack stack) {
			return Math.round(13.0f * charges(stack) / Math.max(1, options().maxCharges));
		}

		@Override
		public int getItemBarColor(ItemStack stack) {
			return BAR_COLOR;
		}

		@Override
		public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
			tooltip.add(Text.translatable("item.frostbound.nether_blade.charges", charges(stack), options().maxCharges)
					.formatted(charges(stack) > 0 ? Formatting.GOLD : Formatting.DARK_GRAY));
		}

		/** Taking a fuelled blade out of the crafting grid counts for the advancement. */
		@Override
		public void onCraftByPlayer(ItemStack stack, World world, PlayerEntity player) {
			if (charges(stack) > 0 && player instanceof ServerPlayerEntity serverPlayer) {
				FrostboundEvents.trigger(serverPlayer, FrostboundEvents.FUEL_NETHER_BLADE);
			}
		}
	}

	/** Adds a source's (or a bucket's) worth of charges. */
	public static void fuel(ItemStack stack, PlayerEntity player) {
		setCharges(stack, charges(stack) + options().lavaCharges);
		if (player instanceof ServerPlayerEntity serverPlayer) {
			FrostboundEvents.trigger(serverPlayer, FrostboundEvents.FUEL_NETHER_BLADE);
		}
	}

	/** A Nether Blade (not full) and a lava bucket anywhere in the grid: the blade with 64 more charges, and the bucket back. */
	public static class FuelRecipe extends SpecialCraftingRecipe {
		public FuelRecipe(CraftingRecipeCategory category) {
			super(category);
		}

		@Override
		public boolean matches(CraftingRecipeInput input, World world) {
			ItemStack blade = ItemStack.EMPTY;
			int buckets = 0;
			for (int i = 0; i < input.getSize(); i++) {
				ItemStack stack = input.getStackInSlot(i);
				if (stack.isEmpty()) {
					continue;
				}
				if (stack.isOf(NETHER_BLADE) && blade.isEmpty()) {
					blade = stack;
				} else if (stack.isOf(Items.LAVA_BUCKET)) {
					buckets++;
				} else {
					return false;
				}
			}
			return !blade.isEmpty() && buckets == 1 && charges(blade) < options().maxCharges;
		}

		@Override
		public ItemStack craft(CraftingRecipeInput input, RegistryWrapper.WrapperLookup lookup) {
			for (int i = 0; i < input.getSize(); i++) {
				ItemStack stack = input.getStackInSlot(i);
				if (stack.isOf(NETHER_BLADE)) {
					ItemStack fuelled = stack.copyWithCount(1);
					setCharges(fuelled, charges(stack) + options().lavaCharges);
					return fuelled;
				}
			}
			return ItemStack.EMPTY;
		}

		@Override
		public boolean fits(int width, int height) {
			return width * height >= 2;
		}

		@Override
		public RecipeSerializer<?> getSerializer() {
			return CaveGear.NETHER_BLADE_FUELING;
		}
	}
}
