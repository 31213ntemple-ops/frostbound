package com.frostbound.client.altar;

import com.frostbound.altar.AltarOfferings;
import com.frostbound.altar.AncientAltar;
import com.frostbound.altar.Proficiency;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * The altar's screen: your proficiency level, what the next level takes (each item with how many you've laid of how
 * many, green once it's all there), how to lay things down and take them back, and the button that makes the offering
 * (only once it's all laid). Read live, so it follows what you do; it closes if you walk off.
 */
public class AltarScreen extends Screen {
	private static final Identifier PANEL = Identifier.ofVanilla("textures/gui/demo_background.png");
	private static final int W = 248, H = 166;

	private final BlockPos pos;
	private ButtonWidget offer;
	private int left, top;

	public AltarScreen(BlockPos pos) {
		super(Text.translatable("block.frostbound.ancient_altar"));
		this.pos = pos;
	}

	@Override
	protected void init() {
		this.left = (this.width - W) / 2;
		this.top = (this.height - H) / 2;
		this.offer = this.addDrawableChild(ButtonWidget.builder(Text.translatable("screen.frostbound.altar.offer"),
				button -> ClientPlayNetworking.send(new AltarOfferings.OfferPayload(this.pos)))
				.dimensions(this.left + W / 2 - 60, this.top + H - 30, 120, 20).build());
		this.refresh();
	}

	private boolean complete() {
		List<Proficiency.Requirement> next = AltarClient.next();
		return !next.isEmpty() && next.stream().allMatch(r -> AltarClient.offered(this.pos, r.item()) >= r.count());
	}

	private void refresh() {
		this.offer.active = this.complete();
		this.offer.visible = !AltarClient.next().isEmpty();
	}

	@Override
	public void tick() {
		this.refresh();
		double reach = FrostboundConfig.get().altar.reach + 1;
		if (this.client == null || this.client.player == null || this.client.world == null
				|| !this.client.world.getBlockState(this.pos).isOf(AncientAltar.ANCIENT_ALTAR)
				|| this.client.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(this.pos)) > reach * reach) {
			this.close();
		}
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		super.renderBackground(context, mouseX, mouseY, delta);
		context.drawTexture(PANEL, this.left, this.top, 0, 0, W, H);
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		int x = this.left + 14, y = this.top + 12;
		context.drawText(this.textRenderer, this.title, this.left + (W - this.textRenderer.getWidth(this.title)) / 2, y, 0x404040, false);
		y += 16;
		int level = AltarClient.level();
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.level", level), x, y, 0x2F5E4A, false);
		y += 14;
		List<Proficiency.Requirement> next = AltarClient.next();
		if (next.isEmpty()) {
			context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.max"), x, y, 0x404040, false);
			return;
		}
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.next", level + 1), x, y, 0x404040, false);
		y += 12;
		for (Proficiency.Requirement req : next) {
			ItemStack stack = new ItemStack(req.item());
			int have = AltarClient.offered(this.pos, req.item());
			context.drawItem(stack, x + 4, y);
			context.drawText(this.textRenderer, stack.getName(), x + 26, y + 4, 0x404040, false);
			Text amount = Text.translatable("frostbound.altar.amount", Math.min(have, req.count()), req.count());
			int colour = have >= req.count() ? 0x2E7D32 : have > 0 ? 0x8A6A10 : 0x6E6E6E;
			context.drawText(this.textRenderer, amount, this.left + W - 16 - this.textRenderer.getWidth(amount), y + 4, colour, false);
			y += 19;
		}
		context.drawTextWrapped(this.textRenderer, Text.translatable("screen.frostbound.altar.hint").formatted(Formatting.ITALIC), x, Math.max(y + 2, this.top + H - 62),
				W - 28, 0x6E6E6E);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
