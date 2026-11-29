package com.frostbound.client.scrolls;

import com.frostbound.scrolls.VisionEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** The vision: its player's skin and arm shape, see-through and tinted a pale violet, standing as the player stood. */
public class VisionRenderer extends LivingEntityRenderer<VisionEntity, PlayerEntityModel<VisionEntity>> {
	/** ARGB the vision is drawn with: about half see-through, a little violet. */
	private static final int TINT = 0x99D8C8FF;

	private final PlayerEntityModel<VisionEntity> wide;
	private final PlayerEntityModel<VisionEntity> slim;

	public VisionRenderer(EntityRendererFactory.Context context) {
		super(context, new Ghost(context.getPart(EntityModelLayers.PLAYER), false), 0.0f);
		wide = model;
		slim = new Ghost(context.getPart(EntityModelLayers.PLAYER_SLIM), true);
	}

	private static SkinTextures skin(VisionEntity vision) {
		UUID owner = vision.getOwnerUuid().orElse(null);
		MinecraftClient client = MinecraftClient.getInstance();
		PlayerListEntry entry = owner == null || client.getNetworkHandler() == null ? null : client.getNetworkHandler().getPlayerListEntry(owner);
		return entry != null ? entry.getSkinTextures() : DefaultSkinHelper.getSkinTextures(owner == null ? vision.getUuid() : owner);
	}

	@Override
	public void render(VisionEntity vision, float yaw, float tickDelta, MatrixStack matrices, net.minecraft.client.render.VertexConsumerProvider consumers, int light) {
		model = skin(vision).model() == SkinTextures.Model.SLIM ? slim : wide;
		super.render(vision, yaw, tickDelta, matrices, consumers, light);
	}

	@Override
	public Identifier getTexture(VisionEntity vision) {
		return skin(vision).texture();
	}

	@Nullable
	@Override
	protected RenderLayer getRenderLayer(VisionEntity vision, boolean showBody, boolean translucent, boolean showOutline) {
		return RenderLayer.getItemEntityTranslucentCull(getTexture(vision));
	}

	@Override
	protected boolean hasLabel(VisionEntity vision) {
		return false;
	}

	@Override
	protected void scale(VisionEntity vision, MatrixStack matrices, float amount) {
		matrices.scale(0.9375f, 0.9375f, 0.9375f);
	}

	/** The player model, drawn see-through. */
	private static class Ghost extends PlayerEntityModel<VisionEntity> {
		Ghost(net.minecraft.client.model.ModelPart root, boolean slim) {
			super(root, slim);
		}

		@Override
		public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color) {
			super.render(matrices, vertices, light, overlay, multiply(color, TINT));
		}

		private static int multiply(int a, int b) {
			int alpha = ((a >>> 24) * (b >>> 24)) / 255;
			int red = (((a >> 16) & 0xFF) * ((b >> 16) & 0xFF)) / 255;
			int green = (((a >> 8) & 0xFF) * ((b >> 8) & 0xFF)) / 255;
			int blue = ((a & 0xFF) * (b & 0xFF)) / 255;
			return alpha << 24 | red << 16 | green << 8 | blue;
		}
	}
}
