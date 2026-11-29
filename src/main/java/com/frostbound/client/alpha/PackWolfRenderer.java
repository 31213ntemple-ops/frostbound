package com.frostbound.client.alpha;

import com.frostbound.Frostbound;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.MinecraftClient;
import com.frostbound.alpha.AlphaWolfEntity;
import com.frostbound.alpha.PackWolfEntity;
import com.frostbound.alpha.WolfAction;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Pack wolves and the Alpha, posed by {@link PackWolfModel}.
 *
 *  - Awake, a pack wolf wears its coat's angry texture (red eyes, bared teeth); asleep, its calm coat
 *    with the eyes shut (textures/entity/wolf_sleeping/).
 *  - The Alpha has a coat of its own (textures/entity/alpha_wolf.png: the black wolf with a
 *    frost-tipped ruff and a scarred eye) and eyes that burn full-bright in the dark, which snap open
 *    as it wakes. Bloodied, embers drift from them (see AlphaWolfEntity's client tick).
 *  - The Alpha wears spiked armour over its coat ({@link AlphaArmorFeatureRenderer}, made in Blockbench).
 *  - A downed wolf (phase 1) falls onto its side, and rolls back up as it gets up.
 *  - Summoned wolves are tinted frost-pale (and shed snowflakes, see PackWolfEntity's client tick).
 *  - The Siphon (phase 3): a wolf being drained has an ash-grey copy of its own coat faded in over it
 *    ({@link DrainedTextures}) and withers smaller; the Alpha, for every wolf it has fed on, darkens,
 *    glows with crimson veins (an emissive layer, textures/entity/alpha_wolf_veins.png, pulsing with its
 *    heartbeat), and swells for a moment each time it feeds (its size grows on the server).
 */
public class PackWolfRenderer extends MobEntityRenderer<PackWolfEntity, PackWolfModel> {
	private static final RenderLayer ALPHA_EYES = RenderLayer.getEyes(Frostbound.id("textures/entity/alpha_wolf_eyes.png"));
	private static final Identifier ALPHA = Frostbound.id("textures/entity/alpha_wolf.png");
	private static final Identifier ALPHA_SLEEPING = Frostbound.id("textures/entity/alpha_wolf_sleeping.png");
	private static final RenderLayer VEINS = RenderLayer.getEyes(Frostbound.id("textures/entity/alpha_wolf_veins.png"));
	/** Stacks at which the Alpha's change is at its fullest. */
	static final float FULL_STACKS = 8.0f;
	/** Ticks the swell lasts each time it feeds. */
	static final float FED_TICKS = 14.0f;

	public PackWolfRenderer(EntityRendererFactory.Context context) {
		super(context, new PackWolfModel(context.getPart(EntityModelLayers.WOLF)), 0.5f);
		this.addFeature(new AlphaArmorFeatureRenderer(this, context.getPart(AlphaArmorFeatureRenderer.layer)));
		this.addFeature(new EyesFeatureRenderer<>(this) {
			@Override
			public void render(MatrixStack matrices, VertexConsumerProvider vertices, int light, PackWolfEntity wolf, float limbAngle,
					float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
				if (wolf instanceof AlphaWolfEntity && eyesOpen(wolf, tickDelta)) {
					super.render(matrices, vertices, light, wolf, limbAngle, limbDistance, tickDelta, animationProgress, headYaw, headPitch);
				}
			}

			@Override
			public RenderLayer getEyesTexture() {
				return ALPHA_EYES;
			}
		});
		// The Siphon: the colour draining out of a wolf.
		this.addFeature(new FeatureRenderer<>(this) {
			@Override
			public void render(MatrixStack matrices, VertexConsumerProvider vertices, int light, PackWolfEntity wolf, float limbAngle,
					float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
				float drain = wolf.drain();
				if (drain <= 0.0f || wolf instanceof AlphaWolfEntity) {
					return;
				}
				Identifier ash = DrainedTextures.ash(PackWolfRenderer.this.getTexture(wolf));
				int alpha = Math.round(MathHelper.clamp(drain * 1.15f, 0.0f, 1.0f) * 255.0f);
				this.getContextModel().render(matrices, vertices.getBuffer(RenderLayer.getEntityTranslucent(ash)), light,
						OverlayTexture.DEFAULT_UV, ColorHelper.Argb.getArgb(alpha, 255, 255, 255));
			}
		});
		// The Siphon: the stolen life burning in the Alpha's veins.
		this.addFeature(new FeatureRenderer<>(this) {
			@Override
			public void render(MatrixStack matrices, VertexConsumerProvider vertices, int light, PackWolfEntity wolf, float limbAngle,
					float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
				if (!(wolf instanceof AlphaWolfEntity alpha)) {
					return;
				}
				float glow = veinGlow(alpha, tickDelta);
				if (glow <= 0.0f) {
					return;
				}
				this.getContextModel().render(matrices, vertices.getBuffer(VEINS), light, OverlayTexture.DEFAULT_UV,
						ColorHelper.Argb.fromFloats(1.0f, glow, glow, glow));
			}
		});
	}

	/** How brightly the Alpha's veins burn: with what it has fed on, with its heartbeat, and in a flare as it feeds. */
	static float veinGlow(AlphaWolfEntity alpha, float tickDelta) {
		int stacks = alpha.siphonStacks();
		float fed = fedPulse(alpha, tickDelta);
		float base = stacks > 0 ? 0.35f + 0.65f * Math.min(1.0f, stacks / FULL_STACKS)
				: alpha.getAction() == WolfAction.SIPHONING ? 0.18f : 0.0f;
		if (base <= 0.0f && fed <= 0.0f) {
			return 0.0f;
		}
		float time = alpha.age + tickDelta;
		// A heartbeat: two quick thumps, then a rest.
		float beat = time % 24.0f;
		float thump = Math.max(bump(beat, 0.0f), 0.7f * bump(beat, 5.0f));
		return MathHelper.clamp(base * (0.75f + 0.25f * thump) + 0.5f * fed, 0.0f, 1.0f);
	}

	private static float bump(float t, float at) {
		float d = (t - at) / 3.0f;
		return d < 0.0f || d > 1.0f ? 0.0f : MathHelper.sin(d * (float) Math.PI);
	}

	/** 1 the moment it feeds, easing back to 0 over {@link #FED_TICKS}. */
	static float fedPulse(AlphaWolfEntity alpha, float tickDelta) {
		float since = alpha.age - alpha.fedAge() + tickDelta;
		return since < 0.0f || since > FED_TICKS ? 0.0f : 1.0f - since / FED_TICKS;
	}

	/** The drained wolf withers; the Alpha swells as it feeds. */
	@Override
	protected void scale(PackWolfEntity wolf, MatrixStack matrices, float amount) {
		super.scale(wolf, matrices, amount);
		float s = 1.0f;
		if (wolf instanceof AlphaWolfEntity alpha) {
			float fed = fedPulse(alpha, MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false));
			s += 0.08f * fed * fed;
		} else if (wolf.drain() > 0.0f) {
			s -= 0.15f * wolf.drain();
		}
		if (s != 1.0f) {
			matrices.scale(s, s, s);
		}
	}

	/** Frost-pale: a summoned wolf, not one of the pack the Alpha started with. */
	public static final int SUMMONED_TINT = 0xFFCCDCF2;
	/** Ticks to fall onto its side (or roll back up). */
	private static final float FALL_TICKS = 8.0f;

	@Override
	public void render(PackWolfEntity wolf, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertices, int light) {
		int tint = -1;
		if (wolf.isSummoned()) {
			tint = SUMMONED_TINT;
		} else if (wolf instanceof AlphaWolfEntity alpha && alpha.siphonStacks() > 0) {
			// Darker and redder for every wolf it has fed on.
			float t = Math.min(1.0f, alpha.siphonStacks() / FULL_STACKS) * 0.55f;
			tint = ColorHelper.Argb.fromFloats(1.0f, 1.0f - t * 0.35f, 1.0f - t * 0.75f, 1.0f - t * 0.7f);
		}
		this.model.setColorMultiplier(tint);
		super.render(wolf, yaw, tickDelta, matrices, vertices, light);
	}

	@Override
	protected void setupTransforms(PackWolfEntity wolf, MatrixStack matrices, float animationProgress, float bodyYaw, float tickDelta, float scale) {
		super.setupTransforms(wolf, matrices, animationProgress, bodyYaw, tickDelta, scale);
		float fallen = 0.0f;
		if (wolf.getAction() == WolfAction.DOWNED) {
			fallen = MathHelper.clamp(wolf.actionProgress(tickDelta) / FALL_TICKS, 0.0f, 1.0f);
		} else if (wolf.getAction() == WolfAction.WAKING && wolf.previousAction() == WolfAction.DOWNED) {
			fallen = 1.0f - MathHelper.clamp(wolf.actionProgress(tickDelta) / FALL_TICKS, 0.0f, 1.0f);
		}
		if (fallen > 0.0f) {
			float eased = fallen * fallen * (3.0f - 2.0f * fallen);
			// Like a vanilla death: over onto its side, and still breathing.
			matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(eased * 88.0f));
		}
	}

	/** Shut while asleep; they open a few ticks into waking up. */
	static boolean eyesOpen(PackWolfEntity wolf, float tickDelta) {
		WolfAction action = wolf.getAction();
		return action != WolfAction.SLEEPING && action != WolfAction.DOWNED
				&& !(action == WolfAction.WAKING && wolf.actionProgress(tickDelta) < 6.0f);
	}

	@Override
	protected float getAnimationProgress(PackWolfEntity wolf, float tickDelta) {
		return wolf.getTailAngle();
	}

	@Override
	public Identifier getTexture(PackWolfEntity wolf) {
		boolean open = eyesOpen(wolf, 0.0f);
		if (wolf instanceof AlphaWolfEntity) {
			return open ? ALPHA : ALPHA_SLEEPING;
		}
		if (!open) {
			Identifier wild = wolf.getVariant().value().getWildTextureId();
			if (Identifier.DEFAULT_NAMESPACE.equals(wild.getNamespace())) {
				String file = wild.getPath().substring(wild.getPath().lastIndexOf('/') + 1);
				return Frostbound.id("textures/entity/wolf_sleeping/" + file);
			}
			return wild;
		}
		return wolf.getVariant().value().getAngryTextureId();
	}
}
