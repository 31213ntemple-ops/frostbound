package com.frostbound.client.alchemy;

import com.frostbound.Frostbound;
import com.frostbound.alchemy.DistillationScreenHandler;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The Distillation Machine's screen (textures/gui/container/distillation_machine.png, painted by
 * tools/CaveGearTextures.java): the base in the middle of a ring of modifier slots, the samples slot with how many it
 * needs under it, the result, and your spores with what the concentrate costs.
 */
public class DistillationScreen extends HandledScreen<DistillationScreenHandler> {
	private static final Identifier TEXTURE = Frostbound.id("textures/gui/container/distillation_machine.png");
	private static final Identifier SPORES = Frostbound.id("hud/spores");
	private static final int OK = 0x7FD46A, SHORT = 0xE05A4A, LABEL = 0x404040;

	public DistillationScreen(DistillationScreenHandler handler, PlayerInventory inventory, Text title) {
		super(handler, inventory, title);
		backgroundWidth = 176;
		backgroundHeight = 186;
		playerInventoryTitleY = DistillationScreenHandler.INVENTORY_Y - 11;
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		drawMouseoverTooltip(context, mouseX, mouseY);
	}

	@Override
	protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
		context.drawTexture(TEXTURE, x, y, 0, 0, backgroundWidth, backgroundHeight);
	}

	@Override
	protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
		super.drawForeground(context, mouseX, mouseY);
		DistillationScreenHandler.Plan plan = handler.currentPlan();
		int spores = handler.spores();
		// Your spores, and the cost under them.
		context.drawGuiTexture(SPORES, 118, 60, 10, 10);
		context.drawText(textRenderer, String.format("%,d", spores), 130, 61, LABEL, false);
		if (plan != null) {
			boolean enough = spores >= plan.sporesNeeded() || client != null && client.player != null && client.player.isCreative();
			context.drawText(textRenderer, Text.translatable("container.frostbound.distillation_machine.cost", plan.sporesNeeded()),
					118, 72, enough ? OK : SHORT, false);
			String samples = "×" + plan.samplesNeeded();
			boolean haveSamples = handler.getSlot(DistillationScreenHandler.SAMPLES).getStack().getCount() >= plan.samplesNeeded();
			context.drawText(textRenderer, samples, DistillationScreenHandler.SAMPLES_X + 8 - textRenderer.getWidth(samples) / 2,
					DistillationScreenHandler.SAMPLES_Y + 19, haveSamples ? OK : SHORT, false);
		}
	}
}
