package com.frostbound.test.dev;

import com.frostbound.Frostbound;
import com.frostbound.alpha.AlphaHide;
import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.AlphaWolves;
import com.frostbound.alpha.MarkOfThePack;
import com.frostbound.alpha.PackWolfEntity;
import com.frostbound.alpha.WolfAction;
import com.frostbound.alpha.den.WolfDenLayout;
import com.frostbound.alpha.den.WolfDenPiece;
import com.frostbound.client.blockbench.BlockbenchModels;
import com.frostbound.addons.FlameExtract;
import com.frostbound.addons.GearAddons;
import com.frostbound.copper.CopperGear;
import com.frostbound.drycaves.CavernShape;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.habanero.Habaneros;
import com.frostbound.imbuement.FrostTier;
import com.frostbound.imbuement.FrostTiers;
import com.frostbound.imbuement.Imbuement;
import com.frostbound.imbuement.ImbuementScreenHandler;
import com.frostbound.mushrooms.GiantMushroomShape;
import com.frostbound.mushrooms.GiantMushrooms;
import com.frostbound.mushrooms.Mushroom;
import com.frostbound.mushrooms.MushroomMining;
import com.frostbound.mushrooms.MushroomSprouts;
import com.frostbound.mushrooms.Spores;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.impl.resource.loader.ModResourcePackUtil;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.SnowBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.animation.AnimationHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.passive.WolfVariants;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Dev tool, not shipped: with {@code -Dfrostbound.scenes=true} (gradlew runScenes) the client makes a
 * flat world, stages the Alpha Wolf content (the den by day and night, every pose, the armour and the
 * necklace), the imbuement table (its menu, frosty gear's tooltips) and the Blockbench pipeline's test
 * fixtures (after checking them with BlockbenchClientCheck), saves a screenshot of
 * each into build/scenes/screenshots, and quits. For checking how
 * things look without playing through a fight.
 */
public class SceneShots implements ClientModInitializer {
	private record Step(int delay, Consumer<MinecraftServer> serverAction, Consumer<MinecraftClient> clientAction, String shot) {}

	/** While set and false, the scene waits (e.g. for a slow search on the server thread to finish). */
	private volatile java.util.function.BooleanSupplier waitFor = () -> true;

	/** gradlew runScenes -PscenesOnly=drycaves: a real (not flat) world, to find and shoot the Dry Forested Caves. */
	private static final boolean DRY_CAVES = "drycaves".equals(System.getProperty("frostbound.scenes.only"));
	/** gradlew runScenes -PscenesOnly=dens: a real world, to check where wolf dens are round spawn. */
	private static final boolean DENS = "dens".equals(System.getProperty("frostbound.scenes.only"));
	/** gradlew runScenes -PscenesOnly=wetcaves: a real world, to find and shoot a Wet Forested Cave. */
	private static final boolean WET_CAVES = "wetcaves".equals(System.getProperty("frostbound.scenes.only"));

	private final List<Step> steps = new ArrayList<>();
	private boolean started;
	private int step;
	private int ticks;
	private BlockPos den = BlockPos.ORIGIN;
	private int ground;

	@Override
	public void onInitializeClient() {
		if (!Boolean.getBoolean("frostbound.scenes")) {
			return;
		}
		this.plan();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(MinecraftClient client) {
		if (!this.started) {
			if (client.currentScreen instanceof TitleScreen) {
				this.started = true;
				client.options.pauseOnLostFocus = false;
				LevelInfo info = new LevelInfo("frostbound-scenes-" + System.currentTimeMillis(), GameMode.CREATIVE, false, Difficulty.NORMAL,
						true, new GameRules(), ModResourcePackUtil.createDefaultDataConfiguration());
				client.createIntegratedServerLoader().createAndStart(info.getLevelName(), info, new GeneratorOptions(12345L, DRY_CAVES || DENS || WET_CAVES, false),
						registries -> registries.get(RegistryKeys.WORLD_PRESET).entryOf(DRY_CAVES || DENS || WET_CAVES ? WorldPresets.DEFAULT : WorldPresets.FLAT)
								.value().createDimensionsRegistryHolder(),
						client.currentScreen);
			}
			return;
		}
		if (client.world == null || client.player == null || client.getServer() == null || this.step >= this.steps.size()) {
			return;
		}
		if (!this.waitFor.getAsBoolean()) {
			return;
		}
		Step current = this.steps.get(this.step);
		if (this.ticks == 0) {
			MinecraftServer server = client.getServer();
			server.execute(() -> current.serverAction.accept(server));
			current.clientAction.accept(client);
		}
		this.ticks++;
		if (this.ticks >= current.delay) {
			if (current.shot != null) {
				ScreenshotRecorder.saveScreenshot(client.runDirectory, current.shot + ".png", client.getFramebuffer(),
						message -> Frostbound.LOGGER.info("Scene: {}", message.getString()));
			}
			this.step++;
			this.ticks = 0;
			if (this.step >= this.steps.size()) {
				client.scheduleStop();
			}
		}
	}

	private void add(int delay, Consumer<MinecraftServer> server, Consumer<MinecraftClient> client, String shot) {
		this.steps.add(new Step(delay, server, client, shot));
	}

	private static void command(MinecraftServer server, String command) {
		server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), command);
	}

	private static ServerPlayerEntity player(MinecraftServer server) {
		return server.getPlayerManager().getPlayerList().get(0);
	}

	private void plan() {
		if (DRY_CAVES) {
			this.planDryCaves();
			return;
		}
		if (DENS) {
			this.planDens();
			return;
		}
		if (WET_CAVES) {
			this.planWetCaves();
			return;
		}
		// Settle in: daytime, no weather, no HUD.
		this.add(60, server -> {
			ServerWorld world = server.getOverworld();
			command(server, "gamerule doDaylightCycle false");
			command(server, "gamerule doWeatherCycle false");
			command(server, "gamerule doMobSpawning false");
			command(server, "time set 6000");
			command(server, "weather clear");
			this.ground = world.getTopY(Heightmap.Type.MOTION_BLOCKING, 0, 40) - 1;
			this.den = new BlockPos(0, this.ground, 40);
			WolfDenPiece.place(world, this.den, WolfDenLayout.generate(4242L), BlockBox.infinite(), true);
		}, client -> client.options.hudHidden = true, null);

		// gradlew runScenes -PscenesOnly=mushrooms: only the giant mushrooms.
		if ("mushrooms".equals(System.getProperty("frostbound.scenes.only"))) {
			this.planMushrooms();
			return;
		}
		// gradlew runScenes -PscenesOnly=locators: only the Wayward Spores' tendril and the locator items.
		if ("locators".equals(System.getProperty("frostbound.scenes.only"))) {
			this.planLocators();
			return;
		}
		// gradlew runScenes -PscenesOnly=wetmobs: only the Wet Forested Caves' mobs.
		if ("wetmobs".equals(System.getProperty("frostbound.scenes.only"))) {
			this.planWetMobs();
			return;
		}
		// gradlew runScenes -PscenesOnly=livingtrees: only the living trees.
		if ("livingtrees".equals(System.getProperty("frostbound.scenes.only"))) {
			this.planLivingTrees();
			return;
		}

		// The den from above, then from its edge (the pack asleep).
		this.add(60, server -> this.camera(server, 0, 26, 6, 0, 42), client -> { }, "01_den_overview");
		this.add(40, server -> this.camera(server, 7, 4, 32, 35, 20), client -> { }, "02_den_sleeping_pack");
		this.add(40, server -> this.camera(server, 3.0, 3.6, 37.0, 45, 30), client -> { }, "03_alpha_asleep_closeup");
		this.add(40, server -> {
			command(server, "time set 18000");
			this.camera(server, -20, 9, 22, -45, 20);
		}, client -> { }, "04_den_at_night");

		// Every pose, side by side (frozen in place with NoAI), on an open patch of ground.
		this.add(60, server -> {
			command(server, "time set 6000");
			ServerWorld world = server.getOverworld();
			WolfAction[] poses = {WolfAction.SLEEPING, WolfAction.CROUCH, WolfAction.POUNCE_WINDUP, WolfAction.LEAPING,
					WolfAction.CHARGE_WINDUP, WolfAction.CHARGING, WolfAction.STUNNED, WolfAction.HOWLING, WolfAction.RECOVERING};
			for (int i = 0; i < poses.length; i++) {
				PackWolfEntity wolf = AlphaWolves.PACK_WOLF.create(world);
				wolf.refreshPositionAndAngles(-20 + i * 2.5, this.ground + 1, -10, 90.0f, 0.0f);
				wolf.setHeadYaw(90.0f);
				wolf.setBodyYaw(90.0f);
				wolf.setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(WolfVariants.SNOWY).orElseThrow());
				wolf.setAiDisabled(true);
				wolf.setInSittingPose(poses[i].sits());
				wolf.setAction(poses[i]);
				world.spawnEntity(wolf);
			}
			this.camera(server, -10, 2.2, -16, 0, 8);
		}, client -> { }, "05_poses_side");
		this.add(30, server -> this.camera(server, -10, 3.5, -3, 180, 18), client -> { }, "06_poses_front");

		// Phase 1: a downed wolf, the Hamstring's low crouch beside a lunge's crouch, a latched wolf, and
		// two summoned (frost-pale) wolves beside one of the pack.
		this.add(50, server -> {
			ServerWorld world = server.getOverworld();
			WolfAction[] poses = {WolfAction.DOWNED, WolfAction.LOW_CROUCH, WolfAction.CROUCH, WolfAction.LATCHED,
					WolfAction.STALKING, WolfAction.STALKING, WolfAction.STALKING, WolfAction.RIP_WINDUP, WolfAction.STALKING};
			for (int i = 0; i < poses.length; i++) {
				PackWolfEntity wolf = AlphaWolves.PACK_WOLF.create(world);
				wolf.refreshPositionAndAngles(-20 + i * 2.5, this.ground + 1, 6, 90.0f, 0.0f);
				wolf.setHeadYaw(90.0f);
				wolf.setBodyYaw(90.0f);
				wolf.setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(WolfVariants.SNOWY).orElseThrow());
				wolf.setAiDisabled(true);
				wolf.setAction(poses[i]);
				if (i == 5 || i == 6) {
					wolf.setSummoned();
				}
				if (i == 8) {
					wolf.setIntent(true); // on its way in: mane up, tail lashing, breath
				}
				world.spawnEntity(wolf);
			}
			this.camera(server, -12.5, 2.2, 0, 0, 10);
		}, client -> { }, "06b_phase_one_poses");

		// Phase 2: the Alpha rearing to Maul (frost on its paws) and prowling.
		this.add(50, server -> {
			ServerWorld world = server.getOverworld();
			WolfAction[] poses = {WolfAction.REARING, WolfAction.PROWLING};
			for (int i = 0; i < poses.length; i++) {
				AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world);
				alpha.refreshPositionAndAngles(-6 + i * 4.0, this.ground + 1, 13, 90.0f, 0.0f);
				alpha.setHeadYaw(90.0f);
				alpha.setBodyYaw(90.0f);
				alpha.setAiDisabled(true);
				alpha.setAction(poses[i]);
				world.spawnEntity(alpha);
			}
			this.camera(server, -4, 2.4, 7.5, 0, 12);
		}, client -> { }, "06c_phase_two_poses");

		// Phase 3, the Siphon, held still: a wolf kneeling, one walking in, one half drained (its colour
		// going to ash), and the Alpha, fed on 6 of its pack (darker, bigger, veins burning), drawing them in.
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world);
			alpha.refreshPositionAndAngles(-8, this.ground + 1, 21, 90.0f, 0.0f);
			alpha.setHeadYaw(90.0f);
			alpha.setBodyYaw(90.0f);
			alpha.setAiDisabled(true);
			alpha.setSiphonStacks(6);
			alpha.setAction(WolfAction.SIPHONING);
			world.spawnEntity(alpha);
			WolfAction[] poses = {WolfAction.SIPHONED, WolfAction.SIPHONED, WolfAction.CALLED, WolfAction.KNEELING};
			float[] drains = {0.5f, 0.95f, 0.0f, 0.0f};
			for (int i = 0; i < poses.length; i++) {
				PackWolfEntity wolf = AlphaWolves.PACK_WOLF.create(world);
				wolf.refreshPositionAndAngles(-11.0 - i * 2.4, this.ground + 1, 21 + (i % 2) * 0.6, -90.0f, 0.0f);
				wolf.setHeadYaw(-90.0f);
				wolf.setBodyYaw(-90.0f);
				wolf.setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(WolfVariants.WOODS).orElseThrow());
				wolf.setAiDisabled(true);
				wolf.setAction(poses[i]);
				wolf.setDrain(drains[i]);
				world.spawnEntity(wolf);
			}
			this.camera(server, -12, 2.6, 15.5, 0, 14);
		}, client -> { }, "06d_siphon_still");

		// The Siphon, live: an Alpha and three wolves straight into phase 3 (the stream, the ash, the crumble, the swell).
		this.add(20, server -> {
			ServerWorld world = server.getOverworld();
			AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world);
			alpha.refreshPositionAndAngles(30, this.ground + 1, 21, 180.0f, 0.0f);
			alpha.setPersistent();
			world.spawnEntity(alpha);
			List<PackWolfEntity> pack = alpha.spawnPack(3);
			var coats = List.of(WolfVariants.WOODS, WolfVariants.RUSTY, WolfVariants.CHESTNUT);
			for (int i = 0; i < pack.size(); i++) {
				pack.get(i).refreshPositionAndAngles(26.5 + i * 3.5, this.ground + 1, 15.5, 0.0f, 0.0f);
				pack.get(i).setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(coats.get(i)).orElseThrow());
			}
			alpha.jumpToPhase(3, true);
			this.camera(server, 30, 3.0, 12.0, 0, 18);
		}, client -> { }, null);
		this.add(95, server -> { }, client -> { }, "06e_siphon_called");
		this.add(30, server -> { }, client -> { }, "06f_siphon_draining");
		this.add(28, server -> { }, client -> { }, "06g_siphon_drained");
		this.add(14, server -> { }, client -> { }, "06h_siphon_crumbled");

		// The Alpha awake, Bloodied (embers), and mid-howl.
		this.add(50, server -> {
			ServerWorld world = server.getOverworld();
			AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world);
			alpha.refreshPositionAndAngles(20, this.ground + 1, -10, 200.0f, 0.0f);
			alpha.setHeadYaw(200.0f);
			alpha.setBodyYaw(200.0f);
			alpha.setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(WolfVariants.BLACK).orElseThrow());
			alpha.setAiDisabled(true);
			alpha.setPhase(2, true);
			alpha.damage(world.getDamageSources().magic(), 50.0f); // below half: Bloodied
			world.spawnEntity(alpha);
			AlphaWolfEntity howler = AlphaWolves.ALPHA_WOLF.create(world);
			howler.refreshPositionAndAngles(24, this.ground + 1, -10, 150.0f, 0.0f);
			howler.setBodyYaw(150.0f);
			howler.setAiDisabled(true);
			howler.setInSittingPose(true);
			howler.setAction(WolfAction.HOWLING);
			world.spawnEntity(howler);
			this.camera(server, 22, 2.4, -14.5, 20, 10);
		}, client -> { }, "07_alpha_bloodied_and_howling");

		// The armour on a stand and on the player, with the necklace (third person, from the front).
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			ArmorStandEntity stand = new ArmorStandEntity(world, 40.5, this.ground + 1, -9.5);
			stand.setYaw(180.0f);
			stand.equipStack(EquipmentSlot.HEAD, new ItemStack(AlphaHide.HELMET));
			stand.equipStack(EquipmentSlot.CHEST, new ItemStack(AlphaHide.CHESTPLATE));
			stand.equipStack(EquipmentSlot.LEGS, new ItemStack(AlphaHide.LEGGINGS));
			stand.equipStack(EquipmentSlot.FEET, new ItemStack(AlphaHide.BOOTS));
			world.spawnEntity(stand);
			this.camera(server, 40.5, 2.6, -12.5, 0, 12);
		}, client -> { }, "08_armor_stand");
		this.add(40, server -> {
			ServerPlayerEntity player = player(server);
			player.changeGameMode(GameMode.SURVIVAL);
			player.equipStack(EquipmentSlot.HEAD, new ItemStack(AlphaHide.HELMET));
			player.equipStack(EquipmentSlot.CHEST, new ItemStack(AlphaHide.CHESTPLATE));
			player.equipStack(EquipmentSlot.LEGS, new ItemStack(AlphaHide.LEGGINGS));
			player.equipStack(EquipmentSlot.FEET, new ItemStack(AlphaHide.BOOTS));
			TrinketsApi.getTrinketComponent(player).ifPresent(trinkets -> trinkets.getInventory().get("chest").get("necklace")
					.setStack(0, new ItemStack(MarkOfThePack.MARK_OF_THE_PACK)));
			player.teleport(server.getOverworld(), 50.5, this.ground + 1, -10.5, 0.0f, 10.0f);
		}, client -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT), "09_player_front");
		this.add(30, server -> player(server).teleport(server.getOverworld(), 50.5, this.ground + 1, -10.5, 45.0f, 25.0f),
				client -> { }, "10_player_front_angle");
		this.add(30, server -> player(server).teleport(server.getOverworld(), 50.5, this.ground + 1, -10.5, 0.0f, 10.0f),
				client -> client.options.setPerspective(Perspective.THIRD_PERSON_BACK), "11_player_back");

		// The imbuement table's menu: empty; a Cold → Icy ring caught mid-glow, twice; and a Cold helmet alone in
		// the centre (the ladder ticks Cold, Icy is next, Frozen is frosted over).
		BlockPos[] table = new BlockPos[1];
		this.add(20, server -> {
			ServerWorld world = server.getOverworld();
			table[0] = new BlockPos(70, this.ground + 1, -10);
			world.setBlockState(table[0], Imbuement.TABLE.getDefaultState());
			ServerPlayerEntity player = player(server);
			player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
			player.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
			player.equipStack(EquipmentSlot.LEGS, ItemStack.EMPTY);
			player.equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);
			player.changeGameMode(GameMode.SURVIVAL);
			player.teleport(world, 70.5, this.ground + 1, -7.5, 180.0f, 30.0f);
			player.openHandledScreen(Imbuement.TABLE.getDefaultState().createScreenHandlerFactory(world, table[0]));
		}, client -> client.options.setPerspective(Perspective.FIRST_PERSON), "12_imbuement_menu_empty");
		this.add(14, server -> {
			ItemStack cold = new ItemStack(Items.IRON_CHESTPLATE);
			FrostTiers.setTier(cold, FrostTier.COLD);
			fillGrid(player(server), cold, new ItemStack(Items.PACKED_ICE, 4));
		}, client -> { }, "13_imbuement_menu_cold_to_icy");
		this.add(6, server -> { }, client -> { }, "14_imbuement_menu_cold_to_icy_later");
		this.add(14, server -> {
			ItemStack partial = new ItemStack(Items.LEATHER_HELMET);
			FrostTiers.setTier(partial, FrostTier.COLD);
			fillGrid(player(server), partial, ItemStack.EMPTY);
		}, client -> { }, "15_imbuement_menu_ladder");
		// The next tier's pulse for Icy and Frozen too (it used to come out a flat square past Cold).
		this.add(10, server -> {
			ItemStack icy = new ItemStack(Items.LEATHER_HELMET);
			FrostTiers.setTier(icy, FrostTier.ICY);
			fillGrid(player(server), icy, ItemStack.EMPTY);
		}, client -> { }, "15b_imbuement_menu_ladder_icy");
		this.add(7, server -> { }, client -> { }, "15c_imbuement_menu_ladder_icy_later");
		// A weapon takes add-ons only: the ladder frosts over.
		this.add(10, server -> fillGrid(player(server), new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY), client -> { },
				"15d_imbuement_menu_sword");

		// Frosty gear's tooltips, side by side: the (+x) after vanilla's numbers and the durability line.
		this.add(10, server -> {
			ServerPlayerEntity player = player(server);
			fillGrid(player, ItemStack.EMPTY, ItemStack.EMPTY);
			player.closeHandledScreen();
		}, client -> { }, null);
		this.add(30, server -> { }, client -> client.setScreen(new TooltipBoard(0)), "16_tooltip_frozen_diamond_chestplate");
		this.add(10, server -> { }, client -> client.setScreen(new TooltipBoard(1)), "17_tooltip_cold_iron_helmet");
		this.add(10, server -> { }, client -> client.setScreen(new TooltipBoard(2)), "18_tooltip_icy_copper_chestplate");

		// The Blockbench pipeline's test fixtures (src/gametest/blockbench): the client check, the lantern block
		// in the world with the wand in hand, and the critter at rest and mid-animation.
		this.add(10, server -> { }, client -> {
			client.setScreen(null);
			BlockbenchClientCheck.run();
		}, null);
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos lantern = new BlockPos(90, this.ground + 1, -10);
			world.setBlockState(lantern, BlockbenchFixtures.LANTERN.getDefaultState());
			world.setBlockState(lantern.east(2), net.minecraft.block.Blocks.ICE.getDefaultState());
			ServerPlayerEntity player = player(server);
			player.changeGameMode(GameMode.SURVIVAL);
			player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(BlockbenchFixtures.WAND));
			player.teleport(world, 91.0, this.ground + 1, -12.6, 20.0f, 30.0f);
		}, client -> client.options.hudHidden = false, "19_blockbench_lantern_and_wand");
		this.add(20, server -> { }, client -> {
			client.options.hudHidden = true;
			client.setScreen(new CritterBoard());
		}, "20_blockbench_critter");

		// The Alpha's spiked armour (alpha_wolf_armor.bbmodel) on a row of Alphas in different poses, from
		// the side, the front and the back, then close up.
		this.add(50, server -> {
			ServerWorld world = server.getOverworld();
			WolfAction[] poses = ALPHA_POSES;
			for (int i = 0; i < poses.length; i++) {
				AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world);
				alpha.refreshPositionAndAngles(110 + i * 3.5, this.ground + 1, -10, 90.0f, 0.0f);
				alpha.setHeadYaw(90.0f);
				alpha.setBodyYaw(90.0f);
				alpha.setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(WolfVariants.BLACK).orElseThrow());
				alpha.setAiDisabled(true);
				alpha.setInSittingPose(poses[i].sits());
				alpha.setAction(poses[i]);
				world.spawnEntity(alpha);
			}
			this.camera(server, 110 + (poses.length - 1) * 1.75, 2.6, -18, 0, 10);
		}, client -> client.setScreen(null), "21_alpha_armor_side");
		this.add(30, server -> this.camera(server, 110 + (ALPHA_POSES.length - 1) * 1.75, 3.5, -1, 180, 14), client -> { },
				"22_alpha_armor_other_side");
		this.add(30, server -> this.camera(server, 106.0, 2.3, -10, -90, 10), client -> { }, "23_alpha_armor_front");
		this.add(30, server -> this.camera(server, 107.6, 2.6, -12.4, -45, 25), client -> { }, "24_alpha_armor_closeup");
		this.add(30, server -> this.camera(server, 112.4, 2.8, -7.6, 135, 28), client -> { }, "25_alpha_armor_closeup_back");

		// A live hunt (AI on) round a pig that can't be hurt: the pack spreads into its ring, creeping; then
		// the Alpha barks a Pincer, two wolves crouch with pale lines to where they'll land, and leap.
		// Bites are held off so the ring stays tidy for the shot.
		AlphaWolfEntity[] hunter = new AlphaWolfEntity[1];
		this.add(110, server -> {
			ServerWorld world = server.getOverworld();
			PigEntity pig = EntityType.PIG.create(world);
			pig.refreshPositionAndAngles(160.5, this.ground + 1, -9.5, 0.0f, 0.0f);
			pig.setAiDisabled(true);
			pig.setInvulnerable(true);
			world.spawnEntity(pig);
			AlphaWolfEntity alpha = AlphaWolves.ALPHA_WOLF.create(world);
			alpha.refreshPositionAndAngles(150.5, this.ground + 1, -9.5, 0.0f, 0.0f);
			alpha.setVariant(world.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(WolfVariants.BLACK).orElseThrow());
			alpha.setPersistent();
			world.spawnEntity(alpha);
			for (PackWolfEntity wolf : alpha.spawnPack(6)) {
				wolf.setLungeCooldown(100000);
			}
			alpha.setCallCooldown(100000);
			alpha.setMoveCooldown(100000);
			alpha.setLungeCooldown(100000);
			alpha.setTarget(pig);
			alpha.setPincerCooldown(100000);
			hunter[0] = alpha;
			this.camera(server, 160.5, 15, -9.5, 0, 90);
		}, client -> { }, "26_hunt_ring_from_above");
		this.add(30, server -> this.camera(server, 151.5, 3.2, -18.5, -40, 16), client -> { }, "27_hunt_ring_stalking");
		this.add(16, server -> hunter[0].setPincerCooldown(0), client -> { }, "28_pincer_order");
		this.add(14, server -> { }, client -> { }, "29_pincer_lines");
		this.add(16, server -> { }, client -> { }, "30_pincer_leap");

		// The campfire warmth ring (needs Tough As Nails, which runScenes loads): a raised step on one side and
		// snow on the other, so the ring has to follow the ground. From above, the side, and from inside it.
		this.add(30, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos fire = new BlockPos(200, this.ground + 1, -10);
			for (int x = 203; x <= 212; x++) {
				for (int z = -20; z <= 0; z++) {
					world.setBlockState(new BlockPos(x, this.ground + 1, z), Blocks.STONE.getDefaultState());
				}
			}
			for (int x = 188; x <= 196; x++) {
				for (int z = -20; z <= 0; z++) {
					world.setBlockState(new BlockPos(x, this.ground + 1, z), Blocks.SNOW.getDefaultState().with(SnowBlock.LAYERS, 2));
				}
			}
			world.setBlockState(fire, Blocks.CAMPFIRE.getDefaultState());
			this.camera(server, 200.5, 11, -9.5, 0, 90);
		}, client -> client.options.setPerspective(Perspective.FIRST_PERSON), "31_campfire_ring_from_above");
		this.add(30, server -> this.camera(server, 200.5, 3.5, -24.5, 0, 18), client -> { }, "32_campfire_ring_side");
		this.add(30, server -> this.camera(server, 202.5, 1.6, -6.5, 150, 30), client -> { }, "33_campfire_ring_inside");

		// Habaneros: the crop's four stages on farmland (ages 0, 2, 4 and 7) and wild bushes on stone, grass and snow.
		this.add(30, server -> {
			ServerWorld world = server.getOverworld();
			int[] ages = {0, 2, 4, 7};
			for (int i = 0; i < ages.length; i++) {
				BlockPos soil = new BlockPos(230 + i, this.ground, -10);
				world.setBlockState(soil, Blocks.FARMLAND.getDefaultState());
				world.setBlockState(soil.up(), ((net.minecraft.block.CropBlock) Habaneros.HABANERO_CROP).withAge(ages[i]));
			}
			net.minecraft.block.Block[] grounds = {Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.SNOW_BLOCK};
			for (int i = 0; i < grounds.length; i++) {
				BlockPos soil = new BlockPos(230 + i, this.ground, -8);
				world.setBlockState(soil, grounds[i].getDefaultState());
				world.setBlockState(soil.up(), Habaneros.WILD_HABANERO.getDefaultState());
			}
			this.camera(server, 231.5, 2.2, -13.0, 0, 30);
		}, client -> client.setScreen(null), "34_habanero_crop_and_wild");

		// Add-on slots under the stats ("[🔥] [ ]"), a spicy dish and the flame extract itself.
		this.add(20, server -> { }, client -> client.setScreen(new TooltipBoard(3)), "35_tooltip_flame_extract_chestplate");
		this.add(10, server -> { }, client -> client.setScreen(new TooltipBoard(4)), "36_tooltip_empty_addon_slots_sword");
		this.add(10, server -> { }, client -> client.setScreen(new TooltipBoard(5)), "37_tooltip_spicy_dish");
		this.add(10, server -> { }, client -> client.setScreen(new TooltipBoard(6)), "38_tooltip_flame_extract");
		this.add(5, server -> { }, client -> client.setScreen(null), null);

		// A cooking pot with lava in it (poured in with a lava bucket) and three peppers: its menu shows a lava bucket
		// next to the fire icon.
		this.add(10, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos pot = new BlockPos(240, this.ground + 2, -10);
			world.setBlockState(pot.down(), Blocks.MAGMA_BLOCK.getDefaultState());
			world.setBlockState(pot, net.minecraft.registry.Registries.BLOCK.get(Identifier.of("farmersdelight", "cooking_pot")).getDefaultState());
			ServerPlayerEntity player = player(server);
			player.changeGameMode(GameMode.CREATIVE);
			player.teleport(world, 240.5, this.ground + 2, -12.5, 0.0f, 30.0f);
			net.minecraft.util.hit.BlockHitResult hit = new net.minecraft.util.hit.BlockHitResult(
					net.minecraft.util.math.Vec3d.ofCenter(pot), net.minecraft.util.math.Direction.UP, pot, false);
			player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
			player.interactionManager.interactBlock(player, world, player.getMainHandStack(), net.minecraft.util.Hand.MAIN_HAND, hit);
			try {
				Object inventory = world.getBlockEntity(pot).getClass().getMethod("getInventory").invoke(world.getBlockEntity(pot));
				java.lang.reflect.Method set = inventory.getClass().getMethod("setStackInSlot", int.class, ItemStack.class);
				for (int i = 0; i < 3; i++) {
					set.invoke(inventory, i, new ItemStack(Habaneros.HABANERO));
				}
				set.invoke(inventory, 7, new ItemStack(Items.GLASS_BOTTLE));
			} catch (ReflectiveOperationException e) {
				Frostbound.LOGGER.warn("Couldn't fill the scene's cooking pot", e);
			}
			player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, ItemStack.EMPTY);
		}, client -> { }, null);
		// Opened a moment later, once the client has the pot (opening it in the same tick finds no pot client-side).
		this.add(20, server -> {
			BlockPos pot = new BlockPos(240, this.ground + 2, -10);
			ServerPlayerEntity player = player(server);
			player.interactionManager.interactBlock(player, server.getOverworld(), ItemStack.EMPTY, net.minecraft.util.Hand.MAIN_HAND,
					new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(pot), net.minecraft.util.math.Direction.UP, pot, false));
		}, client -> { }, null);
		this.add(30, server -> { }, client -> { }, "39_cooking_pot_with_lava");
		this.add(5, server -> player(server).closeHandledScreen(), client -> { }, null);

		this.planMushrooms();
	}

	/** Three living trees in a row, one up close, its node, its canopy from below, and its bark once the node is broken. */
	private void planLivingTrees() {
		int z = -60;
		long[] seeds = {1L, 42L, 777L};
		com.frostbound.livingtrees.LivingTreeShape[] shapes = new com.frostbound.livingtrees.LivingTreeShape[seeds.length];
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			for (int i = 0; i < seeds.length; i++) {
				shapes[i] = com.frostbound.livingtrees.LivingTreeShape.generate(seeds[i]);
				com.frostbound.livingtrees.LivingTrees.place(world, new BlockPos(600 + i * 70, this.ground + 1, z), shapes[i], BlockBox.infinite());
			}
			this.camera(server, 670.5, 30, z - 95, 0, 12);
		}, client -> client.options.setPerspective(Perspective.FIRST_PERSON), null);
		this.add(200, server -> this.camera(server, 670.5, 30, z - 95, 0, 12), client -> { }, "60_livingtrees_row");
		this.add(80, server -> this.camera(server, 600.5, 16, z - 52, 0, 6), client -> { }, "61_livingtree");
		this.add(60, server -> this.camera(server, 740.5, 14, z - 50, 0, 4), client -> { }, "61b_livingtree");
		this.add(40, server -> this.camera(server, 670.5, 36, z - 50, 0, 22), client -> { }, "62_livingtree_high");
		this.add(30, server -> {
			var first = shapes[0].nodes.get(0);
			BlockPos node = new BlockPos(600, this.ground + 1, z).add(first.anchor());
			Vec3d n = com.frostbound.livingtrees.LivingNodeEntity.unit(first.normal());
			Vec3d cam = Vec3d.ofCenter(node).add(n.multiply(2.6)).add(0, -1.3, 0);
			float yaw = (float) (Math.toDegrees(Math.atan2(-n.x, n.z)) + 180);
			this.look(server, cam.x, cam.y, cam.z, yaw, 8);
		}, client -> { }, "63_livingtree_node");
		this.add(30, server -> {
			var high = shapes[0].nodes.get(1);
			BlockPos anchor = new BlockPos(600, this.ground + 1, z).add(high.anchor());
			Vec3d n = com.frostbound.livingtrees.LivingNodeEntity.unit(high.normal());
			Vec3d side = n.y > 0.9 ? new Vec3d(0, 0, -1) : n;
			Vec3d cam = Vec3d.ofCenter(anchor).add(side.multiply(3.5)).add(0, 2.2, 0);
			this.look(server, cam.x, cam.y, cam.z, (float) (Math.toDegrees(Math.atan2(-side.x, side.z)) + 180), 30);
		}, client -> { }, "63d_livingtree_limb_node");
		this.add(5, server -> {
			var first = shapes[0].nodes.get(0);
			BlockPos node = new BlockPos(600, this.ground + 1, z).add(first.anchor());
			Vec3d n = com.frostbound.livingtrees.LivingNodeEntity.unit(first.normal());
			Vec3d cam = Vec3d.ofCenter(node).add(n.multiply(2.6)).add(0, -1.3, 0);
			this.look(server, cam.x, cam.y, cam.z, (float) (Math.toDegrees(Math.atan2(-n.x, n.z)) + 180), 8);
		}, client -> { }, null);
		// Crack it, then set it rupturing, then let it burst.
		this.add(20, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos anchor = new BlockPos(600, this.ground + 1, z).add(shapes[0].nodes.get(0).anchor());
			for (var node : world.getEntitiesByClass(com.frostbound.livingtrees.LivingNodeEntity.class, new net.minecraft.util.math.Box(anchor).expand(2), e -> true)) {
				// Two thirds cracked: stage 2 of 3.
				node.damage(world.getDamageSources().explosion(null, null), com.frostbound.config.FrostboundConfig.get().livingTrees.nodeIntegrity * 0.7f);
			}
		}, client -> { }, "63b_livingtree_node_cracked");
		this.add(14, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos anchor = new BlockPos(600, this.ground + 1, z).add(shapes[0].nodes.get(0).anchor());
			world.getEntitiesByClass(com.frostbound.livingtrees.LivingNodeEntity.class, new net.minecraft.util.math.Box(anchor).expand(2), e -> true)
					.forEach(com.frostbound.livingtrees.LivingNodeEntity::beginRupture);
		}, client -> { }, "63c_livingtree_node_rupturing");
		this.add(30, server -> this.camera(server, 603.5, 3, z - 7, 160, -60), client -> { }, "64_livingtree_canopy_below");
		this.add(80, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos anchor = new BlockPos(600, this.ground + 1, z).add(shapes[0].nodes.get(0).anchor());
			for (var breeze : world.getEntitiesByClass(net.minecraft.entity.mob.BreezeEntity.class, new net.minecraft.util.math.Box(anchor).expand(8), e -> true)) {
				breeze.setAiDisabled(true);
			}
			var first = shapes[0].nodes.get(0);
			Vec3d n = com.frostbound.livingtrees.LivingNodeEntity.unit(first.normal());
			Vec3d cam = Vec3d.ofCenter(anchor).add(n.multiply(5)).add(0, -0.6, 0);
			this.look(server, cam.x, cam.y, cam.z, (float) (Math.toDegrees(Math.atan2(-n.x, n.z)) + 180), 15);
		}, client -> { }, "65_livingtree_node_broken");
		this.planLivingWood(new BlockPos(670, this.ground + 1, z), shapes, 1);
		this.planAltar(635, z - 58);
	}

	/** The Altar of the Ancients: its site from the front, the pedestal up close, from the side, and from above. */
	private void planAltar(int x, int z) {
		this.add(40, server -> {
			com.frostbound.altar.AncientAltar.place(server.getOverworld(), new BlockPos(x, this.ground, z),
					com.frostbound.altar.AltarSite.generate(1L, net.minecraft.util.math.Direction.NORTH), BlockBox.infinite());
			this.camera(server, x + 0.5, 4, z - 12.5, 0, 16);
		}, client -> { }, "70_altar");
		this.add(30, server -> this.camera(server, x + 0.5, 1.0, z - 2.6, 0, 3), client -> { }, "71_altar_close");
		this.add(30, server -> this.camera(server, x + 2.0, 1.4, z - 3.5, 21, 10), client -> { }, "72_altar_side");
		this.add(30, server -> this.camera(server, x + 0.5, 12, z - 6.5, 0, 55), client -> { }, "73_altar_above");
		// The offering for level 1: ghosts, some laid, all laid, the hover line, the screen, and made.
		// Worked out when each step runs: the ground isn't known while planning.
		java.util.function.Supplier<BlockPos> altar = () -> new BlockPos(x, this.ground + 2, z);
		this.add(30, server -> {
			com.frostbound.altar.Proficiency.set(player(server), 0);
			this.camera(server, x + 0.5, 2.0, z - 2.4, 0, -3);
		}, client -> { }, "74_altar_offering_ghost");
		this.add(20, server -> {
			player(server).setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(com.frostbound.materials.Materials.LIVING_WOOD_ITEM, 20));
			com.frostbound.altar.AltarOfferings.use(player(server), altar.get(), null);
		}, client -> { }, "75_altar_offering_partial");
		this.add(10, server -> { }, client -> client.options.hudHidden = false, "76_altar_hover");
		this.add(20, server -> {
			player(server).setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(com.frostbound.materials.Materials.LIVING_WOOD_ITEM, 64));
			com.frostbound.altar.AltarOfferings.use(player(server), altar.get(), null);
		}, client -> client.options.hudHidden = true, "77_altar_offering_complete");
		this.add(10, server -> { }, client -> client.setScreen(new com.frostbound.client.altar.AltarScreen(altar.get())), "78_altar_screen");
		this.add(12, server -> com.frostbound.altar.AltarOfferings.offer(player(server), altar.get()), client -> { }, "78b_altar_screen_level_up");
		this.add(30, server -> {
			player(server).setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(com.frostbound.materials.Materials.LIVING_WOOD_ITEM, 64));
			player(server).getInventory().setStack(9, new ItemStack(com.frostbound.materials.Materials.LIVING_WOOD_ITEM, 36));
			com.frostbound.altar.AltarOfferings.use(player(server), altar.get(), null);
		}, client -> { }, "78c_altar_screen_level_two");
		this.add(30, server -> { }, client -> client.setScreen(null), "79_altar_offered");
		this.add(5, server -> com.frostbound.altar.Proficiency.set(player(server), 0), client -> { }, null);
	}

	/**
	 * The second tree's trunk cut open to show its flesh (living wood against the bark), then a mob woken in it: stirring
	 * in the hole, flying out of the trunk on its arc (side-on, twice), just landed, fighting, and a ping from far off.
	 */
	private void planLivingWood(BlockPos origin, com.frostbound.livingtrees.LivingTreeShape[] shapes, int index) {
		BlockPos[] face = new BlockPos[1], land = new BlockPos[1];
		net.minecraft.entity.mob.MobEntity[] woken = new net.minecraft.entity.mob.MobEntity[1];
		this.add(60, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos o = new BlockPos(origin.getX(), this.ground + 1, origin.getZ());
			var shape = shapes[index];
			List<BlockPos> flesh = shape.positions(com.frostbound.livingtrees.LivingTreeShape::isFlesh).stream()
					.filter(p -> Math.abs(p.getX()) < 10 && Math.abs(p.getZ()) < 10).toList();
			int y0 = flesh.stream().mapToInt(BlockPos::getY).min().orElse(4) + 3;
			List<BlockPos> level = flesh.stream().filter(p -> p.getY() == y0).toList();
			int cx = (int) Math.round(level.stream().mapToInt(BlockPos::getX).average().orElse(0));
			int cz = (int) Math.round(level.stream().mapToInt(BlockPos::getZ).average().orElse(0));
			// Cut the front off the trunk, five blocks high, to its middle.
			shape.forEach((rel, state) -> {
				boolean wood = state.isOf(com.frostbound.materials.Materials.LIVING_WOOD) || state.isOf(com.frostbound.livingtrees.LivingTrees.LIVING_BARK);
				if (wood && rel.getY() >= y0 && rel.getY() <= y0 + 4 && rel.getZ() < cz) {
					world.setBlockState(o.add(rel), Blocks.AIR.getDefaultState());
				}
			});
			face[0] = o.add(cx, y0 + 2, cz);
			this.look(server, face[0].getX() + 0.5, face[0].getY() + 0.6, face[0].getZ() - 6.5, 0, 8);
		}, client -> { }, "66_living_wood_face");
		// Wake a zombie (helmeted, so the sun doesn't set it alight) two blocks into the face, at the end of a short tunnel.
		this.add(12, server -> {
			ServerWorld world = server.getOverworld();
			var options = com.frostbound.config.FrostboundConfig.get().livingTrees;
			var pool = options.woodSpawnPool;
			options.woodSpawnPool = java.util.Map.of("minecraft:zombie", 1);
			boolean proficiencyPool = options.proficiencyPool;
			options.proficiencyPool = false;
			world.setBlockState(face[0], Blocks.AIR.getDefaultState());
			world.setBlockState(face[0].south(), Blocks.AIR.getDefaultState());
			world.setBlockState(face[0].south(2), Blocks.AIR.getDefaultState());
			var mob = com.frostbound.livingtrees.TreeSpawns.wake(world, face[0].south(2), player(server));
			options.woodSpawnPool = pool;
			options.proficiencyPool = proficiencyPool;
			woken[0] = mob;
			if (mob != null) {
				mob.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				mob.setBaby(false);
			}
			this.look(server, face[0].getX() + 0.5, face[0].getY() - 1.1, face[0].getZ() - 1.0, 0, 4);
		}, client -> { }, "67_wood_stirring");
		// The flight, side-on from well back: the camera off to the side of the line from the hole to where it'll land.
		this.add(30, server -> {
			var mob = woken[0];
			var landing = mob == null ? null : com.frostbound.livingtrees.TreeSpawns.landingOf(mob);
			if (landing == null) {
				return;
			}
			land[0] = landing.pos();
			Vec3d from = Vec3d.ofBottomCenter(face[0].south(2)), to = Vec3d.ofBottomCenter(land[0]);
			Vec3d middle = from.add(to).multiply(0.5).add(0, 4, 0);
			Vec3d across = to.subtract(from).crossProduct(new Vec3d(0, 1, 0)).normalize();
			// Whichever side the cut faces (the camera's side so far).
			if (across.z > 0) {
				across = across.multiply(-1);
			}
			Vec3d cam = middle.add(across.multiply(22)).add(0, 2, 0);
			Vec3d look = middle.subtract(cam);
			this.look(server, cam.x, cam.y - 1.62, cam.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)),
					(float) Math.toDegrees(-Math.atan2(look.y, look.horizontalLength())));
		}, client -> { }, "68_wood_flight");
		this.add(18, server -> { }, client -> { }, "68b_wood_flight_later");
		// Wait for the landing, then look at it.
		this.add(3, server -> {
			if (land[0] == null) {
				return;
			}
			Vec3d at = Vec3d.ofBottomCenter(land[0]);
			Vec3d cam = at.add(-4.5, 2.2, -5.5);
			Vec3d look = at.add(0, 0.8, 0).subtract(cam.add(0, 1.62, 0));
			this.look(server, cam.x, cam.y, cam.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)),
					(float) Math.toDegrees(-Math.atan2(look.y, look.horizontalLength())));
		}, client -> this.waitFor = () -> woken[0] == null || woken[0].isRemoved()
				|| !woken[0].getAttached(com.frostbound.livingtrees.TreeSpawns.WOKEN).emerging(), "69_wood_landed");
		this.add(30, server -> { }, client -> this.waitFor = () -> true, "69b_wood_fighting");
		this.add(8, server -> {
			ServerWorld world = server.getOverworld();
			world.getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, new net.minecraft.util.math.Box(face[0]).expand(16),
					e -> e.hasAttached(com.frostbound.livingtrees.TreeSpawns.WOKEN)).forEach(mob -> {
						mob.setAiDisabled(true);
						com.frostbound.livingtrees.TreeSpawns.ping(mob);
					});
			this.look(server, face[0].getX() + 0.5, face[0].getY() + 6, face[0].getZ() - 26, 0, 8);
		}, client -> { }, "69c_wood_ping");
	}

	/** The giant mushrooms in a row and up close, a cap's underside, a sprout's countdown, and a stem's active layer. */
	/** The Wayward Spores' tendril growing out of podzol towards a cave far to the east, then the items in frames. */
	private void planLocators() {
		int x = -200, z = -200;
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -4; dz <= 4; dz++) {
					world.setBlockState(new BlockPos(x + dx, this.ground, z + dz), Blocks.PODZOL.getDefaultState());
				}
			}
			// A wall of frames: the spores' six stages, then the compass (bound to a den to the east).
			for (int i = 0; i < 8; i++) {
				BlockPos wall = new BlockPos(x - 12 + i, this.ground + 2, z + 10);
				world.setBlockState(wall, Blocks.SPRUCE_PLANKS.getDefaultState());
				ItemStack stack;
				if (i < 6) {
					stack = new ItemStack(com.frostbound.locators.Locators.WAYWARD_SPORES);
					stack.set(com.frostbound.locators.Locators.SPORE_GROWTH, i);
				} else {
					stack = new ItemStack(com.frostbound.locators.Locators.BONE_COMPASS);
					stack.set(com.frostbound.locators.Locators.DEN_TARGET, net.minecraft.util.math.GlobalPos.create(world.getRegistryKey(),
							new BlockPos(x + 500 * (i == 6 ? 1 : -1), 0, z + 300)));
				}
				net.minecraft.entity.decoration.ItemFrameEntity frame = new net.minecraft.entity.decoration.ItemFrameEntity(world, wall.north(),
						net.minecraft.util.math.Direction.NORTH);
				frame.setHeldItemStack(stack, false);
				world.spawnEntity(frame);
			}
			this.camera(server, x + 0.5, 4, z - 7, -30, 20);
		}, client -> client.options.setPerspective(Perspective.FIRST_PERSON), null);
		this.add(60, server -> com.frostbound.locators.SporeTendril.start(server.getOverworld(), new BlockPos(x, this.ground, z),
				new BlockPos(x + 500, 0, z + 200)), client -> { }, null);
		this.add(30, server -> { }, client -> { }, "90_tendril_growing");
		this.add(50, server -> { }, client -> { }, "91_tendril_grown");
		this.add(30, server -> this.camera(server, x + 9.5, 3, z + 1, 100, 10), client -> { }, "92_tendril_side");
		this.add(30, server -> this.camera(server, x - 8.5, 0.9, z + 5, 0, 0), client -> { }, "93_locator_items");
	}

	private void planMushrooms() {
		int z = -40;
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			int x = 300;
			for (GiantMushroomShape shape : GiantMushroomShape.values()) {
				GiantMushrooms.place(world, new BlockPos(x, this.ground + 1, z), shape);
				x += 35;
			}
			Mushroom bare = GiantMushrooms.place(world, new BlockPos(x, this.ground + 1, z), GiantMushroomShape.TOADSTOOL);
			bare.capPositions().forEach(p -> world.setBlockState(p, Blocks.AIR.getDefaultState()));
			this.camera(server, 350.5, 16, z - 62, 0, 4);
		}, client -> client.options.setPerspective(Perspective.FIRST_PERSON), null);
		// Give the client time to load and draw the chunks out there.
		this.add(160, server -> this.camera(server, 336.5, 10, z - 30, 0, 8), client -> { }, "40_mushrooms_row");
		this.add(30, server -> this.camera(server, 306, 7, z - 15, 25, 4), client -> { }, "41_toadstool");
		this.add(30, server -> this.camera(server, 340, 7, z - 14, 15, 10), client -> { }, "42_flatcap");
		this.add(30, server -> this.camera(server, 378, 7, z - 15, 20, 0), client -> { }, "43_leaning");
		this.add(30, server -> this.camera(server, 300.5, 1.5, z - 5.5, 0, -40), client -> { }, "44_toadstool_underside");
		this.add(12, server -> {
			ServerWorld world = server.getOverworld();
			Mushroom m = GiantMushrooms.find(world, new BlockPos(300, this.ground + 1, z));
			BlockPos hit = m.capPositions().stream().max(java.util.Comparator.comparingInt(BlockPos::getY)).orElseThrow();
			MushroomSprouts.engage(world, hit, null);
			BlockPos sprout = MushroomSprouts.growSprout(world, m);
			BlockPos at = sprout != null ? sprout : hit.up();
			player(server).changeGameMode(GameMode.SPECTATOR);
			player(server).teleport(world, at.getX() + 0.5, at.getY() + 1.6, at.getZ() - 2.5, 0.0f, 30.0f);
		}, client -> { }, "45_sprout_countdown");
		this.add(30, server -> this.camera(server, 405.5, 18, z - 6, 0, 55), client -> { }, "46_stem_active_layer");
		this.add(20, server -> { }, client -> client.setScreen(new DropsBoard()), "47_mushroom_drops");
		this.add(5, server -> { }, client -> client.setScreen(null), null);
		// Blocks a burst grew back (blighted) in the side of the toadstool facing the camera.
		this.add(30, server -> {
			ServerWorld world = server.getOverworld();
			Mushroom m = GiantMushrooms.find(world, new BlockPos(300, this.ground + 1, z));
			Vec3d eye = new Vec3d(306, this.ground + 7, z - 15);
			List<BlockPos> near = m.capPositions().stream()
					.sorted(java.util.Comparator.comparingDouble(p -> p.toCenterPos().squaredDistanceTo(eye))).limit(14).toList();
			near.forEach(p -> world.setBlockState(p, Blocks.AIR.getDefaultState()));
			MushroomSprouts.regrowNear(world, m, near.get(0), near.size());
			this.camera(server, 306, 7, z - 15, 25, 4);
		}, client -> { }, "48_regrown_cap");
		// The spore counter in the corner, just after a gain.
		this.add(8, server -> {
			Spores.set(player(server), 1234);
			Spores.add(player(server), 6);
		}, client -> client.options.hudHidden = false, "49_spore_counter");
		this.add(5, server -> { }, client -> client.options.hudHidden = true, null);
		// Back home and let chunk loading settle before quitting (stopping mid-load can hang the shutdown).
		this.add(60, server -> this.camera(server, 0, 10, 0, 0, 30), client -> { }, null);
	}

	/** The poses the armour shots show, left to right. */
	private static final WolfAction[] ALPHA_POSES = {WolfAction.NONE, WolfAction.STALKING, WolfAction.CROUCH, WolfAction.LEAPING,
			WolfAction.SLEEPING, WolfAction.COMMANDING, WolfAction.ROARING};

	/** Puts {@code center} in the middle of the open imbuement menu and a copy of {@code ring} around it. */
	private static void fillGrid(ServerPlayerEntity player, ItemStack center, ItemStack ring) {
		if (player.currentScreenHandler instanceof ImbuementScreenHandler menu) {
			for (int i = 0; i < 9; i++) {
				menu.getSlot(ImbuementScreenHandler.GRID_START + i).setStack(i == ImbuementScreenHandler.CENTER ? center.copy() : ring.copy());
			}
		}
	}

	/** Draws the Blockbench test critter three times: modelled pose, the idle animation at 1 s, and from behind. */
	private static final class CritterBoard extends Screen {
		CritterBoard() {
			super(Text.empty());
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			super.render(context, mouseX, mouseY, delta);
			Identifier texture = BlockbenchModels.texture(BlockbenchClientCheck.CRITTER);
			float[][] views = {{150, 0}, {150, 1000}, {-30, 0}};
			String[] labels = {"modelled", "idle at 1 s", "from behind"};
			for (int i = 0; i < views.length; i++) {
				BlockbenchClientCheck.Preview model = new BlockbenchClientCheck.Preview(
						BlockbenchModels.texturedModelData(BlockbenchClientCheck.CRITTER).createModel());
				if (views[i][1] > 0) {
					AnimationHelper.animate(model, BlockbenchModels.animations(BlockbenchClientCheck.CRITTER).get("idle"), (long) views[i][1],
							1.0f, new Vector3f());
				}
				int cx = this.width * (2 * i + 1) / 6, cy = this.height * 2 / 3;
				MatrixStack matrices = context.getMatrices();
				matrices.push();
				matrices.translate(cx, cy, 150);
				matrices.scale(90, 90, -90);
				matrices.multiply(new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf().rotateX(-20 * (float) (Math.PI / 180))));
				// What an entity renderer does: turn to face the yaw, flip into model space, feet on the ground.
				matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - views[i][0]));
				matrices.scale(-1, -1, 1);
				matrices.translate(0, -1.501, 0);
				DiffuseLighting.method_34742();
				model.render(matrices, context.getVertexConsumers().getBuffer(RenderLayer.getEntityCutoutNoCull(texture)),
						LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, -1);
				context.draw();
				DiffuseLighting.enableGuiDepthLighting();
				matrices.pop();
				context.drawCenteredTextWithShadow(this.textRenderer, labels[i], cx, cy + 20, 0xFFFFFF);
			}
		}
	}

	/** The giant mushrooms' drops: big, then at inventory size. */
	private static final class DropsBoard extends Screen {
		DropsBoard() {
			super(Text.empty());
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			super.render(context, mouseX, mouseY, delta);
			ItemStack[] stacks = {new ItemStack(GiantMushrooms.MUSHROOM_SAMPLE, 2)};
			for (int i = 0; i < stacks.length; i++) {
				MatrixStack matrices = context.getMatrices();
				matrices.push();
				matrices.translate(this.width / 2.0f - 90 + i * 110, 30, 0);
				matrices.scale(5, 5, 1);
				context.drawItem(stacks[i], 0, 0);
				matrices.pop();
				context.drawItem(stacks[i], this.width / 2 - 60 + i * 110, 140);
				context.drawItemInSlot(this.textRenderer, stacks[i], this.width / 2 - 60 + i * 110, 140);
				context.drawCenteredTextWithShadow(this.textRenderer, stacks[i].getName(), this.width / 2 - 50 + i * 110, 165, 0xFFFFFF);
			}
		}
	}

	/** A screen that just draws the tooltip of one of a few items (frosty gear, add-on slots, a spicy dish). */
	private static final class TooltipBoard extends Screen {
		private final int which;

		TooltipBoard(int which) {
			super(Text.empty());
			this.which = which;
		}

		@Override
		public void render(DrawContext context, int mouseX, int mouseY, float delta) {
			super.render(context, mouseX, mouseY, delta);
			ItemStack plate = new ItemStack(Items.DIAMOND_CHESTPLATE);
			FrostTiers.setTier(plate, FrostTier.FROZEN);
			ItemStack sword = new ItemStack(Items.IRON_HELMET);
			FrostTiers.setTier(sword, FrostTier.COLD);
			ItemStack copper = new ItemStack(CopperGear.COPPER_CHESTPLATE);
			FrostTiers.setTier(copper, FrostTier.ICY);
			ItemStack lined = GearAddons.withAdded(new ItemStack(Items.IRON_CHESTPLATE), FlameExtract.ADDON);
			FrostTiers.setTier(lined, FrostTier.FROZEN);
			ItemStack plain = new ItemStack(Items.IRON_SWORD);
			ItemStack stew = new ItemStack(net.minecraft.registry.Registries.ITEM.getOrEmpty(Identifier.of("farmersdelight", "beef_stew"))
					.orElse(Items.RABBIT_STEW));
			stew.set(Habaneros.SPICY, net.minecraft.util.Unit.INSTANCE);
			ItemStack[] stacks = {plate, sword, copper, lined, plain, stew, new ItemStack(Habaneros.FLAME_EXTRACT)};
			context.drawItemTooltip(this.textRenderer, stacks[this.which], 20, 30);
		}
	}

	/** Puts the (spectating) player's camera at a spot relative to the ground, looking along yaw/pitch. */
	/**
	 * The Dry Forested Caves in a real world (seed 12345): finds a spot deep inside a cavern and the nearest ruin,
	 * then shoots the floor, the roof, the ledges, the ruin, the wither skeletons and the surface over it. Logs how
	 * long the chunks round the cavern took to generate.
	 */
	/**
	 * Where the wolf dens are in a real world (seed 12345): logs every den within 4000 blocks of spawn (where /locate
	 * finds it and how far out), then shoots the nearest from above and from its edge (shots 94, 95).
	 */
	private void planDens() {
		BlockPos[] nearest = new BlockPos[1];
		this.add(40, server -> {
			command(server, "gamerule doDaylightCycle false");
			command(server, "gamerule doWeatherCycle false");
			command(server, "gamerule doMobSpawning false");
			command(server, "time set 6000");
			ServerWorld world = server.getOverworld();
			BlockPos spawn = world.getSpawnPos();
			var calculator = world.getChunkManager().getStructurePlacementCalculator();
			var den = world.getRegistryManager().get(RegistryKeys.STRUCTURE).getEntry(com.frostbound.alpha.den.WolfDens.WOLF_DEN).orElseThrow();
			StringBuilder log = new StringBuilder();
			for (var placement : calculator.getPlacements(den)) {
				if (placement instanceof net.minecraft.world.gen.chunk.placement.ConcentricRingsStructurePlacement rings) {
					for (net.minecraft.util.math.ChunkPos start : calculator.getPlacementPositions(rings)) {
						double d = Math.hypot(start.getCenterX() - spawn.getX(), start.getCenterZ() - spawn.getZ());
						if (d < 4000) {
							log.append(String.format(" %s %.0f;", start, d));
						}
					}
				}
			}
			var found = world.getChunkManager().getChunkGenerator().locateStructure(world,
					net.minecraft.registry.entry.RegistryEntryList.of(den), spawn, 100, false);
			if (found == null) {
				Frostbound.LOGGER.error("Scene: /locate found no wolf den from spawn {}", spawn);
				return;
			}
			nearest[0] = found.getFirst();
			Frostbound.LOGGER.info("Scene: wolf dens within 4000 of spawn {} (start chunk, distance):{}", spawn, log);
			Frostbound.LOGGER.info("Scene: /locate wolf den from spawn: {}, {} blocks", nearest[0],
					Math.round(Math.hypot(nearest[0].getX() - spawn.getX(), nearest[0].getZ() - spawn.getZ())));
			player(server).changeGameMode(GameMode.SPECTATOR);
			player(server).teleport(world, nearest[0].getX() + 0.5, 140, nearest[0].getZ() + 0.5, 0.0f, 90.0f);
		}, client -> client.options.hudHidden = true, null);
		// Give the chunks time to generate and the den's structure to show.
		this.add(300, server -> { }, client -> { }, null);
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			BlockPos center = nearest[0];
			for (var start : world.getStructureAccessor().getStructureStarts(new net.minecraft.util.math.ChunkPos(center),
					structure -> structure instanceof com.frostbound.alpha.den.WolfDenStructure)) {
				for (var piece : start.getChildren()) {
					if (piece instanceof com.frostbound.alpha.den.WolfDenPiece denPiece) {
						center = denPiece.center();
					}
				}
			}
			nearest[0] = center;
			Frostbound.LOGGER.info("Scene: the den's middle is {}", center);
			player(server).teleport(world, center.getX() + 0.5, center.getY() + 40, center.getZ() + 0.5, 0.0f, 90.0f);
		}, client -> { }, null);
		this.add(80, server -> { }, client -> { }, "94_den_from_above");
		this.add(60, server -> player(server).teleport(server.getOverworld(), nearest[0].getX() + 0.5, nearest[0].getY() + 8,
				nearest[0].getZ() - 22.5, 0.0f, 15.0f), client -> { }, "95_den_from_edge");
	}

	private void planDryCaves() {
		BlockPos[] found = new BlockPos[4]; // cavern floor, a high ledge, the ruin's centre, a surface marker
		CavernShape[] shape = new CavernShape[1];
		this.add(40, server -> {
			command(server, "gamerule doDaylightCycle false");
			command(server, "gamerule doWeatherCycle false");
			command(server, "gamerule doMobSpawning false");
			command(server, "gamerule doFireTick false");
			command(server, "time set 6000");
			ServerWorld world = server.getOverworld();
			var generator = world.getChunkManager().getChunkGenerator();
			shape[0] = CavernShape.of(generator.getBiomeSource(), world.getChunkManager().getNoiseConfig().getMultiNoiseSampler());
			// The nearest patch of the biome at cavern height, on a 64-block grid.
			var source = generator.getBiomeSource();
			var sampler = world.getChunkManager().getNoiseConfig().getMultiNoiseSampler();
			BlockPos near = null;
			for (int r = 0; r <= 100 && near == null; r++) {
				for (int dx = -r; dx <= r && near == null; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (Math.max(Math.abs(dx), Math.abs(dz)) == r
								&& source.getBiome(dx * 16, CavernShape.SAMPLE_Y >> 2, dz * 16, sampler).matchesKey(DryCaves.BIOME)
								&& shape[0].openness(dx * 64, dz * 64) > 0.97) {
							near = new BlockPos(dx * 64, CavernShape.SAMPLE_Y, dz * 64);
							break;
						}
					}
				}
			}
			if (near == null) {
				Frostbound.LOGGER.error("Scene: no Dry Forested Caves within 6400 blocks");
				return;
			}
			for (int r = 0; r <= 192 && found[0] == null; r += 8) {
				for (int dx = -r; dx <= r && found[0] == null; dx += 8) {
					for (int dz = -r; dz <= r; dz += 8) {
						if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
							continue;
						}
						int x = near.getX() + dx, z = near.getZ() + dz;
						CavernShape.Column c = shape[0].column(x, z);
						if (c.tier() == CavernShape.Tier.FLOOR && c.room() >= 20 && shape[0].openness(x, z) > 0.97) {
							found[0] = new BlockPos(x, c.floor(), z);
							break;
						}
					}
				}
			}
			if (found[0] == null) {
				found[0] = near;
			}
			for (int r = 8; r <= 96 && found[1] == null; r += 2) {
				for (int a = 0; a < 360; a += 10) {
					int x = found[0].getX() + (int) (Math.cos(Math.toRadians(a)) * r), z = found[0].getZ() + (int) (Math.sin(Math.toRadians(a)) * r);
					CavernShape.Column c = shape[0].column(x, z);
					if (c.tier() == CavernShape.Tier.HIGH_LEDGE) {
						found[1] = new BlockPos(x, c.floor(), z);
						break;
					}
				}
			}
			int spots = 0;
			for (int cx = -40; cx <= 40; cx++) {
				for (int cz = -40; cz <= 40; cz++) {
					if (com.frostbound.drycaves.ruins.NetherRuinStructure.spot(shape[0],
							new net.minecraft.util.math.ChunkPos((found[0].getX() >> 4) + cx, (found[0].getZ() >> 4) + cz)).isPresent()) {
						spots++;
					}
				}
			}
			Frostbound.LOGGER.info("Scene: {} of 6561 chunks round the cavern could hold a ruin", spots);
			var ruin = world.getRegistryManager().get(RegistryKeys.STRUCTURE).getEntry(Frostbound.id("nether_ruin")).orElseThrow();
			var located = generator.locateStructure(world, net.minecraft.registry.entry.RegistryEntryList.of(ruin), found[0], 80, false);
			if (located != null) {
				BlockPos start = located.getFirst();
				int x = (start.getX() & ~15) + 8, z = (start.getZ() & ~15) + 8;
				found[2] = new BlockPos(x, shape[0].column(x, z).floor() + 1, z);
			}
			Frostbound.LOGGER.info("Scene: Dry Forested Caves near {}: cavern floor {}, high ledge {}, ruin {}", near, found[0], found[1], found[2]);
			// Generate the chunks round the cavern now, timed.
			long t0 = System.nanoTime();
			for (int cx = -4; cx <= 4; cx++) {
				for (int cz = -4; cz <= 4; cz++) {
					world.getChunk((found[0].getX() >> 4) + cx, (found[0].getZ() >> 4) + cz);
				}
			}
			Frostbound.LOGGER.info("Scene: 81 chunks round the cavern generated in {} ms", (System.nanoTime() - t0) / 1_000_000);
			// A patch of sand breaking through the snow up top (the surface marker), nearest the middle.
			int markers = 0, bare = 0;
			for (int dx = -64; dx <= 64; dx++) {
				for (int dz = -64; dz <= 64; dz++) {
					int x = found[0].getX() + dx, z = found[0].getZ() + dz;
					BlockPos top = new BlockPos(x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
					if (world.getBlockState(top).isIn(net.minecraft.registry.tag.BlockTags.SAND)) {
						markers++;
						boolean tree = false;
						for (BlockPos p : BlockPos.iterate(top.add(-4, 1, -4), top.add(4, 2, 4))) {
							tree |= world.getBlockState(p).isOf(Blocks.ACACIA_LOG);
						}
						if (!tree) {
							bare++;
							continue;
						}
						// Out in the open (no leaves over it) shows best.
						if (world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z) - 1 != top.getY()) {
							continue;
						}
						if (found[3] == null || top.getSquaredDistance(found[0]) < found[3].getSquaredDistance(found[0])) {
							found[3] = top;
						}
					}
				}
			}
			Frostbound.LOGGER.info("Scene: {} bare sand columns on the surface over the cavern ({} with no acacia within 4), nearest with one {}",
					markers, bare, found[3]);
			this.look(server, found[0].getX() + 0.5, found[0].getY() + 3.5, found[0].getZ() + 0.5, 0, 5);
			this.waitFor = () -> true;
		}, client -> {
			this.waitFor = () -> false;
			client.options.hudHidden = true;
			client.options.setPerspective(Perspective.FIRST_PERSON);
		}, null);
		this.add(300, server -> { }, client -> { }, "50_drycaves_floor");
		// What /locate biome does (the same search, from spawn), and what's at the spot it gives.
		BlockPos[] located = new BlockPos[1];
		this.add(5, server -> {
			ServerWorld world = server.getOverworld();
			var hit = world.locateBiome(b -> b.matchesKey(DryCaves.BIOME), new BlockPos(0, 64, 0), 6400, 32, 64);
			if (hit == null) {
				Frostbound.LOGGER.error("Scene: /locate biome found no Dry Forested Caves");
				return;
			}
			BlockPos at = hit.getFirst();
			world.getChunk(at);
			int air = 0;
			for (int y = at.getY(); y < at.getY() + 20; y++) {
				air += world.getBlockState(at.withY(y)).isAir() ? 1 : 0;
			}
			Frostbound.LOGGER.info("Scene: /locate biome -> {}: biome there {}, standing on {}, {} of the 20 blocks over it air",
					at, world.getBiome(at).getKey().map(k -> k.getValue().toString()).orElse("?"), world.getBlockState(at.down()), air);
			located[0] = at.up(2);
			// Face the way the cavern opens up most.
			float yaw = 0;
			double best = -1;
			for (int a = 0; a < 360; a += 45) {
				double open = shape[0].openness(at.getX() - (int) (Math.sin(Math.toRadians(a)) * 20), at.getZ() + (int) (Math.cos(Math.toRadians(a)) * 20));
				if (open > best) {
					best = open;
					yaw = a;
				}
			}
			player(server).addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
					net.minecraft.entity.effect.StatusEffects.NIGHT_VISION, 20 * 60 * 10, 0, false, false));
			this.look(server, located[0].getX() + 0.5, located[0].getY(), located[0].getZ() + 0.5, yaw, 10);
		}, client -> { }, null);
		this.add(200, server -> { }, client -> { }, "59_drycaves_where_locate_leads");
		this.add(40, server -> this.lookFrom(server, found[0], 3.5, 120, 5), client -> { }, "51_drycaves_floor_other_way");
		this.add(40, server -> this.lookFrom(server, found[0], 2.5, 200, -55), client -> { }, "52_drycaves_roof");
		this.add(40, server -> {
			player(server).addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
					net.minecraft.entity.effect.StatusEffects.NIGHT_VISION, 20 * 60 * 10, 0, false, false));
			this.lookFrom(server, found[0], 6, 60, 10);
		}, client -> { }, "53_drycaves_night_vision");
		this.add(200, server -> {
			Frostbound.LOGGER.info("Scene: {} giant mushrooms grew in the caves' chunks", GiantMushrooms.all(server.getOverworld()).size());
			// Acacias in the cave round the cavern: trunks standing on its floor or ledges.
			ServerWorld world = server.getOverworld();
			int trees = 0, caveChunks = 0, floorColumns = 0;
			for (int cx = -4; cx <= 4; cx++) {
				for (int cz = -4; cz <= 4; cz++) {
					int x0 = ((found[0].getX() >> 4) + cx) << 4, z0 = ((found[0].getZ() >> 4) + cz) << 4;
					boolean cave = false;
					for (int dx = 0; dx < 16; dx++) {
						for (int dz = 0; dz < 16; dz++) {
							CavernShape.Column c = shape[0].column(x0 + dx, z0 + dz);
							if (!c.isOpen()) {
								continue;
							}
							cave = true;
							floorColumns++;
							BlockPos base = new BlockPos(x0 + dx, c.floor() + 1, z0 + dz);
							if (world.getBlockState(base).isOf(Blocks.ACACIA_LOG)) {
								trees++;
							}
						}
					}
					caveChunks += cave ? 1 : 0;
				}
			}
			Frostbound.LOGGER.info("Scene: {} acacias in {} cave chunks round the cavern ({} floor columns: one per {})", trees, caveChunks,
					floorColumns, trees == 0 ? 0 : floorColumns / trees);
			if (found[1] != null) {
				// From the main floor, looking at the ledge.
				double dx = found[1].getX() - found[0].getX(), dz = found[1].getZ() - found[0].getZ();
				double d = Math.sqrt(dx * dx + dz * dz);
				float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
				this.look(server, found[1].getX() - dx / d * 18 + 0.5, found[1].getY() + 4, found[1].getZ() - dz / d * 18 + 0.5, yaw, 0);
			}
		}, client -> { }, "54_drycaves_ledge");
		this.add(240, server -> {
			if (found[2] != null) {
				this.look(server, found[2].getX() + 14.5, found[2].getY() + 7, found[2].getZ() + 14.5, 135, 20);
			}
		}, client -> { }, "55_drycaves_ruin");
		this.add(40, server -> {
			if (found[2] != null) {
				this.look(server, found[2].getX() - 13.5, found[2].getY() + 6, found[2].getZ() - 13.5, -45, 18);
			}
		}, client -> { }, "56_drycaves_ruin_other_side");
		this.add(60, server -> {
			ServerWorld world = server.getOverworld();
			// A warband in formation, facing the camera: the Soldiers' shield line in front, the Archers drawing behind
			// them, the Mage at the back with a summoned minion.
			Object[][] band = {
					{DryCaves.WITHER_SOLDIER, -1, 6}, {DryCaves.WITHER_SOLDIER, 1, 6},
					{DryCaves.WITHER_ARCHER, -3, 8}, {DryCaves.WITHER_ARCHER, 3, 8},
					{DryCaves.WITHER_MAGE, 0, 10}, {DryCaves.WITHER_MINION, 2, 10}};
			for (Object[] member : band) {
				@SuppressWarnings("unchecked")
				var mob = ((EntityType<? extends net.minecraft.entity.mob.MobEntity>) member[0]).create(world);
				BlockPos at = found[0].add((Integer) member[1], 0, (Integer) member[2]);
				int floor = shape[0].column(at.getX(), at.getZ()).floor();
				mob.refreshPositionAndAngles(at.getX() + 0.5, floor + 1, at.getZ() + 0.5, 180.0f, 0.0f);
				mob.setHeadYaw(180.0f);
				mob.setBodyYaw(180.0f);
				mob.initialize(world, world.getLocalDifficulty(at), net.minecraft.entity.SpawnReason.COMMAND, null);
				mob.setAiDisabled(true);
				if (mob instanceof com.frostbound.drycaves.CaveWitherSkeleton.Archer) {
					mob.setAttacking(true);
				}
				world.spawnEntity(mob);
			}
			this.look(server, found[0].getX() + 0.5, found[0].getY() + 2.6, found[0].getZ() + 1.0, 0, 8);
		}, client -> { }, "57_drycaves_withers");
		this.add(260, server -> {
			player(server).removeStatusEffect(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION);
			BlockPos at = found[3] != null ? found[3] : found[0].withY(server.getOverworld().getTopY(Heightmap.Type.MOTION_BLOCKING, found[0].getX(), found[0].getZ()));
			this.look(server, at.getX() + 0.5, at.getY() + 12, at.getZ() - 13.5, 0, 38);
		}, client -> client.setScreen(null), "58_drycaves_surface_marker");
	}

	// ---- The Wet Forested Caves (shots 100+) ----

	/** The mobs in a row (three shots of three), then each in its big move, then by night (their glow). */
	private void planWetMobs() {
		EntityType<?>[] types = {com.frostbound.wetcaves.WetCaves.OVERGROWN_ZOMBIE, com.frostbound.wetcaves.WetCaves.RECLAIMED_SKELETON,
				com.frostbound.wetcaves.WetCaves.FORESTLING, com.frostbound.wetcaves.WetCaves.CRYPTIC_HUSK, com.frostbound.wetcaves.WetCaves.ARCHAIC_CRYPTID,
				com.frostbound.wetcaves.WetCaves.SON_OF_THE_FOREST, com.frostbound.wetcaves.WetCaves.ANCIENT_DISCIPLE,
				com.frostbound.wetcaves.WetCaves.EXALTED_CRYPTID, com.frostbound.wetcaves.WetCaves.PIGLIN_COMMANDER};
		int[] moves = {com.frostbound.wetcaves.mobs.OvergrownZombieEntity.THROW_TELL, 0, com.frostbound.wetcaves.mobs.ForestlingEntity.SPIT_TELL,
				com.frostbound.wetcaves.mobs.CrypticHuskEntity.SPLIT_TELL, com.frostbound.wetcaves.mobs.ArchaicCryptidEntity.HANG,
				com.frostbound.wetcaves.mobs.SonOfTheForestEntity.RUSH_TELL, com.frostbound.wetcaves.mobs.AncientDiscipleEntity.GLYPH_TELL,
				com.frostbound.wetcaves.mobs.ExaltedCryptidEntity.DASH_TELL, com.frostbound.wetcaves.monolith.PiglinCommanderEntity.RALLY};
		this.add(40, server -> {
			ServerWorld world = server.getOverworld();
			for (int row = 0; row < 2; row++) {
				for (int i = 0; i < types.length; i++) {
					var entity = types[i].create(world);
					if (!(entity instanceof net.minecraft.entity.mob.MobEntity mob)) {
						continue;
					}
					double x = -16 + i * 4 + 0.5, z = row == 0 ? -40.5 : -60.5;
					boolean airborne = row == 1 && (i == 4 || i == 6);
					mob.refreshPositionAndAngles(x, this.ground + 1 + (airborne ? 2.5 : 0), z, 0, 0);
					mob.setHeadYaw(0);
					mob.setBodyYaw(0);
					mob.initialize(world, world.getLocalDifficulty(mob.getBlockPos()), net.minecraft.entity.SpawnReason.COMMAND, null);
					mob.setAiDisabled(true);
					mob.setPersistent();
					mob.setNoGravity(airborne);
					if (row == 1 && mob instanceof com.frostbound.wetcaves.mobs.TreeMobEntity tree && moves[i] != 0) {
						tree.setAction(moves[i]);
					}
					if (row == 1 && mob instanceof com.frostbound.wetcaves.monolith.PiglinCommanderEntity commander) {
						commander.setAction(moves[i]);
					}
					if (row == 1 && mob instanceof com.frostbound.wetcaves.mobs.SonOfTheForestEntity son) {
						try {
							var shed = com.frostbound.wetcaves.mobs.SonOfTheForestEntity.class.getDeclaredMethod("shed", ServerWorld.class);
							shed.setAccessible(true);
							shed.invoke(son, world);
						} catch (ReflectiveOperationException e) {
							Frostbound.LOGGER.warn("Scene: couldn't shed the Son", e);
						}
						son.setAction(moves[i]);
					}
					world.spawnEntity(mob);
					if (row == 1 && mob instanceof com.frostbound.wetcaves.mobs.ExaltedCryptidEntity exalted) {
						var anchor = com.frostbound.wetcaves.mobs.CryptidEchoEntity.spawn(world, exalted, mob.getPos().add(1.6, 0, -1.2), true);
						if (anchor != null) {
							anchor.setAiDisabled(true);
						}
						var echo = com.frostbound.wetcaves.mobs.CryptidEchoEntity.spawn(world, exalted, mob.getPos().add(-1.6, 0, -1.2), false);
						if (echo != null) {
							echo.setAiDisabled(true);
						}
					}
				}
			}
			this.camera(server, -12, 1.7, -35, 180, 4);
		}, client -> { }, null);
		for (int group = 0; group < 3; group++) {
			double x = -12 + group * 12;
			int g = group;
			this.add(30, server -> this.camera(server, x, 1.7, -34.5, 180, 4), client -> { }, String.format("10%d_wet_mobs_%d", g, g + 1));
		}
		for (int group = 0; group < 3; group++) {
			double x = -12 + group * 12;
			int g = group;
			this.add(30, server -> this.camera(server, x, 2.6, -54, 180, 8), client -> { }, String.format("10%d_wet_mob_moves_%d", g + 3, g + 1));
		}
		// Three-quarter views (the hunches, the antlers, the capes): the middle and last threes.
		for (int group = 1; group < 3; group++) {
			double x = -12 + group * 12;
			int g = group;
			this.add(30, server -> this.camera(server, x + 3.2, 1.9, -36.2, 145, 6), client -> { }, String.format("10%d_wet_mobs_%d_three_quarter", 7 + g, g + 1));
		}
		this.add(40, server -> {
			command(server, "time set 18000");
			this.camera(server, 0, 3.5, -30, 180, 10);
		}, client -> { }, "106_wet_mobs_at_night");
		this.add(30, server -> {
			command(server, "time set 6000");
			this.camera(server, -12, 3.0, -48, 0, 15);
		}, client -> { }, "107_wet_mob_moves_back");
	}

	/** A real world: the nearest Wet Forested Cave, its landmarks, then its weather. */
	private void planWetCaves() {
		com.frostbound.wetcaves.gen.WetCavernShape.Cave[] cave = new com.frostbound.wetcaves.gen.WetCavernShape.Cave[1];
		this.add(40, server -> {
			command(server, "gamerule doDaylightCycle false");
			command(server, "gamerule doWeatherCycle false");
			command(server, "gamerule doMobSpawning false");
			command(server, "time set 6000");
			ServerWorld world = server.getOverworld();
			var generator = world.getChunkManager().getChunkGenerator();
			var shape = com.frostbound.wetcaves.gen.WetCavernShape.of(generator.getBiomeSource(), world.getChunkManager().getNoiseConfig().getMultiNoiseSampler());
			int found = 0;
			for (int r = 0; r <= 8; r++) {
				for (int rx = -r; rx <= r; rx++) {
					for (int rz = -r; rz <= r; rz++) {
						if (Math.max(Math.abs(rx), Math.abs(rz)) != r) {
							continue;
						}
						var c = shape.caveOfRegion(rx, rz);
						if (c != null) {
							found++;
							if (cave[0] == null || (long) c.x() * c.x() + (long) c.z() * c.z() < (long) cave[0].x() * cave[0].x() + (long) cave[0].z() * cave[0].z()) {
								cave[0] = c;
							}
						}
					}
				}
			}
			Frostbound.LOGGER.info("Scene: {} Wet Forested Caves in the 17x17 regions round spawn", found);
			if (cave[0] == null) {
				Frostbound.LOGGER.error("Scene: no Wet Forested Cave found");
				this.waitFor = () -> true;
				return;
			}
			Frostbound.LOGGER.info("Scene: Wet Forested Cave at {}, {} (radius {}, floor {}): {}", cave[0].x(), cave[0].z(), cave[0].radius(),
					cave[0].floorY(), cave[0].layout().landmarks());
			long t0 = System.nanoTime();
			int reach = (cave[0].radius() >> 4) + 1;
			for (int cx = -reach; cx <= reach; cx++) {
				for (int cz = -reach; cz <= reach; cz++) {
					world.getChunk((cave[0].x() >> 4) + cx, (cave[0].z() >> 4) + cz);
				}
			}
			Frostbound.LOGGER.info("Scene: {} chunks of the cave generated in {} ms", (2 * reach + 1) * (2 * reach + 1), (System.nanoTime() - t0) / 1_000_000);
			int trees = 0, monoliths = 0, gold = 0;
			for (var l : cave[0].layout().landmarks()) {
				int floor = com.frostbound.wetcaves.gen.WetCavernShape.column(cave[0], l.x(), l.z()).floor();
				if (l.kind() == com.frostbound.wetcaves.gen.WetCavernShape.Kind.TREE) {
					trees += world.getBlockState(new BlockPos(l.x(), floor + 4, l.z())).isAir() ? 0 : 1;
				}
				if (l.kind() == com.frostbound.wetcaves.gen.WetCavernShape.Kind.MONOLITH) {
					monoliths += world.getBlockState(new BlockPos(l.x(), floor + 10, l.z())).isAir() ? 0 : 1;
					for (BlockPos p : BlockPos.iterate(l.x() - 4, floor + 1, l.z() - 4, l.x() + 4, floor + 1, l.z() + 4)) {
						gold += world.getBlockState(p).isOf(Blocks.GOLD_BLOCK) ? 1 : 0;
					}
				}
			}
			Frostbound.LOGGER.info("Scene: trees standing {}, monoliths standing {}, gold blocks {}", trees, monoliths, gold);
			this.look(server, cave[0].x() + 0.5, cave[0].floorY() + 30, cave[0].z() + 0.5, 0, 25);
			this.waitFor = () -> true;
		}, client -> {
			this.waitFor = () -> false;
			client.options.hudHidden = true;
			client.options.setPerspective(Perspective.FIRST_PERSON);
		}, null);
		this.add(80, server -> {
			if (cave[0] != null) {
				var tree = cave[0].layout().of(com.frostbound.wetcaves.gen.WetCavernShape.Kind.TREE).get(0);
				this.lookAt(server, cave[0].x(), cave[0].floorY() + 26, cave[0].z(), tree.x(), cave[0].floorY() + 14, tree.z(), -0.0);
			}
		}, client -> { }, "110_wet_cave_overview");
		this.add(60, server -> {
			if (cave[0] != null) {
				var tree = cave[0].layout().of(com.frostbound.wetcaves.gen.WetCavernShape.Kind.TREE).get(1);
				this.lookFromOut(server, cave[0], tree, 42, 10, 16);
			}
		}, client -> { }, "111_wet_cave_living_tree");
		this.add(60, server -> {
			if (cave[0] != null) {
				var m = cave[0].layout().of(com.frostbound.wetcaves.gen.WetCavernShape.Kind.MONOLITH).get(0);
				this.lookFromFront(server, cave[0], m, 22, 5, 8);
			}
		}, client -> { }, "112_wet_cave_monolith_gate");
		this.add(60, server -> {
			if (cave[0] != null) {
				var m = cave[0].layout().of(com.frostbound.wetcaves.gen.WetCavernShape.Kind.MONOLITH).get(0);
				this.lookFromFront(server, cave[0], m, 9, 12, 2);
			}
		}, client -> { }, "113_wet_cave_monolith_courtyard");
		this.add(60, server -> {
			if (cave[0] != null) {
				var a = cave[0].layout().of(com.frostbound.wetcaves.gen.WetCavernShape.Kind.ALTAR).get(0);
				this.lookFromFront(server, cave[0], a, 10, 4, 2);
			}
		}, client -> { }, "114_wet_cave_altar");
		this.add(60, server -> {
			if (cave[0] != null) {
				var m = cave[0].layout().of(com.frostbound.wetcaves.gen.WetCavernShape.Kind.MONOLITH).get(0);
				this.lookFromFront(server, cave[0], m, 40, 3, 3);
			}
		}, client -> { }, "115_wet_cave_jungle");
		this.add(300, server -> {
			command(server, "frostbound wetweather cloudy");
			if (cave[0] != null) {
				this.lookAt(server, cave[0].x(), cave[0].floorY() + 6, cave[0].z(), cave[0].x() + 40, cave[0].floorY() + 30, cave[0].z(), 0);
			}
		}, client -> { }, "116_wet_cave_clouds");
		this.add(200, server -> command(server, "frostbound wetweather rain"), client -> { }, "117_wet_cave_rain");
	}

	/** Camera at (x, y, z) looking at (tx, ty, tz). */
	private void lookAt(MinecraftServer server, double x, double y, double z, double tx, double ty, double tz, double unused) {
		double dx = tx - x, dy = ty - y, dz = tz - z;
		float yaw = (float) (-Math.toDegrees(Math.atan2(dx, dz)));
		float pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
		this.look(server, x, y, z, yaw, pitch);
	}

	/** Camera {@code distance} out from a landmark, away from the cave's middle, {@code up} over the floor, looking at it {@code at} up. */
	private void lookFromOut(MinecraftServer server, com.frostbound.wetcaves.gen.WetCavernShape.Cave cave,
			com.frostbound.wetcaves.gen.WetCavernShape.Landmark l, double distance, double up, double at) {
		double dx = l.x() - cave.x(), dz = l.z() - cave.z(), len = Math.max(1, Math.sqrt(dx * dx + dz * dz));
		double x = l.x() - dx / len * distance, z = l.z() - dz / len * distance;
		this.lookAt(server, x, cave.floorY() + up, z, l.x(), cave.floorY() + at, l.z(), 0);
	}

	/** Camera {@code distance} in front of a landmark (the way it faces), {@code up} over the floor, looking at it {@code at} up. */
	private void lookFromFront(MinecraftServer server, com.frostbound.wetcaves.gen.WetCavernShape.Cave cave,
			com.frostbound.wetcaves.gen.WetCavernShape.Landmark l, double distance, double up, double at) {
		double x = l.x() + 0.5 + l.facing().getOffsetX() * distance, z = l.z() + 0.5 + l.facing().getOffsetZ() * distance;
		this.lookAt(server, x, cave.floorY() + up, z, l.x() + 0.5, cave.floorY() + at, l.z() + 0.5, 0);
	}

	private void lookFrom(MinecraftServer server, BlockPos floor, double up, float yaw, float pitch) {
		this.look(server, floor.getX() + 0.5, floor.getY() + up, floor.getZ() + 0.5, yaw, pitch);
	}

	/** Spectator camera at an absolute position. */
	private void look(MinecraftServer server, double x, double y, double z, float yaw, float pitch) {
		ServerPlayerEntity player = player(server);
		player.changeGameMode(GameMode.SPECTATOR);
		player.teleport(server.getOverworld(), x, y, z, yaw, pitch);
	}

	private void camera(MinecraftServer server, double x, double y, double z, float yaw, float pitch) {
		ServerPlayerEntity player = player(server);
		player.changeGameMode(GameMode.SPECTATOR);
		player.teleport(server.getOverworld(), x, this.ground + y, z, yaw, pitch);
	}
}
