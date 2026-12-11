package com.frostbound.client.wetcaves;

import com.frostbound.Frostbound;
import com.frostbound.client.blockbench.BlockbenchEntityRenderer;
import com.frostbound.client.blockbench.BlockbenchModels;
import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.mobs.CryptidEchoEntity;
import com.frostbound.wetcaves.mobs.EntrapArrowEntity;
import com.frostbound.wetcaves.mobs.ForestlingEntity;
import com.frostbound.wetcaves.mobs.ThrownGlyphEntity;
import com.frostbound.wetcaves.mobs.WardShieldEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ProjectileEntityRenderer;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.ArmorEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/** Renderers for the Wet Caves' mobs and their projectiles. */
public final class WetCaveRenderers {
	private WetCaveRenderers() {}

	static Identifier texture(String name) {
		return Frostbound.id("textures/entity/" + name + ".png");
	}

	/** A Wet Caves humanoid: its Blockbench biped model, armour, held items, and its runes and eyes drawn full-bright. */
	public static class TreeMob<T extends HostileEntity, M extends TreeMobModel<T>> extends BipedEntityRenderer<T, M> {
		private final Identifier texture;
		private final float scale;

		public TreeMob(EntityRendererFactory.Context ctx, M model, String name, boolean glows) {
			this(ctx, model, name, glows, 1);
		}

		/** Drawn {@code scale} times the model's size (a brute a size up). */
		public TreeMob(EntityRendererFactory.Context ctx, M model, String name, boolean glows, float scale) {
			super(ctx, model, 0.5f * scale);
			this.texture = texture(name);
			this.scale = scale;
			this.addFeature(new ArmorFeatureRenderer<>(this, new ArmorEntityModel<>(ctx.getPart(EntityModelLayers.ZOMBIE_INNER_ARMOR)),
					new ArmorEntityModel<>(ctx.getPart(EntityModelLayers.ZOMBIE_OUTER_ARMOR)), ctx.getModelManager()));
			if (glows) {
				this.addFeature(new Glow<>(this, texture(name + "_glow")));
			}
		}

		@Override
		public Identifier getTexture(T entity) {
			return this.texture;
		}

		@Override
		protected void scale(T entity, MatrixStack matrices, float amount) {
			matrices.scale(this.scale, this.scale, this.scale);
		}
	}

	/** What glows on a mob (its glow texture, drawn full-bright); hidden while it's invisible. */
	public static class Glow<T extends LivingEntity, M extends EntityModel<T>> extends EyesFeatureRenderer<T, M> {
		private final RenderLayer layer;

		public Glow(FeatureRendererContext<T, M> context, Identifier texture) {
			super(context);
			this.layer = RenderLayer.getEyes(texture);
		}

		@Override
		public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, T entity, float limbAngle, float limbDistance,
				float tickDelta, float animationProgress, float headYaw, float headPitch) {
			if (!entity.isInvisible()) {
				super.render(matrices, vertexConsumers, light, entity, limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
			}
		}

		@Override
		public RenderLayer getEyesTexture() {
			return this.layer;
		}
	}

	/**
	 * The Exalted Cryptid's echoes: its dash echoes look just like it (so its swap keeps you guessing); the anchor is
	 * a pale, see-through spectre.
	 */
	public static class Echo extends TreeMob<CryptidEchoEntity, WetCaveModels.Cryptid<CryptidEchoEntity>> {
		private static final Identifier SPECTRE = texture("cryptid_echo");
		private static final Identifier EXALTED = texture("exalted_cryptid");

		public Echo(EntityRendererFactory.Context ctx, EntityModelLayer layer) {
			super(ctx, new WetCaveModels.Cryptid<>(ctx.getPart(layer), "exalted_cryptid"), "exalted_cryptid", true, EXALTED_SCALE);
		}

		@Override
		public Identifier getTexture(CryptidEchoEntity entity) {
			return entity.isAnchor() ? SPECTRE : EXALTED;
		}

		@Override
		protected RenderLayer getRenderLayer(CryptidEchoEntity entity, boolean showBody, boolean translucent, boolean showOutline) {
			if (entity.isAnchor() && showBody) {
				return RenderLayer.getEntityTranslucent(SPECTRE);
			}
			return super.getRenderLayer(entity, showBody, translucent, showOutline);
		}
	}

	/** The Exalted Cryptid (and its echoes) stand a little taller than the Archaic one. */
	public static final float EXALTED_SCALE = 1.08f;
	/** The Cryptic Husk is a husk, a size up. */
	public static final float HUSK_SCALE = 1.0625f;
	/** The Piglin Commander is a brute a size up. */
	public static final float COMMANDER_SCALE = 1.12f;
	/** The Forestling (a frog's shape) is drawn bigger than a frog. */
	public static final float FORESTLING_SCALE = 1.5f;

	/** The Forestling, with its glowing eyes. */
	public static class Forestling extends BlockbenchEntityRenderer<ForestlingEntity, ForestlingModel> {
		public Forestling(EntityRendererFactory.Context ctx, EntityModelLayer layer) {
			super(ctx, new ForestlingModel(ctx.getPart(layer)), 0.4f * FORESTLING_SCALE);
			this.addFeature(new Glow<>(this, texture("forestling_glow")));
		}

		@Override
		protected void scale(ForestlingEntity entity, MatrixStack matrices, float amount) {
			matrices.scale(FORESTLING_SCALE, FORESTLING_SCALE, FORESTLING_SCALE);
		}
	}

	/**
	 * A Reclaimed Skeleton's shield: a carved bark tablet on its orbit (worked out per frame from the skeleton, so it
	 * never lags), its glyph glowing; the one to break next is marked in gold. A wrong hit makes it shudder red.
	 */
	public static class WardShield extends EntityRenderer<WardShieldEntity> {
		private static final Identifier PLAIN = texture("ward_shield"), MARKED = texture("ward_shield_marked");
		private static final RenderLayer PLAIN_GLOW = RenderLayer.getEyes(texture("ward_shield_glow"));
		private static final RenderLayer MARKED_GLOW = RenderLayer.getEyes(texture("ward_shield_marked_glow"));
		private final ModelPart tablet;

		public WardShield(EntityRendererFactory.Context ctx, EntityModelLayer layer) {
			super(ctx);
			this.tablet = ctx.getPart(layer).getChild("tablet");
			this.shadowRadius = 0.2f;
		}

		@Override
		public void render(WardShieldEntity shield, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
			Entity owner = shield.owner();
			matrices.push();
			float facing = shield.getYaw(tickDelta);
			if (owner != null) {
				Vec3d at = WardShieldEntity.orbit(owner, shield.index(), tickDelta).subtract(shield.getLerpedPos(tickDelta));
				matrices.translate(at.x, at.y, at.z);
				facing = WardShieldEntity.facing(owner, shield.index(), tickDelta);
			}
			int since = shield.age - shield.wrongHitAge;
			boolean shudder = since >= 0 && since < 8;
			matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - facing));
			if (shudder) {
				matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) Math.sin((since + tickDelta) * 2.5) * 8 * (1 - since / 8f)));
			}
			matrices.scale(-1, -1, 1);
			matrices.translate(0, -1.501, 0);
			boolean marked = shield.isMarked();
			int overlay = OverlayTexture.getUv(0, shudder);
			this.tablet.render(matrices, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(marked ? MARKED : PLAIN)), light, overlay);
			this.tablet.render(matrices, buffers.getBuffer(marked ? MARKED_GLOW : PLAIN_GLOW), 0xF000F0, OverlayTexture.DEFAULT_UV);
			matrices.pop();
			super.render(shield, yaw, tickDelta, matrices, buffers, light);
		}

		@Override
		public Identifier getTexture(WardShieldEntity entity) {
			return entity.isMarked() ? MARKED : PLAIN;
		}
	}

	/** An Ancient Glyph in flight: the block itself, small and tumbling along its arc. */
	public static class ThrownGlyph extends EntityRenderer<ThrownGlyphEntity> {
		private final BlockRenderManager blocks;

		public ThrownGlyph(EntityRendererFactory.Context ctx) {
			super(ctx);
			this.blocks = ctx.getBlockRenderManager();
		}

		@Override
		public void render(ThrownGlyphEntity glyph, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
			float t = glyph.age + tickDelta;
			Vec3d at = glyph.at(t).subtract(glyph.getLerpedPos(tickDelta));
			matrices.push();
			matrices.translate(at.x, at.y + 0.25, at.z);
			matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t * 18));
			matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t * 11));
			matrices.scale(0.5f, 0.5f, 0.5f);
			matrices.translate(-0.5, -0.5, -0.5);
			this.blocks.renderBlockAsEntity(WetCaves.ANCIENT_GLYPH.getDefaultState(), matrices, buffers, 0xF000F0, OverlayTexture.DEFAULT_UV);
			matrices.pop();
			super.render(glyph, yaw, tickDelta, matrices, buffers, light);
		}

		@Override
		public Identifier getTexture(ThrownGlyphEntity entity) {
			return Identifier.ofVanilla("textures/atlas/blocks.png");
		}
	}

	/** The Archaic Cryptid's arrow of entrapment: a tipped arrow with a vine-green head. */
	public static class EntrapArrow extends ProjectileEntityRenderer<EntrapArrowEntity> {
		private static final Identifier TEXTURE = Identifier.ofVanilla("textures/entity/projectiles/tipped_arrow.png");

		public EntrapArrow(EntityRendererFactory.Context ctx) {
			super(ctx);
		}

		@Override
		public Identifier getTexture(EntrapArrowEntity entity) {
			return TEXTURE;
		}
	}

	/** Registers the models' layers (all Blockbench projects of {@code tools/WetCaveMobModels.java}). */
	static EntityModelLayer layer(String name) {
		return BlockbenchModels.registerLayer(Frostbound.id(name));
	}
}
