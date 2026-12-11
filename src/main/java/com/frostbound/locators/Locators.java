package com.frostbound.locators;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.passives.Passive;
import com.frostbound.passives.Passives;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.component.ComponentType;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Rarity;
import net.minecraft.util.Unit;
import net.minecraft.util.dynamic.Codecs;
import net.minecraft.util.math.GlobalPos;

/**
 * Items that lead the way, so finding a place is a short journey rather than wandering about:
 *
 * <ul>
 *   <li><b>Wayward Spores</b> ({@link WaywardSporesItem}): grow as the Dry Forested Caves near, and grow a tendril out
 *   of podzol that reaches towards them ({@link SporeTendril}). The caves are found by {@link DryCaveFinder}.</li>
 *   <li><b>Bone Compass</b> ({@link BoneCompassItem}): points at the nearest wolf den whose Alpha still lives
 *   ({@link DenSearch}), gnaws at its holder, and crumbles once that den is cleared.</li>
 * </ul>
 * Bosses and mini bosses each get one of these; a new one joins this package. Balance in {@code locators}.
 */
public final class Locators {
	public static final ComponentType<Integer> SPORE_GROWTH = Registry.register(Registries.DATA_COMPONENT_TYPE, Frostbound.id("spore_growth"),
			ComponentType.<Integer>builder().codec(Codecs.rangedInt(0, WaywardSporesItem.MAX_STAGE)).packetCodec(PacketCodecs.VAR_INT).build());
	/** The den a Bone Compass is bound to (its middle; y doesn't matter). */
	public static final ComponentType<GlobalPos> DEN_TARGET = Registry.register(Registries.DATA_COMPONENT_TYPE, Frostbound.id("den_target"),
			ComponentType.<GlobalPos>builder().codec(GlobalPos.CODEC).packetCodec(GlobalPos.PACKET_CODEC).build());
	/** A Bone Compass whose search found no den in reach (it looks again now and then). */
	public static final ComponentType<Unit> DEN_LOST = Registry.register(Registries.DATA_COMPONENT_TYPE, Frostbound.id("den_lost"),
			ComponentType.<Unit>builder().codec(Unit.CODEC).packetCodec(PacketCodec.unit(Unit.INSTANCE)).build());

	public static final Item WAYWARD_SPORES = Registry.register(Registries.ITEM, Frostbound.id("wayward_spores"),
			new WaywardSporesItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON).component(SPORE_GROWTH, 0)));
	public static final Item BONE_COMPASS = Registry.register(Registries.ITEM, Frostbound.id("bone_compass"),
			new BoneCompassItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));

	public static final RegistryKey<DamageType> BONE_COMPASS_DAMAGE = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, Frostbound.id("bone_compass"));

	public static final TagKey<Item> WAYWARD = TagKey.of(RegistryKeys.ITEM, Frostbound.id("wayward"));
	public static final TagKey<Item> BONE_HUNGER = TagKey.of(RegistryKeys.ITEM, Frostbound.id("bone_hunger"));

	/** Wayward: what the spores do, and how grown they are right now (bold, in the stage's colour). */
	public static final Passive WAYWARD_PASSIVE = Passives.register(new Passive("wayward", Formatting.GREEN,
			stack -> stack.isIn(WAYWARD), stack -> new Object[] {Passive.number(options().sporeRange), stageName(WaywardSporesItem.growth(stack))}));

	/** Bone Hunger: where it points, what it costs to hold, and whether it's bound to a den yet. */
	public static final Passive BONE_HUNGER_PASSIVE = Passives.register(new Passive("bone_hunger", Formatting.RED,
			stack -> stack.isIn(BONE_HUNGER), stack -> new Object[] {
					Passive.number(options().compassDamage / 2.0), Passive.number(options().compassDamageIntervalTicks / 20.0), compassState(stack)}));

	private Locators() {}

	public static FrostboundConfig.LocatorOptions options() {
		return FrostboundConfig.get().locators;
	}

	/** "Dormant" ... "Bursting": the spores' stage, bold, greener as they grow. */
	public static Text stageName(int stage) {
		Formatting[] colours = {Formatting.DARK_GRAY, Formatting.GRAY, Formatting.YELLOW, Formatting.GOLD, Formatting.RED, Formatting.DARK_RED};
		int s = Math.max(0, Math.min(WaywardSporesItem.MAX_STAGE, stage));
		return Text.translatable("item.frostbound.wayward_spores.stage." + s).formatted(Formatting.BOLD, colours[s]);
	}

	/** "Searching", "Bound to a den" or "No den in reach", bold. */
	public static Text compassState(ItemStack stack) {
		if (stack.contains(DEN_TARGET)) {
			return Text.translatable("item.frostbound.bone_compass.bound").formatted(Formatting.BOLD, Formatting.WHITE);
		}
		if (stack.contains(DEN_LOST)) {
			return Text.translatable("item.frostbound.bone_compass.lost").formatted(Formatting.BOLD, Formatting.DARK_GRAY);
		}
		return Text.translatable("item.frostbound.bone_compass.searching").formatted(Formatting.BOLD, Formatting.GRAY);
	}

	public static void init() {
		SporeTendril.init();
		DenSearch.init();
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries ->
				entries.addAfter(Items.RECOVERY_COMPASS, BONE_COMPASS, WAYWARD_SPORES));
	}
}
