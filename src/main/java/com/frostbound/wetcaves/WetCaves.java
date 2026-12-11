package com.frostbound.wetcaves;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.wetcaves.mobs.AncientDiscipleEntity;
import com.frostbound.wetcaves.mobs.AncientGlyphBlock;
import com.frostbound.wetcaves.mobs.ArchaicCryptidEntity;
import com.frostbound.wetcaves.mobs.CrypticHuskEntity;
import com.frostbound.wetcaves.mobs.CryptidEchoEntity;
import com.frostbound.wetcaves.mobs.EntrapArrowEntity;
import com.frostbound.wetcaves.mobs.EntrapSeedEntity;
import com.frostbound.wetcaves.mobs.ExaltedCryptidEntity;
import com.frostbound.wetcaves.mobs.ForestlingEntity;
import com.frostbound.wetcaves.mobs.GlyphLineBlock;
import com.frostbound.wetcaves.mobs.OvergrownZombieEntity;
import com.frostbound.wetcaves.mobs.ReclaimedSkeletonEntity;
import com.frostbound.wetcaves.mobs.SonOfTheForestEntity;
import com.frostbound.wetcaves.mobs.ThrownGlyphEntity;
import com.frostbound.wetcaves.mobs.WardShieldEntity;
import com.frostbound.wetcaves.monolith.Monoliths;
import com.frostbound.wetcaves.monolith.PiglinCommanderEntity;
import com.frostbound.wetcaves.monolith.SpikedGloves;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * Wet Forested Caves: the humid cavern biome deep under the snow, the second of the forested caves. Its heart is
 * three living trees in the middle of every cave ({@code livingtrees}), with an Altar of the Ancients
 * ({@code altar}) and one or two monoliths ({@code monolith}); the floor is a sparse dark oak forest, jungle round the
 * monoliths. Clouds roll through and it rains ({@link WetCaveWeather}).
 *
 * This class registers the caves' mobs (the trees' own, woken from living wood, {@code mobs}; and the monoliths'
 * Piglin Commanders), Entrapment, their blocks and items. World generation is in {@code gen}.
 * Balance is in {@code wetCaves} in config/frostbound.json.
 */
public final class WetCaves {
	public static final RegistryKey<Enchantment> ENTRAPPING = RegistryKey.of(RegistryKeys.ENCHANTMENT, Frostbound.id("entrapping"));
	public static final RegistryKey<Enchantment> RUSH = RegistryKey.of(RegistryKeys.ENCHANTMENT, Frostbound.id("rush"));

	// ---- Blocks ----

	public static final Block ANCIENT_GLYPH = Registry.register(Registries.BLOCK, Frostbound.id("ancient_glyph"),
			new AncientGlyphBlock(AbstractBlock.Settings.create().mapColor(MapColor.DEEPSLATE_GRAY).instrument(NoteBlockInstrument.BASEDRUM)
					.strength(4.0f, 6.0f).requiresTool().sounds(BlockSoundGroup.DEEPSLATE_BRICKS).luminance(state -> 9).dropsNothing()
					.pistonBehavior(PistonBehavior.BLOCK)));
	public static final Block GLYPH_LINE = Registry.register(Registries.BLOCK, Frostbound.id("glyph_line"),
			new GlyphLineBlock(AbstractBlock.Settings.create().mapColor(MapColor.CYAN).strength(-1.0f, 3600000.0f).dropsNothing()
					.sounds(BlockSoundGroup.DEEPSLATE_TILES).pistonBehavior(PistonBehavior.BLOCK)
					.luminance(state -> state.get(GlyphLineBlock.ACTIVE) ? 13 : 5).allowsSpawning((s, w, p, t) -> false)));
	public static final BlockEntityType<AncientGlyphBlock.Entity> ANCIENT_GLYPH_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
			Frostbound.id("ancient_glyph"), BlockEntityType.Builder.create(AncientGlyphBlock.Entity::new, ANCIENT_GLYPH).build());
	public static final BlockEntityType<GlyphLineBlock.Entity> GLYPH_LINE_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
			Frostbound.id("glyph_line"), BlockEntityType.Builder.create(GlyphLineBlock.Entity::new, GLYPH_LINE).build());

	// ---- Items ----

	/** A drop from the trees' mobs (Forestlings most), spent at the altar on their upgrades. */
	public static final Item ENCHANTED_VINES = item("enchanted_vines", new Item(new Item.Settings().rarity(Rarity.UNCOMMON)));
	/** Given by the altar with each proficiency level; spent on the per-mob upgrades. */
	public static final Item RITUAL_RESIDUE = item("ritual_residue", new Item(new Item.Settings().rarity(Rarity.RARE)));
	/** The Piglin Commander's slanted shoulder plate: the Spiked Gloves are made from it. */
	public static final Item COMMANDER_PAULDRON = item("commander_pauldron", new Item(new Item.Settings().rarity(Rarity.UNCOMMON)));
	public static final Item SPIKED_GLOVES = item("spiked_gloves", new SpikedGloves.GlovesItem());
	/** The Son of the Forest's copper shield (with Rush). Mob-only: never dropped, not in the creative menu. */
	public static final Item COPPER_SHIELD = item("copper_shield", new ShieldItem(new Item.Settings().maxDamage(336)));
	/** A Forestling's seed pod in flight (only its look). */
	public static final Item ENTRAPPING_SEED = item("entrapping_seed", new Item(new Item.Settings()));
	public static final Item ANCIENT_GLYPH_ITEM = item("ancient_glyph", new BlockItem(ANCIENT_GLYPH, new Item.Settings()));

	// ---- Mobs ----

	public static final EntityType<OvergrownZombieEntity> OVERGROWN_ZOMBIE = mob("overgrown_zombie", OvergrownZombieEntity::new, 0.6f, 1.95f);
	public static final EntityType<ReclaimedSkeletonEntity> RECLAIMED_SKELETON = mob("reclaimed_skeleton", ReclaimedSkeletonEntity::new, 0.6f, 1.99f);
	public static final EntityType<ForestlingEntity> FORESTLING = mob("forestling", ForestlingEntity::new, 0.6f, 0.9f);
	public static final EntityType<CrypticHuskEntity> CRYPTIC_HUSK = mob("cryptic_husk", CrypticHuskEntity::new, 0.6f, 1.95f);
	public static final EntityType<ArchaicCryptidEntity> ARCHAIC_CRYPTID = mob("archaic_cryptid", ArchaicCryptidEntity::new, 0.6f, 1.95f);
	public static final EntityType<SonOfTheForestEntity> SON_OF_THE_FOREST = mob("son_of_the_forest", SonOfTheForestEntity::new, 0.6f, 1.95f);
	public static final EntityType<AncientDiscipleEntity> ANCIENT_DISCIPLE = mob("ancient_disciple", AncientDiscipleEntity::new, 0.6f, 1.95f);
	public static final EntityType<ExaltedCryptidEntity> EXALTED_CRYPTID = mob("exalted_cryptid", ExaltedCryptidEntity::new, 0.6f, 1.95f);
	public static final EntityType<CryptidEchoEntity> CRYPTID_ECHO = mob("cryptid_echo", CryptidEchoEntity::new, 0.6f, 1.95f);
	public static final EntityType<PiglinCommanderEntity> PIGLIN_COMMANDER = Registry.register(Registries.ENTITY_TYPE,
			Frostbound.id("piglin_commander"), EntityType.Builder.create(PiglinCommanderEntity::new, SpawnGroup.MONSTER)
					.dimensions(0.6f, 1.95f).eyeHeight(1.79f).maxTrackingRange(8).makeFireImmune().build("piglin_commander"));

	public static final EntityType<WardShieldEntity> WARD_SHIELD = Registry.register(Registries.ENTITY_TYPE, Frostbound.id("ward_shield"),
			EntityType.Builder.<WardShieldEntity>create(WardShieldEntity::new, SpawnGroup.MISC).dimensions(0.6f, 0.75f)
					.maxTrackingRange(8).trackingTickInterval(2).makeFireImmune().build("ward_shield"));
	public static final EntityType<ThrownGlyphEntity> THROWN_GLYPH = Registry.register(Registries.ENTITY_TYPE, Frostbound.id("thrown_glyph"),
			EntityType.Builder.<ThrownGlyphEntity>create(ThrownGlyphEntity::new, SpawnGroup.MISC).dimensions(0.6f, 0.6f)
					.maxTrackingRange(8).trackingTickInterval(5).makeFireImmune().build("thrown_glyph"));
	public static final EntityType<EntrapSeedEntity> ENTRAP_SEED = Registry.register(Registries.ENTITY_TYPE, Frostbound.id("entrapping_seed"),
			EntityType.Builder.<EntrapSeedEntity>create(EntrapSeedEntity::new, SpawnGroup.MISC).dimensions(0.35f, 0.35f)
					.maxTrackingRange(6).trackingTickInterval(5).build("entrapping_seed"));
	public static final EntityType<EntrapArrowEntity> ENTRAP_ARROW = Registry.register(Registries.ENTITY_TYPE, Frostbound.id("entrapping_arrow"),
			EntityType.Builder.<EntrapArrowEntity>create(EntrapArrowEntity::new, SpawnGroup.MISC).dimensions(0.5f, 0.5f).eyeHeight(0.13f)
					.maxTrackingRange(4).trackingTickInterval(20).build("entrapping_arrow"));

	public static final Item OVERGROWN_ZOMBIE_SPAWN_EGG = egg("overgrown_zombie", OVERGROWN_ZOMBIE, 0x3D5A2A, 0x8DB05E);
	public static final Item RECLAIMED_SKELETON_SPAWN_EGG = egg("reclaimed_skeleton", RECLAIMED_SKELETON, 0xBDB6A2, 0x4E6B3A);
	public static final Item FORESTLING_SPAWN_EGG = egg("forestling", FORESTLING, 0x5E8C3A, 0xD4E68A);
	public static final Item CRYPTIC_HUSK_SPAWN_EGG = egg("cryptic_husk", CRYPTIC_HUSK, 0x7E6E57, 0x5FB7A8);
	public static final Item ARCHAIC_CRYPTID_SPAWN_EGG = egg("archaic_cryptid", ARCHAIC_CRYPTID, 0x3A3F3B, 0x8FD1B5);
	public static final Item SON_OF_THE_FOREST_SPAWN_EGG = egg("son_of_the_forest", SON_OF_THE_FOREST, 0x4A3A28, 0xC07A45);
	public static final Item ANCIENT_DISCIPLE_SPAWN_EGG = egg("ancient_disciple", ANCIENT_DISCIPLE, 0xD9C690, 0x2F6B63);
	public static final Item EXALTED_CRYPTID_SPAWN_EGG = egg("exalted_cryptid", EXALTED_CRYPTID, 0x26262E, 0xF2CB3A);
	public static final Item PIGLIN_COMMANDER_SPAWN_EGG = egg("piglin_commander", PIGLIN_COMMANDER, 0xA0634B, 0xE8C34A);

	/** The trees' mobs, in pool order (lowest proficiency first). */
	public static final List<EntityType<? extends MobEntity>> TREE_MOBS = List.of(OVERGROWN_ZOMBIE, RECLAIMED_SKELETON, FORESTLING,
			CRYPTIC_HUSK, ARCHAIC_CRYPTID, SON_OF_THE_FOREST, ANCIENT_DISCIPLE, EXALTED_CRYPTID);

	private WetCaves() {}

	private static <T extends MobEntity> EntityType<T> mob(String name, EntityType.EntityFactory<T> factory, float width, float height) {
		return Registry.register(Registries.ENTITY_TYPE, Frostbound.id(name), EntityType.Builder.create(factory, SpawnGroup.MONSTER)
				.dimensions(width, height).eyeHeight(height * 0.88f).maxTrackingRange(8).build(name));
	}

	private static Item item(String name, Item item) {
		return Registry.register(Registries.ITEM, Frostbound.id(name), item);
	}

	private static Item egg(String name, EntityType<? extends MobEntity> type, int base, int spots) {
		return item(name + "_spawn_egg", new SpawnEggItem(type, base, spots, new Item.Settings()));
	}

	public static FrostboundConfig.WetCavesOptions options() {
		return FrostboundConfig.get().wetCaves;
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(OVERGROWN_ZOMBIE, OvergrownZombieEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(RECLAIMED_SKELETON, ReclaimedSkeletonEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FORESTLING, ForestlingEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CRYPTIC_HUSK, CrypticHuskEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ARCHAIC_CRYPTID, ArchaicCryptidEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SON_OF_THE_FOREST, SonOfTheForestEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ANCIENT_DISCIPLE, AncientDiscipleEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(EXALTED_CRYPTID, ExaltedCryptidEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CRYPTID_ECHO, CryptidEchoEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(PIGLIN_COMMANDER, PiglinCommanderEntity.createAttributes());

		Entrapment.init();
		Monoliths.init();
		WetCaveWeather.init();
		com.frostbound.wetcaves.gen.WetCaveGen.init();

		// Entrapping: a hit from a weapon with it may entrap (5% a level).
		ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, baseDamage, damageTaken, blocked) -> {
			if (blocked || damageTaken <= 0 || !(source.getAttacker() instanceof LivingEntity attacker) || source.getSource() != attacker) {
				return;
			}
			int level = entrapping(attacker.getMainHandStack(), attacker);
			if (level > 0 && attacker.getRandom().nextDouble() < options().entrappingChancePerLevel * level) {
				Entrapment.apply(target, options().entrappingTicks, 0);
			}
		});

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries ->
				entries.addAfter(Items.STRING, ENCHANTED_VINES, RITUAL_RESIDUE, COMMANDER_PAULDRON));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> entries.addAfter(Items.TURTLE_HELMET, SPIKED_GLOVES));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> entries.addAfter(Items.ZOMBIE_SPAWN_EGG,
				OVERGROWN_ZOMBIE_SPAWN_EGG, RECLAIMED_SKELETON_SPAWN_EGG, FORESTLING_SPAWN_EGG, CRYPTIC_HUSK_SPAWN_EGG, ARCHAIC_CRYPTID_SPAWN_EGG,
				SON_OF_THE_FOREST_SPAWN_EGG, ANCIENT_DISCIPLE_SPAWN_EGG, EXALTED_CRYPTID_SPAWN_EGG, PIGLIN_COMMANDER_SPAWN_EGG));
	}

	/** The Entrapping level on {@code weapon} (0 without it, or if the enchantment isn't loaded). */
	public static int entrapping(ItemStack weapon, LivingEntity holder) {
		return holder.getWorld().getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(ENTRAPPING)
				.map(e -> EnchantmentHelper.getLevel(e, weapon)).orElse(0);
	}
}
