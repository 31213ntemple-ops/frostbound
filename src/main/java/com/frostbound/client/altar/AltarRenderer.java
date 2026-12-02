package com.frostbound.client.altar;

import com.frostbound.altar.AltarIcons;
import com.frostbound.altar.AncientAltarBlock;
import com.frostbound.altar.AncientAltarBlockEntity;
import com.frostbound.altar.Proficiency;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Over an altar, for the player looking: the items their next level takes, bobbing and slowly turning in a row over
 * the top slab ({@link AltarIcons}). See-through until they've laid some, more solid with some laid, solid once it's
 * all there; over each, how many more it wants. The one under the crosshair is a touch bigger.
 */
public class AltarRenderer implements BlockEntityRenderer<AncientAltarBlockEntity> {
	/** How see-through an icon is: nothing laid yet, some laid. */
	static final float GHOST = 0.45f, PART = 0.75f;
	static final float SCALE = 0.42f;

	private final TextRenderer text;

	public AltarRenderer(BlockEntityRendererFactory.Context context) {
		this.text = context.getTextRenderer();
	}

	@Override
	public void render(AncientAltarBlockEntity altar, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertices, int light, int overlay) {
		MinecraftClient client = MinecraftClient.getInstance();
		List<Proficiency.Requirement> next = AltarClient.next();
		if (client.player == null || client.world == null || next.isEmpty()) {
			return;
		}
		Direction facing = altar.getCachedState().contains(AncientAltarBlock.FACING) ? altar.getCachedState().get(AncientAltarBlock.FACING) : Direction.NORTH;
		double time = client.world.getTime() + tickDelta;
		for (int i = 0; i < next.size(); i++) {
			Proficiency.Requirement req = next.get(i);
			int have = altar.offered(client.player.getUuid(), req.item());
			float alpha = have >= req.count() ? 1.0f : have > 0 ? PART : GHOST;
			boolean hovered = AltarClient.aimed != null && AltarClient.aimed.altar().equals(altar.getPos()) && AltarClient.aimed.index() == i;
			Vec3d at = AltarIcons.position(altar.getPos(), facing, i, next.size()).subtract(Vec3d.of(altar.getPos()));
			double bob = Math.sin((time + i * 17) / 12.0) * 0.06;

			matrices.push();
			matrices.translate(at.x, at.y + bob, at.z);
			matrices.push();
			matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) (time * 1.5 + i * 40)));
			float scale = SCALE * (hovered ? 1.15f : 1.0f);
			matrices.scale(scale, scale, scale);
			// Ghosts glow faintly (full light); what's laid is lit like the world.
			int glow = alpha < 1 ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
			VertexConsumerProvider out = alpha < 1 ? new Translucent(vertices, alpha) : vertices;
			client.getItemRenderer().renderItem(new ItemStack(req.item()), ModelTransformationMode.FIXED, glow, OverlayTexture.DEFAULT_UV,
					matrices, out, client.world, i);
			matrices.pop();

			// How many more it wants, over it, facing the camera.
			int still = req.count() - have;
			if (still > 0) {
				matrices.push();
				matrices.translate(0, 0.3, 0);
				matrices.multiply(client.getEntityRenderDispatcher().getRotation());
				matrices.scale(0.016f, -0.016f, 0.016f);
				Text label = Text.literal(String.valueOf(still));
				float x = -this.text.getWidth(label) / 2.0f;
				this.text.draw(label, x, 0, have > 0 ? 0xFFFFE080 : 0xFFFFFFFF, true, matrices.peek().getPositionMatrix(), vertices,
						TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
				matrices.pop();
			}
			matrices.pop();
		}
	}

	@Override
	public boolean rendersOutsideBoundingBox(AncientAltarBlockEntity altar) {
		return true;
	}

	@Override
	public int getRenderDistance() {
		return 24;
	}

	/** Everything drawn through it goes into the translucent item layer, its alpha scaled. */
	record Translucent(VertexConsumerProvider inner, float alpha) implements VertexConsumerProvider {
		@Override
		public VertexConsumer getBuffer(RenderLayer layer) {
			return new Faded(this.inner.getBuffer(RenderLayer.getItemEntityTranslucentCull(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE)), this.alpha);
		}
	}

	/** A vertex consumer that scales every vertex's alpha. */
	record Faded(VertexConsumer inner, float alpha) implements VertexConsumer {
		@Override
		public VertexConsumer vertex(float x, float y, float z) {
			this.inner.vertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer color(int red, int green, int blue, int a) {
			this.inner.color(red, green, blue, Math.round(a * this.alpha));
			return this;
		}

		@Override
		public VertexConsumer texture(float u, float v) {
			this.inner.texture(u, v);
			return this;
		}

		@Override
		public VertexConsumer overlay(int u, int v) {
			this.inner.overlay(u, v);
			return this;
		}

		@Override
		public VertexConsumer light(int u, int v) {
			this.inner.light(u, v);
			return this;
		}

		@Override
		public VertexConsumer normal(float x, float y, float z) {
			this.inner.normal(x, y, z);
			return this;
		}
	}
}
