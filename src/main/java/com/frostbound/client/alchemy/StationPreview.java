package com.frostbound.client.alchemy;

import com.frostbound.alchemy.Alchemy;
import com.frostbound.alchemy.AlchemyStation;
import com.frostbound.alchemy.AlchemyStationItem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.Map;

/**
 * While you hold an alchemy station and look at a block, the station is drawn where it would go, see-through: white if
 * it fits, red if something's in the way.
 */
public final class StationPreview {
	private static final int ALPHA = 130;

	private StationPreview() {}

	static void render(WorldRenderContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = client.player;
		if (player == null || client.world == null || client.options.hudHidden || !(client.crosshairTarget instanceof BlockHitResult hit)
				|| hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		Hand hand = player.getMainHandStack().isOf(Alchemy.STATION_ITEM) ? Hand.MAIN_HAND
				: player.getOffHandStack().isOf(Alchemy.STATION_ITEM) ? Hand.OFF_HAND : null;
		if (hand == null) {
			return;
		}
		ItemStack stack = player.getStackInHand(hand);
		ItemPlacementContext placement = new ItemPlacementContext(player, hand, stack, hit);
		if (!placement.canPlace()) {
			return;
		}
		BlockPos anchor = placement.getBlockPos();
		Direction facing = AlchemyStationItem.facing(player);
		boolean fits = AlchemyStation.fits(client.world, anchor, facing, player);

		MatrixStack matrices = context.matrixStack();
		Vec3d camera = context.camera().getPos();
		VertexConsumerProvider.Immediate immediate = client.getBufferBuilders().getEntityVertexConsumers();
		VertexConsumer ghost = new Tinted(immediate.getBuffer(RenderLayer.getEntityTranslucent(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE)),
				fits ? 0xFFFFFF : 0xFF5544);
		VertexConsumerProvider provider = layer -> ghost;
		for (Map.Entry<BlockPos, BlockState> part : AlchemyStation.layout(anchor, facing).entrySet()) {
			BlockPos pos = part.getKey();
			matrices.push();
			matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
			client.getBlockRenderManager().renderBlockAsEntity(part.getValue(), matrices, provider, LightmapTextureManager.MAX_LIGHT_COORDINATE,
					OverlayTexture.DEFAULT_UV);
			matrices.pop();
		}
		immediate.draw();
	}

	/** Passes vertices on with their colour tinted and made see-through. */
	private record Tinted(VertexConsumer delegate, int tint) implements VertexConsumer {
		@Override
		public VertexConsumer vertex(float x, float y, float z) {
			delegate.vertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer color(int red, int green, int blue, int alpha) {
			delegate.color(red * ((tint >> 16) & 0xFF) / 255, green * ((tint >> 8) & 0xFF) / 255, blue * (tint & 0xFF) / 255, alpha * ALPHA / 255);
			return this;
		}

		@Override
		public VertexConsumer texture(float u, float v) {
			delegate.texture(u, v);
			return this;
		}

		@Override
		public VertexConsumer overlay(int u, int v) {
			delegate.overlay(u, v);
			return this;
		}

		@Override
		public VertexConsumer light(int u, int v) {
			delegate.light(u, v);
			return this;
		}

		@Override
		public VertexConsumer normal(float x, float y, float z) {
			delegate.normal(x, y, z);
			return this;
		}
	}
}
