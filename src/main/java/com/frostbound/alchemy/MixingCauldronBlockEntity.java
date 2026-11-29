package com.frostbound.alchemy;

import com.frostbound.config.FrostboundConfig;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What's in a Mixing Cauldron: up to five potions, and whether spores have blended them. Synced to clients for the
 * liquid's colour ({@link #getRenderData}).
 */
public class MixingCauldronBlockEntity extends BlockEntity {
	public static final int MAX_POTIONS = 5;
	private static final int WATER = 0x3F76E4;

	private final List<ItemStack> potions = new ArrayList<>();
	private boolean blended;

	public MixingCauldronBlockEntity(BlockPos pos, BlockState state) {
		super(Alchemy.MIXING_CAULDRON_ENTITY, pos, state);
	}

	public List<ItemStack> potions() {
		return potions;
	}

	public boolean isBlended() {
		return blended;
	}

	public boolean isFull() {
		return potions.size() >= MAX_POTIONS;
	}

	/** Pours one potion in (not once blended, not past five). Returns whether it went in. */
	public boolean pour(ItemStack potion) {
		if (blended || isFull() || !canPour(potion)) {
			return false;
		}
		potions.add(potion.copyWithCount(1));
		changed();
		return true;
	}

	/** Drinkable potions with at least one effect go in. */
	public static boolean canPour(ItemStack stack) {
		PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
		return stack.isOf(Items.POTION) && contents != null && contents.hasEffects();
	}

	/** Takes the last potion back out (before it's blended), or EMPTY. */
	public ItemStack takeBack() {
		if (blended || potions.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack potion = potions.remove(potions.size() - 1);
		changed();
		return potion;
	}

	/** Spores to blend what's in it. */
	public int sporeCost() {
		return potions.size() * FrostboundConfig.get().alchemy.blendSporesPerPotion;
	}

	public boolean canBlend() {
		return !blended && potions.size() >= 2;
	}

	public void setBlended() {
		blended = true;
		changed();
	}

	/** Bottles the blend: the Blended Potion, and the cauldron empties. EMPTY if it isn't blended. */
	public ItemStack bottle() {
		if (!blended) {
			return ItemStack.EMPTY;
		}
		ItemStack result = blend(potions);
		potions.clear();
		blended = false;
		changed();
		return result;
	}

	/**
	 * A Blended Potion of {@code potions} (2 to 5): every effect of every potion, each lasting {@code blendKeeps} of what it
	 * did (40% for two potions, 45% three, 50% four, 55% five). An effect in more than one keeps its strongest (then its
	 * longest). Instant effects stay instant.
	 */
	public static ItemStack blend(List<ItemStack> potions) {
		double[] keeps = FrostboundConfig.get().alchemy.blendKeeps;
		int n = Math.max(2, Math.min(MAX_POTIONS, potions.size()));
		double keep = keeps[Math.min(keeps.length - 1, n - 2)];
		Map<RegistryEntry<StatusEffect>, StatusEffectInstance> effects = new LinkedHashMap<>();
		for (ItemStack potion : potions) {
			for (StatusEffectInstance effect : potion.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT).getEffects()) {
				int duration = effect.getDuration();
				if (!effect.getEffectType().value().isInstant() && !effect.isInfinite()) {
					duration = Math.max(1, (int) Math.round(duration * keep));
				}
				StatusEffectInstance scaled = new StatusEffectInstance(effect.getEffectType(), duration, effect.getAmplifier(),
						effect.isAmbient(), effect.shouldShowParticles(), effect.shouldShowIcon());
				StatusEffectInstance had = effects.get(effect.getEffectType());
				if (had == null || scaled.getAmplifier() > had.getAmplifier()
						|| (scaled.getAmplifier() == had.getAmplifier() && scaled.getDuration() > had.getDuration())) {
					effects.put(effect.getEffectType(), scaled);
				}
			}
		}
		List<StatusEffectInstance> list = new ArrayList<>(effects.values());
		ItemStack result = new ItemStack(Items.POTION);
		result.set(DataComponentTypes.POTION_CONTENTS, new PotionContentsComponent(Optional.empty(),
				Optional.of(PotionContentsComponent.getColor(list)), list));
		result.set(DataComponentTypes.CUSTOM_NAME, Text.translatable("item.frostbound.blended_potion").styled(style -> style.withItalic(false)));
		return result;
	}

	/** The liquid's colour: the potions' colours mixed (water when empty). */
	public int color() {
		if (potions.isEmpty()) {
			return WATER;
		}
		List<StatusEffectInstance> all = new ArrayList<>();
		for (ItemStack potion : potions) {
			potion.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT).getEffects().forEach(all::add);
		}
		return PotionContentsComponent.getColor(all);
	}

	@Override
	public Object getRenderData() {
		return color();
	}

	private void changed() {
		markDirty();
		if (world != null && !world.isClient) {
			BlockState state = getCachedState();
			BlockState updated = state.with(MixingCauldronBlock.LEVEL, potions.size()).with(MixingCauldronBlock.BLENDED, blended);
			world.setBlockState(pos, updated, 3);
			world.updateListeners(pos, state, updated, 3);
		}
	}

	@Override
	protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		super.readNbt(nbt, registries);
		potions.clear();
		NbtList list = nbt.getList("potions", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < list.size() && i < MAX_POTIONS; i++) {
			ItemStack.fromNbt(registries, list.getCompound(i)).ifPresent(potions::add);
		}
		blended = nbt.getBoolean("blended");
	}

	@Override
	protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		super.writeNbt(nbt, registries);
		NbtList list = new NbtList();
		for (ItemStack potion : potions) {
			list.add(potion.encode(registries));
		}
		nbt.put("potions", list);
		nbt.putBoolean("blended", blended);
	}

	@Nullable
	@Override
	public Packet<ClientPlayPacketListener> toUpdatePacket() {
		return BlockEntityUpdateS2CPacket.create(this);
	}

	@Override
	public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
		return createNbt(registries);
	}
}
