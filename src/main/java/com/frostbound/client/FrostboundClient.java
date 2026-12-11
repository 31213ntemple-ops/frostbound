package com.frostbound.client;

import com.frostbound.client.addons.AddonSlotTooltips;
import com.frostbound.client.alpha.AlphaWolfClient;
import com.frostbound.habanero.Habaneros;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;
import com.frostbound.client.blockbench.BlockbenchModels;
import com.frostbound.client.campfire.FireStarterMinigame;
import com.frostbound.client.campfire.WarmthRing;
import com.frostbound.client.imbuement.FrostParticles;
import com.frostbound.client.imbuement.FrostRenderLayers;
import com.frostbound.client.imbuement.FrostStars;
import com.frostbound.client.imbuement.ImbuementScreen;
import com.frostbound.client.mushrooms.SporeCounterHud;
import com.frostbound.client.mushrooms.SproutCountdownRenderer;
import com.frostbound.imbuement.Imbuement;
import com.frostbound.client.vessels.VesselClient;
import com.frostbound.drycaves.DryCaves;
import com.frostbound.environment.SnowyPlants;
import com.frostbound.items.FrostboundItems;
import com.frostbound.mushrooms.GiantMushrooms;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.block.Block;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.entity.WitherSkeletonEntityRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.ModelRotation;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Client entrypoint. */
public class FrostboundClient implements ClientModInitializer {
	private static final Identifier SNOW_LAYER = Identifier.ofVanilla("block/snow_height2");

	@Override
	public void onInitializeClient() {
		// Thrown ice balls draw as their item, like snowballs.
		EntityRendererRegistry.register(FrostboundItems.ICE_BALL_ENTITY, FlyingItemEntityRenderer::new);

		// Hearts: the frozen heart in the HUD, vessel tooltips, the totem-style pop.
		VesselClient.init();

		// The fire-starting minigame: the bar under the crosshair while you use a fire starter.
		FireStarterMinigame.init();
		// The ring round lit campfires marking where they warm you (with Tough As Nails).
		WarmthRing.init();

		// The Alpha Wolf and its pack, the Mark of the Pack key, Draining Bite's hollow hearts (in InGameHudMixin).
		AlphaWolfClient.init();

		// Giant mushrooms: the countdown over each sprout, the sprouts' see-through (vanilla mushroom) model, the spore counter.
		SproutCountdownRenderer.init();
		SporeCounterHud.init();
		BlockRenderLayerMap.INSTANCE.putBlock(GiantMushrooms.SPROUT, RenderLayer.getCutout());
		// Living trees: the blue leaves are cut out like vanilla's.
		BlockRenderLayerMap.INSTANCE.putBlock(com.frostbound.livingtrees.LivingTrees.LIVING_LEAVES, RenderLayer.getCutoutMipped());
		// The Altar of the Ancients: its leaves and hanging roots are cut out.
		BlockRenderLayerMap.INSTANCE.putBlock(com.frostbound.altar.AncientAltar.ANCIENT_ALTAR, RenderLayer.getCutout());
		// The altar's floating offering icons, the hover line, sneak-use and its screen.
		com.frostbound.client.altar.AltarClient.init();
		com.frostbound.client.wetcaves.WetCavesClient.init();
		// The living trees' nodes: their Blockbench model, turned to face out of the bark.
		net.minecraft.client.render.entity.model.EntityModelLayer nodeLayer = BlockbenchModels.registerLayer(com.frostbound.client.livingtrees.LivingNodeModel.ID);
		EntityRendererRegistry.register(com.frostbound.livingtrees.LivingTrees.LIVING_NODE, ctx -> new com.frostbound.client.livingtrees.LivingNodeRenderer(ctx,
				new com.frostbound.client.livingtrees.LivingNodeModel(ctx.getPart(nodeLayer))));

		// Dry Forested Caves: the wither skeleton variants look like wither skeletons (their kit tells them apart).
		for (var type : java.util.List.of(DryCaves.WITHER_MINION, DryCaves.WITHER_SOLDIER, DryCaves.WITHER_ARCHER, DryCaves.WITHER_MAGE)) {
			EntityRendererRegistry.register(type, WitherSkeletonEntityRenderer::new);
		}

		// Entity models made in Blockbench (src/main/blockbench/entity): dropped on reload so F3+T picks up a re-import.
		BlockbenchModels.init();

		// The cave gear (the Savanna Bow's draw, mushroom break power), the Vision Dash, the alchemy station.
		com.frostbound.client.cavegear.CaveGearClient.init();
		com.frostbound.client.locators.LocatorsClient.init();
		com.frostbound.client.scrolls.VisionDashClient.init();
		com.frostbound.client.alchemy.AlchemyClient.init();

		// Item passives (e.g. copper's Conductivity) at the top of tooltips.
		PassiveTooltips.init();

		// The imbuement table's screen; Cold/Icy/Frozen armour's stars, frost (mixin.imbuement.client) and snowflakes.
		HandledScreens.register(Imbuement.SCREEN_HANDLER, ImbuementScreen::new);
		FrostStars.init();
		// Add-on slots ("[🔥] [ ]") under the stats; after FrostStars so they follow the durability line.
		AddonSlotTooltips.init();
		// The habanero crop and wild bush are cut out of their textures.
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getCutout(), Habaneros.HABANERO_CROP, Habaneros.WILD_HABANERO);
		FrostParticles.init();
		FrostRenderLayers.init();

		// Snowy plants: wrap the model of every "snowy=true" plant state so it also draws a
		// thin snow layer. Vanilla's blockstate files already match the snowy states (they
		// don't mention the property), so no new model or blockstate files are needed.
		ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> {
			ModelIdentifier id = context.topLevelId();
			if (model == null || id == null || !isSnowyPlantState(id)) {
				return model;
			}
			BakedModel snow = context.baker().bake(SNOW_LAYER, ModelRotation.X0_Y0);
			return snow == null ? model : new SnowyPlantModel(model, snow);
		}));
	}

	private static boolean isSnowyPlantState(ModelIdentifier id) {
		String variant = id.getVariant();
		if (!variant.contains("snowy=true") || variant.contains("half=upper")) {
			return false;
		}
		Block block = Registries.BLOCK.get(id.id());
		return SnowyPlants.isSnowloggable(block);
	}
}
