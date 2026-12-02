package com.frostbound.client.livingtrees;

import com.frostbound.Frostbound;
import com.frostbound.client.blockbench.BlockbenchModels;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.livingtrees.LivingNodeEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws a living node: its model turned to face out of the bark along the node's normal (on top of a block, on a side or
 * across an edge), cracking in three stages as it's hit, its glowing parts drawn full-bright over it and pulsing. A hit
 * shakes it; while it ruptures it swells and shudders harder until it bursts.
 */
public class LivingNodeRenderer extends EntityRenderer<LivingNodeEntity> {
	private static final Identifier[] CRACKS = {
			Frostbound.id("textures/entity/living_node_cracks_1.png"),
			Frostbound.id("textures/entity/living_node_cracks_2.png"),
			Frostbound.id("textures/entity/living_node_cracks_3.png")};
	private static final Identifier GLOW = Frostbound.id("textures/entity/living_node_glow.png");

	/** The model is drawn this much bigger than it was made. */
	private static final float SIZE = 1.3f;

	private final LivingNodeModel model;

	public LivingNodeRenderer(EntityRendererFactory.Context context, LivingNodeModel model) {
		super(context);
		this.model = model;
		this.shadowRadius = 0;
	}

	@Override
	public void render(LivingNodeEntity node, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light) {
		Vec3i n = node.normal();
		Vector3f normal = new Vector3f(n.getX(), n.getY(), n.getZ()).normalize();
		Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), normal);
		float age = node.age + tickDelta;
		int ruptureTicks = Math.max(1, FrostboundConfig.get().livingTrees.nodeRuptureTicks);
		float rupture = node.rupture() < 0 ? 0 : MathHelper.clamp((node.rupture() + tickDelta) / ruptureTicks, 0, 1);

		// Look at the viewer: their direction in the node's own frame (+Y out of the bark), as tilts of the eye.
		Entity viewer = MinecraftClient.getInstance().getCameraEntity();
		if (viewer != null) {
			Vec3d d = viewer.getEyePos().subtract(node.centre());
			Vector3f local = new Quaternionf(turn).conjugate().transform(new Vector3f((float) d.x, (float) d.y, (float) d.z));
			float up = Math.max(0.2f, local.y);
			this.model.lookPitch = MathHelper.clamp(-(float) Math.atan2(local.z, up), -0.6f, 0.6f);
			this.model.lookRoll = MathHelper.clamp(-(float) Math.atan2(local.x, up), -0.6f, 0.6f);
		}
		this.model.rupture = rupture;

		matrices.push();
		Vec3d surface = node.surface().subtract(node.getLerpedPos(tickDelta));
		matrices.translate(surface.x, surface.y, surface.z);
		matrices.multiply(turn);
		// A hit's shake, and the rupture's shudder, growing as it nears the burst.
		float shake = node.shake(tickDelta) * 0.05f + rupture * 0.07f;
		if (shake > 0) {
			matrices.translate(MathHelper.sin(age * 7.3f) * shake, 0, MathHelper.cos(age * 9.1f) * shake);
		}
		float swell = SIZE * (1.0f + rupture * 0.3f);
		matrices.scale(swell, swell, swell);
		matrices.scale(-1.0f, -1.0f, 1.0f);
		matrices.translate(0.0f, -1.501f, 0.0f);
		this.model.setAngles(node, 0, 0, age, 0, 0);
		this.model.render(matrices, consumers.getBuffer(this.model.getLayer(this.getTexture(node))), light, OverlayTexture.DEFAULT_UV, -1);
		// The glow: full-bright, pulsing with the breath, flaring as it ruptures.
		float pulse = 0.55f + 0.2f * MathHelper.sin(age * 0.16f) + rupture * 0.45f;
		int bright = (int) (MathHelper.clamp(pulse, 0, 1) * 255);
		this.model.render(matrices, consumers.getBuffer(RenderLayer.getEyes(GLOW)), 0xF000F0, OverlayTexture.DEFAULT_UV,
				ColorHelper.Argb.getArgb(255, bright, bright, bright));
		matrices.pop();
		super.render(node, yaw, tickDelta, matrices, consumers, light);
	}

	@Override
	public Identifier getTexture(LivingNodeEntity node) {
		int stage = (int) (node.cracks() * 3.999f);
		return stage == 0 ? BlockbenchModels.texture(LivingNodeModel.ID) : CRACKS[stage - 1];
	}
}
