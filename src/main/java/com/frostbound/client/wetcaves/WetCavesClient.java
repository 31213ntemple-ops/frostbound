package com.frostbound.client.wetcaves;

import com.frostbound.Frostbound;
import com.frostbound.wetcaves.Entrapment;
import com.frostbound.wetcaves.WetCaves;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.ShieldEntityModel;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** The Wet Caves on the client: the mobs' models and renderers, the copper shield, and the Entrapment overlay. */
public final class WetCavesClient {
	private static final Identifier OUTLINE = Frostbound.id("textures/misc/entrapment_outline.png");
	private static final Identifier COPPER_SHIELD = Frostbound.id("textures/entity/copper_shield.png");
	private static ShieldEntityModel shieldModel;

	/** The local player's strain (mirroring the server's count, for the overlay) and where it was last tick. */
	private static double strain;
	private static Vec3d last;
	private static float shown;

	private WetCavesClient() {}

	public static void init() {
		EntityModelLayer zombie = WetCaveRenderers.layer("overgrown_zombie");
		EntityModelLayer skeleton = WetCaveRenderers.layer("reclaimed_skeleton");
		EntityModelLayer forestling = WetCaveRenderers.layer("forestling");
		EntityModelLayer husk = WetCaveRenderers.layer("cryptic_husk");
		EntityModelLayer archaic = WetCaveRenderers.layer("archaic_cryptid");
		EntityModelLayer son = WetCaveRenderers.layer("son_of_the_forest");
		EntityModelLayer disciple = WetCaveRenderers.layer("ancient_disciple");
		EntityModelLayer exalted = WetCaveRenderers.layer("exalted_cryptid");
		EntityModelLayer commander = WetCaveRenderers.layer("piglin_commander");
		EntityModelLayer shield = WetCaveRenderers.layer("ward_shield");

		EntityRendererRegistry.register(WetCaves.OVERGROWN_ZOMBIE, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.OvergrownZombie(ctx.getPart(zombie)), "overgrown_zombie", true));
		EntityRendererRegistry.register(WetCaves.RECLAIMED_SKELETON, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.ReclaimedSkeleton(ctx.getPart(skeleton)), "reclaimed_skeleton", true));
		EntityRendererRegistry.register(WetCaves.FORESTLING, ctx -> new WetCaveRenderers.Forestling(ctx, forestling));
		EntityRendererRegistry.register(WetCaves.CRYPTIC_HUSK, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.CrypticHusk(ctx.getPart(husk)), "cryptic_husk", true, WetCaveRenderers.HUSK_SCALE));
		EntityRendererRegistry.register(WetCaves.ARCHAIC_CRYPTID, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.Cryptid<>(ctx.getPart(archaic), "archaic_cryptid"), "archaic_cryptid", true));
		EntityRendererRegistry.register(WetCaves.SON_OF_THE_FOREST, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.SonOfTheForest(ctx.getPart(son)), "son_of_the_forest", true));
		EntityRendererRegistry.register(WetCaves.ANCIENT_DISCIPLE, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.AncientDisciple(ctx.getPart(disciple)), "ancient_disciple", true));
		EntityRendererRegistry.register(WetCaves.EXALTED_CRYPTID, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.Cryptid<>(ctx.getPart(exalted), "exalted_cryptid"), "exalted_cryptid", true, WetCaveRenderers.EXALTED_SCALE));
		EntityRendererRegistry.register(WetCaves.CRYPTID_ECHO, ctx -> new WetCaveRenderers.Echo(ctx, exalted));
		EntityRendererRegistry.register(WetCaves.PIGLIN_COMMANDER, ctx -> new WetCaveRenderers.TreeMob<>(ctx,
				new WetCaveModels.PiglinCommander(ctx.getPart(commander)), "piglin_commander", false, WetCaveRenderers.COMMANDER_SCALE));
		EntityRendererRegistry.register(WetCaves.WARD_SHIELD, ctx -> new WetCaveRenderers.WardShield(ctx, shield));
		EntityRendererRegistry.register(WetCaves.THROWN_GLYPH, WetCaveRenderers.ThrownGlyph::new);
		EntityRendererRegistry.register(WetCaves.ENTRAP_SEED, FlyingItemEntityRenderer::new);
		EntityRendererRegistry.register(WetCaves.ENTRAP_ARROW, WetCaveRenderers.EntrapArrow::new);

		// The copper shield: drawn like the vanilla shield, in copper.
		ModelPredicateProviderRegistry.register(WetCaves.COPPER_SHIELD, Identifier.ofVanilla("blocking"),
				(stack, world, entity, seed) -> entity != null && entity.isUsingItem() && entity.getActiveItem() == stack ? 1.0f : 0.0f);
		BuiltinItemRendererRegistry.INSTANCE.register(WetCaves.COPPER_SHIELD, (stack, mode, matrices, buffers, light, overlay) -> {
			if (shieldModel == null) {
				shieldModel = new ShieldEntityModel(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.SHIELD));
			}
			matrices.push();
			matrices.scale(1.0f, -1.0f, -1.0f);
			VertexConsumer consumer = ItemRenderer.getDirectItemGlintConsumer(buffers, RenderLayer.getEntitySolid(COPPER_SHIELD), true, stack.hasGlint());
			shieldModel.getHandle().render(matrices, consumer, light, overlay);
			shieldModel.getPlate().render(matrices, consumer, light, overlay);
			matrices.pop();
		});

		CaveWeatherClient.init();
		ClientTickEvents.END_CLIENT_TICK.register(client -> tickStrain(client.player));
		HudRenderCallback.EVENT.register((context, tickCounter) -> renderOverlay(context, tickCounter.getTickDelta(false)));
	}

	/** Counts the local player's strain while entrapped, as the server does, for the vines on screen. */
	static void tickStrain(PlayerEntity player) {
		if (player == null || !Entrapment.isEntrapped(player)) {
			strain = 0;
			last = null;
			shown = Math.max(0, shown - 0.08f);
			return;
		}
		Vec3d now = player.getPos();
		if (last != null) {
			strain += Entrapment.strainOf(now.subtract(last));
		}
		last = now;
		double per = Math.max(0.25, WetCaves.options().entrapmentStrainPerHurt);
		if (strain >= per) {
			strain -= per;
		}
		// The vines are always there while entrapped, and close in as the strain builds toward the next bite.
		float target = 0.35f + 0.65f * (float) (strain / per);
		shown += (target - shown) * 0.35f;
	}

	static void renderOverlay(DrawContext context, float tickDelta) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (shown <= 0.01f || client.options.hudHidden) {
			return;
		}
		int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		context.setShaderColor(1.0f, 1.0f, 1.0f, MathHelper.clamp(shown, 0, 1));
		context.drawTexture(OUTLINE, 0, 0, -90, 0.0f, 0.0f, w, h, w, h);
		context.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
		RenderSystem.disableBlend();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
	}

	/** Exposed for scene shots: the overlay's current strength. */
	public static float overlay() {
		return shown;
	}
}
