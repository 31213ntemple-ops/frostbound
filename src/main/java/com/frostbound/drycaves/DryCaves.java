package com.frostbound.drycaves;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.drycaves.ruins.NetherRuinPiece;
import com.frostbound.drycaves.ruins.NetherRuinStructure;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.SpawnLocationTypes;
import net.minecraft.entity.SpawnRestriction;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.structure.StructurePieceType;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.placementmodifier.PlacementModifierType;
import net.minecraft.world.gen.structure.StructureType;

import java.util.List;

/**
 * Dry Forested Caves: a hot cavern biome deep under the frozen Overworld, a refuge from the cold.
 *
 * <ul>
 *   <li><b>Where:</b> deep underground (from roughly y 0 down to the bottom of the world), inland under hot, dry
 *   climate (where deserts and badlands would be if it weren't winter). Added to vanilla's cave biomes by
 *   {@code mixin.drycaves.VanillaBiomeParametersMixin}. From above, patches of sand and acacias break through
 *   the snow ({@link SurfaceMarkerFeature}).</li>
 *   <li><b>The cavern</b> ({@link CavernShape}, carved by {@link DryCavernFeature}): a big open room, a sand and red
 *   sand floor with acacias and dead bushes, raised ledges along the walls with giant mushrooms, and a roof of
 *   rooted dirt, hanging roots, froglights and lanterns on chains.</li>
 *   <li><b>Nether fortress ruins</b> ({@code ruins}): bridge, room and blaze spawner, ringed with netherrack and fire;
 *   chests with blaze powder, gold and iron (never diamonds).</li>
 *   <li><b>Mobs:</b> wither skeleton variants ({@link CaveWitherSkeleton}, {@link WitherMageEntity}) that drop
 *   Compressed Coal; blazes in the caves notice you from {@code blazeFollowRange} (20) blocks instead of 48.</li>
 *   <li><b>Warm:</b> with Tough As Nails, the whole biome is {@code temperature} (Hot) (compat.TanTemperature).</li>
 * </ul>
 * Balance is in {@code dryCaves} in config/frostbound.json; the biome, features and structure are data
 * (worldgen/biome/dry_forested_caves.json and its placed features, worldgen/structure/nether_ruin.json).
 */
public final class DryCaves {
	public static final RegistryKey<Biome> BIOME = DryCavesBiome.KEY;

	// ---- World generation ----

	public static final Feature<DefaultFeatureConfig> DRY_CAVERN = Registry.register(Registries.FEATURE, Frostbound.id("dry_cavern"),
			new DryCavernFeature(DefaultFeatureConfig.CODEC));
	public static final Feature<DefaultFeatureConfig> SURFACE_MARKER = Registry.register(Registries.FEATURE,
			Frostbound.id("dry_caves_surface_marker"), new SurfaceMarkerFeature(DefaultFeatureConfig.CODEC));
	public static final Feature<DefaultFeatureConfig> CAVERN_MUSHROOM = Registry.register(Registries.FEATURE,
			Frostbound.id("cavern_giant_mushroom"), new CavernMushroomFeature(DefaultFeatureConfig.CODEC));
	public static final PlacementModifierType<CavernFloorPlacement> CAVERN_FLOOR = Registry.register(Registries.PLACEMENT_MODIFIER_TYPE,
			Frostbound.id("cavern_floor"), () -> CavernFloorPlacement.CODEC);

	public static final StructureType<NetherRuinStructure> RUIN_STRUCTURE = Registry.register(Registries.STRUCTURE_TYPE,
			Frostbound.id("nether_ruin"), () -> NetherRuinStructure.CODEC);
	public static final StructurePieceType RUIN_PIECE = Registry.register(Registries.STRUCTURE_PIECE, Frostbound.id("nether_ruin"),
			(StructurePieceType) NetherRuinPiece::new);
	public static final RegistryKey<LootTable> RUIN_CHEST_LOOT = RegistryKey.of(RegistryKeys.LOOT_TABLE, Frostbound.id("chests/nether_ruin"));

	// ---- Items ----

	/** Fuel: 4 coal pressed into one that burns {@code compressedCoalBurnTicks} (8000, 40 items; 4 coal is 32). */
	public static final Item COMPRESSED_COAL = Registry.register(Registries.ITEM, Frostbound.id("compressed_coal"), new Item(new Item.Settings()));
	/** The Wither Mage's staff. Mob-only: never in loot or the creative menu (only /give). Does nothing for a player. */
	public static final Item WITHER_STAFF = Registry.register(Registries.ITEM, Frostbound.id("wither_staff"),
			new Item(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));

	// ---- Mobs ----

	public static final EntityType<CaveWitherSkeleton.Minion> WITHER_MINION = witherSkeleton("wither_minion", CaveWitherSkeleton.Minion::new);
	public static final EntityType<CaveWitherSkeleton.Soldier> WITHER_SOLDIER = witherSkeleton("wither_soldier", CaveWitherSkeleton.Soldier::new);
	public static final EntityType<CaveWitherSkeleton.Archer> WITHER_ARCHER = witherSkeleton("wither_archer", CaveWitherSkeleton.Archer::new);
	public static final EntityType<WitherMageEntity> WITHER_MAGE = witherSkeleton("wither_mage", WitherMageEntity::new);

	public static final Item WITHER_MINION_SPAWN_EGG = spawnEgg("wither_minion", WITHER_MINION, 0x6B6B6B);
	public static final Item WITHER_SOLDIER_SPAWN_EGG = spawnEgg("wither_soldier", WITHER_SOLDIER, 0xC9CED1);
	public static final Item WITHER_ARCHER_SPAWN_EGG = spawnEgg("wither_archer", WITHER_ARCHER, 0x8A6239);
	public static final Item WITHER_MAGE_SPAWN_EGG = spawnEgg("wither_mage", WITHER_MAGE, 0xF2CB3A);

	private DryCaves() {}

	/** Wither skeleton size, fire immunity and wither rose immunity, like vanilla's. */
	private static <T extends CaveWitherSkeleton> EntityType<T> witherSkeleton(String name, EntityType.EntityFactory<T> factory) {
		return Registry.register(Registries.ENTITY_TYPE, Frostbound.id(name), EntityType.Builder.create(factory, SpawnGroup.MONSTER)
				.makeFireImmune()
				.allowSpawningInside(Blocks.WITHER_ROSE)
				.dimensions(0.7f, 2.4f)
				.eyeHeight(2.1f)
				.vehicleAttachment(-0.875f)
				.maxTrackingRange(8)
				.build(name));
	}

	private static Item spawnEgg(String name, EntityType<? extends CaveWitherSkeleton> type, int spots) {
		return Registry.register(Registries.ITEM, Frostbound.id(name + "_spawn_egg"), new SpawnEggItem(type, 0x141414, spots, new Item.Settings()));
	}

	public static FrostboundConfig.DryCavesOptions options() {
		return FrostboundConfig.get().dryCaves;
	}

	/** Whether new chunks get the caves (the biome, its cavern and ruins). */
	public static boolean generates() {
		return DryCavesBiome.generates();
	}

	public static boolean isInCaves(World world, BlockPos pos) {
		return world.getBiome(pos).matchesKey(BIOME);
	}

	/** A blaze in the caves: notices you from {@code blazeFollowRange} blocks instead of 48. */
	public static void tuneBlaze(BlazeEntity blaze) {
		EntityAttributeInstance range = blaze.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE);
		if (range != null) {
			range.setBaseValue(options().blazeFollowRange);
		}
	}

	public static void init() {
		for (EntityType<? extends CaveWitherSkeleton> type : List.of(WITHER_MINION, WITHER_SOLDIER, WITHER_ARCHER, WITHER_MAGE)) {
			FabricDefaultAttributeRegistry.register(type, AbstractSkeletonEntity.createAbstractSkeletonAttributes());
		}
		SpawnRestriction.register(WITHER_MINION, SpawnLocationTypes.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, CaveWitherSkeleton::canSpawn);
		SpawnRestriction.register(WITHER_SOLDIER, SpawnLocationTypes.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, CaveWitherSkeleton::canSpawn);
		SpawnRestriction.register(WITHER_ARCHER, SpawnLocationTypes.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, CaveWitherSkeleton::canSpawn);
		SpawnRestriction.register(WITHER_MAGE, SpawnLocationTypes.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, WitherMageEntity::canSpawnMage);
		Warbands.init();

		FuelRegistry.INSTANCE.add(COMPRESSED_COAL, options().compressedCoalBurnTicks);

		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof BlazeEntity blaze && isInCaves(world, blaze.getBlockPos())) {
				tuneBlaze(blaze);
			}
		});

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> entries.addAfter(Items.CHARCOAL, COMPRESSED_COAL));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> entries.addAfter(Items.WITHER_SKELETON_SPAWN_EGG,
				WITHER_MINION_SPAWN_EGG, WITHER_SOLDIER_SPAWN_EGG, WITHER_ARCHER_SPAWN_EGG, WITHER_MAGE_SPAWN_EGG));
	}
}
