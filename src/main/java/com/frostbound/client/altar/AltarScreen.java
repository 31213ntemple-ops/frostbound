package com.frostbound.client.altar;

import com.frostbound.Frostbound;
import com.frostbound.altar.AltarOfferings;
import com.frostbound.altar.AncientAltar;
import com.frostbound.altar.Proficiency;
import com.frostbound.config.FrostboundConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The altar's screen: an old stone tablet overgrown with the trees' blue leaves, moss and vines (painted by
 * tools/AltarGuiTexture.java from vanilla's own stone, moss and vine textures). What proficiency is for is the point of
 * it: each level wakes more of the trees' mobs, so beside the offering the screen shows what the next level wakes.
 *
 * <ul>
 *   <li><b>The track</b> (left): a vine climbing past a stone medallion for each level, an eye carved in each, closed
 *       until you reach it and then open and glowing. The level you're at pulses; the next breathes, brighter once its
 *       offering is all laid. Hover one for what it wakes. Ritual residue, which levels will bring, waits at its foot.</li>
 *   <li><b>The offering</b> (right): each item the next level takes in a stone socket, with a vine growing along under
 *       it as you lay it down (it eases to the new length, a sheen running along it) and how many of how many; a sprout
 *       pops up once it's all there. Laying some down makes its socket flare.</li>
 *   <li><b>What wakes</b>: the mobs the next level adds to the trees, with the reminder that the earlier ones still wake
 *       more often.</li>
 *   <li><b>Make the Offering</b>: a stone slab, a vine across it until everything's laid, then its inlay glows. Pressed
 *       (or Enter), the offering's made; when the level comes back from the server, light runs up the vine to the new
 *       medallion, which opens with a flash and a burst of motes and leaves.</li>
 * </ul>
 *
 * Always, blue motes rise through the carvings and now and then a leaf drops from the heaps on top. It opens with a
 * short rise and fade, reads everything live, and closes if you walk off.
 */
public class AltarScreen extends Screen {
	private static final Identifier PANEL = Frostbound.id("textures/gui/altar.png");
	private static final Identifier SPRITES = Frostbound.id("textures/gui/altar_sprites.png");
	// Layout: keep in step with tools/AltarGuiTexture.java.
	private static final int W = 240, H = 204, OVER = 10, SPRITES_W = 128, SPRITES_H = 160;
	private static final int[] TRACK = {10, 24, 44, 194};
	private static final int[] MAIN = {50, 24, 229, 194};
	private static final int TRACK_X = 27, TRACK_TOP = 38, TRACK_BOTTOM = 164;
	private static final int ROWS_Y = 44, ROW_PITCH = 25, SOCKET_X = 54, NAME_X = 80, BAR_W = 100, AMOUNT_RIGHT = 225;
	private static final int BUTTON_X = 84, BUTTON_Y = 169, BUTTON_W = 112, BUTTON_H = 22;
	private static final int FOOTER_Y = 157;
	// Colours.
	private static final int TEXT = 0xE6E0D0, TEXT_DIM = 0x9C978A, TEXT_FAINT = 0x7A766B, ENGRAVED = 0x3A3833, ENGRAVED_LIGHT = 0xA9A69C;
	private static final int LIVING = 0x8AABE3, LIVING_GLOW = 0x7FA6F0, DONE = 0xA6D785, PARTLY = 0xE8C66A;
	/** Ticks the screen takes to rise into place. */
	private static final float OPEN_TICKS = 7.0f;

	private final BlockPos pos;
	private final Random random = Random.create();
	private final List<Particle> particles = new ArrayList<>();
	private int left, top;
	private int ticks;

	/** The level last seen, and the track's lit length (in levels) easing up to it. */
	private int shownLevel = -1;
	private float lit, litBefore;
	/** Ticks left of the level-up flash. */
	private int levelUp;
	/** Per item of the offering: how many were laid last tick, the vine's shown fraction (now and a tick ago), ticks since its socket flared and since it was all there. */
	private final Map<Item, Integer> laid = new HashMap<>();
	private final Map<Item, float[]> bars = new HashMap<>();
	private final Map<Item, Integer> flare = new HashMap<>();
	private final Map<Item, Integer> sprouted = new HashMap<>();
	/** Ticks the button stays quiet after a press (so a double click doesn't offer twice). */
	private int pressed;

	/** Whether the Rites page is showing (the residue medallion at the track's foot switches it). */
	private boolean ritesPage;
	private static final int RITE_ROWS_Y = 56, RITE_PITCH = 15, LURE_X = 150, BOUNTY_X = 192, PLUS_W = 9;

	public AltarScreen(BlockPos pos) {
		super(Text.translatable("block.frostbound.ancient_altar"));
		this.pos = pos;
	}

	@Override
	protected void init() {
		this.left = (this.width - W) / 2;
		this.top = Math.max(OVER + 2, (this.height - H - 20) / 2 + 2);
	}

	private List<Proficiency.Requirement> next() {
		return AltarClient.next();
	}

	private int laidOf(Item item) {
		return AltarClient.offered(this.pos, item);
	}

	private boolean complete() {
		List<Proficiency.Requirement> next = this.next();
		return !next.isEmpty() && next.stream().allMatch(r -> this.laidOf(r.item()) >= r.count());
	}

	// --- Ticking ---

	@Override
	public void tick() {
		this.ticks++;
		double reach = FrostboundConfig.get().altar.reach + 1;
		if (this.client == null || this.client.player == null || this.client.world == null
				|| !this.client.world.getBlockState(this.pos).isOf(AncientAltar.ANCIENT_ALTAR)
				|| this.client.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(this.pos)) > reach * reach) {
			this.close();
			return;
		}
		if (this.pressed > 0) {
			this.pressed--;
		}
		if (this.levelUp > 0) {
			this.levelUp--;
		}

		int level = AltarClient.level();
		if (this.shownLevel < 0) {
			this.shownLevel = level;
			this.lit = this.litBefore = level;
		} else if (level != this.shownLevel) {
			if (level > this.shownLevel) {
				this.levelUp = 30;
				// The new level's vines start empty.
				this.bars.clear();
				this.laid.clear();
				this.sprouted.clear();
			}
			this.shownLevel = level;
		}
		this.litBefore = this.lit;
		this.lit += (level - this.lit) * 0.12f;
		if (Math.abs(level - this.lit) < 0.01f) {
			this.lit = level;
		}
		// The burst as the light reaches the new medallion.
		if (this.levelUp == 18) {
			this.burst(TRACK_X, this.nodeY(level), 34, true);
		}

		List<Proficiency.Requirement> next = this.next();
		for (int i = 0; i < next.size(); i++) {
			Proficiency.Requirement req = next.get(i);
			int have = this.laidOf(req.item());
			Integer before = this.laid.put(req.item(), have);
			if (before != null && have > before) {
				this.flare.put(req.item(), 0);
				this.burst(SOCKET_X + 10, this.rowY(i, next.size()) + 10, 10, false);
			}
			float[] bar = this.bars.computeIfAbsent(req.item(), k -> new float[2]);
			float target = Math.min(1.0f, have / (float) req.count());
			bar[1] = bar[0];
			bar[0] += (target - bar[0]) * 0.22f;
			if (Math.abs(target - bar[0]) < 0.002f) {
				bar[0] = target;
			}
			this.flare.computeIfPresent(req.item(), (k, t) -> t >= 12 ? null : t + 1);
			if (have >= req.count()) {
				this.sprouted.merge(req.item(), 1, Integer::sum);
			} else {
				this.sprouted.remove(req.item());
			}
		}

		this.tickParticles();
	}

	private void tickParticles() {
		// Motes rise through the carvings; now and then a leaf drops off a heap.
		if (this.particles.stream().filter(p -> !p.leaf).count() < 16 && this.random.nextInt(3) == 0) {
			boolean track = this.random.nextInt(4) == 0;
			int[] r = track ? TRACK : MAIN;
			Particle p = new Particle();
			p.x = r[0] + 3 + this.random.nextFloat() * (r[2] - r[0] - 6);
			p.y = r[3] - this.random.nextFloat() * 40;
			p.vx = (this.random.nextFloat() - 0.5f) * 0.1f;
			p.vy = -0.12f - this.random.nextFloat() * 0.18f;
			p.life = 80 + this.random.nextInt(80);
			p.phase = this.random.nextFloat() * 6.28f;
			p.color = this.random.nextInt(3) == 0 ? 0xCFE0FA : LIVING_GLOW;
			this.particles.add(p);
		}
		if (this.random.nextInt(34) == 0) {
			Particle p = new Particle();
			p.leaf = true;
			boolean leftHeap = this.random.nextBoolean();
			p.x = leftHeap ? 4 + this.random.nextFloat() * 50 : 188 + this.random.nextFloat() * 48;
			p.y = 4 + this.random.nextFloat() * 8;
			p.vx = (this.random.nextFloat() - 0.5f) * 0.3f;
			p.vy = 0.25f + this.random.nextFloat() * 0.2f;
			p.life = 90 + this.random.nextInt(60);
			p.phase = this.random.nextFloat() * 6.28f;
			p.sprite = this.random.nextInt(5) == 0 ? 1 : this.random.nextBoolean() ? 0 : 2;
			p.color = 0xFFFFFF;
			this.particles.add(p);
		}
		this.particles.removeIf(p -> ++p.age >= p.life);
		for (Particle p : this.particles) {
			p.px = p.x;
			p.py = p.y;
			if (p.leaf) {
				p.x += p.vx + MathHelper.sin(p.age * 0.08f + p.phase) * 0.35f;
				p.y += p.vy;
			} else if (p.burst) {
				p.x += p.vx;
				p.y += p.vy;
				p.vx *= 0.88f;
				p.vy = p.vy * 0.88f - 0.01f;
			} else {
				p.x += p.vx + MathHelper.sin(p.age * 0.05f + p.phase) * 0.12f;
				p.y += p.vy;
			}
		}
	}

	/** Motes (and, for a level, leaves) flying out from (x, y), panel coordinates. */
	private void burst(float x, float y, int count, boolean leaves) {
		for (int i = 0; i < count; i++) {
			double angle = this.random.nextDouble() * Math.PI * 2;
			float speed = 0.6f + this.random.nextFloat() * (leaves ? 2.4f : 1.4f);
			Particle p = new Particle();
			p.burst = true;
			p.leaf = leaves && i % 4 == 0;
			p.x = p.px = x;
			p.y = p.py = y;
			p.vx = (float) Math.cos(angle) * speed;
			p.vy = (float) Math.sin(angle) * speed - 0.3f;
			p.life = 14 + this.random.nextInt(14);
			p.sprite = this.random.nextBoolean() ? 0 : 2;
			p.color = this.random.nextBoolean() ? 0xFFFFFF : LIVING_GLOW;
			this.particles.add(p);
		}
	}

	// --- Input ---

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0 && within(mouseX - this.left, mouseY - this.top, TRACK_X - 7, 178, 14, 14)) {
			this.ritesPage = !this.ritesPage;
			if (this.client != null) {
				this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.2f, 0.8f));
			}
			return true;
		}
		if (this.ritesPage) {
			if (button == 0 && this.raiseAt(mouseX - this.left, mouseY - this.top)) {
				return true;
			}
			return super.mouseClicked(mouseX, mouseY, button);
		}
		if (button == 0 && this.overButton(mouseX, mouseY) && this.offer()) {
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !this.ritesPage && this.offer()) {
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private boolean offer() {
		if (!this.complete() || this.pressed > 0 || this.client == null) {
			return false;
		}
		this.pressed = 20;
		ClientPlayNetworking.send(new AltarOfferings.OfferPayload(this.pos));
		this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, 0.8f));
		this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 0.9f));
		this.burst(BUTTON_X + BUTTON_W / 2.0f, BUTTON_Y + BUTTON_H / 2.0f, 16, false);
		return true;
	}

	private boolean overButton(double mouseX, double mouseY) {
		return !this.ritesPage && !this.next().isEmpty() && within(mouseX - this.left, mouseY - this.top, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
	}

	// --- Drawing ---

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		float open = Math.min(1.0f, (this.ticks + delta) / OPEN_TICKS);
		float ease = 1.0f - (1.0f - open) * (1.0f - open) * (1.0f - open);
		int rise = Math.round((1.0f - ease) * 10);
		float time = this.ticks + delta;

		context.getMatrices().push();
		context.getMatrices().translate(this.left, this.top + rise, 0);
		RenderSystem.enableBlend();
		normalBlend();
		tint(1, 1, 1, ease);
		context.drawTexture(PANEL, 0, -OVER, 0, 0, W, H + OVER, 256, 256);
		tint(1, 1, 1, 1);

		this.drawTitle(context, ease);
		this.drawMotes(context, time, delta, ease);
		this.drawTrack(context, time, delta, ease);
		if (this.ritesPage) {
			this.drawRites(context, time, mouseX - this.left, mouseY - this.top - rise, ease);
		} else if (this.next().isEmpty()) {
			this.drawComplete(context, ease);
		} else {
			this.drawOffering(context, time, delta, ease);
			this.drawAwakens(context, ease);
			this.drawButton(context, time, mouseX - this.left, mouseY - this.top - rise, ease);
		}
		this.drawLeavesAndBursts(context, delta, ease);
		context.getMatrices().pop();

		// How to lay things down, under the tablet.
		int hintY = this.top + H + 4 + rise;
		context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable(this.ritesPage ? "screen.frostbound.altar.rites.hint" : "screen.frostbound.altar.hint.lay"),
				this.width / 2, hintY, alpha(0xB8B2A2, ease));
		context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable(this.ritesPage ? "screen.frostbound.altar.rites.back" : "screen.frostbound.altar.hint.take"),
				this.width / 2, hintY + 10, alpha(0x8F897C, ease));

		if (open >= 1.0f) {
			this.drawTooltips(context, mouseX, mouseY);
		}
	}

	/** Engraved into the plaque: dark, with a lit lip under it. */
	private void drawTitle(DrawContext context, float ease) {
		int x = (W - this.textRenderer.getWidth(this.title)) / 2;
		context.drawText(this.textRenderer, this.title, x, 6, alpha(ENGRAVED_LIGHT, ease), false);
		context.drawText(this.textRenderer, this.title, x, 5, alpha(ENGRAVED, ease), false);
	}

	/** Blue motes rising through both recesses, fading in and out. */
	private void drawMotes(DrawContext context, float time, float delta, float ease) {
		additive();
		for (Particle p : this.particles) {
			if (p.leaf || p.burst) {
				continue;
			}
			float x = MathHelper.lerp(delta, p.px, p.x), y = MathHelper.lerp(delta, p.py, p.y);
			if (!inRecess(x, y)) {
				continue;
			}
			float life = p.age / (float) p.life;
			float a = Math.min(1.0f, Math.min(life * 5, (1 - life) * 3)) * (0.5f + 0.3f * MathHelper.sin(time * 0.2f + p.phase)) * ease;
			tintRgb(p.color, a);
			context.drawTexture(SPRITES, Math.round(x) - 1, Math.round(y) - 1, 82, 40, 3, 3, SPRITES_W, SPRITES_H);
		}
		normalBlend();
		tint(1, 1, 1, 1);
	}

	/** The vine climbing past each level's medallion. */
	private void drawTrack(DrawContext context, float time, float delta, float ease) {
		int max = Math.max(1, AltarClient.max());
		int level = AltarClient.level();
		float litNow = MathHelper.lerp(delta, this.litBefore, this.lit);
		int bottom = this.nodeY(0), topY = this.nodeY(max);
		int litTo = Math.round(MathHelper.lerp(litNow / max, bottom, topY));

		// The stem, between the medallions (leaving room for each numeral): dark, the lit part grown blue over it.
		for (int l = 0; l < max; l++) {
			int segBottom = this.nodeY(l) - 8, segTop = this.nodeY(l + 1) + 20;
			tint(1, 1, 1, ease);
			this.stem(context, segTop, segBottom, 64);
			int litTop = Math.max(segTop, litTo);
			if (litTop < segBottom) {
				this.stem(context, litTop, segBottom, 70);
			}
		}
		// Sap running up the lit stem.
		if (litTo < bottom) {
			additive();
			float run = (time * 1.2f) % (bottom - litTo + 30);
			int sapY = Math.round(bottom - run);
			if (sapY > litTo && sapY < bottom) {
				tintRgb(0xCFE0FA, 0.8f * ease);
				context.drawTexture(SPRITES, TRACK_X - 5, sapY - 5, 10, 10, 20, 0, 24, 24, SPRITES_W, SPRITES_H);
			}
			normalBlend();
		}

		// The medallions.
		boolean ready = this.complete();
		for (int l = 0; l <= max; l++) {
			int y = this.nodeY(l);
			boolean reached = l <= level && l <= litNow + 0.05f;
			float glow = 0.0f;
			if (l == level) {
				glow = 0.8f + 0.2f * MathHelper.sin(time * 0.12f);
			} else if (l == level + 1) {
				glow = ready ? 0.65f + 0.3f * MathHelper.sin(time * 0.3f) : 0.25f + 0.12f * MathHelper.sin(time * 0.08f);
			}
			if (glow > 0) {
				additive();
				tintRgb(LIVING_GLOW, glow * ease);
				context.drawTexture(SPRITES, TRACK_X - 22, y - 22, 44, 44, 32, 40, 28, 28, SPRITES_W, SPRITES_H);
				normalBlend();
			}
			// The level-up flash: a ring of light swelling off the new medallion.
			if (this.levelUp > 0 && l == level && this.levelUp <= 18) {
				float t = 1.0f - this.levelUp / 18.0f;
				int size = Math.round(28 + t * 30);
				additive();
				tintRgb(0xFFFFFF, (1.0f - t) * 0.9f);
				context.drawTexture(SPRITES, TRACK_X - size / 2, y - size / 2, size, size, 32, 40, 28, 28, SPRITES_W, SPRITES_H);
				normalBlend();
			}
			tint(1, 1, 1, ease);
			context.drawTexture(SPRITES, TRACK_X - 8, y - 8, reached ? 16 : 0, 40, 16, 16, SPRITES_W, SPRITES_H);
			if (l > 0) {
				Text numeral = Text.literal(roman(l));
				context.drawText(this.textRenderer, numeral, TRACK_X - this.textRenderer.getWidth(numeral) / 2 + 1, y + 10,
						alpha(reached ? LIVING : TEXT_FAINT, ease), false);
			}
		}

		// Ritual residue at the foot of the track: dim until levels bring it, glowing while the Rites page is open.
		boolean stirring = this.residue() > 0 || AltarClient.level() > 0;
		if (this.ritesPage || stirring) {
			additive();
			tintRgb(LIVING_GLOW, (this.ritesPage ? 0.7f : 0.3f + 0.15f * MathHelper.sin(time * 0.12f)) * ease);
			context.drawTexture(SPRITES, TRACK_X - 14, 171, 28, 28, 32, 40, 28, 28, SPRITES_W, SPRITES_H);
			normalBlend();
		}
		if (stirring) {
			tint(1, 1, 1, ease);
		} else {
			tint(0.7f, 0.7f, 0.7f, 0.55f * ease);
		}
		context.drawTexture(SPRITES, TRACK_X - 6, 179, 104, 40, 12, 12, SPRITES_W, SPRITES_H);
		tint(1, 1, 1, 1);
	}

	/** The track's stem tiled from {@code y0} down to {@code y1}, from the sprite column at {@code u}, its pattern fixed to the screen. */
	private void stem(DrawContext context, int y0, int y1, int u) {
		for (int y = y0; y < y1; ) {
			int v = Math.floorMod(y, 16);
			int h = Math.min(16 - v, y1 - y);
			context.drawTexture(SPRITES, TRACK_X - 2, y, u, 48 + v, 5, h, SPRITES_W, SPRITES_H);
			y += h;
		}
	}

	/** Each item the next level takes: socket, name, the vine under it, how many of how many. */
	private void drawOffering(DrawContext context, float time, float delta, float ease) {
		List<Proficiency.Requirement> next = this.next();
		int level = AltarClient.level();
		MutableText header = Text.translatable("screen.frostbound.altar.offering",
				Text.literal(roman(level + 1)).styled(s -> s.withColor(LIVING)));
		context.drawText(this.textRenderer, header, 56, 30, alpha(TEXT_DIM, ease), false);

		for (int i = 0; i < next.size(); i++) {
			Proficiency.Requirement req = next.get(i);
			int y = this.rowY(i, next.size());
			int have = this.laidOf(req.item());
			boolean done = have >= req.count();

			// The socket, flaring when something's laid in it, a steady glow once it's full.
			Integer flared = this.flare.get(req.item());
			float glow = flared != null ? 1.0f - flared / 12.0f : 0.0f;
			if (done) {
				glow = Math.max(glow, 0.6f + 0.15f * MathHelper.sin(time * 0.1f + i));
			}
			if (glow > 0) {
				additive();
				tintRgb(done ? 0xB6DC84 : LIVING_GLOW, glow * ease);
				context.drawTexture(SPRITES, SOCKET_X - 10, y - 10, 40, 40, 20, 0, 24, 24, SPRITES_W, SPRITES_H);
				normalBlend();
			}
			tint(1, 1, 1, ease);
			context.drawTexture(SPRITES, SOCKET_X, y, 0, 0, 20, 20, SPRITES_W, SPRITES_H);
			tint(1, 1, 1, 1);
			ItemStack stack = new ItemStack(req.item());
			if (ease > 0.5f) {
				context.drawItem(stack, SOCKET_X + 2, y + 2);
			}

			Text amount = Text.translatable("frostbound.altar.amount", Math.min(have, req.count()), req.count());
			int room = AMOUNT_RIGHT - this.textRenderer.getWidth(amount) - 4 - NAME_X;
			context.drawText(this.textRenderer, this.textRenderer.trimToWidth(stack.getName(), room).getString(), NAME_X, y + 1, alpha(TEXT, ease), true);
			int colour = done ? DONE : have > 0 ? PARTLY : TEXT_FAINT;
			context.drawText(this.textRenderer, amount, AMOUNT_RIGHT - this.textRenderer.getWidth(amount), y + 1, alpha(colour, ease), true);

			// The vine: the groove, then as much grown as is laid.
			int barY = y + 12;
			tint(1, 1, 1, ease);
			context.drawTexture(SPRITES, NAME_X, barY, 0, 24, BAR_W, 6, SPRITES_W, SPRITES_H);
			float[] bar = this.bars.get(req.item());
			float shown = bar == null ? 0.0f : MathHelper.lerp(delta, bar[1], bar[0]);
			int grown = Math.round(BAR_W * shown);
			if (grown > 0) {
				context.drawTexture(SPRITES, NAME_X, barY, 0, 30, grown, 6, SPRITES_W, SPRITES_H);
				// A sheen running along what's grown.
				float sweep = ((time + i * 23) % 70) / 70.0f * (BAR_W + 20) - 10;
				if (sweep < grown) {
					additive();
					for (int dx = -4; dx <= 4; dx++) {
						int sx = Math.round(sweep) + dx;
						if (sx >= 0 && sx < grown) {
							int a = Math.round((1 - Math.abs(dx) / 5.0f) * 90 * ease);
							context.fill(NAME_X + sx, barY + 1, NAME_X + sx + 1, barY + 5, a << 24 | 0xFFFFFF);
						}
					}
					normalBlend();
				}
			}
			tint(1, 1, 1, 1);

			// A sprout once it's all there, popping up.
			Integer since = this.sprouted.get(req.item());
			if (since != null) {
				float t = Math.min(1.0f, (since + delta) / 6.0f);
				float scale = t < 0.7f ? t / 0.7f * 1.25f : 1.25f - (t - 0.7f) / 0.3f * 0.25f;
				context.getMatrices().push();
				context.getMatrices().translate(NAME_X + BAR_W + 8.5f, barY + 2.5f, 200);
				context.getMatrices().scale(scale, scale, 1);
				context.drawTexture(SPRITES, -4, -6, 96, 40, 7, 7, SPRITES_W, SPRITES_H);
				context.getMatrices().pop();
			}
		}
	}

	/** What the next level adds to the trees, and that the earlier ones still wake more often. */
	private void drawAwakens(DrawContext context, float ease) {
		List<Identifier> mobs = AltarClient.awakens(AltarClient.level() + 1);
		// One column of names while they fit under the offering, two when there are many.
		boolean twoColumns = mobs.size() > 3 || mobs.size() > 1 && this.next().size() > 2;
		int rows = Math.max(1, twoColumns ? (mobs.size() + 1) / 2 : mobs.size());
		int namesY = FOOTER_Y - 2 - rows * 10;
		int headerY = namesY - 12;
		int dividerY = headerY - 5;
		// A carved line with a glyph in its middle.
		int mid = (MAIN[0] + MAIN[2]) / 2;
		context.fill(58, dividerY, mid - 6, dividerY + 1, alpha(0x0E1112, ease));
		context.fill(mid + 6, dividerY, 222, dividerY + 1, alpha(0x0E1112, ease));
		context.fill(58, dividerY + 1, mid - 6, dividerY + 2, alpha(0x4A4943, ease));
		context.fill(mid + 6, dividerY + 1, 222, dividerY + 2, alpha(0x4A4943, ease));
		tint(1, 1, 1, ease);
		context.drawTexture(SPRITES, mid - 3, dividerY - 3, 88, 40, 7, 7, SPRITES_W, SPRITES_H);

		MutableText header = Text.translatable("screen.frostbound.altar.awakens",
				Text.literal(roman(AltarClient.level() + 1)).styled(s -> s.withColor(LIVING)));
		context.drawText(this.textRenderer, header, 56, headerY, alpha(TEXT_DIM, ease), false);
		if (mobs.isEmpty()) {
			context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.awakens.none"), 64, namesY, alpha(TEXT_FAINT, ease), false);
		}
		for (int i = 0; i < mobs.size(); i++) {
			int x = twoColumns && i % 2 == 1 ? 142 : 58, y = namesY + (twoColumns ? i / 2 : i) * 10;
			tint(1, 1, 1, ease);
			context.drawTexture(SPRITES, x, y, 88, 40, 7, 7, SPRITES_W, SPRITES_H);
			tint(1, 1, 1, 1);
			Text name = mobName(mobs.get(i));
			context.drawText(this.textRenderer, this.textRenderer.trimToWidth(name, twoColumns ? 74 : 156).getString(), x + 10, y, alpha(TEXT, ease), true);
		}
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.awakens.older"), 58, FOOTER_Y, alpha(TEXT_FAINT, ease), false);
	}

	/** At the top level: no offering, everything the trees wake. */
	private void drawComplete(DrawContext context, float ease) {
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.max"), 56, 30, alpha(LIVING, ease), true);
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.wakes_all"), 56, 48, alpha(TEXT_DIM, ease), false);
		int y = 62;
		for (int l = 0; l <= AltarClient.max(); l++) {
			for (Identifier mob : AltarClient.awakens(l)) {
				if (y > 180) {
					return;
				}
				tint(1, 1, 1, ease);
				context.drawTexture(SPRITES, 58, y, 88, 40, 7, 7, SPRITES_W, SPRITES_H);
				tint(1, 1, 1, 1);
				context.drawText(this.textRenderer, mobName(mob), 68, y, alpha(TEXT, ease), true);
				if (l > 0) {
					Text numeral = Text.literal(roman(l));
					context.drawText(this.textRenderer, numeral, AMOUNT_RIGHT - this.textRenderer.getWidth(numeral), y, alpha(LIVING, ease), false);
				}
				y += 11;
			}
		}
	}

	/** Make the Offering: sealed under a vine, ready with its inlay pulsing, brighter under the mouse. */
	private void drawButton(DrawContext context, float time, int mouseX, int mouseY, float ease) {
		boolean ready = this.complete() && this.pressed == 0;
		boolean hover = within(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
		int v = !ready ? 72 : hover ? 120 : 96;
		if (ready) {
			additive();
			tintRgb(LIVING_GLOW, (0.45f + 0.2f * MathHelper.sin(time * 0.2f)) * ease);
			context.drawTexture(SPRITES, BUTTON_X - 14, BUTTON_Y - 12, BUTTON_W + 28, BUTTON_H + 24, 20, 0, 24, 24, SPRITES_W, SPRITES_H);
			normalBlend();
		}
		tint(1, 1, 1, ease);
		context.drawTexture(SPRITES, BUTTON_X, BUTTON_Y, 0, v, BUTTON_W, BUTTON_H, SPRITES_W, SPRITES_H);
		if (ready && !hover) {
			// The inlay breathing toward the hovered brightness.
			tint(1, 1, 1, (0.5f + 0.5f * MathHelper.sin(time * 0.2f)) * 0.6f * ease);
			context.drawTexture(SPRITES, BUTTON_X, BUTTON_Y, 0, 120, BUTTON_W, BUTTON_H, SPRITES_W, SPRITES_H);
		}
		tint(1, 1, 1, 1);
		Text label = Text.translatable("screen.frostbound.altar.offer");
		int colour = ready ? (hover ? 0xFFFFFF : 0xF2EEE2) : 0x8A867B;
		int x = BUTTON_X + (BUTTON_W - this.textRenderer.getWidth(label)) / 2;
		context.drawText(this.textRenderer, label, x, BUTTON_Y + 7, alpha(colour, ease), ready);
	}

	/** Falling leaves and the bursts, over everything (items included). */
	private void drawLeavesAndBursts(DrawContext context, float delta, float ease) {
		context.getMatrices().push();
		context.getMatrices().translate(0, 0, 300);
		for (Particle p : this.particles) {
			if (!p.leaf && !p.burst) {
				continue;
			}
			float x = MathHelper.lerp(delta, p.px, p.x), y = MathHelper.lerp(delta, p.py, p.y);
			float life = p.age / (float) p.life;
			float a = Math.min(1.0f, (1 - life) * (p.burst ? 2.0f : 4.0f)) * ease;
			if (p.leaf) {
				tint(1, 1, 1, a);
				context.drawTexture(SPRITES, Math.round(x) - 2, Math.round(y) - 2, 64 + p.sprite * 6, 40, 5, 5, SPRITES_W, SPRITES_H);
			} else {
				additive();
				tintRgb(p.color, a);
				context.drawTexture(SPRITES, Math.round(x) - 1, Math.round(y) - 1, 82, 40, 3, 3, SPRITES_W, SPRITES_H);
				normalBlend();
			}
		}
		tint(1, 1, 1, 1);
		context.getMatrices().pop();
	}

	private void drawTooltips(DrawContext context, int mouseX, int mouseY) {
		double mx = mouseX - this.left, my = mouseY - this.top;
		List<Proficiency.Requirement> next = this.ritesPage ? List.of() : this.next();
		for (int i = 0; i < next.size(); i++) {
			Proficiency.Requirement req = next.get(i);
			int y = this.rowY(i, next.size());
			if (within(mx, my, SOCKET_X, y, AMOUNT_RIGHT - SOCKET_X, 20)) {
				int have = this.laidOf(req.item());
				List<Text> lines = new ArrayList<>(getTooltipFromItem(this.client, new ItemStack(req.item())));
				lines.add(Text.translatable("screen.frostbound.altar.tip.laid", Math.min(have, req.count()), req.count())
						.formatted(have >= req.count() ? Formatting.GREEN : Formatting.YELLOW));
				lines.add(Text.translatable(have >= req.count() ? "screen.frostbound.altar.tip.done" : "frostbound.altar.hint.need", req.count() - have)
						.formatted(Formatting.GRAY));
				if (have > 0) {
					lines.add(Text.translatable("frostbound.altar.hint.take").formatted(Formatting.DARK_GRAY));
				}
				context.drawTooltip(this.textRenderer, lines, mouseX, mouseY);
				return;
			}
		}
		int max = Math.max(1, AltarClient.max());
		int level = AltarClient.level();
		for (int l = 0; l <= max; l++) {
			if (within(mx, my, TRACK_X - 9, this.nodeY(l) - 9, 18, 18)) {
				List<Text> lines = new ArrayList<>();
				lines.add(l == 0 ? Text.translatable("screen.frostbound.altar.tip.start").styled(s -> s.withColor(LIVING))
						: Text.translatable("screen.frostbound.altar.tip.level", roman(l)).styled(s -> s.withColor(LIVING)));
				List<Identifier> mobs = AltarClient.awakens(l);
				if (!mobs.isEmpty()) {
					lines.add(Text.translatable(l == 0 ? "screen.frostbound.altar.tip.wakes" : "screen.frostbound.altar.tip.adds").formatted(Formatting.GRAY));
					for (Identifier mob : mobs) {
						lines.add(Text.literal(" ").append(mobName(mob)).formatted(Formatting.WHITE));
					}
				}
				String status = l <= level ? "reached" : l == level + 1 ? "next" : "sealed";
				lines.add(Text.translatable("screen.frostbound.altar.tip." + status)
						.formatted(l <= level ? Formatting.GREEN : l == level + 1 ? Formatting.AQUA : Formatting.DARK_GRAY));
				context.drawTooltip(this.textRenderer, lines, mouseX, mouseY);
				return;
			}
		}
		if (within(mx, my, TRACK_X - 7, 178, 14, 14)) {
			context.drawTooltip(this.textRenderer, List.of(
					Text.translatable("screen.frostbound.altar.residue").styled(s -> s.withColor(LIVING)),
					Text.translatable("screen.frostbound.altar.residue.desc.1").formatted(Formatting.GRAY),
					Text.translatable("screen.frostbound.altar.residue.desc.2").formatted(Formatting.GRAY),
					Text.translatable("screen.frostbound.altar.residue.have", this.residue()).formatted(Formatting.AQUA),
					Text.translatable(this.ritesPage ? "screen.frostbound.altar.rites.back" : "screen.frostbound.altar.rites.open")
							.formatted(Formatting.DARK_GRAY)), mouseX, mouseY);
			return;
		}
		if (this.ritesPage) {
			this.riteTooltip(context, mx, my, mouseX, mouseY);
			return;
		}
		if (this.overButton(mouseX, mouseY) && !this.complete()) {
			context.drawTooltip(this.textRenderer, Text.translatable("screen.frostbound.altar.tip.sealed_button").formatted(Formatting.GRAY), mouseX, mouseY);
		}
	}

	// --- The Rites page ---

	/** Ritual residue in the player's inventory. */
	private int residue() {
		return this.count(com.frostbound.wetcaves.WetCaves.RITUAL_RESIDUE);
	}

	private int count(Item item) {
		if (this.client == null || this.client.player == null) {
			return 0;
		}
		int n = 0;
		var inventory = this.client.player.getInventory();
		for (int i = 0; i < inventory.size(); i++) {
			if (inventory.getStack(i).isOf(item)) {
				n += inventory.getStack(i).getCount();
			}
		}
		return n;
	}

	private boolean affords(List<Proficiency.Requirement> cost) {
		return !cost.isEmpty() && cost.stream().allMatch(r -> this.count(r.item()) >= r.count());
	}

	/** Which rite's raise button is at (x, y) on the panel: [row, kind], or null. */
	private int @org.jetbrains.annotations.Nullable [] riteAt(double x, double y) {
		List<com.frostbound.altar.Rites.Rite> rites = AltarClient.rites();
		for (int i = 0; i < rites.size(); i++) {
			int rowY = RITE_ROWS_Y + i * RITE_PITCH;
			for (com.frostbound.altar.Rites.Kind kind : com.frostbound.altar.Rites.Kind.values()) {
				int x0 = kind == com.frostbound.altar.Rites.Kind.LURE ? LURE_X : BOUNTY_X;
				if (within(x, y, x0 - 2, rowY - 2, 38, 12)) {
					return new int[] {i, kind.ordinal()};
				}
			}
		}
		return null;
	}

	private boolean raiseAt(double x, double y) {
		int[] at = this.riteAt(x, y);
		if (at == null || this.client == null || this.pressed > 0) {
			return false;
		}
		com.frostbound.altar.Rites.Rite rite = AltarClient.rites().get(at[0]);
		com.frostbound.altar.Rites.Kind kind = com.frostbound.altar.Rites.Kind.values()[at[1]];
		if (!this.affords(rite.cost(kind))) {
			this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_STONE_HIT, 0.9f));
			return true;
		}
		this.pressed = 6;
		ClientPlayNetworking.send(new com.frostbound.altar.Rites.RaisePayload(this.pos, rite.mob(), kind.ordinal()));
		this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 1.0f));
		int x0 = kind == com.frostbound.altar.Rites.Kind.LURE ? LURE_X : BOUNTY_X;
		this.burst(x0 + 30, RITE_ROWS_Y + at[0] * RITE_PITCH + 4, 8, false);
		return true;
	}

	/** Each unlocked mob: its name, then its Lure and Bounty ranks as pips with a raise button after them. */
	private void drawRites(DrawContext context, float time, int mouseX, int mouseY, float ease) {
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.rites"), 56, 30, alpha(TEXT_DIM, ease), false);
		Text have = Text.literal(Integer.toString(this.residue())).styled(st -> st.withColor(LIVING));
		int haveW = this.textRenderer.getWidth(have);
		context.drawText(this.textRenderer, have, AMOUNT_RIGHT - haveW, 30, alpha(TEXT, ease), true);
		if (ease > 0.5f) {
			context.getMatrices().push();
			context.getMatrices().translate(AMOUNT_RIGHT - haveW - 13, 28, 0);
			context.getMatrices().scale(0.75f, 0.75f, 1);
			context.drawItem(new ItemStack(com.frostbound.wetcaves.WetCaves.RITUAL_RESIDUE), 0, 0);
			context.getMatrices().pop();
		}
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.rites.lure"), LURE_X, 43, alpha(TEXT_FAINT, ease), false);
		context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.rites.bounty"), BOUNTY_X, 43, alpha(TEXT_FAINT, ease), false);
		context.fill(58, 52, 222, 53, alpha(0x0E1112, ease));
		context.fill(58, 53, 222, 54, alpha(0x4A4943, ease));

		List<com.frostbound.altar.Rites.Rite> rites = AltarClient.rites();
		if (rites.isEmpty()) {
			context.drawText(this.textRenderer, Text.translatable("screen.frostbound.altar.awakens.none"), 64, RITE_ROWS_Y, alpha(TEXT_FAINT, ease), false);
		}
		int[] hovered = this.riteAt(mouseX, mouseY);
		for (int i = 0; i < rites.size(); i++) {
			com.frostbound.altar.Rites.Rite rite = rites.get(i);
			int y = RITE_ROWS_Y + i * RITE_PITCH;
			tint(1, 1, 1, ease);
			context.drawTexture(SPRITES, 58, y, 88, 40, 7, 7, SPRITES_W, SPRITES_H);
			tint(1, 1, 1, 1);
			context.drawText(this.textRenderer, this.textRenderer.trimToWidth(mobName(rite.mob()), LURE_X - 72).getString(), 68, y,
					alpha(TEXT, ease), true);
			for (com.frostbound.altar.Rites.Kind kind : com.frostbound.altar.Rites.Kind.values()) {
				int x0 = kind == com.frostbound.altar.Rites.Kind.LURE ? LURE_X : BOUNTY_X;
				int rank = rite.rank(kind);
				for (int p = 0; p < AltarClient.maxRank(); p++) {
					int px = x0 + p * 7;
					context.fill(px, y, px + 5, y + 7, alpha(0x0E1112, ease));
					if (p < rank) {
						context.fill(px + 1, y + 1, px + 4, y + 6, alpha(kind == com.frostbound.altar.Rites.Kind.LURE ? LIVING : 0xE8C66A, ease));
					} else {
						context.fill(px + 1, y + 1, px + 4, y + 6, alpha(0x2C2E2B, ease));
					}
				}
				List<Proficiency.Requirement> cost = rite.cost(kind);
				if (cost.isEmpty()) {
					continue;
				}
				boolean affords = this.affords(cost);
				boolean hover = hovered != null && hovered[0] == i && hovered[1] == kind.ordinal();
				int bx = x0 + AltarClient.maxRank() * 7 + 2;
				if (affords) {
					additive();
					tintRgb(LIVING_GLOW, (hover ? 0.8f : 0.3f + 0.15f * MathHelper.sin(time * 0.2f + i)) * ease);
					context.drawTexture(SPRITES, bx - 6, y - 7, PLUS_W + 12, PLUS_W + 12, 20, 0, 24, 24, SPRITES_W, SPRITES_H);
					normalBlend();
				}
				context.fill(bx, y - 1, bx + PLUS_W, y + PLUS_W - 1, alpha(hover ? 0x5A5C55 : 0x3A3C37, ease));
				context.fill(bx + 1, y, bx + PLUS_W - 1, y + PLUS_W - 2, alpha(hover ? 0x45473F : 0x262824, ease));
				int c = alpha(affords ? (hover ? 0xFFFFFF : 0xE6E0D0) : 0x6A675E, ease);
				context.fill(bx + 2, y + 3, bx + PLUS_W - 2, y + 4, c);
				context.fill(bx + 4, y + 1, bx + 5, y + PLUS_W - 3, c);
			}
		}
	}

	private void riteTooltip(DrawContext context, double mx, double my, int mouseX, int mouseY) {
		int[] at = this.riteAt(mx, my);
		if (at == null) {
			return;
		}
		com.frostbound.altar.Rites.Rite rite = AltarClient.rites().get(at[0]);
		com.frostbound.altar.Rites.Kind kind = com.frostbound.altar.Rites.Kind.values()[at[1]];
		String key = kind.name().toLowerCase(java.util.Locale.ROOT);
		int rank = rite.rank(kind);
		List<Text> lines = new ArrayList<>();
		lines.add(Text.translatable("screen.frostbound.altar.rites." + key).append(" ").append(roman(Math.max(1, rank)))
				.styled(st -> st.withColor(kind == com.frostbound.altar.Rites.Kind.LURE ? LIVING : 0xE8C66A)));
		lines.add(mobName(rite.mob()).copy().formatted(Formatting.WHITE));
		lines.add(Text.translatable("screen.frostbound.altar.rites." + key + ".desc").formatted(Formatting.GRAY));
		lines.add(Text.translatable("screen.frostbound.altar.rites.rank", rank, AltarClient.maxRank()).formatted(Formatting.GRAY));
		List<Proficiency.Requirement> cost = rite.cost(kind);
		if (cost.isEmpty()) {
			lines.add(Text.translatable("screen.frostbound.altar.rites.full").formatted(Formatting.GREEN));
		} else {
			lines.add(Text.translatable("screen.frostbound.altar.rites.cost", roman(rank + 1)).formatted(Formatting.DARK_AQUA));
			for (Proficiency.Requirement r : cost) {
				int have = this.count(r.item());
				lines.add(Text.literal(" " + Math.min(have, r.count()) + "/" + r.count() + " ").append(r.item().getName())
						.formatted(have >= r.count() ? Formatting.GREEN : Formatting.YELLOW));
			}
		}
		context.drawTooltip(this.textRenderer, lines, mouseX, mouseY);
	}

	// --- Layout ---

	/** The medallion of {@code level}, from the bottom of the track (level 0) to the top. */
	private int nodeY(int level) {
		int max = Math.max(1, AltarClient.max());
		return Math.round(MathHelper.lerp(level / (float) max, TRACK_BOTTOM, TRACK_TOP));
	}

	/** The {@code index}th of {@code count} offering rows (closer together past three). */
	private int rowY(int index, int count) {
		int pitch = count > 3 ? Math.max(20, 75 / count) : ROW_PITCH;
		return ROWS_Y + index * pitch;
	}

	private static boolean inRecess(float x, float y) {
		return x >= TRACK[0] + 2 && x <= TRACK[2] - 1 && y >= TRACK[1] + 2 && y <= TRACK[3] - 1
				|| x >= MAIN[0] + 2 && x <= MAIN[2] - 1 && y >= MAIN[1] + 2 && y <= MAIN[3] - 1;
	}

	private static boolean within(double x, double y, int x0, int y0, int w, int h) {
		return x >= x0 && x < x0 + w && y >= y0 && y < y0 + h;
	}

	/** A mob's name: the registered entity's, or its lang key (for the mobs still to come). */
	static Text mobName(Identifier id) {
		return Registries.ENTITY_TYPE.getOrEmpty(id).map(EntityType::getName)
				.orElseGet(() -> Text.translatable("entity." + id.getNamespace() + "." + id.getPath()));
	}

	static String roman(int n) {
		String[] numerals = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
		return n >= 0 && n < numerals.length ? numerals[n] : String.valueOf(n);
	}

	/** {@code rgb} with {@code alpha} (0–1); never under the text renderer's cut-off, which would draw it opaque. */
	private static int alpha(int rgb, float alpha) {
		return Math.max(5, Math.round(alpha * 255)) << 24 | (rgb & 0xFFFFFF);
	}

	/**
	 * Drawing text or an item turns blending off when it's done, so every see-through or glowing draw turns it back on
	 * first (without it a glow comes out as a solid blob).
	 */
	private static void tint(float r, float g, float b, float a) {
		RenderSystem.enableBlend();
		RenderSystem.setShaderColor(r, g, b, MathHelper.clamp(a, 0.0f, 1.0f));
	}

	/** Glows add light (motes, medallions, the button's halo). */
	private static void additive() {
		RenderSystem.enableBlend();
		RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
	}

	private static void normalBlend() {
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
	}

	private static void tintRgb(int rgb, float a) {
		tint((rgb >> 16 & 0xFF) / 255.0f, (rgb >> 8 & 0xFF) / 255.0f, (rgb & 0xFF) / 255.0f, a);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	/** A mote, a leaf or a bit of a burst (panel coordinates). */
	private static final class Particle {
		float x, y, px, py, vx, vy, phase;
		int age, life, sprite, color;
		boolean leaf, burst;
	}
}
